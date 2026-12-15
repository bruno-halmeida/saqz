package br.com.saqz.subscriptions.application

import br.com.saqz.sharedkernel.subscription.SubscriptionLimits
import br.com.saqz.subscriptions.domain.Plan
import br.com.saqz.subscriptions.domain.OrganizerTrial
import java.util.UUID
import java.time.Clock

fun interface SubscriptionPlanLookup {
    fun findEntitlingPlan(ownerId: UUID): EntitlingSubscription?
    fun findPendingCheckoutPlan(ownerId: UUID): Plan? = null
}

data class EntitlingSubscription(
    val plan: Plan,
    val pendingPlan: Plan? = null,
)

class SubscriptionLimitsAdapter(
    private val lookup: SubscriptionPlanLookup,
    private val trials: OrganizerTrialRepository?,
    private val clock: Clock,
) : SubscriptionLimits {
    constructor(lookup: SubscriptionPlanLookup) : this(lookup, null, Clock.systemUTC())

    override fun groupLimitFor(ownerId: UUID): Int? = effectiveLimit(ownerId) { it.maxGroups }

    override fun athleteLimitFor(ownerId: UUID): Int? = effectiveLimit(ownerId) { it.maxAthletes }

    /**
     * Só o Titular tem limite semanal. Sem plano nem teste não é `0`: quem barra o dono sem plano é a escrita do
     * grupo; aqui só vale o plano. Como grupos e atletas, a troca pendente para o Titular já vale.
     */
    override fun weeklyGameLimitFor(ownerId: UUID): Int? {
        val selector: (Plan) -> Int? = { it.maxGamesPerWeek }
        val subscription = lookup.findEntitlingPlan(ownerId)
            ?: return if (trials?.find(ownerId)?.isActiveAt(clock.instant()) == true) {
                moreRestrictive(selector(OrganizerTrial.plan), lookup.findPendingCheckoutPlan(ownerId)?.let(selector))
            } else null
        return moreRestrictive(selector(subscription.plan), subscription.pendingPlan?.let(selector))
    }

    private fun effectiveLimit(ownerId: UUID, selector: (Plan) -> Int?): Int? {
        val subscription = lookup.findEntitlingPlan(ownerId)
            ?: return if (trials?.find(ownerId)?.isActiveAt(clock.instant()) == true) {
                // A pending smaller checkout must not outgrow its limits before payment confirmation.
                moreRestrictive(selector(OrganizerTrial.plan), lookup.findPendingCheckoutPlan(ownerId)?.let(selector))
            } else 0
        val current = selector(subscription.plan)
        val pending = subscription.pendingPlan?.let(selector)
        return moreRestrictive(current, pending)
    }

    companion object {
        fun moreRestrictive(current: Int?, pending: Int?): Int? = when {
            current == null -> pending
            pending == null -> current
            else -> minOf(current, pending)
        }
    }
}
