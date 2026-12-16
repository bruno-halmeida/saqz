package br.com.saqz.groups.adapter.output.jdbc.teams

import br.com.saqz.groups.adapter.output.jdbc.attendance.PersonNameSql
import br.com.saqz.groups.application.teams.CardChange
import br.com.saqz.groups.application.teams.GuestKey
import br.com.saqz.groups.application.teams.OutlierDirection
import br.com.saqz.groups.application.teams.PlayerRef
import br.com.saqz.groups.application.teams.SkillCard
import br.com.saqz.groups.application.teams.StoredDraw
import br.com.saqz.groups.application.teams.StoredDrawPlayer
import br.com.saqz.groups.application.teams.StoredFeedback
import br.com.saqz.groups.application.teams.TeamFeedbackAnswer
import br.com.saqz.groups.application.teams.TeamFeedbackPrompt
import br.com.saqz.groups.application.teams.TeamMember
import br.com.saqz.groups.application.teams.TeamParticipant
import br.com.saqz.groups.application.teams.TeamsGame
import br.com.saqz.groups.application.teams.TeamsGroup
import br.com.saqz.groups.application.teams.TeamsRepository
import br.com.saqz.groups.domain.AthleteLevel
import br.com.saqz.groups.domain.AthletePosition
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.group.GroupModality
import br.com.saqz.groups.domain.teams.PlayerGender
import br.com.saqz.groups.domain.teams.SkillRatings
import org.springframework.jdbc.core.simple.JdbcClient
import java.math.BigDecimal
import java.sql.ResultSet
import java.sql.Timestamp
import java.sql.Types
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.sql.DataSource

/** Fichas, sorteios e respostas do pós-jogo do sorteio de times (SORT-001 a SORT-005). */
class JdbcTeamsRepository(dataSource: DataSource) : TeamsRepository {
    private val jdbc = JdbcClient.create(dataSource)

    override fun group(actorId: UUID, groupId: UUID): TeamsGroup? = jdbc.sql(
        """
        SELECT g.id, g.name, g.owner_user_id, g.modality::text AS modality, g.composition::text AS composition,
               CASE WHEN g.owner_user_id = :actor THEN 'OWNER' ELSE m.role::text END AS role
        FROM access_groups g
        LEFT JOIN group_memberships m ON m.group_id = g.id AND m.user_id = :actor
        WHERE g.id = :group AND g.deleted_at IS NULL
        """.trimIndent(),
    ).param("actor", actorId).param("group", groupId).query { rs, _ ->
        TeamsGroup(
            id = rs.uuid("id"),
            name = rs.getString("name"),
            ownerId = rs.uuid("owner_user_id"),
            role = rs.getString("role")?.let(GroupRole::valueOf),
            modality = rs.getString("modality")?.let(GroupModality::valueOf),
            composition = rs.getString("composition")?.let(GroupComposition::valueOf),
        )
    }.optional().orElse(null)

    override fun game(groupId: UUID, gameId: UUID, lock: Boolean): TeamsGame? = jdbc.sql(
        """
        SELECT g.id, g.group_id, g.status, g.starts_at, g.duration_minutes, g.zone_id, g.local_date, g.local_time,
               EXISTS (SELECT 1 FROM game_position_slots s WHERE s.game_id = g.id AND s.slots > 0) AS five_one
        FROM games g
        WHERE g.group_id = :group AND g.id = :game
        ${if (lock) "FOR UPDATE OF g" else ""}
        """.trimIndent(),
    ).param("group", groupId).param("game", gameId).query { rs, _ ->
        TeamsGame(
            id = rs.uuid("id"),
            groupId = rs.uuid("group_id"),
            status = GameStatus.valueOf(rs.getString("status")),
            startsAt = rs.getTimestamp("starts_at").toInstant(),
            durationMinutes = rs.getInt("duration_minutes"),
            zoneId = rs.getString("zone_id"),
            localDate = rs.getObject("local_date", LocalDate::class.java),
            localTime = rs.getObject("local_time", LocalTime::class.java),
            fiveOne = rs.getBoolean("five_one"),
        )
    }.optional().orElse(null)

    override fun participants(groupId: UUID, gameId: UUID): List<TeamParticipant> {
        val guests = cards(groupId).filter { it.guestKey != null }.associateBy { it.guestKey }
        return jdbc.sql(
            """
            SELECT a.member_user_id, a.guest_seq, ${PersonNameSql.attendance("a")} AS name,
                   CASE WHEN a.guest_seq > 0 THEN ${PersonNameSql.member("a.group_id", "a.member_user_id")} END AS host_name,
                   a.position::text AS position, gm.gender, gm.level::text AS level
            FROM game_attendance a
            LEFT JOIN group_memberships gm ON gm.group_id = a.group_id AND gm.user_id = a.member_user_id
            WHERE a.group_id = :group AND a.game_id = :game AND a.status = 'CONFIRMED'
            ORDER BY lower(${PersonNameSql.attendance("a")}), a.member_user_id, a.guest_seq
            """.trimIndent(),
        ).param("group", groupId).param("game", gameId).query { rs, _ ->
            val ref = PlayerRef(rs.uuid("member_user_id"), rs.getInt("guest_seq"))
            val name = rs.getString("name")
            TeamParticipant(
                ref = ref,
                displayName = name,
                hostName = rs.getString("host_name"),
                position = rs.getString("position")?.let(AthletePosition::valueOf),
                gender = if (ref.guest) guests[GuestKey.of(name)]?.guestGender else rs.getString("gender")?.let(PlayerGender::valueOf),
                level = if (ref.guest) null else rs.getString("level")?.let(AthleteLevel::valueOf),
            )
        }.list()
    }

    override fun members(groupId: UUID): List<TeamMember> {
        val cards = cards(groupId).filter { it.userId != null }.associateBy { it.userId }
        return jdbc.sql(
            """
            SELECT m.user_id, ${PersonNameSql.member("m.group_id", "m.user_id")} AS name, m.gender, m.level::text AS level,
                   CASE WHEN g.modality = 'COURT_VOLLEYBALL' THEN m.position::text END AS position
            FROM group_memberships m
            JOIN access_groups g ON g.id = m.group_id AND g.deleted_at IS NULL
            WHERE m.group_id = :group AND m.active
            ORDER BY lower(${PersonNameSql.member("m.group_id", "m.user_id")}), m.user_id
            """.trimIndent(),
        ).param("group", groupId).query { rs, _ ->
            val userId = rs.uuid("user_id")
            TeamMember(
                userId = userId,
                displayName = rs.getString("name"),
                gender = rs.getString("gender")?.let(PlayerGender::valueOf),
                level = rs.getString("level")?.let(AthleteLevel::valueOf),
                position = rs.getString("position")?.let(AthletePosition::valueOf),
                card = cards[userId],
            )
        }.list()
    }

    override fun cards(groupId: UUID): List<SkillCard> = jdbc.sql(
        """
        SELECT c.*, CASE WHEN c.rated_by IS NULL THEN NULL ELSE ${PersonNameSql.member("c.group_id", "c.rated_by")} END AS rated_by_name
        FROM team_skill_cards c
        WHERE c.group_id = :group
        ORDER BY c.created_at, c.id
        """.trimIndent(),
    ).param("group", groupId).query { rs, _ -> card(rs) }.list()

    override fun memberCard(groupId: UUID, userId: UUID): SkillCard? = cards(groupId).firstOrNull { it.userId == userId }

    override fun guestCard(groupId: UUID, guestKey: String): SkillCard? = cards(groupId).firstOrNull { it.guestKey == guestKey }

    override fun saveMemberCard(groupId: UUID, userId: UUID, change: CardChange): SkillCard {
        val id = jdbc.sql(
            """
            INSERT INTO team_skill_cards (id, group_id, user_id, attack, defense, block, setting, pass, serve, adjustment,
                                          rated_at, rated_by, adjusted_at, created_at, updated_at)
            VALUES (:id, :group, :user, :attack, :defense, :block, :setting, :pass, :serve, :adjustment,
                    :ratedAt, :ratedBy, :adjustedAt, :at, :at)
            ON CONFLICT (group_id, user_id) WHERE user_id IS NOT NULL DO UPDATE SET ${upsertSet(change)}
            RETURNING id
            """.trimIndent(),
        ).cardParams(change).param("id", UUID.randomUUID()).param("group", groupId).param("user", userId)
            .query(UUID::class.java).single()
        event(id, change)
        return cards(groupId).first { it.id == id }
    }

    override fun saveGuestCard(groupId: UUID, guestKey: String, guestName: String, gender: PlayerGender?, change: CardChange?): SkillCard {
        val id = if (change == null) {
            jdbc.sql(
                """
                INSERT INTO team_skill_cards (id, group_id, guest_key, guest_name, guest_gender, created_at, updated_at)
                VALUES (:id, :group, :key, :name, :gender, now(), now())
                ON CONFLICT (group_id, guest_key) WHERE guest_key IS NOT NULL DO UPDATE SET
                    guest_name = excluded.guest_name, guest_gender = excluded.guest_gender, updated_at = excluded.updated_at
                RETURNING id
                """.trimIndent(),
            ).param("id", UUID.randomUUID()).param("group", groupId).param("key", guestKey).param("name", guestName.take(80))
                .param("gender", gender?.name, Types.VARCHAR).query(UUID::class.java).single()
        } else {
            jdbc.sql(
                """
                INSERT INTO team_skill_cards (id, group_id, guest_key, guest_name, guest_gender, attack, defense, block, setting,
                                              pass, serve, adjustment, rated_at, rated_by, adjusted_at, created_at, updated_at)
                VALUES (:id, :group, :key, :name, :gender, :attack, :defense, :block, :setting, :pass, :serve, :adjustment,
                        :ratedAt, :ratedBy, :adjustedAt, :at, :at)
                ON CONFLICT (group_id, guest_key) WHERE guest_key IS NOT NULL DO UPDATE SET
                    guest_name = excluded.guest_name, guest_gender = excluded.guest_gender, ${upsertSet(change)}
                RETURNING id
                """.trimIndent(),
            ).cardParams(change).param("id", UUID.randomUUID()).param("group", groupId).param("key", guestKey)
                .param("name", guestName.take(80)).param("gender", gender?.name, Types.VARCHAR).query(UUID::class.java).single()
                .also { event(it, change) }
        }
        return cards(groupId).first { it.id == id }
    }

    override fun setMemberGender(groupId: UUID, userId: UUID, gender: PlayerGender?) {
        jdbc.sql("UPDATE group_memberships SET gender = :gender, updated_at = now() WHERE group_id = :group AND user_id = :user")
            .param("gender", gender?.name, Types.VARCHAR).param("group", groupId).param("user", userId).update()
    }

    override fun isActiveMember(groupId: UUID, userId: UUID): Boolean = jdbc.sql(
        "SELECT EXISTS (SELECT 1 FROM group_memberships WHERE group_id = :group AND user_id = :user AND active)",
    ).param("group", groupId).param("user", userId).query(Boolean::class.java).single()

    override fun currentDraw(gameId: UUID): StoredDraw? = draw("d.game_id = :game AND d.current", gameId)

    override fun latestPublishedDraw(gameId: UUID): StoredDraw? =
        draw("d.game_id = :game AND d.published_at IS NOT NULL", gameId, "ORDER BY d.published_at DESC, d.created_at DESC LIMIT 1")

    override fun drawByRequest(gameId: UUID, requestId: UUID): StoredDraw? = jdbc.sql(
        "SELECT id FROM team_draws WHERE game_id = :game AND request_id = :request",
    ).param("game", gameId).param("request", requestId).query(UUID::class.java).optional().orElse(null)
        ?.let { id -> draw("d.id = :id", gameId, extra = null, id = id) }

    override fun drawSignatures(gameId: UUID): List<String> =
        jdbc.sql("SELECT signature FROM team_draws WHERE game_id = :game ORDER BY created_at").param("game", gameId)
            .query(String::class.java).list().filterNotNull()

    override fun insertDraw(draw: StoredDraw) {
        jdbc.sql("UPDATE team_draws SET current = false WHERE game_id = :game AND current").param("game", draw.gameId).update()
        jdbc.sql(
            """
            INSERT INTO team_draws (id, group_id, game_id, request_id, team_count, seed, signature, candidates, five_one, mixed,
                                    current, created_by, created_at, swap_count, version)
            VALUES (:id, :group, :game, :request, :teams, :seed, :signature, :candidates, :fiveOne, :mixed,
                    true, :createdBy, :createdAt, 0, 1)
            """.trimIndent(),
        ).param("id", draw.id).param("group", draw.groupId).param("game", draw.gameId).param("request", draw.requestId)
            .param("teams", draw.teamCount).param("seed", draw.seed).param("signature", draw.signature)
            .param("candidates", draw.candidates).param("fiveOne", draw.fiveOne).param("mixed", draw.mixed)
            .param("createdBy", draw.createdBy).param("createdAt", Timestamp.from(draw.createdAt)).update()
        insertPlayers(draw.id, draw.players)
    }

    override fun updatePlayers(drawId: UUID, expectedVersion: Long, players: List<StoredDrawPlayer>, countsAsChange: Boolean): Boolean {
        val updated = jdbc.sql(
            "UPDATE team_draws SET version = version + 1, swap_count = swap_count + :inc WHERE id = :id AND version = :version",
        ).param("inc", if (countsAsChange) 1 else 0).param("id", drawId).param("version", expectedVersion).update()
        if (updated == 0) return false
        jdbc.sql("DELETE FROM team_draw_players WHERE draw_id = :id").param("id", drawId).update()
        insertPlayers(drawId, players)
        return true
    }

    override fun publish(drawId: UUID, expectedVersion: Long, actorId: UUID, at: Instant): Boolean {
        val published = jdbc.sql(
            """
            UPDATE team_draws SET published_at = :at, published_by = :actor, version = version + 1
            WHERE id = :id AND version = :version AND published_at IS NULL
            """.trimIndent(),
        ).param("at", Timestamp.from(at)).param("actor", actorId).param("id", drawId).param("version", expectedVersion).update()
        if (published == 0) return false

        // O gatilho de NOTICE enfileira na mesma transação. O envio consulta a escalação pública na hora de entregar.
        jdbc.sql(
            """
            INSERT INTO group_messages (id, group_id, author_id, author_name, channel, request_id, body, game_id, event_kind)
            SELECT :message, d.group_id, u.id, u.display_name, 'NOTICE', d.id, 'Times divulgados', d.game_id, 'TEAMS_PUBLISHED'
            FROM team_draws d
            JOIN access_users u ON u.id = d.published_by
            JOIN group_whatsapp_bindings b ON b.group_id = d.group_id AND b.enabled AND b.broken_at IS NULL
            WHERE d.id = :draw
            """.trimIndent(),
        ).param("message", UUID.randomUUID()).param("draw", drawId).update()
        return true
    }

    override fun feedback(gameId: UUID): StoredFeedback? {
        val outliers = jdbc.sql("SELECT member_user_id, guest_seq, direction FROM team_draw_feedback_outliers WHERE game_id = :game")
            .param("game", gameId)
            .query { rs, _ -> PlayerRef(rs.uuid("member_user_id"), rs.getInt("guest_seq")) to OutlierDirection.valueOf(rs.getString("direction")) }
            .list().toMap()
        return jdbc.sql("SELECT * FROM team_draw_feedback WHERE game_id = :game").param("game", gameId).query { rs, _ ->
            StoredFeedback(
                gameId = rs.uuid("game_id"),
                drawId = rs.uuid("draw_id"),
                requestId = rs.uuid("request_id"),
                answer = TeamFeedbackAnswer(
                    balanced = rs.getBoolean("balanced"),
                    strongerTeam = rs.getObject("stronger_team")?.let { (it as Number).toInt() },
                    weakerTeam = rs.getObject("weaker_team")?.let { (it as Number).toInt() },
                    outliers = outliers,
                ),
                answeredAt = rs.getTimestamp("answered_at").toInstant(),
                adjustedCount = rs.getInt("adjusted_count"),
            )
        }.optional().orElse(null)
    }

    override fun insertFeedback(groupId: UUID, feedback: StoredFeedback, actorId: UUID) {
        jdbc.sql(
            """
            INSERT INTO team_draw_feedback (game_id, group_id, draw_id, request_id, balanced, stronger_team, weaker_team,
                                            answered_by, answered_at, adjusted_count)
            VALUES (:game, :group, :draw, :request, :balanced, :stronger, :weaker, :actor, :at, :adjusted)
            """.trimIndent(),
        ).param("game", feedback.gameId).param("group", groupId).param("draw", feedback.drawId).param("request", feedback.requestId)
            .param("balanced", feedback.answer.balanced).param("stronger", feedback.answer.strongerTeam, Types.SMALLINT)
            .param("weaker", feedback.answer.weakerTeam, Types.SMALLINT).param("actor", actorId)
            .param("at", Timestamp.from(feedback.answeredAt)).param("adjusted", feedback.adjustedCount).update()
        feedback.answer.outliers.forEach { (ref, direction) ->
            jdbc.sql(
                "INSERT INTO team_draw_feedback_outliers (game_id, member_user_id, guest_seq, direction) VALUES (:game, :member, :seq, :direction)",
            ).param("game", feedback.gameId).param("member", ref.memberId).param("seq", ref.guestSeq).param("direction", direction.name).update()
        }
    }

    override fun pendingFeedback(ownerId: UUID, now: Instant, window: Duration): List<TeamFeedbackPrompt> = jdbc.sql(
        """
        SELECT g.group_id, ag.name AS group_name, g.id, g.starts_at, g.zone_id, g.local_date
        FROM games g
        JOIN access_groups ag ON ag.id = g.group_id AND ag.deleted_at IS NULL AND ag.owner_user_id = :owner
        WHERE g.status IN ('COMPLETED', 'PUBLISHED')
          AND g.starts_at + make_interval(mins => g.duration_minutes) <= :now
          AND g.starts_at + make_interval(mins => g.duration_minutes) > :since
          AND EXISTS (SELECT 1 FROM team_draws d WHERE d.game_id = g.id AND d.published_at IS NOT NULL)
          AND NOT EXISTS (SELECT 1 FROM team_draw_feedback f WHERE f.game_id = g.id)
        ORDER BY g.starts_at DESC, g.id
        LIMIT 5
        """.trimIndent(),
    ).param("owner", ownerId).param("now", Timestamp.from(now)).param("since", Timestamp.from(now.minus(window))).query { rs, _ ->
        TeamFeedbackPrompt(
            groupId = rs.uuid("group_id"),
            groupName = rs.getString("group_name"),
            gameId = rs.uuid("id"),
            startsAt = rs.getTimestamp("starts_at").toInstant(),
            zoneId = rs.getString("zone_id"),
            localDate = rs.getObject("local_date", LocalDate::class.java),
        )
    }.list()

    private fun draw(condition: String, gameId: UUID, extra: String? = null, id: UUID? = null): StoredDraw? {
        val row = jdbc.sql("SELECT d.* FROM team_draws d WHERE $condition ${extra.orEmpty()}")
            .param("game", gameId).let { if (id != null) it.param("id", id) else it }
            .query { rs, _ -> rs.drawRow() }.optional().orElse(null) ?: return null
        val players = jdbc.sql("SELECT * FROM team_draw_players WHERE draw_id = :id ORDER BY team_number, display_name, member_user_id, guest_seq")
            .param("id", row.id).query { rs, _ -> rs.player() }.list()
        return row.copy(players = players)
    }

    private fun insertPlayers(drawId: UUID, players: List<StoredDrawPlayer>) {
        players.forEach { p ->
            jdbc.sql(
                """
                INSERT INTO team_draw_players (draw_id, member_user_id, guest_seq, team_number, initial_team, display_name, host_name,
                    gender, position, rated, attack, defense, block, setting, pass, serve, added_late, removed_at)
                VALUES (:draw, :member, :seq, :team, :initial, :name, :host, :gender, CAST(:position AS athlete_position), :rated,
                    :attack, :defense, :block, :setting, :pass, :serve, :late, :removed)
                """.trimIndent(),
            ).param("draw", drawId).param("member", p.ref.memberId).param("seq", p.ref.guestSeq).param("team", p.team)
                .param("initial", p.initialTeam, Types.SMALLINT).param("name", p.displayName.take(80))
                .param("host", p.hostName?.take(80), Types.VARCHAR).param("gender", p.gender?.name, Types.VARCHAR)
                .param("position", p.position?.name, Types.VARCHAR).param("rated", p.rated)
                .param("attack", decimal(p.skills[0])).param("defense", decimal(p.skills[1])).param("block", decimal(p.skills[2]))
                .param("setting", decimal(p.skills[3])).param("pass", decimal(p.skills[4])).param("serve", decimal(p.skills[5]))
                .param("late", p.addedLate).param("removed", p.removedAt?.let(Timestamp::from), Types.TIMESTAMP)
                .update()
        }
    }

    private fun event(cardId: UUID, change: CardChange) {
        jdbc.sql(
            """
            INSERT INTO team_skill_card_events (card_id, kind, game_id, actor_id, attack, defense, block, setting, pass, serve,
                                                adjustment, occurred_at)
            SELECT id, :kind, :game, :actor, attack, defense, block, setting, pass, serve, adjustment, :at
            FROM team_skill_cards WHERE id = :id
            """.trimIndent(),
        ).param("kind", change.kind).param("game", change.gameId, Types.OTHER).param("actor", change.actorId, Types.OTHER)
            .param("at", Timestamp.from(change.at)).param("id", cardId).update()
    }

    /** Notas novas: grava as notas (ou as apaga), quem e quando, e zera o ajuste. Só ajuste: mexe só no ajuste. */
    private fun upsertSet(change: CardChange): String = if (change.rated) {
        "attack = excluded.attack, defense = excluded.defense, block = excluded.block, setting = excluded.setting, " +
            "pass = excluded.pass, serve = excluded.serve, adjustment = excluded.adjustment, rated_at = excluded.rated_at, " +
            "rated_by = excluded.rated_by, adjusted_at = NULL, updated_at = excluded.updated_at"
    } else {
        "adjustment = excluded.adjustment, adjusted_at = excluded.adjusted_at, updated_at = excluded.updated_at"
    }

    private fun JdbcClient.StatementSpec.cardParams(change: CardChange): JdbcClient.StatementSpec {
        // Só ajuste: a linha nova (que o Postgres confere antes do ON CONFLICT) vai sem notas; a ficha existente as mantém.
        val values = change.ratings?.values()?.takeIf { change.rated }
        val at = Timestamp.from(change.at)
        return param("attack", values?.get(0), Types.SMALLINT).param("defense", values?.get(1), Types.SMALLINT)
            .param("block", values?.get(2), Types.SMALLINT).param("setting", values?.get(3), Types.SMALLINT)
            .param("pass", values?.get(4), Types.SMALLINT).param("serve", values?.get(5), Types.SMALLINT)
            .param("adjustment", BigDecimal.valueOf(change.adjustment).setScale(1, java.math.RoundingMode.HALF_UP))
            .param("ratedAt", if (change.rated && values != null) at else null, Types.TIMESTAMP)
            .param("ratedBy", if (change.rated && values != null) change.actorId else null, Types.OTHER)
            .param("adjustedAt", if (change.rated) null else at, Types.TIMESTAMP)
            .param("at", at)
    }

    private fun card(rs: ResultSet): SkillCard {
        val attack = rs.getObject("attack")
        val ratings = if (attack == null) null else SkillRatings(
            rs.getInt("attack"), rs.getInt("defense"), rs.getInt("block"), rs.getInt("setting"), rs.getInt("pass"), rs.getInt("serve"),
        )
        return SkillCard(
            id = rs.uuid("id"),
            userId = rs.getObject("user_id", UUID::class.java),
            guestKey = rs.getString("guest_key"),
            guestName = rs.getString("guest_name"),
            guestGender = rs.getString("guest_gender")?.let(PlayerGender::valueOf),
            ratings = ratings,
            adjustment = rs.getBigDecimal("adjustment").toDouble(),
            ratedAt = rs.getTimestamp("rated_at")?.toInstant(),
            ratedBy = rs.getObject("rated_by", UUID::class.java),
            ratedByName = rs.getString("rated_by_name"),
        )
    }

    private fun ResultSet.drawRow() = StoredDraw(
        id = uuid("id"),
        groupId = uuid("group_id"),
        gameId = uuid("game_id"),
        requestId = uuid("request_id"),
        teamCount = getInt("team_count"),
        seed = getLong("seed"),
        signature = getString("signature"),
        candidates = getInt("candidates"),
        fiveOne = getBoolean("five_one"),
        mixed = getBoolean("mixed"),
        current = getBoolean("current"),
        createdBy = uuid("created_by"),
        createdAt = getTimestamp("created_at").toInstant(),
        publishedAt = getTimestamp("published_at")?.toInstant(),
        swapCount = getInt("swap_count"),
        version = getLong("version"),
        players = emptyList(),
    )

    private fun ResultSet.player() = StoredDrawPlayer(
        ref = PlayerRef(uuid("member_user_id"), getInt("guest_seq")),
        team = getInt("team_number"),
        initialTeam = getObject("initial_team")?.let { (it as Number).toInt() },
        displayName = getString("display_name"),
        hostName = getString("host_name"),
        gender = getString("gender")?.let(PlayerGender::valueOf),
        position = getString("position")?.let(AthletePosition::valueOf),
        rated = getBoolean("rated"),
        skills = listOf("attack", "defense", "block", "setting", "pass", "serve").map { getBigDecimal(it).toDouble() },
        addedLate = getBoolean("added_late"),
        removedAt = getTimestamp("removed_at")?.toInstant(),
    )

    private fun ResultSet.uuid(column: String): UUID = getObject(column, UUID::class.java)

    private fun decimal(value: Double): BigDecimal = BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP)
}
