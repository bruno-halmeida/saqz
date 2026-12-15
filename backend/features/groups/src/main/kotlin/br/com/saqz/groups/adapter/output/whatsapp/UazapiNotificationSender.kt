package br.com.saqz.groups.adapter.output.whatsapp

import br.com.saqz.groups.application.communication.*
import com.uazapi.sdk.UazapiClient
import com.uazapi.sdk.exception.RateLimitException
import com.uazapi.sdk.exception.UazapiApiException
import com.uazapi.sdk.exception.UazapiConnectionException
import com.uazapi.sdk.message.MediaMessage
import com.uazapi.sdk.message.MediaType
import com.uazapi.sdk.message.MenuMessage
import com.uazapi.sdk.message.MenuType
import com.uazapi.sdk.message.TextMessage

class UazapiNotificationSender(private val client: UazapiClient) : NotificationWhatsAppSender {
    override fun send(message: WhatsAppNotification): WhatsAppDelivery {
        if (!Regex("\\+?[1-9][0-9]{7,14}").matches(message.phone)) return WhatsAppDelivery.Failed
        val phone = message.phone.removePrefix("+")
        val track = message.trackId ?: "notification-${message.notificationId}"
        return try {
            val button = message.button
            if (button == null) sendBody(phone, message.body, track, message.imageUrl)
            else try {
                val menu = MenuMessage.builder(phone, MenuType.BUTTON, message.body, listOf(button.choice()))
                    .trackSource("saqz").trackId(track).asyncSend(false)
                message.imageUrl?.let(menu::imageButton)
                client.messages().sendMenu(menu.build())
            } catch (error: UazapiApiException) {
                // Se só o botão for recusado, manter a arte e colocar o link na legenda.
                if (error.statusCode() !in UNSUPPORTED_FORMAT) throw error
                if (button.copy) {
                    // Botão de copiar vira o texto sozinho e a chave em balão separado: o atleta copia sem pegar o resto.
                    sendBody(phone, message.body, track, message.imageUrl)
                    sendText(phone, button.url, "$track-pix")
                } else sendBody(phone, "${message.body}\n\n${button.label}: ${button.url}", track, message.imageUrl)
            }
            // A segunda mensagem é só o copia e cola. Falha nela não reenvia a primeira (fica no log do Uazapi).
            message.followUp?.let { code -> runCatching { sendText(phone, code, "$track-pix") } }
            WhatsAppDelivery.Accepted
        } catch (error: RateLimitException) {
            WhatsAppDelivery.Retry((error.retryAfterSeconds() ?: 60).coerceAtLeast(60))
        } catch (error: UazapiApiException) {
            if (error.statusCode() >= 500 || error.statusCode() in RETRYABLE_4XX) WhatsAppDelivery.Retry() else WhatsAppDelivery.Failed
        } catch (_: UazapiConnectionException) {
            WhatsAppDelivery.Retry()
        }
    }

    private fun sendBody(phone: String, body: String, track: String, imageUrl: String?) {
        if (!imageUrl.isNullOrBlank()) {
            try {
                client.messages().sendMedia(MediaMessage.builder(phone, MediaType.IMAGE, imageUrl).text(body)
                    .trackSource("saqz").trackId(track).asyncSend(false).build())
                return
            } catch (error: UazapiApiException) {
                if (error.statusCode() !in UNSUPPORTED_FORMAT) throw error
            }
        }
        sendText(phone, body, track)
    }

    private fun sendText(phone: String, body: String, track: String) {
        client.messages().sendText(TextMessage.builder(phone, body).trackSource("saqz").trackId(track)
            .linkPreview(false).asyncSend(false).build())
    }
}

/** 408 e 401/403 (token da instância errado ou trocado) tentam de novo: a mensagem sai quando o token é corrigido. */
internal val RETRYABLE_4XX = setOf(401, 403, 408)
private val UNSUPPORTED_FORMAT = setOf(400, 404, 415, 422)
