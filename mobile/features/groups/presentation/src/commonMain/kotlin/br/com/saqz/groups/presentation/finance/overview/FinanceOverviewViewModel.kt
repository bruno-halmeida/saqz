package br.com.saqz.groups.presentation.finance.overview

import androidx.lifecycle.viewModelScope
import br.com.saqz.core.common.mvi.MviViewModel
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.finance.ChargeStatus
import br.com.saqz.groups.domain.finance.ChargeStatusCommand
import br.com.saqz.groups.domain.finance.FinanceError
import br.com.saqz.groups.domain.finance.FinanceOverview
import br.com.saqz.groups.domain.finance.FinanceOverviewGateway
import br.com.saqz.groups.domain.finance.FinanceOverviewGroup
import br.com.saqz.groups.domain.finance.FinanceStatementGateway
import br.com.saqz.groups.domain.finance.FinanceStatementItem
import br.com.saqz.groups.domain.finance.FinanceStatementQuery
import br.com.saqz.groups.domain.finance.FinanceVersionToken
import br.com.saqz.groups.domain.finance.OrganizerFinanceGateway
import br.com.saqz.groups.domain.finance.PaidMethod
import br.com.saqz.groups.domain.membership.GroupMembershipGateway
import br.com.saqz.groups.port.GroupNowPort
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Financeiro do organizador: o resumo vem de `GET /api/me/finance/overview` (só grupos que a
 * pessoa administra); "A receber" e "Extrato" vêm das cobranças e do extrato de cada grupo, no
 * mesmo período. A troca de grupo recorta o que já foi carregado; a troca de período recarrega.
 */
class FinanceOverviewViewModel(
    private val gateway: FinanceOverviewGateway,
    private val nowPort: GroupNowPort,
    private val organizerFinanceGateway: OrganizerFinanceGateway,
    private val membershipGateway: GroupMembershipGateway,
    private val statementGateway: FinanceStatementGateway,
) : MviViewModel<FinanceOverviewState, FinanceOverviewIntent, FinanceOverviewEffect>(
    initialState = FinanceOverviewState(periods = financePeriodOptions(financeOverviewDate(nowPort.now()))),
) {
    private var loadGeneration = 0L
    private var loadInFlight = false
    private var snapshot: FinanceOverviewSnapshot? = null

    /** Geração da carga que um puxão acompanha — só ela avisa quando falha. */
    private var pulledGeneration = -1L

    init {
        load()
    }

    override fun handleIntent(intent: FinanceOverviewIntent) {
        when (intent) {
            is FinanceOverviewIntent.Filter -> handleFilter(intent)
            is FinanceOverviewIntent.Entry -> handleEntry(intent)
            is FinanceOverviewIntent.OpenGroup -> if (state.value.groups.any { it.id == intent.groupId }) {
                emit(FinanceOverviewEffect.OpenGroup(intent.groupId))
            }
            is FinanceOverviewIntent.SelectTab -> update { it.copy(tab = intent.tab) }
            is FinanceOverviewIntent.FilterStatement -> update {
                it.copy(statementFilter = intent.filter, tab = FinanceOverviewTab.Statement)
            }
            is FinanceOverviewIntent.OpenReceipt -> openReceipt(intent.chargeId)
            is FinanceOverviewIntent.ConfirmReceipt -> confirmReceipt(intent.paidMethod)
            FinanceOverviewIntent.DismissReceipt -> update { it.copy(receiptChargeId = null) }
            FinanceOverviewIntent.DismissReceiptFailed -> update { it.copy(receiptFailed = false) }
            FinanceOverviewIntent.TabActive -> if (!isFirstAppearance()) refresh()
            FinanceOverviewIntent.Retry -> load()
            FinanceOverviewIntent.RetryDetails -> retryDetails()
            FinanceOverviewIntent.PullRefresh -> pullRefresh()
            FinanceOverviewIntent.DismissRefreshFailed -> update { it.copy(refreshFailed = false) }
        }
    }

    private fun handleFilter(intent: FinanceOverviewIntent.Filter) {
        when (intent) {
            FinanceOverviewIntent.OpenPeriods -> if (!state.value.isLoading) update { it.copy(periodSheetOpen = true) }
            FinanceOverviewIntent.DismissPeriods -> update { it.copy(periodSheetOpen = false) }
            is FinanceOverviewIntent.SelectPeriod -> selectPeriod(intent.period)
            FinanceOverviewIntent.OpenGroups -> if (state.value.groups.isNotEmpty()) update { it.copy(groupSheetOpen = true) }
            FinanceOverviewIntent.DismissGroups -> update { it.copy(groupSheetOpen = false) }
            is FinanceOverviewIntent.SelectGroup -> selectGroup(intent.groupId)
        }
    }

    private fun handleEntry(intent: FinanceOverviewIntent.Entry) {
        when (intent) {
            FinanceOverviewIntent.OpenNewEntry -> openNewEntry()
            is FinanceOverviewIntent.NewEntryGroup -> update { current ->
                val entry = current.newEntry
                if (entry == null || current.groups.none { it.id == intent.groupId }) current
                else current.copy(newEntry = entry.copy(groupId = intent.groupId))
            }
            is FinanceOverviewIntent.NewEntryKind -> update { current ->
                current.newEntry?.let { current.copy(newEntry = it.copy(out = intent.out)) } ?: current
            }
            FinanceOverviewIntent.ConfirmNewEntry -> confirmNewEntry()
            FinanceOverviewIntent.DismissNewEntry -> update { it.copy(newEntry = null) }
        }
    }

    private fun selectPeriod(period: FinancePeriodUi) {
        val current = state.value
        if (period !in current.periods) return
        // O primeiro é o mês atual: guardar `null` faz a escolha acompanhar a virada do mês.
        val selection = period.takeIf { it != current.periods.firstOrNull() }
        update { it.copy(selectedPeriod = selection, periodSheetOpen = false) }
        if (period == current.period && !current.loadFailed) return
        load()
    }

    private fun selectGroup(groupId: String?) {
        val current = state.value
        if (groupId != null && current.groups.none { it.id == groupId }) return
        val loaded = snapshot
        update {
            val next = it.copy(selectedGroupId = groupId, groupSheetOpen = false, receiptChargeId = null)
            // Com as listas ainda chegando, o recorte usa o resumo novo e a espera continua.
            loaded?.toState(next)?.copy(detailsLoading = it.detailsLoading) ?: next
        }
    }

    private fun openNewEntry() {
        val current = state.value
        if (!current.canLaunch) return
        val groupId = current.selectedGroupId ?: current.groups.singleOrNull()?.id
        update { it.copy(newEntry = FinanceNewEntryUi(groupId = groupId)) }
    }

    private fun confirmNewEntry() {
        val entry = state.value.newEntry ?: return
        val groupId = entry.groupId?.takeIf { id -> state.value.groups.any { it.id == id } } ?: return
        update { it.copy(newEntry = null) }
        emit(FinanceOverviewEffect.OpenNewEntry(groupId, entry.out))
    }

    private fun openReceipt(chargeId: String) {
        val current = state.value
        if (current.receivingChargeId != null) return
        val known = current.receivableSections.any { section ->
            section.groups.any { bucket -> bucket.items.any { it.chargeId == chargeId } }
        }
        if (known) update { it.copy(receiptChargeId = chargeId, receiptFailed = false) }
    }

    /** Trava de toque duplo: com uma baixa em curso o segundo toque é ignorado. */
    private fun confirmReceipt(paidMethod: PaidMethod) {
        val current = state.value
        if (current.receivingChargeId != null || current.isLoading) return
        val charge = current.receiptCharge ?: return
        update { it.copy(receiptChargeId = null, receivingChargeId = charge.chargeId, receiptFailed = false) }
        viewModelScope.launch {
            val result = organizerFinanceGateway.updateChargeStatus(
                groupId = GroupId(charge.groupId),
                chargeId = charge.chargeId,
                version = FinanceVersionToken("\"${charge.version}\""),
                command = ChargeStatusCommand(ChargeStatus.Paid, paidMethod = paidMethod),
            )
            when (result) {
                is SaqzResult.Success -> {
                    // Sai da lista na hora; o resumo (entrou, saldo, a receber) volta do servidor na recarga.
                    snapshot = snapshot?.let { loaded ->
                        loaded.copy(receivables = loaded.receivables?.filterNot { it.chargeId == charge.chargeId })
                    }
                    update { previous ->
                        val next = previous.copy(receivingChargeId = null)
                        snapshot?.toState(next) ?: next
                    }
                    load(softRefresh = true)
                }
                is SaqzResult.Failure -> {
                    update { it.copy(receivingChargeId = null, receiptFailed = true) }
                    // Versão velha: recarrega por baixo para a próxima tentativa sair com a versão certa.
                    if (result.error == FinanceError.Conflict) load(softRefresh = true)
                }
            }
        }
    }

    /**
     * A aba reaparece (troca de aba, volta de filha, primeiro plano): recarga por baixo — sem
     * esqueleto e sem tela de erro. Com carga em voo é ignorado; sem conteúdo (erro) carrega por inteiro.
     */
    private fun refresh() {
        val current = state.value
        if (loadInFlight || current.isLoading) return
        load(softRefresh = !current.loadFailed)
    }

    private fun retryDetails() {
        val current = state.value
        if (loadInFlight || current.isLoading || current.loadFailed) return
        update { it.copy(detailsLoading = true, receivablesFailed = false, statementFailed = false) }
        load(softRefresh = true)
    }

    /** GER-002: com carga no ar o puxão pega carona nela — a bola mostra a espera e a falha dela avisa. */
    private fun pullRefresh() {
        val current = state.value
        if (current.isLoading || current.loadFailed || current.isRefreshing) return
        update { it.copy(isRefreshing = true, refreshFailed = false) }
        if (loadInFlight) {
            pulledGeneration = loadGeneration
            return
        }
        // Antes do `load`: a falha pode chegar antes de ele voltar.
        pulledGeneration = loadGeneration + 1
        load(softRefresh = true)
    }

    private fun load(softRefresh: Boolean = false) {
        val today = financeOverviewDate(nowPort.now())
        // As opções são recalculadas a cada carga: na virada do mês "o mês atual" passa a ser o novo.
        val periods = financePeriodOptions(today)
        val chosen = state.value.selectedPeriod?.takeIf { it in periods }
        val period = chosen ?: periods.first()
        val generation = ++loadGeneration
        loadInFlight = true
        update {
            if (softRefresh) {
                it.copy(periods = periods, selectedPeriod = chosen)
            } else {
                it.copy(
                    isLoading = true,
                    loadFailed = false,
                    periods = periods,
                    selectedPeriod = chosen,
                    receiptChargeId = null,
                    newEntry = null,
                )
            }
        }
        if (!softRefresh) snapshot = null
        val job = viewModelScope.launch {
            val overview = when (val result = gateway.overview(period.query)) {
                is SaqzResult.Failure -> {
                    if (generation != loadGeneration) return@launch
                    if (!softRefresh) update { it.copy(isLoading = false, loadFailed = true) }
                    if (generation == pulledGeneration) update { it.copy(refreshFailed = true) }
                    return@launch
                }
                is SaqzResult.Success -> result.value
            }
            if (generation != loadGeneration) return@launch
            if (!softRefresh) {
                // O resumo aparece já; as listas chegam em seguida.
                val partial = FinanceOverviewSnapshot(today, period, overview, receivables = emptyList(), statement = emptyList())
                snapshot = partial
                update { partial.toState(it).copy(detailsLoading = true) }
            }
            val loaded = loadDetails(overview, period, today)
            if (generation != loadGeneration) return@launch
            snapshot = loaded
            update { loaded.toState(it) }
        }
        job.invokeOnCompletion {
            if (generation == loadGeneration) {
                loadInFlight = false
                update { it.copy(isRefreshing = false, detailsLoading = false) }
            }
        }
    }

    private suspend fun loadDetails(
        overview: FinanceOverview,
        period: FinancePeriodUi,
        today: LocalDate,
    ): FinanceOverviewSnapshot = coroutineScope {
        val perGroup = overview.groups.map { group -> async { groupDetails(group, period, today) } }.awaitAll()
        val receivables = if (perGroup.any { it.receivables == null }) null else perGroup.flatMap { it.receivables.orEmpty() }
        val statement = when {
            period.isYear -> null
            perGroup.any { it.statement == null } -> null
            else -> perGroup.flatMap { it.statement.orEmpty() }
        }
        FinanceOverviewSnapshot(
            today = today,
            period = period,
            overview = overview,
            receivables = receivables,
            statement = statement,
            statementTruncated = perGroup.any { it.statementTruncated },
        )
    }

    private suspend fun groupDetails(
        group: FinanceOverviewGroup,
        period: FinancePeriodUi,
        today: LocalDate,
    ): GroupDetails = coroutineScope {
        val groupId = GroupId(group.id)
        val charges = async { organizerFinanceGateway.charges(groupId) }
        // Sem o roster a cobrança continua na lista, só sem nome e foto.
        val members = async { (membershipGateway.listMemberships(groupId) as? SaqzResult.Success)?.value }
        val statement = async { period.monthKey?.let { monthStatement(groupId, it) } }
        val receivables = (charges.await() as? SaqzResult.Success)?.value?.charges
            ?.let { receivablesOf(group, it, members.await(), period, today) }
        val page = statement.await()
        GroupDetails(
            receivables = receivables,
            statement = page?.items?.let { statementRowsOf(group, it) },
            statementTruncated = page?.truncated == true,
        )
    }

    /** O servidor aceita no máximo 100 por página: segue o `hasMore` até [StatementPages] páginas. */
    private suspend fun monthStatement(groupId: GroupId, monthKey: String): StatementItems? {
        var items = emptyList<FinanceStatementItem>()
        repeat(StatementPages) {
            val query = FinanceStatementQuery(month = monthKey, limit = StatementPageSize, offset = items.size)
            val page = (statementGateway.statement(groupId, query) as? SaqzResult.Success)?.value ?: return null
            items = items + page.items
            if (!page.hasMore) return StatementItems(items, truncated = false)
        }
        return StatementItems(items, truncated = true)
    }

    private class GroupDetails(
        val receivables: List<FinanceReceivableUi>?,
        val statement: List<FinanceStatementRowUi>?,
        val statementTruncated: Boolean,
    )

    private class StatementItems(val items: List<FinanceStatementItem>, val truncated: Boolean)

    private companion object {
        const val StatementPageSize = 100
        const val StatementPages = 5
    }
}

internal fun financeOverviewDate(now: Instant): LocalDate =
    now.toLocalDateTime(TimeZone.currentSystemDefault()).date
