package dev.subpulse.app.data.sync

import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.PricePointDto
import dev.subpulse.app.domain.BillingEngine
import java.time.LocalDate

/** A form edits today's phase; future plans and recorded payments remain intact. */
internal fun applyPhaseForm(original: SubscriptionDto, form: SubscriptionDto, today: LocalDate): SubscriptionDto {
    val phases = original.phases ?: return if (original.price != form.price && original.currency == form.currency && original.cycle == form.cycle) {
        val date = BillingEngine.formatDate(today)
        if (original.start <= date && (original.end == null || date <= original.end)) {
            val history = original.priceHistory ?: listOf(PricePointDto(original.start, original.price))
            form.copy(priceHistory = (history.filter { it.from != date } + PricePointDto(date, form.price)).sortedBy { it.from })
        } else {
            val history = original.priceHistory?.let { h ->
                val latest = h.maxByOrNull { it.from }?.from
                h.map { if (it.from == latest) it.copy(amount = form.price) else it }
            }
            form.copy(priceHistory = history)
        }
    } else form
    if (phases.isEmpty()) return form
    val current = BillingEngine.currentPhase(original, today)
    val updated = phases.map { phase ->
        if (phase.start != current.start) phase else phase.copy(
            price = form.price, currency = form.currency, cycle = form.cycle,
            billing = form.billing, renewal = form.renewal, nextDue = form.nextDue,
            methodId = form.methodId, region = form.region, intro = form.intro, bundle = form.bundle,
            priceHistory = if (form.price == current.price) phase.priceHistory else phase.priceHistory?.let { history ->
                val latest = history.maxByOrNull { it.from }?.from
                history.map { if (it.from == latest) it.copy(amount = form.price) else it }
            },
        )
    }
    return form.copy(start = original.start, phases = updated)
}
