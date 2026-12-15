package br.com.saqz.bootstrap

import br.com.saqz.access.application.admin.PlatformAdminLookup
import br.com.saqz.access.application.admin.PlatformAdminView
import br.com.saqz.bootstrap.configuration.IdentitySecurityConfiguration
import br.com.saqz.identity.application.TokenVerification
import br.com.saqz.identity.application.VerifyRequestIdentity
import br.com.saqz.sharedkernel.RequestIdentity
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(AdminWebCorsIntegrationTest.CorsTestConfiguration::class)
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "saqz.firebase.emulator.enabled=true",
        "saqz.adminweb.origins=http://127.0.0.1:8123",
        "saqz.links.origins=http://127.0.0.1:8124",
    ],
)
class AdminWebCorsIntegrationTest {
    @Test
    fun `receivables rollout permits browser reads and writes only from configured origins`() {
        val origin = "http://127.0.0.1:8123"
        val paths = listOf("/admin/receivables/rollout", "/admin/receivables/rollout/users/${UUID.randomUUID()}")
        for (path in paths) {
            for (method in listOf("GET", "PUT")) {
                val response = options(path, origin, method)
                assertEquals(200, response.statusCode(), "$method $path")
                assertEquals(origin, response.headers().firstValue("Access-Control-Allow-Origin").orElse(""))
                assertEquals(403, options(path, "https://malicioso.example", method).statusCode())
            }
            assertEquals(403, options(path, origin, "DELETE").statusCode())
        }
        assertEquals(403, options("/admin/me", origin, "PUT").statusCode())
        assertEquals(403, options("/admin/receivables/fees", origin, "PUT").statusCode())
    }

    @Test
    fun `onboarding permits only explicit session writes from configured web origin`() {
        listOf(
            "/api/session" to "PUT",
            "/api/session/profile" to "PATCH",
            "/api/session/app-link" to "POST",
            "/api/session/app-link/redeem" to "POST",
            "/api/session/onboarding" to "GET",
            "/api/session/onboarding" to "PUT",
            "/subscriptions/trial" to "GET",
        ).forEach { (path, method) ->
            val response = options(path, "http://127.0.0.1:8123", method)
            assertEquals(200, response.statusCode(), "$method $path")
            assertEquals("http://127.0.0.1:8123", response.headers().firstValue("Access-Control-Allow-Origin").orElse(""))
            assertEquals(403, options(path, "https://malicioso.example", method).statusCode())
        }
        assertEquals(403, options("/api/session", "http://127.0.0.1:8123", "DELETE").statusCode())
        assertEquals("", options("/api/groups", "http://127.0.0.1:8123", "POST").headers().firstValue("Access-Control-Allow-Origin").orElse(""))
    }

    @Test
    fun `web onboarding writes group and game and reads only them from configured web origin`() {
        val origin = "http://127.0.0.1:8123"
        val groupId = UUID.randomUUID()
        listOf(
            "/api/email-verification/request" to "POST",
            "/api/onboarding/group-and-game" to "POST",
            "/api/places/availability" to "GET",
            "/api/places/autocomplete" to "GET",
            "/api/places/details" to "GET",
            "/api/groups/$groupId" to "GET",
            "/api/groups/$groupId/games/${UUID.randomUUID()}" to "GET",
        ).forEach { (path, method) ->
            val response = options(path, origin, method)
            assertEquals(200, response.statusCode(), "$method $path")
            assertEquals(origin, response.headers().firstValue("Access-Control-Allow-Origin").orElse(""))
            assertEquals(403, options(path, "https://malicioso.example", method).statusCode())
        }
        assertEquals(403, options("/api/email-verification/request", origin, "GET").statusCode())
        assertEquals(403, options("/api/onboarding/group-and-game", origin, "PUT").statusCode())
        assertEquals(403, options("/api/places/autocomplete", origin, "POST").statusCode())
        assertEquals(403, options("/api/places/autocomplete", "http://127.0.0.1:8124", "GET").statusCode())
        assertEquals(403, options("/api/groups/$groupId", origin, "PATCH").statusCode())
        assertEquals(403, options("/api/groups/$groupId", origin, "DELETE").statusCode())
        assertEquals(403, options("/api/groups/$groupId/games/${UUID.randomUUID()}", origin, "PUT").statusCode())
        listOf("/api/groups/$groupId/games", "/api/groups/$groupId/members").forEach { path ->
            assertEquals("", options(path, origin, "POST").headers().firstValue("Access-Control-Allow-Origin").orElse(""), path)
        }
    }

    @Test
    fun `lista no grupo e pronto do organizador saem so do painel, sem metodo a mais`() {
        val web = "http://127.0.0.1:8123"
        val links = "http://127.0.0.1:8124"
        val group = "/api/groups/${UUID.randomUUID()}"
        val game = "$group/games/${UUID.randomUUID()}"
        listOf(
            "$group/games" to "GET",
            "$group/whatsapp-binding" to "GET",
            "$group/whatsapp-binding" to "PUT",
            "$game/whatsapp-share" to "POST",
            "/api/attendance-links/resolve" to "POST",
            "$game/attendance" to "GET",
            "$game/attendance/guests" to "POST",
            "/api/receivables/settle-links/0123456789abcdef" to "GET",
            "/api/receivables/groups/${UUID.randomUUID()}/me" to "GET",
            "/api/receivables/groups/${UUID.randomUUID()}/payment-codes" to "POST",
            "/api/receivables/payment-codes/${UUID.randomUUID()}" to "GET",
            "/api/receivables/me/document" to "PUT",
            "$game/attendance/roster" to "GET",
            "/api/session/profile" to "PATCH",
        ).forEach { (path, method) ->
            val response = options(path, web, method)
            assertEquals(200, response.statusCode(), "$method $path")
            assertEquals(web, response.headers().firstValue("Access-Control-Allow-Origin").orElse(""), "$method $path")
            assertEquals(403, options(path, "https://malicioso.example", method).statusCode(), "$method $path")
        }
        assertEquals(403, options("$game/attendance/guests", links, "POST").statusCode())
        assertEquals(403, options("$game/attendance/guests", web, "DELETE").statusCode())
        assertEquals(403, options("/api/receivables/me/document", links, "PUT").statusCode())
        assertEquals(403, options("/api/receivables/me/document", web, "GET").statusCode())
        // O vínculo não ganha o liga/desliga do app, e o "Eu mando" e quem confirmou não ganham escrita.
        assertEquals(403, options("$group/whatsapp-binding", web, "PATCH").statusCode())
        assertEquals(403, options("$group/whatsapp-binding", web, "DELETE").statusCode())
        assertEquals(403, options("$game/whatsapp-share", web, "GET").statusCode())
        assertEquals(403, options("$game/attendance/roster", web, "PUT").statusCode())
        assertEquals(403, options("$group/games", web, "POST").statusCode())
        // A página de links não ganha nada do organizador; a leitura de quem confirmou ela já tinha, com o mesmo método.
        assertEquals(403, options("$group/whatsapp-binding", links, "GET").statusCode())
        assertEquals(403, options("$group/whatsapp-binding", links, "PUT").statusCode())
        assertEquals(403, options("$game/whatsapp-share", links, "POST").statusCode())
        assertEquals(403, options("$group/games", links, "GET").statusCode())
        assertEquals(403, options("$game/attendance/roster", links, "PUT").statusCode())

        val source = IdentitySecurityConfiguration().corsConfigurationSource("https://saqz.app", "https://links.saqz.app")
        fun rule(path: String) = source.getCorsConfiguration(MockHttpServletRequest("OPTIONS", path))
        assertEquals(listOf("https://saqz.app"), rule("/api/groups/g/whatsapp-binding")?.allowedOrigins)
        assertEquals(listOf("GET", "OPTIONS", "PUT"), rule("/api/groups/g/whatsapp-binding")?.allowedMethods?.sorted())
        assertEquals(listOf("https://saqz.app"), rule("/api/groups/g/games/j/whatsapp-share")?.allowedOrigins)
        assertEquals(listOf("https://links.saqz.app", "https://saqz.app"), rule("/api/groups/g/games/j/attendance/roster")?.allowedOrigins?.sorted())
        assertEquals(listOf("GET", "OPTIONS"), rule("/api/groups/g/games/j/attendance/roster")?.allowedMethods?.sorted())
    }

    @Test
    fun `rotas das duas superficies aceitam o painel e a pagina de links numa regra so`() {
        val game = "/api/groups/${UUID.randomUUID()}/games/${UUID.randomUUID()}"
        listOf("/api/email-verification/request" to "POST", game to "GET").forEach { (path, method) ->
            listOf("http://127.0.0.1:8123", "http://127.0.0.1:8124").forEach { origin ->
                val response = options(path, origin, method)
                assertEquals(200, response.statusCode(), "$origin $method $path")
                assertEquals(origin, response.headers().firstValue("Access-Control-Allow-Origin").orElse(""), "$origin $method $path")
            }
        }
        // A página de links não ganha a gravação do organizador nem a leitura do grupo.
        assertEquals(403, options("/api/onboarding/group-and-game", "http://127.0.0.1:8124", "POST").statusCode())
        assertEquals(403, options("/api/groups/${UUID.randomUUID()}", "http://127.0.0.1:8124", "GET").statusCode())

        val source = IdentitySecurityConfiguration().corsConfigurationSource("https://saqz.app", "https://links.saqz.app")
        listOf("/api/email-verification/request", "/api/groups/g/games/j", "/api/session", "/api/session/profile").forEach { path ->
            val configuration = source.getCorsConfiguration(MockHttpServletRequest("OPTIONS", path))
            assertEquals(listOf("https://links.saqz.app", "https://saqz.app"), configuration?.allowedOrigins?.sorted(), path)
        }
        assertEquals(listOf("https://saqz.app"), source.getCorsConfiguration(MockHttpServletRequest("OPTIONS", "/api/onboarding/group-and-game"))?.allowedOrigins)
        assertEquals(listOf("https://links.saqz.app"), source.getCorsConfiguration(MockHttpServletRequest("OPTIONS", "/api/invites/redeem"))?.allowedOrigins)
    }

    @Test
    fun `pagina de links alcanca so o Vou do atleta`() {
        val links = "http://127.0.0.1:8124"
        val game = "/api/groups/${UUID.randomUUID()}/games/${UUID.randomUUID()}"
        listOf(
            "/api/session" to "PUT",
            "/api/session/profile" to "PATCH",
            "/api/email-verification/request" to "POST",
            "/api/attendance-links/resolve" to "POST",
            "/api/invites/preview" to "POST",
            "/api/invites/redeem" to "POST",
            game to "GET",
            "$game/attendance" to "GET",
            "$game/attendance" to "PUT",
            "$game/attendance/roster" to "GET",
        ).forEach { (path, method) ->
            val response = options(path, links, method)
            assertEquals(200, response.statusCode(), "$method $path")
            assertEquals(links, response.headers().firstValue("Access-Control-Allow-Origin").orElse(""), "$method $path")
            assertEquals(403, options(path, "https://malicioso.example", method).statusCode(), "$method $path")
        }
        // Métodos e rotas fora do fluxo ficam fechados para a página de links.
        assertEquals(403, options("$game/attendance", links, "DELETE").statusCode())
        assertEquals(403, options(game, links, "PUT").statusCode())
        assertEquals(403, options("/api/session", links, "DELETE").statusCode())
        assertEquals(403, options("/api/session/app-link", links, "POST").statusCode())
        assertEquals(403, options("/admin/me", links, "GET").statusCode())
        assertEquals(403, options("/subscriptions/trial", links, "GET").statusCode())
        assertEquals("", options("$game/attendance/override", links, "POST").headers().firstValue("Access-Control-Allow-Origin").orElse(""))
        assertEquals("", options("/api/groups", links, "GET").headers().firstValue("Access-Control-Allow-Origin").orElse(""))
        // E o painel não ganha as rotas do atleta: só a sessão, a confirmação de e-mail e a leitura do jogo são das duas.
        assertEquals(403, options("/api/invites/redeem", "http://127.0.0.1:8123", "POST").statusCode())
        assertEquals(403, options("$game/attendance", "http://127.0.0.1:8123", "PUT").statusCode())
    }

    @Test
    fun `so a pagina de links configurada registra a sessao e as rotas do atleta`() {
        val source = IdentitySecurityConfiguration().corsConfigurationSource("", "https://links.saqz.app")

        listOf("/api/session", "/api/session/profile", "/api/invites/redeem", "/api/attendance-links/resolve").forEach { path ->
            val configuration = source.getCorsConfiguration(MockHttpServletRequest("OPTIONS", path))
            assertEquals(listOf("https://links.saqz.app"), configuration?.allowedOrigins, path)
        }
        listOf("/admin/me", "/plans", "/subscriptions", "/api/session/app-link").forEach { path ->
            assertNull(source.getCorsConfiguration(MockHttpServletRequest("OPTIONS", path)), path)
        }
    }

    @Test
    fun `app link issue requires bearer and marks secret response as non cacheable`() {
        val response = client.send(
            HttpRequest.newBuilder(URI.create("http://localhost:$port/api/session/app-link"))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

        assertEquals(401, response.statusCode())
        assertEquals("no-store, max-age=0", response.headers().firstValue("Cache-Control").orElse(""))
        assertEquals("no-cache", response.headers().firstValue("Pragma").orElse(""))
    }

    @Test
    fun `onboarding completion routes require bearer`() {
        listOf("GET", "PUT").forEach { method ->
            val response = client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:$port/api/session/onboarding"))
                    .method(method, HttpRequest.BodyPublishers.noBody())
                    .build(),
                HttpResponse.BodyHandlers.ofString(),
            )
            assertEquals(401, response.statusCode(), method)
        }
    }

    @LocalServerPort
    private var port: Int = 0

    private val client: HttpClient = HttpClient.newHttpClient()

    @Test
    fun `preflight de origem liberada passa sem bearer e devolve os cabecalhos`() {
        val response = options("/admin/me", origin = "http://127.0.0.1:8123")

        assertEquals(200, response.statusCode())
        assertEquals(
            "http://127.0.0.1:8123",
            response.headers().firstValue("Access-Control-Allow-Origin").orElse(""),
        )
    }

    @Test
    fun `preflight de origem desconhecida e recusado`() {
        val response = options("/admin/me", origin = "https://malicioso.example")

        assertEquals(403, response.statusCode())
    }

    @Test
    fun `requisicao real de origem liberada carrega o cabecalho de resposta`() {
        val request = HttpRequest.newBuilder(URI.create("http://localhost:$port/admin/me"))
            .GET()
            .header("Origin", "http://127.0.0.1:8123")
            .header("Authorization", "Bearer admin-token")
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())

        assertEquals(200, response.statusCode())
        assertEquals(
            "http://127.0.0.1:8123",
            response.headers().firstValue("Access-Control-Allow-Origin").orElse(""),
        )
    }

    @Test
    fun `preflight do checkout passa sem bearer nos paths de assinatura`() {
        listOf("/subscriptions" to "POST", "/subscriptions/me/receipts" to "GET", "/subscriptions/checkout-login" to "POST", "/coupons/validate" to "POST")
            .forEach { (path, method) ->
                val response = options(path, origin = "http://127.0.0.1:8123", requestMethod = method)

                assertEquals(200, response.statusCode(), "preflight de $path")
                assertEquals(
                    "http://127.0.0.1:8123",
                    response.headers().firstValue("Access-Control-Allow-Origin").orElse(""),
                    "header de $path",
                )
            }
    }

    @Test
    fun `preflight do catalogo de planos passa sem bearer`() {
        val response = options("/plans", origin = "http://127.0.0.1:8123")

        assertEquals(200, response.statusCode())
        assertEquals(
            "http://127.0.0.1:8123",
            response.headers().firstValue("Access-Control-Allow-Origin").orElse(""),
        )
    }

    @Test
    fun `preflight fora das superficies web nao libera a origem`() {
        // Sem config registrada o Spring não devolve 403 — devolve a resposta sem o header
        // Allow-Origin, e é a ausência dele que faz o browser bloquear a chamada.
        val response = options("/groups", origin = "http://127.0.0.1:8123")

        assertEquals(
            "",
            response.headers().firstValue("Access-Control-Allow-Origin").orElse(""),
        )
    }

    @Test
    fun `property vazia nao registra cors para nenhum path`() {
        val source = IdentitySecurityConfiguration().corsConfigurationSource("", "")

        listOf("/admin/me", "/plans", "/subscriptions", "/api/session", "/api/invites/redeem").forEach { path ->
            assertNull(source.getCorsConfiguration(MockHttpServletRequest("OPTIONS", path)), path)
        }
    }

    private fun options(path: String, origin: String, requestMethod: String = "GET"): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI.create("http://localhost:$port$path"))
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
            .header("Origin", origin)
            .header("Access-Control-Request-Method", requestMethod)
            .header("Access-Control-Request-Headers", "Authorization,Content-Type")
            .build()
        return client.send(request, HttpResponse.BodyHandlers.ofString())
    }

    @TestConfiguration(proxyBeanMethods = false)
    class CorsTestConfiguration {
        @Bean
        @Primary
        fun corsVerifier(): VerifyRequestIdentity = VerifyRequestIdentity {
            when (it.value) {
                "admin-token" -> TokenVerification.Verified(RequestIdentity("admin-subject", "admin@saqz.test", true))
                else -> TokenVerification.Rejected
            }
        }

        @Bean
        fun corsLookup(): PlatformAdminLookup = PlatformAdminLookup { subject ->
            if (subject == "admin-subject") PlatformAdminView(UUID.randomUUID(), "admin@saqz.test", "Ana Admin") else null
        }

        @Bean
        fun corsMeController(lookup: PlatformAdminLookup) =
            br.com.saqz.access.adapter.input.http.PlatformAdminMeController(lookup)
    }
}
