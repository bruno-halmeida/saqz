package br.com.saqz.subscriptions.presentation.countdown

import androidx.lifecycle.viewModelScope
import br.com.saqz.core.common.mvi.MviViewModel
import br.com.saqz.domain.SaqzResult
import br.com.saqz.subscriptions.domain.trial.TrialGateway
import br.com.saqz.subscriptions.domain.trial.TrialStatus
import kotlinx.coroutines.launch

/** Só o aparelho que reservou a oferta pode abrir a folha. O cartão de progresso não depende da reserva. */
class TrialCountdownViewModel(private val gateway: TrialGateway) :
    MviViewModel<TrialCountdownState, TrialCountdownIntent, Nothing>(TrialCountdownState()) {
    private var checking = false

    override fun handleIntent(intent: TrialCountdownIntent) {
        when (intent) {
            TrialCountdownIntent.Check -> check()
            TrialCountdownIntent.Dismiss -> update { it.copy(visible = false) }
        }
    }

    private fun check() {
        if (checking) return
        checking = true
        viewModelScope.launch {
            try {
                val access = (gateway.ownerTrial() as? SaqzResult.Success)?.value ?: return@launch
                val days = access.daysLeft
                if (access.status != TrialStatus.Active || !access.isOwner || days == null || access.scheduleActive) {
                    update { TrialCountdownState(scheduledCard = access.scheduledCard.takeIf { access.isOwner }) }
                    return@launch
                }
                val games = access.usage?.automaticGames ?: 0
                val claim = access.offerAvailable == true && games >= 2 && !state.value.visible &&
                    gateway.claimOffer() is SaqzResult.Success
                update { current ->
                    TrialCountdownState(
                        visible = claim || (games >= 2 && current.visible && current.endsAt == access.endsAt),
                        showCard = games == 1 || days in 0..TRIAL_COUNTDOWN_DAYS,
                        daysLeft = days,
                        usage = access.usage,
                        endsAt = access.endsAt,
                    )
                }
            } finally {
                checking = false
            }
        }
    }
}
