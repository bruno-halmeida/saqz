package br.com.saqz.groups.presentation.ui.finance.overview

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.finance.FinanceError
import br.com.saqz.groups.domain.finance.FinanceOverview
import br.com.saqz.groups.domain.finance.FinanceOverviewGateway
import br.com.saqz.groups.domain.finance.FinanceOverviewGroup
import br.com.saqz.groups.domain.finance.FinanceOverviewGroupStatus
import br.com.saqz.groups.domain.finance.FinanceOverviewPeriod
import br.com.saqz.groups.domain.finance.FinanceOverviewQuery
import br.com.saqz.groups.domain.finance.FinanceOverviewTotals
import br.com.saqz.groups.presentation.FakeFinanceStatementGateway
import br.com.saqz.groups.presentation.FakeGroupMembershipGateway
import br.com.saqz.groups.presentation.FakeOrganizerFinanceGateway
import br.com.saqz.groups.presentation.finance.overview.FinancePeriodUi
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewIntent
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewViewModel
import br.com.saqz.groups.port.GroupNowPort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class FinanceOverviewRootTest {
    @Test
    fun `first visit makes one request and reentry refreshes after rollover`() = runComposeUiTest {
        var currentNow = Instant.parse("2026-07-31T12:00:00Z")
        val gateway = RecordingFinanceOverviewGateway()
        val viewModel = financeViewModel(gateway, GroupNowPort { currentNow })
        var financeActive by mutableStateOf(true)

        setContent {
            SaqzTheme {
                if (financeActive) {
                    FinanceOverviewRoot(
                        onOpenGroup = {},
                        onNewEntry = { _, _ -> },
                        viewModel = viewModel,
                    )
                }
            }
        }
        waitForIdle()
        assertEquals(listOf(FinanceOverviewQuery(month = "2026-07")), gateway.queries)
        gateway.queries.clear()

        currentNow = Instant.parse("2026-08-01T12:00:00Z")
        runOnIdle { financeActive = false }
        waitForIdle()
        runOnIdle { financeActive = true }
        waitForIdle()

        assertEquals(listOf(FinanceOverviewQuery(month = "2026-08")), gateway.queries)
        assertEquals(FinancePeriodUi(2026, 8), viewModel.state.value.periods.first())
    }

    @Test
    fun `effects reach the navigation callbacks with group and kind`() = runComposeUiTest {
        val gateway = RecordingFinanceOverviewGateway(groups = listOf(group("g-1"), group("g-2")))
        val viewModel = financeViewModel(gateway, GroupNowPort { Instant.parse("2026-12-15T12:00:00Z") })
        val opened = mutableListOf<String>()
        val entries = mutableListOf<Pair<String, Boolean>>()

        setContent {
            SaqzTheme {
                FinanceOverviewRoot(
                    onOpenGroup = { opened += it },
                    onNewEntry = { groupId, out -> entries += groupId to out },
                    viewModel = viewModel,
                )
            }
        }
        waitForIdle()
        runOnIdle {
            viewModel.onIntent(FinanceOverviewIntent.OpenGroup("g-2"))
            viewModel.onIntent(FinanceOverviewIntent.OpenNewEntry)
            viewModel.onIntent(FinanceOverviewIntent.NewEntryGroup("g-1"))
            viewModel.onIntent(FinanceOverviewIntent.NewEntryKind(out = false))
            viewModel.onIntent(FinanceOverviewIntent.ConfirmNewEntry)
        }
        waitForIdle()

        assertEquals(listOf("g-2"), opened)
        assertEquals(listOf("g-1" to false), entries)
    }

    private fun financeViewModel(gateway: FinanceOverviewGateway, now: GroupNowPort) = FinanceOverviewViewModel(
        gateway = gateway,
        nowPort = now,
        organizerFinanceGateway = FakeOrganizerFinanceGateway(),
        membershipGateway = FakeGroupMembershipGateway(),
        statementGateway = FakeFinanceStatementGateway(),
    )

    private fun group(id: String) = FinanceOverviewGroup(
        id = id,
        name = "Grupo $id",
        balanceCents = 0,
        status = FinanceOverviewGroupStatus(pendingMonthlyCount = 0, hasBillingConfigured = false),
        inCents = 0,
        outCents = 0,
        pendingCents = 0,
    )

    private class RecordingFinanceOverviewGateway(
        private val groups: List<FinanceOverviewGroup> = emptyList(),
    ) : FinanceOverviewGateway {
        val queries = mutableListOf<FinanceOverviewQuery>()

        override suspend fun overview(query: FinanceOverviewQuery): SaqzResult<FinanceOverview, FinanceError> {
            queries += query
            return SaqzResult.Success(
                FinanceOverview(
                    period = FinanceOverviewPeriod(month = query.month, year = query.year),
                    totals = FinanceOverviewTotals(0, 0, 0, 0),
                    groups = groups,
                    recentTransactions = emptyList(),
                ),
            )
        }
    }
}
