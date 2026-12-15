package br.com.saqz.subscriptions.presentation.countdown

import androidx.compose.runtime.Immutable
import br.com.saqz.subscriptions.domain.trial.TrialUsage

/** Resultado da automação, oferta única e agendamento já autorizado pelo dono. */
@Immutable
data class TrialCountdownState(
    val visible: Boolean = false,
    val showCard: Boolean = false,
    val scheduledCard: br.com.saqz.subscriptions.domain.trial.TrialSchedule? = null,
    val daysLeft: Int = 0,
    val usage: TrialUsage? = null,
    /** Instante do fim do teste (ISO), para a hora do último dia. */
    val endsAt: String? = null,
)

sealed interface TrialCountdownIntent {
    /** O app abriu (ou voltou ao primeiro plano com a sessão pronta): pergunta ao servidor se a folha cabe hoje. */
    data object Check : TrialCountdownIntent
    data object Dismiss : TrialCountdownIntent
}

/** Últimos dias em que o cartão aparece: faltam 3, 2, 1 ou é o último dia. */
const val TRIAL_COUNTDOWN_DAYS = 3
