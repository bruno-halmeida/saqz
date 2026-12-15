package br.com.saqz.groups.presentation.finance.overview

import androidx.compose.runtime.Immutable
import br.com.saqz.groups.domain.finance.ChargeKind
import br.com.saqz.groups.domain.finance.FinanceOverviewQuery
import br.com.saqz.groups.domain.finance.PaidMethod
import br.com.saqz.groups.presentation.photo.MemberPhoto

/** Um período do filtro: um mês ([month] 1–12) ou o ano inteiro ([month] `null`). */
@Immutable
data class FinancePeriodUi(
    val year: Int,
    val month: Int? = null,
) {
    val query: FinanceOverviewQuery
        get() = if (month == null) FinanceOverviewQuery(year = year) else FinanceOverviewQuery(month = monthKey)

    /** "2026-12"; `null` no ano. */
    val monthKey: String?
        get() = month?.let { "$year-${it.toString().padStart(2, '0')}" }

    val isYear: Boolean get() = month == null
}

enum class FinanceOverviewTab { Receivable, Statement }

/** O que o extrato mostra: tudo, só entradas (toque em "Entrou") ou só saídas (toque em "Saiu"). */
enum class FinanceStatementFilter { All, In, Out }

/** Linha do filtro de grupo; [periodBalance] é o saldo do período e cai para o acumulado no servidor antigo. */
@Immutable
data class FinanceOverviewGroupUi(
    val id: String,
    val name: String,
    /** Saldo do período ("R$ 420") ou, sem os números do período, o saldo acumulado do caixa. */
    val balance: String,
    /** `false`: [balance] é o saldo acumulado (servidor antigo). */
    val balanceIsPeriod: Boolean,
    /** "R$ 120"; `null` quando não há nada a receber no período ou o servidor não mandou. */
    val receivable: String?,
    val pendingMonthlyCount: Int,
    val hasBillingConfigured: Boolean,
)

/** O cartão de cima: saldo do período, o que entrou e o que saiu, do recorte escolhido. */
@Immutable
data class FinanceOverviewSummaryUi(
    /** Saldo do período (entrou − saiu); com [isPeriodBalance] falso, é o saldo acumulado do grupo. */
    val balance: String = "",
    val isPeriodBalance: Boolean = true,
    /** `null`: o servidor antigo não manda entrada e saída por grupo. */
    val entered: String? = null,
    val left: String? = null,
    /** Quantos grupos o "Todos" soma; `null` com um grupo escolhido. */
    val groupCount: Int? = null,
)

/** Cobrança pendente do período, pronta para o "Recebi". */
@Immutable
data class FinanceReceivableUi(
    val chargeId: String,
    val groupId: String,
    val groupName: String,
    /** `null`: a pessoa saiu do grupo e o nome não veio; a tela usa "Membro". */
    val name: String?,
    val photo: MemberPhoto? = null,
    val kind: ChargeKind,
    /** "2026-12" da mensalidade. */
    val month: String?,
    val amount: String,
    val amountCents: Long,
    val dueDay: Int,
    val dueMonth: Int,
    val overdue: Boolean,
    val version: Long,
)

/** Um bloco "Vencidas · 2 · R$ 80,00" ou "No prazo · 3 · R$ 140,00". */
@Immutable
data class FinanceReceivableGroupUi(
    val overdue: Boolean,
    val total: String,
    val items: List<FinanceReceivableUi>,
)

/** "Mensalidades" ou "Diárias", com o total e os blocos vencidas/no prazo. */
@Immutable
data class FinanceReceivableSectionUi(
    val kind: ChargeKind,
    val total: String,
    val groups: List<FinanceReceivableGroupUi>,
)

@Immutable
data class FinanceStatementRowUi(
    val id: String,
    val groupId: String,
    val groupName: String,
    val title: String,
    val amount: String,
    val incoming: Boolean,
    val day: Int?,
    val month: Int?,
    /** ISO do servidor, só para ordenar os grupos juntos do mais recente ao mais antigo. */
    val occurredAt: String,
)

@Immutable
data class FinanceNewEntryUi(
    /** Grupo do lançamento; `null` enquanto a pessoa não escolheu (Todos com mais de um grupo). */
    val groupId: String?,
    val out: Boolean = true,
)

@Immutable
data class FinanceOverviewState(
    val isLoading: Boolean = true,
    /** Puxar para atualizar em andamento (GER-002); o caixa continua na tela. */
    val isRefreshing: Boolean = false,
    /** O último puxar falhou: o caixa fica e o aviso aparece. */
    val refreshFailed: Boolean = false,
    val loadFailed: Boolean = false,
    val periods: List<FinancePeriodUi> = emptyList(),
    /** `null`: o mês atual, que acompanha a virada do mês. */
    val selectedPeriod: FinancePeriodUi? = null,
    /** `null`: todos os grupos. */
    val selectedGroupId: String? = null,
    val groups: List<FinanceOverviewGroupUi> = emptyList(),
    /** Linha "Todos os grupos" do filtro. */
    val allGroupsBalance: String = "",
    val allGroupsReceivable: String? = null,
    val summary: FinanceOverviewSummaryUi = FinanceOverviewSummaryUi(),
    val tab: FinanceOverviewTab = FinanceOverviewTab.Receivable,
    val statementFilter: FinanceStatementFilter = FinanceStatementFilter.All,
    val detailsLoading: Boolean = false,
    val receivablesFailed: Boolean = false,
    val receivableTotal: String = "",
    val receivableSections: List<FinanceReceivableSectionUi> = emptyList(),
    val statementFailed: Boolean = false,
    /** O extrato é por mês: no ano a aba pede um mês. */
    val statementNeedsMonth: Boolean = false,
    /** Algum grupo passou do teto de páginas: só os lançamentos mais recentes aparecem. */
    val statementTruncated: Boolean = false,
    val statement: List<FinanceStatementRowUi> = emptyList(),
    val periodSheetOpen: Boolean = false,
    val groupSheetOpen: Boolean = false,
    val newEntry: FinanceNewEntryUi? = null,
    val receiptChargeId: String? = null,
    val receivingChargeId: String? = null,
    val receiptFailed: Boolean = false,
) {
    val isEmpty: Boolean
        get() = !isLoading && !loadFailed && groups.isEmpty()

    val period: FinancePeriodUi?
        get() = selectedPeriod ?: periods.firstOrNull()

    val selectedGroup: FinanceOverviewGroupUi?
        get() = selectedGroupId?.let { id -> groups.firstOrNull { it.id == id } }

    val receiptCharge: FinanceReceivableUi?
        get() = receiptChargeId?.let { id ->
            receivableSections.asSequence().flatMap { it.groups }.flatMap { it.items }.firstOrNull { it.chargeId == id }
        }

    val visibleStatement: List<FinanceStatementRowUi>
        get() = when (statementFilter) {
            FinanceStatementFilter.All -> statement
            FinanceStatementFilter.In -> statement.filter { it.incoming }
            FinanceStatementFilter.Out -> statement.filterNot { it.incoming }
        }

    /** O "Lançar" só existe com algum grupo administrado. */
    val canLaunch: Boolean
        get() = !isLoading && !loadFailed && groups.isNotEmpty()
}

sealed interface FinanceOverviewIntent {
    sealed interface Filter : FinanceOverviewIntent
    data object OpenPeriods : Filter
    data object DismissPeriods : Filter
    data class SelectPeriod(val period: FinancePeriodUi) : Filter

    data object OpenGroups : Filter
    data object DismissGroups : Filter

    /** `null`: todos os grupos. */
    data class SelectGroup(val groupId: String?) : Filter

    /** Abre o caixa do grupo (as ações completas de cobrança ficam lá). */
    data class OpenGroup(val groupId: String) : FinanceOverviewIntent

    data class SelectTab(val tab: FinanceOverviewTab) : FinanceOverviewIntent

    /** Toque em "Entrou"/"Saiu": abre o extrato só com entradas ou saídas; [FinanceStatementFilter.All] volta a tudo. */
    data class FilterStatement(val filter: FinanceStatementFilter) : FinanceOverviewIntent

    sealed interface Entry : FinanceOverviewIntent
    data object OpenNewEntry : Entry
    data class NewEntryGroup(val groupId: String) : Entry
    data class NewEntryKind(val out: Boolean) : Entry
    data object ConfirmNewEntry : Entry
    data object DismissNewEntry : Entry

    data class OpenReceipt(val chargeId: String) : FinanceOverviewIntent
    data class ConfirmReceipt(val paidMethod: PaidMethod) : FinanceOverviewIntent
    data object DismissReceipt : FinanceOverviewIntent
    data object DismissReceiptFailed : FinanceOverviewIntent

    data object TabActive : FinanceOverviewIntent

    /** Puxar para atualizar (GER-002): recarga por baixo com a bola na tela e aviso se falhar. */
    data object PullRefresh : FinanceOverviewIntent

    data object DismissRefreshFailed : FinanceOverviewIntent
    data object Retry : FinanceOverviewIntent

    /** A receber ou extrato falharam com o resumo na tela: recarrega por baixo. */
    data object RetryDetails : FinanceOverviewIntent
}

sealed interface FinanceOverviewEffect {
    data class OpenGroup(val groupId: String) : FinanceOverviewEffect

    /** Abre a rota de lançamento do grupo; [out] `true` abre a Saída. */
    data class OpenNewEntry(val groupId: String, val out: Boolean) : FinanceOverviewEffect
}
