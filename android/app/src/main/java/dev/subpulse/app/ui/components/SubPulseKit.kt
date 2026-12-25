package dev.subpulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor

/** Current paired server URL for resolving relative subscription icon paths. */
val LocalServerUrl = compositionLocalOf<String?> { null }

/** Current paired sync bearer token for authenticated favicon/img proxy & assistant API calls. */
val LocalSyncToken = compositionLocalOf<String?> { null }

/**
 * Redacts the user's private server domain/URL for on-screen display while keeping
 * transport security context (HTTPS/HTTP).
 */
fun maskServerEndpoint(url: String?): String {
    val trimmed = url?.trim().orEmpty()
    if (trimmed.isEmpty()) return "未绑定服务器"
    return when {
        trimmed.startsWith("https://", ignoreCase = true) -> "私有服务器（HTTPS · 已脱敏）"
        trimmed.startsWith("http://", ignoreCase = true) -> "私有服务器（HTTP · 已脱敏）"
        else -> "私有服务器（已脱敏）"
    }
}

/** Exact vector render of app/public/icons/logo.svg */
@Composable
fun SubPulseLogoMark(
    size: Dp = 32.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = w / 512f
        val corner = 116f * s

        drawRoundRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0f to Color(0xFF4F46E5),
                    0.55f to Color(0xFF6366F1),
                    1f to Color(0xFF0EA5E9),
                ),
                start = Offset(48f * s, 32f * s),
                end = Offset(464f * s, 480f * s),
            ),
            cornerRadius = CornerRadius(corner, corner),
            size = Size(w, h),
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                startY = 0f,
                endY = 260f * s,
            ),
            cornerRadius = CornerRadius(corner, corner),
            size = Size(w, h * 0.5f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = 154f * s,
            center = Offset(256f * s, 256f * s),
            style = Stroke(width = 20f * s),
        )
        val path = Path().apply {
            moveTo(112f * s, 268f * s)
            lineTo(178f * s, 268f * s)
            lineTo(214f * s, 176f * s)
            lineTo(264f * s, 342f * s)
            lineTo(308f * s, 230f * s)
            lineTo(338f * s, 268f * s)
            lineTo(400f * s, 268f * s)
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = 34f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawCircle(
            color = Color.White,
            radius = 23f * s,
            center = Offset(400f * s, 268f * s),
        )
        drawCircle(
            color = Color(0xFF38BDF8),
            radius = 15f * s,
            center = Offset(400f * s, 268f * s),
        )
    }
}

/** Claude-style circular icon button (42dp warm surface circle) */
@Composable
fun CircleActionButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    containerColor: Color = LocalSubPulseColors.current.card2,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Surface(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(0.6.dp, sp.border),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/** Claude-style two-bar asymmetric sidebar menu glyph */
@Composable
fun ClaudeMenuGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(18.dp)) {
        val stroke = 2.dp.toPx()
        drawLine(
            color = tint,
            start = Offset(2.dp.toPx(), 6.dp.toPx()),
            end = Offset(16.dp.toPx(), 6.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(2.dp.toPx(), 12.dp.toPx()),
            end = Offset(11.dp.toPx(), 12.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/** Tactile Claude-style high-contrast pill CTA button */
@Composable
fun PrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    val sp = LocalSubPulseColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(999.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = sp.pillBg,
            contentColor = sp.pillText,
        ),
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Crisp tactile rounded card (.card + Claude surface softness) */
@Composable
fun SubPulseCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalSubPulseColors.current.card,
    borderColor: Color = LocalSubPulseColors.current.border,
    cornerRadius: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = containerColor,
        border = BorderStroke(0.7.dp, borderColor),
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

/**
 * Claude-inspired editorial Top Bar:
 * - Circular tactile menu button on top-left
 * - Pill/circle action buttons on top-right
 * - Large bold editorial page title directly below with clean breathing space
 */
@Composable
fun SubPulseTopBar(
    title: String,
    subtitle: String? = null,
    onOpenDrawer: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val sp = LocalSubPulseColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(sp.bg)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CircleActionButton(onClick = onOpenDrawer) {
                ClaudeMenuGlyph(tint = sp.label)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = actions,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 27.sp),
                color = sp.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = sp.label2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Grouped tactile settings / detail container (Claude Settings style) */
@Composable
fun SectionGroup(
    title: String? = null,
    footer: String? = null,
    trailingHeader: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!title.isNullOrBlank() || trailingHeader != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = sp.label2,
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                trailingHeader?.invoke()
            }
        }
        SubPulseCard(cornerRadius = 18.dp, content = content)
        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = sp.label3,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

/** Generous row inside SectionGroup (Claude Settings cell feel) */
@Composable
fun GroupCell(
    label: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    valueText: String? = null,
    valueColor: Color? = null,
    showChevron: Boolean = false,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val sp = LocalSubPulseColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading?.invoke()
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = sp.label,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = sp.label2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else {
                if (!valueText.isNullOrBlank()) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = valueColor ?: sp.label2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showChevron) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = sp.label3,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.6.dp,
                color = sp.sep,
            )
        }
    }
}

/** Crisp pill segmented control matching Web <Seg /> & Screenshot 3 */
@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sp = LocalSubPulseColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(sp.card2)
            .border(0.6.dp, sp.border, RoundedCornerShape(999.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) sp.card else Color.Transparent)
                    .then(if (active) Modifier.border(0.6.dp, sp.border, RoundedCornerShape(999.dp)) else Modifier)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) sp.label else sp.label2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/**
 * Subscription icon tile matching Web Screenshots 2 & 3:
 * - Loads real synced / uploaded / remote favicon into a crisp white rounded-square tile
 * - Falls back to emoji or category-tinted monogram offline
 */
@Composable
fun SubAvatar(
    sub: SubscriptionDto,
    size: Dp = 38.dp,
    whiteTile: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val serverUrl = LocalServerUrl.current
    val bmp = rememberSubIconBitmap(sub, serverUrl)
    val tint = categoryColor(sub.category)
    val radius = RoundedCornerShape(size * 0.26f)

    if (bmp != null) {
        Box(
            modifier = modifier
                .size(size)
                .clip(radius)
                .background(Color.White)
                .padding((size.value * 0.10f).dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bmp,
                contentDescription = sub.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        val glyph = rememberGlyph(sub)
        Box(
            modifier = modifier
                .size(size)
                .clip(radius)
                .background(if (whiteTile) Color.White else tint.copy(alpha = 0.16f))
                .border(
                    0.6.dp,
                    if (whiteTile) Color.White.copy(alpha = 0.8f) else tint.copy(alpha = 0.28f),
                    radius,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = glyph,
                color = tint,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.44f).sp,
                maxLines = 1,
            )
        }
    }
}

private fun rememberGlyph(sub: SubscriptionDto): String {
    val icon = sub.icon?.trim().orEmpty()
    if (icon.isNotEmpty() && !icon.startsWith("http") && !icon.startsWith("/") && !icon.startsWith("data:") && icon.length <= 4) {
        return icon
    }
    return sub.name.trim().take(1).uppercase().ifEmpty { "S" }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    sub: String? = null,
    valueColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    val sp = LocalSubPulseColors.current
    SubPulseCard(modifier = modifier, cornerRadius = 14.dp) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = sp.label2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = valueColor ?: sp.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!sub.isNullOrBlank()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = sp.label3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val sp = LocalSubPulseColors.current
    SubPulseCard(cornerRadius = 22.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 38.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(sp.card2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = sp.accent, modifier = Modifier.size(28.dp))
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = sp.label)
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = sp.label2,
                lineHeight = 20.sp,
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(4.dp))
                PrimaryPillButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

/**
 * Clean Web-style right-aligned dropdown picker pill (`CNY ⇅`, `每月 ⇅`, `概览 ⇅`) matching Web Settings & Editor.
 */
@Composable
fun PickerPill(
    text: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val sp = LocalSubPulseColors.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = sp.card2,
        border = BorderStroke(0.7.dp, sp.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            leading?.invoke()
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = sp.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                Icons.Rounded.UnfoldMore,
                contentDescription = null,
                tint = sp.label3,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

data class PickerOption<T>(
    val value: T,
    val label: String,
    val subtitle: String? = null,
    val leadingText: String? = null,
    val dotColor: Color? = null,
)

/**
 * Reusable searchable BottomSheet option picker used across Settings, Editor, Overview & Report.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> OptionPickerSheet(
    title: String,
    options: List<PickerOption<T>>,
    selected: T,
    searchable: Boolean = false,
    searchPlaceholder: String = "搜索...",
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(options, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) options
        else options.filter {
            it.label.lowercase().contains(q) ||
                it.subtitle.orEmpty().lowercase().contains(q) ||
                it.leadingText.orEmpty().lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sp.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
            if (searchable) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(searchPlaceholder) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = sp.label3) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(filtered) { opt ->
                    val isSelected = opt.value == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) sp.accentSoft else Color.Transparent)
                            .clickable {
                                onSelect(opt.value)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (opt.dotColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(opt.dotColor),
                            )
                        }
                        if (!opt.leadingText.isNullOrBlank()) {
                            Text(opt.leadingText, style = MaterialTheme.typography.titleSmall)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) sp.accent else sp.label,
                            )
                            if (!opt.subtitle.isNullOrBlank()) {
                                Text(
                                    text = opt.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sp.label2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = sp.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact pill segmented toggle (used inline inside Editor rows, e.g. 先付费|后付费, 自动续订|手动续订).
 */
@Composable
fun <T> CompactSegmentedToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sp = LocalSubPulseColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(sp.card2)
            .border(0.6.dp, sp.border, RoundedCornerShape(999.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) sp.card else Color.Transparent)
                    .then(if (active) Modifier.border(0.6.dp, sp.border, RoundedCornerShape(999.dp)) else Modifier)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) sp.label else sp.label2,
                    maxLines = 1,
                )
            }
        }
    }
}
