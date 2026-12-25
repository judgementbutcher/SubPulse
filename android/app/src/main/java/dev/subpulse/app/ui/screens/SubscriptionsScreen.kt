package dev.subpulse.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.EmptyStateCard
import dev.subpulse.app.ui.components.PrimaryPillButton
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor
import java.time.LocalDate

private enum class SubSort(val label: String) {
    NEXT("下次扣款"),
    COST("月均费用"),
    PRICE("单次金额"),
    NAME("名称"),
}

@Composable
fun SubscriptionsScreen(
    subs: List<SubscriptionDto>,
    methods: List<PaymentMethodDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    hideAmounts: Boolean,
    showOriginalCurrency: Boolean,
    gridMode: Boolean = false,
    sortKey: String = SubSort.NEXT.name,
    sortAscending: Boolean = true,
    onChangeGridMode: (Boolean) -> Unit = {},
    onChangeSort: (String, Boolean) -> Unit = { _, _ -> },
    onOpenDrawer: () -> Unit,
    onAddSubscription: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = BillingEngine.todayIn(settings.timezone)
    val base = settings.baseCurrency
    val methodMap = remember(methods) { methods.associateBy { it.id } }

    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") }
    var categoryFilter by remember { mutableStateOf("all") }
    val sort = remember(sortKey) { SubSort.entries.firstOrNull { it.name == sortKey } ?: SubSort.NEXT }
    val ascending = sortAscending
    var showSortMenu by remember { mutableStateOf(false) }

    val mine = remember(subs) { subs.filter { it.proxy == null } }
    val categories = remember(mine) {
        mine.groupBy { it.category }.entries.sortedByDescending { it.value.size }
    }

    val filtered = remember(mine, query, statusFilter, categoryFilter, sort, ascending, base, fx) {
        val list = mine.filter { sub ->
            val qOk = query.isBlank() || listOfNotNull(
                sub.name, sub.category, sub.datacenter, sub.region, sub.notes,
                sub.methodId?.let { methodMap[it]?.name },
                sub.tags.joinToString(" "),
            ).any { it.contains(query, ignoreCase = true) }

            val due = BillingEngine.nextDueDate(sub, today)
            val days = due?.let { BillingEngine.daysUntil(it, today) }
            val sOk = when (statusFilter) {
                "live" -> BillingEngine.isActive(sub) && sub.cycle.unit != "lifetime"
                "soon" -> BillingEngine.isActive(sub) && days != null && days <= 30
                "drop" -> BillingEngine.isActive(sub) && sub.planToDrop == true
                "trial" -> sub.status == "trial"
                "paused" -> sub.status == "paused"
                "lifetime" -> sub.cycle.unit == "lifetime" && !BillingEngine.isStopped(sub)
                "stopped" -> BillingEngine.isStopped(sub)
                else -> true
            }
            val cOk = categoryFilter == "all" || sub.category == categoryFilter
            qOk && sOk && cOk
        }

        val comparator: Comparator<SubscriptionDto> = when (sort) {
            SubSort.NEXT -> compareBy { BillingEngine.nextDueDate(it, today) ?: LocalDate.MAX }
            SubSort.COST -> compareBy { BillingEngine.monthlyCost(it, base, fx, today) }
            SubSort.PRICE -> compareBy { BillingEngine.convert(BillingEngine.priceAt(it, today), it.currency, base, fx) }
            SubSort.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        }
        val sorted = if (ascending) list.sortedWith(comparator) else list.sortedWith(comparator.reversed())
        sorted.sortedBy { if (BillingEngine.isStopped(it)) 1 else 0 }
    }

    val filteredMrr = remember(filtered, base, fx) { BillingEngine.totalMonthly(filtered, base, fx, today) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SubPulseTopBar(
                title = "订阅",
                subtitle = "${filtered.size} 项 · 月均 ${BillingEngine.formatCompactMoney(filteredMrr, base, hideAmounts)}",
                onOpenDrawer = onOpenDrawer,
                actions = {
                    Box {
                        CircleActionButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = "排序", tint = sp.label, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            SubSort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            option.label + if (sort == option) (if (ascending) " ↑" else " ↓") else "",
                                            fontWeight = if (sort == option) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        if (sort == option) {
                                            onChangeSort(option.name, !ascending)
                                        } else {
                                            val defaultAsc = option == SubSort.NEXT || option == SubSort.NAME
                                            onChangeSort(option.name, defaultAsc)
                                        }
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    CircleActionButton(onClick = { onChangeGridMode(!gridMode) }) {
                        Icon(
                            if (gridMode) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                            contentDescription = "切换视图",
                            tint = sp.label,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )

        // Search input
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索名称、分类、机房、支付方式…", color = sp.label3, style = MaterialTheme.typography.bodySmall) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = sp.label3, modifier = Modifier.size(18.dp)) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "清空", tint = sp.label3, modifier = Modifier.size(16.dp))
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = sp.card,
                unfocusedContainerColor = sp.card,
                focusedBorderColor = sp.accent,
                unfocusedBorderColor = sp.border,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        // Status filter chips
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            listOf(
                "all" to "全部 (${mine.size})",
                "live" to "在用",
                "soon" to "30天内",
                "drop" to "计划放生",
                "trial" to "试用",
                "paused" to "已暂停",
                "lifetime" to "买断",
                "stopped" to "已停用",
            ).forEach { (key, label) ->
                PillChip(
                    label = label,
                    selected = statusFilter == key,
                    onClick = { statusFilter = key },
                )
            }
        }

        // Category filter chips
        if (categories.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                PillChip(
                    label = "全部分类",
                    selected = categoryFilter == "all",
                    onClick = { categoryFilter = "all" },
                )
                categories.forEach { (cat, list) ->
                    PillChip(
                        label = "$cat (${list.size})",
                        selected = categoryFilter == cat,
                        dotColor = categoryColor(cat),
                        onClick = { categoryFilter = if (categoryFilter == cat) "all" else cat },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.Search,
                    title = "没有匹配的订阅",
                    body = "试试调整筛选条件，或点击右上角「+」添加新订阅。",
                    actionLabel = if (statusFilter != "all" || categoryFilter != "all" || query.isNotBlank()) "重置筛选" else "新建订阅",
                    onAction = {
                        if (statusFilter != "all" || categoryFilter != "all" || query.isNotBlank()) {
                            query = ""
                            statusFilter = "all"
                            categoryFilter = "all"
                        } else onAddSubscription()
                    },
                )
            }
        } else if (gridMode) {
            val rows = remember(filtered) { filtered.chunked(2) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(rows) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { sub ->
                            SubscriptionGridCard(
                                sub = sub,
                                base = base,
                                fx = fx,
                                today = today,
                                showOriginalCurrency = showOriginalCurrency,
                                hideAmounts = hideAmounts,
                                onClick = { onOpenDetail(sub) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { sub ->
                    SubscriptionListCard(
                        sub = sub,
                        methodName = sub.methodId?.let { methodMap[it]?.name },
                        base = base,
                        fx = fx,
                        today = today,
                        showOriginalCurrency = showOriginalCurrency,
                        hideAmounts = hideAmounts,
                        onClick = { onOpenDetail(sub) },
                    )
                }
                item { Spacer(Modifier.height(80.dp)) }
            }
        }
        }

        PrimaryPillButton(
            text = "新建订阅",
            leadingIcon = Icons.Rounded.Add,
            onClick = onAddSubscription,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp),
        )
    }
}

@Composable
fun PillChip(
    label: String,
    selected: Boolean,
    dotColor: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) sp.accentSoft else sp.card)
            .border(
                width = if (selected) 1.dp else 0.7.dp,
                color = if (selected) sp.accent.copy(alpha = 0.5f) else sp.border,
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dotColor != null) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) sp.accent else sp.label2,
            maxLines = 1,
        )
    }
}

@Composable
private fun SubscriptionListCard(
    sub: SubscriptionDto,
    methodName: String?,
    base: String,
    fx: FxTableDto,
    today: LocalDate,
    showOriginalCurrency: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val due = BillingEngine.nextDueDate(sub, today)
    val days = due?.let { BillingEngine.daysUntil(it, today) }
    val price = due?.let { BillingEngine.priceAt(sub, it) } ?: BillingEngine.priceAt(sub, today)
    val monthlyBase = BillingEngine.monthlyCost(sub, base, fx, today)
    val stopped = BillingEngine.isStopped(sub)
    val drop = sub.planToDrop == true && !stopped

    val mainPrice = if (showOriginalCurrency || sub.currency.equals(base, ignoreCase = true)) {
        BillingEngine.formatMoney(price, sub.currency, hideAmounts)
    } else {
        BillingEngine.formatMoney(BillingEngine.convert(price, sub.currency, base, fx), base, hideAmounts)
    }

    SubPulseCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SubAvatar(sub = sub, size = 40.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = sub.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (stopped) sp.label3 else sp.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (drop) {
                        StatusPill("放生", sp.loss, sp.lossSoft)
                    } else if (sub.status != "active" || sub.cycle.unit == "lifetime") {
                        StatusPill(
                            BillingEngine.statusLabelZh(sub),
                            if (stopped) sp.label3 else sp.accent,
                            if (stopped) sp.card2 else sp.accentSoft,
                        )
                    }
                }
                Text(
                    text = listOfNotNull(
                        sub.category,
                        BillingEngine.cycleShortLabel(sub.cycle, true),
                        methodName,
                        sub.datacenter,
                        if (sub.renewal == "manual") "手动" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = sp.label2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = mainPrice,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (stopped) sp.label3 else sp.label,
                )
                if (days != null) {
                    val urgent = drop || days <= 3
                    Text(
                        text = BillingEngine.relativeDueLabel(days),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (urgent) sp.loss else sp.label3,
                        fontWeight = if (urgent) FontWeight.SemiBold else FontWeight.Normal,
                    )
                } else if (!stopped && monthlyBase > 0 && !hideAmounts) {
                    Text(
                        text = "≈${BillingEngine.formatCompactMoney(monthlyBase, base)}/月",
                        style = MaterialTheme.typography.labelSmall,
                        color = sp.label3,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionGridCard(
    sub: SubscriptionDto,
    base: String,
    fx: FxTableDto,
    today: LocalDate,
    showOriginalCurrency: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sp = LocalSubPulseColors.current
    val due = BillingEngine.nextDueDate(sub, today)
    val days = due?.let { BillingEngine.daysUntil(it, today) }
    val price = due?.let { BillingEngine.priceAt(sub, it) } ?: BillingEngine.priceAt(sub, today)
    val stopped = BillingEngine.isStopped(sub)
    val drop = sub.planToDrop == true && !stopped

    val mainPrice = if (showOriginalCurrency || sub.currency.equals(base, ignoreCase = true)) {
        BillingEngine.formatMoney(price, sub.currency, hideAmounts)
    } else {
        BillingEngine.formatMoney(BillingEngine.convert(price, sub.currency, base, fx), base, hideAmounts)
    }

    SubPulseCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SubAvatar(sub = sub, size = 34.dp)
                if (days != null) {
                    val urgent = drop || days <= 3
                    StatusPill(
                        text = BillingEngine.relativeDueLabel(days),
                        color = if (urgent) sp.loss else sp.label2,
                        containerColor = if (urgent) sp.lossSoft else sp.card2,
                    )
                } else {
                    StatusPill(BillingEngine.statusLabelZh(sub), sp.label2, sp.card2)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    sub.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (stopped) sp.label3 else sp.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${sub.category} · ${BillingEngine.cycleShortLabel(sub.cycle, true)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = sp.label3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text(
                    mainPrice,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (stopped) sp.label3 else sp.label,
                )
                if (drop) StatusPill("放生", sp.loss, sp.lossSoft)
            }
        }
    }
}
