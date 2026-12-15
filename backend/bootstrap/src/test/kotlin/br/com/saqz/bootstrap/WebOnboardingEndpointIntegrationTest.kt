package br.com.saqz.bootstrap

import br.com.saqz.groups.application.game.GameSideEffectPort
import br.com.saqz.identity.application.RawIdentityToken
import br.com.saqz.identity.application.TokenVerification
import br.com.saqz.identity.application.VerifyRequestIdentity
import br.com.saqz.postgrestesting.TestPostgres
import br.com.saqz.sharedkernel.RequestIdentity
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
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
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Onboarding da web: grupo, primeiro jogo publicado e o Vou do dono numa chamada só, com Postgres de verdade. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(WebOnboardingEndpointIntegrationTest.Configuration::class)
@ActiveProfiles("test")
class WebOnboardingEndpointIntegrationTest {
    @LocalServerPort private var port: Int = 0
    @Autowired private lateinit var dataSource: DataSource
    @Autowired private lateinit var json: ObjectMapper
    private val jdbc by lazy { JdbcClient.create(dataSource) }
    private val zone = ZoneId.of("America/Sao_Paulo")

    @BeforeEach
    fun reset() {
        failOnPublish.set(false)
        jdbc.sql("TRUNCATE access_users, access_groups CASCADE").update()
    }

    @Test
    fun `new account gets the group, the published first game and its own Vou in one call`() {
        val response = onboard("nova", draft())
        assertEquals(201, response.statusCode(), response.body())
        val body = json.readTree(response.body())
        val owner = userId("nova")
        val group = UUID.fromString(body["group"]["id"].stringValue())
        val game = UUID.fromString(body["game"]["id"].stringValue())

        assertEquals("Vôlei de quinta", body["group"]["name"].stringValue())
        assertEquals("OWNER", body["group"]["role"].stringValue())
        assertEquals(owner, one("SELECT owner_user_id FROM access_groups WHERE id = '$group'", UUID::class.java))
        assertEquals("COURT_VOLLEYBALL", text("SELECT modality::text FROM access_groups WHERE id = '$group'"))
        assertEquals(true, one("SELECT default_no_game_fee FROM access_groups WHERE id = '$group'", Boolean::class.java))
        assertEquals("4 20:00:00 120", text("SELECT weekday || ' ' || start_time || ' ' || duration_minutes FROM group_regular_slots WHERE group_id = '$group'"))

        val date = LocalDate.parse(body["game"]["localDate"].stringValue())
        val today = LocalDate.now(zone)
        assertEquals(DayOfWeek.THURSDAY, date.dayOfWeek)
        assertTrue(!date.isBefore(today) && date.isBefore(today.plusDays(8)), "primeira quinta a partir de hoje: $date")
        assertEquals("20:00", body["game"]["localTime"].stringValue().take(5))
        assertEquals("Arena Central", body["game"]["venue"]["name"].stringValue())
        assertEquals(12, body["game"]["capacity"].intValue())
        assertEquals(true, body["game"]["noGameFee"].booleanValue())
        assertEquals("PUBLISHED", body["game"]["status"].stringValue())
        assertEquals(1, body["game"]["confirmedCount"].intValue())

        // A presença do dono é de verdade: linha na lista, evento de resposta e o mesmo Vou na leitura do app.
        assertEquals("CONFIRMED", text("SELECT status FROM game_attendance WHERE game_id = '$game' AND member_user_id = '$owner'"))
        // O dono entra como no "Colocar no jogo" do organizador, confirmado com vaga em qualquer configuração do grupo.
        assertEquals(
            "ORGANIZER Organizador do grupo",
            text("SELECT source || ' ' || reason FROM attendance_events WHERE game_id = '$game' AND member_user_id = '$owner' AND new_status = 'CONFIRMED'"),
        )
        val read = json.readTree(send("nova", "GET", "/api/groups/$group/games/$game").body())
        assertEquals("CONFIRMED", read["ownAttendance"]["status"].stringValue())

        // O teste grátis de 21 dias começa como no caminho do app.
        val trial = jdbc.sql("SELECT started_at, ends_at FROM organizer_trials WHERE owner_user_id = :owner").param("owner", owner)
            .query { rs, _ -> rs.getTimestamp(1).toInstant() to rs.getTimestamp(2).toInstant() }.single()
        assertEquals(Duration.ofDays(21), Duration.between(trial.first, trial.second))

        // Depois do commit a série semanal adota o jogo como o primeiro do horário; os próximos ficam em rascunho.
        assertNotNull(one("SELECT series_id FROM games WHERE id = '$game'", UUID::class.java))
        assertEquals(1, count("SELECT count(*) FROM games WHERE group_id = '$group' AND status = 'PUBLISHED'"))
        assertTrue(count("SELECT count(*) FROM games WHERE group_id = '$group' AND status = 'DRAFT'") >= 1)
    }

    @Test
    fun `monthly fees belong to the group and only the daily rate belongs to the game`() {
        val mixed = onboard("misto", draft(fee = """"gameFeeCents":1550""", monthlyFee = 8000, dueDay = 10))
        assertEquals(201, mixed.statusCode(), mixed.body())
        val game = json.readTree(mixed.body())["game"]
        assertEquals(1550, game["gameFeeCents"].intValue())
        assertEquals("8000 10 1550", text(
            "SELECT monthly_fee_cents || ' ' || monthly_due_day || ' ' || default_game_fee_cents FROM access_groups",
        ))

        val monthly = onboard("mensal", draft(monthlyFee = 9500, dueDay = 28))
        assertEquals(201, monthly.statusCode(), monthly.body())
        assertEquals(true, json.readTree(monthly.body())["game"]["noGameFee"].booleanValue())
        assertEquals(1, count("SELECT count(*) FROM access_groups WHERE monthly_fee_cents = 9500 AND monthly_due_day = 28 AND default_no_game_fee"))
    }

    @Test
    fun `monthly rate requires a valid amount and a due day from 1 to 28`() {
        val invalid = onboard("erro", draft(monthlyFee = 0, dueDay = 29))
        assertEquals(400, invalid.statusCode(), invalid.body())
        assertEquals(setOf("group.monthlyFeeCents", "group.monthlyDueDay"), fieldErrors(invalid))
        val missing = onboard("erro", draft(monthlyFee = 8000))
        assertEquals(setOf("group.monthlyDueDay"), fieldErrors(missing))
        assertEquals(0, count("SELECT count(*) FROM access_groups"))
    }

    @Test
    fun `one-off game is published once without a regular slot or weekly series`() {
        val date = LocalDate.now(zone).plusDays(2)
        val request = draft(weekday = date.dayOfWeek, repeatWeekly = false)
        val response = onboard("avulso", request)
        assertEquals(201, response.statusCode(), response.body())
        val game = json.readTree(response.body())["game"]
        assertEquals(date.toString(), game["localDate"].stringValue())
        assertEquals("20:00", game["localTime"].stringValue().take(5))
        assertEquals("PUBLISHED", game["status"].stringValue())
        assertEquals(200, onboard("avulso", request).statusCode())
        assertEquals(0, count("SELECT count(*) FROM group_regular_slots"))
        assertEquals(1, count("SELECT count(*) FROM games"))
        assertEquals(1, count("SELECT count(*) FROM games WHERE series_id IS NULL"))
        assertEquals(1, count("SELECT count(*) FROM game_attendance"))
    }

    @Test
    fun `weekly choice adopts the next game and schedules the same weekday a week later`() {
        val date = LocalDate.now(zone).plusDays(2)
        val request = draft(weekday = date.dayOfWeek, repeatWeekly = true)
        val response = onboard("semanal", request)
        assertEquals(201, response.statusCode(), response.body())
        val game = json.readTree(response.body())["game"]
        assertEquals(date.toString(), game["localDate"].stringValue())
        assertEquals(200, onboard("semanal", request).statusCode())
        assertEquals(1, count("SELECT count(*) FROM group_regular_slots"))
        val series = one("SELECT series_id FROM games WHERE id = '${game["id"].stringValue()}'", UUID::class.java)
        assertNotNull(series)
        assertEquals(1, count("SELECT count(*) FROM games WHERE series_id = '$series' AND status = 'PUBLISHED'"))
        assertEquals(1, count("SELECT count(*) FROM games WHERE series_id = '$series' AND local_date = '${date.plusWeeks(1)}' AND status = 'DRAFT'"))
    }

    @Test
    fun `repeating the same draft returns the same group and game without writing again`() {
        val draft = draft()
        val first = onboard("repete", draft)
        val retry = onboard("repete", draft.replace("Vôlei de quinta", "Outro nome"))

        assertEquals(201, first.statusCode(), first.body())
        assertEquals(200, retry.statusCode(), retry.body())
        val a = json.readTree(first.body())
        val b = json.readTree(retry.body())
        assertEquals(a["group"]["id"], b["group"]["id"])
        assertEquals(a["game"]["id"], b["game"]["id"])
        assertEquals("Vôlei de quinta", b["group"]["name"].stringValue())
        assertWrittenOnce()
    }

    @Test
    fun `two simultaneous calls with the same draft leave one group`() {
        userId("dupla")
        val draft = draft()
        val latch = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val calls = (1..2).map { executor.submit(Callable { latch.await(); onboard("dupla", draft) }) }
            latch.countDown()
            val responses = calls.map { it.get() }
            assertEquals(listOf(200, 201), responses.map { it.statusCode() }.sorted(), responses.joinToString { it.body() })
            assertEquals(1, responses.map { json.readTree(it.body())["game"]["id"] }.toSet().size)
        } finally {
            executor.shutdownNow()
        }
        assertWrittenOnce()
    }

    @Test
    fun `a failure in the middle leaves nothing behind and the same draft works afterwards`() {
        val draft = draft()
        failOnPublish.set(true)
        val failed = onboard("falha", draft)
        assertTrue(failed.statusCode() >= 500, failed.body())

        // Grupo, horário, local, vínculo, jogo e teste grátis voltam juntos.
        listOf("access_groups", "group_regular_slots", "group_venues", "group_memberships", "games", "game_attendance", "organizer_trials")
            .forEach { table -> assertEquals(0, count("SELECT count(*) FROM $table"), table) }

        failOnPublish.set(false)
        val retry = onboard("falha", draft)
        assertEquals(201, retry.statusCode(), retry.body())
        assertWrittenOnce()
    }

    @Test
    fun `an account that already organizes becomes owner of the new group too, keeping its trial`() {
        val owner = userId("antiga")
        val appGroup = send(
            "antiga", "POST", "/api/groups",
            """{"requestId":"${UUID.randomUUID()}","name":"Vôlei do app","modality":"BEACH_VOLLEYBALL","composition":"WOMEN","timeZone":"America/Sao_Paulo"}""",
        )
        assertEquals(201, appGroup.statusCode(), appGroup.body())
        val trialBefore = text("SELECT ends_at::text FROM organizer_trials WHERE owner_user_id = '$owner'")

        val response = onboard("antiga", draft())
        assertEquals(201, response.statusCode(), response.body())
        val group = json.readTree(response.body())["group"]
        assertEquals("OWNER", group["role"].stringValue())
        assertEquals(owner, one("SELECT owner_user_id FROM access_groups WHERE id = '${group["id"].stringValue()}'", UUID::class.java))
        assertEquals(2, count("SELECT count(*) FROM access_groups WHERE owner_user_id = '$owner'"))
        assertEquals(trialBefore, text("SELECT ends_at::text FROM organizer_trials WHERE owner_user_id = '$owner'"))
        assertEquals("CONFIRMED", text("SELECT status FROM game_attendance WHERE member_user_id = '$owner'"))
    }

    @Test
    fun `an avulso who joins by the invite code and answers Vou is confirmed, as the group has no mensalista priority`() {
        val created = json.readTree(onboard("dona", draft()).body())
        val group = created["group"]["id"].stringValue()
        val game = created["game"]["id"].stringValue()

        val invite = send("dona", "POST", "/api/groups/$group/invite")
        assertEquals(200, invite.statusCode(), invite.body())
        val joined = send("avulso", "POST", "/api/invites/redeem", """{"code":"${json.readTree(invite.body())["code"].stringValue()}"}""")
        assertEquals(200, joined.statusCode(), joined.body())
        val athlete = userId("avulso")
        assertEquals("AVULSO", text("SELECT membership_type::text FROM group_memberships WHERE group_id = '$group' AND user_id = '$athlete'"))

        val vou = send(
            "avulso", "PUT", "/api/groups/$group/games/$game/attendance",
            """{"requestId":"${UUID.randomUUID()}","intent":"CONFIRM"}""",
        )
        assertEquals(200, vou.statusCode(), vou.body())
        assertEquals("CONFIRMED", text("SELECT status FROM game_attendance WHERE game_id = '$game' AND member_user_id = '$athlete'"))
        assertEquals("SELF", text("SELECT source FROM attendance_events WHERE game_id = '$game' AND member_user_id = '$athlete'"))
        assertEquals(2, json.readTree(send("dona", "GET", "/api/groups/$group/games/$game").body())["confirmedCount"].intValue())
        assertEquals(false, one("SELECT mensalista_priority FROM access_groups WHERE id = '$group'", Boolean::class.java))

        // A regra e o padrão do app não mudam: o grupo criado pelo app segue nascendo com a prioridade ligada.
        val appGroup = send(
            "dona", "POST", "/api/groups",
            """{"requestId":"${UUID.randomUUID()}","name":"Vôlei do app","modality":"COURT_VOLLEYBALL","composition":"MIXED","timeZone":"America/Sao_Paulo"}""",
        )
        assertEquals(201, appGroup.statusCode(), appGroup.body())
        val appGroupId = json.readTree(appGroup.body())["id"].stringValue()
        assertEquals(true, one("SELECT mensalista_priority FROM access_groups WHERE id = '$appGroupId'", Boolean::class.java))
    }

    @Test
    fun `charging a game fee and invalid fields come back with the web field names and write nothing`() {
        val charged = onboard("cobra", draft(fee = """"gameFeeCents":2500"""))
        assertEquals(201, charged.statusCode(), charged.body())
        assertEquals(2500, json.readTree(charged.body())["game"]["gameFeeCents"].intValue())
        assertEquals(false, json.readTree(charged.body())["game"]["noGameFee"].booleanValue())

        jdbc.sql("TRUNCATE access_users, access_groups CASCADE").update()
        val noVenue = onboard("erro", draft().replace(""""venue":{"name":"Arena Central","address":null,"court":null},""", ""))
        assertEquals(400, noVenue.statusCode(), noVenue.body())
        assertEquals(setOf("game.venue"), fieldErrors(noVenue))

        val invalid = onboard("erro", draft(fee = """"gameFeeCents":2500,"noGameFee":true""").replace(""""capacity":12""", """"capacity":500"""))
        assertEquals(400, invalid.statusCode(), invalid.body())
        assertEquals(setOf("game.capacity", "game.noGameFee"), fieldErrors(invalid))
        assertEquals(0, count("SELECT count(*) FROM access_groups"))
        assertEquals(0, count("SELECT count(*) FROM organizer_trials"))
    }

    private fun assertWrittenOnce() {
        assertEquals(1, count("SELECT count(*) FROM access_groups"))
        assertEquals(1, count("SELECT count(*) FROM organizer_trials"))
        assertEquals(1, count("SELECT count(*) FROM games WHERE status = 'PUBLISHED'"))
        assertEquals(1, count("SELECT count(*) FROM game_attendance"))
        assertEquals(1, count("SELECT count(*) FROM attendance_events"))
    }

    private fun draft(
        fee: String = """"noGameFee":true""",
        weekday: DayOfWeek = DayOfWeek.THURSDAY,
        repeatWeekly: Boolean? = null,
        monthlyFee: Long? = null,
        dueDay: Int? = null,
    ) = """
        {"draftId":"${UUID.randomUUID()}","timeZone":"America/Sao_Paulo",
         "group":{"name":"Vôlei de quinta","modality":"COURT_VOLLEYBALL","monthlyFeeCents":$monthlyFee,"monthlyDueDay":$dueDay},
         "game":{"weekday":"$weekday","startTime":"20:00",${repeatWeekly?.let { "\"repeatWeekly\":$it," }.orEmpty()}
            "venue":{"name":"Arena Central","address":null,"court":null},"capacity":12,$fee}}
    """.trimIndent()

    private fun onboard(token: String, body: String) = send(token, "POST", "/api/onboarding/group-and-game", body)

    private fun fieldErrors(response: HttpResponse<String>): Set<String> =
        json.readTree(response.body())["fieldErrors"].propertyNames().asSequence().toSet()

    private fun userId(token: String): UUID {
        if (jdbc.sql("SELECT count(*) FROM access_users WHERE firebase_subject = :s").param("s", token).query(Int::class.java).single() == 0) {
            assertEquals(200, send(token, "PUT", "/api/session", "{}").statusCode())
        }
        return jdbc.sql("SELECT id FROM access_users WHERE firebase_subject = :s").param("s", token).query(UUID::class.java).single()
    }

    private fun count(sql: String): Int = jdbc.sql(sql).query(Int::class.java).single()
    private fun text(sql: String): String = jdbc.sql(sql).query(String::class.java).single()
    private fun <T : Any> one(sql: String, type: Class<T>): T? = jdbc.sql(sql).query(type).optional().orElse(null)

    private fun send(token: String?, method: String, path: String, body: String? = null): HttpResponse<String> {
        val builder = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path"))
        if (token != null) builder.header("Authorization", "Bearer $token")
        if (body != null) builder.header("Content-Type", "application/json")
        val publisher = body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody()
        return HttpClient.newHttpClient().send(builder.method(method, publisher).build(), HttpResponse.BodyHandlers.ofString())
    }

    companion object {
        private val database = TestPostgres.empty()

        /** Falha injetada ao publicar: depois de grupo, teste grátis, horário e jogo já gravados na transação. */
        val failOnPublish = AtomicBoolean(false)

        @JvmStatic
        @DynamicPropertySource
        fun postgresProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { database.jdbcUrl }
            registry.add("spring.datasource.username") { database.username }
            registry.add("spring.datasource.password") { database.password }
            registry.add("saqz.firebase.emulator.enabled") { "true" }
            registry.add("saqz.links.domain") { "https://join.test" }
            registry.add("saqz.subscription.purchase-url") { "https://checkout.test/assinar/" }
            registry.add("saqz.password-reset.secret") { "segredo-de-teste-com-trinta-e-dois" }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    class Configuration {
        @Bean @Primary fun webOnboardingVerifier() = object : VerifyRequestIdentity {
            override fun execute(token: RawIdentityToken) = TokenVerification.Verified(
                RequestIdentity(token.value, "${token.value}@example.test", true, "${token.value} pessoa"),
            )
        }

        @Bean @Primary fun failingGameSideEffects(@Qualifier("gameSideEffects") real: GameSideEffectPort) =
            GameSideEffectPort { game, actor, effects ->
                check(!failOnPublish.get()) { "falha injetada ao publicar o primeiro jogo" }
                real.apply(game, actor, effects)
            }
    }
}
