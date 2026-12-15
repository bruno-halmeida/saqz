package br.com.saqz.subscriptions.presentation.ui.countdown

import br.com.saqz.subscriptions.domain.trial.TrialSchedule
import br.com.saqz.subscriptions.resources.trial_scheduled_title
import br.com.saqz.subscriptions.resources.trial_scheduled_detail
import br.com.saqz.subscriptions.resources.trial_auto_plan
import br.com.saqz.subscriptions.resources.trial_auto_consent
import br.com.saqz.core.common.formatting.formatLocalDatePtBrString
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import br.com.saqz.core.common.formatting.formatBrl
import br.com.saqz.core.common.formatting.formatInstantClockSaoPaulo
import br.com.saqz.designsystem.SaqzBottomSheet
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.subscriptions.domain.trial.TrialUsage
import br.com.saqz.subscriptions.resources.Res
import br.com.saqz.subscriptions.resources.trial_countdown_description
import br.com.saqz.subscriptions.resources.trial_countdown_last_day
import br.com.saqz.subscriptions.resources.trial_countdown_last_day_at
import br.com.saqz.subscriptions.resources.trial_countdown_not_now
import br.com.saqz.subscriptions.resources.trial_countdown_title
import br.com.saqz.subscriptions.resources.trial_countdown_view_plans
import br.com.saqz.subscriptions.resources.trial_usage_athletes
import br.com.saqz.subscriptions.resources.trial_usage_cash
import br.com.saqz.subscriptions.resources.trial_usage_games
import br.com.saqz.subscriptions.resources.trial_usage_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.subscriptions.resources.trial_first_match
import br.com.saqz.subscriptions.resources.trial_auto_title
import br.com.saqz.subscriptions.resources.trial_auto_hint
import br.com.saqz.subscriptions.resources.trial_auto_results
import br.com.saqz.subscriptions.resources.trial_first_results

object TrialCountdownTags {
    const val Sheet = "trial-countdown-sheet"
    const val ViewPlans = "trial-countdown-view-plans"
    const val NotNow = "trial-countdown-not-now"
    const val Usage = "trial-countdown-usage"
}

/** A consulta dos preços da loja não inicia uma assinatura. */
@Composable
fun TrialCountdownSheet(
    daysLeft: Int,
    usage: TrialUsage?,
    onDismiss: () -> Unit,
    onViewPlans: () -> Unit,
    modifier: Modifier = Modifier,
    endsAt: String? = null,
) {
    val lastDay = daysLeft <= 0
    val clock = formatInstantClockSaoPaulo(endsAt)
    val automated = (usage?.automaticGames ?: 0) >= 2
    SaqzBottomSheet(
        open = true,
        onClose = onDismiss,
        modifier = modifier.testTag(TrialCountdownTags.Sheet),
        title = if (automated) stringResource(Res.string.trial_auto_title) else if (lastDay) {
            if (clock != null) stringResource(Res.string.trial_countdown_last_day_at, clock)
            else stringResource(Res.string.trial_countdown_last_day)
        } else {
            pluralStringResource(Res.plurals.trial_countdown_title, daysLeft, daysLeft)
        },
        description = if (!automated) stringResource(Res.string.trial_countdown_description)
            else if (lastDay) stringResource(Res.string.trial_countdown_last_day)
            else pluralStringResource(Res.plurals.trial_countdown_title, daysLeft, daysLeft),
        splitFooter = {
            SaqzButton(
                stringResource(Res.string.trial_countdown_not_now),
                onDismiss,
                Modifier.weight(1f).testTag(TrialCountdownTags.NotNow),
                SaqzButtonVariant.Secondary,
            )
            SaqzButton(
                stringResource(Res.string.trial_countdown_view_plans),
                {
                    onDismiss()
                    onViewPlans()
                },
                Modifier.weight(1f).testTag(TrialCountdownTags.ViewPlans),
            )
        },
        content = {
            if (automated) {
                TrialResults(usage)
                Text(
                    stringResource(Res.string.trial_auto_consent),
                    style = SaqzTheme.typography.support,
                    color = SaqzTheme.colors.textSecondary,
                )
            } else if (usage != null && !usage.isEmpty) TrialUsageSummary(usage)
        },
    )
}

/** Jogos, atletas confirmados e caixa do teste; some quando o organizador ainda não fez nada. */
@Composable
internal fun TrialUsageSummary(usage: TrialUsage, modifier: Modifier = Modifier) {
    val colors = SaqzTheme.colors
    val typography = SaqzTheme.typography
    Column(modifier.testTag(TrialCountdownTags.Usage), verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid)) {
        Text(stringResource(Res.string.trial_usage_title), style = typography.subtitle, color = colors.textPrimary)
        Text(pluralStringResource(Res.plurals.trial_usage_games, usage.games, usage.games),
            style = typography.support, color = colors.textSecondary)
        Text(pluralStringResource(Res.plurals.trial_usage_athletes, usage.confirmedAthletes, usage.confirmedAthletes),
            style = typography.support, color = colors.textSecondary)
        Text(stringResource(Res.string.trial_usage_cash, formatBrl(usage.cashCents)),
            style = typography.support, color = colors.textSecondary)
    }
}

@Composable
private fun ColumnScope.TrialResults(usage: TrialUsage?) {
    val label = when (usage?.automaticGames) {
        null, 0 -> stringResource(Res.string.trial_auto_hint)
        1 -> stringResource(Res.string.trial_first_results, usage.automaticGroup.orEmpty(), usage.automaticConfirmations)
        else -> stringResource(
            Res.string.trial_auto_results,
            usage.automaticGroup.orEmpty(),
            usage.automaticGames,
            usage.automaticConfirmations,
        )
    }
    Text(label, style = SaqzTheme.typography.support, color = SaqzTheme.colors.textSecondary)
    if (usage != null && usage.automaticGames >= 2) {
        usage.recommendedPlan?.let { plan ->
            Text(
                stringResource(Res.string.trial_auto_plan, plan.name),
                style = SaqzTheme.typography.subtitle,
                color = SaqzTheme.colors.textPrimary,
            )
        }
    }
}

@Composable
fun ScheduledTrialSummary(schedule: TrialSchedule, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid)) {
        Text(stringResource(Res.string.trial_scheduled_title), style = SaqzTheme.typography.subtitle, color = SaqzTheme.colors.textPrimary)
        Text(
            stringResource(Res.string.trial_scheduled_detail, formatBrl(schedule.priceCents), formatLocalDatePtBrString(schedule.firstDue)),
            style = SaqzTheme.typography.support,
            color = SaqzTheme.colors.textSecondary,
        )
    }
}

@Composable
fun TrialProgressCard(
    daysLeft: Int,
    usage: TrialUsage?,
    onViewPlans: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SaqzCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid)) {
            val title = when {
                daysLeft <= 0 -> stringResource(Res.string.trial_countdown_last_day)
                daysLeft <= 3 -> pluralStringResource(Res.plurals.trial_countdown_title, daysLeft, daysLeft)
                else -> stringResource(Res.string.trial_first_match)
            }
            Text(title, style = SaqzTheme.typography.subtitle, color = SaqzTheme.colors.textPrimary)
            TrialResults(usage)
            if ((usage?.automaticGames ?: 0) >= 2) {
                SaqzButton(label = stringResource(Res.string.trial_countdown_view_plans), onClick = onViewPlans)
            }
        }
    }
}
