package br.com.saqz.groups.application.onboarding

import br.com.saqz.groups.domain.group.GroupValidationError
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class CreateGroupWithFirstGameTest {
    private val saoPaulo = ZoneId.of("America/Sao_Paulo")
    private val eight = LocalTime.of(20, 0)

    // Quinta, 3/12/2026, 19:00 em São Paulo.
    private val thursdayEvening = Instant.parse("2026-12-03T22:00:00Z")

    @Test
    fun `the game today counts while it has not started`() {
        val (date, startsAt) = CreateGroupWithFirstGame.firstOccurrence(DayOfWeek.THURSDAY, eight, saoPaulo, thursdayEvening)
        assertEquals(LocalDate.of(2026, 12, 3), date)
        assertEquals(Instant.parse("2026-12-03T23:00:00Z"), startsAt)
    }

    @Test
    fun `a time that already passed today goes to next week`() {
        val (date, _) = CreateGroupWithFirstGame.firstOccurrence(DayOfWeek.THURSDAY, LocalTime.of(18, 0), saoPaulo, thursdayEvening)
        assertEquals(LocalDate.of(2026, 12, 10), date)
        // Começando agora também não conta: o jogo precisa estar no futuro, como na série.
        val (exact, _) = CreateGroupWithFirstGame.firstOccurrence(DayOfWeek.THURSDAY, LocalTime.of(19, 0), saoPaulo, thursdayEvening)
        assertEquals(LocalDate.of(2026, 12, 10), exact)
    }

    @Test
    fun `another weekday is the next one ahead`() {
        assertEquals(LocalDate.of(2026, 12, 7), CreateGroupWithFirstGame.firstOccurrence(DayOfWeek.MONDAY, eight, saoPaulo, thursdayEvening).first)
        assertEquals(LocalDate.of(2026, 12, 4), CreateGroupWithFirstGame.firstOccurrence(DayOfWeek.FRIDAY, eight, saoPaulo, thursdayEvening).first)
        assertEquals(LocalDate.of(2026, 12, 9), CreateGroupWithFirstGame.firstOccurrence(DayOfWeek.WEDNESDAY, eight, saoPaulo, thursdayEvening).first)
    }

    @Test
    fun `the date follows the group zone, not UTC`() {
        // 01:00 UTC de sexta ainda é quinta, 22:00, em São Paulo: o jogo das 23:00 de quinta é hoje.
        val lateThursday = Instant.parse("2026-12-04T01:00:00Z")
        val (date, _) = CreateGroupWithFirstGame.firstOccurrence(DayOfWeek.THURSDAY, LocalTime.of(23, 0), saoPaulo, lateThursday)
        assertEquals(LocalDate.of(2026, 12, 3), date)
    }

    @Test
    fun `the first game id is stable per group and differs between groups`() {
        val group = UUID.randomUUID()
        assertEquals(CreateGroupWithFirstGame.firstGameId(group), CreateGroupWithFirstGame.firstGameId(group))
        assertNotEquals(CreateGroupWithFirstGame.firstGameId(group), CreateGroupWithFirstGame.firstGameId(UUID.randomUUID()))
    }

    @Test
    fun `group profile errors come back with the names the web sends`() {
        val mapped = listOf(
            "name", "modality", "timeZone", "defaultVenue", "defaultVenue.name", "regularSlots[0].durationMinutes",
            "defaultCapacity", "defaultGameFeeCents", "defaultNoGameFee",
        ).map { CreateGroupWithFirstGame.groupField(GroupValidationError(it, "x")).field }
        assertEquals(
            listOf(
                "group.name", "group.modality", "timeZone", "game.venue", "game.venue.name", "game.durationMinutes",
                "game.capacity", "game.gameFeeCents", "game.noGameFee",
            ),
            mapped,
        )
    }
}
