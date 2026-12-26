package dev.subpulse.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.FxHistoryMap
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.ReceiptPeriod
import dev.subpulse.app.domain.receiptAmount
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.CompactSegmentedToggle
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val Paper = Color(0xFFFAF7F0)
private val Ink = Color(0xFF221F24)
private val Faded = Color(0xFF706C67)
private val receiptDate = DateTimeFormatter.ofPattern("yyyy.MM.dd")

@Composable
internal fun ReceiptView(
    subs: List<SubscriptionDto>, settings: SyncedSettingsDto, fx: FxTableDto, history: FxHistoryMap,
    today: LocalDate, scope: String, masked: Boolean, onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val year = scope.toIntOrNull()
    var period by rememberSaveable { mutableStateOf(ReceiptPeriod.MONTH) }
    var date by rememberSaveable(scope, today) { mutableStateOf(today.withYear(year ?: today.year)) }
    val (from, to) = if (year == null) BillingEngine.earliestLedgerDate(subs, today) to today else period.bounds(date)
    val base = settings.baseCurrency
    val bill = remember(subs, from, to, base, fx, today, history) {
        BillingEngine.receipt(subs, from, to, base, fx, today, history)
    }
    fun money(value: Double) = receiptAmount(value, base, settings.signedAmounts, masked)
    val title = if (year == null) "历史" else period.label
    val scopeLabel = if (from == to) from.format(receiptDate) else "${from.format(receiptDate)} – ${to.format(receiptDate)}"
    val sp = LocalSubPulseColors.current
    if (year != null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            fun shifted(n: Long) = if (period == ReceiptPeriod.DAY) date.plusDays(n) else date.plusMonths(n)
            val arrows = period != ReceiptPeriod.YEAR
            if (arrows) CircleActionButton(onClick = { date = shifted(-1) }, enabled = shifted(-1).year == year) {
                Icon(Icons.Rounded.ChevronLeft, "上一期", tint = if (shifted(-1).year == year) sp.label else sp.label3)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                CompactSegmentedToggle(ReceiptPeriod.entries.map { it to it.label }, period, { period = it })
            }
            if (arrows) CircleActionButton(onClick = { date = shifted(1) }, enabled = shifted(1).year == year) {
                Icon(Icons.Rounded.ChevronRight, "下一期", tint = if (shifted(1).year == year) sp.label else sp.label3)
            }
        }
    }
    val backdrop = Brush.linearGradient(listOf(Color(0xFF24CEC7), Color(0xFF9DEBC8)))
    key(scope, from, to) {
        LazyColumn(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxSize()
                .clip(RoundedCornerShape(20.dp)).background(backdrop),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                PaperSection {
                    Spacer(Modifier.height(24.dp))
                    PrintText("${title}订阅账单", size = 24, bold = true)
                    PrintText("S U B P U L S E", size = 11, color = Faded)
                    Spacer(Modifier.height(13.dp))
                    PrintRow("账期", scopeLabel)
                    PrintRow("生成日期", today.format(receiptDate))
                    TearRule()
                    PrintText(if (to > today) "预计净支出" else "净支出", size = 13)
                    val amount = money(bill.total)
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val font = (maxWidth.value / (.66f * amount.length)).toInt().coerceIn(16, 42)
                        PrintText(amount, size = font, bold = true)
                    }
                    PrintText("$base 折算 · 个人份额 · 非发票", size = 11, color = Faded)
                    TearRule()
                    PrintRow("订阅数", "${bill.subscriptions} 项")
                    PrintRow("账目笔数", "${bill.count} 笔")
                    PrintRow("已付净额", money(bill.paid))
                    PrintRow("待付净额", money(bill.pending))
                    TearRule()
                    PrintRow("分类 / 订阅", "净额", color = Faded)
                    if (bill.count == 0) PrintText("本期暂无账目", Modifier.padding(vertical = 14.dp), color = Faded)
                }
            }
            bill.groups.forEach { group ->
                item {
                    PaperSection {
                        Spacer(Modifier.height(7.dp))
                        PrintRow(group.category, money(group.amount), bold = true)
                    }
                }
                items(group.lines) { line ->
                    PaperSection {
                        val suffix = if (line.count > 1) " ×${line.count}" else ""
                        PrintRow(line.sub.name + suffix, money(line.amount),
                            Modifier.clickable { onOpenDetail(line.sub) }.padding(start = 12.dp, top = 4.dp, bottom = 4.dp))
                    }
                }
            }
            item {
                PaperSection {
                    TearRule()
                    PrintText("含退款及转让、转售收支", size = 11, color = Faded)
                    PrintText("SubPulse  /  ${YearMonth.from(today)}", Modifier.padding(top = 5.dp, bottom = 18.dp), size = 12, bold = true)
                }
                Canvas(Modifier.widthIn(max = 480.dp).fillMaxWidth().height(6.dp)) {
                    val teeth = (size.width / 11.dp.toPx()).roundToInt().coerceAtLeast(1)
                    val step = size.width / teeth
                    val path = Path().apply {
                        moveTo(0f, 0f)
                        repeat(teeth) {
                            lineTo((it + .5f) * step, size.height)
                            lineTo((it + 1) * step, 0f)
                        }
                        close()
                    }
                    drawPath(path, Paper)
                }
            }
        }
    }
}

@Composable
private fun PaperSection(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().background(Paper).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, content = content)
}

@Composable
private fun TearRule() {
    Canvas(Modifier.fillMaxWidth().height(26.dp)) {
        drawLine(Faded.copy(alpha = .58f), Offset(0f, center.y), Offset(size.width, center.y), .8.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
    }
}

@Composable
private fun PrintText(text: String, modifier: Modifier = Modifier, size: Int = 13, bold: Boolean = false, color: Color = Ink) {
    Text(text, modifier, color = color, fontFamily = FontFamily.Monospace, fontSize = size.sp, lineHeight = (size + 7).sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center)
}

@Composable
private fun PrintRow(label: String, value: String, modifier: Modifier = Modifier, bold: Boolean = false, color: Color = Ink) {
    Row(modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, Modifier.weight(1f), color = color, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        PrintText(value, bold = bold, color = color)
    }
}
