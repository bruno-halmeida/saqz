package br.com.saqz.bootstrap.configuration

import br.com.saqz.groups.application.communication.NotificationWhatsAppSender
import br.com.saqz.groups.application.communication.WhatsAppDelivery
import br.com.saqz.groups.application.communication.WhatsAppNotification
import br.com.saqz.subscriptions.application.ReminderWhatsAppButton
import br.com.saqz.subscriptions.application.ReminderWhatsAppMessage
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** O texto que sai de fato no WhatsApp particular do dono (fim do teste e atraso) e o rótulo do log quando a entrega falha. */
class PrivateTrialEndingWhatsAppTest {
    private val owner = UUID.randomUUID()
    private val sent = mutableListOf<WhatsAppNotification>()
    private var delivery: WhatsAppDelivery = WhatsAppDelivery.Accepted
    private val sender = NotificationWhatsAppSender { message -> sent += message; delivery }
    private val logger = LoggerFactory.getLogger(PrivateTrialEndingWhatsApp::class.java) as Logger
    private val appender = ListAppender<ILoggingEvent>()

    @BeforeEach fun capture() { appender.start(); logger.addAppender(appender) }

    @AfterEach fun release() { logger.detachAppender(appender); appender.stop() }

    private fun whatsApp(job: String = "trial_ending", phone: String? = "+5511987654321", enabled: Boolean = true) =
        PrivateTrialEndingWhatsApp({ phone }, { if (enabled) sender else null }, job)

    @Test
    fun `o texto sai como veio, sem prefixo, e o destino web vai em botao e nao no texto`() {
        val text = "*⏰ Seu teste termina hoje às 12h*\n\nCom o Saqz, você envia a lista no WhatsApp e a turma responde nos botões."
        whatsApp().send(owner, ReminderWhatsAppMessage(text, ReminderWhatsAppButton("Escolher plano", "https://saqz.app/assinar/")))

        val message = sent.single()
        assertEquals(text, message.body)
        assertEquals("+5511987654321", message.phone)
        assertEquals("Escolher plano", message.button?.label)
        assertEquals("https://saqz.app/assinar/", message.button?.url)
        assertEquals("Escolher plano|https://saqz.app/assinar/", message.button?.choice())
        assertTrue("http" !in message.body)
        assertEquals(null, message.followUp)
        assertEquals(null, message.imageUrl)
    }

    @Test
    fun `mensagem sem destino web sai puro, sem botao e sem prefixo`() {
        val body = "*💳 Pagamento pendente*\n\n*Assinatura do Saqz*\n\nPara manter os envios no WhatsApp, pague a fatura da assinatura."
        whatsApp("subscription_past_due").send(owner, ReminderWhatsAppMessage(body))

        assertEquals(listOf(body), sent.map { it.body })
        assertEquals(listOf(null), sent.map { it.button })
    }

    @Test
    fun `botao de fatura do Asaas e de orientacoes das lojas chegam ao sender como botao de URL`() {
        val invoice = "https://www.asaas.com/i/abc123"
        whatsApp("subscription_past_due").send(owner, ReminderWhatsAppMessage("a", ReminderWhatsAppButton("Abrir fatura", invoice)))
        whatsApp("subscription_past_due").send(owner, ReminderWhatsAppMessage("b", ReminderWhatsAppButton("Ver orientações", "https://saqz.app/assinar/orientacoes/?loja=apple")))
        whatsApp("subscription_past_due").send(owner, ReminderWhatsAppMessage("c", ReminderWhatsAppButton("Ver orientações", "https://saqz.app/assinar/orientacoes/?loja=google")))

        assertEquals(
            listOf(
                "Abrir fatura|$invoice",
                "Ver orientações|https://saqz.app/assinar/orientacoes/?loja=apple",
                "Ver orientações|https://saqz.app/assinar/orientacoes/?loja=google",
            ),
            sent.map { it.button?.choice() },
        )
        assertTrue(sent.none { "http" in it.body })
    }

    @Test
    fun `sem WhatsApp ligado ou sem telefone nada sai`() {
        val message = ReminderWhatsAppMessage("Seu teste termina hoje.", ReminderWhatsAppButton("Ver planos", "https://saqz.app/assinar/"))
        whatsApp(enabled = false).send(owner, message)
        whatsApp(phone = null).send(owner, message)
        whatsApp(phone = "  ").send(owner, message)

        assertTrue(sent.isEmpty())
    }

    @Test
    fun `a falha de entrega entra no log com o rotulo do proprio aviso`() {
        delivery = WhatsAppDelivery.Failed
        whatsApp("trial_ending").send(owner, ReminderWhatsAppMessage("Seu teste termina hoje."))
        whatsApp("subscription_past_due").send(owner, ReminderWhatsAppMessage("Seu pagamento do Saqz continua pendente."))

        assertEquals(
            listOf("trial_ending_whatsapp_failed delivery=Failed", "subscription_past_due_whatsapp_failed delivery=Failed"),
            appender.list.map { it.formattedMessage },
        )
    }
}
