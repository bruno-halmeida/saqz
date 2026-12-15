package br.com.saqz.groups.presentation.ui.finance.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import br.com.saqz.designsystem.SaqzAvatar
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonSize
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzDivider
import br.com.saqz.designsystem.SaqzEmptyState
import br.com.saqz.designsystem.SaqzFinanceLaunchButton
import br.com.saqz.designsystem.SaqzFinanceRowButton
import br.com.saqz.designsystem.SaqzHeaderAction
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzNavItem
import br.com.saqz.designsystem.SaqzOrganizerAction
import br.com.saqz.designsystem.SaqzOrganizerHeader
import br.com.saqz.designsystem.SaqzOrganizerTheme
import br.com.saqz.designsystem.SaqzPaneLists
import br.com.saqz.designsystem.SaqzPullToRefresh
import br.com.saqz.designsystem.SaqzSegmented
import br.com.saqz.designsystem.SaqzSpinner
import br.com.saqz.designsystem.SaqzTextLink
import br.com.saqz.designsystem.SaqzToast
import br.com.saqz.designsystem.SaqzToastText
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.finance.ChargeKind
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewGroupUi
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewIntent
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewState
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewSummaryUi
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewTab
import br.com.saqz.groups.presentation.finance.overview.FinancePeriodUi
import br.com.saqz.groups.presentation.finance.overview.FinanceReceivableGroupUi
import br.com.saqz.groups.presentation.finance.overview.FinanceReceivableSectionUi
import br.com.saqz.groups.presentation.finance.overview.FinanceReceivableUi
import br.com.saqz.groups.presentation.finance.overview.FinanceStatementFilter
import br.com.saqz.groups.presentation.finance.overview.FinanceStatementRowUi
import br.com.saqz.groups.presentation.photo.avatarSlot
import br.com.saqz.groups.presentation.ui.RefreshFailedToast
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.finance_all_groups
import br.com.saqz.groups.resources.finance_balance_cash
import br.com.saqz.groups.resources.finance_balance_groups
import br.com.saqz.groups.resources.finance_balance_groups_one
import br.com.saqz.groups.resources.finance_balance_month
import br.com.saqz.groups.resources.finance_balance_year
import br.com.saqz.groups.resources.finance_bucket_on_time
import br.com.saqz.groups.resources.finance_bucket_overdue
import br.com.saqz.groups.resources.finance_bucket_overdue_one
import br.com.saqz.groups.resources.finance_details_failed_body
import br.com.saqz.groups.resources.finance_details_failed_title
import br.com.saqz.groups.resources.finance_due_on_time
import br.com.saqz.groups.resources.finance_due_overdue
import br.com.saqz.groups.resources.finance_empty_body
import br.com.saqz.groups.resources.finance_empty_title
import br.com.saqz.groups.resources.finance_entered
import br.com.saqz.groups.resources.finance_entered_action
import br.com.saqz.groups.resources.finance_group_action
import br.com.saqz.groups.resources.finance_header_title
import br.com.saqz.groups.resources.finance_launch
import br.com.saqz.groups.resources.finance_left
import br.com.saqz.groups.resources.finance_left_action
import br.com.saqz.groups.resources.finance_member_fallback
import br.com.saqz.groups.resources.finance_open_cashbox
import br.com.saqz.groups.resources.finance_period_action
import br.com.saqz.groups.resources.finance_receipt_failed
import br.com.saqz.groups.resources.finance_receivable_empty_body
import br.com.saqz.groups.resources.finance_receivable_empty_title
import br.com.saqz.groups.resources.finance_receive
import br.com.saqz.groups.resources.finance_receive_action
import br.com.saqz.groups.resources.finance_section_games
import br.com.saqz.groups.resources.finance_section_monthly
import br.com.saqz.groups.resources.finance_statement_all
import br.com.saqz.groups.resources.finance_statement_empty_body
import br.com.saqz.groups.resources.finance_statement_empty_title
import br.com.saqz.groups.resources.finance_statement_in
import br.com.saqz.groups.resources.finance_statement_in_icon
import br.com.saqz.groups.resources.finance_statement_needs_month_body
import br.com.saqz.groups.resources.finance_statement_needs_month_title
import br.com.saqz.groups.resources.finance_statement_out
import br.com.saqz.groups.resources.finance_statement_out_icon
import br.com.saqz.groups.resources.finance_statement_show_all
import br.com.saqz.groups.resources.finance_statement_truncated
import br.com.saqz.groups.resources.finance_tab_receivable
import br.com.saqz.groups.resources.finance_tab_statement
import br.com.saqz.groups.resources.finance_overview_load_error_body
import br.com.saqz.groups.resources.finance_overview_load_error_title
import br.com.saqz.groups.resources.finance_overview_retry
import org.jetbrains.compose.resources.stringResource

internal object FinanceOverviewTags {
    const val Screen = "finance-overview-screen"
    const val List = "finance-overview-list"
    const val Loading = "finance-overview-loading"
    const val Failure = "finance-overview-failure"
    const val Retry = "finance-overview-retry"
    const val Empty = "finance-overview-empty"
    const val Period = "finance-overview-period"
    const val PeriodSheet = "finance-overview-period-sheet"
    const val GroupSelector = "finance-overview-group-selector"
    const val GroupSheet = "finance-overview-group-sheet"
    const val AllGroups = "finance-overview-group-all"
    const val Balance = "finance-overview-balance"
    const val BalanceLabel = "finance-overview-balance-label"
    const val BalanceValue = "finance-overview-balance-value"
    const val Entered = "finance-overview-entered"
    const val Left = "finance-overview-left"
    const val OpenCashbox = "finance-overview-open-cashbox"
    const val Tabs = "finance-overview-tabs"
    const val DetailsLoading = "finance-overview-details-loading"
    const val DetailsFailed = "finance-overview-details-failed"
    const val DetailsRetry = "finance-overview-details-retry"
    const val ReceivableTotal = "finance-overview-receivable-total"
    const val ReceivablesEmpty = "finance-overview-receivables-empty"
    const val StatementEmpty = "finance-overview-statement-empty"
    const val StatementNeedsMonth = "finance-overview-statement-needs-month"
    const val StatementTruncated = "finance-overview-statement-truncated"
    const val StatementShowAll = "finance-overview-statement-show-all"
    const val Launch = "finance-overview-launch"
    const val NewEntrySheet = "finance-overview-new-entry"
    const val NewEntryKind = "finance-overview-new-entry-kind"
    const val NewEntryConfirm = "finance-overview-new-entry-confirm"
    const val ReceiptFailed = "finance-overview-receipt-failed"

    fun tab(tab: FinanceOverviewTab) = "finance-overview-tab-${tab.name}"

    fun period(period: FinancePeriodUi) = "finance-overview-period-${period.monthKey ?: period.year}"

    fun group(id: String) = "finance-overview-group-$id"

    fun newEntryGroup(id: String) = "finance-overview-new-entry-group-$id"

    fun section(kind: ChargeKind) = "finance-overview-section-${kind.name}"

    fun receivable(chargeId: String) = "finance-overview-receivable-$chargeId"

    fun receive(chargeId: String) = "finance-overview-receive-$chargeId"

    fun statement(id: String) = "finance-overview-statement-$id"
}

@Composable
fun FinanceOverviewScreen(
    state: FinanceOverviewState,
    onIntent: (FinanceOverviewIntent) -> Unit,
    modifier: Modifier = Modifier,
) = SaqzOrganizerTheme {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Box(modifier.fillMaxSize().background(colors.background).testTag(FinanceOverviewTags.Screen)) {
        Column(Modifier.fillMaxSize()) {
            SaqzOrganizerHeader(
                title = stringResource(Res.string.finance_header_title),
                action = { if (!state.isEmpty) FinancePeriodAction(state, onIntent) },
            )
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val branch = Modifier.fillMaxWidth().height(maxHeight)
                when {
                    state.isLoading -> Box(branch.testTag(FinanceOverviewTags.Loading), Alignment.Center) { SaqzSpinner() }
                    state.loadFailed -> FinanceOverviewFailure(onIntent, branch)
                    state.isEmpty -> Box(branch, Alignment.Center) {
                        SaqzEmptyState(
                            title = stringResource(Res.string.finance_empty_title),
                            description = stringResource(Res.string.finance_empty_body),
                            icon = SaqzIcons.Wallet,
                            modifier = Modifier.padding(horizontal = metrics.horizontalPadding).testTag(FinanceOverviewTags.Empty),
                        )
                    }
                    else -> SaqzPullToRefresh(
                        refreshing = state.isRefreshing,
                        onRefresh = { onIntent(FinanceOverviewIntent.PullRefresh) },
                        modifier = branch,
                    ) {
                        // Mantém as baixas acessíveis mesmo quando a última linha acaba atrás do botão.
                        val footer = if (state.canLaunch) metrics.buttonHeight + metrics.sectionGap * 2 else metrics.grid
                        FinanceOverviewContent(
                            state, onIntent,
                            Modifier.fillMaxSize().padding(bottom = footer).testTag(FinanceOverviewTags.List),
                        )
                    }
                }
            }
        }
        if (state.canLaunch) {
            SaqzFinanceLaunchButton(
                label = stringResource(Res.string.finance_launch),
                onClick = { onIntent(FinanceOverviewIntent.OpenNewEntry) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = metrics.horizontalPadding, bottom = metrics.sectionGap)
                    .testTag(FinanceOverviewTags.Launch),
            )
        }
        RefreshFailedToast(
            visible = state.refreshFailed,
            onDismiss = { onIntent(FinanceOverviewIntent.DismissRefreshFailed) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        SaqzToast(
            visible = state.receiptFailed,
            onDismiss = { onIntent(FinanceOverviewIntent.DismissReceiptFailed) },
            modifier = Modifier.align(Alignment.BottomCenter).padding(metrics.horizontalPadding)
                .testTag(FinanceOverviewTags.ReceiptFailed),
        ) {
            SaqzToastText(stringResource(Res.string.finance_receipt_failed))
        }
        FinanceOverviewSheets(state, onIntent, Modifier.matchParentSize())
    }
}

@Composable
private fun FinancePeriodAction(state: FinanceOverviewState, onIntent: (FinanceOverviewIntent) -> Unit) {
    val period = state.period ?: return
    SaqzHeaderAction(
        icon = SaqzIcons.Calendar,
        contentDescription = stringResource(Res.string.finance_period_action, periodLongLabel(period)),
        onClick = { onIntent(FinanceOverviewIntent.OpenPeriods) },
        label = periodShortLabel(period),
        showChevron = true,
        enabled = !state.isLoading,
        modifier = Modifier.testTag(FinanceOverviewTags.Period),
    )
}

@Composable
private fun FinanceOverviewFailure(onIntent: (FinanceOverviewIntent) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.testTag(FinanceOverviewTags.Failure), Alignment.Center) {
        FinanceRetryMessage(
            title = stringResource(Res.string.finance_overview_load_error_title),
            body = stringResource(Res.string.finance_overview_load_error_body),
            onRetry = { onIntent(FinanceOverviewIntent.Retry) },
            retryTag = FinanceOverviewTags.Retry,
            modifier = Modifier.padding(horizontal = SaqzTheme.metrics.horizontalPadding),
        )
    }
}

@Composable
private fun FinanceRetryMessage(
    title: String,
    body: String,
    onRetry: () -> Unit,
    retryTag: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(bottom = SaqzTheme.metrics.sectionGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SaqzEmptyState(title = title, description = body, icon = SaqzIcons.CircleAlert)
        SaqzButton(
            label = stringResource(Res.string.finance_overview_retry),
            onClick = onRetry,
            variant = SaqzButtonVariant.Secondary,
            size = SaqzButtonSize.Sm,
            modifier = Modifier.testTag(retryTag),
        )
    }
}

@Composable
private fun FinanceOverviewContent(
    state: FinanceOverviewState,
    onIntent: (FinanceOverviewIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = SaqzTheme.metrics
    SaqzPaneLists(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = metrics.horizontalPadding,
            end = metrics.horizontalPadding,
            bottom = metrics.grid,
        ),
        primary = {
            item(key = "summary") { FinanceSummaryCard(state, onIntent) }
        },
    ) {
        item(key = "tabs") {
            SaqzSegmented(
                options = listOf(
                    stringResource(Res.string.finance_tab_receivable),
                    stringResource(Res.string.finance_tab_statement),
                ),
                selected = state.tab.ordinal,
                onSelect = { onIntent(FinanceOverviewIntent.SelectTab(FinanceOverviewTab.entries[it])) },
                modifier = Modifier.fillMaxWidth().testTag(FinanceOverviewTags.Tabs),
                optionTags = FinanceOverviewTab.entries.map(FinanceOverviewTags::tab),
                tonal = true,
            )
        }
        when (state.tab) {
            FinanceOverviewTab.Receivable -> receivableItems(state, onIntent)
            FinanceOverviewTab.Statement -> statementItems(state, onIntent)
        }
    }
}

@Composable
private fun FinanceSummaryCard(state: FinanceOverviewState, onIntent: (FinanceOverviewIntent) -> Unit) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val summary = state.summary
    val selected = state.selectedGroup
    val groupName = selected?.name ?: stringResource(Res.string.finance_all_groups)
    SaqzCard(modifier = Modifier.fillMaxWidth().testTag(FinanceOverviewTags.Balance), padded = false) {
        val groupAction = stringResource(Res.string.finance_group_action, groupName)
        SaqzOrganizerAction(
            onClick = { onIntent(FinanceOverviewIntent.OpenGroups) },
            modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = groupAction }
                .testTag(FinanceOverviewTags.GroupSelector)
                .padding(horizontal = metrics.horizontalPadding, vertical = metrics.grid),
        ) {
            SaqzIcon(SaqzIcons.Users, tint = colors.primary)
            Text(
                groupName,
                style = SaqzTheme.typography.subtitle,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = metrics.grid),
            )
            SaqzIcon(SaqzIcons.ChevronDown, tint = colors.primary)
        }
        SaqzDivider(Modifier.padding(horizontal = metrics.horizontalPadding))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap),
            verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
        ) {
            Text(
                balanceLabel(state.period, summary),
                style = SaqzTheme.typography.support,
                color = colors.textSecondary,
                modifier = Modifier.testTag(FinanceOverviewTags.BalanceLabel),
            )
            Text(
                summary.balance,
                style = SaqzTheme.typography.headline,
                color = colors.textPrimary,
                maxLines = 1,
                modifier = Modifier.testTag(FinanceOverviewTags.BalanceValue),
            )
        }
        val entered = summary.entered
        val left = summary.left
        if (entered != null && left != null) {
            SaqzDivider(Modifier.padding(horizontal = metrics.horizontalPadding))
            FinanceTotals(entered, left, onIntent)
        }
        if (selected != null) {
            SaqzDivider(Modifier.padding(horizontal = metrics.horizontalPadding))
            SaqzOrganizerAction(
                onClick = { onIntent(FinanceOverviewIntent.OpenGroup(selected.id)) },
                modifier = Modifier.fillMaxWidth().testTag(FinanceOverviewTags.OpenCashbox)
                    .padding(horizontal = metrics.horizontalPadding, vertical = metrics.subGrid),
            ) {
                SaqzIcon(SaqzIcons.Wallet, tint = colors.primary)
                Text(
                    stringResource(Res.string.finance_open_cashbox),
                    style = SaqzTheme.typography.label,
                    color = colors.primary,
                    modifier = Modifier.weight(1f).padding(horizontal = metrics.grid),
                )
                SaqzIcon(SaqzIcons.ChevronRight, tint = colors.primary)
            }
        }
    }
}

/** Acima disto "Entrou" e "Saiu" não cabem lado a lado sem cortar o valor. */
private const val TotalsStackFontScale = 1.3f

@Composable
private fun FinanceTotals(entered: String, left: String, onIntent: (FinanceOverviewIntent) -> Unit) {
    val metrics = SaqzTheme.metrics
    val stacked = LocalDensity.current.fontScale > TotalsStackFontScale
    val enteredAction = stringResource(Res.string.finance_entered_action, entered)
    val leftAction = stringResource(Res.string.finance_left_action, left)
    val enteredCell: @Composable (Modifier) -> Unit = { cellModifier ->
        FinanceTotal(
            label = stringResource(Res.string.finance_entered),
            value = entered,
            incoming = true,
            onClick = { onIntent(FinanceOverviewIntent.FilterStatement(FinanceStatementFilter.In)) },
            modifier = cellModifier.semantics { contentDescription = enteredAction }.testTag(FinanceOverviewTags.Entered),
        )
    }
    val leftCell: @Composable (Modifier) -> Unit = { cellModifier ->
        FinanceTotal(
            label = stringResource(Res.string.finance_left),
            value = left,
            incoming = false,
            onClick = { onIntent(FinanceOverviewIntent.FilterStatement(FinanceStatementFilter.Out)) },
            modifier = cellModifier.semantics { contentDescription = leftAction }.testTag(FinanceOverviewTags.Left),
        )
    }
    if (stacked) {
        Column(Modifier.fillMaxWidth().padding(horizontal = metrics.horizontalPadding, vertical = metrics.subGrid)) {
            enteredCell(Modifier.fillMaxWidth())
            SaqzDivider()
            leftCell(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = metrics.horizontalPadding, vertical = metrics.subGrid),
            horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            enteredCell(Modifier.weight(1f))
            SaqzDivider(Modifier.height(metrics.buttonHeight), vertical = true)
            leftCell(Modifier.weight(1f))
        }
    }
}

@Composable
private fun FinanceTotal(
    label: String,
    value: String,
    incoming: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SaqzTheme.colors
    SaqzOrganizerAction(onClick = onClick, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SaqzIcon(
                    if (incoming) SaqzIcons.MoneyIn else SaqzIcons.MoneyOut,
                    tint = if (incoming) colors.successForeground else colors.warningForeground,
                )
                Text(label, style = SaqzTheme.typography.support, color = colors.textSecondary)
            }
            Text(
                value,
                style = SaqzTheme.typography.subtitle.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun balanceLabel(period: FinancePeriodUi?, summary: FinanceOverviewSummaryUi): String {
    val base = when {
        !summary.isPeriodBalance -> stringResource(Res.string.finance_balance_cash)
        period?.isYear == true -> stringResource(Res.string.finance_balance_year)
        else -> stringResource(Res.string.finance_balance_month)
    }
    val count = summary.groupCount ?: return base
    return if (count == 1) {
        stringResource(Res.string.finance_balance_groups_one, base, count)
    } else {
        stringResource(Res.string.finance_balance_groups, base, count)
    }
}

private fun LazyListScope.detailsPlaceholder(
    state: FinanceOverviewState,
    failed: Boolean,
    onIntent: (FinanceOverviewIntent) -> Unit,
): Boolean {
    if (state.detailsLoading && !failed) {
        item(key = "details-loading") {
            Box(
                Modifier.fillMaxWidth().padding(SaqzTheme.metrics.sectionGap).testTag(FinanceOverviewTags.DetailsLoading),
                Alignment.Center,
            ) {
                SaqzSpinner(size = SaqzTheme.metrics.minimumTouchTarget)
            }
        }
        return true
    }
    if (failed) {
        item(key = "details-failed") {
            SaqzCard(Modifier.fillMaxWidth().testTag(FinanceOverviewTags.DetailsFailed)) {
                FinanceRetryMessage(
                    title = stringResource(Res.string.finance_details_failed_title),
                    body = stringResource(Res.string.finance_details_failed_body),
                    onRetry = { onIntent(FinanceOverviewIntent.RetryDetails) },
                    retryTag = FinanceOverviewTags.DetailsRetry,
                )
            }
        }
        return true
    }
    return false
}

private fun LazyListScope.receivableItems(state: FinanceOverviewState, onIntent: (FinanceOverviewIntent) -> Unit) {
    if (detailsPlaceholder(state, state.receivablesFailed, onIntent)) return
    if (state.receivableSections.isEmpty()) {
        item(key = "receivables-empty") {
            SaqzCard(Modifier.fillMaxWidth().testTag(FinanceOverviewTags.ReceivablesEmpty)) {
                SaqzEmptyState(
                    title = stringResource(Res.string.finance_receivable_empty_title),
                    description = stringResource(Res.string.finance_receivable_empty_body),
                    icon = SaqzIcons.Check,
                )
            }
        }
        return
    }
    val showGroup = state.selectedGroupId == null
    state.receivableSections.forEach { section ->
        item(key = "section-${section.kind.name}") { FinanceSectionHeader(section) }
        section.groups.forEach { bucket ->
            item(key = "bucket-${section.kind.name}-${bucket.overdue}") { FinanceBucketHeader(bucket) }
            item(key = "bucket-list-${section.kind.name}-${bucket.overdue}") {
                SaqzCard(Modifier.fillMaxWidth(), padded = false) {
                    bucket.items.forEachIndexed { index, receivable ->
                        if (index > 0) SaqzDivider(Modifier.padding(start = SaqzTheme.metrics.horizontalPadding * 4))
                        FinanceReceivableRow(receivable, showGroup, state.receivingChargeId, onIntent)
                    }
                }
            }
        }
    }
}

@Composable
private fun FinanceSectionHeader(section: FinanceReceivableSectionUi) {
    val style = SaqzTheme.typography.title
    Row(
        Modifier.fillMaxWidth().padding(top = SaqzTheme.metrics.grid).testTag(FinanceOverviewTags.section(section.kind)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(
                if (section.kind == ChargeKind.Monthly) Res.string.finance_section_monthly else Res.string.finance_section_games,
            ),
            style = style,
            color = SaqzTheme.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            section.total,
            style = style,
            color = SaqzTheme.colors.textPrimary,
            modifier = Modifier.testTag("${FinanceOverviewTags.ReceivableTotal}-${section.kind.name}"),
        )
    }
}

@Composable
private fun FinanceBucketHeader(bucket: FinanceReceivableGroupUi) {
    val colors = SaqzTheme.colors
    val count = bucket.items.size
    val label = when {
        !bucket.overdue -> stringResource(Res.string.finance_bucket_on_time, count)
        count == 1 -> stringResource(Res.string.finance_bucket_overdue_one, count)
        else -> stringResource(Res.string.finance_bucket_overdue, count)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = SaqzTheme.metrics.subGrid), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
            color = if (bucket.overdue) colors.errorForeground else colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(bucket.total, style = SaqzTheme.typography.support, color = colors.textSecondary)
    }
}

@Composable
private fun FinanceReceivableRow(
    receivable: FinanceReceivableUi,
    showGroup: Boolean,
    receivingChargeId: String?,
    onIntent: (FinanceOverviewIntent) -> Unit,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val name = receivable.name ?: stringResource(Res.string.finance_member_fallback)
    val date = dayMonthLabel(receivable.dueDay, receivable.dueMonth)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < metrics.minimumTouchTarget * 7 * LocalDensity.current.fontScale
        Row(
            Modifier.fillMaxWidth().testTag(FinanceOverviewTags.receivable(receivable.chargeId))
                .padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap),
            horizontalArrangement = Arrangement.spacedBy(if (compact) metrics.grid else metrics.blockGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SaqzAvatar(name = name, photo = receivable.photo.avatarSlot(name))
            Column(Modifier.weight(1f)) {
                Text(
                    name, style = SaqzTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (showGroup) {
                    Text(
                        receivable.groupName,
                        style = SaqzTheme.typography.support,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    stringResource(if (receivable.overdue) Res.string.finance_due_overdue else Res.string.finance_due_on_time, date),
                    style = SaqzTheme.typography.support,
                    color = colors.textSecondary,
                )
            }
            val actions: @Composable () -> Unit = {
                Text(receivable.amount, style = SaqzTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                SaqzFinanceRowButton(
                    label = stringResource(Res.string.finance_receive),
                    onClick = { onIntent(FinanceOverviewIntent.OpenReceipt(receivable.chargeId)) },
                    contentDescription = stringResource(Res.string.finance_receive_action, name, receivable.groupName),
                    enabled = receivingChargeId == null,
                    loading = receivingChargeId == receivable.chargeId,
                    modifier = Modifier.testTag(FinanceOverviewTags.receive(receivable.chargeId)),
                )
            }
            if (compact) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(metrics.grid)) {
                    actions()
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(metrics.grid)) {
                    actions()
                }
            }
        }
    }
}

private fun LazyListScope.statementItems(state: FinanceOverviewState, onIntent: (FinanceOverviewIntent) -> Unit) {
    if (state.statementNeedsMonth) {
        item(key = "statement-needs-month") {
            SaqzCard(Modifier.fillMaxWidth().testTag(FinanceOverviewTags.StatementNeedsMonth)) {
                SaqzEmptyState(
                    title = stringResource(Res.string.finance_statement_needs_month_title),
                    description = stringResource(Res.string.finance_statement_needs_month_body),
                    icon = SaqzIcons.Calendar,
                )
            }
        }
        return
    }
    if (detailsPlaceholder(state, state.statementFailed, onIntent)) return
    item(key = "statement-header") {
        Row(Modifier.fillMaxWidth().padding(top = SaqzTheme.metrics.grid), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    when (state.statementFilter) {
                        FinanceStatementFilter.All -> Res.string.finance_statement_all
                        FinanceStatementFilter.In -> Res.string.finance_statement_in
                        FinanceStatementFilter.Out -> Res.string.finance_statement_out
                    },
                ),
                style = SaqzTheme.typography.title,
                color = SaqzTheme.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (state.statementFilter != FinanceStatementFilter.All) {
                SaqzTextLink(
                    label = stringResource(Res.string.finance_statement_show_all),
                    onClick = { onIntent(FinanceOverviewIntent.FilterStatement(FinanceStatementFilter.All)) },
                    touchTarget = true,
                    modifier = Modifier.testTag(FinanceOverviewTags.StatementShowAll),
                )
            }
        }
    }
    val rows = state.visibleStatement
    if (rows.isEmpty()) {
        item(key = "statement-empty") {
            SaqzCard(Modifier.fillMaxWidth().testTag(FinanceOverviewTags.StatementEmpty)) {
                SaqzEmptyState(
                    title = stringResource(Res.string.finance_statement_empty_title),
                    description = stringResource(Res.string.finance_statement_empty_body),
                    icon = SaqzIcons.FileText,
                )
            }
        }
    } else {
        item(key = "statement-list") {
            val showGroup = state.selectedGroupId == null
            SaqzCard(Modifier.fillMaxWidth(), padded = false) {
                rows.forEachIndexed { index, row ->
                    if (index > 0) SaqzDivider(Modifier.padding(start = SaqzTheme.metrics.horizontalPadding * 4))
                    FinanceStatementRow(row, showGroup)
                }
            }
        }
    }
    if (state.statementTruncated) {
        item(key = "statement-truncated") {
            Text(
                stringResource(Res.string.finance_statement_truncated),
                style = SaqzTheme.typography.caption,
                color = SaqzTheme.colors.textSecondary,
                modifier = Modifier.testTag(FinanceOverviewTags.StatementTruncated),
            )
        }
    }
}

@Composable
private fun FinanceStatementRow(row: FinanceStatementRowUi, showGroup: Boolean) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val kindLabel = stringResource(if (row.incoming) Res.string.finance_statement_in_icon else Res.string.finance_statement_out_icon)
    Row(
        Modifier.fillMaxWidth().testTag(FinanceOverviewTags.statement(row.id))
            .padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap),
        horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(metrics.iconButtonSize)
                .background(
                    if (row.incoming) colors.success.copy(alpha = IconWash) else colors.warning.copy(alpha = IconWash),
                    CircleShape,
                )
                .semantics { contentDescription = kindLabel },
            contentAlignment = Alignment.Center,
        ) {
            SaqzIcon(
                if (row.incoming) SaqzIcons.MoneyIn else SaqzIcons.MoneyOut,
                tint = if (row.incoming) colors.successForeground else colors.warningForeground,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                row.title,
                style = SaqzTheme.typography.subtitle,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (showGroup) {
                Text(
                    row.groupName,
                    style = SaqzTheme.typography.support,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (row.day != null && row.month != null) {
                Text(dayMonthLabel(row.day, row.month), style = SaqzTheme.typography.support, color = colors.textSecondary)
            }
        }
        Text(
            row.amount,
            style = SaqzTheme.typography.label.copy(fontWeight = FontWeight.Bold),
            color = if (row.incoming) colors.successForeground else colors.textPrimary,
        )
    }
}

/** Fundo do ícone de entrada/saída: a cor do status bem clara. */
private const val IconWash = 0.18f

internal object FinanceOverviewSamples {
    /**
     * A barra de quem administra grupo (VUL-200) — a única em que esta tela aparece: a aba
     * Financeiro só existe para quem administra, e o `GET /api/me/finance/overview` devolveria zeros
     * para os outros. Quem manda é o `shellNavItems` do `SaqzAppShell`; aqui é amostra.
     */
    val navItems = listOf(
        SaqzNavItem("inicio", "Início", SaqzIcons.Home),
        SaqzNavItem("grupos", "Grupos", SaqzIcons.Users),
        SaqzNavItem("financeiro", "Financeiro", SaqzIcons.Wallet),
        SaqzNavItem("perfil", "Perfil", SaqzIcons.User),
    )

    private val periods = listOf(
        FinancePeriodUi(2026, 12),
        FinancePeriodUi(2026, 11),
        FinancePeriodUi(2026, 10),
        FinancePeriodUi(2026, 9),
        FinancePeriodUi(2026, 8),
        FinancePeriodUi(2026, 7),
        FinancePeriodUi(2026),
    )

    private val groups = listOf(
        FinanceOverviewGroupUi("group-1", "Vôlei dos Cria", "R$ 420", true, "R$ 120", 3, true),
        FinanceOverviewGroupUi("group-2", "Saque de Quinta", "R$ 260", true, "R$ 100", 2, true),
        FinanceOverviewGroupUi("group-3", "Domingo na Areia", "R$ 120", true, null, 0, true),
    )

    private fun receivable(id: String, name: String, group: Int, cents: Long, day: Int, overdue: Boolean) = FinanceReceivableUi(
        chargeId = id,
        groupId = groups[group].id,
        groupName = groups[group].name,
        name = name,
        kind = ChargeKind.Monthly,
        month = "2026-12",
        amount = "R$ ${cents / 100}",
        amountCents = cents,
        dueDay = day,
        dueMonth = 12,
        overdue = overdue,
        version = 1,
    )

    private fun statementRow(id: String, group: Int, title: String, amount: String, incoming: Boolean, day: Int) =
        FinanceStatementRowUi(
            id = id,
            groupId = groups[group].id,
            groupName = groups[group].name,
            title = title,
            amount = amount,
            incoming = incoming,
            day = day,
            month = 12,
            occurredAt = "2026-12-${day.toString().padStart(2, '0')}",
        )

    val filled = FinanceOverviewState(
        isLoading = false,
        periods = periods,
        groups = groups,
        allGroupsBalance = "R$ 800",
        allGroupsReceivable = "R$ 220",
        summary = FinanceOverviewSummaryUi(
            balance = "R$ 800,00",
            entered = "R$ 1.240,00",
            left = "R$ 440,00",
            groupCount = 3,
        ),
        receivableTotal = "R$ 220,00",
        receivableSections = listOf(
            FinanceReceivableSectionUi(
                kind = ChargeKind.Monthly,
                total = "R$ 220,00",
                groups = listOf(
                    FinanceReceivableGroupUi(
                        overdue = true,
                        total = "R$ 80,00",
                        items = listOf(
                            receivable("charge-1", "Ana Souza", 0, 4_000, 10, true),
                            receivable("charge-2", "Davi Melo", 0, 4_000, 10, true),
                        ),
                    ),
                    FinanceReceivableGroupUi(
                        overdue = false,
                        total = "R$ 140,00",
                        items = listOf(
                            receivable("charge-3", "Maria Luz", 1, 5_000, 19, false),
                            receivable("charge-4", "Pedro Vaz", 0, 4_000, 20, false),
                            receivable("charge-5", "Rita Lopes", 1, 5_000, 22, false),
                        ),
                    ),
                ),
            ),
        ),
        statement = listOf(
            statementRow("expense-1", 0, "Aluguel da quadra", "− R$ 180", incoming = false, day = 12),
            statementRow("expense-2", 1, "Aluguel da quadra", "− R$ 140", incoming = false, day = 11),
            statementRow("charge-9", 0, "Mensalidade · Bia Reis", "+ R$ 40", incoming = true, day = 10),
        ),
    )
    val statement = filled.copy(tab = FinanceOverviewTab.Statement)
    val group = filled.copy(
        selectedGroupId = "group-1",
        summary = FinanceOverviewSummaryUi(balance = "R$ 420,00", entered = "R$ 600,00", left = "R$ 180,00"),
    )
    val groupSheet = filled.copy(groupSheetOpen = true)
    val empty = FinanceOverviewState(isLoading = false, periods = periods)
    val loading = FinanceOverviewState(periods = periods)
    val failed = FinanceOverviewState(isLoading = false, loadFailed = true, periods = periods)
}

@Composable
private fun FinanceOverviewPreviewShell(state: FinanceOverviewState) = SaqzTheme {
    FinanceOverviewScreen(state = state, onIntent = {})
}

@Preview(name = "Financeiro — todos os grupos", widthDp = 390, heightDp = 844)
@Composable
private fun FinanceOverviewFilledPreview() = FinanceOverviewPreviewShell(FinanceOverviewSamples.filled)

@Preview(name = "Financeiro — um grupo", widthDp = 390, heightDp = 844)
@Composable
private fun FinanceOverviewGroupPreview() = FinanceOverviewPreviewShell(FinanceOverviewSamples.group)

@Preview(name = "Financeiro — extrato", widthDp = 390, heightDp = 844)
@Composable
private fun FinanceOverviewStatementPreview() = FinanceOverviewPreviewShell(FinanceOverviewSamples.statement)

@Preview(name = "Financeiro — filtro de grupo", widthDp = 390, heightDp = 844)
@Composable
private fun FinanceOverviewGroupSheetPreview() = FinanceOverviewPreviewShell(FinanceOverviewSamples.groupSheet)

@Preview(name = "Financeiro — sem grupo administrado", widthDp = 390, heightDp = 844)
@Composable
private fun FinanceOverviewEmptyPreview() = FinanceOverviewPreviewShell(FinanceOverviewSamples.empty)

@Preview(name = "Financeiro — carregando", widthDp = 390, heightDp = 844)
@Composable
private fun FinanceOverviewLoadingPreview() = FinanceOverviewPreviewShell(FinanceOverviewSamples.loading)

@Preview(name = "Financeiro — falha", widthDp = 390, heightDp = 844)
@Composable
private fun FinanceOverviewFailurePreview() = FinanceOverviewPreviewShell(FinanceOverviewSamples.failed)
