package br.com.saqz.groups.presentation.home

import br.com.saqz.groups.presentation.photo.MemberPhoto
import androidx.compose.runtime.Immutable
import br.com.saqz.groups.domain.attendance.AttendanceStatus
import br.com.saqz.groups.domain.home.HomeReadModel
import br.com.saqz.groups.presentation.GroupUiError
import br.com.saqz.groups.presentation.ui.finance.groupcash.PixUi

@Immutable
data class HomeState(
    val isLoading: Boolean = true,
    /** Puxar para atualizar em andamento (GER-002); o conteúdo continua na tela. */
    val isRefreshing: Boolean = false,
    val loadFailed: Boolean = false,
    val error: GroupUiError? = null,
    val displayName: String? = null,
    val home: HomeReadModel? = null,
    val member: HomeMemberUi? = null,
    val responding: Boolean = false,
    val responseFailed: Boolean = false,
    /** O organizador está sem plano: o aviso próprio substitui o "Tente novamente". */
    val responsePlanPaused: Boolean = false,
    /** A resposta falhou por falta de rede ("Sem conexão. Sua resposta não foi enviada."). */
    val responseOffline: Boolean = false,
    val toast: HomeToast? = null,
    /**
     * VUL-202 — o que **o usuário deve**. Fora de [HomeMemberUi] porque o aviso do shell lê
     * daqui em qualquer aba, inclusive quando a Home nem chegou a ser montada.
     */
    val ownCharges: HomeOwnChargesUi? = null,
    /** Grupo cuja chave Pix acabou de ser copiada; a seção troca o botão por "Chave copiada" por 2 s (VUL-220). */
    val pixCopiedGroupId: String? = null,
    /**
     * Folha "Tenho um convite" do primeiro acesso: aberta, o texto colado e se o último envio
     * não continha um código de convite. Fecha e esvazia quando o código vai ao coordinator.
     */
    val inviteSheetOpen: Boolean = false,
    val inviteLink: String = "",
    val inviteLinkInvalid: Boolean = false,
    /** Dono de algum grupo cujo teste do Organizador acabou sem plano: a Início avisa e oferece "Ver planos". */
    val ownerTrialEnded: Boolean = false,
    /** Pedido de entrada que a pessoa está prestes a cancelar; != null abre a confirmação. */
    val cancelEntryCandidate: HomePendingRequestUi? = null,
    val cancelingEntry: Boolean = false,
    /** SORT-005: "Os times ficaram equilibrados?" de cada jogo que espera o dono (7 dias depois do fim). */
    val teamFeedback: List<HomeTeamFeedbackUi> = emptyList(),
)

/** Cartão do pós-jogo do dono; [meta] = "Vôlei do CERET · jogo de terça, 15/12". */
@Immutable
data class HomeTeamFeedbackUi(val groupId: String, val gameId: String, val meta: String)

/**
 * O aviso permanente (banner) e a seção da Home saem do mesmo bloco: [bannerText] é o
 * agregado já formatado, [overdue] é o tom (warning só com alguma vencida) e [groups] são
 * as linhas. `null` no estado significa "nada em aberto" — é assim que os dois somem.
 */
@Immutable
data class HomeOwnChargesUi(
    val bannerText: String,
    val bannerContentDescription: String,
    val overdue: Boolean,
    val groups: List<HomeOwnChargeGroupUi>,
) {
    /** Só o vencido entra na Início (VUL-220); a faixa continua lendo [groups] inteiro. */
    val overdueGroups: List<HomeOwnChargeGroupUi>
        get() = groups.filter { it.overdue }
}

@Immutable
data class HomeOwnChargeGroupUi(
    val groupId: String,
    val groupName: String,
    /** "Mensalidade · Julho" ou "Jogo avulso" — a competência da mais antiga. */
    val competence: String,
    val amountLabel: String,
    /** "Vence em 05/08" × "Venceu em 05/08", pelo `overdue` que vem do servidor. */
    val dueLabel: String,
    val overdue: Boolean,
    /** Só quando há mais de uma cobrança no grupo; `null` cala a linha. */
    val countLabel: String?,
    val pix: PixUi?,
    /** FIN-009: o grupo recebe pelo app; o verbo vira "Pagar" e a chave pessoal some. */
    val payInApp: Boolean = false,
)

@Immutable
data class HomePendingRequestUi(
    val groupId: String,
    val groupName: String,
)

@Immutable
data class HomeMemberUi(
    val nextGame: HomeNextGameUi?,
    val groups: List<HomeGroupUi>,
    val admin: HomeAdminReadModelUi? = null,
    val adminSubtitle: String? = null,
    val upcomingGames: List<HomeUpcomingGameUi> = emptyList(),
    /** Grupos para os quais a pessoa pediu entrada e o organizador ainda não respondeu. */
    val pendingRequests: List<HomePendingRequestUi> = emptyList(),
) {
    /**
     * Primeiro acesso: a conta não participa de grupo nenhum. É o único estado em que a
     * Início guia (criar o grupo ou colar um convite); com um grupo ela volta ao normal e
     * o guia passa a morar no grupo. Derivado, não marcado: some sozinho no primeiro grupo.
     */
    val firstAccess: Boolean
        get() = groups.isEmpty() && nextGame == null
}

/**
 * Por que o membro está na espera do próximo jogo, derivado num único ponto (`AttendanceRule`):
 * escolha manual ⇒ [Manual]; prazo vencido ⇒ [AfterDeadline]; avulso com prioridade de
 * mensalista ⇒ [AvulsoList]; jogo lotado ⇒ [Reserva]. O hero e o aviso consomem o mesmo valor.
 */
enum class HomeWaitlistKind { Reserva, AvulsoList, Manual, AfterDeadline }

/**
 * Linha da lista de espera (6e): nome, posição na fila e flag do próprio usuário
 * (a linha dele recebe destaque ice e "Você" no lugar do nome). O match da própria
 * linha é por `waitlistPosition` — o backend não envia id de membro no roster.
 */
@Immutable
data class HomeWaitlistRowUi(
    val name: String,
    val position: Long,
    val isSelf: Boolean,
    /** Foto de perfil (MEM-006). */
    val photo: MemberPhoto? = null,
)

@Immutable
data class HomeNextGameUi(
    val groupId: String,
    val gameId: String,
    val groupName: String,
    val dateTime: String,
    val local: String,
    val deadline: String,
    val confirmedSummary: String,
    val confirmedCount: Int,
    val capacity: Int,
    val rosterNames: List<String>,
    /** Foto de cada nome de [rosterNames] e [confirmedRoster], na mesma ordem (MEM-006). */
    val confirmedPhotos: List<MemberPhoto?> = emptyList(),
    val ownAttendance: AttendanceStatus?,
    val weekday: String,
    val time: String,
    val confirmationOpen: Boolean = true,
    /** Ainda dá para responder: jogo por começar. Depois do prazo o "Vou" entra pela espera. */
    val responseOpen: Boolean = true,
    /**
     * O servidor recusou a resposta por prazo vencido (`ATTENDANCE_DEADLINE_PASSED`): o backend que
     * não aceita "Vou" depois do prazo (v.0.0.17). As respostas fecham com a frase do prazo, sem dizer
     * "Em andamento": o jogo não começou. Com o backend atual a resposta tardia entra pela espera e
     * isto nunca liga.
     */
    val closedByDeadline: Boolean = false,
    val waitlistKind: HomeWaitlistKind? = null,
    /** Escolhe o aviso do prazo vencido: ordem de chegada sobe sozinho, manual espera o gestor. */
    val promotionMode: br.com.saqz.groups.domain.group.PromotionMode = br.com.saqz.groups.domain.group.PromotionMode.FIFO,
    val waitlistPosition: Long? = null,
    val confirmedRoster: List<String> = emptyList(),
    val waitlistedRoster: List<HomeWaitlistRowUi> = emptyList(),
    val confirmedCountTotal: Int = 0,
    val deadlineBellLabel: String = "",
    val declinedCount: Int = 0,
    val pendingCount: Int = 0,
    val waitlistCount: Int = 0,
    val adminHeroDeadlineLabel: String = "",
    /** "Terça, 19h30" — título do hero (VUL-218). */
    val display: String = "",
    /** "28 de julho · CERET — Quadra 2 · Tatuapé" — linha abaixo do título (VUL-218). */
    val meta: String = "",
    /** Calendário do cartão do jogo: "18" e "DEZ", no fuso do jogo; vazios sem data legível. */
    val calendarDay: String = "",
    val calendarMonth: String = "",
    /** "Hoje", "Amanhã" ou "Terça" ao lado do horário no cartão do jogo. */
    val dayLabel: String = "",
    /** Foto do grupo do jogo, a mesma da lista Grupos; nula sem foto (o cartão fica sem a faixa da foto). */
    val photoUrl: String? = null,
) {
    /** Os botões de resposta valem: o jogo não começou e o servidor não fechou as respostas pelo prazo. */
    val canRespond: Boolean get() = responseOpen && !closedByDeadline

    /** Vagas abertas agora (nunca negativo: acima do limite conta zero). */
    val openSpots: Int get() = (capacity - confirmedCount).coerceAtLeast(0)
}

@Immutable
data class HomeGroupUi(
    val id: String,
    val name: String,
    val meta: String,
    val isAdmin: Boolean = false,
    /** Foto do grupo, a mesma da lista Grupos; nula sem foto (fica nas iniciais). */
    val photoUrl: String? = null,
    val unratedTeamMemberCount: Int? = null,
)

enum class HomeUpcomingStatus { Pending, Going, Out, Waitlisted }

/** Uma linha de "Próximos jogos" (VUL-221): tudo já formatado no fuso do jogo. */
@Immutable
data class HomeUpcomingGameUi(
    val groupId: String,
    val gameId: String,
    /** "30" */
    val day: String,
    /** "JUL" */
    val month: String,
    /** "Vôlei Pacaembu · 20h00" */
    val title: String,
    /** "Quinta · 6 confirmados" */
    val meta: String,
    val status: HomeUpcomingStatus,
    /** Rótulo do chip: "Sem resposta", "Você vai", "Não vai", "Na espera". */
    val statusLabel: String,
    val contentDescription: String,
)

enum class HomeToast {
    Confirmed,
    Declined,
    Waitlisted,
    WaitlistedManual,
    WaitlistedAfterDeadline,
    PixCopied,
    EntryRequestCanceled,
    EntryRequestCancelFailed,
    RefreshFailed,
    /** O sistema não abriu o mapa do local do jogo (ou o jogo não tem endereço). */
    MapOpenFailed,
}

@Immutable
data class HomeMonthlyChargesUi(
    val count: Int,
    val formattedTotal: String,
    val month: String,
)

@Immutable
data class HomeGameToSettleUi(
    val gameId: String,
    val formattedDate: String,
    val diaristCount: Int,
    val formattedTotal: String,
)

@Immutable
data class HomeGameToReviewUi(
    val gameId: String,
    val formattedDate: String,
    val reviewCount: Int,
    /** Outros jogos cancelados do grupo que também esperam revisão. */
    val otherGameCount: Int,
)

@Immutable
data class HomeAdminGroupUi(
    val id: String,
    val name: String,
    val entryRequestCount: Int,
    val monthlyCharges: HomeMonthlyChargesUi?,
    val gameToSettle: HomeGameToSettleUi?,
    val gameToReview: HomeGameToReviewUi? = null,
)

@Immutable
data class HomeAdminReadModelUi(
    val groups: List<HomeAdminGroupUi>,
) {
    /** Quantas linhas o "Para resolver" tem: uma por tipo de pendência em cada grupo. */
    val totalPendingItems: Int
        get() = groups.sumOf { group ->
            (if (group.entryRequestCount > 0) 1 else 0) +
                (if (group.monthlyCharges != null) 1 else 0) +
                (if (group.gameToSettle != null) 1 else 0) +
                (if (group.gameToReview != null) 1 else 0)
        }
}

sealed interface HomeIntent {
    data object Retry : HomeIntent

    /** SORT-005: "Responder" do cartão do pós-jogo. */
    data class OpenTeamFeedback(val groupId: String, val gameId: String) : HomeIntent

    /**
     * Recarga por baixo, sem esqueleto nem tela de erro: é a volta ao app (VUL-202). O que
     * mudou lá fora — o admin baixando a cobrança — só chega por aqui.
     */
    data object Refresh : HomeIntent

    /** Puxar para atualizar (GER-002): como [Refresh], mas mostra a bola e avisa se falhar. */
    data object PullRefresh : HomeIntent
    data class Respond(val intent: br.com.saqz.groups.domain.attendance.AttendanceIntent) : HomeIntent
    data object DismissToast : HomeIntent
    data object OpenGroups : HomeIntent
    data object OpenNotifications : HomeIntent
    data class OpenGroup(val groupId: String) : HomeIntent
    data class OpenGame(val groupId: String, val gameId: String) : HomeIntent
    data class OpenTeamDraw(val groupId: String, val gameId: String) : HomeIntent
    data class OpenMembers(val groupId: String) : HomeIntent
    data class RateMembers(val groupId: String) : HomeIntent
    data class OpenCashbox(val groupId: String) : HomeIntent
    data class OpenGameSettlement(val groupId: String, val gameId: String) : HomeIntent
    data class OpenGameEditor(val groupId: String) : HomeIntent
    data class OpenInvite(val groupId: String) : HomeIntent

    /** Toque no local do cartão do próximo jogo: abre o mapa do endereço, como no detalhe do jogo. */
    data object OpenVenueMap : HomeIntent

    /** O port do mapa respondeu que não abriu: a Início avisa por toast. */
    data object MapOpenFailed : HomeIntent
    data class CopyPix(val groupId: String) : HomeIntent

    /** "Pagar" no aviso de cobrança de um grupo que recebe pelo app (FIN-011). */
    data class PayCharges(val groupId: String) : HomeIntent

    /** "Cancelar pedido" abre a confirmação; só [ConfirmCancelEntryRequest] chama a API. */
    data class RequestCancelEntryRequest(val groupId: String) : HomeCancelEntryIntent
    data object DismissCancelEntryRequest : HomeCancelEntryIntent
    data object ConfirmCancelEntryRequest : HomeCancelEntryIntent

    // Primeiro acesso (sem grupo): os dois caminhos do hero e a folha de convite.
    data object CreateGroup : HomeIntent
    data object OpenInviteSheet : HomeInviteSheetIntent
    data object CloseInviteSheet : HomeInviteSheetIntent
    data class InviteLinkChanged(val value: String) : HomeInviteSheetIntent
    data object SubmitInviteLink : HomeInviteSheetIntent
}

/** Os intents da folha "Tenho um convite", agrupados para a ViewModel tratá-los num bloco só. */
sealed interface HomeInviteSheetIntent : HomeIntent

/** Os intents de "Cancelar pedido", agrupados pelo mesmo motivo. */
sealed interface HomeCancelEntryIntent : HomeIntent

sealed interface HomeEffect {
    data object OpenGroups : HomeEffect
    data class OpenTeamFeedback(val groupId: String, val gameId: String) : HomeEffect
    data object OpenNotifications : HomeEffect
    data class OpenGroup(val groupId: String) : HomeEffect
    data class OpenGame(val groupId: String, val gameId: String) : HomeEffect
    data class OpenTeamDraw(val groupId: String, val gameId: String) : HomeEffect

    /** "Vou" em jogo com posições: abre a tela de escolher posição (DEB-107); nada é confirmado antes. */
    data class PickPosition(val groupId: String, val gameId: String) : HomeEffect
    data class OpenMembers(val groupId: String) : HomeEffect
    data class RateMembers(val groupId: String) : HomeEffect
    data class OpenCashbox(val groupId: String) : HomeEffect
    data class OpenGameSettlement(val groupId: String, val gameId: String) : HomeEffect
    data class OpenGameEditor(val groupId: String) : HomeEffect
    data class OpenInvite(val groupId: String) : HomeEffect
    data class CopyPix(val key: String) : HomeEffect

    /** Endereço do local do próximo jogo; o Root monta a URL e chama o `GroupMapPort`. */
    data class OpenMap(val address: String) : HomeEffect

    data class OpenPayment(val groupId: String, val groupName: String) : HomeEffect
    data object OpenCreateGroup : HomeEffect

    /** Código lido de um link colado; o fecho entrega ao `GroupInviteCoordinator`, como um deep link. */
    data class AcceptInviteCode(val code: String) : HomeEffect
}
