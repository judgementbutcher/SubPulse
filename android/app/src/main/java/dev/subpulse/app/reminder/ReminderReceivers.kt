package dev.subpulse.app.reminder

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.subpulse.app.MainActivity
import dev.subpulse.app.R
import dev.subpulse.app.SubPulseApp
import dev.subpulse.app.data.sync.SyncWorker
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val subId = intent.getStringExtra(ReminderScheduler.EXTRA_SUB_ID) ?: return
        val leadDays = intent.getIntExtra(ReminderScheduler.EXTRA_LEAD_DAYS, 0)
        val dueDateStr = intent.getStringExtra(ReminderScheduler.EXTRA_DUE_DATE).orEmpty()
        val planToDrop = intent.getBooleanExtra(ReminderScheduler.EXTRA_PLAN_TO_DROP, false)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) return@launch

                ReminderScheduler.ensureChannel(context)
                val app = context.applicationContext as SubPulseApp
                val sub = app.repository.getSubscriptionById(subId) ?: return@launch
                if (BillingEngine.isStopped(sub) || sub.status == "paused") return@launch

                val dueDate = BillingEngine.parseDate(dueDateStr) ?: BillingEngine.nextDueDate(sub)
                val price = dueDate?.let { BillingEngine.priceAt(sub, it) } ?: sub.price
                val priceText = BillingEngine.formatMoney(price, sub.currency)
                val whenText = when {
                    leadDays == 0 -> "今日到期"
                    leadDays > 0 -> "${leadDays} 天后到期"
                    else -> "延期提醒"
                }

                val title = if (planToDrop || sub.planToDrop == true) {
                    "【放生提醒】${sub.name} $whenText"
                } else {
                    "${sub.name} $whenText · $priceText"
                }
                val body = buildString {
                    if (planToDrop || sub.planToDrop == true) {
                        append("计划放生：请确认已取消续费或及时备份数据")
                    } else {
                        append("到期日：$dueDateStr")
                    }
                    sub.datacenter?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                }

                val openPi = PendingIntent.getActivity(
                    context,
                    subId.hashCode(),
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(ReminderScheduler.EXTRA_SUB_ID, subId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val notifId = subId.hashCode()
                val renewedPi = PendingIntent.getBroadcast(
                    context,
                    ("renewed:$subId").hashCode(),
                    Intent(context, NotificationActionReceiver::class.java).apply {
                        action = NotificationActionReceiver.ACTION_MARK_RENEWED
                        putExtra(ReminderScheduler.EXTRA_SUB_ID, subId)
                        putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val snoozePi = PendingIntent.getBroadcast(
                    context,
                    ("snooze_act:$subId").hashCode(),
                    Intent(context, NotificationActionReceiver::class.java).apply {
                        action = NotificationActionReceiver.ACTION_SNOOZE
                        putExtra(ReminderScheduler.EXTRA_SUB_ID, subId)
                        putExtra(ReminderScheduler.EXTRA_DUE_DATE, dueDateStr)
                        putExtra(ReminderScheduler.EXTRA_PLAN_TO_DROP, planToDrop)
                        putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val builder = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(openPi)
                    .addAction(0, context.getString(R.string.notif_action_renewed), renewedPi)
                    .addAction(0, context.getString(R.string.notif_action_snooze), snoozePi)

                val manage = sub.manageUrl?.takeIf { it.startsWith("http") }
                if (manage != null) {
                    val managePi = PendingIntent.getActivity(
                        context,
                        ("manage:$subId").hashCode(),
                        Intent(Intent.ACTION_VIEW, Uri.parse(manage)),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    builder.addAction(0, context.getString(R.string.notif_action_open_manage), managePi)
                }

                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                mgr.notify(notifId, builder.build())
            } finally {
                pending.finish()
            }
        }
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val subId = intent.getStringExtra(ReminderScheduler.EXTRA_SUB_ID) ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, subId.hashCode())
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.cancel(notifId)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_MARK_RENEWED -> {
                        val app = context.applicationContext as SubPulseApp
                        app.repository.markRenewedOffline(subId, LocalDate.now())
                        ReminderScheduler.rescheduleAll(context)
                        WidgetUpdater.refreshAll(context)
                        SyncWorker.enqueueImmediate(context)
                    }
                    ACTION_SNOOZE -> {
                        val due = intent.getStringExtra(ReminderScheduler.EXTRA_DUE_DATE).orEmpty()
                        val drop = intent.getBooleanExtra(ReminderScheduler.EXTRA_PLAN_TO_DROP, false)
                        ReminderScheduler.scheduleSnoozeTomorrow(context, subId, due, drop)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_RENEWED = "dev.subpulse.app.ACTION_MARK_RENEWED"
        const val ACTION_SNOOZE = "dev.subpulse.app.ACTION_SNOOZE"
        const val EXTRA_NOTIF_ID = "notif_id"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
            )
        ) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderScheduler.rescheduleAll(context)
                WidgetUpdater.refreshAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}
