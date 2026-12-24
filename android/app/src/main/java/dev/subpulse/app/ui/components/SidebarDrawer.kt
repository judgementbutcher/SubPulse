package dev.subpulse.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MenuOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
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
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import java.time.LocalDate

enum class NavRoute(val label: String, val icon: ImageVector) {
    OVERVIEW("概览", Icons.Rounded.Dashboard),
    LIST("订阅", Icons.Rounded.FormatListBulleted),
    CALENDAR("日历", Icons.Rounded.CalendarMonth),
    REPORT("报告", Icons.Rounded.BarChart),
    WALLET("钱包", Icons.Rounded.AccountBalanceWallet),
    FAMILY("合租", Icons.Rounded.Groups),
    SETTINGS("设置", Icons.Rounded.Settings),
}

/**
 * Collapsible Sidebar Drawer aligned 1:1 with Web's Sidebar (app/src/App.tsx):
 * - Brand header + sync status + collapse button
 * - Quick actions: New subscription, Search palette
 * - Core navigation items
 * - Scrollable "即将扣款" (Upcoming) list right inside the drawer
 * - Footer: Currency mode, Theme switcher, Privacy mask, Settings
 */
@Composable
fun SubPulseSidebarContent(
    currentRoute: NavRoute,
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    isPaired: Boolean,
    pendingOutboxCount: Int,
    themeMode: String,
    showOriginalCurrency: Boolean,
    hideAmounts: Boolean,
    onSelectRoute: (NavRoute) -> Unit,
    onAddSubscription: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
    onToggleCurrencyMode: () -> Unit,
    onCycleTheme: () -> Unit,
    onToggleMask: () -> Unit,
    onCloseDrawer: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = LocalDate.now()
    val horizonDays = settings.upcomingDays.coerceIn(7, 180)
    val upcoming = subs
        .filter { BillingEngine.isActive(it) }
        .mapNotNull { sub ->
            val due = BillingEngine.nextDueDate(sub, today) ?: return@mapNotNull null
            val days = BillingEngine.daysUntil(due, today)
            if (days <= horizonDays) Triple(sub, due, days) else null
        }
        .sortedBy { it.second }
        .take(10)

    ModalDrawerSheet(
        modifier = Modifier.width(288.dp),
        drawerContainerColor = sp.sidebar,
        drawerContentColor = sp.label,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            // Top Brand Row matching Web .sb-top
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 2.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SubPulseLogoMark(size = 28.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "SubPulse",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = sp.label,
                )
                Spacer(Modifier.width(6.dp))
                if (!isPaired) {
                    StatusPill("离线", sp.orange, sp.orangeSoft)
                } else if (pendingOutboxCount > 0) {
                    StatusPill("待同步 $pendingOutboxCount", sp.accent, sp.accentSoft)
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Rounded.MenuOpen,
                        contentDescription = "收起侧边栏",
                        tint = sp.label2,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Quick Actions matching Web Sidebar top buttons
            SidebarActionItem(
                icon = Icons.Rounded.Add,
                label = "新建订阅",
                accentTint = true,
                onClick = {
                    onCloseDrawer()
                    onAddSubscription()
                },
            )
            Spacer(Modifier.height(2.dp))
            SidebarActionItem(
                icon = Icons.Rounded.Search,
                label = "搜索",
                trailingText = "快速跳转",
                onClick = {
                    onCloseDrawer()
                    onOpenSearch()
                },
            )

            Spacer(Modifier.height(10.dp))

            // Core Navigation Modules
            listOf(
                NavRoute.OVERVIEW,
                NavRoute.LIST,
                NavRoute.CALENDAR,
                NavRoute.REPORT,
                NavRoute.WALLET,
                NavRoute.FAMILY,
            ).forEach { route ->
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

            // Scrollable Upcoming Charges section matching Web .side-recent
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (upcoming.isNotEmpty()) {
                    Text(
                        text = "即将扣款",
                        style = MaterialTheme.typography.labelSmall,
                        color = sp.label3,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                    upcoming.forEach { (sub, _, days) ->
                        val urgent = days <= 3 || sub.planToDrop == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onCloseDrawer()
                                    onOpenDetail(sub)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SubAvatar(sub = sub, size = 20.dp)
                            Spacer(Modifier.width(9.dp))
                            Text(
                                text = sub.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = sp.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = BillingEngine.relativeDueLabel(days),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (urgent) sp.loss else sp.label3,
                                fontWeight = if (urgent) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }

            // Sidebar Footer matching Web .side-foot
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                thickness = 0.6.dp,
                color = sp.sep,
            )

            SidebarActionItem(
                icon = Icons.Rounded.CurrencyExchange,
                label = "货币显示",
                trailingText = if (showOriginalCurrency) "原币" else settings.baseCurrency,
                onClick = onToggleCurrencyMode,
            )
            SidebarActionItem(
                icon = when (themeMode) {
                    "light" -> Icons.Rounded.LightMode
                    "dark" -> Icons.Rounded.DarkMode
                    else -> Icons.Rounded.SettingsBrightness
                },
                label = "主题",
                trailingText = when (themeMode) {
                    "light" -> "亮色"
                    "dark" -> "暗色"
                    else -> "跟随系统"
                },
                onClick = onCycleTheme,
            )
            SidebarActionItem(
                icon = if (hideAmounts) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                label = "隐私打码",
                trailingText = if (hideAmounts) "已隐藏" else "显示",
                onClick = onToggleMask,
            )
            SidebarNavItem(
                icon = NavRoute.SETTINGS.icon,
                label = NavRoute.SETTINGS.label,
                active = currentRoute == NavRoute.SETTINGS,
                showDot = !isPaired,
                onClick = {
                    onSelectRoute(NavRoute.SETTINGS)
                    onCloseDrawer()
                },
            )
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    showDot: Boolean = false,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) sp.fill else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) sp.label else sp.label2,
            modifier = Modifier.size(19.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) sp.label else sp.label2,
            modifier = Modifier.weight(1f),
        )
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(sp.accentSolid),
            )
        }
    }
}

@Composable
private fun SidebarActionItem(
    icon: ImageVector,
    label: String,
    trailingText: String? = null,
    accentTint: Boolean = false,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .then(
                if (accentTint) Modifier
                    .background(sp.accentSoft)
                    .border(0.6.dp, sp.accent.copy(alpha = 0.25f), RoundedCornerShape(9.dp))
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (accentTint) sp.accent else sp.label2,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (accentTint) FontWeight.SemiBold else FontWeight.Normal,
            color = if (accentTint) sp.accent else sp.label,
            modifier = Modifier.weight(1f),
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelSmall,
                color = sp.label3,
            )
        }
    }
}
