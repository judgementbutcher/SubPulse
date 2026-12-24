package dev.subpulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.domain.BillingEngine

/**
 * High-fidelity payment card face aligned 1:1 with Web `app/src/components/PayCardFace.tsx`:
 * - Exact ISO/IEC 7810 ID-1 aspect ratio (1.586:1), 18dp radius, metallic radial sheen
 * - Bank cards (debit/credit/crypto): bank SVG logo (server-cached), ISO 7816 champagne-gold EMV chip, network SVG mark
 * - Platform brands (WeChat/Alipay/PayPal): authentic brand colors + rotated oversized faded watermark
 * - App Store: brushed white titanium Apple Card aesthetic + flag badge
 * - SIM / phone: light card with authentic 3-cut Mini/Micro/Nano SIM tray outlines + gold chip
 */
@Composable
fun PayCardFace(
    method: PaymentMethodDto,
    label: String,
    value: String,
    right: String,
    rightSub: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val serverUrl = LocalServerUrl.current
    val brand = WalletBrandCatalog.brandOf(method)
    val isSim = WalletBrandCatalog.isSim(method)
    val isApple = brand == "appstore"
    val isLight = WalletBrandCatalog.isLightFace(method)
    val bankCode = WalletBrandCatalog.bankOf(method)
    val regionCode = WalletBrandCatalog.methodRegion(method)

    val brandSvgPath = brand?.let { "brands/$it.svg" }
    val networkSvgPath = method.network?.lowercase()?.takeIf { it.isNotBlank() }?.let { "networks/$it.svg" }
    val bankSvgUrl = bankCode?.let { "/banks/$it-rect.svg" }

    val brandBmp = rememberAssetSvgBitmap(brandSvgPath, 220)
    val networkBmp = rememberAssetSvgBitmap(networkSvgPath, 160)
    val customLogoBmp = rememberServerAssetBitmap(method.logo?.takeIf { it.isNotBlank() }, serverUrl)
    val bankBmp = rememberServerAssetBitmap(if (brand == null && method.logo.isNullOrBlank()) bankSvgUrl else null, serverUrl)

    val shape = RoundedCornerShape(18.dp)
    val textColor = if (isLight) Color(0xFF1D1D1F) else Color.White
    val subColor = if (isLight) Color(0xFF5B6676) else Color.White.copy(alpha = 0.85f)
    val borderColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.06f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.586f)
            .shadow(elevation = if (isLight) 6.dp else 10.dp, shape = shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(shape)
            .background(WalletBrandCatalog.cardBrush(method))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        // Subtle specular sheen matching `.paycard::before`
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (isApple) {
                drawRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.25f to Color.Transparent,
                            0.45f to Color.White.copy(alpha = 0.65f),
                            0.65f to Color.Transparent,
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height * 0.8f),
                    ),
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            if (isSim) Color(0xFFFAC400).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.26f),
                            Color.Transparent,
                        ),
                        center = if (isSim) Offset(0f, size.height) else Offset(size.width * 1.05f, -size.height * 0.12f),
                        radius = size.width * 0.82f,
                    ),
                )
            }
        }

        // Hairline card rim
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(0.75.dp, borderColor),
        ) {}

        // Background oversized rotated watermark for platform cards (WeChat / Alipay / PayPal / custom)
        if (!isSim && !isApple) {
            val watermark = customLogoBmp ?: brandBmp
            if (watermark != null) {
                Image(
                    bitmap = watermark,
                    contentDescription = null,
                    colorFilter = if (customLogoBmp == null && brand in setOf("wechat", "alipay", "paypal")) {
                        ColorFilter.tint(Color.White)
                    } else null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(165.dp)
                        .align(Alignment.BottomEnd)
                        .offset(x = 24.dp, y = 42.dp)
                        .rotate(-16f)
                        .alpha(0.16f),
                )
            }
        }

        // SIM 3-cut tray on right side
        if (isSim) {
            SimTrayCutout(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 22.dp)
                    .width(92.dp)
                    .height(56.dp),
            )
        }

        // Foreground card layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top Row
            when {
                isSim -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = method.name.split(" ").firstOrNull().orEmpty().ifBlank { "SIM" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            maxLines = 1,
                        )
                        regionCode?.let { cc ->
                            Text(BillingEngine.countryFlag(cc), fontSize = 18.sp)
                        }
                    }
                    Column(modifier = Modifier.fillMaxWidth(0.55f)) {
                        Text(
                            text = method.name.ifBlank { "新的支付方式" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val simSub = buildString {
                            regionCode?.let { append(BillingEngine.countryFlag(it)).append(' ') }
                            append(
                                if (!method.phone.isNullOrBlank()) WalletBrandCatalog.fmtPhone(method.phone)
                                else "${BillingEngine.methodKindLabelZh(method.kind)} ${method.currency}",
                            )
                        }
                        Text(simSub, style = MaterialTheme.typography.bodySmall, color = subColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                isApple -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (brandBmp != null) {
                                Image(
                                    bitmap = brandBmp,
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(Color(0xFF8E8E93)),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                            Text(
                                text = method.name.ifBlank { "新的支付方式" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF48484A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        regionCode?.let { cc ->
                            Text(BillingEngine.countryFlag(cc), fontSize = 20.sp)
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        ) {
                            // Logo badge (custom > platform brand > bank > monogram fallback)
                            val fgLogo = customLogoBmp ?: brandBmp ?: bankBmp
                            if (fgLogo != null) {
                                val isWide = method.logoWide == true
                                Image(
                                    bitmap = fgLogo,
                                    contentDescription = null,
                                    colorFilter = if (customLogoBmp == null && brand in setOf("wechat", "alipay", "paypal")) {
                                        ColorFilter.tint(Color.White)
                                    } else null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(width = if (isWide) 60.dp else 32.dp, height = if (isWide) 24.dp else 32.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                            } else {
                                Surface(
                                    modifier = Modifier.size(32.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.18f),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = method.name.trim().take(1).uppercase().ifBlank { "卡" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = textColor,
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = method.name.ifBlank { "新的支付方式" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.5.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = buildList {
                                    add(BillingEngine.methodKindLabelZh(method.kind))
                                    if (!method.network.isNullOrBlank()) add(method.currency)
                                    method.region?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
                                    method.cashback?.takeIf { it > 0 }?.let { add("返 ${BillingEngine.trimZero(it)}%") }
                                }.joinToString(" ")
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = subColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Right badge: card network mark SVG OR currency pill
                        if (networkBmp != null) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = Color.White,
                                shadowElevation = 1.dp,
                            ) {
                                Image(
                                    bitmap = networkBmp,
                                    contentDescription = WalletBrandCatalog.networkLabel(method.network),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .height(24.dp)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = method.currency,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                                    color = textColor.copy(alpha = 0.9f),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    // Gold EMV chip for bank/credit/crypto cards
                    if (method.kind.lowercase() in WalletBrandCatalog.CARD_KINDS) {
                        EmvChip(modifier = Modifier.padding(top = 2.dp))
                    } else {
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            // Bottom Footer Row (exact Web `.pc-foot`)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    if (label.isNotBlank()) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = subColor,
                        )
                    }
                    if (value.isNotBlank()) {
                        Text(
                            text = value,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 23.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (isSim) Color(0xFF0D2F80) else textColor,
                            maxLines = 1,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    if (right.isNotBlank()) {
                        Text(
                            text = right,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = subColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (rightSub.isNotBlank()) {
                        Text(
                            text = rightSub,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** ISO 7816 Champagne-Gold EMV Chip rendered sharply via Canvas. */
@Composable
fun EmvChip(
    width: Dp = 40.dp,
    height: Dp = 30.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val w = size.width
        val h = size.height
        val r = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        // Brushed metallic gold body
        drawRoundRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0f to Color(0xFFE3D2A6),
                    0.26f to Color(0xFFF7EED6),
                    0.56f to Color(0xFFB9A06A),
                    0.78f to Color(0xFFE3D2A6),
                    1f to Color(0xFFAD935D),
                ),
                start = Offset.Zero,
                end = Offset(w, h),
            ),
            cornerRadius = r,
        )
        val lineColor = Color(0xFF6F5A32).copy(alpha = 0.85f)
        val hiColor = Color(0xFFFBF4E2).copy(alpha = 0.7f)
        val sw = 0.9.dp.toPx()
        // Outer vertical contact splits
        val lx = w * 0.34f
        val rx = w * 0.66f
        val y1 = h * 0.30f
        val y2 = h * 0.68f
        val yMid = h * 0.24f

        drawLine(lineColor, Offset(lx, 0f), Offset(lx, h), sw)
        drawLine(hiColor, Offset(lx + sw * 0.7f, 0f), Offset(lx + sw * 0.7f, h), sw * 0.6f)
        drawLine(lineColor, Offset(rx, 0f), Offset(rx, h), sw)
        drawLine(hiColor, Offset(rx + sw * 0.7f, 0f), Offset(rx + sw * 0.7f, h), sw * 0.6f)

        drawLine(lineColor, Offset(0f, y1), Offset(lx, y1), sw)
        drawLine(lineColor, Offset(0f, y2), Offset(lx, y2), sw)
        drawLine(lineColor, Offset(rx, y1), Offset(w, y1), sw)
        drawLine(lineColor, Offset(rx, y2), Offset(w, y2), sw)
        drawLine(lineColor, Offset(lx, yMid), Offset(rx, yMid), sw)

        // Chamfered center shield
        val shield = Path().apply {
            moveTo(lx + w * 0.08f, yMid)
            lineTo(rx - w * 0.08f, yMid)
            lineTo(rx, yMid + h * 0.12f)
            lineTo(rx, h)
            lineTo(lx, h)
            lineTo(lx, yMid + h * 0.12f)
            close()
        }
        drawPath(shield, color = lineColor, style = Stroke(width = sw, join = StrokeJoin.Round))

        // Crisp beveled border
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFBF4E2), Color(0xFF7A6337))),
            cornerRadius = r,
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

/** Authentic 3-cut Mini/Micro/Nano SIM tray cutout lines for phone/SIM payment cards. */
@Composable
private fun SimTrayCutout(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sx = size.width / 25f
            val sy = size.height / 15f
            val cutColor = Color(0xFF8C96A5).copy(alpha = 0.55f)
            val scoreColor = Color(0xFFA0AABB).copy(alpha = 0.4f)
            // Mini SIM outline
            val mini = Path().apply {
                moveTo(0f, 1f * sy)
                lineTo(1f * sx, 0f)
                lineTo(22f * sx, 0f)
                lineTo(25f * sx, 3f * sy)
                lineTo(25f * sx, 14f * sy)
                lineTo(24f * sx, 15f * sy)
                lineTo(1f * sx, 15f * sy)
                lineTo(0f, 14f * sy)
                close()
            }
            drawPath(mini, color = cutColor, style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round))
            // Micro SIM score
            val micro = Path().apply {
                moveTo(1.5f * sx, 2.3f * sy)
                lineTo(2.3f * sx, 1.5f * sy)
                lineTo(14f * sx, 1.5f * sy)
                lineTo(16.5f * sx, 4f * sy)
                lineTo(16.5f * sx, 12.7f * sy)
                lineTo(15.7f * sx, 13.5f * sy)
                lineTo(2.3f * sx, 13.5f * sy)
                lineTo(1.5f * sx, 12.7f * sy)
                close()
            }
            drawPath(micro, color = scoreColor, style = Stroke(width = 0.8.dp.toPx()))
            // Nano SIM score
            val nano = Path().apply {
                moveTo(2.85f * sx, 3.6f * sy)
                lineTo(3.35f * sx, 3.1f * sy)
                lineTo(13.5f * sx, 3.1f * sy)
                lineTo(15.15f * sx, 4.75f * sy)
                lineTo(15.15f * sx, 11.4f * sy)
                lineTo(14.65f * sx, 11.9f * sy)
                lineTo(3.35f * sx, 11.9f * sy)
                lineTo(2.85f * sx, 11.4f * sy)
                close()
            }
            drawPath(nano, color = scoreColor, style = Stroke(width = 0.7.dp.toPx()))
        }
        EmvChip(
            width = 30.dp,
            height = 22.dp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 19.dp),
        )
    }
}

/** Small rounded method mark icon used in lists & sheets (matching Web MethodMark). */
@Composable
fun MethodMarkIcon(
    method: PaymentMethodDto,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier,
) {
    val serverUrl = LocalServerUrl.current
    val brand = WalletBrandCatalog.brandOf(method)
    val bankCode = WalletBrandCatalog.bankOf(method)
    val brandBmp = rememberAssetSvgBitmap(brand?.let { "brands/$it.svg" }, 128)
    val customBmp = rememberServerAssetBitmap(method.logo?.takeIf { it.isNotBlank() }, serverUrl)
    val bankBmp = rememberServerAssetBitmap(if (brand == null && method.logo.isNullOrBlank()) bankCode?.let { "/banks/$it-rect.svg" } else null, serverUrl)
    val bmp = customBmp ?: brandBmp ?: bankBmp

    val bg = when (brand) {
        "wechat" -> Color(0xFF07C160)
        "alipay" -> Color(0xFF1677FF)
        "paypal" -> Color(0xFF003087)
        "appstore" -> Color(0xFF0A84FF)
        else -> Color(0xFF2C2C30)
    }
    val tintWhite = customBmp == null && brand in setOf("wechat", "alipay", "paypal", "appstore")

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(size * 0.28f),
        color = if (bmp != null && !tintWhite) Color.White else bg,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = method.name,
                    colorFilter = if (tintWhite) ColorFilter.tint(Color.White) else null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (tintWhite) size * 0.18f else 0.dp),
                )
            } else {
                Text(
                    text = method.name.trim().take(1).uppercase().ifBlank { "卡" },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }
}
