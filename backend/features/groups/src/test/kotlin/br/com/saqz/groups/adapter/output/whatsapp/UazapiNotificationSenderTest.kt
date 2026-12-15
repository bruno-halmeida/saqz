package br.com.saqz.groups.adapter.output.whatsapp

import br.com.saqz.groups.application.communication.*
import com.fasterxml.jackson.databind.ObjectMapper
import com.sun.net.httpserver.HttpServer
import com.uazapi.sdk.UazapiClient
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.time.Duration
import kotlin.test.*

class UazapiNotificationSenderTest {
    @Test fun `sends individual text with stable tracking and instance authentication`() = server { server ->
        var path = ""
        var token = ""
        var body = ""
        server.createContext("/") { exchange ->
            path = exchange.requestURI.path
            token = exchange.requestHeaders.getFirst("token")
            body = exchange.requestBody.bufferedReader().readText()
            exchange.sendResponseHeaders(200, 2)
            exchange.responseBody.use { it.write("{}".toByteArray()) }
        }
        client(server).use { client ->
            assertEquals(WhatsAppDelivery.Accepted, UazapiNotificationSender(client).send(message))
        }
        assertEquals("/send/text", path)
        assertEquals("test-instance-token", token)
        val payload = ObjectMapper().readTree(body)
        assertEquals("5511999999999", payload["number"].asText())
        assertEquals(message.body, payload["text"].asText())
        assertEquals("notification-42", payload["track_id"].asText())
        assertFalse(payload["linkPreview"].asBoolean())
        assertFalse(payload["async"].asBoolean())
    }

    @Test fun `convite de mensalistas leva o proprio track id`() = server { server ->
        var body = ""
        server.createContext("/") { exchange ->
            body = exchange.requestBody.bufferedReader().readText()
            exchange.sendResponseHeaders(200, 2)
            exchange.responseBody.use { it.write("{}".toByteArray()) }
        }
        client(server).use { client ->
            UazapiNotificationSender(client).send(message.copy(trackId = "monthly-invite-abc"))
        }
        assertEquals("monthly-invite-abc", ObjectMapper().readTree(body)["track_id"].asText())
    }

    @Test fun `a link button with image goes as a menu with the image on top`() = server { server ->
        val calls = record(server)
        client(server).use { client ->
            assertEquals(WhatsAppDelivery.Accepted, UazapiNotificationSender(client).send(accountMessage))
        }
        assertEquals(listOf("/send/menu"), calls.map { it.path })
        val payload = calls.single().json
        assertEquals("5511999999999", payload["number"].asText())
        assertEquals("button", payload["type"].asText().lowercase())
        assertEquals(accountMessage.body, payload["text"].asText())
        assertEquals(listOf("Abrir no Saqz|https://api.saqz.app/phone/confirm/code"), payload["choices"].map { it.asText() })
        assertEquals("https://links.saqz.app/assets/whatsapp-conta-v1.jpg", payload["imageButton"].asText())
        assertEquals("notification-42", payload["track_id"].asText())
        assertFalse(payload["text"].asText().contains("https://"))
    }

    @Test fun `a button without image keeps the menu with no image on top`() = server { server ->
        val calls = record(server)
        client(server).use { client ->
            assertEquals(WhatsAppDelivery.Accepted, UazapiNotificationSender(client).send(accountMessage.copy(imageUrl = null)))
        }
        assertFalse(calls.single().json.hasNonNull("imageButton"))
    }

    @Test fun `a copy button goes as a copy choice and the key stays out of the text`() = server { server ->
        val calls = record(server)
        client(server).use { client ->
            assertEquals(WhatsAppDelivery.Accepted, UazapiNotificationSender(client).send(pixMessage))
        }
        val payload = calls.single().json
        assertEquals(listOf("Copiar chave Pix|copy:$pixKey"), payload["choices"].map { it.asText() })
        assertFalse(payload["text"].asText().contains(pixKey))
    }

    @Test fun `a refused account menu keeps the image and puts the link in the caption`() {
        for (status in listOf(400, 404, 415, 422)) server { server ->
            val calls = record(server, refuse = status)
            client(server).use { client ->
                assertEquals(WhatsAppDelivery.Accepted, UazapiNotificationSender(client).send(accountMessage), "HTTP $status")
            }
            assertEquals(listOf("/send/menu", "/send/media"), calls.map { it.path }, "HTTP $status")
            assertEquals(accountMessage.imageUrl, calls[1].json["file"].asText())
            assertEquals("${accountMessage.body}\n\nAbrir no Saqz: https://api.saqz.app/phone/confirm/code", calls[1].json["text"].asText())
            assertEquals("notification-42", calls[1].json["track_id"].asText())
        }
    }

    @Test fun `refusal of both the menu and the image retains the confirmation link as text`() = server { server ->
        val calls = record(server) { path -> if (path == "/send/text") 200 else 415 }
        client(server).use { client ->
            assertEquals(WhatsAppDelivery.Accepted, UazapiNotificationSender(client).send(accountMessage))
        }
        assertEquals(listOf("/send/menu", "/send/media", "/send/text"), calls.map { it.path })
        assertTrue(calls.last().json["text"].asText().endsWith(accountMessage.button!!.url))
    }

    @Test fun `a copy menu refused for good sends the text and the Pix key as a separate balloon, in that order`() = server { server ->
        val calls = record(server, refuse = 400)
        client(server).use { client ->
            assertEquals(WhatsAppDelivery.Accepted, UazapiNotificationSender(client).send(pixMessage))
        }
        assertEquals(listOf("/send/menu", "/send/text", "/send/text"), calls.map { it.path })
        assertEquals(pixMessage.body, calls[1].json["text"].asText())
        assertEquals("notification-42", calls[1].json["track_id"].asText())
        assertEquals(pixKey, calls[2].json["text"].asText())
        assertEquals("notification-42-pix", calls[2].json["track_id"].asText())
        assertFalse(calls[1].json["text"].asText().contains(pixKey))
    }

    @Test fun `a copy menu fallback whose first balloon fails never sends the key`() = server { server ->
        val calls = record(server) { path -> if (path == "/send/menu") 400 else 503 }
        client(server).use { client ->
            assertEquals(WhatsAppDelivery.Retry(), UazapiNotificationSender(client).send(pixMessage))
        }
        assertEquals(listOf("/send/menu", "/send/text"), calls.map { it.path })
    }

    @Test fun `a menu that fails for a transient reason retries and never falls back to text`() {
        for (status in listOf(401, 408, 500, 503)) server { server ->
            val calls = record(server, refuse = status)
            client(server).use { client ->
                assertEquals(WhatsAppDelivery.Retry(), UazapiNotificationSender(client).send(accountMessage), "HTTP $status")
            }
            assertEquals(listOf("/send/menu"), calls.map { it.path }, "HTTP $status")
        }
    }

    @Test fun `the Pix copy and paste of a payment still goes as the second message after the menu`() = server { server ->
        val calls = record(server)
        client(server).use { client ->
            val message = WhatsAppNotification(42, "+5511999999999", "Pague aqui", button = WhatsAppGroupButton("Pagar meu jogo", "https://saqz.app/criar/jogo/?acerto=xxxx"), followUp = "000201...")
            assertEquals(WhatsAppDelivery.Accepted, UazapiNotificationSender(client).send(message))
        }
        assertEquals(listOf("/send/menu", "/send/text"), calls.map { it.path })
        assertEquals("000201...", calls[1].json["text"].asText())
        assertEquals("notification-42-pix", calls[1].json["track_id"].asText())
    }

    @Test fun `rate limit preserves provider minimum delay`() = server { server ->
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Retry-After", "7200")
            exchange.sendResponseHeaders(429, 2)
            exchange.responseBody.use { it.write("{}".toByteArray()) }
        }
        client(server).use { assertEquals(WhatsAppDelivery.Retry(7200), UazapiNotificationSender(it).send(message)) }
    }

    @Test fun `HTTP failure classification distinguishes permanent and transient errors`() {
        for (status in listOf(400, 401, 403, 404, 408, 500, 503)) server { server ->
            server.createContext("/") { exchange ->
                exchange.sendResponseHeaders(status, 2)
                exchange.responseBody.use { it.write("{}".toByteArray()) }
            }
            val expected = if (status in setOf(401, 403, 408) || status >= 500) WhatsAppDelivery.Retry() else WhatsAppDelivery.Failed
            client(server).use { assertEquals(expected, UazapiNotificationSender(it).send(message), "HTTP $status") }
        }
    }

    @Test fun `invalid phone never reaches provider and network failure is retryable`() = server { server ->
        client(server).use { client ->
            assertEquals(WhatsAppDelivery.Failed, UazapiNotificationSender(client).send(message.copy(phone = "group@g.us")))
            server.stop(0)
            assertEquals(WhatsAppDelivery.Retry(), UazapiNotificationSender(client).send(message))
        }
    }

    private val message = WhatsAppNotification(42, "+5511999999999", "Saqz: confirme sua presença.")
    private val pixKey = "quadra@example.invalid"
    private val accountMessage = WhatsAppNotification(
        42, "+5511999999999", "Toque em *Abrir no Saqz*. Na próxima tela, toque em *Confirmar conta*.",
        button = WhatsAppGroupButton("Abrir no Saqz", "https://api.saqz.app/phone/confirm/code"),
        imageUrl = "https://links.saqz.app/assets/whatsapp-conta-v1.jpg",
    )
    private val pixMessage = WhatsAppNotification(
        42, "+5511999999999", "📅 *Jogo:* sábado, 19/12 às 19:00", button = WhatsAppGroupButton("Copiar chave Pix", pixKey, copy = true),
    )

    private class Call(val path: String, val json: com.fasterxml.jackson.databind.JsonNode)

    /** Registra cada chamada; [refuse] recusa só o menu com esse status, e [status] decide por caminho. */
    private fun record(server: HttpServer, refuse: Int? = null, status: (String) -> Int = { path -> if (path == "/send/menu" && refuse != null) refuse else 200 }): MutableList<Call> {
        val calls = mutableListOf<Call>()
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            calls += Call(path, ObjectMapper().readTree(exchange.requestBody.bufferedReader().readText()))
            exchange.sendResponseHeaders(status(path), 2)
            exchange.responseBody.use { it.write("{}".toByteArray()) }
        }
        return calls
    }
    private fun client(server: HttpServer) = UazapiClient.builder()
        .baseUrl("http://127.0.0.1:${server.address.port}").token("test-instance-token")
        .connectTimeout(Duration.ofSeconds(1)).readTimeout(Duration.ofSeconds(1)).build()
    private fun server(block: (HttpServer) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        try { block(server) } finally { server.stop(0) }
    }
}
