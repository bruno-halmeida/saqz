package br.com.saqz.groups.presentation.details

import br.com.saqz.groups.presentation.photo.MemberPhoto
import androidx.compose.runtime.Immutable
import br.com.saqz.groups.domain.athlete.AthleteMembershipType
import br.com.saqz.groups.domain.attendance.AttendanceIntent
import br.com.saqz.groups.domain.communication.GroupWhatsAppStatus
import br.com.saqz.groups.presentation.GroupUiError
import br.com.saqz.groups.presentation.home.HomeWaitlistKind
import br.com.saqz.groups.presentation.home.HomeWaitlistRowUi
import br.com.saqz.groups.presentation.ui.finance.groupcash.PixUi

/**
 * 2e e 2f do fluxo 2 — uma tela, duas visões. `isAdmin` não esconde um chip: ele troca
 * quais seções existem. O que a visão não tem chega `null`/vazio e o `Screen` não empilha.
 *
 * Todo valor exibido já vem formatado como `String` (AGENTS.md §8): a camada que carrega
 * decide "Ter, 28/07 · 19h30", não o composable.
 */
@Immutable
data class GroupDetailsState(
    val isLoading: Boolean = true,
    /** Puxar para atualizar em andamento (GER-002); o grupo continua na tela. */
    val isRefreshing: Boolean = false,
    val loadFailed: Boolean = false,
    val error: GroupUiError? = null,
    val isAdmin: Boolean = false,
    val isOwner: Boolean = false,
    val header: GroupHeaderUi? = null,
    val nextGame: NextGameUi? = null,
    val attendance: AttendanceSummaryUi? = null,
    val cashbox: CashboxUi? = null,
    /** Relatórios na Gestão: `null` esconde a linha; `false` mostra com cadeado (plano do dono, decidido pelo servidor). */
    val reportsEnabled: Boolean? = null,
    val ownCharges: OwnChargesUi? = null,
    val venue: VenueUi? = null,
    val latestNotice: NoticeUi? = null,
    val memberPreview: List<MemberPreviewUi> = emptyList(),
    val memberCount: Int = 0,
    val scheduleSummary: String? = null,
    val memberResponse: GroupDetailsResponseUi? = null,
    val responding: Boolean = false,
    val responseFailed: Boolean = false,
    /** O organizador está sem plano: o aviso próprio substitui o "Tente novamente". */
    val responsePlanPaused: Boolean = false,
    /** A resposta falhou por falta de rede ("Sem conexão. Sua resposta não foi enviada."). */
    val responseOffline: Boolean = false,
    val rosterStale: Boolean = false,
    val rosterRefreshing: Boolean = false,
    val membershipType: AthleteMembershipType? = null,
    val confirmingLeave: Boolean = false,
    val leaving: Boolean = false,
    val leaveFailed: Boolean = false,
    val mapFailed: Boolean = false,
    val notifying: Boolean = false,
    val notificationFailed: Boolean = false,
    /** O servidor recusou o "Avisar" (422): o jogo começou ou deixou de estar publicado. */
    val notificationRefused: Boolean = false,
    val notifiedCount: String? = null,
    val needsFirstGame: Boolean = false,
    /** Dias do teste grátis em curso (só dono); alimenta o "Grupo criado!" do primeiro grupo. */
    val trialDays: Int? = null,
    val athleteIntroVisible: Boolean = false,
    val athleteShareFailed: Boolean = false,
    /** Espera do próprio usuário no próximo jogo; `null` fora da lista de espera. */
    val waitlist: GroupWaitlistUi? = null,
    /** Retorno de uma ação recém-concluída; some em [GroupDetailsIntent.DismissToast]. */
    val toast: GroupDetailsToast? = null,
    /** A chave Pix acabou de ser copiada: o ticket troca o botão por "Chave copiada" por 2 s. */
    val pixCopied: Boolean = false,
    /**
     * FIN-008 (DEB-148): a chave do grupo para todo membro, na seção "Pix do grupo". `null` sem chave ou com
     * recebimento pelo app ativo; a tela ainda esconde a seção com cobrança em aberto (a chave já está no cartão).
     */
    val groupPix: PixUi? = null,
    /** Próximos jogos do grupo SEM o jogo do hero, em ordem de início; no máximo 12. */
    val agenda: List<GroupAgendaRowUi> = emptyList(),
    /** JOGO-011: o gestor tem "Jogos anteriores" no rodapé da agenda; atleta nunca. */
    val hasPastGames: Boolean = false,
    /** "Esperando você" — só gestor. `null` = nenhuma das três linhas. */
    val waiting: GroupWaitingUi? = null,
    /** Status do vínculo com o WhatsApp (só gestor); `null` enquanto não carregou ou se falhou. */
    val whatsApp: GroupWhatsAppStatus? = null,
    /** Há ao menos uma cobrança pendente e o grupo ainda não tem chave Pix. */
    val pixKeyNotice: Boolean = false,
    /**
     * DEB-146 (prancha Aviso-grupo): o grupo ainda não tem valor por jogo; só dono e admins veem o cartão. Leva a
     * sugestão já formatada ("R$ 10", a mensalidade ÷ 4) ou `null` sem mensalidade.
     */
    val gameFeeUndefined: GameFeeUndefinedUi? = null,
    val unratedTeamMemberCount: Int? = null,
) {
    /** A seção "Pix do grupo" aparece: há chave, nada em aberto e a seção de cobranças já carregou. */
    val showGroupPix: Boolean
        get() = groupPix != null && ownCharges?.isLoading != true && ownCharges?.pending.isNullOrEmpty()

    /**
     * Quem olha (gestor) também joga e entra na contagem de "sem resposta" do servidor, mas o
     * lembrete nunca vai para quem toca em "Avisar". Sem resposta registrada, ele é um dos pendentes.
     */
    val viewerPending: Boolean
        get() = isAdmin && nextGame != null && attendance != null && memberResponse == null

    /** Quantas pessoas recebem o lembrete: o pendente do servidor sem quem está vendo. */
    val reminderRecipients: Int
        get() = ((attendance?.pending ?: 0) - if (viewerPending) 1 else 0).coerceAtLeast(0)
}

@Immutable
data class GameFeeUndefinedUi(val suggestion: String?)

/** Nome, linha de resumo e — só no 2e — os chips de bairro/modalidade/agenda. */
@Immutable
data class GroupHeaderUi(
    val name: String,
    val subtitle: String,
    val summaryChips: List<GroupSummaryChipUi> = emptyList(),
    val photoUrl: String? = null,
)

/**
 * [highlighted] é o chip azul do export ("Terças e quintas"); os outros dois são
 * neutros. A visão não conhece `SaqzChipTone`, só quem desenha.
 */
@Immutable
data class GroupSummaryChipUi(val text: String, val highlighted: Boolean = false)

/** O card de destaque do 2e: data grande, local numa linha, pilha de avatares. */
@Immutable
data class NextGameUi(
    val gameId: String = "",
    val date: String,
    val venue: String,
    val deadline: String,
    val confirmationDeadline: String = "",
    val confirmedCount: Int,
    val capacity: Int,
    val confirmedNames: List<String> = emptyList(),
    /** Foto de cada nome de [confirmedNames], na mesma ordem (MEM-006). */
    val confirmedPhotos: List<MemberPhoto?> = emptyList(),
    val availableSpots: Int = 0,
    val confirmationOpen: Boolean = true,
    /** Ainda dá para responder: jogo publicado e por começar. Depois do prazo o "Vou" entra pela espera. */
    val responseOpen: Boolean = true,
    /**
     * O servidor recusou a resposta por prazo vencido (`ATTENDANCE_DEADLINE_PASSED`, backend v.0.0.17):
     * as respostas fecham com a frase do prazo, sem dizer "Em andamento" — o jogo não começou.
     */
    val closedByDeadline: Boolean = false,
    val startsAt: String = "",
    val hasGameFee: Boolean = false,
    /** "Terça, 19h30" — título do hero. */
    val display: String = "",
    /**
     * O cartão do próximo jogo (`SaqzMatchCard`), no fuso do jogo: [day] "18", [month] "DEZ", [weekday] "Hoje",
     * "Amanhã" ou "Domingo" e [time] "20h30". Vazios quando o início não chegou legível.
     */
    val day: String = "",
    val month: String = "",
    val weekday: String = "",
    val time: String = "",
    /** "4 de agosto · CERET — Quadra 2" — linha abaixo do título. */
    val meta: String = "",
    /** Endereço DO JOGO, não o da quadra padrão do grupo. Vazio esconde a linha e o mapa. */
    val address: String = "",
    /** A frase do prazo ABERTO. Encerrado, a tela usa `game_response_deadline_closed`. */
    val deadlineLine: String = "",
    /** "Prioridade até 04/08 · 12h00" — a meta da linha de quórum do gestor. */
    val deadlineShort: String = "",
    /** "Se você subir, sua presença aparece aqui. Confira antes do jogo." — o card do sino da reserva. */
    val bellLabel: String = "",
    /** Escolhe o aviso do prazo vencido: ordem de chegada sobe sozinho, manual espera o gestor. */
    val promotionMode: br.com.saqz.groups.domain.group.PromotionMode = br.com.saqz.groups.domain.group.PromotionMode.FIFO,
) {
    /** Os botões de resposta valem: o jogo não começou e o servidor não fechou as respostas pelo prazo. */
    val canRespond: Boolean get() = responseOpen && !closedByDeadline
}

/** Os contadores 9 / 3 / 4 do 2f, com o título da própria linha e o "9/12" azul. */
@Immutable
data class AttendanceSummaryUi(
    val confirmedCount: Int,
    val capacity: Int,
    val going: Int,
    val notGoing: Int,
    val pending: Int,
    val availableSpots: Int = 0,
    /** Quem está na reserva não é "Vão" nem "Sem resposta"; sem este número o gestor não vê a fila no resumo. */
    val waiting: Int = 0,
    /** Jogo com vagas por posição (5-1): a meia quadra do cartão de quem administra (DEB-109); nulo sem posições. */
    val court: GroupCourtUi? = null,
)

@Immutable
data class GroupDetailsResponseUi(
    val status: GroupDetailsResponseStatus,
    val waitlistPosition: Long? = null,
    val memberId: String? = null,
)

enum class GroupDetailsResponseStatus { Confirmed, Declined, Waitlisted }

/**
 * A espera do próprio usuário, com as mesmas peças da Início: [kind] escolhe o texto
 * (reserva × lista do avulso) e [rows] é a fila, com `isSelf` na linha de quem olha. Aqui o
 * casamento é por `memberId` — o roster do detalhe traz o id, o da Início não.
 */
@Immutable
data class GroupWaitlistUi(
    val kind: HomeWaitlistKind,
    val rows: List<HomeWaitlistRowUi> = emptyList(),
)

enum class GroupDetailsToast {
    Confirmed, Declined, Waitlisted, WaitlistedManual, WaitlistedAfterDeadline, PixCopied, GameCreated, RefreshFailed,
}

/** A linha de caixa do gestor — só o saldo ("Saldo R$ 380,00"). As mensalidades a receber moram em [GroupWaitingUi]. */
@Immutable
data class CashboxUi(val summary: String? = null)

/**
 * VUL-203 — as cobranças **do próprio usuário** naquele grupo (`ownCharges`). Nunca as de
 * terceiro: o caixa completo continua sendo o caminho de admin.
 *
 * O estado é nulo quando não há nada a mostrar — usuário sem cobrança alguma no grupo —, e
 * a seção some. [isLoading] e [failed] são locais à seção de propósito: nem o skeleton nem
 * o erro dela derrubam o resto da tela do grupo.
 *
 * [pix] só chega preenchido quando existe pendência: sem dívida, o card de copiar a chave
 * seria um convite a pagar o que já está pago.
 */
@Immutable
data class OwnChargesUi(
    val pending: List<OwnChargeUi> = emptyList(),
    val history: List<OwnChargeUi> = emptyList(),
    val pix: PixUi? = null,
    /** O resumo do ticket: só existe com pendência. Ver [GroupOwnDebtUi]. */
    val debt: GroupOwnDebtUi? = null,
    val isLoading: Boolean = false,
    val failed: Boolean = false,
    /** FIN-009: o grupo recebe pelo app e há o que pagar; entra o "Pagar" no lugar da chave. */
    val payInApp: Boolean = false,
)

@Immutable
data class OwnChargeUi(
    val id: String,
    val title: String,
    val dueLabel: String,
    val amountLabel: String,
    val status: OwnChargeStatusUi,
)

enum class OwnChargeStatusUi { Pending, Paid, Waived, Cancelled }

/**
 * O ticket de cobrança no molde da Início: [eyebrow] e [dueLabel] são da pendência mais
 * antiga, [totalLabel] é a soma. [countLabel] só existe com mais de uma pendência.
 * [receiverLabel] ("Pix de Lucas Prado") some sem rótulo do recebedor ou sem chave.
 */
@Immutable
data class GroupOwnDebtUi(
    val eyebrow: String,
    val totalLabel: String,
    val dueLabel: String,
    val overdue: Boolean,
    val countLabel: String? = null,
    val receiverLabel: String? = null,
)

@Immutable
data class VenueUi(val name: String, val address: String)

/** O aviso recente do 2e. [authorIsAdmin] acende o "(Admin)" azul ao lado do autor. */
@Immutable
data class NoticeUi(
    val author: String,
    val authorIsAdmin: Boolean,
    val body: String,
    val timestamp: String,
)

@Immutable
data class MemberPreviewUi(
    val id: String,
    val name: String,
    val meta: String,
    val status: MemberStatusUi? = null,
    /** Foto de perfil (MEM-006). */
    val photo: MemberPhoto? = null,
)

/** Os três tons de etiqueta que as linhas de membro do 2e usam. */
enum class MemberStatusUi { Admin, Going, Maybe }

/** O chip de uma linha da agenda. [Draft] vence a resposta: rascunho ninguém respondeu ainda. */
enum class GroupAgendaStatus { Pending, Going, Out, Waitlisted, Draft }

/**
 * Uma linha de "Próximos jogos", no molde da linha da Início: bloco de data ([day] "6" e
 * [month] "AGO"), [title] "Quinta · 19h30", [meta] com a lotação e o chip [statusLabel].
 * Tudo no fuso DO JOGO.
 */
@Immutable
data class GroupAgendaRowUi(
    val gameId: String,
    val day: String,
    val month: String,
    val title: String,
    val meta: String,
    val status: GroupAgendaStatus,
    val statusLabel: String,
    val contentDescription: String,
    /** "Faltam: Central, Oposto(a)" de quem administra, em jogo com posições (DEB-109). */
    val missing: AgendaMissing? = null,
)

/** Uma linha de "Esperando você" que só abre um destino do grupo. [count] alimenta o chip. */
@Immutable
data class GroupWaitingRowUi(
    val title: String,
    val meta: String,
    val contentDescription: String,
    val count: Int = 0,
)

/** A linha "Acertar o jogo de 28/07": carrega o [gameId] porque o destino é o acerto DAQUELE jogo. */
@Immutable
data class GroupSettleRowUi(
    val gameId: String,
    val title: String,
    val meta: String,
    val contentDescription: String,
)

/** As três pendências do gestor. O bloco inteiro é `null` no estado quando as três são nulas. */
@Immutable
data class GroupWaitingUi(
    val entryRequests: GroupWaitingRowUi? = null,
    val monthly: GroupWaitingRowUi? = null,
    val settle: GroupSettleRowUi? = null,
)

sealed interface GroupDetailsIntent {
    data object DismissAthleteIntro : GroupDetailsIntent
    data object ShareSaqz : GroupDetailsIntent
    data object AthleteShareFailed : GroupDetailsIntent
    data object Retry : GroupDetailsIntent

    /**
     * Recarga por baixo quando a tela volta a aparecer (aba, volta de uma filha, primeiro plano):
     * sem esqueleto, sem tela de erro e sem zerar o que é da UI — avisos, toast,
     * "chave copiada". Com carga ou escrita em voo é ignorado.
     */
    data object Refresh : GroupDetailsIntent

    /** Puxar para atualizar (GER-002): como [Refresh], com a bola na tela e aviso se falhar. */
    data object PullRefresh : GroupDetailsIntent

    // 2f — cabeçalho e gerenciamento
    data object CreateNextGame : GroupDetailsIntent

    data object EditGroup : GroupDetailsIntent

    /** DEB-146: "Definir valor" do cartão do grupo sem valor. */
    data object DefineGameFee : GroupDetailsIntent

    data object NotifyPending : GroupDetailsIntent

    data object EditVenue : GroupDetailsIntent

    data object ManageMembers : GroupDetailsIntent
    data object RateMembers : GroupDetailsIntent
    data object OpenTeamDraw : GroupDetailsIntent

    data object ManageSchedule : GroupDetailsIntent

    data object InviteByLink : GroupDetailsIntent

    // 2e — jogo, atalhos, membros e rodapé
    data object ConfirmAttendance : GroupDetailsIntent

    data object ViewGame : GroupDetailsIntent

    data object OpenVenueMap : GroupDetailsIntent

    data object MapOpenFailed : GroupDetailsIntent

    data object OpenNotices : GroupDetailsIntent

    data object OpenChat : GroupDetailsIntent

    data object OpenSchedule : GroupDetailsIntent

    data object ViewAllMembers : GroupDetailsIntent

    data object Invite : GroupDetailsIntent

    /** Linha da agenda: abre o jogo tocado. O hero continua em [ViewGame]. */
    data class OpenAgendaGame(val gameId: String) : GroupDetailsIntent

    /** JOGO-011: "Jogos anteriores" do rodapé da agenda (só gestor). */
    data object OpenPastGames : GroupDetailsIntent

    /** Linha "Acertar o jogo": abre o acerto daquele jogo. */
    data class OpenSettlement(val gameId: String) : GroupDetailsIntent

    // Comum às duas visões
    data object OpenCashbox : GroupDetailsIntent

    data object OpenWhatsApp : GroupDetailsIntent

    /** Linha "Relatórios" da Gestão, só com o plano liberado; sem ele a linha abre "Ver planos" na tela. */
    data object OpenReports : GroupDetailsIntent

    /** Atalho do aviso de chave Pix: leva à configuração do grupo. */
    data object OpenPixSetup : GroupDetailsIntent

    data object Leave : GroupDetailsIntent

    /** "Denunciar grupo", ao lado de "Sair do grupo": só para quem não é o dono. */
    data object ReportGroup : GroupDetailsIntent

    data object ConfirmLeave : GroupDetailsIntent

    data object CancelLeave : GroupDetailsIntent

    data object RetryRoster : GroupDetailsIntent

    // VUL-203 — minhas cobranças
    data object RetryOwnCharges : GroupDetailsIntent

    data object CopyPix : GroupDetailsIntent

    /** "Pagar" em Minhas cobranças do grupo, com recebimento pelo app (FIN-011). */
    data object PayCharges : GroupDetailsIntent

    data object DismissToast : GroupDetailsIntent

    /** Volta do editor com um jogo novo: confirma uma vez, no detalhe. */
    data object ShowGameCreated : GroupDetailsIntent

    data class Respond(val intent: AttendanceIntent) : GroupDetailsIntent

}

/**
 * As saídas do fluxo. `OpenCreateGame`, `OpenCashbox` e `OpenInviteLink` apontam para
 * fluxos que ainda não existem (4, 5 e 3) — a tela emite de qualquer jeito, e o ticket
 * de ligação resolve cada um para `TODO`. Botão escondido perderia a informação de para
 * onde ele vai.
 */
sealed interface GroupDetailsEffect {
    data class ShareSaqz(val message: String) : GroupDetailsEffect
    data class OpenSettlement(val groupId: String, val gameId: String) : GroupDetailsEffect
    /** [focusGameFee]: abre já no "Valor por jogo", com a sugestão preenchida (DEB-146). */
    data class OpenEdit(val groupId: String, val focusGameFee: Boolean = false) : GroupDetailsEffect

    data class OpenMembers(val groupId: String) : GroupDetailsEffect
    data class RateMembers(val groupId: String) : GroupDetailsEffect
    data class OpenTeamDraw(val groupId: String, val gameId: String) : GroupDetailsEffect

    data class OpenSchedule(val groupId: String) : GroupDetailsEffect

    /** [firstGame]: o grupo ainda não tem jogos (leva ao convite depois). */
    data class OpenCreateGame(val groupId: String, val firstGame: Boolean = false) : GroupDetailsEffect

    data class OpenGame(val groupId: String, val gameId: String) : GroupDetailsEffect
    data class OpenPastGames(val groupId: String) : GroupDetailsEffect

    /** "Vou" em jogo com posições: abre a tela de escolher posição (DEB-107); nada é confirmado antes. */
    data class PickPosition(val groupId: String, val gameId: String) : GroupDetailsEffect

    data class OpenCashbox(val groupId: String) : GroupDetailsEffect

    data class OpenReports(val groupId: String) : GroupDetailsEffect

    data class OpenInviteLink(val groupId: String) : GroupDetailsEffect

    data class OpenWhatsApp(val groupId: String) : GroupDetailsEffect

    data class OpenMap(val address: String) : GroupDetailsEffect

    data class OpenThread(val groupId: String, val notices: Boolean) : GroupDetailsEffect

    data object Left : GroupDetailsEffect

    /** Minhas cobranças com o pagamento pelo app (FIN-011). */
    data class OpenPayment(val groupId: String, val groupName: String) : GroupDetailsEffect

    /** Copiar a chave Pix é da área de transferência, não do back stack: morre no Root. */
    data class CopyPix(val key: String) : GroupDetailsEffect

    /** Abre o sheet de denúncia por cima do detalhe: também morre no Root. */
    data class ReportGroup(val groupId: String, val groupName: String) : GroupDetailsEffect
}
