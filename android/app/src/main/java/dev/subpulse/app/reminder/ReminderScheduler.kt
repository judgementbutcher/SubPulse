package dev.subpulse.app.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.os.Build
import dev.subpulse.app.R
import dev.subpulse.app.SubPulseApp
import dev.subpulse.app.domain.BillingEngine
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId

/**
 * Schedules exact local `AlarmManager` notifications for every multi-node reminder
 * (`remindSchedule`, e.g. 30 / 7 / 3 / 0 days before expiry) across all active subscriptions.
 */
object ReminderScheduler {
    const val CHANNEL_ID = "subpulse_renewals"
    const val EXTRA_SUB_ID = "sub_id"
    const val EXTRA_LEAD_DAYS = "lead_days"
    const val EXTRA_DUE_DATE = "due_date"
    const val EXTRA_PLAN_TO_DROP = "plan_to_drop"

    fun ensureChannel(context: Context) {
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_renewals),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_renewals_desc)
            enableVibration(true)
        }
        mgr.createNotificationChannel(channel)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarm.canScheduleExactAlarms()
    }

    data class NotificationState(val allowed: Boolean, val channel: Boolean) {
        val ready get() = allowed && channel
    }

    fun notificationState(context: Context): NotificationState {
        ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val allowed = (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        val importance = manager.getNotificationChannel(CHANNEL_ID)?.importance
        return NotificationState(allowed, importance != null && importance != NotificationManager.IMPORTANCE_NONE)
    }

    fun postTestNotification(context: Context): Boolean {
        val state = notificationState(context)
        if (!state.ready) return false
        val openApp = PendingIntent.getActivity(
            context,
            0x5350,
            Intent(context, dev.subpulse.app.MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        NotificationManagerCompat.from(context).notify(
            "reminder-test", 0x5350,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_subpulse)
                .setContentTitle("SubPulse 提醒测试")
                .setContentText("设备通知通道可达。定时闹钟仍受系统权限和省电策略影响。")
                .setContentIntent(openApp)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build(),
        )
        return true
    }

    suspend fun rescheduleAll(context: Context) {
        ensureChannel(context)
        val app = context.applicationContext as SubPulseApp
        val subs = app.repository.getAllSubscriptions()
        val settings = app.repository.getSettings()
        val alarmMgr = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val today = BillingEngine.todayIn(settings.timezone)
        val zone = runCatching { ZoneId.of(settings.timezone) }.getOrDefault(ZoneId.systemDefault())
        val hour = settings.notifyHour.coerceIn(0, 23)
        val nowMs = System.currentTimeMillis()
        val canExact = canScheduleExactAlarms(context)

        // Schedule up to 180 days ahead to stay well within OEM AlarmManager limits.
        for (sub in subs) {
            val due = BillingEngine.nextDueDate(sub, today, subs) ?: continue
            val leads = BillingEngine.effectiveRemindDays(sub, settings)
            for (lead in leads) {
                val triggerDate = due.minusDays(lead.toLong())
                if (triggerDate.isBefore(today) || BillingEngine.daysUntil(triggerDate, today) > 180) continue
                val triggerMs = triggerDate.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
                if (triggerMs <= nowMs) continue

                val requestCode = (sub.id + ":" + lead).hashCode()
                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    putExtra(EXTRA_SUB_ID, sub.id)
                    putExtra(EXTRA_LEAD_DAYS, lead)
                    putExtra(EXTRA_DUE_DATE, BillingEngine.formatDate(due))
                    putExtra(EXTRA_PLAN_TO_DROP, sub.planToDrop == true)
                }
                val pi = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                if (canExact) {
                    alarmMgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                } else {
                    alarmMgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                }
            }
        }
    }

    fun scheduleSnoozeTomorrow(context: Context, subId: String, dueDate: String, planToDrop: Boolean) {
        val alarmMgr = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerMs = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_SUB_ID, subId)
            putExtra(EXTRA_LEAD_DAYS, -1)
            putExtra(EXTRA_DUE_DATE, dueDate)
            putExtra(EXTRA_PLAN_TO_DROP, planToDrop)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ("snooze:$subId").hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (canScheduleExactAlarms(context)) {
            alarmMgr.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        } else {
            alarmMgr.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    fun rescheduleBlocking(context: Context) {
        runBlocking { rescheduleAll(context) }
    }
}
