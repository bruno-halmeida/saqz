package br.com.saqz.subscriptions.presentation.changeplan

import br.com.saqz.subscriptions.resources.changeplan_weekly_game
import br.com.saqz.subscriptions.resources.changeplan_weekly_games
import br.com.saqz.designsystem.UiText
import br.com.saqz.subscriptions.domain.subscription.MySubscription
import br.com.saqz.subscriptions.domain.subscription.Plan
import br.com.saqz.subscriptions.domain.subscription.PlanCatalogItem
import br.com.saqz.subscriptions.domain.subscription.SubscriptionCycle
import br.com.saqz.subscriptions.resources.Res
import br.com.saqz.subscriptions.resources.changeplan_benefit_athletes
import br.com.saqz.subscriptions.resources.changeplan_benefit_athletes_unlimited
import br.com.saqz.subscriptions.resources.changeplan_benefit_groups
import br.com.saqz.subscriptions.resources.changeplan_benefit_groups_one
import br.com.saqz.subscriptions.resources.changeplan_benefit_groups_unlimited
import br.com.saqz.subscriptions.resources.changeplan_benefit_reports
import br.com.saqz.subscriptions.resources.changeplan_pending_note
import br.com.saqz.subscriptions.resources.changeplan_price_month
import br.com.saqz.subscriptions.resources.changeplan_price_year
import br.com.saqz.subscriptions.resources.changeplan_scheduled_chip

internal fun MySubscription.toPendingNote(): UiText? {
    val pending = pendingPlan ?: return null
    val at = pendingPlanEffectiveAt ?: return null
    return UiText.Res(Res.string.changeplan_pending_note, listOf(pending.name, isoDateToPtBr(at)))
}

internal fun PlanCatalogItem.toCardUi(
    currentPlan: Plan,
    cycle: SubscriptionCycle,
    pendingPlan: Plan? = null,
    pendingPlanEffectiveAt: String? = null,
): ChangePlanCardUi {
    val priceCents = if (cycle == SubscriptionCycle.Annual) annualPriceCents else monthlyPriceCents
    val scheduled = pendingPlan != null && id == pendingPlan
    return ChangePlanCardUi(
        plan = id,
        name = id.name,
        priceLabel = UiText.Res(
            if (cycle == SubscriptionCycle.Annual) Res.string.changeplan_price_year else Res.string.changeplan_price_month,
            listOf(priceCents.toBrlString()),
        ),
        benefits = benefits(),
        isCurrent = id == currentPlan,
        isScheduled = scheduled,
        scheduledLabel = if (scheduled && pendingPlanEffectiveAt != null) {
            UiText.Res(Res.string.changeplan_scheduled_chip, listOf(isoDateToPtBr(
                pendingPlanEffectiveAt
            )))
        } else {
            null
        },
    )
}

internal fun PlanCatalogItem.benefits(): List<UiText> = buildList {
    val groups = maxGroups
    add(
        when (groups) {
            null -> UiText.Res(Res.string.changeplan_benefit_groups_unlimited)
            1 -> UiText.Res(Res.string.changeplan_benefit_groups_one)
            else -> UiText.Res(Res.string.changeplan_benefit_groups, listOf(groups))
        },
    )
    maxGamesPerWeek?.let { count ->
        add(if (count == 1) UiText.Res(Res.string.changeplan_weekly_game)
            else UiText.Res(Res.string.changeplan_weekly_games, listOf(count)))
    }
    val athletes = maxAthletes
    add(
        if (athletes == null) {
            UiText.Res(Res.string.changeplan_benefit_athletes_unlimited)
        } else {
            UiText.Res(Res.string.changeplan_benefit_athletes, listOf(athletes))
        },
    )
    if (reports) add(UiText.Res(Res.string.changeplan_benefit_reports))
}
