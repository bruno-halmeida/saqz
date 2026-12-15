package br.com.saqz.bootstrap

import br.com.saqz.identity.application.TokenVerification
import br.com.saqz.identity.application.VerifyRequestIdentity
import br.com.saqz.access.application.session.AppOnboardingIdentitySessions
import br.com.saqz.postgrestesting.TestPostgres
import br.com.saqz.sharedkernel.RequestIdentity
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import tools.jackson.databind.ObjectMapper
import java.net.URI
import java.net.URLDecoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(OrganizerTrialEndpointIntegrationTest.Fixture::class)
@ActiveProfiles("test")
class OrganizerTrialEndpointIntegrationTest {
    @LocalServerPort private var port: Int = 0
    @Autowired private lateinit var ds: DataSource
    @Autowired private lateinit var mapper: ObjectMapper
    @Autowired private lateinit var clock: TrialClock
    @Autowired private lateinit var communication: br.com.saqz.groups.application.communication.GroupCommunicationService
    @Autowired private lateinit var stalledRequests: br.com.saqz.groups.application.communication.RemindStalledEntryRequests
    @Autowired private lateinit var settleWaitlist: br.com.saqz.groups.application.attendance.SettleWaitlistAtDeadline
    @Autowired private lateinit var monthlySchedule: br.com.saqz.groups.application.finance.charge.MonthlyChargeSchedule
    private val now = Instant.parse("2026-09-12T12:00:00Z")
    private lateinit var token: String
    private val client = HttpClient.newHttpClient()

    @BeforeEach
    fun reset() { token = UUID.randomUUID().toString(); clock.now = now }

    @Test
    fun `available lookup is free and returns exact offer and configured app link`() {
        val response = request("GET", "/subscriptions/trial")
        assertEquals(200, response.statusCode())
        val body = mapper.readTree(response.body())
        assertEquals("AVAILABLE", body["status"].stringValue())
        assertTrue(body["startedAt"].isNull)
        assertTrue(body["endsAt"].isNull)
        assertEquals(now.toString(), body["serverTime"].stringValue())
        assertTrue(body["canCreateGroup"].booleanValue())
        assertFalse(body["readOnly"].booleanValue())
        assertEquals(3, body["maxGroups"].intValue())
        assertTrue(body["maxAthletes"].isNull)
        assertEquals("https://join.test/", body["appUrl"].stringValue())
        assertEquals(404, request("GET", "/subscriptions/me").statusCode())
        assertEquals(0, jdbc().sql("SELECT count(*)::int FROM organizer_trials t JOIN access_users u ON t.owner_user_id=u.id WHERE u.firebase_subject=:token").param("token", token).query(Int::class.java).single())
    }

    @Test
    fun `my subscription reports the billing type of an asaas subscription as payment method`() {
        assertEquals(200, request("PUT", "/api/session").statusCode())
        val owner = jdbc().sql("SELECT id FROM access_users WHERE firebase_subject=:token").param("token", token)
            .query(UUID::class.java).single()
        jdbc().sql("""INSERT INTO subscriptions (owner_user_id,plan,cycle,status,billing_type,asaas_customer_id,asaas_subscription_id,current_period_end,first_confirmed_at,created_at,updated_at)
            VALUES (:owner,'TITULAR','MONTHLY','ACTIVE','CREDIT_CARD','customer',:subscription,now()+interval '30 days',now(),now(),now())""")
            .param("owner", owner).param("subscription", UUID.randomUUID().toString()).update()

        val me = request("GET", "/subscriptions/me")

        assertEquals(200, me.statusCode(), me.body())
        assertEquals("CREDIT_CARD", mapper.readTree(me.body())["paymentMethod"].stringValue())
    }

    @Test
    fun `organizador trial shares one deadline across three groups and blocks the fourth`() {
        val first = createGroup()
        val original = mapper.readTree(request("GET", "/subscriptions/trial").body())
        clock.now = now.plus(Duration.ofDays(2))
        val second = createGroup()
        val third = createGroup()
        val full = mapper.readTree(request("GET", "/subscriptions/trial").body())
        assertFalse(full["canCreateGroup"].booleanValue())
        assertEquals(original["endsAt"], full["endsAt"])
        assertEquals(19, full["daysLeft"].intValue())
        assertEquals(0, full["usage"]["games"].intValue())
        assertEquals(0, full["usage"]["confirmedAthletes"].intValue())
        assertEquals(0, full["usage"]["cashCents"].longValue())
        assertFalse(full["countdownSeenToday"].booleanValue())
        assertEquals(204, request("POST", "/subscriptions/trial/countdown-prompt").statusCode())
        assertTrue(mapper.readTree(request("GET", "/subscriptions/trial").body())["countdownSeenToday"].booleanValue())
        clock.now = clock.now.plus(Duration.ofDays(1))
        assertFalse(mapper.readTree(request("GET", "/subscriptions/trial").body())["countdownSeenToday"].booleanValue())
        clock.now = clock.now.minus(Duration.ofDays(1))
        val fourth = request("POST", "/api/groups", """{"requestId":"${UUID.randomUUID()}","name":"Fourth", "modality":"COURT_VOLLEYBALL","composition":"MIXED","timeZone":"UTC"}""")
        assertEquals(403, fourth.statusCode(), fourth.body())
        for (group in listOf(first, second, third)) {
            val active = mapper.readTree(request("GET", "/api/groups/$group/trial").body())
            assertEquals(original["endsAt"], active["endsAt"])
            assertTrue(active["maxAthletes"].isNull)
        }
        clock.now = now.plus(Duration.ofDays(21))
        for (group in listOf(first, second, third)) {
            val expired = mapper.readTree(request("GET", "/api/groups/$group/trial").body())
            assertTrue(expired["readOnly"].booleanValue())
            assertEquals(403, request("POST", "/api/groups/$group/games", "{}").statusCode())
        }
    }

    @Test
    fun `authenticated first access issues opaque onboarding public URL without starting trial`() {
        assertEquals(200, request("PUT", "/api/session").statusCode())

        val response = request("POST", "/api/session/app-link")
        val body = mapper.readTree(response.body())
        val url = body["url"].stringValue()

        assertEquals(200, response.statusCode(), response.body())
        assertTrue(url.startsWith("https://join.test/"))
        assertTrue(url.contains("saqz_onboarding="))
        assertFalse(url.contains("%24"))
        assertFalse(response.body().contains("customToken"))
        assertFalse(response.body().contains("firebaseSubject"))
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElse(""), response.headers().toString())
        assertEquals(1, jdbc().sql("SELECT count(*)::int FROM app_onboarding_login_tokens").query(Int::class.java).single())
        assertEquals(
            0,
            jdbc().sql("SELECT count(*)::int FROM organizer_trials t JOIN access_users u ON t.owner_user_id=u.id WHERE u.firebase_subject=:token")
                .param("token", token)
                .query(Int::class.java)
                .single(),
        )
    }

    @Test
    fun `anonymous redeem returns custom token in body once and never accepts replay`() {
        clock.now = Instant.now()
        assertEquals(200, request("PUT", "/api/session").statusCode())
        val issue = mapper.readTree(request("POST", "/api/session/app-link").body())
        val code = URI(issue["url"].stringValue()).rawQuery.orEmpty()
            .split('&')
            .first { it.startsWith("saqz_onboarding=") }
            .substringAfter('=')
            .let { URLDecoder.decode(it, Charsets.UTF_8) }
        assertEquals(43, code.length)

        val first = request("POST", "/api/session/app-link/redeem", "{\"code\":\"$code\"}", actor = null)
        val second = request("POST", "/api/session/app-link/redeem", "{\"code\":\"$code\"}", actor = null)
        val body = mapper.readTree(first.body())

        assertEquals(200, first.statusCode())
        assertEquals("custom-token-$token", body["customToken"].stringValue())
        assertEquals("Trial User", body["displayName"].stringValue())
        assertFalse(body["ownerUserId"].isNull)
        assertFalse(first.body().contains(code))
        assertEquals("no-store", first.headers().firstValue("Cache-Control").orElse(""))
        assertEquals(400, second.statusCode())
        assertEquals("APP_ONBOARDING_CODE_INVALID", mapper.readTree(second.body())["code"].stringValue())
        assertEquals("no-store, max-age=0", second.headers().firstValue("Cache-Control").orElse(""))
    }

    @Test
    fun `redeem rejects missing null and malformed code bodies with documented safe error`() {
        listOf(null, "{}", "{\"code\":null}", "{\"code\":1}", "{\"code\":").forEach { body ->
            val response = request("POST", "/api/session/app-link/redeem", body, actor = null)
            assertEquals(400, response.statusCode(), "unexpected status for body=$body")
            assertEquals("APP_ONBOARDING_CODE_INVALID", mapper.readTree(response.body())["code"].stringValue())
            assertEquals("no-store, max-age=0", response.headers().firstValue("Cache-Control").orElse(""))
        }
    }

    @Test
    fun `only exact redeem path is anonymous while issue and onboarding remain authenticated`() {
        val exact = request("POST", "/api/session/app-link/redeem", "{}", actor = null)
        assertEquals(400, exact.statusCode())
        assertEquals("APP_ONBOARDING_CODE_INVALID", mapper.readTree(exact.body())["code"].stringValue())
        assertEquals(401, request("POST", "/api/session/app-link/redeem/nested", "{}", actor = null).statusCode())
        assertEquals(401, request("POST", "/api/session/app-link", actor = null).statusCode())
        assertEquals(401, request("GET", "/api/session/onboarding", actor = null).statusCode())
        assertEquals(401, request("PUT", "/api/session/onboarding", actor = null).statusCode())
    }

    @Test
    fun `onboarding completion is idempotent per account and does not start trial`() {
        assertEquals(200, request("PUT", "/api/session").statusCode())

        val initial = request("GET", "/api/session/onboarding")
        val completed = request("PUT", "/api/session/onboarding")
        val repeated = request("PUT", "/api/session/onboarding")

        assertEquals(200, initial.statusCode())
        assertEquals(false, mapper.readTree(initial.body())["onboardingCompleted"].booleanValue())
        assertEquals(true, mapper.readTree(completed.body())["onboardingCompleted"].booleanValue())
        assertEquals(true, mapper.readTree(repeated.body())["onboardingCompleted"].booleanValue())
        assertEquals(
            0,
            jdbc().sql("SELECT count(*)::int FROM organizer_trials t JOIN access_users u ON t.owner_user_id=u.id WHERE u.firebase_subject=:token")
                .param("token", token)
                .query(Int::class.java)
                .single(),
        )
    }

    @Test
    fun `group access exposes owner trial to members but never outsiders or anonymous`() {
        val group = createGroup()
        val body = mapper.readTree(request("GET", "/api/groups/$group/trial").body())
        assertEquals("ACTIVE", body["status"].stringValue())
        assertEquals(now.toString(), body["startedAt"].stringValue())
        assertEquals(now.plus(Duration.ofDays(21)).toString(), body["endsAt"].stringValue())
        assertTrue(body["isOwner"].booleanValue())
        assertTrue(body["canCreateGroup"].booleanValue())
        val member = UUID.randomUUID().toString()
        request("GET", "/subscriptions/trial", actor = member)
        jdbc().sql("INSERT INTO group_memberships (group_id,user_id,role,created_at,updated_at) SELECT :group,id,'ATHLETE',now(),now() FROM access_users WHERE firebase_subject=:subject")
            .param("group", group).param("subject", member).update()
        val athlete = mapper.readTree(request("GET", "/api/groups/$group/trial", actor = member).body())
        assertEquals("ACTIVE", athlete["status"].stringValue())
        assertFalse(athlete["isOwner"].booleanValue())
        assertFalse(athlete["canCreateGroup"].booleanValue())
        assertEquals(body["endsAt"], athlete["endsAt"])
        val outsider = request("GET", "/api/groups/$group/trial", actor = UUID.randomUUID().toString())
        assertEquals(404, outsider.statusCode())
        assertFalse(outsider.body().contains("endsAt"))
        assertEquals(401, request("GET", "/api/groups/$group/trial", actor = null).statusCode())
        assertEquals(401, request("GET", "/subscriptions/trial", actor = null).statusCode())
        assertEquals(404, request("GET", "/api/groups/${UUID.randomUUID()}/trial").statusCode())
    }

    @Test
    fun `exact expiry is read only while paid subscription removes trial restrictions`() {
        val group = createGroup()
        clock.now = now.plus(Duration.ofDays(21))
        val expired = mapper.readTree(request("GET", "/api/groups/$group/trial").body())
        assertEquals("EXPIRED", expired["status"].stringValue())
        assertTrue(expired["readOnly"].booleanValue())
        assertFalse(expired["canCreateGroup"].booleanValue())
        jdbc().sql("""INSERT INTO subscriptions (owner_user_id,plan,cycle,status,asaas_customer_id,asaas_subscription_id,current_period_end,first_confirmed_at,created_at,updated_at)
            SELECT id,'ORGANIZADOR','MONTHLY','ACTIVE','customer',:sub,now()+interval '30 days',now(),now(),now() FROM access_users WHERE firebase_subject=:subject""")
            .param("sub", UUID.randomUUID().toString()).param("subject", token).update()
        val subscribed = mapper.readTree(request("GET", "/api/groups/$group/trial").body())
        assertEquals("SUBSCRIBED", subscribed["status"].stringValue())
        assertFalse(subscribed["readOnly"].booleanValue())
        assertTrue(subscribed["canCreateGroup"].booleanValue())
    }

    private fun createGroup(): UUID {
        val response = request("POST", "/api/groups", """{"requestId":"${UUID.randomUUID()}","name":"Trial Group","modality":"COURT_VOLLEYBALL","composition":"MIXED","timeZone":"America/Sao_Paulo"}""")
        assertEquals(201, response.statusCode(), response.body())
        return UUID.fromString(mapper.readTree(response.body())["id"].stringValue())
    }

    @Test
    fun `expired trial blocks every group mutation category and preserves readable history`() {
        val group = createGroup()
        val id = UUID.randomUUID()
        clock.now = now.plus(Duration.ofDays(21))
        val base = "/api/groups/$group"
        val mutations = listOf(
            "PUT" to base, "DELETE" to base, "PUT" to "$base/settings",
            "DELETE" to "$base/photo", "POST" to "$base/invite", "DELETE" to "$base/invite",
            "PUT" to "$base/memberships/$id/role", "PATCH" to "$base/athletes/me",
            "PATCH" to "$base/athletes/$id", "DELETE" to "$base/athletes/$id",
            "PUT" to "$base/athletes/me/auto-confirmation",
            "POST" to "$base/entry-requests/$id/approve", "DELETE" to "$base/entry-requests/$id",
            "POST" to "$base/games", "PUT" to "$base/games/$id",
            "POST" to "$base/games/$id/publish", "POST" to "$base/games/$id/cancel", "POST" to "$base/games/$id/complete",
            "PUT" to "$base/games/$id/attendance", "POST" to "$base/games/$id/attendance/override",
            "POST" to "$base/games/$id/attendance/promote", "PUT" to "$base/games/$id/capacity",
            "POST" to "$base/games/$id/notify-pending",
            "POST" to "$base/game-series", "POST" to "$base/game-series/$id/boundaries",
            "POST" to "$base/charges/monthly", "POST" to "$base/charges/$id/status",
            "POST" to "$base/expenses", "PUT" to "$base/expenses/$id", "POST" to "$base/expenses/$id/void",
            "POST" to "$base/messages",
        )
        for ((method, path) in mutations) {
            val result = request(method, path, "{}")
            assertEquals(403, result.statusCode(), "$method $path: ${result.body()}")
            assertEquals("SUBSCRIPTION_REQUIRED", mapper.readTree(result.body())["code"].stringValue())
        }
        for (path in listOf(base, "$base/games", "$base/expenses", "$base/memberships", "$base/trial")) {
            assertEquals(200, request("GET", path).statusCode(), path)
        }
        assertEquals(1L, jdbc().sql("SELECT version FROM access_groups WHERE id=:group").param("group", group).query(Long::class.java).single())
        assertEquals(0, jdbc().sql("SELECT count(*)::int FROM games WHERE group_id=:group").param("group", group).query(Int::class.java).single())
    }

    @Test
    fun `expired trial group gets no automatic reminder or open game notice while a subscribed owner does`() {
        val group = createGroup()
        val game = UUID.randomUUID()
        jdbc().sql("""
            INSERT INTO games(id, group_id, title, local_date, local_time, zone_id, starts_at, duration_minutes,
                confirmation_deadline, venue_name, venue_address, capacity, status, published_at, created_at, updated_at)
            VALUES (:id, :g, 'Vôlei', current_date + 2, '19:00', 'America/Sao_Paulo',
                now() + interval '2 days', 90, now() + interval '1 day', 'Arena', 'Rua 100', 12, 'PUBLISHED', now(), now(), now())
        """).param("id", game).param("g", group).update()
        clock.now = now.plus(Duration.ofDays(21))
        assertTrue(mapper.readTree(request("GET", "/api/groups/$group/trial").body())["readOnly"].booleanValue())

        // O banco é compartilhado com os outros testes da classe: confere só as mensagens deste grupo.
        communication.remindAutomatically()
        communication.announceOpenGames()
        assertFalse(communication.announceOpenGame(group, game))
        assertEquals(0, jdbc().sql("SELECT count(*)::int FROM group_messages WHERE group_id=:g AND channel IN ('REMINDER','GAME_OPEN')")
            .param("g", group).query(Int::class.java).single())

        jdbc().sql("""INSERT INTO subscriptions (owner_user_id,plan,cycle,status,asaas_customer_id,asaas_subscription_id,current_period_end,first_confirmed_at,created_at,updated_at)
            SELECT id,'ORGANIZADOR','MONTHLY','ACTIVE','customer',:sub,now()+interval '30 days',now(),now(),now() FROM access_users WHERE firebase_subject=:subject""")
            .param("sub", UUID.randomUUID().toString()).param("subject", token).update()

        communication.remindAutomatically()
        communication.announceOpenGames()
        assertEquals(listOf("GAME_OPEN", "REMINDER"), jdbc().sql("SELECT channel::text FROM group_messages WHERE group_id=:g AND channel IN ('REMINDER','GAME_OPEN') ORDER BY 1")
            .param("g", group).query(String::class.java).list())
    }

    @Test
    fun `expired trial group gets no stalled entry request reminder and no manual choice deadline notice`() {
        val group = createGroup()
        val guest = UUID.randomUUID()
        jdbc().sql("""INSERT INTO access_users(id, firebase_subject, email_verified, display_name, phone, created_at, updated_at)
            VALUES (:id, :id::text, true, 'Rafa', '+5511999999999', now(), now())""").param("id", guest).update()
        jdbc().sql("INSERT INTO group_entry_requests(group_id, user_id, requested_at) VALUES (:g, :u, now() - interval '3 days')")
            .param("g", group).param("u", guest).update()
        jdbc().sql("UPDATE access_groups SET promotion_mode = 'MANUAL' WHERE id = :g").param("g", group).update()
        val game = UUID.randomUUID()
        jdbc().sql("""
            INSERT INTO games(id, group_id, title, local_date, local_time, zone_id, starts_at, duration_minutes,
                confirmation_deadline, venue_name, venue_address, capacity, status, published_at, created_at, updated_at)
            VALUES (:id, :g, 'Vôlei', current_date + 1, '19:00', 'America/Sao_Paulo',
                now() + interval '1 day', 90, now() - interval '1 hour', 'Arena', 'Rua 100', 12, 'PUBLISHED', now() - interval '2 days', now(), now())
        """).param("id", game).param("g", group).update()
        jdbc().sql("""INSERT INTO game_attendance(game_id, group_id, member_user_id, status, waitlist_sequence, responded_at, updated_at, version, member_display_name)
            VALUES (:game, :g, :u, CAST('WAITLISTED' AS attendance_status), 1, now(), now(), 1, 'Rafa')""").param("game", game).param("g", group).param("u", guest).update()
        clock.now = now.plus(Duration.ofDays(21))
        assertTrue(mapper.readTree(request("GET", "/api/groups/$group/trial").body())["readOnly"].booleanValue())

        // O banco é compartilhado com os outros testes da classe: confere só as mensagens deste grupo.
        stalledRequests.run()
        settleWaitlist.run()
        assertEquals(0, jdbc().sql("SELECT count(*)::int FROM group_messages WHERE group_id=:g AND channel IN ('ENTRY_REQUEST','WAITLIST_DEADLINE')")
            .param("g", group).query(Int::class.java).single())

        jdbc().sql("""INSERT INTO subscriptions (owner_user_id,plan,cycle,status,asaas_customer_id,asaas_subscription_id,current_period_end,first_confirmed_at,created_at,updated_at)
            SELECT id,'ORGANIZADOR','MONTHLY','ACTIVE','customer',:sub,now()+interval '30 days',now(),now(),now() FROM access_users WHERE firebase_subject=:subject""")
            .param("sub", UUID.randomUUID().toString()).param("subject", token).update()

        stalledRequests.run()
        settleWaitlist.run()
        assertEquals(listOf("ENTRY_REQUEST", "WAITLIST_DEADLINE"), jdbc().sql("SELECT channel::text FROM group_messages WHERE group_id=:g AND channel IN ('ENTRY_REQUEST','WAITLIST_DEADLINE') ORDER BY 1")
            .param("g", group).query(String::class.java).list())
    }

    @Test
    fun `athlete can leave an expired group without reopening management`() {
        val group = createGroup()
        val member = UUID.randomUUID().toString()
        request("GET", "/subscriptions/trial", actor = member)
        jdbc().sql("INSERT INTO group_memberships (group_id,user_id,role,created_at,updated_at) SELECT :group,id,'ATHLETE',now(),now() FROM access_users WHERE firebase_subject=:subject")
            .param("group", group).param("subject", member).update()
        clock.now = now.plus(Duration.ofDays(21))
        assertEquals(204, request("DELETE", "/api/groups/$group/memberships/me", actor = member).statusCode())
        assertEquals(0, jdbc().sql("SELECT count(*)::int FROM group_memberships m JOIN access_users u ON m.user_id=u.id WHERE group_id=:group AND firebase_subject=:subject")
            .param("group", group).param("subject", member).query(Int::class.java).single())
        assertEquals("EXPIRED", mapper.readTree(request("GET", "/api/groups/$group/trial").body())["status"].stringValue())
    }

    @Test
    fun `active trial lets the owner promote and demote an administrator`() {
        val group = createGroup()
        val member = UUID.randomUUID().toString()
        request("GET", "/subscriptions/trial", actor = member)
        jdbc().sql("INSERT INTO group_memberships (group_id,user_id,role,created_at,updated_at) SELECT :group,id,'ATHLETE',now(),now() FROM access_users WHERE firebase_subject=:subject")
            .param("group", group).param("subject", member).update()
        val user = jdbc().sql("SELECT id FROM access_users WHERE firebase_subject=:subject").param("subject", member).query(UUID::class.java).single()
        fun role() = jdbc().sql("SELECT role::text FROM group_memberships WHERE group_id=:group AND user_id=:user")
            .param("group", group).param("user", user).query(String::class.java).single()

        assertEquals(200, request("PUT", "/api/groups/$group/memberships/$user/role", """{"role":"ADMIN"}""").statusCode())
        assertEquals("ADMIN", role())
        assertEquals(200, request("PUT", "/api/groups/$group/memberships/$user/role", """{"role":"ATHLETE"}""").statusCode())
        assertEquals("ATHLETE", role())
    }

    @Test
    fun `paused plan still accepts the not going answer but refuses going`() {
        val group = createGroup()
        val game = UUID.randomUUID()
        clock.now = now.plus(Duration.ofDays(21))
        val going = request("PUT", "/api/groups/$group/games/$game/attendance", """{"intent":"CONFIRM","requestId":"${UUID.randomUUID()}"}""")
        assertEquals(403, going.statusCode())
        assertEquals("SUBSCRIPTION_REQUIRED", mapper.readTree(going.body())["code"].stringValue())
        val notGoing = request("PUT", "/api/groups/$group/games/$game/attendance", """{"intent":"DECLINE","requestId":"${UUID.randomUUID()}"}""")
        assertEquals(404, notGoing.statusCode(), notGoing.body())
    }

    private fun jdbc() = JdbcClient.create(ds)

    @Test
    fun `replacing a deleted trial group uses remaining time instead of a new twenty one days`() {
        val group = createGroup()
        val original = mapper.readTree(request("GET", "/subscriptions/trial").body())
        clock.now = now.plus(Duration.ofDays(2))
        assertEquals(204, request("DELETE", "/api/groups/$group").statusCode())
        val replacement = createGroup()
        assertFalse(group == replacement)
        val current = mapper.readTree(request("GET", "/api/groups/$replacement/trial").body())
        assertEquals(original["startedAt"], current["startedAt"])
        assertEquals(original["endsAt"], current["endsAt"])
        assertEquals("ACTIVE", current["status"].stringValue())
        assertEquals(1, jdbc().sql("SELECT count(*)::int FROM organizer_trials t JOIN access_users u ON t.owner_user_id=u.id WHERE firebase_subject=:subject")
            .param("subject", token).query(Int::class.java).single())
    }

    /** Jogo de [date] (UTC, 12h) criado e publicado pela API dentro do teste e movido por SQL para depois dele, como um jogo legado. */
    private fun publishedGameBeyondTrial(group: UUID, game: UUID, date: LocalDate) {
        val inside = createGameBody(game, "2026-09-20", "12:00:00")
        assertEquals(201, request("POST", "/api/groups/$group/games", inside).statusCode())
        assertEquals(200, request("POST", "/api/groups/$group/games/$game/publish", ifMatch = "\"1\"").statusCode())
        jdbc().sql("UPDATE games SET local_date=:date, starts_at=:start, confirmation_deadline=:deadline WHERE id=:game")
            .param("date", date).param("start", java.sql.Timestamp.from(Instant.parse("${date}T12:00:00Z")))
            .param("deadline", java.sql.Timestamp.from(Instant.parse("${date}T11:00:00Z"))).param("game", game).update()
    }

    @Test
    fun `only the second completed automatic list permits a single offer across devices`() {
        val group = createGroup()
        fun info() = mapper.readTree(request("GET", "/subscriptions/trial").body())
        fun claim() = request("POST", "/subscriptions/trial/offer").statusCode()
        assertEquals("2026-10-04", info()["firstDue"].stringValue())
        assertEquals(409, claim())
        for (index in 1..2) {
            val game = UUID.randomUUID()
            val day = LocalDate.of(2026, 9, 12).plusWeeks(index.toLong())
            val body = createGameBody(game, day.toString(), "15:00:00")
            assertEquals(201, request("POST", "/api/groups/$group/games", body).statusCode())
            assertEquals(200, request("POST", "/api/groups/$group/games/$game/publish", ifMatch = "\"1\"").statusCode())
            val message = UUID.randomUUID()
            jdbc().sql("""INSERT INTO group_messages(id,group_id,author_id,author_name,channel,body,request_id,game_id,reminder_origin)
                SELECT :id,id,owner_user_id,'Ana','REMINDER','Lista',:id,:game,'SCHEDULED' FROM access_groups WHERE id=:g""")
                .param("id", message).param("g", group).param("game", game).update()
            jdbc().sql("""INSERT INTO notification_whatsapp_group_queue(message_id,status,completed_at)
                VALUES(:id,'ACCEPTED',:sent)""").param("id", message).param("sent", java.sql.Timestamp.from(clock.now)).update()
            assertEquals(409, claim())
            clock.now = now.plus(Duration.ofDays(7L * index + 1))
            jdbc().sql("UPDATE games SET status='COMPLETED' WHERE id=:id").param("id", game).update()
            assertEquals(index, info()["usage"]["automaticGames"].intValue())
        }
        assertTrue(info()["offerAvailable"].booleanValue())
        assertEquals(204, claim())
        assertEquals(409, claim())
        clock.now = clock.now.plus(Duration.ofDays(1))
        assertFalse(info()["offerAvailable"].booleanValue())
    }

    private fun createGameBody(game: UUID, date: String, time: String, zone: String = "UTC", startsAt: String = "${date}T${time}Z") = """{
        "requestId":"$game","title":"Jogo","venue":{"name":"Arena Central","address":"Rua Central 100"},
        "localDate":"$date","localTime":"$time","zoneId":"$zone","startsAt":"$startsAt",
        "durationMinutes":90,"capacity":25,"confirmationDeadline":"$startsAt"}"""

    @Test
    fun `legacy game beyond the trial freezes attendance at expiry and resumes only after paid confirmation`() {
        val group = createGroup()
        val game = UUID.randomUUID()
        // Attendance uses the system clock, while trial expiration uses the fixture clock.
        val gameDate = maxOf(LocalDate.now(ZoneOffset.UTC), now.atZone(ZoneOffset.UTC).toLocalDate()).plusDays(15)
        publishedGameBeyondTrial(group, game, gameDate)
        assertEquals("2026-10-03T12:00:00Z", mapper.readTree(request("GET", "/api/groups/$group/trial").body())["endsAt"].stringValue())
        jdbc().sql("UPDATE group_memberships SET membership_type='MENSALISTA' WHERE group_id=:group").param("group", group).update()
        val confirmed = request("PUT", "/api/groups/$group/games/$game/attendance", """{"requestId":"${UUID.randomUUID()}","intent":"CONFIRM"}""")
        assertEquals(200, confirmed.statusCode(), confirmed.body())
        val state = jdbc().sql("SELECT status::text FROM game_attendance WHERE game_id=:game").param("game", game).query(String::class.java).single()
        assertEquals("CONFIRMED", state)
        clock.now = now.plus(Duration.ofDays(21))
        val going = request("PUT", "/api/groups/$group/games/$game/attendance", """{"requestId":"${UUID.randomUUID()}","intent":"CONFIRM"}""")
        assertEquals(403, going.statusCode(), going.body())
        assertEquals("SUBSCRIPTION_REQUIRED", mapper.readTree(going.body())["code"].stringValue())
        assertEquals("CONFIRMED", jdbc().sql("SELECT status::text FROM game_attendance WHERE game_id=:game").param("game", game).query(String::class.java).single())
        assertEquals(1, jdbc().sql("SELECT count(*)::int FROM attendance_events WHERE game_id=:game").param("game", game).query(Int::class.java).single())
        assertEquals(200, request("GET", "/api/groups/$group/games/$game/attendance").statusCode())
        // Explicit checkout exists but no confirmed payment: still expired, never implicitly paid.
        jdbc().sql("""INSERT INTO subscriptions (owner_user_id,plan,cycle,status,asaas_customer_id,asaas_subscription_id,current_period_end,created_at,updated_at)
            SELECT id,'TITULAR','MONTHLY','PAST_DUE','customer',:sub,now()+interval '30 days',now(),now() FROM access_users WHERE firebase_subject=:subject""")
            .param("sub", UUID.randomUUID().toString()).param("subject", token).update()
        assertEquals("EXPIRED", mapper.readTree(request("GET", "/api/groups/$group/trial").body())["status"].stringValue())
        assertEquals(403, request("PUT", "/api/groups/$group/games/$game/attendance", """{"requestId":"${UUID.randomUUID()}","intent":"CONFIRM"}""").statusCode())
        // "Não vou" frees the spot even with the plan paused.
        val freed = request("PUT", "/api/groups/$group/games/$game/attendance", """{"requestId":"${UUID.randomUUID()}","intent":"DECLINE"}""")
        assertEquals(200, freed.statusCode(), freed.body())
        assertEquals("DECLINED", jdbc().sql("SELECT status::text FROM game_attendance WHERE game_id=:game").param("game", game).query(String::class.java).single())
        // Mirror the persisted state emitted by the existing verified PAYMENT_CONFIRMED processor.
        jdbc().sql("UPDATE subscriptions SET status='ACTIVE', first_confirmed_at=now() WHERE owner_user_id=(SELECT id FROM access_users WHERE firebase_subject=:subject)")
            .param("subject", token).update()
        assertEquals("SUBSCRIBED", mapper.readTree(request("GET", "/api/groups/$group/trial").body())["status"].stringValue())
        val paidResponse = request("PUT", "/api/groups/$group/games/$game/attendance", """{"requestId":"${UUID.randomUUID()}","intent":"CONFIRM"}""")
        assertEquals(200, paidResponse.statusCode(), paidResponse.body())
        assertEquals("CONFIRMED", jdbc().sql("SELECT status::text FROM game_attendance WHERE game_id=:game").param("game", game).query(String::class.java).single())
        assertEquals(3, jdbc().sql("SELECT count(*)::int FROM attendance_events WHERE game_id=:game").param("game", game).query(Int::class.java).single())
    }

    @Test
    fun `trial limits a single game to the day before the end in the group time zone`() {
        val group = createGroup()
        // Teste de 21 dias começa em 12/09 12h UTC e acaba em 03/10 12h UTC; no fuso de São Paulo o limite é 03/10 0h = 03h UTC.
        val lastOk = request("POST", "/api/groups/$group/games", createGameBody(UUID.randomUUID(), "2026-10-03", "02:59:00"))
        assertEquals(201, lastOk.statusCode(), lastOk.body())
        val refused = request("POST", "/api/groups/$group/games", createGameBody(UUID.randomUUID(), "2026-10-03", "03:00:00"))
        assertEquals(422, refused.statusCode(), refused.body())
        val problem = mapper.readTree(refused.body())
        assertEquals("GAME_AFTER_PLAN_END", problem["code"].stringValue())
        assertEquals("2026-10-03T03:00:00Z", problem["expiredAt"].stringValue())
        assertEquals("must be before the plan end", problem["fieldErrors"]["startsAt"][0].stringValue())
        assertEquals(1, jdbc().sql("SELECT count(*)::int FROM games WHERE group_id=:group").param("group", group).query(Int::class.java).single())
    }

    @Test
    fun `editing a single game beyond the trial is refused but other fields of a legacy game still save`() {
        val group = createGroup()
        val game = UUID.randomUUID()
        assertEquals(201, request("POST", "/api/groups/$group/games", createGameBody(game, "2026-09-20", "12:00:00")).statusCode())
        val moved = request("PUT", "/api/groups/$group/games/$game", createGameBody(game, "2026-10-04", "12:00:00"), ifMatch = "\"1\"")
        assertEquals(422, moved.statusCode(), moved.body())
        assertEquals("GAME_AFTER_PLAN_END", mapper.readTree(moved.body())["code"].stringValue())
        assertEquals("2026-09-20T12:00:00Z", mapper.readTree(request("GET", "/api/groups/$group/games/$game").body())["startsAt"].stringValue())
        // Jogo legado além do fim: mudar só o título não toca no início e passa.
        jdbc().sql("UPDATE games SET local_date='2026-10-05', starts_at=:start, confirmation_deadline=:start WHERE id=:game")
            .param("start", java.sql.Timestamp.from(Instant.parse("2026-10-05T12:00:00Z"))).param("game", game).update()
        val renamed = request("PUT", "/api/groups/$group/games/$game", createGameBody(game, "2026-10-05", "12:00:00").replace("\"Jogo\"", "\"Outro nome\""), ifMatch = "\"1\"")
        assertEquals(200, renamed.statusCode(), renamed.body())
    }

    @Test
    fun `publishing a draft beyond the trial is refused`() {
        val group = createGroup()
        val game = UUID.randomUUID()
        assertEquals(201, request("POST", "/api/groups/$group/games", createGameBody(game, "2026-09-20", "12:00:00")).statusCode())
        jdbc().sql("UPDATE games SET local_date='2026-10-05', starts_at=:start, confirmation_deadline=:start WHERE id=:game")
            .param("start", java.sql.Timestamp.from(Instant.parse("2026-10-05T12:00:00Z"))).param("game", game).update()
        val refused = request("POST", "/api/groups/$group/games/$game/publish", ifMatch = "\"1\"")
        assertEquals(422, refused.statusCode(), refused.body())
        assertEquals("GAME_AFTER_PLAN_END", mapper.readTree(refused.body())["code"].stringValue())
        assertEquals("DRAFT", jdbc().sql("SELECT status::text FROM games WHERE id=:game").param("game", game).query(String::class.java).single())
    }

    @Test
    fun `titular concurrent games in the same calendar week compete for a single slot`() {
        val group = createGroup()
        assertEquals(200, request("GET", "/subscriptions/trial").statusCode())
        // O plano lê o relógio do banco; o horizonte, o do fixture: os dois ficam no agora real.
        clock.now = Instant.now()
        val endDay = LocalDate.now(ZoneOffset.UTC).plusDays(28)
        jdbc().sql("""INSERT INTO subscriptions (owner_user_id,plan,cycle,status,asaas_customer_id,asaas_subscription_id,current_period_end,first_confirmed_at,created_at,updated_at)
            SELECT id,'TITULAR','MONTHLY','ACTIVE','customer',:sub,:end,now(),now(),now() FROM access_users WHERE firebase_subject=:subject""")
            .param("sub", UUID.randomUUID().toString()).param("subject", token)
            .param("end", java.sql.Timestamp.from(Instant.parse("${endDay}T12:00:00Z"))).update()
        val monday = LocalDate.now(ZoneOffset.UTC).with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.MONDAY))
        fun create(day: LocalDate) = request("POST", "/api/groups/$group/games", createGameBody(UUID.randomUUID(), day.toString(), "18:00:00"))
        val attempts = listOf(monday, monday.plusDays(6)).map { day ->
            java.util.concurrent.CompletableFuture.supplyAsync { create(day) }
        }
        val results = attempts.map { it.get(30, java.util.concurrent.TimeUnit.SECONDS) }
        assertEquals(listOf(201, 409), results.map { it.statusCode() }.sorted(), results.map { it.body() }.toString())
        assertTrue(results.single { it.statusCode() == 409 }.body().contains("WEEKLY_GAMES"))
        assertEquals(201, create(monday.plusWeeks(1)).statusCode())
    }

    @Test
    fun `paid plan limits games to the paid period and grace does not extend it`() {
        val group = createGroup()
        assertEquals(200, request("GET", "/subscriptions/trial").statusCode())
        // O plano lê o relógio do banco; o horizonte, o do fixture: os dois ficam no agora real.
        clock.now = Instant.now()
        val endDay = LocalDate.now(ZoneOffset.UTC).plusDays(10)
        jdbc().sql("""INSERT INTO subscriptions (owner_user_id,plan,cycle,status,asaas_customer_id,asaas_subscription_id,current_period_end,first_confirmed_at,created_at,updated_at)
            SELECT id,'TITULAR','MONTHLY','ACTIVE','customer',:sub,:end,now(),now(),now() FROM access_users WHERE firebase_subject=:subject""")
            .param("sub", UUID.randomUUID().toString()).param("subject", token)
            .param("end", java.sql.Timestamp.from(Instant.parse("${endDay}T12:00:00Z"))).update()
        // Fim do período pago às 12h UTC do dia D; em São Paulo o limite é D 0h = 03h UTC.
        assertEquals(201, request("POST", "/api/groups/$group/games", createGameBody(UUID.randomUUID(), "$endDay", "02:59:00")).statusCode())
        val refused = request("POST", "/api/groups/$group/games", createGameBody(UUID.randomUUID(), "$endDay", "03:00:00"))
        assertEquals(422, refused.statusCode(), refused.body())
        assertEquals("${endDay}T03:00:00Z", mapper.readTree(refused.body())["expiredAt"].stringValue())
        // Carência: PAST_DUE no vencimento mantém o acesso por 7 dias, mas não estende o limite.
        jdbc().sql("UPDATE subscriptions SET status='PAST_DUE', past_due_since=now() - interval '2 days', current_period_end=now() - interval '2 days'").update()
        assertEquals("SUBSCRIBED", mapper.readTree(request("GET", "/api/groups/$group/trial").body())["status"].stringValue())
        val grace = request("POST", "/api/groups/$group/games", createGameBody(UUID.randomUUID(), "${endDay.plusDays(5)}", "12:00:00"))
        assertEquals(422, grace.statusCode(), grace.body())
    }

    @Test
    fun `games until is shown to the owner and admins only`() {
        val group = createGroup()
        val athlete = UUID.randomUUID().toString()
        request("GET", "/subscriptions/trial", actor = athlete)
        jdbc().sql("INSERT INTO group_memberships (group_id,user_id,role,created_at,updated_at) SELECT :group,id,'ATHLETE',now(),now() FROM access_users WHERE firebase_subject=:subject")
            .param("group", group).param("subject", athlete).update()
        assertEquals("2026-10-03T03:00:00Z", mapper.readTree(request("GET", "/api/groups/$group/trial").body())["gamesUntil"].stringValue())
        assertTrue(mapper.readTree(request("GET", "/api/groups/$group/trial", actor = athlete).body()).path("gamesUntil").let { it.isMissingNode || it.isNull })
        jdbc().sql("UPDATE group_memberships SET role='ADMIN' WHERE group_id=:group AND user_id=(SELECT id FROM access_users WHERE firebase_subject=:subject)")
            .param("group", group).param("subject", athlete).update()
        assertEquals("2026-10-03T03:00:00Z", mapper.readTree(request("GET", "/api/groups/$group/trial", actor = athlete).body())["gamesUntil"].stringValue())
    }

    @Test
    fun `game fee transport keeps absent and true as default and honors explicit false override`() {
        val group = createGroup()
        jdbc().sql("UPDATE access_groups SET default_game_fee_cents=2500 WHERE id=:group").param("group", group).update()
        fun createGame(id: UUID, date: String, extra: String) = request(
            "POST", "/api/groups/$group/games", """{
                "requestId":"$id","title":"Fee $id","venue":{"name":"Arena","address":"Rua Central 100"},
                "localDate":"$date","localTime":"12:00:00","zoneId":"UTC","startsAt":"${date}T12:00:00Z",
                "durationMinutes":90,"capacity":25,"confirmationDeadline":"${date}T11:00:00Z"$extra}"""
        )
        val absent = createGame(UUID.randomUUID(), "2026-09-20", "")
        assertEquals(201, absent.statusCode(), absent.body())
        assertEquals(2500, mapper.readTree(absent.body())["gameFeeCents"].intValue())
        val explicitTrue = createGame(UUID.randomUUID(), "2026-09-21", ",\"useDefaultGameFee\":true")
        assertEquals(201, explicitTrue.statusCode(), explicitTrue.body())
        assertEquals(2500, mapper.readTree(explicitTrue.body())["gameFeeCents"].intValue())
        val explicitFalse = createGame(UUID.randomUUID(), "2026-09-22", ",\"useDefaultGameFee\":false,\"gameFeeCents\":4100")
        assertEquals(201, explicitFalse.statusCode(), explicitFalse.body())
        assertEquals(4100, mapper.readTree(explicitFalse.body())["gameFeeCents"].intValue())
    }

    @Test
    fun `expired trial refuses multipart group photo uploads`() {
        val group = createGroup()
        clock.now = now.plus(Duration.ofDays(21))
        val body = "--trial-boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"photo.png\"\r\nContent-Type: image/png\r\n\r\nimage\r\n--trial-boundary--\r\n"
        val result = request("PUT", "/api/groups/$group/photo", body, contentType = "multipart/form-data; boundary=trial-boundary")
        assertEquals(403, result.statusCode(), result.body())
        assertEquals("SUBSCRIPTION_REQUIRED", mapper.readTree(result.body())["code"].stringValue())
        assertEquals(1L, jdbc().sql("SELECT version FROM access_groups WHERE id=:group").param("group", group).query(Long::class.java).single())
    }

    @Test
    fun `monthly scheduler cannot generate charges for an expired trial`() {
        val group = createGroup()
        jdbc().sql("UPDATE access_groups SET monthly_fee_cents=2000, monthly_due_day=1 WHERE id=:group").param("group", group).update()
        jdbc().sql("UPDATE group_memberships SET membership_type='MENSALISTA' WHERE group_id=:group").param("group", group).update()
        clock.now = now.plus(Duration.ofDays(21))
        monthlySchedule.run()
        assertEquals(0, jdbc().sql("SELECT count(*)::int FROM group_charges WHERE group_id=:group").param("group", group).query(Int::class.java).single())
        assertEquals(0, jdbc().sql("SELECT count(*)::int FROM group_charge_events WHERE group_id=:group").param("group", group).query(Int::class.java).single())
    }

    @Test
    fun `pending invite request cannot be renewed after trial expiration`() {
        val group = createGroup()
        jdbc().sql("UPDATE access_groups SET entry_requires_approval=true WHERE id=:group").param("group", group).update()
        val invite = request("POST", "/api/groups/$group/invite")
        assertEquals(200, invite.statusCode(), invite.body())
        val url = URI(mapper.readTree(invite.body())["inviteUrl"].stringValue())
        val code = url.rawQuery.split('&').first { it.startsWith("saqz_invite=") }.substringAfter('=')
        val member = UUID.randomUUID().toString()
        val pending = request("POST", "/api/invites/redeem", """{"code":"$code"}""", actor = member)
        assertEquals(200, pending.statusCode(), pending.body())
        assertEquals("PENDING", mapper.readTree(pending.body())["status"].stringValue())
        val original = jdbc().sql("SELECT requested_at FROM group_entry_requests WHERE group_id=:group").param("group", group).query(java.sql.Timestamp::class.java).single()
        // Keep the invitation valid to isolate the trial guard, rather than the link's own expiry.
        jdbc().sql("UPDATE group_invites SET expires_at=:end WHERE group_id=:group").param("end", java.sql.Timestamp.from(now.plus(Duration.ofDays(30)))).param("group", group).update()
        clock.now = now.plus(Duration.ofDays(21))
        val retry = request("POST", "/api/invites/redeem", """{"code":"$code"}""", actor = member)
        assertEquals(403, retry.statusCode(), retry.body())
        assertEquals("SUBSCRIPTION_REQUIRED", mapper.readTree(retry.body())["code"].stringValue())
        assertEquals(original, jdbc().sql("SELECT requested_at FROM group_entry_requests WHERE group_id=:group").param("group", group).query(java.sql.Timestamp::class.java).single())
        assertEquals(1, jdbc().sql("SELECT count(*)::int FROM group_memberships WHERE group_id=:group").param("group", group).query(Int::class.java).single())
    }

    private fun request(method: String, path: String, body: String? = null, actor: String? = token, ifMatch: String? = null, contentType: String = "application/json"): HttpResponse<String> {
        val builder = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path"))
            .header("Content-Type", contentType)
            .method(method, body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody())
        actor?.let { builder.header("Authorization", "Bearer $it") }
        ifMatch?.let { builder.header("If-Match", it) }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
    }

    class TrialClock(var now: Instant = Instant.parse("2026-09-12T12:00:00Z")) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }

    @TestConfiguration(proxyBeanMethods = false)
    class Fixture {
        @Bean @Primary fun trialClock() = TrialClock()
        @Bean @Primary fun verifier() = VerifyRequestIdentity {
            TokenVerification.Verified(RequestIdentity(it.value, "${it.value}@example.test", true, "Trial User"))
        }
        @Bean @Primary fun fakeAppOnboardingIdentitySessions(): AppOnboardingIdentitySessions =
            AppOnboardingIdentitySessions { owner -> "custom-token-${owner.firebaseSubject}" }
    }

    companion object {
        private val database = TestPostgres.empty()
        @JvmStatic @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { database.jdbcUrl }
            registry.add("spring.datasource.username") { database.username }
            registry.add("spring.datasource.password") { database.password }
            registry.add("saqz.firebase.emulator.enabled") { "true" }
            registry.add("saqz.links.domain") { "https://join.test" }
            registry.add("saqz.password-reset.secret") { "segredo-de-teste-com-trinta-e-dois" }
        }
    }
}
