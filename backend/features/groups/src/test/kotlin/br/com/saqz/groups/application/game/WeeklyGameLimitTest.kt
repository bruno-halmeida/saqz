package br.com.saqz.groups.application.game

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.application.game.series.ReleasableOccurrence
import br.com.saqz.groups.application.game.series.ReleasableOccurrenceRepository
import br.com.saqz.groups.application.game.series.ReleaseSeriesOccurrences
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.game.CreateGameInput
import br.com.saqz.groups.domain.game.Game
import br.com.saqz.groups.domain.game.GameDraftInput
import br.com.saqz.groups.domain.game.GameDraftValidation
import br.com.saqz.groups.domain.game.GameDraftValidator
import br.com.saqz.groups.domain.game.GameMutation
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.game.GameVenueInput
import br.com.saqz.groups.domain.game.GameVenueSnapshot
import br.com.saqz.groups.domain.game.GroupGameDefaults
import br.com.saqz.sharedkernel.subscription.GameCreationHorizon
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class WeeklyGameLimitTest {
    private val actor = UUID.randomUUID()
    private val groupId = UUID.randomUUID()
    private val gameId = UUID.randomUUID()
    private val clock = Clock.fixed(Instant.parse("2026-08-01T12:00:00Z"), ZoneOffset.UTC)

    // 12/08/2026 é quarta: a semana vai de segunda 10/08 a domingo 16/08.
    private val wednesday = LocalDate.of(2026, 8, 12)
    private val monday = LocalDate.of(2026, 8, 10)

    @Test fun `calendar week runs from monday to sunday`() {
        assertEquals(monday, monday.weekStart())
        assertEquals(monday, wednesday.weekStart())
        assertEquals(monday, LocalDate.of(2026, 8, 16).weekStart())
        assertEquals(LocalDate.of(2026, 8, 17), LocalDate.of(2026, 8, 17).weekStart())
        // Virada de ano: segunda 28/12/2026 até domingo 03/01/2027.
        assertEquals(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3).weekStart())
    }

    @Test fun `no limit neither locks nor counts`() {
        val ledger = FakeLedger()
        WeeklyGameRoom.require(ledger, null, groupId, wednesday, null)
        assertEquals(listOf(1, 2, 3), WeeklyGameRoom.fitting(ledger, null, groupId, listOf(1, 2, 3)) { wednesday })
        assertTrue(WeeklyGameRoom.hasRoomForOccurrence(ledger, null, groupId, wednesday))
        assertEquals(0, ledger.locks)
        assertTrue(ledger.counts.isEmpty())
    }

    @Test fun `visible game is refused when the week already has the plan limit`() {
        val ledger = FakeLedger(mapOf(monday to 1))
        val refused = assertFailsWith<WeeklyGameLimitReachedException> {
            WeeklyGameRoom.require(ledger, 1, groupId, wednesday, gameId)
        }
        assertEquals(1, refused.limit)
        assertEquals(monday, refused.weekStart)
        assertEquals(1, ledger.locks)
        // Conta só o que o gestor vê e sem o próprio jogo.
        assertEquals(listOf(Count(monday, gameId, includeHidden = false)), ledger.counts)
        WeeklyGameRoom.require(ledger, 1, groupId, monday.plusWeeks(1), gameId)
    }

    @Test fun `series keeps the earliest occurrence of each week and skips full weeks`() {
        val ledger = FakeLedger(mapOf(monday.plusWeeks(1) to 1))
        val tuesday = monday.plusDays(1)
        val thursday = monday.plusDays(3)
        val candidates = listOf(thursday, tuesday, tuesday.plusWeeks(1), tuesday.plusWeeks(2), thursday.plusWeeks(2))

        val kept = WeeklyGameRoom.fitting(ledger, 1, groupId, candidates) { it }

        // Ordem recebida preservada; a terça vence a quinta na mesma semana; a semana já cheia não ganha nada.
        assertEquals(listOf(tuesday, tuesday.plusWeeks(2)), kept)
        assertTrue(ledger.counts.all { it.includeHidden })
        assertEquals(3, ledger.counts.size)
    }

    @Test fun `occurrence fits only while the week has room counting hidden ones`() {
        val ledger = FakeLedger(mapOf(monday to 1))
        assertEquals(false, WeeklyGameRoom.hasRoomForOccurrence(ledger, 1, groupId, wednesday))
        assertEquals(true, WeeklyGameRoom.hasRoomForOccurrence(ledger, 1, groupId, wednesday.plusWeeks(1)))
        assertTrue(ledger.counts.all { it.includeHidden })
    }

    @Test fun `titular create is refused in a full week without writing`() {
        val fixture = fixture(weekCounts = mapOf(monday to 1))

        assertFailsWith<WeeklyGameLimitReachedException> { fixture.create.execute(actor, groupId, gameId, createInput()) }

        assertTrue(fixture.repository.creates.isEmpty())
        assertTrue(fixture.repository.yielded.isEmpty())
        assertEquals(listOf(Count(monday, null, includeHidden = false)), fixture.ledger.counts)
    }

    @Test fun `titular create passes in an empty week and other plans are never counted`() {
        val titular = fixture(weekCounts = emptyMap())
        assertIs<GameCommandResult.Success>(titular.create.execute(actor, groupId, gameId, createInput()))
        assertEquals(1, titular.ledger.locks)

        val organizador = fixture(weekCounts = mapOf(monday to 5), limit = null)
        assertIs<GameCommandResult.Success>(organizador.create.execute(actor, groupId, gameId, createInput()))
        assertEquals(0, organizador.ledger.locks)
    }

    @Test fun `edit inside the same week is not counted again`() {
        val fixture = fixture(weekCounts = mapOf(monday to 1))
        val sunday = draft(LocalDate.of(2026, 8, 16), Instant.parse("2026-08-16T22:30:00Z"))

        assertIs<GameCommandResult.Success>(fixture.edit.execute(actor, groupId, gameId, 1, sunday))
        assertTrue(fixture.ledger.counts.isEmpty())
    }

    @Test fun `edit that moves the game into a full week is refused without writing`() {
        val nextMonday = monday.plusWeeks(1)
        val fixture = fixture(weekCounts = mapOf(nextMonday to 1))
        val moved = draft(nextMonday.plusDays(2), Instant.parse("2026-08-19T22:30:00Z"))

        assertFailsWith<WeeklyGameLimitReachedException> { fixture.edit.execute(actor, groupId, gameId, 1, moved) }

        assertTrue(fixture.repository.updates.isEmpty())
        assertEquals(listOf(Count(nextMonday, gameId, includeHidden = false)), fixture.ledger.counts)
    }

    @Test fun `publish counts the other visible games of the week`() {
        val full = fixture(weekCounts = mapOf(monday to 1))
        assertFailsWith<WeeklyGameLimitReachedException> {
            full.lifecycle.execute(actor, groupId, gameId, 1, GameMutation.PUBLISH, enforceTiming = false)
        }
        assertTrue(full.repository.updates.isEmpty())
        assertEquals(listOf(Count(monday, gameId, includeHidden = false)), full.ledger.counts)

        val free = fixture(weekCounts = emptyMap())
        val published = free.lifecycle.execute(actor, groupId, gameId, 1, GameMutation.PUBLISH, enforceTiming = false)
        assertEquals(GameStatus.PUBLISHED, assertIs<GameCommandResult.Success>(published).game.status)
    }

    @Test fun `cancel is never limited`() {
        val fixture = fixture(weekCounts = mapOf(monday to 9), status = GameStatus.PUBLISHED)
        assertIs<GameCommandResult.Success>(fixture.lifecycle.execute(actor, groupId, gameId, 1, GameMutation.CANCEL))
        assertTrue(fixture.ledger.counts.isEmpty())
    }

    @Test fun `series release leaves the occurrence in draft quietly when the week is full`() {
        val fixture = fixture(weekCounts = mapOf(monday to 1))
        val failures = mutableListOf<String>()
        val occurrences = object : ReleasableOccurrenceRepository {
            override fun nextOccurrences(after: Instant, groupId: UUID?) =
                listOf(ReleasableOccurrence(this@WeeklyGameLimitTest.groupId, gameId, 1, actor, START))
        }
        val release = ReleaseSeriesOccurrences(occurrences, fixture.lifecycle, GameCreationHorizon.Unlimited, clock) { what, _ -> failures += what }

        release.releaseAll()

        assertTrue(failures.isEmpty())
        assertTrue(fixture.repository.updates.isEmpty())
    }

    private data class Count(val weekStart: LocalDate, val excluding: UUID?, val includeHidden: Boolean)

    private class FakeLedger(private val weeks: Map<LocalDate, Int> = emptyMap()) : WeeklyGameLedger {
        var locks = 0
        val counts = mutableListOf<Count>()
        override fun lock(groupId: UUID) { locks++ }
        override fun count(groupId: UUID, weekStart: LocalDate, excludingGameId: UUID?, includeHidden: Boolean): Int {
            counts += Count(weekStart, excludingGameId, includeHidden)
            return weeks[weekStart] ?: 0
        }
    }

    private class FakeRepository(private val current: GameCommandContext) : GameCommandRepository {
        val creates = mutableListOf<Game>()
        val updates = mutableListOf<Game>()
        val yielded = mutableListOf<UUID?>()
        override fun creationContext(actor: UUID, groupId: UUID) = GameCreationContext(GroupRole.OWNER, defaults())
        override fun recurringConflict(groupId: UUID, startsAt: Instant, durationMinutes: Int, excludingGameId: UUID?): UUID? = null
        override fun yieldHiddenOccurrences(groupId: UUID, startsAt: Instant, durationMinutes: Int, excludingGameId: UUID?) {
            yielded += excludingGameId
        }
        override fun find(actor: UUID, groupId: UUID, gameId: UUID) = current
        override fun create(game: Game): GameWriteResult { creates += game; return GameWriteResult.Saved(game) }
        override fun update(game: Game, expectedVersion: Long): GameWriteResult {
            updates += game
            return GameWriteResult.Saved(game.copy(version = expectedVersion + 1))
        }
    }

    private class Fixture(
        val create: CreateGame,
        val edit: EditGame,
        val lifecycle: ChangeGameLifecycle,
        val repository: FakeRepository,
        val ledger: FakeLedger,
    )

    private fun fixture(weekCounts: Map<LocalDate, Int>, limit: Int? = 1, status: GameStatus = GameStatus.DRAFT): Fixture {
        val transaction = object : TransactionRunner { override fun <T> inTransaction(block: () -> T): T = block() }
        val snapshot = assertIs<GameDraftValidation.Valid>(GameDraftValidator.validate(draft(wednesday, START))).snapshot
        val repository = FakeRepository(GameCommandContext(GroupRole.OWNER, Game(gameId, groupId, snapshot, status, 1)))
        val ledger = FakeLedger(weekCounts)
        val quota = WeeklyGameQuota({ id -> check(id == groupId); limit }, ledger)
        val effects = GameSideEffectPort { _, _, _ -> }
        return Fixture(
            CreateGame(transaction, repository, clock, weekly = quota),
            EditGame(transaction, repository, effects, clock, weekly = quota),
            ChangeGameLifecycle(transaction, repository, effects, clock, weekly = quota),
            repository,
            ledger,
        )
    }

    private fun draft(date: LocalDate, startsAt: Instant) = GameDraftInput(
        "Treino",
        GameVenueInput(UUID.randomUUID(), "Arena Central", "Rua das Flores 100", "Quadra 2"),
        date,
        LocalTime.of(19, 30),
        "America/Sao_Paulo",
        startsAt,
        90,
        24,
        startsAt.minusSeconds(3600),
        2500,
        null,
    )

    private fun createInput() = CreateGameInput(
        title = null,
        localDate = wednesday,
        localTime = LocalTime.of(19, 30),
        zoneId = "America/Sao_Paulo",
        startsAt = START,
        capacity = null,
        confirmationDeadline = null,
    )

    private companion object {
        val START: Instant = Instant.parse("2026-08-12T22:30:00Z")

        fun defaults() = GroupGameDefaults(
            title = "Treino padrão",
            venue = GameVenueSnapshot(UUID.randomUUID(), "Arena Central", "Rua das Flores 100", "Quadra 2"),
            durationMinutes = 90,
            capacity = 24,
            confirmationLeadMinutes = 180,
            gameFeeCents = 2500,
        )
    }
}
