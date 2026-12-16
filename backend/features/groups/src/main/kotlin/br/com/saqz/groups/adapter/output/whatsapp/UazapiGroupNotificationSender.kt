package br.com.saqz.groups.adapter.output.whatsapp

import br.com.saqz.groups.application.communication.NotificationWhatsAppGroupSender
import br.com.saqz.groups.application.communication.WhatsAppDelivery
import br.com.saqz.groups.application.communication.WhatsAppGroupButton
import br.com.saqz.groups.application.communication.WhatsAppTeamLineup
import com.uazapi.sdk.UazapiClient
import com.uazapi.sdk.exception.RateLimitException
import com.uazapi.sdk.exception.UazapiApiException
import com.uazapi.sdk.exception.UazapiConnectionException
import com.uazapi.sdk.message.MediaMessage
import com.uazapi.sdk.message.MediaType
import com.uazapi.sdk.message.MenuMessage
import com.uazapi.sdk.message.MenuType
import com.uazapi.sdk.message.TextMessage
import java.util.Base64
import java.util.UUID

/**
 * Entrega ao grupo por `/send/text`; com botões (lembrete de presença, hora do acerto), por `/send/menu` com botões CTA de
 * URL ou de copiar — a URL crua não aparece no texto; com imagem e sem botões (cancelamento), por `/send/media` com o texto
 * na legenda. O destino é o JID do grupo (`...@g.us`), então não há regex de telefone: JID não é número. A classificação de
 * erro é idêntica à do sender DM. Com [reminderImageUrl] o menu leva uma imagem de marca no topo (a imagem da própria
 * mensagem, quando vem, vale no lugar dela); sem ela (nula ou vazia) sai só com texto e botões. Recusa permanente do menu ou
 * da imagem não perde o aviso: reenvia como texto (a chave Pix de um botão de copiar, em balão separado).
 */
class UazapiGroupNotificationSender(
    private val client: UazapiClient,
    private val reminderImageUrl: String? = null,
) : NotificationWhatsAppGroupSender {
    override fun send(jid: String, messageId: UUID, text: String, buttons: List<WhatsAppGroupButton>): WhatsAppDelivery =
        send(jid, messageId, text, buttons, null)

    override fun send(jid: String, messageId: UUID, text: String, buttons: List<WhatsAppGroupButton>, imageUrl: String?): WhatsAppDelivery =
        when {
            buttons.isNotEmpty() -> sendMenu(jid, messageId, text, buttons, imageUrl ?: reminderImageUrl)
            imageUrl != null -> {
                val result = deliver {
                    client.messages().sendMedia(MediaMessage.builder(jid, MediaType.IMAGE, imageUrl).text(text)
                        .trackSource("saqz").trackId("group-$messageId").asyncSend(false).build())
                }
                if (result == WhatsAppDelivery.Failed) sendText(jid, messageId, text) else result
            }
            else -> sendText(jid, messageId, text)
        }

    // A arte vai direto ao provedor, sem expor os nomes em uma URL pública.
    override fun sendTeams(jid: String, messageId: UUID, lineup: WhatsAppTeamLineup): WhatsAppDelivery {
        val jpeg = try {
            TeamLineupImage.jpeg(lineup)
        } catch (_: Exception) {
            // Uma falha na geração não pode bloquear a fila nem enviar uma legenda sem a lista.
            return WhatsAppDelivery.Retry()
        }
        return deliver {
            client.messages().sendMedia(
                MediaMessage.builder(jid, MediaType.IMAGE, Base64.getEncoder().encodeToString(jpeg))
                    .mimetype("image/jpeg").text("Times divididos!")
                    .trackSource("saqz").trackId("group-$messageId").asyncSend(false).build(),
            )
        }
    }

    private fun sendMenu(
        jid: String,
        messageId: UUID,
        text: String,
        buttons: List<WhatsAppGroupButton>,
        image: String?,
    ): WhatsAppDelivery {
        val menu = MenuMessage.builder(jid, MenuType.BUTTON, text, buttons.map { it.choice() })
            .trackSource("saqz").trackId("group-$messageId").asyncSend(false)
        image?.takeIf { it.isNotBlank() }?.let(menu::imageButton)
        val result = deliver { client.messages().sendMenu(menu.build()) }
        // Botão recusado de forma permanente (provider/cliente sem suporte): não perder o
        // lembrete — reenvia como texto com as URLs ao final.
        return if (result == WhatsAppDelivery.Failed) {
            val pix = buttons.singleOrNull()?.takeIf { it.copy }
            if (pix == null) sendText(jid, messageId, "$text\n" + buttons.joinToString("\n") { "${it.label}: ${it.url}" })
            else {
                val first = send(jid, messageId, text, emptyList(), image)
                if (first == WhatsAppDelivery.Accepted) sendText(jid, messageId, pix.url, "-pix") else first
            }
        } else {
            result
        }
    }

    private fun sendText(jid: String, messageId: UUID, body: String, suffix: String = ""): WhatsAppDelivery = deliver {
        client.messages().sendText(
            TextMessage.builder(jid, body)
                .trackSource("saqz").trackId("group-$messageId$suffix")
                .linkPreview(false).asyncSend(false).build(),
        )
    }

    private inline fun deliver(block: () -> Unit): WhatsAppDelivery = try {
        block()
        WhatsAppDelivery.Accepted
    } catch (error: RateLimitException) {
        WhatsAppDelivery.Retry((error.retryAfterSeconds() ?: 60).coerceAtLeast(60))
    } catch (error: UazapiApiException) {
        if (error.statusCode() >= 500 || error.statusCode() in RETRYABLE_4XX) WhatsAppDelivery.Retry() else WhatsAppDelivery.Failed
    } catch (_: UazapiConnectionException) {
        WhatsAppDelivery.Retry()
    }
}
