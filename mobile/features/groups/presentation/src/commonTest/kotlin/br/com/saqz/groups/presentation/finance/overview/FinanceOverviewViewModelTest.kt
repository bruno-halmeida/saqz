package br.com.saqz.groups.presentation.finance.overview

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.finance.Charge
import br.com.saqz.groups.domain.finance.ChargeKind
import br.com.saqz.groups.domain.finance.ChargeList
import br.com.saqz.groups.domain.finance.ChargeStatus
import br.com.saqz.groups.domain.finance.ChargeStatusCommand
import br.com.saqz.groups.domain.finance.ExpenseList
import br.com.saqz.groups.domain.finance.ExpenseWriteCommand
import br.com.saqz.groups.domain.finance.FinanceDirection
import br.com.saqz.groups.domain.finance.FinanceError
import br.com.saqz.groups.domain.finance.FinanceOverview
import br.com.saqz.groups.domain.finance.FinanceOverviewGateway
import br.com.saqz.groups.domain.finance.FinanceOverviewGroup
import br.com.saqz.groups.domain.finance.FinanceOverviewGroupStatus
import br.com.saqz.groups.domain.finance.FinanceOverviewPeriod
import br.com.saqz.groups.domain.finance.FinanceOverviewQuery
import br.com.saqz.groups.domain.finance.FinanceOverviewTotals
import br.com.saqz.groups.domain.finance.FinanceStatementGateway
import br.com.saqz.groups.domain.finance.FinanceStatementItem
import br.com.saqz.groups.domain.finance.FinanceStatementPage
import br.com.saqz.groups.domain.finance.FinanceStatementQuery
import br.com.saqz.groups.domain.finance.FinanceStatementSummary
import br.com.saqz.groups.domain.finance.FinanceTotals
import br.com.saqz.groups.domain.finance.FinanceVersionToken
import br.com.saqz.groups.domain.finance.MonthlyChargeCommand
import br.com.saqz.groups.domain.finance.OrganizerFinanceGateway
import br.com.saqz.groups.domain.finance.PaidMethod
import br.com.saqz.groups.domain.finance.VersionedCharge
import br.com.saqz.groups.domain.finance.VersionedExpense
import br.com.saqz.groups.domain.group.GroupRole
import br.com.saqz.groups.domain.membership.ChangeMembershipRoleCommand
import br.com.saqz.groups.domain.membership.GroupInviteMetadata
import br.com.saqz.groups.domain.membership.GroupInviteUrl
import br.com.saqz.groups.domain.membership.GroupMembership
import br.com.saqz.groups.domain.membership.GroupMembershipError
import br.com.saqz.groups.domain.membership.GroupMembershipGateway
import br.com.saqz.groups.port.GroupNowPort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceOverviewViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    // 15/12/2026 ao meio-dia UTC: em qualquer fuso de teste ainda é dia 15.
    private val now = GroupNowPort { Instant.parse("2026-12-15T12:00:00Z") }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `initial load shows the period balance of every group from server cents`() = runTest {
        val fixture = Fixture()

        val state = fixture.viewModel.state.value
        assertEquals(listOf(FinanceOverviewQuery(month = "2026-12")), fixture.overview.queries)
        assertFalse(state.isLoading)
        // Saldo do mês = entrou − saiu (124000 − 44000), nunca o acumulado (150000).
        assertEquals(brl("R$ 800,00"), state.summary.balance)
        assertTrue(state.summary.isPeriodBalance)
        assertEquals(brl("R$ 1.240,00"), state.summary.entered)
        assertEquals(brl("R$ 440,00"), state.summary.left)
        assertEquals(2, state.summary.groupCount)
        assertEquals(listOf("volei", "saque"), state.groups.map { it.id })
        assertEquals(brl("R$ 420"), state.groups[0].balance)
        assertEquals(brl("R$ 120"), state.groups[0].receivable)
        assertEquals(brl("R$ 800"), state.allGroupsBalance)
        assertEquals(brl("R$ 220"), state.allGroupsReceivable)
        assertTrue(state.canLaunch)
    }

    @Test
    fun `receivables list only pending charges due in the period split by overdue`() = runTest {
        val fixture = Fixture()

        val sections = fixture.viewModel.state.value.receivableSections
        assertEquals(listOf(ChargeKind.Monthly, ChargeKind.Game), sections.map { it.kind })
        val monthly = sections.first()
        // Ana e Davi (vencidas, 40 + 40) e Pedro e Maria (no prazo, 40 + 50); a paga e a de janeiro ficam de fora.
        assertEquals(brl("R$ 170,00"), monthly.total)
        assertEquals(listOf(true, false), monthly.groups.map { it.overdue })
        assertEquals(listOf("ana-dez", "davi-dez"), monthly.groups[0].items.map { it.chargeId })
        assertEquals(brl("R$ 80,00"), monthly.groups[0].total)
        assertEquals(listOf("maria-dez", "pedro-dez"), monthly.groups[1].items.map { it.chargeId })
        val ana = monthly.groups[0].items[0]
        assertEquals("Ana Souza", ana.name)
        assertEquals("volei", ana.groupId)
        assertEquals("Vôlei dos Cria", ana.groupName)
        assertEquals(4_000L, ana.amountCents)
        assertEquals(10, ana.dueDay)
        assertEquals(12, ana.dueMonth)
        assertEquals(3L, ana.version)
        // Convidado: o nome é o do convidado, sem foto de membro.
        val guest = sections[1].groups.single().items.single()
        assertEquals("Júlia", guest.name)
        assertNull(guest.photo)
        assertEquals(brl("R$ 190,00"), fixture.viewModel.state.value.receivableTotal)
    }

    @Test
    fun `selecting a group recuts summary and lists without another request`() = runTest {
        val fixture = Fixture()

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectGroup("volei"))

        val state = fixture.viewModel.state.value
        assertEquals(1, fixture.overview.queries.size)
        assertEquals("volei", state.selectedGroupId)
        assertEquals(brl("R$ 420,00"), state.summary.balance)
        assertEquals(brl("R$ 600,00"), state.summary.entered)
        assertEquals(brl("R$ 180,00"), state.summary.left)
        assertNull(state.summary.groupCount)
        val ids = state.receivableSections.flatMap { s -> s.groups.flatMap { it.items } }.map { it.chargeId }
        assertEquals(listOf("ana-dez", "davi-dez", "pedro-dez"), ids)
        assertTrue(state.statement.all { it.groupId == "volei" })

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectGroup(null))
        assertNull(fixture.viewModel.state.value.selectedGroupId)
        assertEquals(brl("R$ 800,00"), fixture.viewModel.state.value.summary.balance)
    }

    @Test
    fun `unknown group selection is ignored`() = runTest {
        val fixture = Fixture()

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectGroup("outro"))

        assertNull(fixture.viewModel.state.value.selectedGroupId)
    }

    @Test
    fun `old server without group period numbers shows the cash balance as cash balance`() = runTest {
        val legacy = overview().let { o -> o.copy(groups = o.groups.map { it.copy(inCents = null, outCents = null, pendingCents = null) }) }
        val fixture = Fixture(overview = FakeOverviewGateway(legacy))

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectGroup("volei"))

        val state = fixture.viewModel.state.value
        assertFalse(state.summary.isPeriodBalance)
        assertEquals(brl("R$ 990,00"), state.summary.balance)
        assertNull(state.summary.entered)
        assertNull(state.summary.left)
        assertFalse(state.groups.first().balanceIsPeriod)
        assertNull(state.groups.first().receivable)
    }

    @Test
    fun `statement merges every group newest first with signed amounts and filters`() = runTest {
        val fixture = Fixture()

        val statement = fixture.viewModel.state.value.statement
        assertEquals(listOf("aluguel-volei", "aluguel-saque", "mensal-volei"), statement.map { it.id })
        assertEquals(brl("− R$ 180"), statement[0].amount)
        assertFalse(statement[0].incoming)
        assertEquals(brl("+ R$ 600"), statement[2].amount)
        assertEquals(12, statement[0].day)
        assertEquals(12, statement[0].month)
        assertEquals(
            listOf(FinanceStatementQuery(month = "2026-12", limit = 100, offset = 0)),
            fixture.statement.queries["volei"].orEmpty(),
        )

        fixture.viewModel.onIntent(FinanceOverviewIntent.FilterStatement(FinanceStatementFilter.In))
        assertEquals(FinanceOverviewTab.Statement, fixture.viewModel.state.value.tab)
        assertEquals(listOf("mensal-volei"), fixture.viewModel.state.value.visibleStatement.map { it.id })
    }

    @Test
    fun `statement follows hasMore pages`() = runTest {
        val statement = FakeStatementGateway(
            pages = mapOf(
                "volei" to listOf(page(listOf(item("p1", "2026-12-12")), hasMore = true), page(listOf(item("p2", "2026-12-01")))),
                "saque" to listOf(page(emptyList())),
            ),
        )
        val fixture = Fixture(statement = statement)

        assertEquals(listOf(0, 1), statement.queries["volei"]?.map { it.offset })
        assertEquals(listOf("p1", "p2"), fixture.viewModel.state.value.statement.map { it.id })
        assertFalse(fixture.viewModel.state.value.statementTruncated)
    }

    @Test
    fun `charges failure keeps the summary and marks only the list as failed`() = runTest {
        val charges = FakeChargesGateway().apply { failing += "saque" }
        val fixture = Fixture(charges = charges)

        var state = fixture.viewModel.state.value
        assertFalse(state.loadFailed)
        assertTrue(state.receivablesFailed)
        assertEquals(brl("R$ 800,00"), state.summary.balance)

        charges.failing.clear()
        fixture.viewModel.onIntent(FinanceOverviewIntent.RetryDetails)
        state = fixture.viewModel.state.value
        assertFalse(state.receivablesFailed)
        assertEquals(2, fixture.overview.queries.size)
    }

    @Test
    fun `roster failure keeps the charge without a name`() = runTest {
        val fixture = Fixture(members = FakeMembersGateway(fail = true))

        val ana = fixture.viewModel.state.value.receivableSections.first().groups.first().items.first()
        assertNull(ana.name)
        assertFalse(fixture.viewModel.state.value.receivablesFailed)
    }

    @Test
    fun `overview failure shows the load failure and retry loads again`() = runTest {
        val gateway = FakeOverviewGateway(overview()).apply { result = SaqzResult.Failure(FinanceError.Data(DataError.Connectivity)) }
        val fixture = Fixture(overview = gateway)

        assertTrue(fixture.viewModel.state.value.loadFailed)
        assertFalse(fixture.viewModel.state.value.canLaunch)

        gateway.result = SaqzResult.Success(overview())
        fixture.viewModel.onIntent(FinanceOverviewIntent.Retry)

        assertFalse(fixture.viewModel.state.value.loadFailed)
        assertEquals(brl("R$ 800,00"), fixture.viewModel.state.value.summary.balance)
    }

    @Test
    fun `no administered group is the empty state without launch`() = runTest {
        val none = overview().copy(groups = emptyList(), totals = FinanceOverviewTotals(0, 0, 0, 0))
        val fixture = Fixture(overview = FakeOverviewGateway(none))

        assertTrue(fixture.viewModel.state.value.isEmpty)
        assertFalse(fixture.viewModel.state.value.canLaunch)
        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenNewEntry)
        assertNull(fixture.viewModel.state.value.newEntry)
    }

    @Test
    fun `year period queries the year and asks a month for the statement`() = runTest {
        val fixture = Fixture()
        val year = fixture.viewModel.state.value.periods.last()

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectPeriod(year))

        assertEquals(FinancePeriodUi(2026), year)
        assertEquals(FinanceOverviewQuery(year = 2026), fixture.overview.queries.last())
        assertTrue(fixture.viewModel.state.value.statementNeedsMonth)
        assertFalse(fixture.viewModel.state.value.statementFailed)
        // O extrato não é pedido no ano: só a carga do mês chamou.
        assertEquals(1, fixture.statement.queries["volei"]?.size)
    }

    @Test
    fun `previous month query and current month follows the rollover`() = runTest {
        var currentNow = Instant.parse("2026-12-31T12:00:00Z")
        val fixture = Fixture(now = GroupNowPort { currentNow })

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectPeriod(FinancePeriodUi(2026, 11)))
        assertEquals(FinanceOverviewQuery(month = "2026-11"), fixture.overview.queries.last())

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectPeriod(FinancePeriodUi(2026, 12)))
        assertNull(fixture.viewModel.state.value.selectedPeriod)

        currentNow = Instant.parse("2027-01-01T12:00:00Z")
        fixture.viewModel.onIntent(FinanceOverviewIntent.Retry)
        assertEquals(FinanceOverviewQuery(month = "2027-01"), fixture.overview.queries.last())
        assertEquals(FinancePeriodUi(2027, 1), fixture.viewModel.state.value.period)
    }

    @Test
    fun `period outside the options is ignored`() = runTest {
        val fixture = Fixture()

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectPeriod(FinancePeriodUi(2020, 1)))

        assertEquals(1, fixture.overview.queries.size)
    }

    @Test
    fun `older response cannot replace the newer period`() = runTest {
        val first = CompletableDeferred<SaqzResult<FinanceOverview, FinanceError>>()
        val second = CompletableDeferred<SaqzResult<FinanceOverview, FinanceError>>()
        val gateway = FakeOverviewGateway(overview()).apply { deferred += listOf(first, second) }
        val fixture = Fixture(overview = gateway)

        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectPeriod(FinancePeriodUi(2026, 11)))
        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectPeriod(FinancePeriodUi(2026, 12)))
        second.complete(SaqzResult.Success(overview(inCents = 50_000, outCents = 10_000)))
        first.complete(SaqzResult.Success(overview(inCents = 1_00, outCents = 0)))

        assertEquals(brl("R$ 400,00"), fixture.viewModel.state.value.summary.balance)
    }

    @Test
    fun `launch in all groups asks the group and opens the chosen kind`() = runTest {
        val fixture = Fixture()

        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenNewEntry)
        assertEquals(FinanceNewEntryUi(groupId = null, out = true), fixture.viewModel.state.value.newEntry)

        // Sem grupo o "Continuar" não abre nada.
        fixture.viewModel.onIntent(FinanceOverviewIntent.ConfirmNewEntry)
        assertEquals(FinanceNewEntryUi(groupId = null, out = true), fixture.viewModel.state.value.newEntry)

        fixture.viewModel.onIntent(FinanceOverviewIntent.NewEntryGroup("desconhecido"))
        fixture.viewModel.onIntent(FinanceOverviewIntent.NewEntryGroup("saque"))
        fixture.viewModel.onIntent(FinanceOverviewIntent.NewEntryKind(out = false))
        fixture.viewModel.onIntent(FinanceOverviewIntent.ConfirmNewEntry)

        assertEquals(FinanceOverviewEffect.OpenNewEntry("saque", out = false), fixture.viewModel.effects.first())
        assertNull(fixture.viewModel.state.value.newEntry)
    }

    @Test
    fun `launch with a selected group comes with the group`() = runTest {
        val fixture = Fixture()
        fixture.viewModel.onIntent(FinanceOverviewIntent.SelectGroup("volei"))

        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenNewEntry)
        fixture.viewModel.onIntent(FinanceOverviewIntent.ConfirmNewEntry)

        assertEquals(FinanceOverviewEffect.OpenNewEntry("volei", out = true), fixture.viewModel.effects.first())
    }

    @Test
    fun `receipt marks the charge paid with method and version then reloads`() = runTest {
        val fixture = Fixture()

        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenReceipt("ana-dez"))
        assertEquals("ana-dez", fixture.viewModel.state.value.receiptCharge?.chargeId)
        fixture.viewModel.onIntent(FinanceOverviewIntent.ConfirmReceipt(PaidMethod.Cash))

        val call = fixture.charges.statusCalls.single()
        assertEquals("volei", call.groupId)
        assertEquals("ana-dez", call.chargeId)
        assertEquals(FinanceVersionToken("\"3\""), call.version)
        assertEquals(ChargeStatusCommand(ChargeStatus.Paid, paidMethod = PaidMethod.Cash), call.command)
        val state = fixture.viewModel.state.value
        assertNull(state.receivingChargeId)
        assertNull(state.receiptChargeId)
        assertEquals(2, fixture.overview.queries.size)
    }

    @Test
    fun `second confirm while receiving is ignored`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val fixture = Fixture(charges = FakeChargesGateway(statusGate = gate))

        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenReceipt("ana-dez"))
        fixture.viewModel.onIntent(FinanceOverviewIntent.ConfirmReceipt(PaidMethod.Pix))
        assertEquals("ana-dez", fixture.viewModel.state.value.receivingChargeId)
        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenReceipt("davi-dez"))
        fixture.viewModel.onIntent(FinanceOverviewIntent.ConfirmReceipt(PaidMethod.Pix))
        gate.complete(Unit)

        assertEquals(listOf("ana-dez"), fixture.charges.statusCalls.map { it.chargeId })
    }

    @Test
    fun `receipt failure keeps the charge and warns`() = runTest {
        val fixture = Fixture(charges = FakeChargesGateway(statusResult = SaqzResult.Failure(FinanceError.Forbidden)))

        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenReceipt("ana-dez"))
        fixture.viewModel.onIntent(FinanceOverviewIntent.ConfirmReceipt(PaidMethod.Pix))

        val state = fixture.viewModel.state.value
        assertTrue(state.receiptFailed)
        assertNull(state.receivingChargeId)
        assertTrue(state.receivableSections.flatMap { s -> s.groups.flatMap { it.items } }.any { it.chargeId == "ana-dez" })
        // Sem conflito não há recarga.
        assertEquals(1, fixture.overview.queries.size)
    }

    @Test
    fun `unknown charge does not open the receipt`() = runTest {
        val fixture = Fixture()

        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenReceipt("charge-x"))

        assertNull(fixture.viewModel.state.value.receiptChargeId)
    }

    @Test
    fun `opening a known group emits its id and an unknown one is ignored`() = runTest {
        val fixture = Fixture()

        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenGroup("outro"))
        fixture.viewModel.onIntent(FinanceOverviewIntent.OpenGroup("saque"))

        assertEquals(FinanceOverviewEffect.OpenGroup("saque"), fixture.viewModel.effects.first())
    }

    @Test
    fun `pull refresh failure keeps the content and warns`() = runTest {
        val fixture = Fixture()
        fixture.overview.result = SaqzResult.Failure(FinanceError.Data(DataError.Timeout))

        fixture.viewModel.onIntent(FinanceOverviewIntent.PullRefresh)

        val state = fixture.viewModel.state.value
        assertTrue(state.refreshFailed)
        assertFalse(state.isRefreshing)
        assertFalse(state.loadFailed)
        assertEquals(brl("R$ 800,00"), state.summary.balance)
    }

    @Test
    fun `tab active ignores the first appearance and refreshes after`() = runTest {
        val fixture = Fixture()

        fixture.viewModel.onIntent(FinanceOverviewIntent.TabActive)
        assertEquals(1, fixture.overview.queries.size)
        fixture.viewModel.onIntent(FinanceOverviewIntent.TabActive)
        assertEquals(2, fixture.overview.queries.size)
    }

    private inner class Fixture(
        val overview: FakeOverviewGateway = FakeOverviewGateway(overview()),
        val charges: FakeChargesGateway = FakeChargesGateway(),
        members: FakeMembersGateway = FakeMembersGateway(),
        val statement: FakeStatementGateway = FakeStatementGateway(),
        now: GroupNowPort = this@FinanceOverviewViewModelTest.now,
    ) {
        val viewModel = FinanceOverviewViewModel(overview, now, charges, members, statement)
    }
}

private fun brl(value: String) = value.replace("R$ ", "R$ ")

private fun overview(inCents: Long = 124_000, outCents: Long = 44_000) = FinanceOverview(
    period = FinanceOverviewPeriod("2026-12", null),
    totals = FinanceOverviewTotals(balanceCents = 150_000, inCents = inCents, outCents = outCents, pendingCents = 22_000),
    groups = listOf(
        FinanceOverviewGroup(
            id = "volei",
            name = "Vôlei dos Cria",
            balanceCents = 99_000,
            status = FinanceOverviewGroupStatus(pendingMonthlyCount = 3, hasBillingConfigured = true),
            inCents = 60_000,
            outCents = 18_000,
            pendingCents = 12_000,
        ),
        FinanceOverviewGroup(
            id = "saque",
            name = "Saque de Quinta",
            balanceCents = 51_000,
            status = FinanceOverviewGroupStatus(pendingMonthlyCount = 2, hasBillingConfigured = true),
            inCents = 64_000,
            outCents = 26_000,
            pendingCents = 10_000,
        ),
    ),
    recentTransactions = emptyList(),
)

private fun charge(
    id: String,
    group: String,
    member: String,
    cents: Long,
    due: String,
    status: ChargeStatus = ChargeStatus.Pending,
    kind: ChargeKind = ChargeKind.Monthly,
    guest: String? = null,
) = Charge(
    id = id,
    groupId = GroupId(group),
    memberId = member,
    kind = kind,
    month = if (kind == ChargeKind.Monthly) due.take(7) else null,
    amountCents = cents,
    dueDate = due,
    status = status,
    version = 3,
    audit = emptyList(),
    guestDisplayName = guest,
)

private fun page(items: List<FinanceStatementItem>, hasMore: Boolean = false) = FinanceStatementPage(
    month = "2026-12",
    items = items,
    summary = FinanceStatementSummary(0, 0, 0, 0),
    limit = 100,
    offset = 0,
    hasMore = hasMore,
)

private fun item(id: String, date: String, cents: Long = -18_000, direction: FinanceDirection = FinanceDirection.Out) =
    FinanceStatementItem(
        id = id,
        type = "EXPENSE",
        direction = direction,
        title = "Aluguel da quadra",
        category = "VENUE",
        paidMethod = null,
        occurredAt = date,
        amountCents = cents,
    )

private class FakeOverviewGateway(var success: FinanceOverview) : FinanceOverviewGateway {
    var result: SaqzResult<FinanceOverview, FinanceError> = SaqzResult.Success(success)
    val queries = mutableListOf<FinanceOverviewQuery>()
    val deferred = mutableListOf<CompletableDeferred<SaqzResult<FinanceOverview, FinanceError>>>()

    override suspend fun overview(query: FinanceOverviewQuery): SaqzResult<FinanceOverview, FinanceError> {
        val index = queries.size
        queries += query
        // A primeira carga (init) responde na hora; as seguintes esperam o teste quando há `deferred`.
        return if (index > 0 && deferred.size >= index) deferred[index - 1].await() else result
    }
}

private class StatusCall(val groupId: String, val chargeId: String, val version: FinanceVersionToken, val command: ChargeStatusCommand)

private class FakeChargesGateway(
    private val statusResult: SaqzResult<VersionedCharge, FinanceError>? = null,
    private val statusGate: CompletableDeferred<Unit>? = null,
) : OrganizerFinanceGateway {
    val failing = mutableSetOf<String>()
    val statusCalls = mutableListOf<StatusCall>()
    val byGroup = mapOf(
        "volei" to listOf(
            charge("ana-dez", "volei", "ana", 4_000, "2026-12-10"),
            charge("davi-dez", "volei", "davi", 4_000, "2026-12-10"),
            charge("pedro-dez", "volei", "pedro", 4_000, "2026-12-20"),
            charge("bia-dez", "volei", "bia", 4_000, "2026-12-05", status = ChargeStatus.Paid),
            charge("ana-jan", "volei", "ana", 4_000, "2027-01-10"),
            charge("ana-nov", "volei", "ana", 4_000, "2026-11-10"),
        ),
        "saque" to listOf(
            charge("maria-dez", "saque", "maria", 5_000, "2026-12-19"),
            charge("julia-jogo", "saque", "maria", 2_000, "2026-12-03", kind = ChargeKind.Game, guest = "Júlia"),
            charge("rita-dez", "saque", "rita", 5_000, "2026-12-22", status = ChargeStatus.Cancelled),
        ),
    )

    override suspend fun charges(groupId: GroupId): SaqzResult<ChargeList, FinanceError> =
        if (groupId.value in failing) {
            SaqzResult.Failure(FinanceError.Data(DataError.Server))
        } else {
            SaqzResult.Success(ChargeList(byGroup[groupId.value].orEmpty()))
        }

    override suspend fun updateChargeStatus(
        groupId: GroupId,
        chargeId: String,
        version: FinanceVersionToken,
        command: ChargeStatusCommand,
    ): SaqzResult<VersionedCharge, FinanceError> {
        statusCalls += StatusCall(groupId.value, chargeId, version, command)
        statusGate?.await()
        return statusResult ?: SaqzResult.Success(
            VersionedCharge(
                byGroup.getValue(groupId.value).first { it.id == chargeId }.copy(status = ChargeStatus.Paid, version = 4),
                FinanceVersionToken("\"4\""),
            ),
        )
    }

    override suspend fun generateMonthly(groupId: GroupId, command: MonthlyChargeCommand): SaqzResult<ChargeList, FinanceError> =
        error("não usado")

    override suspend fun resolveChargeReview(
        groupId: GroupId,
        chargeId: String,
        version: FinanceVersionToken,
    ): SaqzResult<VersionedCharge, FinanceError> =
        error("não usado")

    override suspend fun expenses(groupId: GroupId): SaqzResult<ExpenseList, FinanceError> = error("não usado")

    override suspend fun createExpense(groupId: GroupId, command: ExpenseWriteCommand): SaqzResult<VersionedExpense, FinanceError> =
        error("não usado")

    override suspend fun editExpense(
        groupId: GroupId,
        expenseId: String,
        version: FinanceVersionToken,
        command: ExpenseWriteCommand,
    ): SaqzResult<VersionedExpense, FinanceError> = error("não usado")

    override suspend fun voidExpense(
        groupId: GroupId,
        expenseId: String,
        version: FinanceVersionToken,
    ): SaqzResult<VersionedExpense, FinanceError> =
        error("não usado")

    override suspend fun totals(groupId: GroupId): SaqzResult<FinanceTotals, FinanceError> = error("não usado")
}

private class FakeMembersGateway(private val fail: Boolean = false) : GroupMembershipGateway {
    private val members = listOf(
        GroupMembership("ana", "Ana Souza", GroupRole.ATHLETE, photoTag = "t1"),
        GroupMembership("davi", "Davi Melo", GroupRole.ATHLETE),
        GroupMembership("pedro", "Pedro Vaz", GroupRole.ATHLETE),
        GroupMembership("maria", "Maria Luz", GroupRole.ATHLETE),
    )

    override suspend fun listMemberships(groupId: GroupId): SaqzResult<List<GroupMembership>, GroupMembershipError> =
        if (fail) SaqzResult.Failure(GroupMembershipError.DataFailure(DataError.Server)) else SaqzResult.Success(members)

    override suspend fun changeRole(command: ChangeMembershipRoleCommand): SaqzResult<GroupMembership, GroupMembershipError> =
        error("não usado")

    override suspend fun rotateInvite(groupId: GroupId): SaqzResult<GroupInviteUrl, GroupMembershipError> = error("não usado")

    override suspend fun readInviteMetadata(groupId: GroupId): SaqzResult<GroupInviteMetadata, GroupMembershipError> =
        error("não usado")

    override suspend fun expireInvite(groupId: GroupId): SaqzResult<Unit, GroupMembershipError> = error("não usado")
}

private class FakeStatementGateway(
    private val pages: Map<String, List<FinanceStatementPage>> = mapOf(
        "volei" to listOf(
            page(
                listOf(
                    item("aluguel-volei", "2026-12-12"),
                    item("mensal-volei", "2026-12-10", cents = 60_000, direction = FinanceDirection.In).copy(title = "Mensalidades"),
                ),
            ),
        ),
        "saque" to listOf(page(listOf(item("aluguel-saque", "2026-12-11", cents = -14_000)))),
    ),
) : FinanceStatementGateway {
    val queries = mutableMapOf<String, MutableList<FinanceStatementQuery>>()

    override suspend fun statement(groupId: GroupId, query: FinanceStatementQuery): SaqzResult<FinanceStatementPage, FinanceError> {
        val calls = queries.getOrPut(groupId.value) { mutableListOf() }
        calls += query
        val list = pages[groupId.value].orEmpty()
        return SaqzResult.Success(list.getOrElse(calls.size - 1) { page(emptyList()) })
    }
}
