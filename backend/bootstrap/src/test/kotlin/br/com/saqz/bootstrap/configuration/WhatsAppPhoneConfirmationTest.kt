package br.com.saqz.bootstrap.configuration

import br.com.saqz.access.application.session.AppOnboardingCode
import br.com.saqz.groups.application.communication.NotificationWhatsAppSender
import br.com.saqz.groups.application.communication.WhatsAppDelivery
import br.com.saqz.groups.application.communication.WhatsAppNotification
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A confirmação de conta que chega no WhatsApp (quadro "Confirmação da conta"): imagem fixa do Saqz, duas linhas de passo
 * a passo e o link como botão "Abrir no Saqz" — a URL crua nunca vai no texto.
 */
class WhatsAppPhoneConfirmationTest {
    private val code = checkNotNull(AppOnboardingCode.from("a".repeat(43)))
    private val sent = mutableListOf<WhatsAppNotification>()
    private val delivered = CountDownLatch(1)

    private fun confirmation(linksDomain: String = "https://links.saqz.app", delivery: WhatsAppDelivery = WhatsAppDelivery.Accepted) =
        WhatsAppPhoneConfirmation(
            NotificationWhatsAppSender { message -> sent += message; delivered.countDown(); delivery },
            "https://api.saqz.app/", linksDomain,
        )

    private fun await() = assertTrue(delivered.await(5, TimeUnit.SECONDS), "a confirmação não chegou ao sender")

    @Test fun `the message has the account image, the steps in the text and the link only as the Abrir no Saqz button`() {
        confirmation().send("+5511988887777", code)
        await()

        val message = sent.single()
        assertEquals("+5511988887777", message.phone)
        assertEquals(
            "Toque em *Abrir no Saqz*. Na próxima tela, toque em *Confirmar conta*.\n\n" +
                "⏱️ O link vale por *24 horas*.\n\nSe você não pediu esta confirmação, ignore a mensagem.",
            message.body,
        )
        assertEquals("https://links.saqz.app/assets/whatsapp-conta-v1.jpg", message.imageUrl)
        val button = assertNotNull(message.button)
        assertEquals("Abrir no Saqz", button.label)
        assertEquals("https://api.saqz.app/public/account-confirmation/${code.value}", button.url)
        assertFalse(button.copy)
        assertFalse(message.body.contains("http"), message.body)
        assertFalse(message.body.contains(code.value))
        assertNull(message.followUp)
    }

    @Test fun `the image comes from the configured links domain, with or without the trailing slash`() {
        confirmation(linksDomain = "https://links.example.test/").send("+5511988887777", code)
        await()
        assertEquals("https://links.example.test/assets/whatsapp-conta-v1.jpg", sent.single().imageUrl)
    }

    @Test fun `a delivery the provider refuses is only logged and never thrown at the caller`() {
        confirmation(delivery = WhatsAppDelivery.Failed).send("+5511988887777", code)
        await()
        assertEquals(1, sent.size)
    }

    @Test fun `a sender that throws never reaches the caller either`() {
        val reached = CountDownLatch(1)
        WhatsAppPhoneConfirmation(
            NotificationWhatsAppSender { reached.countDown(); error("provedor fora do ar") },
            "https://api.saqz.app", "https://links.saqz.app",
        ).send("+5511988887777", code)
        assertTrue(reached.await(5, TimeUnit.SECONDS))
    }
}
