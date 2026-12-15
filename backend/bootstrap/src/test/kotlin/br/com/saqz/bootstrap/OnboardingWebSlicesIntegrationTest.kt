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
        // Lista do WhatsApp: jogo, local, vagas e confirmados numerados com cada vaga vazia; sem prioridade nem "Observação".
        assertTrue(Regex("📅 \\*Jogo:\\* .+\n📍 \\*Local:\\* Arena Central\n\\*Vagas:\\* 1/12\n\n✅ \\*Confirmados:\\*\n1\\. Ana Souza\n2\\.\n").containsMatchIn(text), text)
        assertFalse("Prioridade" in text, text)
        assertFalse("Observação" in text, text)
        assertEquals("ACCEPTED", text("SELECT status FROM notification_whatsapp_group_queue"))
        val code = text("SELECT code FROM notification_attendance_links")
        assertEquals(
            listOf("$LINKS/attendance/$code", "$LINKS/attendance/$code?saqz_intent=decline", "$GUEST$code"),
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

        // O terceiro botão usa a mesma lista. Somente o POST explícito inclui o convidado.
        val guestCode = buttons[2].url.substringAfter("?convidado=")
        val target = fromOrigin(WEB, "bia", "POST", "/api/attendance-links/resolve", """{"code":"$guestCode"}""")
        assertEquals(200, target.statusCode(), target.body())
        assertEquals(game, json.readTree(target.body())["gameId"].stringValue())
        val attendance = "/api/groups/$group/games/$game/attendance"
        val before = fromOrigin(WEB, "bia", "GET", attendance)
        assertEquals(200, before.statusCode(), before.body())
        assertEquals("CONFIRMED", json.readTree(before.body())["ownAttendance"]["status"].stringValue())
        val guests = "SELECT count(*) FROM game_attendance WHERE game_id='$game' AND member_user_id='$athlete' AND guest_seq>0"
        assertEquals(0, count(guests))
        val invite = """{"requestId":"${UUID.randomUUID()}","displayName":"Rafa"}"""
        repeat(2) {
            val response = fromOrigin(WEB, "bia", "POST", "$attendance/guests", invite)
            assertEquals(201, response.statusCode(), response.body())
            assertEquals("WAITLISTED", json.readTree(response.body())["status"].stringValue())
        }
        assertEquals(1, count(guests))
    }

    @Test
    fun `with both web origins configured each route allows the sum of its origins and the links page gets no organizer route`() {
        val group = "/api/groups/${UUID.randomUUID()}"
        val game = "$group/games/${UUID.randomUUID()}"
        // Das duas superfícies: uma regra só por rota, com as duas origens (o link do Vou e o convite do convidado abrem em ambas).
        listOf(
            "/api/session" to "PUT", "/api/email-verification/request" to "POST", game to "GET",
            "/api/attendance-links/resolve" to "POST", "$game/attendance" to "GET",
        ).forEach { (path, method) ->
            assertEquals(LINKS, allowedOrigin(path, method, LINKS), "$method $path")
            assertEquals(WEB, allowedOrigin(path, method, WEB), "$method $path")
        }
        // Só do atleta (fatia 5): entrar pelo convite e gravar o Vou.
        listOf("/api/invites/redeem" to "POST", "$game/attendance" to "PUT").forEach { (path, method) ->
            assertEquals(LINKS, allowedOrigin(path, method, LINKS), "$method $path")
            assertEquals("", allowedOrigin(path, method, WEB), "$method $path")
        }
        // Só do organizador (fatias 1, 2 e 4) e o convidado chamado pelo atleta: a página de links não ganha nenhuma.
        listOf(
            "/api/onboarding/group-and-game" to "POST", group to "GET", "$group/games" to "GET",
            "$group/whatsapp-binding" to "GET", "$group/whatsapp-binding" to "PUT", "$game/whatsapp-share" to "POST",
            "$game/attendance/guests" to "POST",
        ).forEach { (path, method) ->
            assertEquals(WEB, allowedOrigin(path, method, WEB), "$method $path")
            assertEquals("", allowedOrigin(path, method, LINKS), "$method $path")
        }
        // Quem confirmou (o Pronto do organizador e o Vou do atleta): a mesma leitura nas duas superfícies.
        assertEquals(WEB, allowedOrigin("$game/attendance/roster", "GET", WEB))
        assertEquals(LINKS, allowedOrigin("$game/attendance/roster", "GET", LINKS))
        // A soma é de origens, não de métodos de outra rota: a leitura do jogo não vira escrita.
        assertEquals("", allowedOrigin(game, "PUT", WEB))
        assertEquals("", allowedOrigin(game, "PUT", LINKS))
        assertEquals("", allowedOrigin("$group/whatsapp-binding", "PATCH", WEB))
        assertEquals("", allowedOrigin("$game/attendance/roster", "POST", WEB))
        // Convite segue só nos apps.
        listOf("$group/invite" to "POST").forEach { (path, method) ->
            assertEquals("", allowedOrigin(path, method, LINKS), "$method $path")
            assertEquals("", allowedOrigin(path, method, WEB), "$method $path")
        }
    }

    @Test
    fun `the organizer on the web waits for the group approval, sends the list himself, and sees who confirmed`() {
        val weekday = LocalDate.now(zone).plusDays(2).dayOfWeek
        assertEquals(200, fromOrigin(WEB, "ana", "PUT", "/api/session", "{}").statusCode())
        val created = fromOrigin(WEB, "ana", "POST", "/api/onboarding/group-and-game", draft(weekday.name))
        assertEquals(201, created.statusCode(), created.body())
        val group = json.readTree(created.body())["group"]["id"].stringValue()
        val game = json.readTree(created.body())["game"]["id"].stringValue()
        val binding = "/api/groups/$group/whatsapp-binding"

        // Fatia 4, Lista no grupo: o grupo pede aprovação (202), a volta à página lê a espera, e o "conferir" repete o PUT.
        assertEquals(false, json.readTree(fromOrigin(WEB, "ana", "GET", binding).body())["bound"].booleanValue())
        directory.member = false
        val waiting = fromOrigin(WEB, "ana", "PUT", binding, """{"inviteLink":"$INVITE"}""")
        assertEquals(202, waiting.statusCode(), waiting.body())
        assertEquals("PENDING_APPROVAL", json.readTree(waiting.body())["status"].stringValue())
        val pending = json.readTree(fromOrigin(WEB, "ana", "GET", binding).body())
        assertEquals("PENDING_APPROVAL", pending["status"].stringValue())
        assertEquals(INVITE, pending["inviteLink"].stringValue())
        assertEquals(0, count("SELECT count(*) FROM notification_whatsapp_group_queue"))

        // "Eu mando a lista": o texto com a lista do jogo e os três botões do lembrete como links, sem entregar nada.
        val request = UUID.randomUUID()
        val shared = fromOrigin(WEB, "ana", "POST", "/api/groups/$group/games/$game/whatsapp-share", """{"requestId":"$request"}""")
        assertEquals(200, shared.statusCode(), shared.body())
        val code = text("SELECT code FROM notification_attendance_links")
        val confirm = "$LINKS/attendance/$code"
        val sharedText = json.readTree(shared.body())["text"].stringValue()
        assertTrue(sharedText.startsWith("*Lista do Vôlei da semana*\n📅 *Jogo:* "), sharedText)
        assertTrue(Regex("Confirmados:\\*\n1\\. Ana Souza\n2\\.\n").containsMatchIn(sharedText), sharedText)
        assertTrue(
            sharedText.endsWith(
                "\n\n😍 Vou, me confirma!\n$confirm\n\n😢 Não conseguirei ir!\n$confirm?saqz_intent=decline\n\n👥 Chamar convidado\n$GUEST$code",
            ),
            sharedText,
        )
        assertEquals(confirm, json.readTree(shared.body())["confirmUrl"].stringValue())
        assertEquals(0, count("SELECT count(*) FROM group_notifications"))
        assertEquals(0, count("SELECT count(*) FROM notification_whatsapp_group_queue"))
        // O mesmo toque repetido devolve o mesmo código.
        val again = fromOrigin(WEB, "ana", "POST", "/api/groups/$group/games/$game/whatsapp-share", """{"requestId":"$request"}""")
        assertEquals(sharedText, json.readTree(again.body())["text"].stringValue())
        assertEquals(1, count("SELECT count(*) FROM notification_attendance_links"))

        // Aprovaram: o "Já aprovaram, conferir" vincula e a lista sai na hora pela fila do grupo.
        directory.member = true
        val linked = fromOrigin(WEB, "ana", "PUT", binding, """{"inviteLink":"$INVITE"}""")
        assertEquals(200, linked.statusCode(), linked.body())
        assertEquals(true, json.readTree(linked.body())["listSent"].booleanValue())
        assertEquals("ACTIVE", json.readTree(fromOrigin(WEB, "ana", "GET", binding).body())["status"].stringValue())
        assertEquals(1, count("SELECT count(*) FROM notification_whatsapp_group_queue"))
        // Com o grupo do WhatsApp ligado, o texto do "Eu mando" continua sem ir ao grupo: a fila tem só a lista do vínculo.
        val afterLink = fromOrigin(WEB, "ana", "POST", "/api/groups/$group/games/$game/whatsapp-share", """{"requestId":"${UUID.randomUUID()}"}""")
        assertEquals(200, afterLink.statusCode(), afterLink.body())
        assertEquals(1, count("SELECT count(*) FROM notification_whatsapp_group_queue"))
        assertEquals(3, count("SELECT count(*) FROM notification_attendance_links"))

        // O atleta novo entra pelo Vou do texto que o organizador mandou e fica confirmado.
        assertEquals(200, fromLinks("bia", "PUT", "/api/session", "{}").statusCode())
        assertEquals(200, fromLinks("bia", "PATCH", "/api/session/profile", """{"phone":"11977776666"}""").statusCode())
        val joined = fromLinks("bia", "POST", "/api/invites/redeem", """{"code":"$code"}""")
        assertEquals("JOINED", json.readTree(joined.body())["status"].stringValue(), joined.body())
        val vou = fromLinks(
            "bia", "PUT", "/api/groups/$group/games/$game/attendance",
            """{"requestId":"${UUID.randomUUID()}","intent":"CONFIRM"}""",
        )
        assertEquals("CONFIRMED", json.readTree(vou.body())["attendance"]["status"].stringValue(), vou.body())

        // Pronto: o organizador vê quem confirmou e deixa o WhatsApp dele para os avisos.
        val roster = json.readTree(fromOrigin(WEB, "ana", "GET", "/api/groups/$group/games/$game/attendance/roster").body())
        val confirmed = roster["confirmed"]
        assertEquals(listOf("Ana Souza", "Bia Lima"), (0 until confirmed.size()).map { confirmed[it]["displayName"].stringValue() })
        val phone = fromOrigin(WEB, "ana", "PATCH", "/api/session/profile", """{"phone":"11966665555"}""")
        assertEquals(200, phone.statusCode(), phone.body())
        assertEquals("+5511966665555", json.readTree(phone.body())["user"]["phone"].stringValue())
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
        /** O "Chamar convidado" abre o formulário do jogo no site do Saqz (não na página de links). */
        private const val GUEST = "https://saqz.app/criar/jogo/?convidado="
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
