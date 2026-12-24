package dev.subpulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor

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

/** Crisp Web-aligned hairline card (.card) */
@Composable
fun SubPulseCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalSubPulseColors.current.card,
    borderColor: Color = LocalSubPulseColors.current.border,
    cornerRadius: Dp = 14.dp,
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
        border = BorderStroke(0.8.dp, borderColor),
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

/** Clean Web-aligned Top Toolbar with sidebar drawer toggle */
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
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onOpenDrawer) {
                Icon(
                    Icons.Rounded.Menu,
                    contentDescription = "打开侧边栏",
                    tint = sp.label,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = sp.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = sp.label2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                content = actions,
            )
        }
        HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
    }
}

/** Grouped Web-style settings / detail container (.group) */
@Composable
fun SectionGroup(
    title: String? = null,
    footer: String? = null,
    trailingHeader: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        SubPulseCard(content = content)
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

/** Single row inside SectionGroup matching Web .cell */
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            leading?.invoke()
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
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
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 14.dp),
                thickness = 0.6.dp,
                color = sp.sep,
            )
        }
    }
}

/** Crisp pill segmented control matching Web <Seg /> */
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
            .clip(RoundedCornerShape(10.dp))
            .background(sp.card2)
            .border(0.6.dp, sp.sep, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) sp.card else Color.Transparent)
                    .then(if (active) Modifier.border(0.6.dp, sp.border, RoundedCornerShape(7.dp)) else Modifier)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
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
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

/** Category-tinted rounded icon monogram matching Web SubIcon */
@Composable
fun SubAvatar(
    sub: SubscriptionDto,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val tint = categoryColor(sub.category)
    val glyph = rememberGlyph(sub)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(tint.copy(alpha = 0.14f))
            .border(0.6.dp, tint.copy(alpha = 0.25f), RoundedCornerShape(size * 0.28f)),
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
    SubPulseCard(modifier = modifier, cornerRadius = 12.dp) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
    SubPulseCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(sp.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = sp.accent, modifier = Modifier.size(24.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = sp.label)
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = sp.label2,
                lineHeight = 18.sp,
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
