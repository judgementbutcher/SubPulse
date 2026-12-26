package dev.subpulse.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.subpulse.app.MainActivity
import dev.subpulse.app.SubPulseApp
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.BoardMetric
import dev.subpulse.app.domain.BoardPeriod
import dev.subpulse.app.domain.SpendBoard
import dev.subpulse.app.ui.components.BoardPalette
import dev.subpulse.app.ui.components.drawBoardChart

private val periodKey = stringPreferencesKey("boardPeriod")
private val periodParam = ActionParameters.Key<String>("boardPeriod")
private val metricParam = ActionParameters.Key<String>("boardMetric")

internal class BoardLink(val period: BoardPeriod, val metric: BoardMetric) {
    companion object {
        fun from(intent: Intent?): BoardLink? {
            val period = BoardPeriod.entries.find { it.name == intent?.getStringExtra(periodParam.name) } ?: return null
            val metric = BoardMetric.entries.find { it.name == intent?.getStringExtra(metricParam.name) } ?: return null
            return BoardLink(period, metric)
        }
    }
}

class SetBoardPeriod : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val value = parameters[periodParam] ?: return
        updateAppWidgetState(context, glanceId) { it[periodKey] = value }
        SpendBoardWidget().update(context, glanceId)
    }
}

class SpendBoardReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = SpendBoardWidget()
}

class SpendBoardWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SubPulseApp
        val repo = app.repository
        val initialSubs = repo.getAllSubscriptions()
        val initialSettings = repo.getSettings()
        val initialFx = repo.getFx()
        val initialHistory = repo.getFxHistory()
        val palette = BoardPalette.Widget
        provideContent {
            val subs = repo.subscriptionsFlow.collectAsState(initialSubs).value
            val settings = repo.settingsFlow.collectAsState(initialSettings).value
            val fx = repo.fxFlow.collectAsState(initialFx).value
            val history = repo.fxHistoryFlow.collectAsState(initialHistory).value
            val today = BillingEngine.todayIn(settings.timezone)
            val selected = currentState(periodKey)
            val period = BoardPeriod.entries.find { it.name == selected } ?: BoardPeriod.MONTH
            val board = remember(period, today, subs, settings, fx, history) { SpendBoard.load(period, today, subs, settings, fx, history) }
            val masked = app.secureStore.amountMaskFlow.collectAsState().value
            val tall = LocalSize.current.height >= 244.dp
            Column(GlanceModifier.fillMaxSize().background(palette.surface).cornerRadius(22.dp).padding(10.dp)) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BoardPeriod.entries.forEach { option ->
                        val active = option == period
                        Box(
                            GlanceModifier.defaultWeight().height(30.dp)
                                .background(if (active) palette.pillBg else palette.tile)
                                .cornerRadius(15.dp)
                                .clickable(actionRunCallback<SetBoardPeriod>(actionParametersOf(periodParam to option.name))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(option.label, style = style(if (active) palette.pillText else palette.muted, 11))
                        }
                        Spacer(GlanceModifier.width(4.dp))
                    }
                    Text(
                        if (masked) "显示" else "打码",
                        style = style(palette.activityTint, 11),
                        modifier = GlanceModifier.clickable(actionRunCallback<ToggleWidgetMaskAction>()).padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
                BoardMetric.entries.chunked(2).forEach { pair ->
                    Spacer(GlanceModifier.height(6.dp))
                    Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                        pair.forEachIndexed { i, metric ->
                            if (i == 1) Spacer(GlanceModifier.width(6.dp))
                            val value = if (metric == BoardMetric.ACTIVITY) "${board.entries.size} 笔" else
                                BillingEngine.formatSignedCompactExpense(board.rows(metric).sumOf { it.amount }, settings.baseCurrency, settings.signedAmounts, masked)
                            val params = actionParametersOf(periodParam to period.name, metricParam to metric.name)
                            Column(
                                GlanceModifier.defaultWeight().fillMaxHeight()
                                    .background(palette.tile).cornerRadius(14.dp)
                                    .clickable(actionStartActivity<MainActivity>(params))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("${metric.label}  ↗", style = style(palette.muted, 10), maxLines = 1)
                                Text(value, style = style(palette.text, if (tall && value.length <= 8) 18 else 15, FontWeight.Bold), maxLines = 1)
                                val chart = remember(board, metric, masked) { chartBitmap(board, metric, masked, palette) }
                                Image(chart, null, GlanceModifier.fillMaxWidth().defaultWeight(), contentScale = ContentScale.Fit)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun style(color: Color, size: Int, weight: FontWeight = FontWeight.Medium) =
        TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = weight)

    private fun chartBitmap(board: SpendBoard, metric: BoardMetric, masked: Boolean, palette: BoardPalette): ImageProvider {
        val bitmap = ImageBitmap(240, 72)
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(bitmap), androidx.compose.ui.geometry.Size(240f, 72f)) {
            drawBoardChart(board, metric, masked, 1f, palette)
        }
        return ImageProvider(bitmap.asAndroidBitmap())
    }
}
