package br.com.saqz.bootstrap

import br.com.saqz.bootstrap.configuration.NotificationWhatsAppGroupWorker
import br.com.saqz.groups.application.communication.NotificationWhatsAppGroupSender
import br.com.saqz.groups.application.communication.NotificationWhatsAppSender
import br.com.saqz.groups.application.communication.WhatsAppDelivery
import br.com.saqz.groups.application.communication.WhatsAppGroupButton
import br.com.saqz.identity.application.RawIdentityToken
import br.com.saqz.identity.application.TokenVerification
import br.com.saqz.identity.application.VerifyRequestIdentity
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
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Onboarding na web com as fatias juntas, no app inteiro e com Postgres de verdade: o grupo e o primeiro jogo da web
 * (fatia 1) → o grupo do WhatsApp ligado, com a lista saindo na hora pela fila do grupo (fatia 3) → o atleta novo que
 * toca em Vou na lista entra pelo código do lembrete e fica confirmado, pelo caminho e pela origem da página de links
 * (fatia 5). Só o WhatsApp é falso: o diretório dos testes e os envios gravados aqui.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(OnboardingWebSlicesIntegrationTest.Configuration::class)
@ActiveProfiles("test")
class OnboardingWebSlicesIntegrationTest {
    @LocalServerPort private var port: Int = 0
    @Autowired private lateinit var dataSource: DataSource
    @Autowired private lateinit var json: ObjectMapper
    @Autowired private lateinit var directory: TestGroupDirectory
    @Autowired private lateinit var groupWorker: NotificationWhatsAppGroupWorker
    @Autowired private lateinit var groupSender: RecordingGroupSender
    private val jdbc by lazy { JdbcClient.create(dataSource) }
    private val zone = ZoneId.of("America/Sao_Paulo")

    @BeforeEach
    fun reset() {
        jdbc.sql("TRUNCATE access_users, access_groups CASCADE").update()
        directory.reset(adminPhone = "5511988887777")
        groupSender.sent.clear()
    }

    @Test
    fun `web group, WhatsApp linked, list out at once without mensalista priority, and a new athlete joins by the reminder code and is confirmed`() {
        // Fatia 1: jogo daqui a 2 dias, com o prazo de confirmação (6 h antes) ainda aberto. Com a prioridade ligada, a
        // lista traria "Prioridade dos mensalistas até ..."; o grupo da web nasce com ela desligada.
        val weekday = LocalDate.now(zone).plusDays(2).dayOfWeek
        assertEquals(200, fromOrigin(WEB, "ana", "PUT", "/api/session", "{}").statusCode())
        val created = fromOrigin(WEB, "ana", "POST", "/api/onboarding/group-and-game", draft(weekday.name))
        assertEquals(201, created.statusCode(), created.body())
        val group = json.readTree(created.body())["group"]["id"].stringValue()
        val game = json.readTree(created.body())["game"]["id"].stringValue()
        val owner = userId("ana")
        assertEquals(false, bool("SELECT mensalista_priority FROM access_groups WHERE id = '$group'"))
        assertEquals(true, bool("SELECT confirmation_deadline > now() FROM games WHERE id = '$game'"))

        // Fatia 3: ligar o grupo do WhatsApp manda a lista do próximo jogo na hora, só para a fila do grupo.
        val linked = send("ana", "PUT", "/api/groups/$group/whatsapp-binding", """{"inviteLink":"$INVITE"}""")
        assertEquals(200, linked.statusCode(), linked.body())
        assertEquals("ACTIVE", json.readTree(linked.body())["status"].stringValue())
        assertEquals(true, json.readTree(linked.body())["listSent"].booleanValue())
        assertEquals(1, count("SELECT count(*) FROM notification_whatsapp_group_queue WHERE status = 'PENDING'"))
        assertEquals(0, count("SELECT count(*) FROM group_notifications"))

        groupWorker.run()
        val (jid, text, buttons) = groupSender.sent.single()
        assertEquals(directory.binding.jid, jid)
        assertTrue(
            text.startsWith("*Ana Souza colocou a lista do vôlei aqui. Toque em Vou para confirmar.*\n\nVôlei do CERET\n"),
            text,
        )
        assertTrue(Regex("Confirmados:\\n(1\\. )?Ana Souza").containsMatchIn(text), text)
        assertFalse("Prioridade dos mensalistas" in text, text)
        assertEquals("ACCEPTED", text("SELECT status FROM notification_whatsapp_group_queue"))
        val code = text("SELECT code FROM notification_attendance_links")
        assertEquals(
            listOf("$LINKS/attendance/$code", "$LINKS/attendance/$code?saqz_intent=decline"),
            buttons.map { it.url },
        )

        // Fatia 5: o atleta novo toca em Vou na página de links, com a origem dela: sessão, telefone, o código do
        // lembrete que não resolve para quem não é do grupo, a entrada pelo mesmo código e a resposta.
        assertEquals(200, fromLinks("bia", "PUT", "/api/session", "{}").statusCode())
        val phone = fromLinks("bia", "PATCH", "/api/session/profile", """{"phone":"11977776666"}""")
        assertEquals(200, phone.statusCode(), phone.body())
        assertEquals(false, json.readTree(phone.body())["user"]["phoneRequired"].booleanValue())

        val stranger = fromLinks("bia", "POST", "/api/attendance-links/resolve", """{"code":"$code"}""")
        assertEquals("ATTENDANCE_LINK_INVALID_OR_EXPIRED", json.readTree(stranger.body())["code"].stringValue(), stranger.body())
        assertTrue(json.readTree(stranger.body())["reason"]?.isNull ?: true, stranger.body())

        val joined = fromLinks("bia", "POST", "/api/invites/redeem", """{"code":"$code"}""")
        assertEquals(200, joined.statusCode(), joined.body())
        assertEquals("JOINED", json.readTree(joined.body())["status"].stringValue())
        assertEquals(group, json.readTree(joined.body())["groupId"].stringValue())
        val athlete = userId("bia")
        assertEquals("AVULSO", text("SELECT membership_type::text FROM group_memberships WHERE group_id = '$group' AND user_id = '$athlete'"))

        val resolved = fromLinks("bia", "POST", "/api/attendance-links/resolve", """{"code":"$code"}""")
        assertEquals(200, resolved.statusCode(), resolved.body())
        assertEquals(game, json.readTree(resolved.body())["gameId"].stringValue())

        val vou = fromLinks(
            "bia", "PUT", "/api/groups/$group/games/$game/attendance",
            """{"requestId":"${UUID.randomUUID()}","intent":"CONFIRM"}""",
        )
        assertEquals(200, vou.statusCode(), vou.body())
        assertEquals("CONFIRMED", json.readTree(vou.body())["attendance"]["status"].stringValue())
        assertEquals("CONFIRMED", text("SELECT status FROM game_attendance WHERE game_id = '$game' AND member_user_id = '$athlete'"))
        assertEquals("SELF", text("SELECT source FROM attendance_events WHERE game_id = '$game' AND member_user_id = '$athlete'"))
        assertEquals("CONFIRMED", text("SELECT status FROM game_attendance WHERE game_id = '$game' AND member_user_id = '$owner'"))
        val read = fromLinks("bia", "GET", "/api/groups/$group/games/$game")
        assertEquals(2, json.readTree(read.body())["confirmedCount"].intValue(), read.body())
    }

    @Test
    fun `with both web origins configured each route allows the sum of its origins and the links page gets no organizer route`() {
        val group = "/api/groups/${UUID.randomUUID()}"
        val game = "$group/games/${UUID.randomUUID()}"
        // Das duas superfícies: uma regra só por rota, com as duas origens.
        listOf("/api/session" to "PUT", "/api/email-verification/request" to "POST", game to "GET").forEach { (path, method) ->
            assertEquals(LINKS, allowedOrigin(path, method, LINKS), "$method $path")
            assertEquals(WEB, allowedOrigin(path, method, WEB), "$method $path")
        }
        // Só do atleta (fatia 5).
        listOf("/api/attendance-links/resolve" to "POST", "/api/invites/redeem" to "POST", "$game/attendance" to "PUT").forEach { (path, method) ->
            assertEquals(LINKS, allowedOrigin(path, method, LINKS), "$method $path")
            assertEquals("", allowedOrigin(path, method, WEB), "$method $path")
        }
        // Só do organizador (fatias 1 e 2): a página de links não ganha nenhuma.
        listOf("/api/onboarding/group-and-game" to "POST", group to "GET").forEach { (path, method) ->
            assertEquals(WEB, allowedOrigin(path, method, WEB), "$method $path")
            assertEquals("", allowedOrigin(path, method, LINKS), "$method $path")
        }
        // A soma é de origens, não de métodos de outra rota: a leitura do jogo não vira escrita.
        assertEquals("", allowedOrigin(game, "PUT", WEB))
        assertEquals("", allowedOrigin(game, "PUT", LINKS))
        // Vínculo do WhatsApp e convite seguem só nos apps.
        listOf("$group/whatsapp-binding" to "PUT", "$group/invite" to "POST").forEach { (path, method) ->
            assertEquals("", allowedOrigin(path, method, LINKS), "$method $path")
            assertEquals("", allowedOrigin(path, method, WEB), "$method $path")
        }
    }

    private fun allowedOrigin(path: String, method: String, origin: String): String = HttpClient.newHttpClient().send(
        HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path"))
            .header("Origin", origin)
            .header("Access-Control-Request-Method", method)
            .header("Access-Control-Request-Headers", "authorization,content-type")
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(),
        HttpResponse.BodyHandlers.ofString(),
    ).headers().firstValue("Access-Control-Allow-Origin").orElse("")

    private fun draft(weekday: String) = """
        {"draftId":"${UUID.randomUUID()}","timeZone":"America/Sao_Paulo",
         "group":{"name":"Vôlei da semana","modality":"COURT_VOLLEYBALL"},
         "game":{"weekday":"$weekday","startTime":"20:00","venue":{"name":"Arena Central","address":null,"court":null},"capacity":12,"noGameFee":true}}
    """.trimIndent()

    private fun userId(token: String): UUID =
        jdbc.sql("SELECT id FROM access_users WHERE firebase_subject = :s").param("s", token).query(UUID::class.java).single()

    private fun count(sql: String): Int = jdbc.sql(sql).query(Int::class.java).single()
    private fun text(sql: String): String = jdbc.sql(sql).query(String::class.java).single()
    private fun bool(sql: String): Boolean = jdbc.sql(sql).query(Boolean::class.java).single()

    /** Pedido da página de links. */
    private fun fromLinks(token: String, method: String, path: String, body: String? = null) = fromOrigin(LINKS, token, method, path, body)

    /** Pedido do navegador: ele manda a origem e a resposta tem de liberá-la. */
    private fun fromOrigin(origin: String, token: String, method: String, path: String, body: String? = null): HttpResponse<String> =
        send(token, method, path, body, origin = origin).also { response ->
            assertEquals(origin, response.headers().firstValue("Access-Control-Allow-Origin").orElse(""), "$method $path")
        }

    private fun send(token: String, method: String, path: String, body: String? = null, origin: String? = null): HttpResponse<String> {
        val builder = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path")).header("Authorization", "Bearer $token")
        if (origin != null) builder.header("Origin", origin)
        if (body != null) builder.header("Content-Type", "application/json")
        val publisher = body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody()
        return HttpClient.newHttpClient().send(builder.method(method, publisher).build(), HttpResponse.BodyHandlers.ofString())
    }

    companion object {
        private const val LINKS = "https://links.test"
        private const val WEB = "https://saqz.test"
        private const val INVITE = "https://chat.whatsapp.com/AbCdEf123456"
        private val NAMES = mapOf("ana" to "Ana Souza", "bia" to "Bia Lima")
        private val database = TestPostgres.empty()

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url") { database.jdbcUrl }
            registry.add("spring.datasource.username") { database.username }
            registry.add("spring.datasource.password") { database.password }
            registry.add("saqz.firebase.emulator.enabled") { "true" }
            registry.add("saqz.links.domain") { LINKS }
            registry.add("saqz.links.origins") { LINKS }
            // As duas superfícies do onboarding na web, como em produção: saqz.app (organizador) e links.saqz.app (atleta).
            registry.add("saqz.adminweb.origins") { WEB }
            registry.add("saqz.subscription.purchase-url") { "https://checkout.test/assinar/" }
            registry.add("saqz.password-reset.secret") { "segredo-de-teste-com-trinta-e-dois" }
            // O WhatsApp ligado como em produção, sem rede: diretório e envios são os dublês da Configuration.
            registry.add("saqz.notifications.whatsapp.enabled") { "true" }
            registry.add("saqz.notifications.whatsapp.base-url") { "https://uazapi.invalid" }
            registry.add("saqz.notifications.whatsapp.token") { "teste" }
            // Só este teste anda a fila do grupo, e nenhum lembrete agendado entra no meio.
            registry.add("saqz.notifications.whatsapp.delay-ms") { "3600000" }
            registry.add("saqz.notifications.whatsapp.group-delay-ms") { "3600000" }
            registry.add("saqz.notifications.reminder.cron") { "-" }
            registry.add("saqz.notifications.reminder.midday-cron") { "-" }
            registry.add("saqz.notifications.reminder.on-change-cron") { "-" }
        }
    }

    class RecordingGroupSender : NotificationWhatsAppGroupSender {
        val sent = CopyOnWriteArrayList<Triple<String, String, List<WhatsAppGroupButton>>>()

        override fun send(jid: String, messageId: UUID, text: String, buttons: List<WhatsAppGroupButton>): WhatsAppDelivery {
            sent += Triple(jid, text, buttons)
            return WhatsAppDelivery.Accepted
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    class Configuration {
        @Bean @Primary fun slicesVerifier() = object : VerifyRequestIdentity {
            override fun execute(token: RawIdentityToken) = TokenVerification.Verified(
                RequestIdentity(token.value, "${token.value}@example.test", true, NAMES[token.value] ?: token.value),
            )
        }

        @Bean @Primary fun slicesGroupDirectory() = TestGroupDirectory()

        @Bean @Primary fun slicesGroupSender() = RecordingGroupSender()

        @Bean @Primary fun slicesWhatsAppSender() = NotificationWhatsAppSender { WhatsAppDelivery.Accepted }
    }
}
