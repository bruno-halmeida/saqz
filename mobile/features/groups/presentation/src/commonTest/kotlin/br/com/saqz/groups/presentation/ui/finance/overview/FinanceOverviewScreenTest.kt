package br.com.saqz.groups.presentation.ui.finance.overview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.presentation.finance.overview.FinanceNewEntryUi
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewIntent
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewState
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewSummaryUi
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewTab
import br.com.saqz.groups.presentation.finance.overview.FinancePeriodUi
import br.com.saqz.groups.presentation.finance.overview.FinanceStatementFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FinanceOverviewScreenTest {
    private fun inRow(text: String, chargeId: String) =
        hasText(text) and hasAnyAncestor(hasTestTag(FinanceOverviewTags.receivable(chargeId)))

    private fun SemanticsNodeInteractionsProvider.scrollTo(tag: String) {
        onNodeWithTag(FinanceOverviewTags.List).performScrollToNode(hasTestTag(tag))
    }

    @Test
    fun `summary with font scale 2 keeps every amount whole`() = runComposeUiTest {
        setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                SaqzTheme {
                    Box(Modifier.width(360.dp)) { FinanceOverviewScreen(FinanceOverviewSamples.filled, onIntent = {}) }
                }
            }
        }

        val summary = FinanceOverviewSamples.filled.summary
        listOf(summary.entered!! to FinanceOverviewTags.Entered, summary.left!! to FinanceOverviewTags.Left).forEach { (amount, tag) ->
            val bounds = onNode(hasText(amount) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).getBoundsInRoot()
            assertTrue(bounds.width >= 80.dp, "valor cortado ($amount): ${bounds.width}")
            assertTrue(bounds.right <= 360.dp, "valor para fora da tela ($amount): $bounds")
        }
    }

    @Test
    fun `all groups shows period balance totals and receivables with group names`() = runComposeUiTest {
        setContent { SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.filled, onIntent = {}) } }

        onNodeWithTag(FinanceOverviewTags.BalanceValue).assertTextEquals("R$ 800,00")
        onNodeWithTag(FinanceOverviewTags.BalanceLabel).assertTextEquals("Saldo do mês · 3 grupos")
        onNodeWithText("R$ 1.240,00", useUnmergedTree = true).assertExists()
        onNodeWithText("R$ 440,00", useUnmergedTree = true).assertExists()
        onNodeWithTag(FinanceOverviewTags.Period).assertHasClickAction()
        onNode(hasContentDescription("Filtrar por período, Dezembro de 2026")).assertExists()
        scrollTo(FinanceOverviewTags.receivable("charge-1"))
        onNodeWithText("Vencidas · 2", useUnmergedTree = true).assertExists()
        onNode(inRow("Vôlei dos Cria", "charge-1"), useUnmergedTree = true)
            .assertExists()
        onNode(inRow("Venceu em 10 dez", "charge-1"), useUnmergedTree = true)
            .assertExists()
        onNode(hasContentDescription("Recebi de Ana Souza em Vôlei dos Cria")).assertHasClickAction()
        onNodeWithTag(FinanceOverviewTags.Launch).assertHasClickAction()
    }

    @Test
    fun `selected group hides the group line and opens its cashbox`() = runComposeUiTest {
        val intents = mutableListOf<FinanceOverviewIntent>()
        setContent { SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.group, onIntent = intents::add) } }

        onNodeWithTag(FinanceOverviewTags.BalanceLabel).assertTextEquals("Saldo do mês")
        onNodeWithTag(FinanceOverviewTags.BalanceValue).assertTextEquals("R$ 420,00")
        onNodeWithText("Vôlei dos Cria", useUnmergedTree = true).assertExists()
        scrollTo(FinanceOverviewTags.receivable("charge-1"))
        onNode(inRow("Vôlei dos Cria", "charge-1"), useUnmergedTree = true)
            .assertDoesNotExist()
        scrollTo(FinanceOverviewTags.OpenCashbox)
        onNodeWithTag(FinanceOverviewTags.OpenCashbox).performClick()

        assertEquals(listOf<FinanceOverviewIntent>(FinanceOverviewIntent.OpenGroup("group-1")), intents)
    }

    @Test
    fun `controls forward their intents`() = runComposeUiTest {
        val intents = mutableListOf<FinanceOverviewIntent>()
        setContent { SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.filled, onIntent = intents::add) } }

        onNodeWithTag(FinanceOverviewTags.Period).performClick()
        onNodeWithTag(FinanceOverviewTags.GroupSelector).performClick()
        onNodeWithTag(FinanceOverviewTags.Entered).performClick()
        onNodeWithTag(FinanceOverviewTags.Left).performClick()
        onNodeWithTag(FinanceOverviewTags.Launch).performClick()
        scrollTo(FinanceOverviewTags.receive("charge-3"))
        onNodeWithTag(FinanceOverviewTags.receive("charge-3")).performClick()
        scrollTo(FinanceOverviewTags.Tabs)
        onNodeWithTag(FinanceOverviewTags.tab(FinanceOverviewTab.Statement), useUnmergedTree = true).performClick()

        assertEquals(
            listOf(
                FinanceOverviewIntent.OpenPeriods,
                FinanceOverviewIntent.OpenGroups,
                FinanceOverviewIntent.FilterStatement(FinanceStatementFilter.In),
                FinanceOverviewIntent.FilterStatement(FinanceStatementFilter.Out),
                FinanceOverviewIntent.OpenNewEntry,
                FinanceOverviewIntent.OpenReceipt("charge-3"),
                FinanceOverviewIntent.SelectTab(FinanceOverviewTab.Statement),
            ),
            intents,
        )
    }

    @Test
    fun `receiving row disables every receive button`() = runComposeUiTest {
        setContent {
            SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.filled.copy(receivingChargeId = "charge-1"), onIntent = {}) }
        }

        scrollTo(FinanceOverviewTags.receive("charge-2"))
        onNodeWithTag(FinanceOverviewTags.receive("charge-2")).assertIsNotEnabled()
    }

    @Test
    fun `period sheet selects a period`() = runComposeUiTest {
        val intents = mutableListOf<FinanceOverviewIntent>()
        setContent {
            SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.filled.copy(periodSheetOpen = true), onIntent = intents::add) }
        }

        onNodeWithText("Novembro de 2026", useUnmergedTree = true).assertExists()
        onNodeWithTag(FinanceOverviewTags.period(FinancePeriodUi(2026, 11))).performClick()

        assertEquals(listOf<FinanceOverviewIntent>(FinanceOverviewIntent.SelectPeriod(FinancePeriodUi(2026, 11))), intents)
    }

    @Test
    fun `group sheet shows period balance per group and selects`() = runComposeUiTest {
        val intents = mutableListOf<FinanceOverviewIntent>()
        setContent { SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.groupSheet, onIntent = intents::add) } }

        onNodeWithText("Dezembro de 2026 · Saldo por grupo", useUnmergedTree = true).assertExists()
        onNode(hasText("R$ 120 a receber") and hasAnyAncestor(hasTestTag(FinanceOverviewTags.group("group-1"))), useUnmergedTree = true)
            .assertExists()
        onNode(hasText("Tudo em dia") and hasAnyAncestor(hasTestTag(FinanceOverviewTags.group("group-3"))), useUnmergedTree = true)
            .assertExists()
        onNodeWithTag(FinanceOverviewTags.group("group-2")).performClick()
        onNodeWithTag(FinanceOverviewTags.AllGroups).performClick()

        assertEquals(
            listOf<FinanceOverviewIntent>(FinanceOverviewIntent.SelectGroup("group-2"), FinanceOverviewIntent.SelectGroup(null)),
            intents,
        )
    }

    @Test
    fun `new entry sheet asks the group before continuing`() = runComposeUiTest {
        val intents = mutableListOf<FinanceOverviewIntent>()
        setContent {
            SaqzTheme {
                FinanceOverviewScreen(
                    FinanceOverviewSamples.filled.copy(newEntry = FinanceNewEntryUi(groupId = null)),
                    onIntent = intents::add,
                )
            }
        }

        onNodeWithTag(FinanceOverviewTags.NewEntryConfirm).assertIsNotEnabled()
        onNodeWithTag(FinanceOverviewTags.newEntryGroup("group-2")).performClick()
        onNodeWithText("Entrada", useUnmergedTree = true).performClick()

        assertEquals(
            listOf<FinanceOverviewIntent>(
                FinanceOverviewIntent.NewEntryGroup("group-2"),
                FinanceOverviewIntent.NewEntryKind(out = false),
            ),
            intents,
        )
    }

    @Test
    fun `statement tab lists signed movements and filter can be cleared`() = runComposeUiTest {
        val intents = mutableListOf<FinanceOverviewIntent>()
        val state = FinanceOverviewSamples.statement.copy(statementFilter = FinanceStatementFilter.Out)
        setContent { SaqzTheme { FinanceOverviewScreen(state, onIntent = intents::add) } }

        scrollTo(FinanceOverviewTags.statement("expense-1"))
        onNodeWithText("Saídas", useUnmergedTree = true).assertExists()
        onNodeWithText("− R$ 180", useUnmergedTree = true).assertExists()
        onNodeWithTag(FinanceOverviewTags.statement("charge-9"), useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag(FinanceOverviewTags.StatementShowAll).performClick()

        assertEquals(listOf<FinanceOverviewIntent>(FinanceOverviewIntent.FilterStatement(FinanceStatementFilter.All)), intents)
    }

    @Test
    fun `year statement asks for a month`() = runComposeUiTest {
        val state = FinanceOverviewSamples.statement.copy(statementNeedsMonth = true, selectedPeriod = FinancePeriodUi(2026))
        setContent { SaqzTheme { FinanceOverviewScreen(state, onIntent = {}) } }

        onNodeWithTag(FinanceOverviewTags.BalanceLabel).assertTextEquals("Saldo do ano · 3 grupos")
        scrollTo(FinanceOverviewTags.StatementNeedsMonth)
        onNodeWithTag(FinanceOverviewTags.StatementNeedsMonth).assertExists()
    }

    @Test
    fun `details failure keeps the summary and retries the details`() = runComposeUiTest {
        val intents = mutableListOf<FinanceOverviewIntent>()
        val state = FinanceOverviewSamples.filled.copy(receivablesFailed = true)
        setContent { SaqzTheme { FinanceOverviewScreen(state, onIntent = intents::add) } }

        onNodeWithTag(FinanceOverviewTags.BalanceValue).assertExists()
        scrollTo(FinanceOverviewTags.DetailsRetry)
        onNodeWithTag(FinanceOverviewTags.DetailsRetry).performClick()

        assertEquals(listOf<FinanceOverviewIntent>(FinanceOverviewIntent.RetryDetails), intents)
    }

    @Test
    fun `empty receivables say everything is up to date`() = runComposeUiTest {
        setContent {
            SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.filled.copy(receivableSections = emptyList()), onIntent = {}) }
        }

        scrollTo(FinanceOverviewTags.ReceivablesEmpty)
        onNodeWithText("Tudo em dia", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `old server shows the cash balance without entered and left`() = runComposeUiTest {
        val state: FinanceOverviewState = FinanceOverviewSamples.group.copy(
            summary = FinanceOverviewSummaryUi(balance = "R$ 990,00", isPeriodBalance = false),
        )
        setContent { SaqzTheme { FinanceOverviewScreen(state, onIntent = {}) } }

        onNodeWithTag(FinanceOverviewTags.BalanceLabel).assertTextEquals("Saldo em caixa")
        onNodeWithTag(FinanceOverviewTags.Entered).assertDoesNotExist()
    }

    @Test
    fun `empty state has no launch`() = runComposeUiTest {
        setContent { SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.empty, onIntent = {}) } }

        onNodeWithTag(FinanceOverviewTags.Empty).assertExists()
        onNodeWithTag(FinanceOverviewTags.Balance, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag(FinanceOverviewTags.Launch).assertDoesNotExist()
    }

    @Test
    fun `failure state retries`() = runComposeUiTest {
        val intents = mutableListOf<FinanceOverviewIntent>()
        setContent { SaqzTheme { FinanceOverviewScreen(FinanceOverviewSamples.failed, onIntent = intents::add) } }

        onNodeWithTag(FinanceOverviewTags.Failure).assertExists()
        onNodeWithTag(FinanceOverviewTags.Launch).assertDoesNotExist()
        onNodeWithTag(FinanceOverviewTags.Retry).assertHasClickAction().performClick()

        assertEquals(listOf<FinanceOverviewIntent>(FinanceOverviewIntent.Retry), intents)
    }
}
