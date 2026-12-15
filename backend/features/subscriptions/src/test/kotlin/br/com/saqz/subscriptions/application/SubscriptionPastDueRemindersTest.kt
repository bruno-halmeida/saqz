package br.com.saqz.subscriptions.application

import br.com.saqz.sharedkernel.subscription.TrialEndingNotice
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SubscriptionPastDueRemindersTest {
    private val owner = UUID.randomUUID()
    private val invoice = "https://www.asaas.com/i/abc123"

    // Vencimento em 10/10 (São Paulo): dia 0 = 10/10, +3 = 13/10 e último dia = 17/10.
    private val since = Instant.parse("2026-10-10T03:00:00Z")
    private val asaas = PastDueSubscription(owner, PastDueProvider.ASAAS, since, LocalDate.parse("2026-10-10"), LocalDate.parse("2026-10-17"), "sub_1")

    private val subscriptions = mutableListOf(asaas)
    private val published = mutableListOf<Pair<String, String>>()
    private val whatsApp = mutableListOf<ReminderWhatsAppMessage>()
    private val store = FakeStore()
    private var hasGroup = true
    private var payment: AsaasPaymentSnapshot? = AsaasPaymentSnapshot("pay_1", "OVERDUE", invoice)
    private var gatewayAvailable = true
    private var overdue: OverdueInvoice? = OverdueInvoice("pay_1", "https://www.asaas.com/i/from-webhook")
    private var clockNow = Instant.parse("2026-10-10T13:00:00Z") // 10h em São Paulo

    private fun runAt(instant: String): Int {
        clockNow = Instant.parse(instant)
        return SubscriptionPastDueReminders(
            store,
            TrialEndingNotice { _, body, push -> hasGroup.also { if (it) published += body to push } },
            { _, message -> whatsApp += message },
            { if (gatewayAvailable) fakeGateway() else null },
            Clock.fixed(clockNow, ZoneOffset.UTC),
        ).run()
    }

    @Test
    fun `avisa no vencimento, 3 dias depois e no ultimo dia, uma vez por marco, com a fatura do Asaas`() {
        assertEquals(1, runAt("2026-10-10T13:00:00Z"))
        assertEquals(0, runAt("2026-10-10T14:00:00Z"))
        assertEquals(0, runAt("2026-10-12T13:00:00Z"))
        assertEquals(1, runAt("2026-10-13T13:00:00Z"))
        assertEquals(0, runAt("2026-10-16T13:00:00Z"))
        assertEquals(1, runAt("2026-10-17T13:00:00Z"))
        assertEquals(0, runAt("2026-10-17T14:00:00Z"))
        assertEquals(
            listOf(
                "Seu pagamento do Saqz está pendente. Seus grupos serão congelados em breve se não houver pagamento. Pagar agora: $invoice",
                "Seu pagamento do Saqz continua pendente. Seus grupos serão congelados em breve se não houver pagamento. Pagar agora: $invoice",
                "Seus grupos congelam hoje. Pague agora para a galera não ficar sem lista: $invoice",
            ),
            published.map { it.first },
        )
        assertEquals(
            listOf(
                "*💳 Pagamento pendente*\n\n*Assinatura do Saqz*\n📅 Vencimento: *10/10*\n📋 Listas ativas até *17/10*\n\n" +
                    "Para manter os envios no WhatsApp, pague a fatura da assinatura.",
                "*💳 Sua assinatura segue pendente*\n\n*Assinatura do Saqz*\n📅 Vencimento: *10/10*\n📋 Listas ativas até *17/10*\n\n" +
                    "Para evitar que as listas sejam pausadas, pague a fatura da assinatura.",
                "*⏰ Último dia para regularizar*\n\n*Assinatura do Saqz*\n📅 Vencimento: *10/10*\n📋 Listas ativas até *17/10*\n\n" +
                    "Para que o Saqz continue enviando as listas, pague a fatura hoje.",
            ),
            whatsApp.map { it.text },
        )
        // A fatura vai direto no botão, nunca no texto.
        assertEquals(List(3) { ReminderWhatsAppButton("Abrir fatura", invoice) }, whatsApp.map { it.button })
        assertTrue(whatsApp.none { "http" in it.text })
    }

    @Test
    fun `o push e curto e nao leva o link`() {
        runAt("2026-10-10T13:00:00Z"); runAt("2026-10-13T13:00:00Z"); runAt("2026-10-17T13:00:00Z")

        assertEquals(
            listOf(
                "Seu pagamento do Saqz está pendente. Toque para regularizar.",
                "Seu pagamento do Saqz continua pendente. Toque para regularizar.",
                "Seus grupos congelam hoje. Toque para regularizar.",
            ),
            published.map { it.second },
        )
        assertTrue(published.none { "http" in it.second })
    }

    @Test
    fun `depois do ultimo dia os grupos ja congelaram e nao sai nada`() {
        assertEquals(0, runAt("2026-10-18T13:00:00Z"))
        assertTrue(published.isEmpty() && whatsApp.isEmpty())
    }

    @Test
    fun `rodada perdida reserva os marcos anteriores e avisa so o mais apertado`() {
        assertEquals(1, runAt("2026-10-14T13:00:00Z")) // dia 4: devidos [0, 3]
        assertEquals(0, runAt("2026-10-14T14:00:00Z"))
        assertEquals(1, published.size)
        assertTrue(published.single().first.startsWith("Seu pagamento do Saqz continua pendente"))
        assertEquals(setOf(0, 3), store.claimed)
    }

    @Test
    fun `o marco de 3 dias sai mesmo com o de vencimento ja reservado`() {
        runAt("2026-10-10T13:00:00Z")
        assertEquals(1, runAt("2026-10-13T13:00:00Z"))
        assertEquals(setOf(0, 3), store.claimed)
    }

    @Test
    fun `atraso novo, com outra ancora, recomeca os marcos`() {
        assertEquals(1, runAt("2026-10-10T13:00:00Z"))
        subscriptions[0] = asaas.copy(since = Instant.parse("2026-11-10T03:00:00Z"), dueDay = LocalDate.parse("2026-11-10"), lastDay = LocalDate.parse("2026-11-17"))
        assertEquals(1, runAt("2026-11-10T13:00:00Z"))
        assertEquals(2, published.size)
    }

    @Test
    fun `sem fatura o aviso sai sem link`() {
        overdue = null
        runAt("2026-10-10T13:00:00Z"); runAt("2026-10-17T13:00:00Z")

        assertEquals(
            listOf(
                "Seu pagamento do Saqz está pendente. Seus grupos serão congelados em breve se não houver pagamento.",
                "Seus grupos congelam hoje. Pague agora para a galera não ficar sem lista.",
            ),
            published.map { it.first },
        )
    }

    @Test
    fun `fatura que o Asaas diz que nao esta vencida nao vira link`() {
        payment = AsaasPaymentSnapshot("pay_1", "PENDING", invoice)
        runAt("2026-10-10T13:00:00Z")

        assertEquals("Seu pagamento do Saqz está pendente. Seus grupos serão congelados em breve se não houver pagamento.", published.single().first)
    }

    @Test
    fun `cobranca ja paga, com o webhook atrasado, nao avisa e a reserva e desfeita`() {
        payment = AsaasPaymentSnapshot("pay_1", "RECEIVED", invoice)

        assertEquals(0, runAt("2026-10-10T13:00:00Z"))

        assertTrue(published.isEmpty() && whatsApp.isEmpty() && store.claimed.isEmpty())
    }

    @Test
    fun `sem o Asaas configurado vale o link do webhook guardado`() {
        gatewayAvailable = false
        runAt("2026-10-10T13:00:00Z")

        assertTrue(published.single().first.endsWith("Pagar agora: https://www.asaas.com/i/from-webhook"))
    }

    @Test
    fun `o link e lido do Asaas, que e a fonte mais nova`() {
        runAt("2026-10-10T13:00:00Z")

        assertNotEquals("https://www.asaas.com/i/from-webhook", invoice)
        assertTrue(published.single().first.endsWith("Pagar agora: $invoice"))
    }

    @Test
    fun `App Store troca o Pagar agora por atualizar a forma de pagamento`() {
        subscriptions[0] = PastDueSubscription(owner, PastDueProvider.APP_STORE, since, LocalDate.parse("2026-10-10"), LocalDate.parse("2026-10-17"))
        runAt("2026-10-10T13:00:00Z"); runAt("2026-10-13T13:00:00Z"); runAt("2026-10-17T13:00:00Z")

        assertEquals(
            listOf(
                "Seu pagamento do Saqz está pendente. Seus grupos serão congelados em breve se não houver pagamento. Atualize a forma de pagamento na App Store.",
                "Seu pagamento do Saqz continua pendente. Seus grupos serão congelados em breve se não houver pagamento. Atualize a forma de pagamento na App Store.",
                "Seus grupos congelam hoje. Atualize a forma de pagamento na App Store.",
            ),
            published.map { it.first },
        )
        assertTrue(published.none { "http" in it.first })
    }

    @Test
    fun `Google Play sem data de vencimento avisa so o ultimo dia`() {
        subscriptions[0] = PastDueSubscription(owner, PastDueProvider.GOOGLE_PLAY, since, null, LocalDate.parse("2026-10-17"))

        assertEquals(0, runAt("2026-10-10T13:00:00Z"))
        assertEquals(0, runAt("2026-10-13T13:00:00Z"))
        assertEquals(1, runAt("2026-10-17T13:00:00Z"))

        assertEquals("Seus grupos congelam hoje. Atualize a forma de pagamento no Google Play.", published.single().first)
    }

    @Test
    fun `loja cujo acesso acaba antes das 10h de SP recebe o ultimo aviso na rodada da vespera, uma vez so`() {
        // Fim às 08h de SP de 17/10 (11h UTC): a rodada de 17/10 às 10h já não o encontraria.
        val ends = Instant.parse("2026-10-17T11:00:00Z")
        subscriptions[0] = PastDueSubscription(owner, PastDueProvider.APP_STORE, since, LocalDate.parse("2026-10-10"), LocalDate.parse("2026-10-17"), accessEndsAt = ends)

        assertEquals(1, runAt("2026-10-13T13:00:00Z"))
        assertEquals(1, runAt("2026-10-16T13:00:00Z"))
        assertTrue(whatsApp.last().text.startsWith("*⏰ Seu prazo termina amanhã*"))
        assertEquals(
            listOf(
                "Seu pagamento do Saqz continua pendente. Seus grupos serão congelados em breve se não houver pagamento. Atualize a forma de pagamento na App Store.",
                "Seus grupos congelam hoje. Atualize a forma de pagamento na App Store.",
            ),
            published.map { it.first },
        )
        assertEquals(0, runAt("2026-10-17T13:00:00Z"))
        assertEquals(2, published.size)
    }

    @Test
    fun `Google Play com fim de madrugada recebe o unico aviso na vespera`() {
        val ends = Instant.parse("2026-10-17T06:00:00Z") // 03h de SP
        subscriptions[0] = PastDueSubscription(owner, PastDueProvider.GOOGLE_PLAY, ends.minusSeconds(3 * 86400), null, LocalDate.parse("2026-10-17"), accessEndsAt = ends)

        assertEquals(0, runAt("2026-10-15T13:00:00Z"))
        assertEquals(1, runAt("2026-10-16T13:00:00Z"))
        assertEquals("Seus grupos congelam hoje. Atualize a forma de pagamento no Google Play.", published.single().first)
        assertEquals(0, runAt("2026-10-17T13:00:00Z"))
    }

    @Test
    fun `fim do acesso depois da proxima rodada nao antecipa o ultimo aviso`() {
        val ends = Instant.parse("2026-10-17T15:00:00Z") // 12h de SP: a rodada de 17/10 às 10h pega
        subscriptions[0] = PastDueSubscription(owner, PastDueProvider.GOOGLE_PLAY, since, null, LocalDate.parse("2026-10-17"), accessEndsAt = ends)

        assertEquals(0, runAt("2026-10-16T13:00:00Z"))
        assertEquals(1, runAt("2026-10-17T13:00:00Z"))
    }

    @Test
    fun `carencia curta da loja, o ultimo dia cai antes dos 7 dias e vence o marco de 3`() {
        subscriptions[0] = PastDueSubscription(owner, PastDueProvider.APP_STORE, since, LocalDate.parse("2026-10-10"), LocalDate.parse("2026-10-13"))

        assertEquals(1, runAt("2026-10-13T13:00:00Z"))

        assertEquals("Seus grupos congelam hoje. Atualize a forma de pagamento na App Store.", published.single().first)
    }

    @Test
    fun `sem grupo para guardar o aviso a reserva e desfeita e a proxima rodada tenta de novo`() {
        hasGroup = false
        assertEquals(0, runAt("2026-10-10T13:00:00Z"))
        assertTrue(whatsApp.isEmpty())
        hasGroup = true
        assertEquals(1, runAt("2026-10-10T14:00:00Z"))
    }

    @Test
    fun `falha do WhatsApp nao desfaz o aviso da central`() {
        val failing = SubscriptionPastDueReminders(
            store, { _, body, push -> published += body to push; true },
            { _, _ -> error("uazapi fora do ar") }, { null }, Clock.fixed(Instant.parse("2026-10-10T13:00:00Z"), ZoneOffset.UTC),
        )
        assertEquals(1, failing.run())
        assertEquals(0, failing.run())
    }

    @Test
    fun `dias de calendario em Sao Paulo, nao em UTC`() {
        // 23h de 12/10 em SP (02h UTC de 13/10): ainda não é o dia 3.
        assertEquals(1, runAt("2026-10-10T13:00:00Z"))
        assertEquals(0, runAt("2026-10-13T02:00:00Z"))
        assertEquals(1, runAt("2026-10-13T03:00:00Z"))
    }

    @Test
    fun `marcos devidos`() {
        val today = { date: String -> dueMilestones(asaas, LocalDate.parse(date), Instant.parse("${date}T13:00:00Z")) }
        assertEquals(emptyList(), today("2026-10-09"))
        assertEquals(listOf(0), today("2026-10-10"))
        assertEquals(listOf(0, 3), today("2026-10-13"))
        assertEquals(listOf(0, 3, 7), today("2026-10-17"))
        assertEquals(emptyList(), today("2026-10-18"))
    }

    @Test
    fun `fatura do Asaas so vai ao botao quando e link valido e seguro do proprio Asaas`() {
        val unsafe = listOf(
            "http://www.asaas.com/i/abc",                 // sem https
            "https://asaas.com.evil.example/i/abc",       // domínio de fora
            "https://evil.example/asaas.com/i/abc",
            "https://user:senha@www.asaas.com/i/abc",     // credenciais na URL
            "https://www.asaas.com:8443/i/abc",           // porta estranha
            "javascript:alert(1)",
            "https://www.asaas.com/i/a b",                // espaço
            "   ",
        )
        for (link in unsafe) {
            published.clear(); whatsApp.clear(); store.reset()
            payment = AsaasPaymentSnapshot("pay_1", "OVERDUE", link)
            assertEquals(1, runAt("2026-10-10T13:00:00Z"), link)
            // Sem link seguro, central e WhatsApp saem sem o "Pagar agora" e sem botão.
            assertEquals("Seu pagamento do Saqz está pendente. Seus grupos serão congelados em breve se não houver pagamento.", published.single().first, link)
            assertEquals(null, whatsApp.single().button, link)
            assertTrue("http" !in whatsApp.single().text && "Pagar" !in whatsApp.single().text, link)
        }
        // Subdomínio do Asaas continua valendo (a fatura de sandbox, por exemplo).
        published.clear(); whatsApp.clear(); store.reset()
        payment = AsaasPaymentSnapshot("pay_1", "OVERDUE", "https://sandbox.asaas.com/i/abc")
        runAt("2026-10-10T13:00:00Z")
        assertEquals(ReminderWhatsAppButton("Abrir fatura", "https://sandbox.asaas.com/i/abc"), whatsApp.single().button)
    }

    @Test
    fun `sem fatura o WhatsApp sai so em texto, com as datas e sem botao`() {
        overdue = null
        runAt("2026-10-10T13:00:00Z")

        assertEquals(null, whatsApp.single().button)
        assertEquals(
            "*💳 Pagamento pendente*\n\n*Assinatura do Saqz*\n📅 Vencimento: *10/10*\n📋 Listas ativas até *17/10*\n\n" +
                "Para manter os envios no WhatsApp, pague a fatura da assinatura.",
            whatsApp.single().text,
        )
    }

    @Test
    fun `cobranca ja paga nao manda WhatsApp`() {
        payment = AsaasPaymentSnapshot("pay_1", "CONFIRMED", invoice)
        assertEquals(0, runAt("2026-10-10T13:00:00Z"))
        assertTrue(whatsApp.isEmpty())
    }

    @Test
    fun `fatura vencida de outro dia nao diz hoje fora do ultimo dia`() {
        val text = pastDueWhatsApp(PAST_DUE_LAST_DAY, asaas, invoice, LocalDate.parse("2026-10-16")).text
        assertTrue(text.endsWith("Para que o Saqz continue enviando as listas, pague a fatura da assinatura."))
        assertTrue(pastDueWhatsApp(PAST_DUE_LAST_DAY, asaas, invoice, LocalDate.parse("2026-10-17")).text.endsWith("pague a fatura hoje."))
    }

    private fun onStore(provider: PastDueProvider, dueDay: LocalDate? = LocalDate.parse("2026-10-10"), ends: String? = "2026-10-17T21:00:00Z") =
        PastDueSubscription(owner, provider, since, dueDay, LocalDate.parse("2026-10-17"), accessEndsAt = ends?.let(Instant::parse))

    @Test
    fun `App Store segue o desenho, com o horario do fim, e leva as orientacoes da Apple no site`() {
        subscriptions[0] = onStore(PastDueProvider.APP_STORE)
        runAt("2026-10-10T13:00:00Z"); runAt("2026-10-13T13:00:00Z"); runAt("2026-10-17T13:00:00Z")

        assertEquals(
            listOf(
                "*💳 Pagamento pendente*\n\n*Assinatura do Saqz*\n📅 Vencimento: *10/10*\n📋 Listas ativas até *17/10* às *18h*\n\n" +
                    "Para manter os envios no WhatsApp, atualize a forma de pagamento na App Store.",
                "*💳 Sua assinatura segue pendente*\n\n*Assinatura do Saqz*\n📅 Vencimento: *10/10*\n📋 Listas ativas até *17/10* às *18h*\n\n" +
                    "Para evitar que as listas sejam pausadas, atualize a forma de pagamento na App Store.",
                "*⏰ Último dia para regularizar*\n\n*Assinatura do Saqz*\n📅 Vencimento: *10/10*\n📋 Listas ativas até *17/10* às *18h*\n\n" +
                    "Para que o Saqz continue enviando as listas, atualize a forma de pagamento na App Store.",
            ),
            whatsApp.map { it.text },
        )
        assertEquals(List(3) { ReminderWhatsAppButton("Ver orientações", "https://saqz.app/assinar/orientacoes/?loja=apple") }, whatsApp.map { it.button })
        assertTrue(whatsApp.none { "http" in it.text })
        // A central e o push seguem o texto de sempre, sem link.
        assertTrue(published.none { "http" in it.first || "http" in it.second })
    }

    @Test
    fun `Google Play so avisa o ultimo dia, sem vencimento, com o horario e as orientacoes do Google no site`() {
        subscriptions[0] = onStore(PastDueProvider.GOOGLE_PLAY, dueDay = null)

        assertEquals(0, runAt("2026-10-10T13:00:00Z"))
        assertEquals(0, runAt("2026-10-13T13:00:00Z"))
        assertEquals(1, runAt("2026-10-17T13:00:00Z"))

        assertEquals(
            "*⏰ Último dia para regularizar*\n\n*Assinatura do Saqz*\n📋 Listas ativas até *17/10* às *18h*\n\n" +
                "Para que o Saqz continue enviando as listas, atualize a forma de pagamento no Google Play.",
            whatsApp.single().text,
        )
        assertEquals(ReminderWhatsAppButton("Ver orientações", "https://saqz.app/assinar/orientacoes/?loja=google"), whatsApp.single().button)
    }

    @Test
    fun `loja nunca cai na fatura do Asaas nem consulta o Asaas`() {
        subscriptions[0] = onStore(PastDueProvider.APP_STORE)
        payment = AsaasPaymentSnapshot("pay_1", "OVERDUE", invoice)
        runAt("2026-10-10T13:00:00Z")

        assertTrue(whatsApp.none { "asaas" in (it.button?.url ?: "") })
        assertTrue(whatsApp.single().button!!.url.startsWith("https://saqz.app/assinar/orientacoes/"))
    }

    @Test
    fun `loja sem horario do fim nao inventa a hora e a 1h usa a crase`() {
        val noHour = pastDueWhatsApp(PAST_DUE_DAY_ZERO, onStore(PastDueProvider.APP_STORE, ends = null), null, LocalDate.parse("2026-10-10"))
        assertTrue("📋 Listas ativas até *17/10*\n" in noHour.text && "às" !in noHour.text.substringBefore("Para manter"))

        val oneAm = pastDueWhatsApp(PAST_DUE_LAST_DAY, onStore(PastDueProvider.APP_STORE, ends = "2026-10-17T04:00:00Z"), null, LocalDate.parse("2026-10-17"))
        assertTrue("📋 Listas ativas até *17/10* à *1h*" in oneAm.text)
    }

    @Test
    fun `o site nunca mostra horario do fim porque acaba na virada do dia`() {
        val site = asaas.copy(accessEndsAt = Instant.parse("2026-10-18T03:00:00Z"))
        val text = pastDueWhatsApp(PAST_DUE_DAY_ZERO, site, invoice, LocalDate.parse("2026-10-10")).text
        assertTrue("📋 Listas ativas até *17/10*\n" in text)
    }

    private inner class FakeStore : SubscriptionPastDueRepository {
        private val reservations = mutableSetOf<Pair<Instant, Int>>()

        /** Marcos reservados, de qualquer atraso. */
        val claimed get() = reservations.map { it.second }.toSet()

        fun reset() = reservations.clear()

        override fun pastDue(now: Instant) = subscriptions.toList()

        override fun overdueInvoice(subscription: PastDueSubscription) = overdue

        override fun claim(subscription: PastDueSubscription, due: List<Int>): Boolean {
            val fresh = due.filter { reservations.add(subscription.since to it) }
            return due.max() in fresh
        }

        override fun release(subscription: PastDueSubscription, milestone: Int) {
            reservations.remove(subscription.since to milestone)
        }
    }

    private fun fakeGateway(): AsaasGateway = Proxy.newProxyInstance(
        AsaasGateway::class.java.classLoader, arrayOf(AsaasGateway::class.java),
    ) { _, method, _ -> if (method.name == "findPayment") payment else error("não usado: ${method.name}") } as AsaasGateway
}
