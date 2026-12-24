package dev.subpulse.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.subpulse.app.data.model.CycleDto
import dev.subpulse.app.data.model.IntroOfferDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.domain.BillingEngine
import java.time.LocalDate
import java.util.UUID

/**
 * M2-aligned offline Quick Add bottom sheet featuring:
 * - 4 templates (Regular / VPS / Domain / SIM keep-alive)
 * - Keep-alive (90d / 180d) & multi-year (1/2/3/5/10y) cycle chips
 * - First-class two-stage pricing (intro price -> regular renewal)
 * - Datacenter / carrier, direct manage URL, plan-to-drop toggle
 * - Multi-node reminder presets (30/7/3/0, 14/7/3/0, 7/3/1/0)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddSheet(
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onSave: (SubscriptionDto) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var template by remember { mutableStateOf(BillingEngine.Template.REGULAR) }
    var name by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(defaultCurrency) }
    var cycle by remember { mutableStateOf(CycleDto("month", 1)) }
    var manual by remember { mutableStateOf(false) }
    var hasIntro by remember { mutableStateOf(false) }
    var introPriceText by remember { mutableStateOf("") }
    var datacenter by remember { mutableStateOf("") }
    var manageUrl by remember { mutableStateOf("") }
    var planToDrop by remember { mutableStateOf(false) }
    var remindSchedule by remember { mutableStateOf<List<Int>?>(null) }

    val cyclePresets = listOf(
        "月" to CycleDto("month", 1),
        "季" to CycleDto("month", 3),
        "90天" to CycleDto("day", 90),
        "180天" to CycleDto("day", 180),
        "年" to CycleDto("year", 1),
        "2年" to CycleDto("year", 2),
        "3年" to CycleDto("year", 3),
        "5年" to CycleDto("year", 5),
        "10年" to CycleDto("year", 10),
    )

    val remindPresets = listOf(
        "默认" to null,
        "30/7/3/0" to listOf(30, 7, 3, 0),
        "14/7/3/0" to listOf(14, 7, 3, 0),
        "7/3/1/0" to listOf(7, 3, 1, 0),
    )

    val currencies = listOf("CNY", "USD", "EUR", "GBP", "HKD", "JPY")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("快速记一笔", style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    BillingEngine.Template.REGULAR to "常规订阅",
                    BillingEngine.Template.VPS to "VPS / 服务器",
                    BillingEngine.Template.DOMAIN to "域名",
                    BillingEngine.Template.SIM to "手机卡保活",
                ).forEach { (tpl, label) ->
                    FilterChip(
                        selected = template == tpl,
                        onClick = {
                            template = tpl
                            cycle = tpl.cycle
                            manual = tpl.manual
                            remindSchedule = tpl.remindSchedule
                        },
                        label = { Text(label) },
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("名称") },
                placeholder = { Text("如 DMIT Tokyo、example.com、Giffgaff") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text(if (hasIntro) "续费原价" else "金额") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                currencies.forEach { code ->
                    FilterChip(
                        selected = currency == code,
                        onClick = { currency = code },
                        label = { Text(code) },
                    )
                }
            }

            Text("周期", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                cyclePresets.forEach { (label, c) ->
                    FilterChip(
                        selected = cycle == c,
                        onClick = { cycle = c },
                        label = { Text(label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("首期优惠价 → 续费原价", style = MaterialTheme.typography.bodyMedium)
                    Text("适合首年特价 VPS / 域名", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = hasIntro, onCheckedChange = { hasIntro = it })
            }

            if (hasIntro) {
                OutlinedTextField(
                    value = introPriceText,
                    onValueChange = { introPriceText = it },
                    label = { Text("首期优惠价 ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("手动续费", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = manual, onCheckedChange = { manual = it })
            }

            if (template != BillingEngine.Template.REGULAR || datacenter.isNotBlank() || manageUrl.isNotBlank()) {
                OutlinedTextField(
                    value = datacenter,
                    onValueChange = { datacenter = it },
                    label = { Text("机房 / 运营商 / 注册商") },
                    placeholder = { Text("如 Tokyo IIJ、Giffgaff UK、Cloudflare") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = manageUrl,
                    onValueChange = { manageUrl = it },
                    label = { Text("管理 / 续费直达链接") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("计划到期放生", style = MaterialTheme.typography.bodyMedium)
                    Text("到期提醒改为确认取消与备份数据", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = planToDrop, onCheckedChange = { planToDrop = it })
            }

            Text("多节点提醒", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                remindPresets.forEach { (label, list) ->
                    FilterChip(
                        selected = remindSchedule == list,
                        onClick = { remindSchedule = list },
                        label = { Text(label) },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Button(
                    enabled = name.isNotBlank() && (priceText.toDoubleOrNull() ?: -1.0) >= 0.0,
                    onClick = {
                        val today = LocalDate.now()
                        val startStr = BillingEngine.formatDate(today)
                        val price = priceText.toDoubleOrNull() ?: 0.0
                        val introUntil = BillingEngine.formatDate(BillingEngine.nthCharge(today, cycle, 1))
                        val intro = if (hasIntro) {
                            introPriceText.toDoubleOrNull()?.let { IntroOfferDto(price = it, until = introUntil) }
                        } else null
                        val nextDue = if (manual) introUntil else null
                        onSave(
                            SubscriptionDto(
                                id = UUID.randomUUID().toString(),
                                name = name.trim(),
                                category = template.categoryZh,
                                price = price,
                                currency = currency,
                                cycle = cycle,
                                renewal = if (manual) "manual" else null,
                                start = startStr,
                                nextDue = nextDue,
                                status = "active",
                                datacenter = datacenter.trim().ifEmpty { null },
                                manageUrl = manageUrl.trim().ifEmpty { null },
                                planToDrop = if (planToDrop) true else null,
                                remindSchedule = remindSchedule,
                                intro = intro,
                                createdAt = startStr,
                                updatedAt = startStr,
                            ),
                        )
                    },
                ) {
                    Text("保存（支持离线）")
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
