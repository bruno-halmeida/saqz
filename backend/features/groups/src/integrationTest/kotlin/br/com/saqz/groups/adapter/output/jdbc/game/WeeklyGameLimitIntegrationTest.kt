package br.com.saqz.groups.adapter.output.jdbc.game

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.application.game.WeeklyGameAllowance
import br.com.saqz.groups.application.game.WeeklyGameLimitReachedException
import br.com.saqz.groups.application.game.WeeklyGameRoom
import br.com.saqz.groups.application.game.recurrence.GameIdFactory
import br.com.saqz.groups.application.game.recurrence.MaterializeWeeklySeries
import br.com.saqz.groups.domain.game.GameVenueSnapshot
import br.com.saqz.groups.domain.game.recurrence.WeeklySeriesRule
import br.com.saqz.groups.domain.game.recurrence.WeeklySlotRule
import br.com.saqz.groups.testing.allGroupFeatureMigrationLocations
import br.com.saqz.postgrestesting.TestPostgres
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.jdbc.datasource.DriverManagerDataSource
import java.sql.Connection
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Limite semanal do Titular no banco: contagem, rotina da série e duas escritas simultâneas na mesma semana. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WeeklyGameLimitIntegrationTest {
    private lateinit var dataSource: DriverManagerDataSource

    @BeforeEach fun resetDatabase() {
        dataSource = TestPostgres.migrated(*allGroupFeatureMigrationLocations(), owner = this).dataSource
    }

    @Test fun `series with two slots a week keeps only the first game of each calendar week`() {
        val fixture = fixture(listOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY))

        fixture.materializer(limit = 1).execute(fixture.rule, START)

        assertTrue(int("SELECT count(*) FROM games") > 1)
        assertEquals(1, int("SELECT max(c) FROM (SELECT count(*) c FROM games GROUP BY date_trunc('week', local_date)) weeks"))
        assertEquals(int("SELECT count(DISTINCT date_trunc('week', local_date)) FROM games"), int("SELECT count(*) FROM games"))
        // Semana de 12/01: a terça 13/01 nasce e a quinta 15/01 não.
        assertEquals(1, int("SELECT count(*) FROM games WHERE local_date = DATE '2026-01-13'"))
        assertEquals(0, int("SELECT count(*) FROM games WHERE local_date = DATE '2026-01-15'"))
    }

    @Test fun `series without limit is unchanged`() {
        val fixture = fixture(listOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY))

        fixture.materializer(limit = null).execute(fixture.rule, START)

        assertEquals(2, int("SELECT count(*) FROM games WHERE local_date BETWEEN DATE '2026-01-12' AND DATE '2026-01-18'"))
    }

    @Test fun `series skips the week of a game the organizer already scheduled on another day`() {
        val fixture = fixture(listOf(DayOfWeek.WEDNESDAY))
        val oneOff = insertGame(fixture.group, LocalDate.of(2026, 1, 12), status = "PUBLISHED")

        fixture.materializer(limit = 1).execute(fixture.rule, START)

        assertEquals(1, int("SELECT count(*) FROM games WHERE local_date = DATE '2026-01-07'"))
        assertEquals(0, int("SELECT count(*) FROM games WHERE local_date = DATE '2026-01-14'"))
        assertEquals(1, int("SELECT count(*) FROM games WHERE local_date = DATE '2026-01-21'"))
        assertEquals(oneOff, uuid("SELECT id FROM games WHERE local_date BETWEEN DATE '2026-01-12' AND DATE '2026-01-18'"))
    }

    @Test fun `count ignores cancelled games and only counts hidden occurrences for the series`() {
        val fixture = fixture(listOf(DayOfWeek.WEDNESDAY))
        fixture.materializer(limit = null).execute(fixture.rule, START)
        val weekOfJan5 = LocalDate.of(2026, 1, 5)
        val hidden = uuid("SELECT id FROM games WHERE local_date = DATE '2026-01-07'")

        inTransaction { c ->
            val ledger = ConnectionWeeklyGameLedger(c)
            assertEquals(0, ledger.count(fixture.group, weekOfJan5, null, includeHidden = false))
            assertEquals(1, ledger.count(fixture.group, weekOfJan5, null, includeHidden = true))
            assertEquals(0, ledger.count(fixture.group, weekOfJan5, hidden, includeHidden = true))
        }
        val cancelled = insertGame(fixture.group, LocalDate.of(2026, 1, 5), status = "CANCELLED")
        val completed = insertGame(fixture.group, LocalDate.of(2026, 1, 11), status = "COMPLETED", time = "08:00")
        inTransaction { c ->
            val ledger = ConnectionWeeklyGameLedger(c)
            // Domingo 11/01 ainda é a semana de 05/01; o cancelado não conta, o concluído conta.
            assertEquals(1, ledger.count(fixture.group, weekOfJan5, null, includeHidden = false))
            assertEquals(0, ledger.count(fixture.group, weekOfJan5, completed, includeHidden = false))
            assertEquals(2, ledger.count(fixture.group, weekOfJan5, cancelled, includeHidden = true))
        }
        // Guardado pelo congelamento (rascunho que já foi publicado) é visível e conta para o gestor.
        execute("UPDATE games SET published_at = now() WHERE id = '$hidden'")
        inTransaction { c ->
            assertEquals(2, ConnectionWeeklyGameLedger(c).count(fixture.group, weekOfJan5, null, includeHidden = false))
        }
    }

    @Test fun `two writers in the same week cannot both pass the limit`() {
        val fixture = fixture(listOf(DayOfWeek.WEDNESDAY))
        val firstHoldsLock = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val first = pool.submit<Result<UUID>> {
                runCatching {
                    inTransaction { c ->
                        WeeklyGameRoom.require(ConnectionWeeklyGameLedger(c), 1, fixture.group, MONDAY, null)
                        firstHoldsLock.countDown()
                        Thread.sleep(300)
                        insertGame(c, fixture.group, MONDAY, "PUBLISHED")
                    }
                }
            }
            check(firstHoldsLock.await(10, TimeUnit.SECONDS))
            val second = pool.submit<Result<UUID>> {
                runCatching {
                    inTransaction { c ->
                        WeeklyGameRoom.require(ConnectionWeeklyGameLedger(c), 1, fixture.group, MONDAY.plusDays(6), null)
                        insertGame(c, fixture.group, MONDAY.plusDays(6), "PUBLISHED")
                    }
                }
            }
            assertTrue(first.get(20, TimeUnit.SECONDS).isSuccess)
            assertIs<WeeklyGameLimitReachedException>(second.get(20, TimeUnit.SECONDS).exceptionOrNull())
        } finally {
            pool.shutdownNow()
        }
        assertEquals(1, int("SELECT count(*) FROM games WHERE local_date BETWEEN DATE '2026-01-12' AND DATE '2026-01-18'"))
        // A semana seguinte segue livre.
        inTransaction { c -> WeeklyGameRoom.require(ConnectionWeeklyGameLedger(c), 1, fixture.group, MONDAY.plusWeeks(1), null) }
    }

    private class Fixture(val group: UUID, val rule: WeeklySeriesRule, private val dataSource: DriverManagerDataSource) {
        fun materializer(limit: Int?) = MaterializeWeeklySeries(
            object : TransactionRunner { override fun <T> inTransaction(block: () -> T): T = block() },
            JdbcOccurrenceMaterializationRepository(dataSource),
            GameIdFactory(UUID::randomUUID),
            Clock.fixed(Instant.parse("2026-01-01T12:00:00Z"), ZoneOffset.UTC),
            weeklyAllowance = WeeklyGameAllowance { limit },
        )
    }

    private fun fixture(days: List<DayOfWeek>): Fixture {
        val owner = UUID.randomUUID()
        val group = UUID.randomUUID()
        val venue = UUID.randomUUID()
        val lineage = UUID.randomUUID()
        val revision = UUID.randomUUID()
        val zone = "America/Sao_Paulo"
        execute(
            "INSERT INTO access_users (id, firebase_subject, email_verified, display_name, created_at, updated_at) " +
                "VALUES ('$owner', 'owner-$owner', true, 'Owner', now(), now())",
        )
        execute(
            "INSERT INTO access_groups (id, owner_user_id, creation_key, name, time_zone, profile_status, modality, composition, created_at, updated_at) " +
                "VALUES ('$group', '$owner', '${UUID.randomUUID()}', 'Group', '$zone', 'COMPLETE', 'COURT_VOLLEYBALL', 'MIXED', now(), now())",
        )
        execute(
            "INSERT INTO group_venues (id, group_id, name, address, court, created_at, updated_at) " +
                "VALUES ('$venue', '$group', 'Arena Central', 'Rua das Flores 100', 'Quadra 2', now(), now())",
        )
        execute(
            "INSERT INTO game_series (id, lineage_id, group_id, revision_number, zone_id, local_start_date, created_at, updated_at) " +
                "VALUES ('$revision', '$lineage', '$group', 1, '$zone', DATE '$START', now(), now())",
        )
        val slots = days.map { day ->
            val key = UUID.randomUUID()
            execute(
                "INSERT INTO game_series_slots (series_revision_id, group_id, slot_key, title, weekday, local_time, duration_minutes, " +
                    "venue_id, venue_name, venue_address, venue_court, capacity, confirmation_lead_minutes, game_fee_cents, created_at) VALUES " +
                    "('$revision', '$group', '$key', 'Treino semanal', ${day.value}, TIME '19:30', 90, '$venue', " +
                    "'Arena Central', 'Rua das Flores 100', 'Quadra 2', 24, 180, 2500, now())",
            )
            WeeklySlotRule(
                key, day, LocalTime.of(19, 30), 90,
                GameVenueSnapshot(venue, "Arena Central", "Rua das Flores 100", "Quadra 2"),
                24, 180, 2500, "Treino semanal",
            )
        }
        return Fixture(group, WeeklySeriesRule(group, lineage, revision, zone, START, slots = slots), dataSource)
    }

    private fun insertGame(group: UUID, date: LocalDate, status: String, time: String = "10:00"): UUID =
        dataSource.connection.use { insertGame(it, group, date, status, time) }

    /** Jogo avulso às [time] de São Paulo (UTC-3), fora do horário das ocorrências da série. */
    private fun insertGame(c: Connection, group: UUID, date: LocalDate, status: String, time: String = "10:00"): UUID {
        val id = UUID.randomUUID()
        val startsAt = date.atTime(LocalTime.parse(time)).atOffset(ZoneOffset.ofHours(-3)).toInstant()
        c.createStatement().use {
            it.execute(
                "INSERT INTO games (id, group_id, title, local_date, local_time, zone_id, starts_at, duration_minutes, " +
                    "confirmation_deadline, venue_name, venue_address, capacity, status, created_at, updated_at) VALUES " +
                    "('$id', '$group', 'Jogo avulso', DATE '$date', TIME '$time', 'America/Sao_Paulo', " +
                    "TIMESTAMPTZ '$startsAt', 90, TIMESTAMPTZ '${startsAt.minusSeconds(3600)}', " +
                    "'Arena', 'Rua Central 100', 12, '$status', now(), now())",
            )
        }
        return id
    }

    private fun <T> inTransaction(block: (Connection) -> T): T = dataSource.connection.use { c ->
        c.autoCommit = false
        try {
            block(c).also { c.commit() }
        } catch (failure: Throwable) {
            c.rollback()
            throw failure
        }
    }

    private fun execute(sql: String) { dataSource.connection.use { it.createStatement().use { statement -> statement.execute(sql) } } }
    private fun int(sql: String): Int = query(sql) { it.getInt(1) }
    private fun uuid(sql: String): UUID = query(sql) { it.getObject(1, UUID::class.java) }
    private fun <T> query(sql: String, read: (java.sql.ResultSet) -> T): T = dataSource.connection.use { connection ->
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { result -> check(result.next()); read(result) }
        }
    }

    private companion object {
        /** Quarta 07/01/2026; o relógio da rotina está em 01/01. */
        val START: LocalDate = LocalDate.of(2026, 1, 7)
        val MONDAY: LocalDate = LocalDate.of(2026, 1, 12)
    }
}
