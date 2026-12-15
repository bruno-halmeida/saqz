package br.com.saqz.groups.presentation.finance.overview

import br.com.saqz.core.common.formatting.formatBrl
import br.com.saqz.groups.domain.finance.Charge
import br.com.saqz.groups.domain.finance.ChargeKind
import br.com.saqz.groups.domain.finance.ChargeStatus
import br.com.saqz.groups.domain.finance.FinanceDirection
import br.com.saqz.groups.domain.finance.FinanceOverview
import br.com.saqz.groups.domain.finance.FinanceOverviewGroup
import br.com.saqz.groups.domain.finance.FinanceStatementItem
import br.com.saqz.groups.domain.membership.GroupMembership
import br.com.saqz.groups.presentation.photo.memberPhoto
import br.com.saqz.groups.presentation.ui.finance.formatBrlShort
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Quantos meses o filtro de período oferece, contando o atual. */
internal const val FinancePeriodMonths = 6

/** O mês atual primeiro, os anteriores em seguida e o ano corrente por último. */
internal fun financePeriodOptions(today: LocalDate): List<FinancePeriodUi> {
    val firstOfMonth = LocalDate(today.year, today.month, 1)
    val months = (0 until FinancePeriodMonths).map { back ->
        val date = firstOfMonth.minus(DatePeriod(months = back))
        FinancePeriodUi(year = date.year, month = date.month.ordinal + 1)
    }
    return months + FinancePeriodUi(year = today.year)
}

/** Primeiro e último dia do período, inclusive — o mesmo recorte do `pendingCents` do servidor. */
internal fun FinancePeriodUi.dateRange(): ClosedRange<LocalDate> {
    val month = month
    return if (month == null) {
        LocalDate(year, 1, 1)..LocalDate(year, 12, 31)
    } else {
        val start = LocalDate(year, month, 1)
        start..start.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
    }
}

/** O que a carga trouxe; a seleção de grupo recorta isto sem ir ao servidor. */
internal data class FinanceOverviewSnapshot(
    val today: LocalDate,
    val period: FinancePeriodUi,
    val overview: FinanceOverview,
    /** `null`: a busca das cobranças falhou. */
    val receivables: List<FinanceReceivableUi>?,
    /** `null`: a busca do extrato falhou ou o período é o ano. */
    val statement: List<FinanceStatementRowUi>?,
    val statementTruncated: Boolean = false,
)

/** Cobranças pendentes de um grupo que vencem no período, com o nome do roster. */
internal fun receivablesOf(
    group: FinanceOverviewGroup,
    charges: List<Charge>,
    memberships: List<GroupMembership>?,
    period: FinancePeriodUi,
    today: LocalDate,
): List<FinanceReceivableUi> {
    val range = period.dateRange()
    val members = memberships.orEmpty().associateBy { it.userId }
    return charges.mapNotNull { charge ->
        if (charge.status != ChargeStatus.Pending) return@mapNotNull null
        val due = runCatching { LocalDate.parse(charge.dueDate.take(10)) }.getOrNull() ?: return@mapNotNull null
        if (due !in range) return@mapNotNull null
        val member = members[charge.memberId]
        FinanceReceivableUi(
            chargeId = charge.id,
            groupId = group.id,
            groupName = group.name,
            name = charge.guestDisplayName ?: member?.displayName,
            photo = if (charge.guestDisplayName == null) memberPhoto(group.id, charge.memberId, member?.photoTag) else null,
            kind = charge.kind,
            month = charge.month,
            amount = formatBrlShort(charge.amountCents),
            amountCents = charge.amountCents,
            dueDay = due.day,
            dueMonth = due.month.ordinal + 1,
            overdue = due < today,
            version = charge.version,
        )
    }
}

internal fun statementRowsOf(group: FinanceOverviewGroup, items: List<FinanceStatementItem>): List<FinanceStatementRowUi> =
    items.map { item ->
        val date = runCatching { LocalDate.parse(item.occurredAt.take(10)) }.getOrNull()
        val incoming = item.direction == FinanceDirection.In
        val magnitude = if (item.amountCents < 0) -item.amountCents else item.amountCents
        FinanceStatementRowUi(
            id = item.id,
            groupId = group.id,
            groupName = group.name,
            title = item.title,
            amount = (if (incoming) "+ " else "− ") + formatBrlShort(magnitude),
            incoming = incoming,
            day = date?.day,
            month = date?.month?.ordinal?.plus(1),
            occurredAt = item.occurredAt,
        )
    }

/**
 * Recorta a carga para o grupo escolhido. Os números do cartão vêm sempre dos centavos do
 * servidor (totais ou do grupo) — nunca de somar texto nem da lista recente.
 */
internal fun FinanceOverviewSnapshot.toState(previous: FinanceOverviewState): FinanceOverviewState {
    val selected = previous.selectedGroupId?.let { id -> overview.groups.firstOrNull { it.id == id } }
    val selectedId = selected?.id
    val summary = if (selected == null) {
        FinanceOverviewSummaryUi(
            balance = formatBrl(overview.totals.periodBalanceCents),
            isPeriodBalance = true,
            entered = formatBrl(overview.totals.inCents),
            left = formatBrl(overview.totals.outCents),
            groupCount = overview.groups.size,
        )
    } else {
        val periodBalance = selected.periodBalanceCents
        FinanceOverviewSummaryUi(
            balance = formatBrl(periodBalance ?: selected.balanceCents),
            isPeriodBalance = periodBalance != null,
            entered = selected.inCents?.let(::formatBrl),
            left = selected.outCents?.let(::formatBrl),
            groupCount = null,
        )
    }
    val visibleReceivables = receivables?.filter { selectedId == null || it.groupId == selectedId }.orEmpty()
    return previous.copy(
        isLoading = false,
        loadFailed = false,
        selectedGroupId = selectedId,
        groups = overview.groups.map { it.toUi() },
        allGroupsBalance = formatBrlShort(overview.totals.periodBalanceCents),
        allGroupsReceivable = overview.totals.pendingCents.takeIf { it > 0 }?.let(::formatBrlShort),
        summary = summary,
        detailsLoading = false,
        receivablesFailed = receivables == null,
        receivableTotal = formatBrl(visibleReceivables.sumOf { it.amountCents }),
        receivableSections = receivableSections(visibleReceivables),
        statementNeedsMonth = period.isYear,
        statementFailed = !period.isYear && statement == null,
        statementTruncated = statementTruncated,
        statement = statement.orEmpty()
            .filter { selectedId == null || it.groupId == selectedId }
            .sortedWith(compareByDescending<FinanceStatementRowUi> { it.occurredAt }.thenByDescending { it.id }),
        receiptChargeId = previous.receiptChargeId?.takeIf { id -> visibleReceivables.any { it.chargeId == id } },
    )
}

private fun FinanceOverviewGroup.toUi(): FinanceOverviewGroupUi {
    val periodBalance = periodBalanceCents
    return FinanceOverviewGroupUi(
        id = id,
        name = name,
        balance = formatBrlShort(periodBalance ?: balanceCents),
        balanceIsPeriod = periodBalance != null,
        receivable = pendingCents?.takeIf { it > 0 }?.let(::formatBrlShort),
        pendingMonthlyCount = status.pendingMonthlyCount,
        hasBillingConfigured = status.hasBillingConfigured,
    )
}

/** Mensalidades antes das diárias; em cada uma, vencidas antes das que estão no prazo. */
internal fun receivableSections(items: List<FinanceReceivableUi>): List<FinanceReceivableSectionUi> =
    listOf(ChargeKind.Monthly, ChargeKind.Game).mapNotNull { kind ->
        val ofKind = items.filter { it.kind == kind }
            .sortedWith(
                compareBy<FinanceReceivableUi>({ it.dueMonth }, { it.dueDay }, { it.name.orEmpty() }, { it.chargeId }),
            )
        if (ofKind.isEmpty()) return@mapNotNull null
        FinanceReceivableSectionUi(
            kind = kind,
            total = formatBrl(ofKind.sumOf { it.amountCents }),
            groups = listOf(true, false).mapNotNull { overdue ->
                val bucket = ofKind.filter { it.overdue == overdue }
                if (bucket.isEmpty()) null else FinanceReceivableGroupUi(overdue, formatBrl(bucket.sumOf { it.amountCents }), bucket)
            },
        )
    }
