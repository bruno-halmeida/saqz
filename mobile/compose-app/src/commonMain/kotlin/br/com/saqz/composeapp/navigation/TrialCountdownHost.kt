package br.com.saqz.composeapp.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.saqz.subscriptions.presentation.countdown.TrialCountdownIntent
import br.com.saqz.subscriptions.presentation.countdown.TrialCountdownViewModel
import br.com.saqz.subscriptions.presentation.ui.countdown.TrialCountdownSheet
import org.koin.compose.viewmodel.koinViewModel

/** Progresso na Home e oferta única após dois jogos com lista automática. */
@Composable
internal fun TrialCountdownHost(
    sessionReady: Boolean,
    onViewPlans: () -> Unit,
    viewModel: TrialCountdownViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, sessionReady) {
        if (sessionReady) viewModel.onIntent(TrialCountdownIntent.Check)
    }
    LifecycleResumeEffect(viewModel, sessionReady) {
        if (sessionReady) viewModel.onIntent(TrialCountdownIntent.Check)
        onPauseOrDispose { }
    }
    if (!sessionReady) return
    state.scheduledCard?.let { schedule ->
        br.com.saqz.designsystem.SaqzCard {
            br.com.saqz.subscriptions.presentation.ui.countdown.ScheduledTrialSummary(schedule)
        }
    }
    if (state.showCard && !state.visible) {
        br.com.saqz.subscriptions.presentation.ui.countdown.TrialProgressCard(state.daysLeft, state.usage, onViewPlans)
    }
    if (state.visible) {
        TrialCountdownSheet(
            daysLeft = state.daysLeft,
            usage = state.usage,
            endsAt = state.endsAt,
            onDismiss = { viewModel.onIntent(TrialCountdownIntent.Dismiss) },
            onViewPlans = onViewPlans,
        )
    }
}
