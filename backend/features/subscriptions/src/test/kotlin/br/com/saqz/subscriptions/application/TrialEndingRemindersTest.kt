package br.com.saqz.subscriptions.application

import br.com.saqz.sharedkernel.subscription.TrialEndingNotice
import br.com.saqz.sharedkernel.subscription.TrialUsage
import br.com.saqz.sharedkernel.subscription.TrialUsageLookup
import br.com.saqz.subscriptions.domain.OrganizerTrial
import br.com.saqz.subscriptions.domain.Plan
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrialEndingRemindersTest {
    private val owner = UUID.randomUUID()
    private val started = Instant.parse("2026-10-01T15:00:00Z") // 12h em São Paulo
    private val ends = started.plus(Duration.ofDays(14))        // 15/10 12h em São Paulo
    private val usage = TrialUsage(games = 3, confirmedAthletes = 12, cashCents = 45_000)

    // O desenho aprovado muda por jogos com lista automática: nenhum, 1 ou vários (os números do resto do uso não entram no texto).
    private val zero = usage
    private val one = usage.copy(automaticGames = 1, automaticConfirmations = 8, automaticGroup = "Vôlei do Parque")
    private val many = usage.copy(automaticGames = 3, automaticConfirmations = 24, automaticGroup = "Vôlei do Parque")

    private val store = FakeStore(OrganizerTrial(owner, started, ends))
    private val published = mutableListOf<String>()
    private val pushed = mutableListOf<String>()
    private val whatsApp = mutableListOf<ReminderWhatsAppMessage>()
    private var paid = false
    private var prompts: TrialPromptStore? = null
    private var hasGroup = true
    private var clockNow = Instant.parse("2026-10-12T13:00:00Z") // 10h em São Paulo, 3 dias antes
    private var currentUsage = usage

    private fun job() = TrialEndingReminders(
        store,
        { if (paid) EntitlingSubscription(Plan.ORGANIZADOR) else null },
        TrialUsageLookup { _, since, until -> assertEquals(started, since); assertEquals(clockNow, until); currentUsage },
        TrialEndingNotice { _, body, push -> hasGroup.also { if (it) { published += body; pushed += push } } },
        { _, message -> whatsApp += message },
        Clock.fixed(clockNow, ZoneOffset.UTC),
        prompts = prompts,
    )

    private fun runAt(instant: String): Int {
        clockNow = Instant.parse(instant)
        return job().run()
    }

    @Test
    fun `avisa a tres dias e no ultimo dia com resultados de jogos automatizados sem repetir na vespera`() {
        currentUsage = usage.copy(automaticGames = 2, automaticConfirmations = 34)
        assertEquals(1, runAt("2026-10-12T13:00:00Z"))
        assertEquals(0, runAt("2026-10-12T13:00:00Z"))
        assertEquals(0, runAt("2026-10-13T13:00:00Z"))
        assertEquals(0, runAt("2026-10-14T13:00:00Z"))
        assertEquals(1, runAt("2026-10-15T13:00:00Z"))
        assertTrue(published.all { "2 jogos com lista automática e 34 presenças" in it && SUBSCRIBE_URL in it })
        assertTrue(pushed.all { SUBSCRIBE_URL !in it })
        // O WhatsApp é o desenho com botão: o link vai no botão e nunca no texto.
        assertEquals(2, whatsApp.size)
        assertTrue(whatsApp.all { it.button?.url == WHATSAPP_PLANS_URL && "http" !in it.text })
    }

    @Test
    fun `sem dois jogos o aviso ajuda com a lista e nao oferece assinatura`() {
        for (games in 0..1) {
            val message = trialEndingMessage(0, 0, Instant.parse("2026-10-15T21:30:00Z"), usage.copy(automaticGames = games))
            assertTrue("18h30" in message.body && "lista" in message.body)
            assertTrue(SUBSCRIBE_URL !in message.body && "assine" !in message.push.lowercase())
        }
    }

    @Test
    fun `nenhum texto traz o nome Organizador`() {
        val all = listOf(3, 1, 0, -3, -14).flatMap { milestone -> listOf(0, 1, 3).map { trialEndingMessage(milestone, milestone, ends, many.copy(automaticGames = it)) } }
        assertTrue(all.none { "Organizador" in it.body || "Organizador" in it.push || "Organizador" in it.whatsApp.text })
    }

    @Test
    fun `tres dias depois do fim avisa que os grupos estao congelados e catorze dias depois e o ultimo`() {
        assertEquals(0, runAt("2026-10-17T13:00:00Z")) // 2 dias depois
        assertEquals(1, runAt("2026-10-18T13:00:00Z")) // 3 dias depois
        assertEquals(0, runAt("2026-10-18T14:00:00Z"))
        assertEquals(0, runAt("2026-10-25T13:00:00Z"))
        assertEquals(1, runAt("2026-10-29T13:00:00Z")) // 14 dias depois
        assertEquals(0, runAt("2026-10-29T14:00:00Z"))
        assertEquals(0, runAt("2026-10-30T13:00:00Z"))
        assertEquals(0, runAt("2026-11-20T13:00:00Z")) // mais nenhuma
        assertEquals(
            listOf(
                "Sua galera está esperando: seus grupos estão congelados. Assine para voltar de onde parou. Assinar agora: https://saqz.app/assinar",
                "Seus grupos e o histórico seguem guardados. Quando quiser voltar, é só assinar. Assinar agora: https://saqz.app/assinar",
            ),
            published,
        )
        assertEquals(
            listOf("🏐 Bora marcar o próximo jogo?", "🏐 Seu grupo continua salvo"),
            whatsApp.map { it.text.lineSequence().first().trim('*') },
        )
        assertTrue(whatsApp.all { it.button?.url == WHATSAPP_PLANS_URL && "http" !in it.text })
        // A central e o push seguem o texto de sempre (não ganham o "pausadas" do desenho do WhatsApp).
        assertTrue(published.none { "pausad" in it })
    }

    @Test
    fun `depois do fim quem assinou nao recebe aviso`() {
        paid = true
        assertEquals(0, runAt("2026-10-18T13:00:00Z"))
        assertTrue(published.isEmpty() && whatsApp.isEmpty())
    }

    @Test
    fun `teste que acabou ha mais de duas semanas nao recebe o aviso de uma vez ao ligar o job`() {
        assertEquals(0, runAt("2026-11-05T13:00:00Z"))
        assertTrue(published.isEmpty())
    }

    @Test
    fun `rodada perdida depois do fim avisa so o marco mais apertado`() {
        assertEquals(1, runAt("2026-10-20T13:00:00Z")) // 5 dias depois
        assertEquals(0, runAt("2026-10-20T14:00:00Z"))
        assertTrue(published.single().startsWith("Sua galera está esperando"))
    }

    @Test
    fun `fora dos ultimos 3 dias nao avisa`() {
        assertEquals(0, runAt("2026-10-11T13:00:00Z"))
        assertTrue(published.isEmpty() && whatsApp.isEmpty())
    }

    @Test
    fun `quem ja assinou nao recebe aviso`() {
        paid = true
        assertEquals(0, runAt("2026-10-12T13:00:00Z"))
        assertTrue(published.isEmpty() && whatsApp.isEmpty())
    }

    @Test
    fun `no dia do fim, depois da hora do fim, so vale o aviso de depois do fim`() {
        assertEquals(0, runAt("2026-10-15T16:00:00Z"))
        assertTrue(published.isEmpty())
    }

    @Test
    fun `rodada perdida nao adiciona aviso na vespera`() {
        assertEquals(0, runAt("2026-10-14T13:00:00Z"))
        assertTrue(published.isEmpty())
    }

    @Test
    fun `sem grupo para guardar o aviso a reserva e desfeita e a proxima rodada tenta de novo`() {
        hasGroup = false
        assertEquals(0, runAt("2026-10-12T13:00:00Z"))
        assertTrue(whatsApp.isEmpty())
        hasGroup = true
        assertEquals(1, runAt("2026-10-12T14:00:00Z"))
    }

    @Test
    fun `falha do WhatsApp nao desfaz o aviso da central`() {
        val failing = TrialEndingReminders(
            store, { null }, { _, _, _ -> usage }, { _, body, _ -> published += body; true },
            { _, _ -> error("uazapi fora do ar") }, Clock.fixed(clockNow, ZoneOffset.UTC),
        )
        assertEquals(1, failing.run())
        assertEquals(0, failing.run())
    }

    @Test
    fun `singular e valores em reais`() {
        assertEquals("1 jogo organizado, 1 atleta confirmado e R\$ 1.250,50 no caixa", trialUsageSummary(TrialUsage(1, 1, 125_050)))
    }

    @Test
    fun `rodada perdida do primeiro aviso diz quantos dias faltam de verdade`() {
        assertEquals(1, runAt("2026-10-13T13:00:00Z"))
        assertTrue(published.single().startsWith("Faltam 2 dias do seu teste do Saqz."))
        assertTrue(pushed.single().startsWith("Faltam 2 dias"))
    }

    @Test
    fun `dias restantes contam dias de calendario em Sao Paulo`() {
        // 02h UTC de 16/10 ainda é 23h de 15/10 em São Paulo.
        assertEquals(0, trialDaysLeft(Instant.parse("2026-10-15T09:00:00Z"), Instant.parse("2026-10-16T02:00:00Z")))
        assertEquals(1, trialDaysLeft(Instant.parse("2026-10-14T09:00:00Z"), Instant.parse("2026-10-16T02:00:00Z")))
    }

    private fun whatsAppOf(milestone: Int, usage: TrialUsage, daysLeft: Int = milestone.coerceAtLeast(0)) =
        trialEndingMessage(milestone, daysLeft, ends, usage).whatsApp

    private fun assertWhatsApp(text: String, label: String, url: String, actual: ReminderWhatsAppMessage) {
        assertEquals(text, actual.text)
        assertEquals(ReminderWhatsAppButton(label, url), actual.button)
    }

    @Test
    fun `faltam 3 dias segue o desenho com o grupo, os jogos e as presencas reais`() {
        assertWhatsApp(
            "*⏳ Faltam 3 dias de teste*\n\n🏐 *Vôlei do Parque*\n📋 *3 jogos* com lista automática\n✅ *24 presenças* confirmadas\n\n" +
                "📅 Seu teste termina em *15/10, às 12h*.\n\n" +
                "Deixe a próxima lista por conta do Saqz. Escolha um plano para continuar com os envios automáticos no WhatsApp.",
            "Ver planos", "https://saqz.app/assinar/", whatsAppOf(3, many),
        )
        assertWhatsApp(
            "*⏳ Faltam 3 dias de teste*\n\n🏐 *Vôlei do Parque*\n📋 *1 jogo* com lista automática\n✅ *8 presenças* confirmadas\n\n" +
                "📅 Seu teste termina em *15/10, às 12h*.\n\n" +
                "Quer que o Saqz cuide da lista do próximo jogo também? Veja os planos para o seu grupo.",
            "Ver planos", "https://saqz.app/assinar/", whatsAppOf(3, one),
        )
    }

    @Test
    fun `faltam 3 dias sem jogo com lista automatica ajuda a enviar a lista e abre os grupos`() {
        assertWhatsApp(
            "*⏳ Faltam 3 dias de teste*\n\nQue tal deixar o Saqz cuidar da próxima lista?\n\n" +
                "Abra seu grupo, confira a conexão com o WhatsApp e envie a lista. A turma responde pelos botões.\n\n" +
                "📅 Seu teste vai até *15/10, às 12h*.",
            "Abrir meus grupos", "https://saqz.app/criar/lista/?gestao", whatsAppOf(3, zero),
        )
    }

    @Test
    fun `ultimo dia segue o desenho e leva a escolha do plano`() {
        assertWhatsApp(
            "*⏰ Seu teste termina hoje às 12h*\n\nO *Vôlei do Parque* já registrou *24 presenças em 3 jogos*.\n\n" +
                "Sem um plano, os envios automáticos ficam pausados ao fim do teste.\n\nPara continuar, escolha um plano até as 12h.",
            "Escolher plano", "https://saqz.app/assinar/", whatsAppOf(0, many),
        )
        assertWhatsApp(
            "*⏰ Seu teste termina hoje às 12h*\n\nO *Vôlei do Parque* já registrou *8 presenças no primeiro jogo*.\n\n" +
                "Sem um plano, os envios automáticos ficam pausados ao fim do teste.\n\nPara continuar, escolha um plano até as 12h.",
            "Escolher plano", "https://saqz.app/assinar/", whatsAppOf(0, one),
        )
        assertWhatsApp(
            "*⏰ Seu teste termina hoje às 12h*\n\nCom o Saqz, você envia a lista no WhatsApp e a turma responde nos botões.\n\n" +
                "Escolha um plano para continuar organizando seus jogos depois do teste.",
            "Escolher plano", "https://saqz.app/assinar/", whatsAppOf(0, zero),
        )
    }

    @Test
    fun `tres dias depois do fim segue o desenho`() {
        assertWhatsApp(
            "*🏐 Bora marcar o próximo jogo?*\n\nSeu teste terminou e as listas automáticas do *Vôlei do Parque* estão pausadas.\n\n" +
                "A turma continua cadastrada. Assine para voltar a enviar as listas no WhatsApp.",
            "Escolher plano", "https://saqz.app/assinar/", whatsAppOf(-3, many, daysLeft = -3),
        )
        assertWhatsApp(
            "*🏐 Bora marcar o próximo jogo?*\n\nSeu teste terminou. Seus grupos estão pausados, mas os dados continuam salvos.\n\n" +
                "Escolha um plano para organizar os próximos jogos no Saqz.",
            "Escolher plano", "https://saqz.app/assinar/", whatsAppOf(-3, zero, daysLeft = -3),
        )
    }

    @Test
    fun `catorze dias depois do fim segue o desenho`() {
        assertWhatsApp(
            "*🏐 Seu grupo continua salvo*\n\nVai ter jogo do *Vôlei do Parque*?\n\n" +
                "Seu histórico continua no Saqz. Escolha um plano para voltar a mandar as listas pelo WhatsApp sem cadastrar a turma de novo.",
            "Ver planos", "https://saqz.app/assinar/", whatsAppOf(-14, one, daysLeft = -14),
        )
        assertWhatsApp(
            "*🏐 Seu grupo continua salvo*\n\nQuer voltar a organizar seus jogos no Saqz?\n\n" +
                "Escolha um plano para usar os grupos que você já criou.",
            "Ver planos", "https://saqz.app/assinar/", whatsAppOf(-14, zero, daysLeft = -14),
        )
    }

    @Test
    fun `o WhatsApp nunca leva URL no texto nem estatistica inventada`() {
        val all = listOf(3, 0, -3, -14).flatMap { milestone ->
            listOf(zero, one, many).map { whatsAppOf(milestone, it, if (milestone > 0) 3 else milestone) }
        }
        assertTrue(all.all { it.button != null && "http" !in it.text && "saqz.app" !in it.text })
        // Jogos organizados, atletas e caixa do uso geral do teste não entram: só jogos com lista automática e presenças.
        assertTrue(all.none { "atleta" in it.text || "caixa" in it.text || "R$" in it.text || "organizado" in it.text })
        // Sem jogo com lista automática, nenhum número de jogos ou presenças (nem do uso geral) vira estatística no texto.
        val semLista = listOf(3, 0, -3, -14).map { whatsAppOf(it, zero, if (it > 0) 3 else it).text }
        assertTrue(semLista.none { Regex("""\d+ (jogo|jogos|presença|presenças)""").containsMatchIn(it) })
    }

    @Test
    fun `singular, presenca zero e grupo sem nome ficam sem numero inventado`() {
        val single = whatsAppOf(3, one.copy(automaticConfirmations = 1)).text
        assertTrue("📋 *1 jogo* com lista automática\n✅ *1 presença* confirmada\n" in single)

        val noPresence = whatsAppOf(3, one.copy(automaticConfirmations = 0)).text
        assertTrue("✅" !in noPresence && "presença" !in noPresence)
        assertTrue("já teve *1 jogo* com lista automática." in whatsAppOf(0, one.copy(automaticConfirmations = 0)).text)

        val unnamed = many.copy(automaticGroup = null)
        assertTrue("🏐" !in whatsAppOf(3, unnamed).text)
        assertTrue(whatsAppOf(0, unnamed).text.contains("Seu grupo já registrou *24 presenças em 3 jogos*."))
        assertTrue(whatsAppOf(-3, unnamed).text.contains("listas automáticas do seu grupo estão pausadas."))
        assertTrue(whatsAppOf(-14, unnamed, -14).text.contains("Vai ter jogo do seu grupo?"))
    }

    @Test
    fun `nome do grupo nao quebra o negrito nem leva endereco web`() {
        val risky = many.copy(automaticGroup = "  *Vôlei* _da_\n~Orla~ https://x.example/a www.y.example  `time` ")
        val text = whatsAppOf(3, risky).text
        assertTrue("🏐 *Vôlei da Orla time*\n" in text)
        assertTrue("http" !in text && "www" !in text)
        assertEquals(null, whatsAppName("  *_~`  "))
        assertEquals(60, whatsAppName("a".repeat(100))!!.length)
    }

    @Test
    fun `horario da 1h usa a`() {
        val oneAm = Instant.parse("2026-10-15T04:00:00Z") // 1h em São Paulo
        val text = trialEndingMessage(0, 0, oneAm, many).whatsApp.text
        assertTrue("termina hoje à 1h*" in text && "até a 1h." in text)
    }

    @Test
    fun `no run cada marco leva o botao certo ao WhatsApp`() {
        assertEquals(1, runAt("2026-10-12T13:00:00Z"))
        assertEquals(1, runAt("2026-10-15T13:00:00Z"))
        assertEquals(1, runAt("2026-10-18T13:00:00Z"))
        assertEquals(1, runAt("2026-10-29T13:00:00Z"))
        assertEquals(
            listOf("Abrir meus grupos", "Escolher plano", "Escolher plano", "Ver planos"),
            whatsApp.map { it.button?.label },
        )
        assertEquals(
            listOf(WHATSAPP_GROUPS_URL, WHATSAPP_PLANS_URL, WHATSAPP_PLANS_URL, WHATSAPP_PLANS_URL),
            whatsApp.map { it.button?.url },
        )
    }

    @Test
    fun `rodada perdida do primeiro aviso diz quantos dias faltam no WhatsApp tambem`() {
        currentUsage = many
        assertEquals(1, runAt("2026-10-13T13:00:00Z"))
        assertTrue(whatsApp.single().text.startsWith("*⏳ Faltam 2 dias de teste*"))
    }

    @Test
    fun `central e push continuam com o texto de sempre`() {
        for ((milestone, daysLeft, use, expected) in listOf(
            Quad(3, 3, many, "Faltam 3 dias do seu teste do Saqz. 3 jogos com lista automática e 24 presenças. Veja os planos."),
            Quad(3, 3, one, "Faltam 3 dias do seu teste do Saqz. Sua primeira lista já funcionou. Confira o próximo jogo do grupo."),
            Quad(3, 2, zero, "Faltam 2 dias do seu teste do Saqz. Confira a conexão com o WhatsApp e envie sua primeira lista."),
            Quad(0, 0, many, "Seu teste termina hoje às 12h. 3 jogos com lista automática e 24 presenças. Veja os planos."),
            Quad(0, 0, zero, "Seu teste termina hoje às 12h. Confira a conexão com o WhatsApp e envie sua primeira lista."),
        )) {
            val message = trialEndingMessage(milestone, daysLeft, ends, use)
            assertEquals(expected, message.push)
            assertEquals(if (use.automaticGames >= 2) "$expected $SUBSCRIBE_URL" else expected, message.body)
        }
        val after3 = trialEndingMessage(-3, -3, ends, many)
        assertEquals("Sua galera está esperando: seus grupos estão congelados. Assine para voltar de onde parou. Assinar agora: https://saqz.app/assinar", after3.body)
        assertEquals("Sua galera está esperando: seus grupos estão congelados. Assine para voltar de onde parou.", after3.push)
        val after14 = trialEndingMessage(-14, -14, ends, zero)
        assertEquals("Seus grupos e o histórico seguem guardados. Quando quiser voltar, é só assinar. Assinar agora: https://saqz.app/assinar", after14.body)
        assertEquals("Seus grupos e o histórico seguem guardados. Quando quiser voltar, é só assinar.", after14.push)
    }

    @Test
    fun `aviso programado, oferta do dia e vespera suprimem central, push e WhatsApp`() {
        prompts = FakePrompts(schedule = TrialSchedule(LocalDate.parse("2026-10-16"), 3_990, "TITULAR", "MONTHLY"))
        assertEquals(0, runAt("2026-10-12T13:00:00Z"))
        prompts = FakePrompts(offerDate = LocalDate.parse("2026-10-12"))
        assertEquals(0, runAt("2026-10-12T13:00:00Z"))
        prompts = FakePrompts()
        assertEquals(0, runAt("2026-10-14T13:00:00Z")) // vespera
        assertTrue(published.isEmpty() && pushed.isEmpty() && whatsApp.isEmpty() && store.claimed.isEmpty())
        // Oferta de outro dia não suprime.
        prompts = FakePrompts(offerDate = LocalDate.parse("2026-10-11"))
        assertEquals(1, runAt("2026-10-12T13:00:00Z"))
        assertEquals(1, whatsApp.size)
    }

    private data class Quad(val milestone: Int, val daysLeft: Int, val usage: TrialUsage, val expected: String)

    private class FakePrompts(private val schedule: TrialSchedule? = null, private val offerDate: LocalDate? = null) : TrialPromptStore {
        override fun schedule(owner: UUID) = schedule
        override fun record(owner: UUID, id: String, due: LocalDate, cents: Long, now: Instant) = Unit
        override fun offerDate(owner: UUID) = offerDate
        override fun claimOffer(owner: UUID, day: LocalDate) = true
        override fun lastPromptDate(ownerUserId: UUID): LocalDate? = null
        override fun markPrompted(ownerUserId: UUID, date: LocalDate) = true
    }

    private class FakeStore(private val trial: OrganizerTrial) : TrialEndingRepository {
        val claimed = mutableSetOf<Int>()

        override fun around(now: Instant, ahead: Duration, behind: Duration) =
            listOf(trial).filter { it.endsAt > now.minus(behind) && it.endsAt <= now.plus(ahead) }

        override fun claim(ownerUserId: UUID, due: List<Int>): Boolean {
            val fresh = due.filter { claimed.add(it) }
            return due.min() in fresh
        }

        override fun release(ownerUserId: UUID, milestone: Int) {
            claimed.remove(milestone)
        }
    }
}
