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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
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
import dev.subpulse.app.ui.components.OptionPickerSheet
import dev.subpulse.app.ui.components.PickerOption
import dev.subpulse.app.ui.components.PickerPill
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val LightReceiptPaper = Color(0xFFFAF9F2)
private val receiptDate = DateTimeFormatter.ofPattern("yyyy.MM.dd")

@Composable
internal fun ReceiptView(
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    history: FxHistoryMap,
    today: LocalDate,
    scope: String,
    masked: Boolean,
    onToggleMask: (() -> Unit)? = null,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val paper = if (sp.isDark) sp.card else LightReceiptPaper
    val ink = sp.label
    val faded = sp.label2
    val border = sp.border
    val year = scope.toIntOrNull()
    var period by rememberSaveable { mutableStateOf(ReceiptPeriod.MONTH) }
    var date by rememberSaveable(scope, today) { mutableStateOf(today.withYear(year ?: today.year)) }
    var showMonthPicker by remember { mutableStateOf(false) }
    val (from, to) = if (year == null) BillingEngine.earliestLedgerDate(subs, today) to today else period.bounds(date)
    val base = settings.baseCurrency
    val bill = remember(subs, from, to, base, fx, today, history, year) {
        BillingEngine.receipt(subs, from, to, base, fx, today, history, allHistory = year == null)
    }
    fun money(value: Double) = receiptAmount(value, base, settings.signedAmounts, masked)
    val title = if (year == null) "历史" else period.label
    val scopeLabel = if (bill.from == bill.to) bill.from.format(receiptDate) else "${bill.from.format(receiptDate)} – ${bill.to.format(receiptDate)}"
    if (year != null) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CompactSegmentedToggle(ReceiptPeriod.entries.map { it to it.label }, period, { period = it })
            if (period != ReceiptPeriod.YEAR) {
                fun shifted(n: Long) = if (period == ReceiptPeriod.DAY) date.plusDays(n) else date.plusMonths(n)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircleActionButton(onClick = { date = shifted(-1) }, enabled = shifted(-1).year == year) {
                        Icon(Icons.Rounded.ChevronLeft, "上一期", tint = if (shifted(-1).year == year) sp.label else sp.label3)
                    }
                    Spacer(Modifier.width(10.dp))
                    if (period == ReceiptPeriod.MONTH) {
                        PickerPill(
                            text = "${date.year}年${date.monthValue}月",
                            onClick = { showMonthPicker = true },
                        )
                    } else {
                        Text(
                            text = date.format(receiptDate),
                            color = sp.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    CircleActionButton(onClick = { date = shifted(1) }, enabled = shifted(1).year == year) {
                        Icon(Icons.Rounded.ChevronRight, "下一期", tint = if (shifted(1).year == year) sp.label else sp.label3)
                    }
                }
            }
        }
    }
    key(scope, bill.from, bill.to) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(sp.bg),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                PaperSection(paper, border, top = true) {
                    Spacer(Modifier.height(22.dp))
                    PrintText("${title}订阅账单", size = 22, bold = true, color = ink)
                    PrintText("S U B P U L S E", size = 11, color = faded)
                    Spacer(Modifier.height(12.dp))
                    PrintRow("账期", scopeLabel, color = ink)
                    PrintRow("生成日期", today.format(receiptDate), color = ink)
                    TearRule(border)
                    PrintText(if (bill.to > today) "预计净支出" else "净支出", size = 12, color = faded)
                    val amount = money(bill.total)
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .testTag("receipt-total")
                            .then(if (onToggleMask != null) Modifier.clickable(onClick = onToggleMask) else Modifier)
                            .padding(vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val font = (maxWidth.value / (.66f * amount.length)).toInt().coerceIn(16, 36)
                        PrintText(amount, size = font, bold = true, color = ink)
                    }
                    PrintText("$base 折算 · 个人份额 · 非发票", size = 11, color = faded)
                    TearRule(border)
                    PrintRow("订阅数", "${bill.subscriptions} 项", color = ink)
                    PrintRow("账目笔数", "${bill.count} 笔", color = ink)
                    PrintRow("已付净额", money(bill.paid), color = ink)
                    PrintRow("待付净额", money(bill.pending), color = ink)
                    TearRule(border)
                    PrintRow("分类 / 订阅", "净额", color = faded)
                    if (bill.count == 0) PrintText("本期暂无账目", Modifier.padding(vertical = 14.dp), color = faded)
                }
            }
            bill.groups.forEach { group ->
                item {
                    PaperSection(paper, border) {
                        Spacer(Modifier.height(7.dp))
                        PrintRow(group.category.ifBlank { "未分类" }, money(group.amount), bold = true, color = ink)
                    }
                }
                items(group.lines, key = { "${group.category}:${it.sub.id}" }) { line ->
                    PaperSection(paper, border) {
                        val suffix = if (line.count > 1) " ×${line.count}" else ""
                        PrintRow(
                            line.sub.name + suffix,
                            money(line.amount),
                            Modifier.clickable { onOpenDetail(line.sub) }.padding(start = 12.dp, top = 5.dp, bottom = 5.dp),
                            color = ink,
                        )
                    }
                }
            }
            item {
                PaperSection(paper, border) {
                    TearRule(border)
                    PrintText("含退款及转让、转售收支", size = 11, color = faded)
                    PrintText("SubPulse  /  ${YearMonth.from(today)}", Modifier.padding(top = 5.dp, bottom = 18.dp), size = 12, bold = true, color = ink)
                }
                Canvas(Modifier.widthIn(max = 480.dp).fillMaxWidth().height(7.dp)) {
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
                    drawPath(path, paper)
                    val stroke = Path().apply {
                        moveTo(0f, 0f)
                        repeat(teeth) {
                            lineTo((it + .5f) * step, size.height)
                            lineTo((it + 1) * step, 0f)
                        }
                    }
                    drawPath(stroke, border, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx()))
                }
            }
        }
    }
    if (showMonthPicker && year != null) {
        OptionPickerSheet(
            title = "选择月份",
            options = (1..12).map { m -> PickerOption(m, "${year}年${m}月") },
            selected = date.monthValue,
            onSelect = { m ->
                date = LocalDate.of(year, m, minOf(date.dayOfMonth, YearMonth.of(year, m).lengthOfMonth()))
                showMonthPicker = false
            },
            onDismiss = { showMonthPicker = false },
        )
    }
}

@Composable
private fun PaperSection(
    paper: Color,
    border: Color,
    top: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = if (top) RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) else RoundedCornerShape(0.dp)
    Box(
        modifier = Modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(paper),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 0.8.dp.toPx()
            if (top) {
                val r = 16.dp.toPx()
                val outline = Path().apply {
                    moveTo(stroke / 2, size.height)
                    lineTo(stroke / 2, r)
                    quadraticTo(stroke / 2, stroke / 2, r, stroke / 2)
                    lineTo(size.width - r, stroke / 2)
                    quadraticTo(size.width - stroke / 2, stroke / 2, size.width - stroke / 2, r)
                    lineTo(size.width - stroke / 2, size.height)
                }
                drawPath(outline, border, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke))
            } else {
                drawLine(border, Offset(stroke / 2, 0f), Offset(stroke / 2, size.height), stroke)
                drawLine(border, Offset(size.width - stroke / 2, 0f), Offset(size.width - stroke / 2, size.height), stroke)
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
private fun TearRule(border: Color) {
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        drawLine(
            border,
            Offset(0f, center.y),
            Offset(size.width, center.y),
            0.8.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
        )
    }
}

@Composable
private fun PrintText(text: String, modifier: Modifier = Modifier, size: Int = 13, bold: Boolean = false, color: Color) {
    Text(
        text,
        modifier,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = size.sp,
        lineHeight = (size + 7).sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PrintRow(label: String, value: String, modifier: Modifier = Modifier, bold: Boolean = false, color: Color) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            Modifier.weight(1f),
            color = color,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        )
        PrintText(value, bold = bold, color = color)
    }
}
