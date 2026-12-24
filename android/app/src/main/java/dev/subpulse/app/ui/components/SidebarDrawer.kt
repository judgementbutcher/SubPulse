package dev.subpulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.update.AppUpdateInfo
import java.time.LocalDate

enum class NavRoute(val label: String, val icon: ImageVector) {
    OVERVIEW("概览", Icons.Rounded.Dashboard),
    LIST("订阅", Icons.Rounded.FormatListBulleted),
    CALENDAR("日历", Icons.Rounded.CalendarMonth),
    REPORT("报告", Icons.Rounded.BarChart),
    WALLET("钱包", Icons.Rounded.AccountBalanceWallet),
    FAMILY("合租", Icons.Rounded.Groups),
    ASSISTANT("助手", Icons.Rounded.AutoAwesome),
    SETTINGS("设置", Icons.Rounded.Settings),
}

/**
 * Fuller, Claude-inspired mobile collapsible Sidebar Drawer:
 * - Wide mobile proportion (~84% screen width) with generous editorial typography
 * - Large, comfortable thumb-sized navigation rows
 * - Rich "即将扣款" list (matching Claude's "最近使用") filling the middle space
 * - Compact 3-pill quick bar (Currency, Theme, Privacy Mask)
 * - Iconic Claude bottom dock: Circular Settings (left) + Search + Circular White Compose CTA (right)
 */
@Composable
fun SubPulseSidebarContent(
    currentRoute: NavRoute,
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    isPaired: Boolean,
    pendingOutboxCount: Int,
    availableUpdate: AppUpdateInfo?,
    themeMode: String,
    showOriginalCurrency: Boolean,
    hideAmounts: Boolean,
    hiddenNavIds: Set<String> = emptySet(),
    navOrderIds: List<String> = emptyList(),
    showSidebarUpcoming: Boolean = true,
    upcomingDaysOverride: Int? = null,
    onSelectRoute: (NavRoute) -> Unit,
    onAddSubscription: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
    onOpenUpdate: () -> Unit,
    onToggleCurrencyMode: () -> Unit,
    onCycleTheme: () -> Unit,
    onToggleMask: () -> Unit,
    onCloseDrawer: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = BillingEngine.todayIn(settings.timezone)
    val base = settings.baseCurrency
    val mrr = BillingEngine.totalMonthly(subs, base, fx, today)
    val horizonDays = (upcomingDaysOverride ?: settings.upcomingDays).coerceIn(7, 180)
    val upcoming = if (showSidebarUpcoming) {
        subs
            .filter { BillingEngine.isActive(it, today) }
            .mapNotNull { sub ->
                val due = BillingEngine.nextDueDate(sub, today, subs) ?: return@mapNotNull null
                val days = BillingEngine.daysUntil(due, today)
                if (days <= horizonDays) Triple(sub, due, days) else null
            }
            .sortedBy { it.second }
            .take(8)
    } else emptyList()

    val defaultNavOrder = listOf(
        NavRoute.OVERVIEW,
        NavRoute.LIST,
        NavRoute.CALENDAR,
        NavRoute.REPORT,
        NavRoute.WALLET,
        NavRoute.FAMILY,
        NavRoute.ASSISTANT,
    )
    val orderedNavRoutes = buildList {
        navOrderIds.forEach { name ->
            defaultNavOrder.firstOrNull { it.name == name }?.let { add(it) }
        }
        defaultNavOrder.forEach { r -> if (r !in this) add(r) }
    }.filter { r ->
        r == NavRoute.OVERVIEW || r == NavRoute.LIST || r.name !in hiddenNavIds
    }

    ModalDrawerSheet(
        modifier = Modifier.fillMaxWidth(0.84f),
        drawerContainerColor = sp.sidebar,
        drawerContentColor = sp.label,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            // Editorial Brand Header (matching Claude Screenshot 5)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SubPulseLogoMark(size = 34.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "SubPulse",
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 25.sp),
                    color = sp.label,
                )
                Spacer(Modifier.weight(1f))
                if (!isPaired) {
                    StatusPill("离线", sp.orange, sp.orangeSoft)
                } else if (pendingOutboxCount > 0) {
                    StatusPill("待同步 $pendingOutboxCount", sp.accent, sp.accentSoft)
                }
            }

            // Update Banner inside Sidebar when a newer GitHub release is detected
            if (availableUpdate != null) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onCloseDrawer()
                            onOpenUpdate()
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = sp.accentSoft,
                    border = BorderStroke(0.7.dp, sp.accent.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = sp.accent, modifier = Modifier.size(19.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("发现新版本 v${availableUpdate.version}", style = MaterialTheme.typography.labelLarge, color = sp.accent, fontWeight = FontWeight.SemiBold)
                            Text("点击立即应用内更新", style = MaterialTheme.typography.labelSmall, color = sp.label2)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = sp.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Generous, fuller Navigation List (matching Claude & Web sidebar preferences)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                orderedNavRoutes.forEach { route ->
                    SidebarNavItem(
                        icon = route.icon,
                        label = route.label,
                        active = currentRoute == route,
                        onClick = {
                            onSelectRoute(route)
                            onCloseDrawer()
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(thickness = 0.6.dp, color = sp.sep)

            // Scrollable Upcoming / Recent section filling middle space like Claude's "最近使用"
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (upcoming.isNotEmpty()) "即将扣款" else "账本状态",
                        style = MaterialTheme.typography.labelLarge,
                        color = sp.label3,
                    )
                    if (subs.isNotEmpty()) {
                        Text(
                            text = "月均 ${BillingEngine.formatCompactMoney(mrr, base, hideAmounts)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = sp.label2,
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                if (upcoming.isNotEmpty()) {
                    upcoming.forEach { (sub, due, days) ->
                        val urgent = days <= 3 || sub.planToDrop == true
                        val price = BillingEngine.priceAt(sub, due)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onCloseDrawer()
                                    onOpenDetail(sub)
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SubAvatar(sub = sub, size = 26.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = sub.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = sp.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = BillingEngine.formatCompactMoney(price, sub.currency, hideAmounts),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label2,
                                )
                                Text(
                                    text = BillingEngine.relativeDueLabel(days),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (urgent) sp.loss else sp.label3,
                                    fontWeight = if (urgent) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectRoute(NavRoute.LIST)
                                onCloseDrawer()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("查看全部订阅", style = MaterialTheme.typography.bodyMedium, color = sp.label2)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = sp.label3, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onSelectRoute(if (isPaired) NavRoute.LIST else NavRoute.SETTINGS)
                                onCloseDrawer()
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = sp.card,
                        border = BorderStroke(0.6.dp, sp.border),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isPaired) "暂无近期扣款" else "扫码连接你的 SubPulse 账本",
                                style = MaterialTheme.typography.titleSmall,
                                color = sp.label,
                            )
                            Text(
                                text = if (isPaired) "点击右下角新建订阅或查看全部" else "前往设置扫码配对，实时同步所有订阅、钱包与提醒。",
                                style = MaterialTheme.typography.bodySmall,
                                color = sp.label2,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 3-Pill Quick Toggles (Currency / Theme / Privacy Mask)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickDrawerPill(
                    icon = Icons.Rounded.CurrencyExchange,
                    label = if (showOriginalCurrency) "原币" else base,
                    onClick = onToggleCurrencyMode,
                    modifier = Modifier.weight(1f),
                )
                QuickDrawerPill(
                    icon = when (themeMode) {
                        "light" -> Icons.Rounded.LightMode
                        "dark" -> Icons.Rounded.DarkMode
                        else -> Icons.Rounded.SettingsBrightness
                    },
                    label = when (themeMode) {
                        "light" -> "亮色"
                        "dark" -> "暗色"
                        else -> "自动"
                    },
                    onClick = onCycleTheme,
                    modifier = Modifier.weight(1f),
                )
                QuickDrawerPill(
                    icon = if (hideAmounts) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    label = if (hideAmounts) "打码" else "明文",
                    onClick = onToggleMask,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(14.dp))

            // Claude-style Bottom Dock: Circular Settings (left), Search (middle), White Circular Compose (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onSelectRoute(NavRoute.SETTINGS)
                                    onCloseDrawer()
                                },
                            shape = CircleShape,
                            color = if (currentRoute == NavRoute.SETTINGS) sp.accentSoft else sp.card2,
                            border = BorderStroke(0.7.dp, sp.border),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = "设置",
                                    tint = if (currentRoute == NavRoute.SETTINGS) sp.accent else sp.label,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        if (!isPaired || availableUpdate != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (availableUpdate != null) sp.loss else sp.accentSolid),
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                onCloseDrawer()
                                onOpenSearch()
                            },
                        shape = CircleShape,
                        color = sp.card2,
                        border = BorderStroke(0.7.dp, sp.border),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = "搜索",
                                tint = sp.label,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                // High-contrast circular Compose button (matching Claude bottom-right icon!)
                Surface(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .clickable {
                            onCloseDrawer()
                            onAddSubscription()
                        },
                    shape = CircleShape,
                    color = sp.pillBg,
                    shadowElevation = 2.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.EditNote,
                            contentDescription = "新建订阅",
                            tint = sp.pillText,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) sp.fill else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) sp.label else sp.label2,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) sp.label else sp.label.copy(alpha = 0.85f),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuickDrawerPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sp = LocalSubPulseColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = sp.card,
        border = BorderStroke(0.6.dp, sp.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = sp.label2, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = sp.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
