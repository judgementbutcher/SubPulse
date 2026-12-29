package dev.subpulse.app.data.model

import kotlinx.serialization.Serializable

/**
 * Mirrors SubPulse shared/types.ts data models so Android preserves every field
 * synced from Web/Worker (phases, priceHistory, bonus, pauses, renewal rules,
 * bundle links, transfers, perks, resales, share members, people, fxHistory).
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
data class PricePointDto(
    val from: String,
    val amount: Double,
)

@Serializable
data class BonusDto(
    val from: String,
    val until: String,
)

@Serializable
data class PauseIntervalDto(
    val from: String,
    val to: String,
)

@Serializable
data class RenewalRuleDto(
    val from: String,
    val chargeLeadDays: Int = 0,
    val cancelLeadDays: Int = 0,
)

@Serializable
data class ContractDto(
    val start: String,
    val term: CycleDto = CycleDto("year", 1),
    val renew: String? = null, // null | "none"
    val noticeDays: Int? = null,
)

@Serializable
data class BundleLinkDto(
    val parentId: String,
    val follow: Boolean? = null, // null / true = follow parent; false = independent
)

@Serializable
data class SettledDto(
    val amount: Double,
    val currency: String,
)

@Serializable
data class FundingPartDto(
    val methodId: String,
    val amount: Double,
)

@Serializable
data class PaymentDto(
    val currency: String? = null,
    val date: String,
    val amount: Double,
    val kind: String? = null, // null (charge) | "refund" | "adjust" | "failed"
    val note: String? = null,
    val settled: SettledDto? = null,
    val methodId: String? = null,
    val funding: List<FundingPartDto>? = null,
    val serviceDate: String? = null,
    val periods: List<String>? = null,
)

@Serializable
data class TransferDto(
    val kind: String = "buy", // "buy" | "sell"
    val date: String,
    val amount: Double,
    val currency: String,
    val note: String? = null,
)

@Serializable
data class PerkDto(
    val id: String = "",
    val name: String = "",
    val icon: String? = null,
    val from: String? = null,
    val until: String? = null,
    val cycle: CycleDto? = null,
    val used: Boolean? = null,
    val linkedSubId: String? = null,
    val note: String? = null,
)

@Serializable
data class ResaleDto(
    val id: String = "",
    val date: String,
    val forDate: String? = null,
    val amount: Double,
    val currency: String,
    val item: String = "",
    val perkId: String? = null,
    val subId: String? = null,
    val note: String? = null,
)

@Serializable
data class MemberFeePointDto(
    val share: Double? = null,
    val from: String,
    val fee: Double,
    val currency: String,
    val billEvery: Int = 1,
)

@Serializable
data class ReceiptDto(
    val id: String = "",
    val date: String,
    val amount: Double,
    val currency: String,
    val periods: List<String> = emptyList(),
    val note: String? = null,
    val opening: Boolean? = null,
)

@Serializable
data class WaiverDto(
    val id: String = "",
    val date: String,
    val periods: List<String> = emptyList(),
    val note: String? = null,
)

@Serializable
data class LeaveRefundDto(
    val date: String,
    val amount: Double,
    val currency: String,
    val note: String? = null,
)

@Serializable
data class ShareMemberDto(
    val id: String = "",
    val personId: String? = null,
    val name: String = "",
    val share: Double = 0.0,
    val contactVia: String? = null,
    val contact: String? = null,
    val tg: String? = null,
    val source: String? = null,
    val account: String? = null,
    val exempt: Boolean? = null,
    val custom: Boolean? = null,
    val seats: Int = 1,
    val fee: Double? = null,
    val feeCurrency: String? = null,
    val currency: String? = null,
    val feeHistory: List<MemberFeePointDto>? = null,
    val billEvery: Int? = null,
    val firstPeriod: String? = null,
    val firstAmount: Double? = null,
    val joined: String? = null,
    val left: String? = null,
    // Legacy compatibility aliases
    val since: String? = null,
    val until: String? = null,
    val receipts: List<ReceiptDto>? = null,
    val waivers: List<WaiverDto>? = null,
    val leaveRefund: LeaveRefundDto? = null,
    val note: String? = null,
) {
    val effectiveJoined: String? get() = joined ?: since
    val effectiveLeft: String? get() = left ?: until
    val effectiveCurrency: String? get() = feeCurrency ?: currency
}

@Serializable
data class CarRuleDto(
    val billEvery: Int = 1,
    val fee: Double = 0.0,
    val currency: String = "CNY",
)

@Serializable
data class ShareDto(
    val role: String = "owner", // "owner" | "member"
    val seats: Int? = null,
    val members: List<ShareMemberDto> = emptyList(),
    val ownerName: String? = null,
    val since: String? = null,
    val collectFrom: String? = null,
    val rule: CarRuleDto? = null,
)

@Serializable
data class ProxyChargeDto(
    val charge: String,
    val amount: Double? = null,
    val currency: String? = null,
    val note: String? = null,
)

@Serializable
data class ProxyDto(
    val forName: String = "",
    val personId: String? = null,
    val contactVia: String? = null,
    val contact: String? = null,
    val note: String? = null,
    val receipts: List<ReceiptDto>? = null,
    val waivers: List<WaiverDto>? = null,
    val charged: List<ProxyChargeDto>? = null,
)

@Serializable
data class StopDto(
    val date: String? = null,
    val kind: String? = null, // "cancel" | "terminate"
    val paidThrough: String? = null,
    val pausedAt: String? = null,
    val reason: String? = null,
)

@Serializable
data class PhaseDto(
    val start: String,
    val billingStart: String? = null,
    val end: String? = null,
    val stop: StopDto? = null,
    val price: Double = 0.0,
    val currency: String = "USD",
    val cycle: CycleDto = CycleDto(),
    val billing: String? = null, // null | "postpaid"
    val renewal: String? = null, // null | "manual"
    val chargeLeadDays: Int? = null,
    val cancelLeadDays: Int? = null,
    val renewalHistory: List<RenewalRuleDto>? = null,
    val renewalOffsetDays: Int? = null,
    val contract: ContractDto? = null,
    val methodId: String? = null,
    val region: String? = null,
    val priceHistory: List<PricePointDto>? = null,
    val intro: IntroOfferDto? = null,
    val bonus: BonusDto? = null,
    val payments: List<PaymentDto>? = null,
    val nextDue: String? = null,
    val note: String? = null,
    val planned: Boolean? = null,
    val bundle: BundleLinkDto? = null,
    val included: Boolean? = null,
)

@Serializable
data class CategoryDefDto(
    val name: String,
    val color: String? = null,
    val icon: String? = null,
    val preset: String? = null,
)

@Serializable
data class PersonDto(
    val id: String,
    val name: String,
    val contactVia: String? = null,
    val contact: String? = null,
    val note: String? = null,
    val color: String? = null,
    val avatar: String? = null,
    val createdAt: String? = null,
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
    val settlement: String? = null, // null | "separate"
    val settledBefore: String? = null,
    val start: String,
    val billingStart: String? = null,
    val estimateFrom: String? = null,
    val end: String? = null,
    val expires: String? = null,
    val nextDue: String? = null,
    val status: String = "active", // "active" | "trial" | "paused" | "cancelled" | "terminated"
    val trialEnd: String? = null,
    val pausedAt: String? = null,
    val pauses: List<PauseIntervalDto>? = null,
    val chargeLeadDays: Int? = null,
    val cancelLeadDays: Int? = null,
    val renewalHistory: List<RenewalRuleDto>? = null,
    val renewalOffsetDays: Int? = null,
    val contract: ContractDto? = null,
    val methodId: String? = null,
    val region: String? = null,
    val icon: String? = null,
    val url: String? = null,
    val manageUrl: String? = null,
    val datacenter: String? = null,
    val planToDrop: Boolean? = null,
    val remindDays: Int? = null,
    val remindSchedule: List<Int>? = null,
    val priceHistory: List<PricePointDto>? = null,
    val intro: IntroOfferDto? = null,
    val bonus: BonusDto? = null,
    val payments: List<PaymentDto>? = null,
    val phases: List<PhaseDto>? = null,
    val planned: Boolean? = null,
    val bundle: BundleLinkDto? = null,
    val included: Boolean? = null,
    val share: ShareDto? = null,
    val proxy: ProxyDto? = null,
    val stop: StopDto? = null,
    val transfers: List<TransferDto>? = null,
    val perks: List<PerkDto>? = null,
    val resales: List<ResaleDto>? = null,
    val account: String? = null,
    val notes: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class TopUpDto(
    val date: String = "",
    val amount: Double = 0.0,
    val cost: Double? = null,
    val costCurrency: String? = null,
    val note: String? = null,
)

@Serializable
data class PaymentMethodDto(
    val id: String,
    val name: String,
    val kind: String = "other", // "credit" | "debit" | "balance" | "giftcard" | "carrier" | "phone" | "appstore" | "googleplay" | "other"
    val currency: String = "USD",
    val balance: Double? = null,
    val balanceAsOf: String? = null,
    val balanceExpires: String? = null,
    val topUps: List<TopUpDto>? = null,
    val last4: String? = null,
    val color: String? = null,
    val region: String? = null,
    val bank: String? = null,
    val network: String? = null,
    val brand: String? = null,
    val logo: String? = null,
    val logoWide: Boolean? = null,
    val cashback: Double? = null,
    val notes: String? = null,
    val lowRunwayDays: Int? = null,
    val phone: String? = null,
    val url: String? = null,
    val order: Int? = null,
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
    val avatar: String? = null,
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

typealias FxHistoryMap = Map<String, Map<String, Double>>

@Serializable
data class SyncCookieDto(
    val gen: String,
    val seq: Long,
)
