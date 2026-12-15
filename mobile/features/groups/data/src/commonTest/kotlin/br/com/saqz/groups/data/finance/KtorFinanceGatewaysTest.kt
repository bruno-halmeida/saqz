package br.com.saqz.groups.data.finance

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.finance.*
import br.com.saqz.network.*
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.*
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class KtorFinanceGatewaysTest {
    @Test
    fun `organizer charges map identities cents status audit and totals`() = runTest {
        val result = organizer { json(CHARGES) }.charges(GROUP)
        val value = assertIs<SaqzResult.Success<ChargeList>>(result).value
        val game = value.charges.first()

        assertEquals(2_500L, game.amountCents)
        assertEquals(ChargeKind.Game, game.kind)
        assertEquals(GAME, game.gameId)
        assertNull(game.month)
        assertEquals(ChargeStatus.Pending, game.status)
        assertEquals(PaidMethod.Cash, game.paidMethod)
        assertEquals(ChargeStatus.Paid, game.audit.single().newStatus)
        assertEquals(2_500L, value.totals?.pendingCents)
        assertEquals(5_000L, value.totals?.paidCents)
    }

    @Test
    fun `withdrew mark is read when present and defaults to false when the server omits it`() = runTest {
        val marked = CHARGES.replaceFirst("\"reviewRequired\":true", "\"withdrew\":true,\"reviewRequired\":true")
        val withMark = success(organizer { json(marked) }.charges(GROUP)).charges
        val withoutMark = success(organizer { json(CHARGES) }.charges(GROUP)).charges

        assertTrue(withMark.first().withdrew)
        assertFalse(withMark.last().withdrew)
        assertTrue(withoutMark.none { it.withdrew })
    }

    @Test
    fun `electronic order mark is read when present and defaults to false when the server omits it`() = runTest {
        val marked = CHARGES.replaceFirst("\"reviewRequired\":true", "\"electronicOrder\":true,\"reviewRequired\":true")
        val withMark = success(organizer { json(marked) }.charges(GROUP)).charges
        val withoutMark = success(organizer { json(CHARGES) }.charges(GROUP)).charges

        assertTrue(withMark.first().electronicOrder)
        assertFalse(withMark.last().electronicOrder)
        assertTrue(withoutMark.none { it.electronicOrder })
    }

    @Test
    fun `charge paid by the app reads payable value settled by and method and stays off on the old server`() = runTest {
        val app = CHARGES.replaceFirst("\"reviewRequired\":true",
            "\"payableCents\":2128,\"settledBy\":\"APP\",\"appMethod\":\"CARD\",\"reviewRequired\":true")
        val paid = success(organizer { json(app) }.charges(GROUP)).charges.first()
        val old = success(organizer { json(CHARGES) }.charges(GROUP)).charges.first()

        assertEquals(2128L, paid.payableCents)
        assertTrue(paid.settledByApp)
        assertEquals(AppPaymentMethod.Card, paid.appMethod)
        assertTrue(paid.settledElectronically)
        assertFalse(old.settledByApp)
        assertEquals(null, old.payableCents)
        assertEquals(null, old.appMethod)
    }

    @Test
    fun `charge status undo sends pending with the quoted version and the note`() = runTest {
        organizer { request ->
            assertEquals("/api/groups/${GROUP.value}/charges/$CHARGE/status", request.url.encodedPath)
            assertEquals("\"4\"", request.headers[HttpHeaders.IfMatch])
            assertEquals("PENDING", request.json().getValue("status").jsonPrimitive.content)
            assertEquals("Lancei errado", request.json().getValue("note").jsonPrimitive.content)
            versioned(CHARGE_JSON, "\"5\"")
        }.updateChargeStatus(
            GROUP,
            CHARGE,
            FinanceVersionToken("\"4\""),
            ChargeStatusCommand(ChargeStatus.Pending, "Lancei errado"),
        )
    }

    @Test
    fun `monthly charge maps month member and cancelled status`() = runTest {
        val value = success(organizer { json(CHARGES) }.charges(GROUP)).charges.last()

        assertEquals(ChargeKind.Monthly, value.kind)
        assertEquals("2026-08", value.month)
        assertEquals(MEMBER, value.memberId)
        assertEquals(ChargeStatus.Cancelled, value.status)
    }

    @Test
    fun `athlete uses own charge route without organizer totals`() = runTest {
        val result = athlete { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("/api/groups/${GROUP.value}/charges/me", request.url.encodedPath)
            json(OWN_CHARGES)
        }.ownCharges(GROUP)

        val value = success(result)
        assertEquals(MEMBER, value.charges.single().memberId)
        assertNull(value.totals)
    }

    @Test
    fun `monthly request contains only stable business fields`() = runTest {
        organizer { request ->
            val body = request.json()
            assertEquals(setOf("requestId", "month", "amountCents", "dueDate", "memberIds"), body.keys)
            assertEquals(KEY, body.getValue("requestId").jsonPrimitive.content)
            assertEquals(7_000L, body.getValue("amountCents").jsonPrimitive.long)
            assertEquals(setOf(MEMBER, MEMBER2), body.getValue("memberIds").jsonArray.map { it.jsonPrimitive.content }.toSet())
            json(OWN_CHARGES)
        }.generateMonthly(GROUP, monthly())
    }

    @Test
    fun `monthly request contains no settlement refund balance or credential fields`() = runTest {
        organizer { request ->
            val keys = request.json().keys.map(String::lowercase)
            assertTrue(keys.none { it in setOf("settlement", "partial", "refund", "balance", "credential", "token") })
            json(OWN_CHARGES)
        }.generateMonthly(GROUP, monthly())
    }

    @Test
    fun `charge status sends quoted version exact status and note`() = runTest {
        organizer { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/groups/${GROUP.value}/charges/$CHARGE/status", request.url.encodedPath)
            assertEquals("\"4\"", request.headers[HttpHeaders.IfMatch])
            assertEquals("WAIVED", request.json().getValue("status").jsonPrimitive.content)
            assertEquals("Ajuste manual", request.json().getValue("note").jsonPrimitive.content)
            versioned(CHARGE_JSON, "\"5\"")
        }.updateChargeStatus(
            GROUP,
            CHARGE,
            FinanceVersionToken("\"4\""),
            ChargeStatusCommand(ChargeStatus.Waived, "Ajuste manual"),
        )
    }

    @Test
    fun `charge status maps returned version and appended audit`() = runTest {
        val result = organizer { versioned(CHARGE_JSON, "\"5\"") }.updateChargeStatus(
            GROUP,
            CHARGE,
            FinanceVersionToken("\"4\""),
            ChargeStatusCommand(ChargeStatus.Paid),
        )
        val value = success(result)

        assertEquals("\"5\"", value.version.value)
        assertEquals("actor-1", value.charge.audit.single().actorId)
    }

    @Test
    fun `charge status sends paid method`() = runTest {
        organizer { request ->
            assertEquals("PAID", request.json().getValue("status").jsonPrimitive.content)
            assertEquals("CASH", request.json().getValue("paidMethod").jsonPrimitive.content)
            versioned(CHARGE_JSON, "\"5\"")
        }.updateChargeStatus(
            GROUP,
            CHARGE,
            FinanceVersionToken("\"4\""),
            ChargeStatusCommand(ChargeStatus.Paid, paidMethod = PaidMethod.Cash),
        )
    }

    @Test
    fun `expense list maps category notes audit status and active total`() = runTest {
        val value = success(organizer { json(EXPENSES) }.expenses(GROUP))
        val expense = value.expenses.single()

        assertEquals(12_345L, expense.amountCents)
        assertEquals(ExpenseCategory.Other, expense.category)
        assertEquals("Água", expense.customCategory)
        assertEquals("Compra manual", expense.notes)
        assertEquals(ExpenseStatus.Active, expense.status)
        assertEquals(ExpenseAction.Created, expense.audit.single().action)
        assertEquals(12_345L, value.activeTotalCents)
    }

    @Test
    fun `expense list maps racha direction and unknown category tolerantly`() = runTest {
        val racha = success(
            organizer {
                json(EXPENSES.replace("\"OTHER\"", "\"RACHA\"").replace("\"ACTIVE\"", "\"ACTIVE\",\"direction\":\"IN\""))
            }.expenses(GROUP),
        ).expenses.single()
        assertEquals(ExpenseCategory.Racha, racha.category)
        assertEquals(FinanceDirection.In, racha.direction)

        val unknown = success(
            organizer { json(EXPENSES.replace("\"OTHER\"", "\"NEW_CATEGORY\"")) }.expenses(GROUP),
        ).expenses.single()
        assertEquals(ExpenseCategory.Other, unknown.category)
    }

    @Test
    fun `expense create sends idempotency key and maps version`() = runTest {
        val result = organizer { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/groups/${GROUP.value}/expenses", request.url.encodedPath)
            assertEquals(KEY, request.json().getValue("requestId").jsonPrimitive.content)
            versioned(EXPENSE_JSON, "\"1\"")
        }.createExpense(GROUP, expense(KEY))

        assertEquals("\"1\"", success(result).version.value)
    }

    @Test
    fun `expense edit sends cents vocabulary and quoted version`() = runTest {
        organizer { request ->
            assertEquals(HttpMethod.Put, request.method)
            assertEquals("/api/groups/${GROUP.value}/expenses/$EXPENSE", request.url.encodedPath)
            assertEquals("\"1\"", request.headers[HttpHeaders.IfMatch])
            assertEquals(12_345L, request.json().getValue("amountCents").jsonPrimitive.long)
            assertEquals("OTHER", request.json().getValue("category").jsonPrimitive.content)
            versioned(EXPENSE_JSON, "\"2\"")
        }.editExpense(GROUP, EXPENSE, FinanceVersionToken("\"1\""), expense())
    }

    @Test
    fun `expense create sends optional direction`() = runTest {
        organizer { request ->
            assertEquals("IN", request.json().getValue("direction").jsonPrimitive.content)
            versioned(EXPENSE_JSON, "\"1\"")
        }.createExpense(GROUP, expense(KEY).copy(direction = FinanceDirection.In))
    }

    @Test
    fun `statement sends filters and maps signed page`() = runTest {
        val value = success(
            KtorFinanceStatementGateway(auth(Tokens()) { request ->
                assertEquals("2026-08", request.url.parameters["month"])
                assertEquals("OUT", request.url.parameters["direction"])
                assertEquals("5", request.url.parameters["limit"])
                assertEquals("2", request.url.parameters["offset"])
                json(STATEMENT)
            }, retryDelay = {}).statement(
                GROUP,
                FinanceStatementQuery("2026-08", FinanceDirection.Out, limit = 5, offset = 2),
            ),
        )
        assertEquals("-700", value.items.single().amountCents.toString())
        assertEquals(FinanceDirection.Out, value.items.single().direction)
        assertEquals(PaidMethod.Cash, value.items.single().paidMethod)
        assertEquals(2_300L, value.summary.periodBalanceCents)
    }

    @Test
    fun `overview sends period and maps structured groups`() = runTest {
        val value = success(
            KtorFinanceOverviewGateway(auth(Tokens()) { request ->
                assertEquals("2026", request.url.parameters["year"])
                json(OVERVIEW)
            }, retryDelay = {}).overview(FinanceOverviewQuery(year = 2026)),
        )
        assertEquals(2026, value.period.year)
        assertEquals(2, value.groups.single().status.pendingMonthlyCount)
        assertEquals(FinanceDirection.In, value.recentTransactions.single().direction)
        // Servidor antigo: sem os números do período por grupo.
        assertEquals(null, value.groups.single().inCents)
        assertEquals(null, value.groups.single().periodBalanceCents)
    }

    @Test
    fun `overview maps period numbers of each group`() = runTest {
        val value = success(
            KtorFinanceOverviewGateway(auth(Tokens()) { request ->
                assertEquals("/api/me/finance/overview", request.url.encodedPath)
                assertEquals("2026-12", request.url.parameters["month"])
                assertEquals(null, request.url.parameters["year"])
                json(OVERVIEW_WITH_GROUP_PERIOD)
            }, retryDelay = {}).overview(FinanceOverviewQuery(month = "2026-12")),
        )
        val group = value.groups.single()
        assertEquals("group-1", group.id)
        assertEquals(60_000L, group.inCents)
        assertEquals(18_000L, group.outCents)
        assertEquals(12_000L, group.pendingCents)
        assertEquals(42_000L, group.periodBalanceCents)
        assertEquals(99_000L, group.balanceCents)
        assertEquals(80_000L, value.totals.periodBalanceCents)
    }

    @Test
    fun `expense void sends no body and maps voided result`() = runTest {
        val result = organizer { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/groups/${GROUP.value}/expenses/$EXPENSE/void", request.url.encodedPath)
            assertEquals("\"2\"", request.headers[HttpHeaders.IfMatch])
            assertTrue(request.body !is TextContent)
            versioned(VOID_EXPENSE_JSON, "\"3\"")
        }.voidExpense(GROUP, EXPENSE, FinanceVersionToken("\"2\""))

        assertEquals(ExpenseStatus.Voided, success(result).expense.status)
        assertEquals("\"3\"", success(result).version.value)
    }

    @Test
    fun `finance totals map every bucket`() = runTest {
        val value = success(organizer { json(TOTALS) }.totals(GROUP))
        assertEquals(FinanceTotals(2_500L, 5_000L, 1_000L, 7_000L, 12_345L), value)
    }

    @Test
    fun `missing charge version is invalid response`() = runTest {
        val result = organizer { json(CHARGE_JSON) }.updateChargeStatus(
            GROUP, CHARGE, FinanceVersionToken("\"4\""), ChargeStatusCommand(ChargeStatus.Paid),
        )
        assertInvalidResponse(result)
    }

    @Test
    fun `missing expense version is invalid response`() = runTest {
        assertInvalidResponse(organizer { json(EXPENSE_JSON) }.createExpense(GROUP, expense(KEY)))
    }

    @Test
    fun `validation maps exact finance field errors`() {
        val result = problem(400, "VALIDATION_FAILED", mapOf("amountCents" to listOf("is invalid"))).toFinanceError()
        val validation = assertIs<FinanceError.Validation>(result)
        assertEquals(mapOf("amountCents" to listOf("is invalid")), validation.error.details.fieldMessages)
    }

    @Test fun `group not found is hidden`() = assertEquals(FinanceError.HiddenResource, problem(404, "GROUP_NOT_FOUND").toFinanceError())
    @Test fun `game not found is hidden`() = assertEquals(FinanceError.HiddenResource, problem(404, "GAME_NOT_FOUND").toFinanceError())
    @Test fun `access forbidden maps distinctly`() = assertEquals(FinanceError.Forbidden, problem(403, "ACCESS_FORBIDDEN").toFinanceError())
    @Test fun `version conflict maps distinctly`() = assertEquals(FinanceError.Conflict, problem(409, "VERSION_CONFLICT").toFinanceError())
    @Test fun `precondition maps distinctly`() = assertEquals(FinanceError.PreconditionRequired, problem(428, "PRECONDITION_REQUIRED").toFinanceError())
    @Test fun `invalid lifecycle maps distinctly`() = assertEquals(FinanceError.InvalidLifecycle, problem(409, "INVALID_GAME_TRANSITION").toFinanceError())
    @Test fun `authentication maps distinctly`() = assertEquals(FinanceError.Authentication, problem(401, "AUTHENTICATION_REQUIRED").toFinanceError())
    @Test fun `timeout maps shared error`() = assertDataError(DataError.Timeout, NetworkError.Timeout.toFinanceError())
    @Test fun `connectivity maps shared error`() = assertDataError(DataError.Connectivity, NetworkError.Connectivity.toFinanceError())
    @Test fun `payload too large maps shared error`() = assertDataError(DataError.PayloadTooLarge, NetworkError.PayloadTooLarge.toFinanceError())
    @Test fun `unavailable maps server error`() = assertDataError(DataError.Server, NetworkError.Unavailable.toFinanceError())
    @Test fun `unknown maps unknown error`() = assertDataError(DataError.Unknown, NetworkError.Unknown.toFinanceError())
    @Test fun `invalid response maps shared error`() = assertDataError(DataError.InvalidResponse, NetworkError.InvalidResponse.toFinanceError())
    @Test fun `unknown 5xx problem maps server error`() = assertDataError(DataError.Server, problem(503, "UNKNOWN").toFinanceError())
    @Test fun `unknown 4xx problem maps unknown error`() = assertDataError(DataError.Unknown, problem(400, "UNKNOWN").toFinanceError())

    @Test
    fun `read retries three times with exact schedule`() = runTest {
        var calls = 0
        val delays = mutableListOf<Long>()
        val gateway = organizer(delays = delays) {
            calls++
            if (calls < 4) unavailable() else json(TOTALS)
        }

        assertIs<SaqzResult.Success<FinanceTotals>>(gateway.totals(GROUP))
        assertEquals(4, calls)
        assertEquals(listOf(500L, 1_000L, 2_000L), delays)
    }

    @Test
    fun `idempotent monthly write retries`() = runTest {
        var calls = 0
        val result = organizer {
            calls++
            if (calls == 1) unavailable() else json(OWN_CHARGES)
        }.generateMonthly(GROUP, monthly())

        assertIs<SaqzResult.Success<ChargeList>>(result)
        assertEquals(2, calls)
    }

    @Test
    fun `blank monthly key disables retry`() = runTest {
        var calls = 0
        val result = organizer {
            calls++
            unavailable()
        }.generateMonthly(GROUP, monthly().copy(requestId = ""))

        assertIs<SaqzResult.Failure<FinanceError>>(result)
        assertEquals(1, calls)
    }

    @Test
    fun `idempotent expense create retries`() = runTest {
        var calls = 0
        val result = organizer {
            calls++
            if (calls == 1) unavailable() else versioned(EXPENSE_JSON, "\"1\"")
        }.createExpense(GROUP, expense(KEY))

        assertIs<SaqzResult.Success<VersionedExpense>>(result)
        assertEquals(2, calls)
    }

    @Test
    fun `expense create without key does not retry`() = runTest {
        var calls = 0
        organizer { calls++; unavailable() }.createExpense(GROUP, expense())
        assertEquals(1, calls)
    }

    @Test
    fun `resolving a review posts to the review route with the quoted version and no body`() = runTest {
        val result = organizer { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/groups/${GROUP.value}/charges/$CHARGE/review/resolve", request.url.encodedPath)
            assertEquals("\"4\"", request.headers[HttpHeaders.IfMatch])
            versioned(CHARGE_JSON, "\"5\"")
        }.resolveChargeReview(GROUP, CHARGE, FinanceVersionToken("\"4\""))

        assertEquals("\"5\"", success(result).version.value)
    }

    @Test
    fun `resolving a review does not retry`() = runTest {
        var calls = 0
        organizer { calls++; unavailable() }.resolveChargeReview(GROUP, CHARGE, FinanceVersionToken("\"4\""))
        assertEquals(1, calls)
    }

    @Test
    fun `status mutation does not retry`() = runTest {
        var calls = 0
        organizer { calls++; unavailable() }.updateChargeStatus(
            GROUP, CHARGE, FinanceVersionToken("\"4\""), ChargeStatusCommand(ChargeStatus.Paid),
        )
        assertEquals(1, calls)
    }

    @Test
    fun `void mutation does not retry`() = runTest {
        var calls = 0
        organizer { calls++; unavailable() }.voidExpense(GROUP, EXPENSE, FinanceVersionToken("\"2\""))
        assertEquals(1, calls)
    }

    @Test
    fun `retry exhaustion returns final typed error`() = runTest {
        var calls = 0
        val result = organizer { calls++; unavailable() }.totals(GROUP)
        assertDataError(DataError.Server, assertIs<SaqzResult.Failure<FinanceError>>(result).error)
        assertEquals(4, calls)
    }

    @Test
    fun `transport cancellation propagates`() = runTest {
        val gateway = organizer { throw CancellationException("cancel") }
        assertFailsWith<CancellationException> { gateway.charges(GROUP) }
    }

    @Test
    fun `retry delay cancellation propagates`() = runTest {
        val gateway = KtorOrganizerFinanceGateway(auth(Tokens()) { unavailable() }) {
            throw CancellationException("cancel delay")
        }
        assertFailsWith<CancellationException> { gateway.totals(GROUP) }
    }

    private fun monthly() = MonthlyChargeCommand(KEY, "2026-08", 7_000L, "2026-08-10", linkedSetOf(MEMBER, MEMBER2))

    private fun expense(key: String? = null) = ExpenseWriteCommand(
        requestId = key,
        description = "Água do jogo",
        amountCents = 12_345L,
        expenseDate = "2026-08-12",
        category = ExpenseCategory.Other,
        customCategory = "Água",
        notes = "Compra manual",
    )

    private fun athlete(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        KtorAthleteFinanceGateway(auth(Tokens(), handler), retryDelay = {})

    private fun organizer(
        delays: MutableList<Long>? = null,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ) = KtorOrganizerFinanceGateway(auth(Tokens(), handler)) { delay -> delays?.add(delay) }

    private fun auth(
        tokens: IdTokenProvider,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): AuthenticatedNetworkClient {
        val network = NetworkClient(
            MockEngine { request -> handler(request) },
            NetworkConfig(NetworkEnvironment.Test, "https://api.example.test/"),
        )
        return AuthenticatedNetworkClient(network, tokens, NoopInvalidator())
    }

    private fun MockRequestHandleScope.json(body: String) = respond(body, headers = jsonHeaders())

    private fun MockRequestHandleScope.versioned(body: String, etag: String) = respond(
        body,
        headers = headersOf(
            HttpHeaders.ContentType to listOf("application/json"),
            HttpHeaders.ETag to listOf(etag),
        ),
    )

    private fun MockRequestHandleScope.unavailable() = respond(
        """{"status":503,"code":"TEMPORARY","correlationId":"safe"}""",
        HttpStatusCode.ServiceUnavailable,
        jsonHeaders(),
    )

    private fun HttpRequestData.json() = Json.parseToJsonElement((body as TextContent).text).jsonObject
    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

    private fun problem(status: Int, code: String, fields: Map<String, List<String>>? = null) =
        NetworkError.ApiProblemError(ApiProblem(status, code, "safe-correlation", fields))

    private fun <T> success(result: SaqzResult<T, FinanceError>) = assertIs<SaqzResult.Success<T>>(result).value

    private fun assertInvalidResponse(result: SaqzResult<*, FinanceError>) =
        assertDataError(DataError.InvalidResponse, assertIs<SaqzResult.Failure<FinanceError>>(result).error)

    private fun assertDataError(expected: DataError, actual: FinanceError) =
        assertEquals(expected, assertIs<FinanceError.Data>(actual).error)

    private class Tokens : IdTokenProvider {
        override fun token(forceRefresh: Boolean, completion: (TokenResult) -> Unit) =
            completion(TokenResult.Available("obviously-fake-token"))
    }

    private class NoopInvalidator : SessionInvalidator {
        override fun invalidate() = Unit
    }

    private companion object {
        val GROUP = GroupId("group-1")
        const val GAME = "game-1"
        const val MEMBER = "member-1"
        const val MEMBER2 = "member-2"
        const val CHARGE = "charge-1"
        const val EXPENSE = "expense-1"
        const val KEY = "finance-key"
        const val CHARGE_JSON = """{"id":"charge-1","groupId":"group-1","memberId":"member-1","kind":"GAME","gameId":"game-1","month":null,"amountCents":2500,"dueDate":"2026-08-12","status":"PENDING","reviewRequired":true,"version":5,"events":[{"actorId":"actor-1","oldStatus":"PENDING","newStatus":"PAID","note":"Recebido","occurredAt":"2026-08-12T10:00:00Z"}]}"""
        const val CHARGES = """{"charges":[{"id":"charge-1","groupId":"group-1","memberId":"member-1","kind":"GAME","gameId":"game-1","month":null,"amountCents":2500,"dueDate":"2026-08-12","status":"PENDING","reviewRequired":true,"version":5,"paidMethod":"CASH","events":[{"actorId":"actor-1","oldStatus":"PENDING","newStatus":"PAID","note":"Recebido","occurredAt":"2026-08-12T10:00:00Z"}]},{"id":"charge-2","groupId":"group-1","memberId":"member-1","kind":"MONTHLY","gameId":null,"month":"2026-08","amountCents":7000,"dueDate":"2026-08-10","status":"CANCELLED","version":2,"events":[]}],"pendingTotalCents":2500,"paidTotalCents":5000,"waivedTotalCents":1000,"cancelledTotalCents":7000}"""
        const val OWN_CHARGES = """{"charges":[$CHARGE_JSON]}"""
        const val EXPENSE_JSON = """{"id":"expense-1","groupId":"group-1","description":"Água do jogo","amountCents":12345,"expenseDate":"2026-08-12","category":"OTHER","customCategory":"Água","notes":"Compra manual","status":"ACTIVE","version":1,"events":[{"actorId":"actor-1","action":"CREATED","occurredAt":"2026-08-12T10:00:00Z"}]}"""
        const val VOID_EXPENSE_JSON = """{"id":"expense-1","groupId":"group-1","description":"Água do jogo","amountCents":12345,"expenseDate":"2026-08-12","category":"OTHER","customCategory":"Água","notes":"Compra manual","status":"VOIDED","version":3,"events":[{"actorId":"actor-1","action":"VOIDED","occurredAt":"2026-08-13T10:00:00Z"}]}"""
        const val EXPENSES = """{"expenses":[$EXPENSE_JSON],"activeExpenseTotalCents":12345}"""
        const val TOTALS = """{"pendingChargeCents":2500,"paidChargeCents":5000,"waivedChargeCents":1000,"cancelledChargeCents":7000,"activeExpenseCents":12345}"""
        const val STATEMENT = """{"month":"2026-08","items":[{"id":"expense-1","type":"EXPENSE","direction":"OUT","title":"Aluguel","category":"VENUE","paidMethod":"CASH","occurredAt":"2026-08-19T03:00:00Z","amountCents":-700}],"summary":{"totalInCents":3000,"totalOutCents":700,"periodBalanceCents":2300,"accumulatedBalanceCents":1800},"limit":5,"offset":2,"hasMore":false}"""
        const val OVERVIEW = """{"period":{"month":null,"year":2026},"totals":{"balanceCents":6000,"inCents":12000,"outCents":6000,"pendingCents":4000},"groups":[{"id":"group-1","name":"Grupo","balanceCents":12000,"pendingMonthlyCount":2,"hasBillingConfigured":true}],"recentTransactions":[{"id":"launch-1","groupId":"group-1","groupName":"Grupo","kind":"LAUNCH","direction":"IN","memberName":null,"description":"Racha","amountCents":1200,"occurredAt":"2026-08-02T10:00:00Z"}]}"""
        const val OVERVIEW_WITH_GROUP_PERIOD = """{"period":{"month":"2026-12","year":null},"totals":{"balanceCents":150000,"inCents":124000,"outCents":44000,"pendingCents":22000},"groups":[{"id":"group-1","name":"Vôlei dos Cria","balanceCents":99000,"pendingMonthlyCount":2,"hasBillingConfigured":true,"inCents":60000,"outCents":18000,"pendingCents":12000}],"recentTransactions":[]}"""
    }
}
