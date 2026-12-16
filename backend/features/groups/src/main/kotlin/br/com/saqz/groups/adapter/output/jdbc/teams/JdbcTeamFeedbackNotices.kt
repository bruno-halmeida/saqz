package br.com.saqz.groups.adapter.output.jdbc.teams

import br.com.saqz.groups.application.teams.TEAM_FEEDBACK_EVENT
import br.com.saqz.groups.application.teams.TeamFeedbackNoticeRepository
import br.com.saqz.groups.application.teams.teamFeedbackBody
import br.com.saqz.groups.application.teams.teamFeedbackTitle
import org.springframework.jdbc.core.simple.JdbcClient
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.sql.DataSource

class JdbcTeamFeedbackNotices(dataSource: DataSource) : TeamFeedbackNoticeRepository {
    private val jdbc = JdbcClient.create(dataSource)

    override fun pending(now: Instant, since: Instant): List<UUID> = jdbc.sql(
        """
        SELECT g.id FROM games g
        JOIN access_groups ag ON ag.id = g.group_id AND ag.deleted_at IS NULL
        WHERE g.status = 'COMPLETED'
          AND g.starts_at + make_interval(mins => g.duration_minutes) BETWEEN :since AND :now
          AND EXISTS (SELECT 1 FROM team_draws d WHERE d.game_id = g.id AND d.published_at IS NOT NULL)
          AND NOT EXISTS (SELECT 1 FROM team_draw_feedback f WHERE f.game_id = g.id)
          AND NOT EXISTS (SELECT 1 FROM group_messages m WHERE m.game_id = g.id AND m.event_kind = '$TEAM_FEEDBACK_EVENT')
        ORDER BY g.starts_at, g.id
        """.trimIndent(),
    ).param("now", Timestamp.from(now)).param("since", Timestamp.from(since)).query(UUID::class.java).list().filterNotNull()

    override fun publish(gameId: UUID): Boolean {
        // Trava o jogo e confere de novo: quem respondeu entre a lista e aqui não recebe.
        val game = jdbc.sql(
            """
            SELECT g.group_id, g.local_date, ag.owner_user_id, ag.name FROM games g
            JOIN access_groups ag ON ag.id = g.group_id AND ag.deleted_at IS NULL
            WHERE g.id = :game AND NOT EXISTS (SELECT 1 FROM team_draw_feedback f WHERE f.game_id = g.id)
            FOR UPDATE OF g
            """.trimIndent(),
        ).param("game", gameId).query { rs, _ ->
            Notice(
                rs.getObject("group_id", UUID::class.java), rs.getObject("local_date", LocalDate::class.java),
                rs.getObject("owner_user_id", UUID::class.java), rs.getString("name"),
            )
        }.optional().orElse(null) ?: return false
        val message = UUID.randomUUID()
        val inserted = jdbc.sql(
            """
            INSERT INTO group_messages (id, group_id, author_id, author_name, channel, request_id, body, game_id, event_kind, push_title)
            SELECT :id, :group, :owner, display_name, 'FIRST_MEMBER', :request, :body, :game, '$TEAM_FEEDBACK_EVENT', :title
            FROM access_users WHERE id = :owner
            ON CONFLICT DO NOTHING
            """.trimIndent(),
        ).param("id", message).param("group", game.groupId).param("owner", game.ownerId)
            .param("request", UUID.nameUUIDFromBytes("team-feedback:$gameId".toByteArray()))
            .param("body", teamFeedbackBody(game.localDate)).param("game", gameId).param("title", teamFeedbackTitle(game.groupName))
            .update()
        if (inserted == 0) return false
        // Só o dono responde (SORT-005): a notificação vai só para ele.
        jdbc.sql(
            """
            INSERT INTO group_notifications (recipient_id, message_id)
            SELECT m.user_id, :message FROM group_memberships m
            WHERE m.group_id = :group AND m.user_id = :owner AND m.active
            """.trimIndent(),
        ).param("message", message).param("group", game.groupId).param("owner", game.ownerId).update()
        jdbc.sql(
            "UPDATE group_messages SET recipient_count = (SELECT count(*) FROM group_notifications WHERE message_id = :id AND in_app) WHERE id = :id",
        ).param("id", message).update()
        return true
    }

    private data class Notice(val groupId: UUID, val localDate: LocalDate, val ownerId: UUID, val groupName: String)
}
