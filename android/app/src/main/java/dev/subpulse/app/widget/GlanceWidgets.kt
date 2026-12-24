package dev.subpulse.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dev.subpulse.app.MainActivity
import dev.subpulse.app.SubPulseApp
import dev.subpulse.app.domain.BillingEngine
import java.time.LocalDate

object WidgetUpdater {
    suspend fun refreshAll(context: Context) {
        UpcomingRenewalsWidget().updateAll(context)
        SpendSummaryWidget().updateAll(context)
    }
}

class ToggleWidgetMaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SubPulseApp
        app.secureStore.widgetHideAmounts = !app.secureStore.widgetHideAmounts
        WidgetUpdater.refreshAll(context)
    }
}

class UpcomingRenewalsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SubPulseApp
        val subs = app.repository.getAllSubscriptions()
        val masked = app.secureStore.widgetHideAmounts
        val today = LocalDate.now()
        val upcoming = subs.mapNotNull { sub ->
            val due = BillingEngine.nextDueDate(sub, today) ?: return@mapNotNull null
            Triple(sub, due, BillingEngine.daysUntil(due, today))
        }.sortedBy { it.second }.take(4)

        provideContent {
            GlanceTheme {
                UpcomingContent(upcoming, masked)
            }
        }
    }
}

@Composable
private fun UpcomingContent(
    upcoming: List<Triple<dev.subpulse.app.data.model.SubscriptionDto, LocalDate, Long>>,
    masked: Boolean,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(16.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "SubPulse · 近期续费",
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                text = if (masked) "显示" else "隐藏",
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 11.sp),
                modifier = GlanceModifier
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .clickable(actionRunCallback<ToggleWidgetMaskAction>()),
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        if (upcoming.isEmpty()) {
            Text(
                text = "暂无即将到期的订阅",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
            )
        } else {
            upcoming.forEach { (sub, due, days) ->
                val price = BillingEngine.formatMoney(BillingEngine.priceAt(sub, due), sub.currency, masked)
                val badge = if (sub.planToDrop == true) "[放生] " else ""
                val countdown = when {
                    days < 0 -> "逾期${-days}天"
                    days == 0L -> "今天"
                    else -> "${days}天"
                }
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$badge${sub.name}",
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        modifier = GlanceModifier.defaultWeight(),
                        maxLines = 1,
                    )
                    Text(
                        text = "$countdown · $price",
                        style = TextStyle(
                            color = if (sub.planToDrop == true || days <= 3) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 11.sp,
                        ),
                    )
                }
            }
        }
    }
}

class SpendSummaryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SubPulseApp
        val subs = app.repository.getAllSubscriptions()
        val settings = app.repository.getSettings()
        val fx = app.repository.getFx()
        val masked = app.secureStore.widgetHideAmounts
        val base = settings.baseCurrency
        val mrr = BillingEngine.totalMonthly(subs, base, fx)
        val arr = mrr * 12.0
        val activeCount = subs.count { !BillingEngine.isStopped(it) && it.status != "paused" }

        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.surface)
                        .cornerRadius(16.dp)
                        .padding(14.dp)
                        .clickable(actionStartActivity<MainActivity>()),
                ) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "SubPulse",
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                            modifier = GlanceModifier.defaultWeight(),
                        )
                        Text(
                            text = if (masked) "显示金额" else "隐藏金额",
                            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 11.sp),
                            modifier = GlanceModifier.clickable(actionRunCallback<ToggleWidgetMaskAction>()),
                        )
                    }
                    Spacer(GlanceModifier.height(6.dp))
                    Text(
                        text = BillingEngine.formatMoney(mrr, base, masked),
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "月均支出 · $activeCount 项在用",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                    )
                    Spacer(GlanceModifier.height(8.dp))
                    Text(
                        text = "预计年支出 ${BillingEngine.formatMoney(arr, base, masked)}",
                        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

class UpcomingRenewalsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingRenewalsWidget()
}

class SpendSummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpendSummaryWidget()
}
