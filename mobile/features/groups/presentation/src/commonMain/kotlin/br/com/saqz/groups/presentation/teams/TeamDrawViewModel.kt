package br.com.saqz.groups.presentation.teams

import androidx.lifecycle.viewModelScope
import br.com.saqz.core.common.mvi.MviViewModel
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.attendance.share.AttendanceShareImage
import br.com.saqz.groups.domain.attendance.share.AttendanceShareImageSection
import br.com.saqz.groups.domain.attendance.share.NativeAttendanceSharePort
import br.com.saqz.groups.domain.attendance.share.NativeAttendanceShareResult
import br.com.saqz.groups.domain.game.GameGateway
import br.com.saqz.groups.domain.group.GroupGateway
import br.com.saqz.groups.domain.teams.GameTeams
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.domain.teams.TeamsError
import br.com.saqz.groups.domain.teams.TeamsGateway
import br.com.saqz.groups.presentation.game.gameMenuTitle
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.teams_draw_share_capacity
import br.com.saqz.groups.resources.teams_draw_share_count
import br.com.saqz.groups.resources.teams_draw_share_title
import br.com.saqz.groups.resources.teams_draw_team
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.getString
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Sortear times (SORT-002 a SORT-004), só dono e admins. Sem sorteio: a conferência de quem está aqui, o número de times
 * e quem está sem ficha. Com sorteio: os times com a força de cada um, troca (dois toques), mover, tirar, incluir quem
 * chegou, sortear de novo, divulgar e enviar a imagem no WhatsApp. Toda mudança leva a versão do sorteio: se outra
 * pessoa mexeu antes, recarrega e avisa.
 */
@OptIn(ExperimentalUuidApi::class)
internal class TeamDrawViewModel(
    private val groupId: String,
    private val gameId: String,
    private val gateway: TeamsGateway,
    private val games: GameGateway,
    private val groups: GroupGateway,
    private val share: NativeAttendanceSharePort,
) : MviViewModel<TeamDrawState, TeamDrawIntent, TeamDrawEffect>(TeamDrawState()) {
    private var generation = 0
    private var groupName = ""
    private var venue = ""

    init {
        load(soft = false)
    }

    override fun handleIntent(intent: TeamDrawIntent) {
        when (intent) {
            TeamDrawIntent.Retry -> load(soft = false)
            TeamDrawIntent.Refresh -> if (!state.value.isLoading) load(soft = true)
            TeamDrawIntent.DismissNotice -> update { it.copy(notice = null) }
            is TeamDrawSetupIntent -> handleSetup(intent)
            is TeamDrawResultIntent -> handleResult(intent)
        }
    }

    private fun handleSetup(intent: TeamDrawSetupIntent) {
        when (intent) {
            is TeamDrawIntent.TogglePresent -> update {
                val excluded = if (intent.key in it.excluded) it.excluded - intent.key else it.excluded + intent.key
                val next = it.copy(excluded = excluded)
                next.copy(teamCount = next.teamCount.coerceIn(TeamDrawState.MIN_TEAMS, next.maxTeams))
            }
            is TeamDrawIntent.SetTeams -> update { it.copy(teamCount = intent.count.coerceIn(TeamDrawState.MIN_TEAMS, it.maxTeams)) }
            is TeamDrawIntent.Rate -> rate(intent.key)
            TeamDrawIntent.Draw -> draw(state.value.present.map { it.key }, state.value.teamCount)
        }
    }

    private fun handleResult(intent: TeamDrawResultIntent) {
        val current = state.value
        when (intent) {
            TeamDrawIntent.Redraw -> current.draw?.let { draw -> draw(draw.players.map { it.key }, draw.teamCount) }
            TeamDrawIntent.ChangeList -> update { it.backToSetup() }
            is TeamDrawIntent.Pick -> pick(intent.key)
            is TeamDrawIntent.OpenPlayer -> update { it.copy(playerSheet = intent.key, selected = null) }
            TeamDrawIntent.DismissPlayer -> update { it.copy(playerSheet = null) }
            is TeamDrawIntent.Move -> change { version -> gateway.move(GroupId(groupId), gameId, version, intent.key, intent.team) }
            is TeamDrawIntent.Remove -> change { version -> gateway.remove(GroupId(groupId), gameId, version, intent.key) }
            TeamDrawIntent.OpenLate -> update { it.copy(lateSheetOpen = true) }
            TeamDrawIntent.DismissLate -> update { it.copy(lateSheetOpen = false) }
            is TeamDrawIntent.AddLate -> addLate(intent.key)
            TeamDrawIntent.Publish -> change(TeamDrawBusy.Publishing, onDone = { TeamDrawNotice.Published }) { version ->
                gateway.publish(GroupId(groupId), gameId, version)
            }
            TeamDrawIntent.Share -> shareImage()
        }
    }

    private fun addLate(key: PlayerKey) {
        val name = state.value.nameOf(key)
        change(onDone = { teams -> teams.lateTeam?.let { TeamDrawNotice.Late(name, it) } }) { version ->
            gateway.addLate(GroupId(groupId), gameId, version, key)
        }
    }

    /** "Mudar quem joga": volta à conferência com quem está nos times marcado. */
    private fun TeamDrawState.backToSetup(): TeamDrawState {
        val inDraw = draw?.players?.map { it.key }?.toSet()
        return copy(
            phase = TeamDrawPhase.Setup,
            excluded = if (inDraw == null) excluded else participants.map { it.key }.filter { it !in inDraw }.toSet(),
            teamCount = draw?.teamCount ?: teamCount,
            selected = null,
        )
    }

    private fun load(soft: Boolean) {
        val current = ++generation
        if (!soft) update { TeamDrawState(isLoading = true) }
        viewModelScope.launch {
            val game = async { games.read(GroupId(groupId), gameId) }
            val group = async { groups.read(GroupId(groupId)) }
            val teams = gateway.teams(GroupId(groupId), gameId)
            val gameValue = (game.await() as? SaqzResult.Success)?.value?.game
            groupName = (group.await() as? SaqzResult.Success)?.value?.group?.name.orEmpty()
            venue = gameValue?.venue?.name.orEmpty()
            val header = gameValue?.let { header(it.localDate, it.localTime) }.orEmpty()
            if (current != generation) return@launch
            when (teams) {
                is SaqzResult.Failure -> if (!soft) update { it.copy(isLoading = false, loadFailed = true) }
                is SaqzResult.Success -> update { previous ->
                    val loaded = previous.copy(isLoading = false, loadFailed = false, header = header.ifEmpty { previous.header })
                    apply(loaded, teams.value, firstLoad = !soft)
                }
            }
        }
    }

    /** O sorteio do servidor vira a tela: com sorteio, os times; sem, a conferência. */
    private fun apply(previous: TeamDrawState, teams: GameTeams, firstLoad: Boolean): TeamDrawState {
        val setup = teams.setup
        val participants = setup?.participants.orEmpty()
        val phase = when {
            teams.draw == null -> TeamDrawPhase.Setup
            firstLoad || previous.phase == TeamDrawPhase.Result || previous.busy != null -> TeamDrawPhase.Result
            else -> previous.phase
        }
        val excluded = previous.excluded.filter { key -> participants.any { it.key == key } }.toSet()
        val fresh = firstLoad || previous.draw == null && teams.draw != null
        val count = if (fresh) teams.draw?.teamCount ?: setup?.suggestedTeams ?: TeamDrawState.MIN_TEAMS else previous.teamCount
        val base = previous.copy(
            phase = phase,
            fiveOne = setup?.fiveOne ?: previous.fiveOne,
            mixed = setup?.mixed ?: previous.mixed,
            open = setup?.open ?: previous.open,
            participants = participants,
            excluded = excluded,
            draw = teams.draw,
            groupSeesOld = teams.draw?.published == false && teams.groupSeesPublished,
            busy = null,
        )
        return base.copy(teamCount = count.coerceIn(TeamDrawState.MIN_TEAMS, maxOf(TeamDrawState.MIN_TEAMS, base.maxTeams)))
    }

    private fun draw(participants: List<PlayerKey>, teamCount: Int) {
        val current = state.value
        if (current.busy != null) return
        if (participants.size < TeamDrawState.MIN_TEAMS * 2) return update { it.copy(notice = TeamDrawNotice.Min) }
        update { it.copy(busy = TeamDrawBusy.Drawing, selected = null) }
        viewModelScope.launch {
            val result = gateway.draw(GroupId(groupId), gameId, Uuid.random().toString(), teamCount, participants)
            handle(result, firstLoad = true) { null }
        }
    }

    private fun pick(key: PlayerKey) {
        val current = state.value
        val draw = current.draw ?: return
        if (current.busy != null) return
        val selected = current.selected
        when {
            selected == null -> update { it.copy(selected = key) }
            selected == key -> update { it.copy(selected = null) }
            draw.teamOf(selected) == draw.teamOf(key) -> update { it.copy(selected = key) }
            else -> {
                val first = current.nameOf(selected)
                val second = current.nameOf(key)
                change(onDone = { TeamDrawNotice.Swapped(first, second) }) { version ->
                    gateway.swap(GroupId(groupId), gameId, version, selected, key)
                }
            }
        }
    }

    private fun change(
        busy: TeamDrawBusy = TeamDrawBusy.Changing,
        onDone: (GameTeams) -> TeamDrawNotice? = { null },
        call: suspend (Long) -> SaqzResult<GameTeams, TeamsError>,
    ) {
        val current = state.value
        val version = current.draw?.version ?: return
        if (current.busy != null) return
        update { it.copy(busy = busy, playerSheet = null, lateSheetOpen = false, selected = null) }
        viewModelScope.launch { handle(call(version), firstLoad = false, onDone) }
    }

    private fun handle(result: SaqzResult<GameTeams, TeamsError>, firstLoad: Boolean, onDone: (GameTeams) -> TeamDrawNotice?) {
        when (result) {
            is SaqzResult.Success -> update { apply(it, result.value, firstLoad).copy(notice = onDone(result.value)) }
            is SaqzResult.Failure -> {
                val notice = when (result.error) {
                    TeamsError.Conflict -> TeamDrawNotice.Conflict
                    TeamsError.Closed -> TeamDrawNotice.Closed
                    else -> TeamDrawNotice.Failed
                }
                update { it.copy(busy = null, notice = notice) }
                if (notice != TeamDrawNotice.Failed) load(soft = true)
            }
        }
    }

    private fun rate(key: PlayerKey) {
        val participant = state.value.participants.firstOrNull { it.key == key } ?: return
        val mixed = state.value.mixed
        emit(
            if (key.guest) {
                TeamDrawEffect.RateGuest(participant.displayName, participant.hostName, participant.gender, mixed)
            } else {
                TeamDrawEffect.RateMember(key.memberId, mixed)
            },
        )
    }

    /** A imagem para o WhatsApp: nome do grupo, o jogo e os nomes de cada time (SORT-004). */
    private fun shareImage() {
        val draw = state.value.draw ?: return
        if (state.value.busy != null) return
        update { it.copy(busy = TeamDrawBusy.Sharing) }
        viewModelScope.launch {
            val sections = draw.teams.map { team ->
                AttendanceShareImageSection(
                    title = getString(Res.string.teams_draw_team, team.number),
                    countLabel = getString(Res.string.teams_draw_share_count, team.players.size),
                    emptyLabel = "",
                    entries = team.players.map { it.displayName },
                )
            }
            val image = AttendanceShareImage(
                title = getString(Res.string.teams_draw_share_title, groupName),
                scheduleLine = state.value.header,
                venueLine = venue,
                capacityLine = getString(Res.string.teams_draw_share_capacity, draw.players.size, draw.teamCount),
                sections = sections,
                heightUnits = HEADER_UNITS + draw.teams.sumOf { it.players.size + SECTION_UNITS },
            )
            share.shareImage(image) { result ->
                val failed = result is NativeAttendanceShareResult.Failure
                update { it.copy(busy = null, notice = if (failed) TeamDrawNotice.ShareFailed else it.notice) }
            }
        }
    }

    private suspend fun header(localDate: String, localTime: String): String {
        val date = runCatching { LocalDate.parse(localDate) }.getOrNull() ?: return ""
        val time = localTime.take(5).replace(":", "h")
        return "${date.gameMenuTitle()} · $time"
    }

    private companion object {
        /** Título, jogo, local e total, em linhas de 56 px da imagem. */
        const val HEADER_UNITS = 6
        /** Título do time e o espaço depois dele. */
        const val SECTION_UNITS = 2
    }
}
