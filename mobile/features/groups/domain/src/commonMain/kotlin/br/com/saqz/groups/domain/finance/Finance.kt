package br.com.saqz.groups.domain.finance

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzError
import br.com.saqz.domain.SaqzResult
import kotlin.jvm.JvmInline

enum class ChargeKind {
    Game,
    Monthly,
}

enum class ChargeStatus {
    Pending,
    Paid,
    Waived,
    Cancelled,
}

enum class PaidMethod {
    Pix,
    Cash,
    Other,
}

/** Meio do pagamento feito pelo app (FIN-014): a cobrança paga pelo app diz "pelo app · Pix" ou "pelo app · cartão". */
enum class AppPaymentMethod {
    Pix,
    Card,
}

enum class ExpenseCategory {
    Venue,
    Equipment,
    Referee,
    Other,
    Racha,
    /** Só entrada (FIN-006). */
    Sponsorship,
    /** Só entrada (FIN-006). */
    Sale,
}

enum class FinanceDirection {
    In,
    Out,
}

enum class ExpenseStatus {
    Active,
    Voided,
}

enum class ExpenseAction {
    Created,
    Edited,
    Voided,
}

@JvmInline
value class FinanceVersionToken(val value: String)

data class ChargeAudit(
    val actorId: String,
    val oldStatus: ChargeStatus,
    val newStatus: ChargeStatus,
    val note: String? = null,
    val occurredAt: String,
)

data class Charge(
    val id: String,
    val groupId: GroupId,
    val memberId: String,
    val kind: ChargeKind,
    val gameId: String? = null,
    val month: String? = null,
    val amountCents: Long,
    val dueDate: String,
    val status: ChargeStatus,
    val reviewRequired: Boolean = false,
    val version: Long,
    val audit: List<ChargeAudit>,
    val paidMethod: PaidMethod? = null,
    /** Nome do convidado quando a cobrança de jogo é de um "+1" do membro; senão `null`. */
    val guestDisplayName: String? = null,
    /** A pessoa desistiu depois de confirmada e a cobrança segue pendente; o organizador decide. */
    val withdrew: Boolean = false,
    /** Cobrança com ordem de pagamento eletrônica: a baixa veio do pagamento e não se desfaz à mão. */
    val electronicOrder: Boolean = false,
    /** PRES-016: confirmou, não apareceu e a diária segue pendente; o gestor cobra ou dispensa. */
    val noShow: Boolean = false,
    /** FIN-010: o que o atleta paga pelo app, fixado quando a cobrança nasce; `null` = [amountCents]. */
    val payableCents: Long? = null,
    /** FIN-014: quitada pelo app (`settledBy=APP`), com o meio em [appMethod]. Não se desfaz à mão. */
    val settledByApp: Boolean = false,
    val appMethod: AppPaymentMethod? = null,
    /** DEB-150: a pessoa da diária está na espera do jogo ("Na espera" antes do início, "Não liberado" depois). */
    val waitlisted: Boolean = false,
) {
    /** Cobrança cuja baixa veio de pagamento eletrônico: o "Desfazer" não aparece. */
    val settledElectronically: Boolean get() = electronicOrder || settledByApp
}

data class ChargeTotals(
    val pendingCents: Long,
    val paidCents: Long,
    val waivedCents: Long,
    val cancelledCents: Long,
)

data class ChargeList(
    val charges: List<Charge>,
    val totals: ChargeTotals? = null,
)

data class VersionedCharge(
    val charge: Charge,
    val version: FinanceVersionToken,
)

data class MonthlyChargeCommand(
    val requestId: String,
    val month: String,
    val amountCents: Long,
    val dueDate: String,
    val memberIds: Set<String>,
)

data class ChargeStatusCommand(
    val status: ChargeStatus,
    val note: String? = null,
    val paidMethod: PaidMethod? = null,
)

data class ExpenseAudit(
    val actorId: String,
    val action: ExpenseAction,
    val occurredAt: String,
)

data class Expense(
    val id: String,
    val groupId: GroupId,
    val description: String,
    val amountCents: Long,
    val expenseDate: String,
    val category: ExpenseCategory,
    val customCategory: String? = null,
    val notes: String? = null,
    val status: ExpenseStatus,
    val version: Long,
    val audit: List<ExpenseAudit>,
    val direction: FinanceDirection = FinanceDirection.Out,
    /** FIN-014: a saída "Taxas de serviço e pagamento" que o recebimento lança sozinho; não se edita. */
    val automatic: Boolean = false,
)

data class ExpenseList(
    val expenses: List<Expense>,
    val activeTotalCents: Long,
)

data class VersionedExpense(
    val expense: Expense,
    val version: FinanceVersionToken,
)

data class ExpenseWriteCommand(
    val requestId: String? = null,
    val description: String,
    val amountCents: Long,
    val expenseDate: String,
    val category: ExpenseCategory,
    val customCategory: String? = null,
    val notes: String? = null,
    val direction: FinanceDirection? = null,
)

data class FinanceStatementQuery(
    val month: String? = null,
    val direction: FinanceDirection? = null,
    val limit: Int = 20,
    val offset: Int = 0,
)

data class FinanceStatementItem(
    val id: String,
    val type: String,
    val direction: FinanceDirection,
    val title: String,
    val category: String,
    val paidMethod: PaidMethod?,
    val occurredAt: String,
    val amountCents: Long,
    /** Entrada paga pelo app, com o meio (FIN-014). */
    val appMethod: AppPaymentMethod? = null,
    /** Saída automática das taxas do recebimento. */
    val automatic: Boolean = false,
)

data class FinanceStatementSummary(
    val totalInCents: Long,
    val totalOutCents: Long,
    val periodBalanceCents: Long,
    /** Já soma [openingBalanceCents] (FIN-006). */
    val accumulatedBalanceCents: Long,
    /** `null` no servidor antigo ou quando ninguém respondeu o saldo inicial. */
    val openingBalanceCents: Long? = null,
)

data class FinanceStatementPage(
    val month: String,
    val items: List<FinanceStatementItem>,
    val summary: FinanceStatementSummary,
    val limit: Int,
    val offset: Int,
    val hasMore: Boolean,
)

data class FinanceOverviewQuery(
    val month: String? = null,
    val year: Int? = null,
)

data class FinanceOverviewPeriod(
    val month: String?,
    val year: Int?,
)

data class FinanceOverviewTotals(
    /** Soma dos saldos acumulados dos grupos, sem recorte de período. */
    val balanceCents: Long,
    val inCents: Long,
    val outCents: Long,
    val pendingCents: Long,
) {
    /** Saldo do período: o que entrou menos o que saiu. */
    val periodBalanceCents: Long get() = inCents - outCents
}

data class FinanceOverviewGroupStatus(
    val pendingMonthlyCount: Int,
    val hasBillingConfigured: Boolean,
)

data class FinanceOverviewGroup(
    val id: String,
    val name: String,
    /** Saldo acumulado do caixa do grupo (com o saldo inicial), sem recorte de período. */
    val balanceCents: Long,
    val status: FinanceOverviewGroupStatus,
    /** Entradas do período pedido, pelas mesmas regras de [FinanceOverviewTotals.inCents]; `null` no servidor antigo. */
    val inCents: Long? = null,
    /** Saídas do período pedido; `null` no servidor antigo. */
    val outCents: Long? = null,
    /** Cobranças pendentes que vencem no período pedido; `null` no servidor antigo. */
    val pendingCents: Long? = null,
) {
    /** Saldo do período (entrou − saiu); `null` quando o servidor não mandou os dois. */
    val periodBalanceCents: Long?
        get() = if (inCents != null && outCents != null) inCents - outCents else null
}

data class FinanceOverviewTransaction(
    val id: String,
    val groupId: String,
    val groupName: String,
    val kind: String,
    val direction: FinanceDirection?,
    val memberName: String?,
    val description: String?,
    val amountCents: Long,
    val occurredAt: String,
)

data class FinanceOverview(
    val period: FinanceOverviewPeriod,
    val totals: FinanceOverviewTotals,
    val groups: List<FinanceOverviewGroup>,
    val recentTransactions: List<FinanceOverviewTransaction>,
)

data class FinanceTotals(
    val pendingChargeCents: Long,
    val paidChargeCents: Long,
    val waivedChargeCents: Long,
    val cancelledChargeCents: Long,
    val activeExpenseCents: Long,
)

sealed interface FinanceError : SaqzError {
    data class Validation(val error: DataError.Validation) : FinanceError
    data object HiddenResource : FinanceError
    data object Forbidden : FinanceError
    data object Conflict : FinanceError
    data object PreconditionRequired : FinanceError
    data object InvalidLifecycle : FinanceError
    data object Authentication : FinanceError
    data class Data(val error: DataError) : FinanceError
}

interface AthleteFinanceGateway {
    suspend fun ownCharges(groupId: GroupId): SaqzResult<ChargeList, FinanceError>
}

interface FinanceStatementGateway {
    suspend fun statement(
        groupId: GroupId,
        query: FinanceStatementQuery = FinanceStatementQuery(),
    ): SaqzResult<FinanceStatementPage, FinanceError>
}

interface FinanceOverviewGateway {
    suspend fun overview(
        query: FinanceOverviewQuery = FinanceOverviewQuery(),
    ): SaqzResult<FinanceOverview, FinanceError>
}

interface OrganizerFinanceGateway {
    suspend fun charges(groupId: GroupId): SaqzResult<ChargeList, FinanceError>

    suspend fun generateMonthly(
        groupId: GroupId,
        command: MonthlyChargeCommand,
    ): SaqzResult<ChargeList, FinanceError>

    suspend fun updateChargeStatus(
        groupId: GroupId,
        chargeId: String,
        version: FinanceVersionToken,
        command: ChargeStatusCommand,
    ): SaqzResult<VersionedCharge, FinanceError>

    /** Dá por conferida a revisão de uma cobrança de jogo cancelado. Não muda o status. */
    suspend fun resolveChargeReview(
        groupId: GroupId,
        chargeId: String,
        version: FinanceVersionToken,
    ): SaqzResult<VersionedCharge, FinanceError>

    suspend fun expenses(groupId: GroupId): SaqzResult<ExpenseList, FinanceError>

    suspend fun createExpense(
        groupId: GroupId,
        command: ExpenseWriteCommand,
    ): SaqzResult<VersionedExpense, FinanceError>

    suspend fun editExpense(
        groupId: GroupId,
        expenseId: String,
        version: FinanceVersionToken,
        command: ExpenseWriteCommand,
    ): SaqzResult<VersionedExpense, FinanceError>

    suspend fun voidExpense(
        groupId: GroupId,
        expenseId: String,
        version: FinanceVersionToken,
    ): SaqzResult<VersionedExpense, FinanceError>

    suspend fun totals(groupId: GroupId): SaqzResult<FinanceTotals, FinanceError>
}
