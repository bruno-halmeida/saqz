package br.com.saqz.groups.adapter.output.jdbc.game

import br.com.saqz.groups.application.game.GameCommandContext
import br.com.saqz.groups.application.game.GameCommandRepository
import br.com.saqz.groups.application.game.GameCreationContext
import br.com.saqz.groups.application.game.GameScheduleConflictWriteException
import br.com.saqz.groups.application.game.GameQueryRepository
import br.com.saqz.groups.application.game.GameWriteResult
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.IanaTimeZone
import br.com.saqz.groups.domain.game.Game
import br.com.saqz.groups.domain.game.GameSnapshot
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.game.GameVenueSnapshot
import br.com.saqz.groups.domain.game.GroupGameDefaults
import br.com.saqz.groups.domain.group.PromotionMode
import org.springframework.jdbc.core.simple.JdbcClient
import java.sql.ResultSet
import java.sql.Timestamp
import java.sql.Types
import java.util.UUID
import javax.sql.DataSource
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.PessimisticLockingFailureException
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionTemplate

class JdbcGameOccurrenceRepository(dataSource: DataSource) : GameCommandRepository, GameQueryRepository {
    private val jdbc = JdbcClient.create(dataSource)

    // A restrição de horários pode recusar o INSERT mesmo após a consulta de conflito.
    // O savepoint mantém a transação de CreateGame utilizável para consultar o jogo vencedor.
    private val insert = TransactionTemplate(DataSourceTransactionManager(dataSource)).apply {
        propagationBehavior = TransactionDefinition.PROPAGATION_NESTED
    }

    override fun creationContext(actor: UUID, groupId: UUID): GameCreationContext? = jdbc.sql(CREATION_CONTEXT)
        .param("actor", actor)
        .param("groupId", groupId)
        .query { rs, _ ->
            GameCreationContext(
                GroupRole.valueOf(rs.getString("actor_role")),
                GroupGameDefaults(
                    title = rs.getString("name"),
                    venue = rs.getString("venue_name")?.let {
                        GameVenueSnapshot(
                            rs.getObject("default_venue_id", UUID::class.java),
                            it,
                            rs.getString("venue_address"),
                            rs.getString("venue_court"),
                        )
                    },
                    durationMinutes = rs.getObject("default_duration", Integer::class.java)?.toInt(),
                    capacity = rs.getObject("default_capacity", Integer::class.java)?.toInt(),
                    confirmationLeadMinutes = rs.getObject("default_confirmation_lead_minutes", Integer::class.java)?.toInt(),
                    gameFeeCents = rs.getObject("default_game_fee_cents", java.lang.Long::class.java)?.toLong(),
                    mensalistaPriority = rs.getBoolean("mensalista_priority"),
                    promotionMode = PromotionMode.valueOf(rs.getString("promotion_mode")),
                    noGameFee = rs.getBoolean("default_no_game_fee"),
                    advancePaymentRequired = rs.getBoolean("advance_payment_required"),
                ),
            )
        }
        .optional()
        .orElse(null)

    override fun find(actor: UUID, groupId: UUID, gameId: UUID): GameCommandContext? {
        val role = role(actor, groupId) ?: return null
        return find(groupId, gameId)?.let { GameCommandContext(role, it) }
    }

    override fun recurringConflict(
        groupId: UUID,
        startsAt: java.time.Instant,
        durationMinutes: Int,
        excludingGameId: UUID?,
    ): UUID? = jdbc.sql(if (excludingGameId == null) RECURRING_CONFLICT else RECURRING_CONFLICT_EXCLUDING_GAME)
        .param("groupId", groupId)
        .param("startsAt", Timestamp.from(startsAt))
        .param("durationMinutes", durationMinutes)
        .let { statement ->
            if (excludingGameId == null) statement else statement.param("excludingGameId", excludingGameId)
        }
        .query(UUID::class.java)
        .optional()
        .orElse(null)

    override fun yieldHiddenOccurrences(groupId: UUID, startsAt: java.time.Instant, durationMinutes: Int, excludingGameId: UUID?) {
        jdbc.sql(YIELD_HIDDEN_OCCURRENCES)
            .param("groupId", groupId)
            .param("startsAt", Timestamp.from(startsAt))
            .param("durationMinutes", durationMinutes)
            .param("excludingGameId", excludingGameId)
            .update()
    }

    // Dois creates simultâneos no mesmo horário podem se enroscar na checagem da exclusion
    // constraint (deadlock 40P01) e o Postgres derruba um deles. Repetir uma vez converge:
    // o vencedor já commitou e a reexecução cai no caminho normal de ScheduleConflict.
    override fun create(game: Game): GameWriteResult = try {
        createOnce(game)
    } catch (failure: PessimisticLockingFailureException) {
        createOnce(game)
    }

    private fun createOnce(game: Game): GameWriteResult {
        val inserted = try {
            checkNotNull(insert.execute { bind(jdbc.sql(INSERT_GAME), game).update() })
        } catch (failure: DataIntegrityViolationException) {
            if (!failure.isGameScheduleConflict()) throw failure
            return runCatching { recurringConflict(game.groupId, game.snapshot.startsAt, game.snapshot.durationMinutes, excludingGameId = null) }
                .getOrNull()
                ?.let(GameWriteResult::ScheduleConflict)
                ?: throw GameScheduleConflictWriteException()
        }
        if (inserted == 1) return GameWriteResult.Saved(game)
        find(game.groupId, game.id)?.let { return GameWriteResult.Saved(it) }
        return recurringConflict(game.groupId, game.snapshot.startsAt, game.snapshot.durationMinutes, excludingGameId = null)
            ?.let(GameWriteResult::ScheduleConflict)
            ?: GameWriteResult.NotFound
    }

    override fun update(game: Game, expectedVersion: Long): GameWriteResult {
        val updated = try {
            bind(jdbc.sql(UPDATE_GAME), game)
                .param("expectedVersion", expectedVersion)
                .update()
        } catch (failure: DataIntegrityViolationException) {
            if (failure.isGameScheduleConflict()) throw GameScheduleConflictWriteException()
            throw failure
        }
        if (updated == 0) {
            return if (find(game.groupId, game.id) == null) GameWriteResult.NotFound else GameWriteResult.VersionConflict
        }
        return GameWriteResult.Saved(game.copy(version = expectedVersion + 1))
    }

    override fun role(actor: UUID, groupId: UUID): GroupRole? = jdbc.sql(ROLE)
        .param("actor", actor)
        .param("groupId", groupId)
        .query(String::class.java)
        .optional()
        .map(GroupRole::valueOf)
        .orElse(null)

    override fun list(groupId: UUID): List<Game> = jdbc.sql("$SELECT_GAME WHERE g.group_id = :groupId ORDER BY g.starts_at, g.id")
        .param("groupId", groupId)
        .query(::mapGame)
        .list()

    override fun find(groupId: UUID, gameId: UUID): Game? = jdbc.sql("$SELECT_GAME WHERE g.group_id = :groupId AND g.id = :gameId")
        .param("groupId", groupId)
        .param("gameId", gameId)
        .query(::mapGame)
        .optional()
        .orElse(null)

    private fun bind(statement: JdbcClient.StatementSpec, game: Game): JdbcClient.StatementSpec {
        val snapshot = game.snapshot
        return statement
            .param("id", game.id)
            .param("groupId", game.groupId)
            .param("title", snapshot.title)
            .param("localDate", snapshot.localDate)
            .param("localTime", snapshot.localTime)
            .param("zoneId", snapshot.zoneId.value)
            .param("startsAt", Timestamp.from(snapshot.startsAt))
            .param("durationMinutes", snapshot.durationMinutes)
            .param("confirmationDeadline", Timestamp.from(snapshot.confirmationDeadline))
            .param("venueId", snapshot.venue.venueId, Types.OTHER)
            .param("venueName", snapshot.venue.name)
            .param("venueAddress", snapshot.venue.address)
            .param("venueCourt", snapshot.venue.court, Types.VARCHAR)
            .param("capacity", snapshot.capacity)
            .param("gameFeeCents", snapshot.gameFeeCents, Types.BIGINT)
            .param("noGameFee", snapshot.noGameFee)
            .param("notes", snapshot.notes, Types.VARCHAR)
            .param("status", game.status.name, Types.OTHER)
            .param("detachedFromSeries", game.detachedFromSeries)
    }

    private fun mapGame(rs: ResultSet, @Suppress("UNUSED_PARAMETER") row: Int): Game = Game(
        id = rs.getObject("id", UUID::class.java),
        groupId = rs.getObject("group_id", UUID::class.java),
        snapshot = GameSnapshot(
            title = rs.getString("title"),
            venue = GameVenueSnapshot(
                rs.getObject("venue_id", UUID::class.java),
                rs.getString("venue_name"),
                rs.getString("venue_address"),
                rs.getString("venue_court"),
            ),
            localDate = rs.getObject("local_date", java.time.LocalDate::class.java),
            localTime = rs.getObject("local_time", java.time.LocalTime::class.java),
            zoneId = IanaTimeZone.from(rs.getString("zone_id")),
            startsAt = rs.getTimestamp("starts_at").toInstant(),
            durationMinutes = rs.getInt("duration_minutes"),
            capacity = rs.getInt("capacity"),
            confirmationDeadline = rs.getTimestamp("confirmation_deadline").toInstant(),
            gameFeeCents = rs.getObject("game_fee_cents", java.lang.Long::class.java)?.toLong(),
            notes = rs.getString("notes"),
            noGameFee = rs.getBoolean("no_game_fee"),
        ),
        status = GameStatus.valueOf(rs.getString("status")),
        version = rs.getLong("version"),
        detachedFromSeries = rs.getBoolean("detached_from_series"),
        financeReviewRequired = rs.getBoolean("finance_review_required"),
        seriesId = rs.getObject("series_id", UUID::class.java),
        advancePaymentRequired = rs.getBoolean("advance_payment_required"),
        wasPublished = rs.getBoolean("was_published"),
    )

    private companion object {
        const val ROLE = """
            SELECT CASE WHEN g.owner_user_id = :actor THEN 'OWNER' ELSE m.role::text END
            FROM access_groups g
            LEFT JOIN group_memberships m ON m.group_id = g.id AND m.user_id = :actor
            WHERE g.id = :groupId
              AND g.deleted_at IS NULL
              AND (g.owner_user_id = :actor OR m.user_id IS NOT NULL)
        """

        const val CREATION_CONTEXT = """
            SELECT g.name, g.default_venue_id, g.default_capacity,
                   g.default_confirmation_lead_minutes, g.default_game_fee_cents, g.default_no_game_fee,
                   g.mensalista_priority, g.promotion_mode, g.advance_payment_required,
                   v.name AS venue_name, v.address AS venue_address, v.court AS venue_court,
                   COALESCE((SELECT s.duration_minutes FROM group_regular_slots s
                    WHERE s.group_id = g.id ORDER BY s.position, s.weekday, s.start_time LIMIT 1), g.default_duration_minutes) AS default_duration,
                   CASE WHEN g.owner_user_id = :actor THEN 'OWNER' ELSE m.role::text END AS actor_role
            FROM access_groups g
            LEFT JOIN group_memberships m ON m.group_id = g.id AND m.user_id = :actor
            LEFT JOIN group_venues v ON v.group_id = g.id AND v.id = g.default_venue_id
            WHERE g.id = :groupId
              AND g.deleted_at IS NULL
              AND (g.owner_user_id = :actor OR m.user_id IS NOT NULL)
        """

        // DEB-102 (V177): em grupo com posições, o gatilho de games copia as vagas por posição para o jogo e força capacity = soma delas; sem posições não muda nada.
        const val INSERT_GAME = """
            INSERT INTO games (
                id, group_id, title, local_date, local_time, zone_id, starts_at,
                duration_minutes, confirmation_deadline, venue_id, venue_name,
                venue_address, venue_court, capacity, game_fee_cents, notes, no_game_fee,
                status, detached_from_series, created_at, updated_at
            ) SELECT
                :id, :groupId, :title, :localDate, :localTime, :zoneId, :startsAt,
                :durationMinutes, :confirmationDeadline, :venueId, :venueName,
                :venueAddress, :venueCourt, :capacity, :gameFeeCents, :notes, :noGameFee,
                :status, :detachedFromSeries, now(), now()
            FROM access_groups
            WHERE id = :groupId AND deleted_at IS NULL
            -- Ordena inserções do mesmo grupo antes de disputar a restrição de horário.
            FOR NO KEY UPDATE
            ON CONFLICT (id) DO NOTHING
        """

        const val RECURRING_CONFLICT = """
            SELECT id
            FROM games
            WHERE group_id = :groupId
              AND game_time_range(starts_at, duration_minutes) && game_time_range(:startsAt, :durationMinutes)
              AND status IN ('DRAFT', 'PUBLISHED')
              AND NOT (status = 'DRAFT' AND series_id IS NOT NULL AND published_at IS NULL)
            ORDER BY id
            LIMIT 1
        """

        const val RECURRING_CONFLICT_EXCLUDING_GAME = """
            SELECT id
            FROM games
            WHERE group_id = :groupId
              AND game_time_range(starts_at, duration_minutes) && game_time_range(:startsAt, :durationMinutes)
              AND id <> :excludingGameId
              AND status IN ('DRAFT', 'PUBLISHED')
              AND NOT (status = 'DRAFT' AND series_id IS NOT NULL AND published_at IS NULL)
            ORDER BY id
            LIMIT 1
        """

        // Jogo guardado pelo congelamento (rascunho que já foi publicado) não é ocorrência escondida: tem presenças e
        // volta publicado sozinho; ele conta como conflito e nunca é apagado aqui.
        const val YIELD_HIDDEN_OCCURRENCES = """
            DELETE FROM games
            WHERE group_id = :groupId
              AND status = 'DRAFT' AND series_id IS NOT NULL AND published_at IS NULL
              AND game_time_range(starts_at, duration_minutes) && game_time_range(:startsAt, :durationMinutes)
              AND (CAST(:excludingGameId AS uuid) IS NULL OR id <> CAST(:excludingGameId AS uuid))
        """

        const val UPDATE_GAME = """
            UPDATE games SET
                title = :title, local_date = :localDate, local_time = :localTime,
                zone_id = :zoneId, starts_at = :startsAt, duration_minutes = :durationMinutes,
                confirmation_deadline = :confirmationDeadline, venue_id = :venueId,
                venue_name = :venueName, venue_address = :venueAddress, venue_court = :venueCourt,
                capacity = :capacity, game_fee_cents = :gameFeeCents, notes = :notes, no_game_fee = :noGameFee,
                status = :status, detached_from_series = :detachedFromSeries,
                version = version + 1, updated_at = now()
            WHERE id = :id
              AND group_id = :groupId
              AND version = :expectedVersion
              AND EXISTS (
                  SELECT 1 FROM access_groups
                  WHERE id = :groupId AND deleted_at IS NULL
              )
        """

        const val SELECT_GAME = """
            SELECT g.id, g.group_id, g.title, g.local_date, g.local_time, g.zone_id,
                   g.starts_at, g.duration_minutes, g.confirmation_deadline, g.venue_id,
                   g.venue_name, g.venue_address, g.venue_court, g.capacity,
                   g.game_fee_cents, g.notes, g.status, g.version, g.detached_from_series,
                   g.finance_review_required, g.series_id, g.no_game_fee, groups.advance_payment_required,
                   g.published_at IS NOT NULL AS was_published
            FROM games g
            JOIN access_groups groups ON groups.id = g.group_id AND groups.deleted_at IS NULL
        """
    }
}
