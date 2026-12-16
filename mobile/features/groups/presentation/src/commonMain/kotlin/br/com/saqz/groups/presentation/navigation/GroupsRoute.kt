package br.com.saqz.groups.presentation.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface GroupsRoute : NavKey {
    @Serializable
    data object List : GroupsRoute

    @Serializable
    data object Create : GroupsRoute

    @Serializable
    data class Details(val groupId: String, val photoFailed: Boolean = false) : GroupsRoute

    @Serializable
    /** [focusGameFee]: aberto pelo cartão ou pelo aviso do grupo sem valor (DEB-146), já no "Valor por jogo". */
    data class Edit(val groupId: String, val focusGameFee: Boolean = false) : GroupsRoute

    @Serializable
    data class Members(val groupId: String) : GroupsRoute

    @Serializable
    data class Schedule(val groupId: String) : GroupsRoute

    /** JOGO-011: jogos que já passaram (encerrados e cancelados), só para o gestor. */
    @Serializable
    data class PastGames(val groupId: String) : GroupsRoute

    /** JOGO-012: histórico de respostas do jogo, só para o gestor; [subtitle] = "Jogo de quinta, 22/10 · 20h00". */
    @Serializable
    data class AttendanceHistory(val groupId: String, val gameId: String, val subtitle: String = "") : GroupsRoute

    /** Convidar mensalista pelo WhatsApp (CONV-010). */
    @Serializable
    data class MonthlyInvite(val groupId: String) : GroupsRoute

    /** 3a, with 3b/3c stacked as child destinations. */
    @Serializable
    data class Invite(
        val groupId: String,
        /** Chegou logo após marcar o primeiro jogo: abre com o cabeçalho "Jogo marcado!". */
        val gameCreated: Boolean = false,
    ) : GroupsRoute

    /** 3b: WhatsApp/message preview. */
    @Serializable
    data class InviteMessagePreview(val groupName: String, val inviteUrl: String) : GroupsRoute

    /** 3c: QR preview. */
    @Serializable
    data class InviteQr(val groupName: String, val inviteUrl: String) : GroupsRoute

    /** 3d/3e/3f/3l: the landing ViewModel owns the visible state. */
    @Serializable
    data class InviteLanding(
        val code: String,
        val requestSent: Boolean = false,
        val redeemError: InviteLandingRouteError? = null,
    ) : GroupsRoute

    /** 3j/3k: first athlete profile after a successful invite redemption. */
    @Serializable
    data class AthleteRegistration(
        val groupId: String,
        val fromProfile: Boolean = false,
        val attendanceCode: String? = null,
        val attendanceDecline: Boolean = false,
        /** Pedido de entrada ainda sem aprovação: o cadastro fica guardado no pedido. */
        val pendingRequest: Boolean = false,
    ) : GroupsRoute

    @Serializable
    data class MemberProfile(val groupId: String, val userId: String) : GroupsRoute

    @Serializable
    data class Thread(val groupId: String, val notices: Boolean) : GroupsRoute

    @Serializable
    data class Notifications(val settings: Boolean = false) : GroupsRoute

    /** [decline] marca o link do "não vou": abre o aviso antes de responder. */
    @Serializable
    data class AttendanceLink(val code: String, val decline: Boolean = false) : GroupsRoute

    /** 3g: member editor. */
    @Serializable
    data class MemberEditor(val groupId: String, val userId: String) : GroupsRoute

    /** 4: editor de jogo. `gameId` null cria; presente edita. */
    @Serializable
    data class GameEditor(
        val groupId: String,
        val gameId: String? = null,
        /** Aberto pelo guia do primeiro grupo: criar o jogo leva direto ao convite. */
        val firstGame: Boolean = false,
    ) : GroupsRoute

    /** 4: detalhe do jogo. */
    @Serializable
    data class GameDetail(val groupId: String, val gameId: String) : GroupsRoute

    /**
     * Tela de escolher posição no "Vou" de jogo com posições (DEB-107). [origin] é `home`, `group`, `game`, `link` ou
     * `push` (`PositionPickerOrigin`) e decide a saída depois de confirmar.
     */
    @Serializable
    data class PositionPicker(val groupId: String, val gameId: String, val origin: String) : GroupsRoute

    /** Avisos e lembretes no grupo do WhatsApp: configurações avançadas do gestor. */
    @Serializable
    data class WhatsApp(val groupId: String) : GroupsRoute

    /** SORT-002: sortear os times do jogo (dono e admins). */
    @Serializable
    data class TeamDraw(val groupId: String, val gameId: String) : GroupsRoute

    /**
     * SORT-001: ficha do sorteio. [userId] = membro; [guestName] = convidado (com [hostName] e [guestGender]).
     * [mode] é o nome de `SkillCardMode` (Single, Sequence ou Quick); [mixed] mostra o gênero.
     */
    @Serializable
    data class SkillCard(
        val groupId: String,
        val userId: String? = null,
        val guestName: String? = null,
        val hostName: String? = null,
        val guestGender: String? = null,
        val mixed: Boolean = false,
        val mode: String = "Single",
    ) : GroupsRoute

    /** SORT-005: "Os times ficaram equilibrados?" do dono. */
    @Serializable
    data class TeamFeedback(val groupId: String, val gameId: String) : GroupsRoute
}

@Serializable
sealed interface InviteLandingRouteError {
    @Serializable
    data object Invalid : InviteLandingRouteError

    @Serializable
    data object GroupDeleted : InviteLandingRouteError

    @Serializable
    data class Expired(val expiredAt: String) : InviteLandingRouteError

    @Serializable
    data class RateLimited(val retryAfterSeconds: Int?) : InviteLandingRouteError

    @Serializable
    data object PlanLimit : InviteLandingRouteError

    @Serializable
    data object NotReceiving : InviteLandingRouteError

    @Serializable
    data object Network : InviteLandingRouteError
}
