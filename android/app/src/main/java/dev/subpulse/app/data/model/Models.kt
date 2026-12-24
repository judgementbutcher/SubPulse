package dev.subpulse.app.data.model

import kotlinx.serialization.Serializable

/**
 * Mirrors SubPulse shared/types.ts Cycle model including M2 keep-alive (day/week)
 * and multi-year (year 2/3/5/10) plans.
 */
@Serializable
data class CycleDto(
    val unit: String = "month", // "day" | "week" | "month" | "year" | "lifetime"
    val every: Int = 1,
)

@Serializable
data class IntroOfferDto(
    val price: Double,
    val until: String, // YYYY-MM-DD
)

@Serializable
data class PaymentDto(
    val date: String,
    val amount: Double,
    val kind: String? = null, // "charge" | "refund" | "adjust" | "failed"
    val note: String? = null,
    val methodId: String? = null,
)

@Serializable
data class ShareMemberDto(
    val id: String = "",
    val name: String = "",
    val personId: String? = null,
    val seats: Int = 1,
    val fee: Double? = null,
    val currency: String? = null,
    val since: String? = null,
    val until: String? = null,
    val note: String? = null,
)

@Serializable
data class ShareDto(
    val role: String = "owner", // "owner" | "member"
    val seats: Int? = null,
    val members: List<ShareMemberDto> = emptyList(),
)

@Serializable
data class ProxyDto(
    val forName: String = "",
    val personId: String? = null,
)

@Serializable
data class StopDto(
    val date: String? = null,
    val kind: String? = null,
    val reason: String? = null,
)

@Serializable
data class CategoryDefDto(
    val name: String,
    val color: String? = null,
    val icon: String? = null,
)

@Serializable
data class SubscriptionDto(
    val id: String,
    val name: String,
    val category: String = "Tools",
    val tags: List<String> = emptyList(),
    val price: Double = 0.0,
    val currency: String = "USD",
    val cycle: CycleDto = CycleDto(),
    val renewal: String? = null, // null (auto) | "manual"
    val billing: String? = null, // null (prepaid) | "postpaid"
    val start: String,
    val end: String? = null,
    val nextDue: String? = null,
    val status: String = "active", // "active" | "trial" | "paused" | "cancelled" | "terminated"
    val trialEnd: String? = null,
    val pausedAt: String? = null,
    val methodId: String? = null,
    val region: String? = null,
    val icon: String? = null,
    val url: String? = null,
    val manageUrl: String? = null,
    val datacenter: String? = null,
    val planToDrop: Boolean? = null,
    val remindDays: Int? = null,
    val remindSchedule: List<Int>? = null,
    val intro: IntroOfferDto? = null,
    val payments: List<PaymentDto>? = null,
    val share: ShareDto? = null,
    val proxy: ProxyDto? = null,
    val stop: StopDto? = null,
    val account: String? = null,
    val notes: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class PaymentMethodDto(
    val id: String,
    val name: String,
    val kind: String = "other", // "credit" | "debit" | "balance" | "giftcard" | "carrier" | "other"
    val currency: String = "USD",
    val balance: Double? = null,
    val balanceAsOf: String? = null,
    val balanceExpires: String? = null,
    val last4: String? = null,
    val color: String? = null,
    val region: String? = null,
    val bank: String? = null,
    val network: String? = null,
    val brand: String? = null,
    val notes: String? = null,
    val lowRunwayDays: Int? = null,
    val phone: String? = null,
    val url: String? = null,
)

@Serializable
data class SyncedSettingsDto(
    val baseCurrency: String = "USD",
    val collectCurrency: String? = null,
    val defaultMethodId: String? = null,
    val timezone: String = "UTC",
    val remindDays: Int = 3,
    val remindSchedule: List<Int>? = null,
    val notifyHour: Int = 9,
    val monthlyDigest: Boolean = true,
    val displayName: String = "",
    val weekStart: Int = 1,
    val gainColor: String = "green",
    val signedAmounts: Boolean = true,
    val upcomingDays: Int = 45,
    val categories: List<CategoryDefDto>? = null,
)

@Serializable
data class FxTableDto(
    val base: String = "USD",
    val rates: Map<String, Double> = emptyMap(),
    val fetchedAt: String = "",
)

@Serializable
data class SyncCookieDto(
    val gen: String,
    val seq: Long,
)
