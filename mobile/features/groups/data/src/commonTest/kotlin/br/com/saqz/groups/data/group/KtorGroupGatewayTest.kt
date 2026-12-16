package br.com.saqz.groups.data.group

import br.com.saqz.domain.*
import br.com.saqz.groups.domain.group.*
import br.com.saqz.network.*
import io.ktor.client.engine.mock.*
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.*
import io.ktor.http.content.TextContent
import io.ktor.util.network.UnresolvedAddressException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class KtorGroupGatewayTest {
    @Test fun `create uses exact route and method`() =
        runTest {
            fixture { req ->
                assertEquals(HttpMethod.Post, req.method)
                assertEquals("/api/groups", req.url.encodedPath)
                group()
            }.gateway.create(create())
        }

    @Test fun `create maps exact basic body`() =
        runTest {
            fixture { req ->
                assertEquals(setOf("requestId", "name", "timeZone"), req.bodyJson().keys)
                group()
            }.gateway.create(create())
        }

    @Test fun `create preserves command key`() =
        runTest {
            fixture { req ->
                assertEquals(KEY, req.bodyJson()["requestId"]?.jsonPrimitive?.content)
                group()
            }.gateway.create(create())
        }

    @Test fun `create maps authoritative group`() =
        runTest {
            assertEquals(
                GroupRole.OWNER,
                fixture { group() }
                    .gateway
                    .create(create())
                    .success<Group>()
                    .role,
            )
        }

    @Test fun `read uses exact route`() =
        runTest {
            fixture { req ->
                assertEquals("/api/groups/$ID", req.url.encodedPath)
                group()
            }.gateway.read(GroupId(ID))
        }

    @Test fun `read maps unrated team members and accepts old group responses`() =
        runTest {
            suspend fun readCount(body: String) = fixture { group(body) }.gateway.read(GroupId(ID))
                .success<VersionedGroup>().group.unratedTeamMemberCount

            assertNull(readCount(completeJson()))
            for (count in listOf(0, 3)) {
                val json = completeJson().replace("\"version\":7", "\"version\":7,\"unratedTeamMemberCount\":$count")
                assertEquals(count, readCount(json))
            }
        }

    @Test fun `read preserves exact version token`() =
        runTest {
            assertEquals(
                "\"7\"",
                fixture { group() }
                    .gateway
                    .read(GroupId(ID))
                    .success<VersionedGroup>()
                    .versionToken.value,
            )
        }

    @Test fun `read stores weak proxy ETag as a strong version token`() =
        runTest {
            assertEquals(
                "\"7\"",
                fixture {
                    respond(
                        baseJson(),
                        HttpStatusCode.OK,
                        headersOf(
                            HttpHeaders.ContentType to listOf("application/json"),
                            HttpHeaders.ETag to listOf("W/\"7\""),
                        ),
                    )
                }.gateway.read(GroupId(ID)).success<VersionedGroup>().versionToken.value,
            )
        }

    @Test fun `settings update uses exact route`() =
        runTest {
            fixture { req ->
                assertEquals("/api/groups/$ID/settings", req.url.encodedPath)
                group()
            }.gateway.update(settings())
        }

    @Test fun `settings update sends mandatory version`() =
        runTest {
            fixture { req ->
                assertEquals("\"6\"", req.headers[HttpHeaders.IfMatch])
                group()
            }.gateway.update(settings())
        }

    @Test fun `settings update sends entry approval`() =
        runTest {
            fixture { req ->
                assertEquals(true, req.bodyJson()["entryRequiresApproval"]?.jsonPrimitive?.boolean)
                group()
            }.gateway.update(settings(entryRequiresApproval = true))
        }

    @Test fun `read maps entry approval`() =
        runTest {
            assertEquals(
                true,
                fixture { group(baseJson().replace("\"role\":\"OWNER\"", "\"role\":\"OWNER\",\"entryRequiresApproval\":true")) }
                    .gateway.read(GroupId(ID))
                    .success<VersionedGroup>()
                    .group
                    .entryRequiresApproval,
            )
        }

    @Test fun `profile create maps complete form`() =
        runTest {
            fixture { req ->
                assertEquals("COURT_VOLLEYBALL", req.bodyJson()["modality"]?.jsonPrimitive?.content)
                group()
            }.gateway.createProfile(profileCreate())
        }

    @Test fun `profile create includes timezone and key`() =
        runTest {
            fixture { req ->
                assertEquals(KEY, req.bodyJson()["requestId"]?.jsonPrimitive?.content)
                assertEquals("UTC", req.bodyJson()["timeZone"]?.jsonPrimitive?.content)
                group()
            }.gateway.createProfile(profileCreate())
        }

    @Test fun `profile update uses root route`() =
        runTest {
            fixture { req ->
                assertEquals("/api/groups/$ID", req.url.encodedPath)
                group()
            }.gateway.updateProfile(profileUpdate())
        }

    @Test fun `profile update sends exact token`() =
        runTest {
            fixture { req ->
                assertEquals("\"6\"", req.headers[HttpHeaders.IfMatch])
                group()
            }.gateway.updateProfile(profileUpdate())
        }

    @Test fun `profile update sends game config fields`() =
        runTest {
            val form = form().copy(
                defaultConfirmationLeadMinutes = 720,
                mensalistaPriority = false,
                promotionMode = PromotionMode.MANUAL,
            )
            fixture { req ->
                val body = req.bodyJson()
                assertEquals(720, body["defaultConfirmationLeadMinutes"]?.jsonPrimitive?.int)
                assertEquals(false, body["mensalistaPriority"]?.jsonPrimitive?.boolean)
                assertEquals("MANUAL", body["promotionMode"]?.jsonPrimitive?.content)
                assertEquals(null, body["autoConfirmEnabled"])
                group()
            }.gateway.updateProfile(UpdateGroupProfileCommand(GroupId(ID), GroupVersionToken("\"6\""), form))
        }

    @Test fun `profile update sends the monthly late join policy`() =
        runTest {
            fixture { req ->
                assertEquals("NEXT_MONTH", req.bodyJson()["monthlyLateJoinPolicy"]?.jsonPrimitive?.content)
                group()
            }.gateway.updateProfile(
                profileUpdate().copy(form = form().copy(monthlyLateJoinPolicy = MonthlyLateJoinPolicy.NEXT_MONTH)),
            )
        }

    @Test fun `profile update omits the monthly late join policy when the backend never sent it`() =
        runTest {
            fixture { req ->
                assertTrue("monthlyLateJoinPolicy" !in req.bodyJson())
                group()
            }.gateway.updateProfile(profileUpdate())
        }

    @Test fun `read maps the monthly late join policy from the finance defaults`() =
        runTest {
            val json = """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER","financeDefaults":{"monthlyFeeCents":5000,"monthlyDueDay":10,"monthlyLateJoinPolicy":"JOIN_DATE"}}"""
            val g = fixture { group(json) }.gateway.read(GroupId(ID)).success<VersionedGroup>().group
            assertEquals(MonthlyLateJoinPolicy.JOIN_DATE, g.financeDefaults?.monthlyLateJoinPolicy)
        }

    @Test fun `read leaves the policy null when the backend does not send it or sends an unknown one`() =
        runTest {
            val old = """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER","financeDefaults":{"monthlyFeeCents":5000,"monthlyDueDay":10}}"""
            val future = """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER","financeDefaults":{"monthlyFeeCents":5000,"monthlyLateJoinPolicy":"PRORATA"}}"""
            assertEquals(null, fixture { group(old) }.gateway.read(GroupId(ID)).success<VersionedGroup>().group.financeDefaults?.monthlyLateJoinPolicy)
            assertEquals(null, fixture { group(future) }.gateway.read(GroupId(ID)).success<VersionedGroup>().group.financeDefaults?.monthlyLateJoinPolicy)
        }

    @Test fun `profile update sends Sem diária without a fee and the advance payment flag - DEB-146 - DEB-150`() =
        runTest {
            fixture { req ->
                val body = req.bodyJson()
                assertEquals(true, body["defaultNoGameFee"]?.jsonPrimitive?.boolean)
                assertTrue("defaultGameFeeCents" !in body)
                assertEquals(true, body["advancePaymentRequired"]?.jsonPrimitive?.boolean)
                group()
            }.gateway.updateProfile(
                profileUpdate().copy(
                    form = form().copy(
                        defaultNoGameFee = true,
                        promotionMode = PromotionMode.MANUAL,
                        advancePaymentRequired = true,
                    ),
                ),
            )
        }

    @Test fun `profile create sends the fee with the Sem diária mark off - DEB-146`() =
        runTest {
            fixture { req ->
                val body = req.bodyJson()
                assertEquals(2000L, body["defaultGameFeeCents"]?.jsonPrimitive?.long)
                assertEquals(false, body["defaultNoGameFee"]?.jsonPrimitive?.boolean)
                group()
            }.gateway.createProfile(
                profileCreate().copy(form = form().copy(defaultGameFeeCents = 2000, defaultNoGameFee = false)),
            )
        }

    @Test fun `profile update omits the new fields when the form leaves them null`() =
        runTest {
            fixture { req ->
                val body = req.bodyJson()
                assertTrue("defaultNoGameFee" !in body)
                assertTrue("advancePaymentRequired" !in body)
                group()
            }.gateway.updateProfile(profileUpdate())
        }

    @Test fun `read maps the Sem diária mark - the undefined fee and the advance payment flag`() =
        runTest {
            val json = """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER","financeDefaults":{"defaultGameFeeCents":null,"defaultNoGameFee":false,"gameFeeUndefined":true},"gameConfig":{"promotionMode":"MANUAL","advancePaymentRequired":true}}"""
            val g = fixture { group(json) }.gateway.read(GroupId(ID)).success<VersionedGroup>().group
            assertEquals(true, g.financeDefaults?.gameFeeUndefined)
            assertEquals(false, g.financeDefaults?.defaultNoGameFee)
            assertEquals(true, g.gameConfig.advancePaymentRequired)
            val noFee = """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER","financeDefaults":{"defaultNoGameFee":true,"gameFeeUndefined":false}}"""
            assertEquals(true, fixture { group(noFee) }.gateway.read(GroupId(ID)).success<VersionedGroup>().group.financeDefaults?.defaultNoGameFee)
        }

    @Test fun `read from an old server keeps the new fields off`() =
        runTest {
            val old = """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER","financeDefaults":{"monthlyFeeCents":5000}}"""
            val g = fixture { group(old) }.gateway.read(GroupId(ID)).success<VersionedGroup>().group
            assertEquals(false, g.financeDefaults?.gameFeeUndefined)
            assertEquals(false, g.financeDefaults?.defaultNoGameFee)
            assertEquals(false, g.gameConfig.advancePaymentRequired)
        }

    @Test fun `profile update sends the WhatsApp list mode only when set`() =
        runTest {
            fixture { req ->
                assertEquals("ON_CHANGE", req.bodyJson()["attendanceUpdatesMode"]?.jsonPrimitive?.content)
                group()
            }.gateway.updateProfile(
                profileUpdate().copy(form = form().copy(attendanceUpdatesMode = AttendanceUpdatesMode.ON_CHANGE)),
            )
            fixture { req ->
                assertTrue("attendanceUpdatesMode" !in req.bodyJson())
                group()
            }.gateway.updateProfile(profileUpdate())
        }

    @Test fun `read maps the WhatsApp list mode and falls back to scheduled`() =
        runTest {
            fun read(config: String) = """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER","gameConfig":$config}"""
            suspend fun mode(config: String) =
                fixture { group(read(config)) }.gateway.read(GroupId(ID)).success<VersionedGroup>().group.gameConfig.attendanceUpdatesMode
            assertEquals(AttendanceUpdatesMode.ON_CHANGE, mode("""{"attendanceUpdatesMode":"ON_CHANGE"}"""))
            assertEquals(AttendanceUpdatesMode.SCHEDULED, mode("{}"))
            assertEquals(AttendanceUpdatesMode.SCHEDULED, mode("""{"attendanceUpdatesMode":"HOURLY"}"""))
        }

    @Test fun `profile update sends pix fields`() =
        runTest {
            fixture { req ->
                assertEquals("racha@saqz.test", req.bodyJson()["pixKey"]?.jsonPrimitive?.content)
                assertEquals("Caixa", req.bodyJson()["pixLabel"]?.jsonPrimitive?.content)
                group()
            }.gateway.updateProfile(
                profileUpdate().copy(form = form().copy(pixKey = "racha@saqz.test", pixLabel = "Caixa")),
            )
        }

    @Test fun `profile update keeps empty pix fields in the payload to clear them`() =
        runTest {
            fixture { req ->
                val body = req.bodyJson()
                assertTrue("pixKey" in body)
                assertTrue("pixLabel" in body)
                assertEquals("", body["pixKey"]?.jsonPrimitive?.content)
                assertEquals("", body["pixLabel"]?.jsonPrimitive?.content)
                group()
            }.gateway.updateProfile(
                profileUpdate().copy(form = form().copy(pixKey = "", pixLabel = "")),
            )
        }

    @Test fun `read maps game config defaults when absent`() =
        runTest {
            val g = fixture { group(baseJson()) }
                .gateway.read(GroupId(ID))
                .success<VersionedGroup>()
                .group
            assertEquals(true, g.gameConfig.mensalistaPriority)
            assertEquals(PromotionMode.FIFO, g.gameConfig.promotionMode)
        }

    @Test fun `read maps game config when present`() =
        runTest {
            val g = fixture {
                group(
                    baseJson().replace(
                        "}",
                        ",\"gameConfig\":{\"mensalistaPriority\":false,\"promotionMode\":\"MANUAL\",\"autoConfirmEnabled\":true}}",
                    ),
                )
            }
                .gateway.read(GroupId(ID))
                .success<VersionedGroup>()
                .group
            assertEquals(false, g.gameConfig.mensalistaPriority)
            assertEquals(PromotionMode.MANUAL, g.gameConfig.promotionMode)
        }

    @Test fun `complete response maps nested values`() =
        runTest {
            val g =
                fixture { group(completeJson()) }
                    .gateway
                    .read(GroupId(ID))
                    .success<VersionedGroup>()
                    .group
            assertEquals("Gym", g.profile?.defaultVenue?.name)
            assertEquals(2500, g.financeDefaults?.defaultGameFeeCents)
        }

    @Test fun `complete response maps pix fields`() =
        runTest {
            val g = fixture {
                group(completeJson().replace("\"defaultVenue\"", "\"pixKey\":\"racha@saqz.test\",\"pixLabel\":\"Caixa\",\"defaultVenue\""))
            }.gateway.read(GroupId(ID)).success<VersionedGroup>().group
            assertEquals("racha@saqz.test", g.profile?.pixKey)
            assertEquals("Caixa", g.profile?.pixLabel)
        }

    @Test fun `older response defaults profile status privacy and currency`() =
        runTest {
            val g =
                fixture { group() }
                    .gateway
                    .read(GroupId(ID))
                    .success<VersionedGroup>()
                    .group
            assertEquals(GroupProfileStatus.COMPLETE, g.profileStatus)
            assertEquals(GroupPrivacy.PRIVATE, g.privacy)
            assertEquals(GroupCurrency.BRL, g.currency)
        }

    @Test fun `missing required id maps invalid response`() =
        runTest {
            assertEquals(
                DataError.InvalidResponse,
                fixture {
                    group(baseJson().replace("\"id\":\"$ID\"", "\"id\":\"\""))
                }.gateway.read(GroupId(ID)).dataError(),
            )
        }

    @Test fun `missing version token maps invalid response`() =
        runTest {
            assertEquals(
                DataError.InvalidResponse,
                fixture {
                    respond(baseJson(), HttpStatusCode.OK, jsonHeaders())
                }.gateway.read(GroupId(ID)).dataError(),
            )
        }

    @Test fun `malformed venue maps invalid response`() =
        runTest {
            assertEquals(
                DataError.InvalidResponse,
                fixture {
                    group(completeJson().replace("\"name\":\"Gym\"", "\"name\":\"\""))
                }.gateway.read(GroupId(ID)).dataError(),
            )
        }

    @Test fun `validation preserves indexed field paths`() =
        runTest {
            val e =
                fixture {
                    problem(400, "VALIDATION_FAILED", "\"regularSlots[0].startTime\":[\"required\"]")
                }.gateway.createProfile(profileCreate()).failure()
            assertEquals(listOf("required"), assertIs<GroupProfileError.Validation>(e).details.fieldMessages["regularSlots[0].startTime"])
        }

    @Test fun `a default venue without address refused by the old backend keeps the field path for the form`() =
        runTest {
            // Backend v.0.0.17: `defaultVenue.address: is required` no POST e no PUT do grupo.
            val refusal = "\"defaultVenue.address\":[\"is required\"]"
            val created = fixture { problem(400, "VALIDATION_FAILED", refusal) }.gateway.createProfile(profileCreate()).failure()
            val updated = fixture { problem(400, "VALIDATION_FAILED", refusal) }.gateway.updateProfile(profileUpdate()).failure()

            listOf(created, updated).forEach { error ->
                assertEquals(
                    listOf("is required"),
                    assertIs<GroupProfileError.Validation>(error).details.fieldMessages["defaultVenue.address"],
                )
            }
        }

    @Test fun `subscription required maps to the typed plan error`() =
        runTest {
            assertEquals(
                DataError.SubscriptionRequired,
                fixture { problem(403, "SUBSCRIPTION_REQUIRED") }.gateway.read(GroupId(ID)).dataError(),
            )
        }

    @Test fun `forbidden maps shared forbidden`() =
        runTest {
            assertEquals(DataError.Forbidden, fixture { problem(403, "FORBIDDEN") }.gateway.read(GroupId(ID)).dataError())
        }

    @Test fun `not found maps shared not found`() =
        runTest {
            assertEquals(DataError.NotFound, fixture { problem(404, "NOT_FOUND") }.gateway.read(GroupId(ID)).dataError())
        }

    @Test fun `conflict maps feature conflict`() =
        runTest {
            assertIs<GroupProfileError.Conflict>(
                fixture { problem(409, "VERSION_CONFLICT") }.gateway.updateProfile(profileUpdate()).failure(),
            )
        }

    @Test fun `timeout maps typed timeout`() =
        runTest {
            assertEquals(
                DataError.Timeout,
                fixture(
                    MockEngine {
                        throw io.ktor.client.plugins
                            .HttpRequestTimeoutException(it)
                    },
                ).gateway.read(GroupId(ID)).dataError(),
            )
        }

    @Test fun `connectivity maps typed connectivity`() =
        runTest {
            assertEquals(
                DataError.Connectivity,
                fixture(MockEngine { throw UnresolvedAddressException() }).gateway.read(GroupId(ID)).dataError(),
            )
        }

    @Test fun `unknown maps credential safe unknown`() =
        runTest {
            val e = fixture(MockEngine { throw IllegalStateException("secret") }).gateway.read(GroupId(ID))
            assertEquals(DataError.Unknown, e.dataError())
            assertFalse(e.toString().contains("secret"))
        }

    @Test fun `read retries server failure and exhausts four calls`() =
        runTest {
            var calls = 0
            val f =
                fixture {
                    calls++
                    problem(503, "TEMP")
                }
            assertEquals(DataError.Server, f.gateway.read(GroupId(ID)).dataError())
            assertEquals(4, calls)
            assertEquals(listOf(500L, 1000L, 2000L), f.delays)
        }

    @Test fun `idempotent create retries and keeps body`() =
        runTest {
            val bodies = mutableListOf<String>()
            val f =
                fixture { req ->
                    bodies +=
                        req.bodyText()
                    ; if (bodies.size ==
                        1
                    ) {
                        problem(503, "TEMP")
                    } else {
                        group(status = HttpStatusCode.Created)
                    }
                }
            ; assertIs<SaqzResult.Success<Group>>(f.gateway.create(create()))
            assertEquals(bodies.first(), bodies.last())
        }

    @Test fun `unsafe update never retries`() =
        runTest {
            var calls = 0
            val f =
                fixture {
                    calls++
                    problem(503, "TEMP")
                }
            f.gateway.updateProfile(profileUpdate())
            assertEquals(1, calls)
            assertTrue(f.delays.isEmpty())
        }

    @Test fun `cancellation propagates`() =
        runTest {
            assertFailsWith<CancellationException> {
                fixture(
                    MockEngine { throw CancellationException("cancel") },
                ).gateway.read(GroupId(ID))
            }
        }

    @Test fun `delete uses exact route and maps no content to success`() =
        runTest {
            val result = fixture { req ->
                assertEquals(HttpMethod.Delete, req.method)
                assertEquals("/api/groups/$ID", req.url.encodedPath)
                respond("", HttpStatusCode.NoContent)
            }.gateway.delete(GroupId(ID))

            assertIs<SaqzResult.Success<Unit>>(result)
        }

    @Test fun `delete maps forbidden and not found to typed group errors`() =
        runTest {
            assertEquals(
                DataError.Forbidden,
                fixture { problem(403, "FORBIDDEN") }.gateway.delete(GroupId(ID)).dataError(),
            )
            assertEquals(
                DataError.NotFound,
                fixture { problem(404, "NOT_FOUND") }.gateway.delete(GroupId(ID)).dataError(),
            )
        }

    private fun fixture(response: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        fixture(MockEngine { response(it) })

    private fun fixture(engine: MockEngine): Fixture {
        val delays = mutableListOf<Long>()
        val net = NetworkClient(engine, NetworkConfig(NetworkEnvironment.Test, "https://api.test/"))
        val auth =
            AuthenticatedNetworkClient(
                net,
                Tokens(),
                object : SessionInvalidator {
                    override fun invalidate() = Unit
                },
            )
        return Fixture(
            KtorGroupGateway(auth, retryDelay = {
                delays +=
                    it
            }),
            delays,
        )
    }

    private fun MockRequestHandleScope.group(
        body: String = baseJson(),
        status: HttpStatusCode = HttpStatusCode.OK,
    ) = respond(
        body,
        status,
        headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.ETag to listOf("\"7\"")),
    )

    private fun MockRequestHandleScope.problem(
        status: Int,
        code: String,
        fields: String? = null,
    ) = respond(
        """{"status":$status,"code":"$code","correlationId":"private"${fields?.let{",\"fieldErrors\":{$it}"}.orEmpty()}}""",
        HttpStatusCode.fromValue(status),
        jsonHeaders(),
    )

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, "application/json")

    private fun HttpRequestData.bodyText(): String = (body as TextContent).text

    private fun HttpRequestData.bodyJson() = Json.parseToJsonElement(bodyText()).jsonObject

    private fun create() = CreateGroupCommand(KEY, "Group", GroupTimeZone("UTC"))

    private fun settings(entryRequiresApproval: Boolean = false) = UpdateGroupSettingsCommand(
        GroupId(ID),
        GroupVersionToken("\"6\""),
        "New",
        GroupTimeZone("UTC"),
        entryRequiresApproval,
    )

    private fun form() = GroupSetupForm("Group", GroupModality.COURT_VOLLEYBALL, GroupComposition.MIXED, defaultCapacity = 12)

    private fun profileCreate() = CreateGroupProfileCommand(KEY, GroupTimeZone("UTC"), form())

    private fun profileUpdate() = UpdateGroupProfileCommand(GroupId(ID), GroupVersionToken("\"6\""), form())

    private inline fun <reified T> SaqzResult<*, GroupProfileError>.success(): T = assertIs<SaqzResult.Success<T>>(this).value

    private fun SaqzResult<*, GroupProfileError>.failure() = assertIs<SaqzResult.Failure<GroupProfileError>>(this).error

    private fun SaqzResult<*, GroupProfileError>.dataError() = assertIs<GroupProfileError.DataFailure>(failure()).error

    private class Tokens : IdTokenProvider {
        override fun token(
            forceRefresh: Boolean,
            completion: (TokenResult) -> Unit,
        ) = completion(TokenResult.Available("token"))
    }

    private data class Fixture(
        val gateway: KtorGroupGateway,
        val delays: MutableList<Long>,
    )

    companion object {
        const val ID = "group-1"
        const val KEY = "command-1"

        fun baseJson() = """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER"}"""

        fun completeJson() =
            """{"id":"$ID","name":"Group","timeZone":"UTC","version":7,"role":"OWNER","profile":{"modality":"COURT_VOLLEYBALL","composition":"MIXED","defaultVenue":{"id":"v","name":"Gym","address":"Street"},"regularSlots":[{"weekday":"MONDAY","startTime":"19:00","durationMinutes":90}]},"financeDefaults":{"defaultGameFeeCents":2500}}"""
    }
}
