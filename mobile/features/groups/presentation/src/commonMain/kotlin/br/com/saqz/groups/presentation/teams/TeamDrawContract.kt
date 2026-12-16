package br.com.saqz.groups.presentation.teams

import androidx.compose.runtime.Immutable
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.teams.DrawParticipant
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.domain.teams.TeamDraw

enum class TeamDrawPhase { Setup, Result }

/** Aviso rápido no rodapé da tela. */
sealed interface TeamDrawNotice {
    data object Conflict : TeamDrawNotice
    data object Closed : TeamDrawNotice
    data object Failed : TeamDrawNotice
    data object Min : TeamDrawNotice
    data object Published : TeamDrawNotice
    data object ShareFailed : TeamDrawNotice
    data class Swapped(val first: String, val second: String) : TeamDrawNotice
    data class Late(val name: String, val team: Int) : TeamDrawNotice
}

enum class TeamDrawBusy { Drawing, Changing, Publishing, Sharing }

@Immutable
data class TeamDrawState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    /** "Jogo de terça, 15/12 · 19h30" */
    val header: String = "",
    val phase: TeamDrawPhase = TeamDrawPhase.Setup,
    val fiveOne: Boolean = false,
    val mixed: Boolean = false,
    /** O jogo está publicado: dá para sortear e mexer. */
    val open: Boolean = true,
    val participants: List<DrawParticipant> = emptyList(),
    /** Quem foi desmarcado em "Quem está aqui". */
    val excluded: Set<PlayerKey> = emptySet(),
    val teamCount: Int = 2,
    val draw: TeamDraw? = null,
    /** O grupo ainda vê um sorteio divulgado antes deste (rascunho refeito). */
    val groupSeesOld: Boolean = false,
    /** Primeiro toque da troca. */
    val selected: PlayerKey? = null,
    val playerSheet: PlayerKey? = null,
    val lateSheetOpen: Boolean = false,
    val busy: TeamDrawBusy? = null,
    val notice: TeamDrawNotice? = null,
    val groupName: String = "",
    /** "Qui, 17 dez · 20h · Quadra 2" */
    val gameSummary: String = "",
) {
    val present: List<DrawParticipant> get() = participants.filter { it.key !in excluded }

    val unrated: List<DrawParticipant> get() = present.filter { !it.rated }

    /** No mínimo 2 times; cada time com pelo menos 2 pessoas. */
    val maxTeams: Int get() = maxOf(MIN_TEAMS, present.size / 2)

    /** "6, 6 e 6": o tamanho de cada time com a sobra repartida. */
    val sizes: List<Int>
        get() = List(teamCount) { t -> present.size / teamCount + if (t < present.size % teamCount) 1 else 0 }

    val canDraw: Boolean get() = open && present.size >= MIN_TEAMS * 2 && busy == null

    val lateCandidates: List<DrawParticipant> get() = participants.filter { !it.inDraw }

    fun nameOf(key: PlayerKey): String =
        draw?.players?.firstOrNull { it.key == key }?.displayName ?: participants.firstOrNull { it.key == key }?.displayName.orEmpty()

    companion object {
        const val MIN_TEAMS = 2
    }
}

sealed interface TeamDrawIntent {
    data object Retry : TeamDrawIntent

    /** Volta de outra tela (a ficha avaliada): recarrega sem esqueleto. */
    data object Refresh : TeamDrawIntent

    data class TogglePresent(val key: PlayerKey) : TeamDrawSetupIntent

    data class SetTeams(val count: Int) : TeamDrawSetupIntent

    data class Rate(val key: PlayerKey) : TeamDrawSetupIntent

    data object Draw : TeamDrawSetupIntent

    data object Redraw : TeamDrawResultIntent

    data object ChangeList : TeamDrawResultIntent

    data class Pick(val key: PlayerKey) : TeamDrawResultIntent

    data class OpenPlayer(val key: PlayerKey) : TeamDrawResultIntent

    data object DismissPlayer : TeamDrawResultIntent

    data class Move(val key: PlayerKey, val team: Int) : TeamDrawResultIntent

    data class Remove(val key: PlayerKey) : TeamDrawResultIntent

    data object OpenLate : TeamDrawResultIntent

    data object DismissLate : TeamDrawResultIntent

    data class AddLate(val key: PlayerKey) : TeamDrawResultIntent

    data object Publish : TeamDrawResultIntent

    data object Share : TeamDrawResultIntent

    data object DismissNotice : TeamDrawIntent
}

/** Conferência antes de sortear. */
sealed interface TeamDrawSetupIntent : TeamDrawIntent

/** Times sorteados: trocar, mover, incluir, tirar, sortear de novo, divulgar e enviar. */
sealed interface TeamDrawResultIntent : TeamDrawIntent

sealed interface TeamDrawEffect {
    data class RateMember(val userId: String, val mixed: Boolean) : TeamDrawEffect

    data class RateGuest(val name: String, val hostName: String?, val gender: AthleteGender?, val mixed: Boolean) : TeamDrawEffect
}
