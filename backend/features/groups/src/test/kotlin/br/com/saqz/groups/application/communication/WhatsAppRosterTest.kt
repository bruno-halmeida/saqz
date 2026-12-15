package br.com.saqz.groups.application.communication

import br.com.saqz.groups.domain.AthletePosition.CENTRAL
import br.com.saqz.groups.domain.AthletePosition.LEVANTADOR
import br.com.saqz.groups.domain.AthletePosition.LIBERO
import br.com.saqz.groups.domain.AthletePosition.OPOSTO
import br.com.saqz.groups.domain.AthletePosition.PONTA
import br.com.saqz.groups.domain.attendance.GameSystem
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A lista do jogo como o grupo do WhatsApp a recebe (lista da manhã, atualização, primeira lista, lista completa): jogo,
 * local, endereço, prioridade dos mensalistas só enquanto vale, vagas, confirmados numerados (inclusive cada vaga vazia,
 * por posição no 5-1) e espera sem número. A central e o push seguem com o [reminderBody], que não muda.
 */
class WhatsAppRosterTest {
    // Sábado, 19/12/2026 às 19:00 em São Paulo (UTC-3): prazo dos mensalistas às 18:00 do mesmo dia.
    private val startsAt = Instant.parse("2026-12-19T22:00:00Z")
    private val deadline = Instant.parse("2026-12-19T21:00:00Z")
    private val now = Instant.parse("2026-12-16T12:00:00Z")
    private val gameBlock = "📅 *Jogo:* sábado, 19/12 às 19:00\n📍 *Local:* Arena Sol · Quadra 2"

    @Test fun `six zero numbers the confirmed up to the capacity and the waitlist never has numbers`() {
        val roster = roster(
            GameSystem.SIX_ZERO, emptyMap(),
            confirmed = listOf("Alice Monteiro", "Caio", "Bia").map(::RosterEntry),
            waitlisted = listOf("Duda", "Rafa").map(::RosterEntry),
            numberedWaitlist = true,
        )
        assertEquals(
            "$gameBlock\nRua das Acácias, 120 · Jardim Sol\n*Prioridade dos Mensalistas* até *sábado às 18:00*.\n*Vagas:* 3/6\n\n" +
                "✅ *Confirmados:*\n1. Alice Monteiro\n2. Caio\n3. Bia\n4.\n5.\n6.\n\n" +
                "⏱️ *Lista de espera:*\nDuda\nRafa",
            whatsAppRoster(game(6), roster, now),
        )
    }

    @Test fun `the first list of a fresh game shows only the owner and every other slot as a bare number`() {
        val roster = roster(GameSystem.SIX_ZERO, emptyMap(), confirmed = listOf(RosterEntry("Léo")))
        assertEquals(
            "$gameBlock\nRua das Acácias, 120 · Jardim Sol\n*Prioridade dos Mensalistas* até *sábado às 18:00*.\n*Vagas:* 1/4\n\n" +
                "✅ *Confirmados:*\n1. Léo\n2.\n3.\n4.",
            whatsAppRoster(game(4), roster, now),
        )
    }

    @Test fun `a game without a system prints the same numbered list as six zero`() {
        val legacy = ReminderRoster(listOf("Ana", "Bia"), listOf("Caio"), listOf("Dora"))
        assertEquals(
            "$gameBlock\nRua das Acácias, 120 · Jardim Sol\n*Prioridade dos Mensalistas* até *sábado às 18:00*.\n*Vagas:* 2/3\n\n" +
                "✅ *Confirmados:*\n1. Ana\n2. Bia\n3.\n\n⏱️ *Lista de espera:*\nCaio\n\n❌ *Fora:*\nDora",
            whatsAppRoster(game(3), legacy, now),
        )
    }

    @Test fun `five one lists every position with its own numbered vacancies and the waitlist by position without numbers`() {
        val roster = roster(
            GameSystem.FIVE_ONE,
            mapOf(LEVANTADOR to 1, PONTA to 2, CENTRAL to 2, OPOSTO to 1, LIBERO to 0),
            confirmed = listOf(RosterEntry("Alice", LEVANTADOR), RosterEntry("Caio", PONTA), RosterEntry("Bia", CENTRAL)),
            waitlisted = listOf(RosterEntry("Duda", LEVANTADOR), RosterEntry("Rafa", PONTA)),
            declined = listOf(RosterEntry("Marina")),
            numberedWaitlist = true,
        )
        assertEquals(
            "$gameBlock\nRua das Acácias, 120 · Jardim Sol\n*Prioridade dos Mensalistas* até *sábado às 18:00*.\n*Vagas:* 3/6\n\n" +
                "✅ *Confirmados:*\nLevantadores(as):\n1. Alice\n\nPonteiros(as):\n1. Caio\n2.\n\nCentrais:\n1. Bia\n2.\n\nOpostos(as):\n1.\n\n" +
                "⏱️ *Lista de espera:*\nLevantadores(as):\nDuda\n\nPonteiros(as):\nRafa\n\n" +
                "❌ *Fora:*\nSem posição:\nMarina",
            whatsAppRoster(game(6), roster, now),
        )
    }

    @Test fun `a full list says so and keeps every confirmed number`() {
        val roster = roster(
            GameSystem.SIX_ZERO, emptyMap(),
            confirmed = listOf("Alice", "Caio", "Bia", "Felipe").map(::RosterEntry),
            waitlisted = listOf("Duda", "Rafa").map(::RosterEntry),
        )
        val text = whatsAppRoster(game(4), roster, now)
        assertTrue("\n*Vagas:* 4/4 · Lista completa\n\n" in text, text)
        assertTrue("✅ *Confirmados:*\n1. Alice\n2. Caio\n3. Bia\n4. Felipe\n\n⏱️ *Lista de espera:*\nDuda\nRafa" in text, text)
    }

    @Test fun `the monthly priority line only shows while it is still in force`() {
        val roster = roster(GameSystem.SIX_ZERO, emptyMap())
        val line = "*Prioridade dos Mensalistas*"
        assertTrue(line in whatsAppRoster(game(4), roster, now))
        // Prioridade desligada no grupo, prazo vencido, sem prazo ou prazo que não vem antes do jogo: sem a linha.
        assertFalse(line in whatsAppRoster(game(4).copy(mensalistaPriority = false), roster, now))
        assertFalse(line in whatsAppRoster(game(4), roster, deadline))
        assertFalse(line in whatsAppRoster(game(4), roster, deadline.plusSeconds(60)))
        assertFalse(line in whatsAppRoster(game(4).copy(confirmationDeadline = null), roster, now))
        assertFalse(line in whatsAppRoster(game(4).copy(confirmationDeadline = startsAt), roster, now))
        assertTrue(line in whatsAppRoster(game(4).copy(startsAt = null), roster, now))
    }

    @Test fun `the deadline is printed in Sao Paulo time with zero padded minutes`() {
        val text = whatsAppRoster(game(4).copy(confirmationDeadline = Instant.parse("2026-12-18T11:05:00Z")), roster(GameSystem.SIX_ZERO, emptyMap()), now)
        assertTrue("\n*Prioridade dos Mensalistas* até *sexta às 08:05*.\n" in text, text)
    }

    @Test fun `address and court are optional and nothing is labeled as observation`() {
        val bare = whatsAppRoster(
            game(4).copy(address = null, court = null, mensalistaPriority = false, confirmationDeadline = null),
            roster(GameSystem.SIX_ZERO, emptyMap()), now,
        )
        assertEquals("📅 *Jogo:* sábado, 19/12 às 19:00\n📍 *Local:* Arena Sol\n*Vagas:* 0/4\n\n✅ *Confirmados:*\n1.\n2.\n3.\n4.", bare)
        val blank = whatsAppRoster(game(4).copy(address = "  ", court = "  "), roster(GameSystem.SIX_ZERO, emptyMap()), now)
        assertTrue(blank.startsWith("📅 *Jogo:* sábado, 19/12 às 19:00\n📍 *Local:* Arena Sol\n*Prioridade"), blank)
        listOf(bare, blank, whatsAppRoster(game(4), roster(GameSystem.SIX_ZERO, emptyMap()), now)).forEach {
            assertFalse(it.contains("Observação"), it)
        }
    }

    @Test fun `without a capacity there is no vacancies line and the confirmed stay numbered`() {
        val text = whatsAppRoster(
            game(4).copy(capacity = null, address = null, mensalistaPriority = false),
            roster(GameSystem.SIX_ZERO, emptyMap(), confirmed = listOf(RosterEntry("Ana"))), now,
        )
        assertEquals("$gameBlock\n\n✅ *Confirmados:*\n1. Ana", text)
    }

    @Test fun `a long list is cut on a name boundary at the body limit`() {
        val names = (1..400).map { RosterEntry("Atleta de nome comprido número %03d".format(it)) }
        val text = whatsAppRoster(game(400), roster(GameSystem.SIX_ZERO, emptyMap(), confirmed = names), now)
        assertTrue(text.length <= REMINDER_BODY_LIMIT, "${text.length}")
        assertTrue(text.endsWith("\n…"))
        assertTrue(text.removeSuffix("\n…").lines().last().matches(Regex("\\d+\\. Atleta de nome comprido número \\d{3}")), text.takeLast(80))
    }

    @Test fun `the central body keeps its own format with the numbered waitlist`() {
        val roster = roster(
            GameSystem.SIX_ZERO, emptyMap(), confirmed = listOf(RosterEntry("Ana")), waitlisted = listOf("Caio", "Duda").map(::RosterEntry),
            numberedWaitlist = true,
        )
        val central = reminderBody(game(2), roster, now)
        assertTrue(central.startsWith("Jogo: sábado, 19/12 às 19:00\nLocal: Arena Sol"), central)
        assertTrue("🕒 Lista de espera:\n1. Caio\n2. Duda" in central, central)
    }

    @Test fun `the game details put day, time, venue and court in two lines`() {
        assertEquals(
            "📅 *Jogo:* sábado, 19/12 às 19:00\n📍 *Local:* Arena Sol · Quadra 2",
            gameDetails(LocalDate.of(2026, 12, 19), LocalTime.of(19, 0), "Arena Sol", " Quadra 2 "),
        )
        assertEquals("📅 *Jogo:* sábado, 19/12 às 19:00\n📍 *Local:* Arena Sol", gameDetails(LocalDate.of(2026, 12, 19), LocalTime.of(19, 0), "Arena Sol", null))
        assertEquals("📅 *Jogo:* sábado, 19/12 às 19:00\n📍 *Local:* Arena Sol", gameDetails(LocalDate.of(2026, 12, 19), LocalTime.of(19, 0), "Arena Sol", ""))
    }

    @Test fun `the cancellation text has the group name, the short notice and the game details only in the body`() {
        val details = gameDetails(LocalDate.of(2026, 12, 19), LocalTime.of(19, 0), "Arena Sol", "Quadra 2")
        assertEquals(
            "Vôlei do Parque\nO jogo abaixo foi *cancelado*.\n\n📅 *Jogo:* sábado, 19/12 às 19:00\n📍 *Local:* Arena Sol · Quadra 2",
            gameCancelledGroupText("Vôlei do Parque", details, "O jogo de sábado 19/12 às 19h00 foi cancelado."),
        )
        // Sem o jogo, vale o aviso gravado, que já diz dia e hora.
        assertEquals(
            "Vôlei do Parque\nO jogo de sábado 19/12 às 19h00 foi cancelado.",
            gameCancelledGroupText(" Vôlei do Parque ", null, "O jogo de sábado 19/12 às 19h00 foi cancelado."),
        )
    }

    @Test fun `the list the organizer sends has the three buttons as links and no guest line without a guest link`() {
        val body = "📅 *Jogo:* sábado, 19/12 às 19:00"
        assertEquals(
            "*Lista do Vôlei do Parque*\n$body\n\n😍 Vou, me confirma!\nhttps://l/c\n\n😢 Não conseguirei ir!\nhttps://l/d\n\n👥 Chamar convidado\nhttps://l/g",
            sharedListText("Vôlei do Parque", body, "https://l/c", "https://l/d", "https://l/g"),
        )
        val withoutGuest = sharedListText("Vôlei do Parque", body, "https://l/c", "https://l/d")
        assertTrue(withoutGuest.endsWith("😢 Não conseguirei ir!\nhttps://l/d"), withoutGuest)
        assertNull(Regex("Chamar convidado").find(withoutGuest))
    }

    private fun game(capacity: Int) = ReminderGame(
        localDate = LocalDate.of(2026, 12, 19),
        localTime = LocalTime.of(19, 0),
        venue = "Arena Sol",
        confirmationDeadline = deadline,
        capacity = capacity,
        mensalistaPriority = true,
        address = "Rua das Acácias, 120 · Jardim Sol",
        court = "Quadra 2",
        startsAt = startsAt,
    )

    private fun roster(
        system: GameSystem,
        slots: Map<br.com.saqz.groups.domain.AthletePosition, Int>,
        confirmed: List<RosterEntry> = emptyList(),
        waitlisted: List<RosterEntry> = emptyList(),
        declined: List<RosterEntry> = emptyList(),
        numberedWaitlist: Boolean = false,
    ) = ReminderRoster(
        confirmed.map { it.name }, waitlisted.map { it.name }, declined.map { it.name },
        RosterLayout(system, slots, confirmed, waitlisted, declined, numberedWaitlist),
    )
}
