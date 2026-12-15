package br.com.saqz.groups.presentation.ui.finance.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import br.com.saqz.designsystem.SaqzAvatar
import br.com.saqz.designsystem.SaqzBottomSheet
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzDivider
import br.com.saqz.designsystem.SaqzFinanceChoiceRow
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzSegmented
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.finance.ChargeKind
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewGroupUi
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewIntent
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewState
import br.com.saqz.groups.presentation.finance.overview.FinancePeriodUi
import br.com.saqz.groups.presentation.finance.overview.FinanceReceivableUi
import br.com.saqz.groups.presentation.ui.finance.groupcash.DebtorUi
import br.com.saqz.groups.presentation.ui.finance.sheets.ReceiptSheet
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.finance_all_groups
import br.com.saqz.groups.resources.finance_day_month
import br.com.saqz.groups.resources.finance_due_on_time
import br.com.saqz.groups.resources.finance_due_overdue
import br.com.saqz.groups.resources.finance_group_receivable
import br.com.saqz.groups.resources.finance_group_sheet_period
import br.com.saqz.groups.resources.finance_group_sheet_period_legacy
import br.com.saqz.groups.resources.finance_group_sheet_title
import br.com.saqz.groups.resources.finance_member_fallback
import br.com.saqz.groups.resources.finance_month_short_1
import br.com.saqz.groups.resources.finance_month_short_10
import br.com.saqz.groups.resources.finance_month_short_11
import br.com.saqz.groups.resources.finance_month_short_12
import br.com.saqz.groups.resources.finance_month_short_2
import br.com.saqz.groups.resources.finance_month_short_3
import br.com.saqz.groups.resources.finance_month_short_4
import br.com.saqz.groups.resources.finance_month_short_5
import br.com.saqz.groups.resources.finance_month_short_6
import br.com.saqz.groups.resources.finance_month_short_7
import br.com.saqz.groups.resources.finance_month_short_8
import br.com.saqz.groups.resources.finance_month_short_9
import br.com.saqz.groups.resources.finance_new_entry_choose_group
import br.com.saqz.groups.resources.finance_new_entry_continue
import br.com.saqz.groups.resources.finance_new_entry_group
import br.com.saqz.groups.resources.finance_new_entry_in
import br.com.saqz.groups.resources.finance_new_entry_kind
import br.com.saqz.groups.resources.finance_new_entry_out
import br.com.saqz.groups.resources.finance_new_entry_title
import br.com.saqz.groups.resources.finance_overview_all_clear
import br.com.saqz.groups.resources.finance_overview_month_april
import br.com.saqz.groups.resources.finance_overview_month_august
import br.com.saqz.groups.resources.finance_overview_month_december
import br.com.saqz.groups.resources.finance_overview_month_february
import br.com.saqz.groups.resources.finance_overview_month_january
import br.com.saqz.groups.resources.finance_overview_month_july
import br.com.saqz.groups.resources.finance_overview_month_june
import br.com.saqz.groups.resources.finance_overview_month_march
import br.com.saqz.groups.resources.finance_overview_month_may
import br.com.saqz.groups.resources.finance_overview_month_november
import br.com.saqz.groups.resources.finance_overview_month_october
import br.com.saqz.groups.resources.finance_overview_month_september
import br.com.saqz.groups.resources.finance_overview_no_billing
import br.com.saqz.groups.resources.finance_overview_pending_monthly
import br.com.saqz.groups.resources.finance_overview_pending_monthly_one
import br.com.saqz.groups.resources.finance_period_label
import br.com.saqz.groups.resources.finance_period_month_long
import br.com.saqz.groups.resources.finance_period_sheet_title
import br.com.saqz.groups.resources.finance_period_year_long
import br.com.saqz.groups.resources.finance_period_year_short
import br.com.saqz.groups.resources.finance_receipt_reference_game
import br.com.saqz.groups.resources.finance_receipt_reference_monthly
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** As folhas do Financeiro: período, grupo, novo lançamento e o "Recebi" (a mesma folha do caixa do grupo). */
@Composable
internal fun FinanceOverviewSheets(
    state: FinanceOverviewState,
    onIntent: (FinanceOverviewIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Uma raiz só: as folhas se sobrepõem à tela inteira, sem capturar toque quando fechadas.
    Box(modifier) {
        FinancePeriodSheet(state, onIntent)
        FinanceGroupSheet(state, onIntent)
        FinanceNewEntrySheet(state, onIntent)
        val receipt = state.receiptCharge
        ReceiptSheet(
            open = receipt != null,
            debtor = receipt?.let { receiptDebtor(it) },
            onClose = { onIntent(FinanceOverviewIntent.DismissReceipt) },
            onConfirm = { onIntent(FinanceOverviewIntent.ConfirmReceipt(it)) },
        )
    }
}

@Composable
private fun FinancePeriodSheet(state: FinanceOverviewState, onIntent: (FinanceOverviewIntent) -> Unit) {
    val selected = state.period
    SaqzBottomSheet(
        open = state.periodSheetOpen,
        onClose = { onIntent(FinanceOverviewIntent.DismissPeriods) },
        modifier = Modifier.testTag(FinanceOverviewTags.PeriodSheet),
        title = stringResource(Res.string.finance_period_sheet_title),
    ) {
        SaqzCard(Modifier.fillMaxWidth(), padded = false) {
            state.periods.forEachIndexed { index, period ->
                if (index > 0) SaqzDivider()
                SaqzFinanceChoiceRow(
                    title = periodLongLabel(period),
                    selected = period == selected,
                    onClick = { onIntent(FinanceOverviewIntent.SelectPeriod(period)) },
                    modifier = Modifier.testTag(FinanceOverviewTags.period(period)),
                    leading = { SaqzIcon(SaqzIcons.Calendar, tint = SaqzTheme.colors.primary) },
                )
            }
        }
    }
}

@Composable
private fun FinanceGroupSheet(state: FinanceOverviewState, onIntent: (FinanceOverviewIntent) -> Unit) {
    val period = state.period
    val legacy = state.groups.any { !it.balanceIsPeriod }
    SaqzBottomSheet(
        open = state.groupSheetOpen,
        onClose = { onIntent(FinanceOverviewIntent.DismissGroups) },
        modifier = Modifier.testTag(FinanceOverviewTags.GroupSheet),
        title = stringResource(Res.string.finance_group_sheet_title),
        description = period?.let {
            stringResource(
                if (legacy) Res.string.finance_group_sheet_period_legacy else Res.string.finance_group_sheet_period,
                periodLongLabel(it),
            )
        },
    ) {
        SaqzCard(Modifier.fillMaxWidth(), padded = false) {
            SaqzFinanceChoiceRow(
                title = stringResource(Res.string.finance_all_groups),
                selected = state.selectedGroupId == null,
                onClick = { onIntent(FinanceOverviewIntent.SelectGroup(null)) },
                supporting = state.allGroupsReceivable?.let { stringResource(Res.string.finance_group_receivable, it) }
                    ?: stringResource(Res.string.finance_overview_all_clear),
                // No servidor antigo os grupos mostram o saldo em caixa: o "Todos" do período não se compara a eles.
                value = state.allGroupsBalance.takeUnless { legacy },
                modifier = Modifier.testTag(FinanceOverviewTags.AllGroups),
                leading = {
                    Box(
                        Modifier.size(SaqzTheme.metrics.avatarSize).background(SaqzTheme.colors.surfaceSoft, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { SaqzIcon(SaqzIcons.Users, tint = SaqzTheme.colors.primary) }
                },
            )
            state.groups.forEach { group ->
                SaqzDivider()
                SaqzFinanceChoiceRow(
                    title = group.name,
                    selected = state.selectedGroupId == group.id,
                    onClick = { onIntent(FinanceOverviewIntent.SelectGroup(group.id)) },
                    supporting = groupStatus(group),
                    value = group.balance,
                    modifier = Modifier.testTag(FinanceOverviewTags.group(group.id)),
                    leading = { SaqzAvatar(name = group.name) },
                )
            }
        }
    }
}

@Composable
private fun groupStatus(group: FinanceOverviewGroupUi): String {
    group.receivable?.let { return stringResource(Res.string.finance_group_receivable, it) }
    // Servidor antigo: sem o "a receber" do período, fica o status das mensalidades.
    return when {
        !group.balanceIsPeriod && group.pendingMonthlyCount == 1 -> stringResource(Res.string.finance_overview_pending_monthly_one)
        !group.balanceIsPeriod && group.pendingMonthlyCount > 1 ->
            stringResource(Res.string.finance_overview_pending_monthly, group.pendingMonthlyCount)
        group.hasBillingConfigured -> stringResource(Res.string.finance_overview_all_clear)
        else -> stringResource(Res.string.finance_overview_no_billing)
    }
}

@Composable
private fun FinanceNewEntrySheet(state: FinanceOverviewState, onIntent: (FinanceOverviewIntent) -> Unit) {
    val entry = state.newEntry
    // O grupo só se escolhe em "Todos" com mais de um grupo; com um grupo no filtro ele já vem marcado.
    val choosing = state.selectedGroupId == null && state.groups.size > 1
    SaqzBottomSheet(
        open = entry != null,
        onClose = { onIntent(FinanceOverviewIntent.DismissNewEntry) },
        modifier = Modifier.testTag(FinanceOverviewTags.NewEntrySheet),
        title = stringResource(Res.string.finance_new_entry_title),
        description = if (choosing) {
            stringResource(Res.string.finance_new_entry_choose_group)
        } else {
            state.groups.firstOrNull { it.id == entry?.groupId }?.name
        },
        footer = {
            SaqzButton(
                label = stringResource(Res.string.finance_new_entry_continue),
                onClick = { onIntent(FinanceOverviewIntent.ConfirmNewEntry) },
                enabled = entry?.groupId != null,
                fullWidth = true,
                modifier = Modifier.testTag(FinanceOverviewTags.NewEntryConfirm),
            )
        },
    ) {
        if (entry == null) return@SaqzBottomSheet
        Column(verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid)) {
            Text(
                stringResource(Res.string.finance_new_entry_kind),
                style = SaqzTheme.typography.support,
                color = SaqzTheme.colors.textSecondary,
            )
            SaqzSegmented(
                options = listOf(
                    stringResource(Res.string.finance_new_entry_out),
                    stringResource(Res.string.finance_new_entry_in),
                ),
                selected = if (entry.out) 0 else 1,
                onSelect = { onIntent(FinanceOverviewIntent.NewEntryKind(out = it == 0)) },
                modifier = Modifier.fillMaxWidth().testTag(FinanceOverviewTags.NewEntryKind),
            )
        }
        if (choosing) {
            Column(verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid)) {
                Text(
                    stringResource(Res.string.finance_new_entry_group),
                    style = SaqzTheme.typography.support,
                    color = SaqzTheme.colors.textSecondary,
                )
                SaqzCard(Modifier.fillMaxWidth(), padded = false) {
                    state.groups.forEachIndexed { index, group ->
                        if (index > 0) SaqzDivider()
                        SaqzFinanceChoiceRow(
                            title = group.name,
                            selected = entry.groupId == group.id,
                            onClick = { onIntent(FinanceOverviewIntent.NewEntryGroup(group.id)) },
                            modifier = Modifier.testTag(FinanceOverviewTags.newEntryGroup(group.id)),
                            leading = { SaqzAvatar(name = group.name) },
                        )
                    }
                }
            }
        }
    }
}

/** O "Recebi" do Financeiro usa a mesma folha do caixa do grupo (meio de pagamento e confirmação). */
@Composable
private fun receiptDebtor(receivable: FinanceReceivableUi): DebtorUi {
    val name = receivable.name ?: stringResource(Res.string.finance_member_fallback)
    val date = dayMonthLabel(receivable.dueDay, receivable.dueMonth)
    val reference = when (receivable.kind) {
        ChargeKind.Monthly -> stringResource(
            Res.string.finance_receipt_reference_monthly,
            monthLongName(receivable.month?.substringAfter('-')?.toIntOrNull() ?: receivable.dueMonth).lowercase(),
            receivable.groupName,
        )
        ChargeKind.Game -> stringResource(Res.string.finance_receipt_reference_game, date, receivable.groupName)
    }
    return DebtorUi(
        chargeId = receivable.chargeId,
        memberId = "",
        name = name,
        dueLabel = stringResource(if (receivable.overdue) Res.string.finance_due_overdue else Res.string.finance_due_on_time, date),
        amountLabel = receivable.amount,
        amountCents = receivable.amountCents,
        chargeVersion = receivable.version,
        month = receivable.month,
        isOverdue = receivable.overdue,
        referenceLabel = reference,
        photo = receivable.photo,
    )
}

@Composable
internal fun periodShortLabel(period: FinancePeriodUi): String {
    val month = period.month ?: return stringResource(Res.string.finance_period_year_short, period.year)
    return stringResource(Res.string.finance_period_label, stringResource(monthShort(month)), period.year)
}

@Composable
internal fun periodLongLabel(period: FinancePeriodUi): String {
    val month = period.month ?: return stringResource(Res.string.finance_period_year_long, period.year)
    return stringResource(Res.string.finance_period_month_long, monthLongName(month), period.year)
}

/** "10 dez". */
@Composable
internal fun dayMonthLabel(day: Int, month: Int): String =
    stringResource(Res.string.finance_day_month, day, stringResource(monthShort(month)).lowercase())

@Composable
private fun monthLongName(month: Int): String = stringResource(
    when (month) {
        1 -> Res.string.finance_overview_month_january
        2 -> Res.string.finance_overview_month_february
        3 -> Res.string.finance_overview_month_march
        4 -> Res.string.finance_overview_month_april
        5 -> Res.string.finance_overview_month_may
        6 -> Res.string.finance_overview_month_june
        7 -> Res.string.finance_overview_month_july
        8 -> Res.string.finance_overview_month_august
        9 -> Res.string.finance_overview_month_september
        10 -> Res.string.finance_overview_month_october
        11 -> Res.string.finance_overview_month_november
        else -> Res.string.finance_overview_month_december
    },
)

private fun monthShort(month: Int): StringResource = when (month) {
    1 -> Res.string.finance_month_short_1
    2 -> Res.string.finance_month_short_2
    3 -> Res.string.finance_month_short_3
    4 -> Res.string.finance_month_short_4
    5 -> Res.string.finance_month_short_5
    6 -> Res.string.finance_month_short_6
    7 -> Res.string.finance_month_short_7
    8 -> Res.string.finance_month_short_8
    9 -> Res.string.finance_month_short_9
    10 -> Res.string.finance_month_short_10
    11 -> Res.string.finance_month_short_11
    else -> Res.string.finance_month_short_12
}
