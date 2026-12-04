package br.com.saqz.groups.adapter.output.jdbc.game

import br.com.saqz.groups.adapter.output.jdbc.attendance.JdbcAttendanceCommandRepository
import br.com.saqz.groups.adapter.output.jdbc.communication.JdbcGroupCommunicationRepository
import br.com.saqz.groups.adapter.output.jdbc.group.read.JdbcGroupReadRepository
import br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupScheduleRepository
import br.com.saqz.groups.adapter.output.jdbc.transaction.JdbcTransactionRunner
import br.com.saqz.groups.application.attendance.AttendanceChargePort
import br.com.saqz.groups.application.attendance.AttendanceCommandResult
import br.com.saqz.groups.application.attendance.RespondAttendance
import br.com.saqz.groups.application.communication.GameOpenOnPublish
import br.com.saqz.groups.application.communication.GroupCommunicationService
import br.com.saqz.groups.application.game.ChangeGameLifecycle
import br.com.saqz.groups.application.game.CreateGame
import br.com.saqz.groups.application.game.GameCommandResult
import br.com.saqz.groups.application.game.GameListResult
import br.com.saqz.groups.application.game.GameReadResult
import br.com.saqz.groups.application.game.GameSideEffects
import br.com.saqz.groups.application.game.GetGame
import br.com.saqz.groups.application.game.HoldGamesWhileFrozen
import br.com.saqz.groups.application.game.ListGames
import br.com.saqz.groups.application.game.recurrence.MaterializeWeeklySeries
import br.com.saqz.groups.application.game.series.ApplySeriesBoundary
import br.com.saqz.groups.application.game.series.ExtendGameSeries
import br.com.saqz.groups.application.game.series.ReleaseSeriesOccurrences
import br.com.saqz.groups.application.game.series.SyncScheduleSeries
import br.com.saqz.groups.domain.attendance.AttendanceDenial
import br.com.saqz.groups.domain.attendance.AttendanceIntent
import br.com.saqz.groups.domain.game.CreateGameInput
import br.com.saqz.groups.domain.game.GameMutation
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.testing.allGroupFeatureMigrationLocations
import br.com.saqz.postgrestesting.TestPostgres
import br.com.saqz.sharedkernel.subscription.GameCreationHorizon
import br.com.saqz.sharedkernel.subscription.GroupWriteAccess
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Assinatura congelada guarda o jogo e o publica sozinho na volta. Antes, a rotina cancelava o futuro da série no
 * congelamento: o jogo publicado e as presenças iam embora, e quem assinava de novo recriava tudo do zero.
 *
 * Banco, rotina de hora em hora, presença e avisos de verdade. "Congelar" é o horizonte do plano sumir (dono sem plano
 * ativo), o mesmo sinal que a rotina usa em produção; a comunicação segue o mesmo critério (DEB-074). Os avisos olham o
 * `now()` do banco, então o relógio é o real e as datas são relativas a hoje.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FrozenGroupGamesIntegrationTest {
    private lateinit var dataSource: DriverManagerDataSource
    private lateinit var jdbc: JdbcClient
    private val group = UUID.randomUUID()
    private val owner = UUID.randomUUID()
    private val athlete = UUID.randomUUID()
    private val other = UUID.randomUUID()
    private val clock = Clock.systemUTC()

    /** Fim do horizonte do plano; nulo = grupo congelado. */
    private var planUntil: Instant? = null
    private val horizon = GameCreationHorizon { planUntil }

    @BeforeEach fun resetDatabase() {
        planUntil = Instant.now().plus(Duration.ofDays(60))
        dataSource = TestPostgres.migrated(*allGroupFeatureMigrationLocations(), owner = this).dataSource
        jdbc = JdbcClient.create(dataSource)
        val venue = UUID.randomUUID()
        for (user in listOf(owner, athlete, other)) {
            execute("INSERT INTO access_users (id,firebase_subject,email_verified,display_name,created_at,updated_at) VALUES ('$user','user-$user',true,'Pessoa',now(),now())")
        }
        execute("INSERT INTO access_groups (id,owner_user_id,creation_key,name,time_zone,profile_status,modality,composition,default_capacity,created_at,updated_at) VALUES ('$group','$owner','${UUID.randomUUID()}','Vôlei de quinta','America/Sao_Paulo','COMPLETE','COURT_VOLLEYBALL','MIXED',18,now(),now())")
        execute("INSERT INTO group_venues (id,group_id,name,address,court,created_at,updated_at) VALUES ('$venue','$group','Arena Central','Rua das Flores 100',null,now(),now())")
        execute("UPDATE access_groups SET default_venue_id='$venue' WHERE id='$group'")
        // Mensalistas: antes do prazo o avulso iria para a espera (prioridade do mensalista), e aqui interessa a confirmação.
        for ((user, role) in listOf(owner to "ADMIN", athlete to "ATHLETE", other to "ATHLETE")) {
            execute("INSERT INTO group_memberships (group_id,user_id,role,membership_type,active,created_at,updated_at) VALUES ('$group','$user','$role','MENSALISTA',true,now(),now())")
        }
    }

    @Test fun `freezing keeps the published game and the series, hidden from the athletes and silent`() {
        weeklyGame(daysAhead = 2)
        val game = gameOn(day(2))
        assertEquals("PUBLISHED", status(game))
        confirm(athlete, game)
        val messagesBefore = messages()

        freeze()
        val outcome = routine()

        assertEquals(1, outcome.held)
        // Guardado, não cancelado: o mesmo jogo, com horário, local e vagas, só que em rascunho.
        assertEquals("DRAFT", status(game))
        assertEquals("Arena Central|18|20:00", string("SELECT venue_name||'|'||capacity||'|'||to_char(local_time,'HH24:MI') FROM games WHERE id='$game'"))
        assertEquals(0, count("SELECT count(*) FROM games WHERE group_id='$group' AND status='CANCELLED'"))
        // A série segue aberta, na mesma geração: nada de revisão de cancelamento.
        assertEquals(1, count("SELECT count(*) FROM game_series WHERE group_id='$group'"))
        assertEquals(0, count("SELECT count(*) FROM game_series WHERE group_id='$group' AND active_through_date IS NOT NULL"))
        assertEquals("CONFIRMED", attendance(athlete, game))

        // Ninguém vê, ninguém confirma; o organizador vê o jogo dele em rascunho.
        assertTrue(listedTo(athlete).isEmpty())
        assertEquals(listOf(game to GameStatus.DRAFT), listedTo(owner).filter { it.first == game })
        val denied = assertIs<AttendanceCommandResult.Denied>(respond(other, game))
        assertEquals(AttendanceDenial.NOT_PUBLISHED, denied.reason)

        // Nem lista no WhatsApp, nem lembrete, nem aviso de jogo liberado, em nenhuma rodada.
        assertEquals(0, communication().announceOpenGames())
        assertEquals(0, communication().remindAutomatically())
        assertEquals(0, communication().remindOnChanges())
        assertEquals(0, routine().held)
        assertEquals(messagesBefore, messages())
    }

    @Test fun `when the plan comes back the held games are published by themselves with their attendances`() {
        val oneOff = published(startOf(day(10), "19:00"))
        weeklyGame(daysAhead = 2)
        val series = gameOn(day(2))
        confirm(athlete, series)
        confirm(other, oneOff)
        respondDecline(other, series)
        val attendancesBefore = attendances()
        freeze()
        routine()
        assertEquals("DRAFT", status(series))
        assertEquals("DRAFT", status(oneOff))
        val gameOpenBefore = messages("GAME_OPEN")

        unfreeze()
        val outcome = routine()

        assertEquals(2, outcome.restored)
        // Os mesmos jogos, publicados de novo sem o organizador fazer nada, e as presenças intactas.
        assertEquals("PUBLISHED", status(series))
        assertEquals("PUBLISHED", status(oneOff))
        assertEquals(attendancesBefore, attendances())
        assertEquals(setOf(series, oneOff), listedTo(athlete).map { it.first }.toSet())
        // Publicar dispara o de sempre: o próximo jogo, dentro da janela de 4 dias, avisa o grupo na hora.
        assertEquals(gameOpenBefore + 1, messages("GAME_OPEN"))
        // A série é a mesma (sem geração nova) e segue liberando só o próximo de cada horário.
        assertEquals(1, count("SELECT count(DISTINCT lineage_id) FROM game_series WHERE group_id='$group'"))
        assertEquals(1, count("SELECT count(*) FROM games WHERE group_id='$group' AND series_id IS NOT NULL AND status='PUBLISHED'"))
        assertEquals(0, count("SELECT count(*) FROM games WHERE group_id='$group' AND status='CANCELLED'"))
        // E segue liberando: começou o jogo, a próxima rodada libera o da semana seguinte.
        execute("UPDATE games SET starts_at=now()-interval '1 hour', confirmation_deadline=now()-interval '2 hours' WHERE id='$series'")
        routine()
        assertEquals("PUBLISHED", status(gameOn(day(9))))
        assertEquals(0, routine().restored)
    }

    @Test fun `a held game whose date passed during the freeze is not published and the series goes on to the next one`() {
        weeklyGame(daysAhead = 1)
        val game = gameOn(day(1))
        confirm(athlete, game)
        freeze()
        routine()
        // O congelamento durou mais que o jogo.
        execute("UPDATE games SET starts_at=now()-interval '3 hours', confirmation_deadline=now()-interval '4 hours' WHERE id='$game'")

        unfreeze()
        routine()

        // Fica como todo jogo passado que não foi publicado: rascunho, fora da lista; as presenças continuam no banco.
        assertEquals("DRAFT", status(game))
        assertEquals("CONFIRMED", attendance(athlete, game))
        assertTrue(listedTo(athlete).none { it.first == game })
        // A série segue para o próximo dia, publicado e visível.
        val next = gameOn(day(8))
        assertEquals("PUBLISHED", status(next))
        assertEquals(listOf(next), listedTo(athlete).map { it.first })
    }

    @Test fun `a draft the organizer left on purpose is not published when the plan comes back`() {
        val draft = created(startOf(day(5), "19:00"))
        val oneOff = published(startOf(day(6), "19:00"))
        freeze()
        routine()
        assertEquals("DRAFT", status(oneOff))

        unfreeze()
        routine()

        assertEquals("DRAFT", status(draft))
        assertEquals(0, count("SELECT count(*) FROM games WHERE id='$draft' AND published_at IS NOT NULL"))
        assertEquals("PUBLISHED", status(oneOff))
    }

    /** Até a rotina rodar depois do pagamento, o jogo guardado não pode ser apagado nem virar parede invisível. */
    @Test fun `creating a game over a held one points to it and never deletes it`() {
        weeklyGame(daysAhead = 2)
        val held = gameOn(day(2))
        confirm(athlete, held)
        freeze()
        routine()
        unfreeze()

        val conflict = assertIs<GameCommandResult.ScheduleConflict>(create(startOf(day(2), "20:30")))

        assertEquals(held, conflict.gameId)
        assertIs<GameReadResult.Success>(GetGame(JdbcGameOccurrenceRepository(dataSource)) { emptyMap() }.execute(owner, group, held))
        JdbcGameOccurrenceRepository(dataSource).yieldHiddenOccurrences(group, startOf(day(2), "20:00"), 120, excludingGameId = null)
        assertEquals("CONFIRMED", attendance(athlete, held))
        // E o organizador pode publicar na hora, sem esperar a rotina.
        publish(held)
        assertEquals("PUBLISHED", status(held))
    }

    /** O plano voltou, mas mais curto: o jogo além do fim espera a renovação guardado, como a liberação da série (DEB-075). */
    @Test fun `a held game after the new plan end waits for the renewal`() {
        val near = published(startOf(day(3), "19:00"))
        val far = published(startOf(day(20), "19:00"))
        freeze()
        routine()

        planUntil = startOf(day(10), "00:00")
        routine()
        assertEquals("PUBLISHED", status(near))
        assertEquals("DRAFT", status(far))

        planUntil = startOf(day(40), "00:00")
        routine()
        assertEquals("PUBLISHED", status(far))
    }

    private fun freeze() { planUntil = null }
    private fun unfreeze() { planUntil = Instant.now().plus(Duration.ofDays(60)) }

    private fun today(): LocalDate = LocalDate.now(ZONE)
    private fun day(daysAhead: Long): LocalDate = today().plusDays(daysAhead)
    private fun startOf(date: LocalDate, time: String): Instant = date.atTime(LocalTime.parse(time)).atZone(ZONE).toInstant()

    /** Horário fixo no dia da semana de hoje + [daysAhead], às 20h, sincronizado como o app faz ao salvar. */
    private fun weeklyGame(daysAhead: Long) {
        execute("INSERT INTO group_regular_slots (id,group_id,weekday,start_time,duration_minutes,position,version,created_at,updated_at) VALUES ('${UUID.randomUUID()}','$group',${day(daysAhead).dayOfWeek.value},TIME '20:00',120,0,1,now(),now())")
        sync().sync(group)
    }

    private fun gameOn(date: LocalDate): UUID =
        jdbc.sql("SELECT id FROM games WHERE group_id='$group' AND local_date='$date'").query(UUID::class.java).single()

    private fun input(startsAt: Instant): CreateGameInput {
        val local = startsAt.atZone(ZONE)
        return CreateGameInput(
            localDate = local.toLocalDate(),
            localTime = local.toLocalTime(),
            zoneId = ZONE.id,
            startsAt = startsAt,
            durationMinutes = 120,
            confirmationDeadline = startsAt.minus(Duration.ofHours(6)),
        )
    }

    private fun create(startsAt: Instant) = CreateGame(JdbcTransactionRunner(dataSource), JdbcGameOccurrenceRepository(dataSource), clock, horizon)
        .execute(owner, group, UUID.randomUUID(), input(startsAt))

    private fun created(startsAt: Instant): UUID = assertIs<GameCommandResult.Success>(create(startsAt)).game.id

    private fun published(startsAt: Instant): UUID = created(startsAt).also(::publish)

    private fun publish(game: UUID) {
        val version = jdbc.sql("SELECT version FROM games WHERE id='$game'").query(Long::class.java).single()
        assertIs<GameCommandResult.Success>(lifecycle().execute(owner, group, game, version, GameMutation.PUBLISH))
    }

    private fun respond(member: UUID, game: UUID, intent: AttendanceIntent = AttendanceIntent.CONFIRM) =
        RespondAttendance(JdbcTransactionRunner(dataSource), JdbcAttendanceCommandRepository(dataSource), AttendanceChargePort { _, _ -> }, Instant::now)
            .execute(member, group, game, intent = intent)

    private fun confirm(member: UUID, game: UUID) { assertIs<AttendanceCommandResult.Success>(respond(member, game)) }
    private fun respondDecline(member: UUID, game: UUID) { assertIs<AttendanceCommandResult.Success>(respond(member, game, AttendanceIntent.DECLINE)) }

    /** O que o app lista para [actor]: (jogo, status). */
    private fun listedTo(actor: UUID): List<Pair<UUID, GameStatus>> =
        assertIs<GameListResult.Success>(ListGames(JdbcGameOccurrenceRepository(dataSource)) { emptyMap() }.execute(actor, group)).games
            .map { it.game }
            .filter { it.snapshot.startsAt.isAfter(Instant.now()) }
            .map { it.id to it.status }

    /** Mesmo critério de produção: grupo congelado não recebe comunicação automática (DEB-074). */
    private fun communication() = GroupCommunicationService(
        JdbcTransactionRunner(dataSource), JdbcGroupReadRepository(dataSource), JdbcGroupCommunicationRepository(dataSource),
        quietHours = false, writeAccess = GroupWriteAccess { planUntil != null },
    )

    private fun lifecycle() = ChangeGameLifecycle(
        JdbcTransactionRunner(dataSource), JdbcGameOccurrenceRepository(dataSource),
        GameSideEffects(listOf(GameOpenOnPublish(communication(), true))), clock, horizon,
    )

    private fun release() = ReleaseSeriesOccurrences(JdbcSeriesReleaseRepository(dataSource), lifecycle(), horizon, clock) { what, failure ->
        throw AssertionError("release failed for $what", failure)
    }

    private fun sync() = SyncScheduleSeries(
        JdbcGroupScheduleRepository(dataSource), JdbcWeeklySeriesRepository(dataSource),
        ApplySeriesBoundary(JdbcSeriesBoundaryRepository(dataSource), UUID::randomUUID, clock, horizon = horizon), UUID::randomUUID, clock,
        horizon = horizon, release = release(),
    )

    /** A rotina de hora em hora inteira, do jeito que roda em produção. */
    private fun routine(): ExtendGameSeries.Outcome {
        val fail: (String, Throwable) -> Unit = { what, failure -> throw AssertionError("routine failed at $what", failure) }
        val outcome = ExtendGameSeries(
            JdbcWeeklySeriesRepository(dataSource), JdbcGroupScheduleRepository(dataSource),
            MaterializeWeeklySeries(JdbcTransactionRunner(dataSource), JdbcOccurrenceMaterializationRepository(dataSource), UUID::randomUUID, clock, horizon = horizon),
            sync(), horizon, clock, release(),
            HoldGamesWhileFrozen(JdbcFrozenGroupGamesRepository(dataSource), lifecycle(), horizon, clock, fail),
            fail,
        ).run()
        assertEquals(0, outcome.failed)
        return outcome
    }

    private fun status(game: UUID): String = string("SELECT status::text FROM games WHERE id='$game'")
    private fun attendance(member: UUID, game: UUID): String =
        string("SELECT status::text FROM game_attendance WHERE game_id='$game' AND member_user_id='$member'")
    private fun attendances(): List<String> = jdbc.sql(
        "SELECT game_id||'|'||member_user_id||'|'||status||'|'||coalesce(waitlist_sequence::text,'-')||'|'||responded_at FROM game_attendance WHERE group_id='$group' ORDER BY 1",
    ).query(String::class.java).list().filterNotNull()
    private fun messages(channel: String? = null): Int = count(
        "SELECT count(*) FROM group_messages WHERE group_id='$group'" + (channel?.let { " AND channel='$it'" } ?: ""),
    )
    private fun count(sql: String): Int = jdbc.sql(sql).query(Int::class.java).single()
    private fun string(sql: String): String = assertNotNull(jdbc.sql(sql).query(String::class.java).single())
    private fun execute(sql: String) { jdbc.sql(sql).update() }

    private companion object { val ZONE: ZoneId = ZoneId.of("America/Sao_Paulo") }
}
