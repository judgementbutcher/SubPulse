package dev.subpulse.app.domain

import dev.subpulse.app.data.model.PaymentMethodDto
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal fun walletWebsite(raw: String): String? {
    val url = raw.trim().toHttpUrlOrNull() ?: return null
    return url.takeIf { it.username.isEmpty() && it.password.isEmpty() }?.toString()
}

internal fun walletNumber(value: Double): String =
    java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

internal fun walletInputError(balance: String, cashback: String): String? = when {
    balance.isNotBlank() && balance.trim().toDoubleOrNull()?.isFinite() != true -> "请输入有效的余额"
    cashback.isNotBlank() && cashback.trim().toDoubleOrNull()?.let { it.isFinite() && it >= 0 } != true ->
        "返现比例必须是非负数字"
    else -> null
}

internal fun calibrationDate(previous: PaymentMethodDto?, balance: Double?, picked: String?, today: String): String? =
    when {
        balance == null -> null
        !picked.isNullOrBlank() -> picked
        previous?.balance == balance -> previous?.balanceAsOf
        else -> today
    }
