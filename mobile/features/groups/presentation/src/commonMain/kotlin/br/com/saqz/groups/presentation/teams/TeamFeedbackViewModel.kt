package br.com.saqz.groups.presentation.teams

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import br.com.saqz.core.common.mvi.MviViewModel
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.game.GameGateway
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.group.GroupGateway
import br.com.saqz.groups.domain.teams.FeedbackPlayer
import br.com.saqz.groups.domain.teams.FeedbackTeam
import br.com.saqz.groups.domain.teams.OutlierDirection
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.domain.teams.TeamFeedbackAnswer
import br.com.saqz.groups.domain.teams.TeamsError
import br.com.saqz.groups.domain.teams.TeamsGateway
import br.com.saqz.groups.presentation.game.gameMenuTitle
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@Immutable
data class TeamFeedbackDone(val balanced: Boolean, val adjusted: Int, val outliers: Int)

@Immutable
data class TeamFeedbackState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    /** Já respondida ou fora do prazo. */
    val closed: Boolean = false,
    /** "Jogo de terça, 15/12" */
    val header: String = "",
    val teams: List<FeedbackTeam> = emptyList(),
    val balanced: Boolean? = null,
    val stronger: Int? = null,
    val weaker: Int? = null,
    val outliers: Map<PlayerKey, OutlierDirection> = emptyMap(),
    val sending: Boolean = false,
    val sendFailed: Boolean = false,
    val done: TeamFeedbackDone? = null,
    /** "Qui, 17 dez · 20h · Quadra 2" */
    val gameSummary: String = "",
) {
    val ratedPlayers: List<FeedbackPlayer> get() = teams.flatMap { it.players }.filter { it.rated }

    val unknownPlayers: List<FeedbackPlayer> get() = teams.flatMap { it.players }.filter { !it.rated }

    /** Com dois times, apontar o mais forte já diz qual foi o mais fraco. */
    val canSend: Boolean
        get() = !sending && (balanced == true || (balanced == false && stronger != null && weaker != null && stronger != weaker))
}

sealed interface TeamFeedbackIntent {
    data object Retry : TeamFeedbackIntent
    data object Refresh : TeamFeedbackIntent
    data class Answer(val balanced: Boolean) : TeamFeedbackIntent
    data class Stronger(val team: Int) : TeamFeedbackIntent
    data class Weaker(val team: Int) : TeamFeedbackIntent
    data class Outlier(val key: PlayerKey, val direction: OutlierDirection) : TeamFeedbackIntent
    data class Rate(val key: PlayerKey) : TeamFeedbackIntent
    data object Send : TeamFeedbackIntent
}

sealed interface TeamFeedbackEffect {
    data class RateMember(val userId: String, val mixed: Boolean) : TeamFeedbackEffect
    data class RateGuest(val name: String, val hostName: String?, val mixed: Boolean) : TeamFeedbackEffect
}

/**
 * Pós-jogo do dono (SORT-005): "Os times ficaram equilibrados?"; no "não", o time mais forte e o mais fraco; quem jogou
 * acima ou abaixo; e a ficha de quem jogou pela média. O servidor aplica o aprendizado e diz quantos atletas ajustou.
 */
@OptIn(ExperimentalUuidApi::class)
internal class TeamFeedbackViewModel(
    private val groupId: String,
    private val gameId: String,
    private val gateway: TeamsGateway,
    private val games: GameGateway,
    private val groups: GroupGateway,
) : MviViewModel<TeamFeedbackState, TeamFeedbackIntent, TeamFeedbackEffect>(TeamFeedbackState()) {
    private val requestId = Uuid.random().toString()
    private var mixed = false
    private var generation = 0

    init {
        load(soft = false)
    }

    override fun handleIntent(intent: TeamFeedbackIntent) {
        val current = state.value
        if (current.done != null && intent !is TeamFeedbackIntent.Refresh) return
        when (intent) {
            TeamFeedbackIntent.Retry -> load(soft = false)
            TeamFeedbackIntent.Refresh -> if (!current.isLoading && current.done == null) load(soft = true)
            is TeamFeedbackIntent.Answer -> update {
                if (intent.balanced) {
                    it.copy(balanced = true, stronger = null, weaker = null, sendFailed = false)
                } else {
                    it.copy(balanced = false, sendFailed = false)
                }
            }
            is TeamFeedbackIntent.Stronger -> update {
                val other = it.teams.map { team -> team.number }.firstOrNull { n -> n != intent.team }
                val weaker = if (it.teams.size == 2) other else it.weaker?.takeIf { w -> w != intent.team }
                it.copy(stronger = intent.team, weaker = weaker)
            }
            is TeamFeedbackIntent.Weaker -> update {
                it.copy(weaker = intent.team, stronger = it.stronger?.takeIf { s -> s != intent.team })
            }
            is TeamFeedbackIntent.Outlier -> update {
                val same = it.outliers[intent.key] == intent.direction
                val outliers = if (same) it.outliers - intent.key else it.outliers + (intent.key to intent.direction)
                it.copy(outliers = outliers)
            }
            is TeamFeedbackIntent.Rate -> {
                val player = current.teams.flatMap { it.players }.firstOrNull { it.key == intent.key } ?: return
                emit(
                    if (player.key.guest) TeamFeedbackEffect.RateGuest(player.displayName, player.hostName, mixed)
                    else TeamFeedbackEffect.RateMember(player.key.memberId, mixed),
                )
            }
            TeamFeedbackIntent.Send -> send()
        }
    }

    private fun load(soft: Boolean) {
        val current = ++generation
        if (!soft) update { TeamFeedbackState(isLoading = true) }
        viewModelScope.launch {
            val game = async { games.read(GroupId(groupId), gameId) }
            val group = async { groups.read(GroupId(groupId)) }
            val form = gateway.feedbackForm(GroupId(groupId), gameId)
            val composition = (group.await() as? SaqzResult.Success)?.value?.group?.profile?.composition
            val gameValue = (game.await() as? SaqzResult.Success)?.value?.game
            val date = gameValue?.localDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val header = date?.gameMenuTitle().orEmpty()
            val summary = gameValue?.teamGameSummary()
            if (current != generation) return@launch
            mixed = composition == GroupComposition.MIXED
            when (form) {
                is SaqzResult.Failure -> if (!soft) {
                    val closed = form.error is TeamsError.Closed
                    update { it.copy(isLoading = false, loadFailed = !closed, closed = closed) }
                }
                is SaqzResult.Success -> update {
                    it.copy(
                        isLoading = false,
                        loadFailed = false,
                        closed = form.value.answered,
                        header = header.ifEmpty { it.header },
                        gameSummary = summary ?: it.gameSummary,
                        teams = form.value.teams,
                    )
                }
            }
        }
    }

    private fun send() {
        val current = state.value
        if (!current.canSend) return
        update { it.copy(sending = true, sendFailed = false) }
        val balanced = current.balanced == true
        val answer = TeamFeedbackAnswer(
            balanced = balanced,
            strongerTeam = current.stronger.takeIf { !balanced },
            weakerTeam = current.weaker.takeIf { !balanced },
            outliers = current.outliers.filterKeys { key -> current.ratedPlayers.any { it.key == key } },
        )
        viewModelScope.launch {
            when (val result = gateway.sendFeedback(GroupId(groupId), gameId, requestId, answer)) {
                is SaqzResult.Success -> update {
                    it.copy(sending = false, done = TeamFeedbackDone(balanced, result.value.adjustedCount, result.value.outlierCount))
                }
                is SaqzResult.Failure -> update {
                    val closed = result.error is TeamsError.Closed
                    it.copy(sending = false, closed = closed, sendFailed = !closed)
                }
            }
        }
    }
}
