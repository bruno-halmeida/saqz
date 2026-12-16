package br.com.saqz.groups.adapter.output.jdbc.teams

import br.com.saqz.groups.application.communication.WhatsAppTeamLineup
import br.com.saqz.groups.application.teams.PublishedLineup
import br.com.saqz.groups.application.teams.PublishedLineupReader
import org.springframework.jdbc.core.simple.JdbcClient
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.sql.DataSource

/** O envio automático expira no fim do jogo. O organizador ainda pode compartilhar a escalação do jogo encerrado. */
class JdbcPublishedLineups(dataSource: DataSource) : PublishedLineupReader {
    private val jdbc = JdbcClient.create(dataSource)

    override fun latest(groupId: UUID, gameId: UUID, viewer: UUID): PublishedLineup? =
        read(groupId, gameId, viewer, liveOnly = false)

    fun forNotification(groupId: UUID, gameId: UUID, viewer: UUID, drawId: UUID): WhatsAppTeamLineup? =
        read(groupId, gameId, viewer, liveOnly = true)?.takeIf { it.drawId == drawId }?.lineup

    private fun read(groupId: UUID, gameId: UUID, viewer: UUID, liveOnly: Boolean): PublishedLineup? {
        val players = jdbc.sql(
            """
            SELECT d.id, d.version, p.team_number, p.display_name, photos.photo_bytes, g.local_date, g.local_time,
                   g.venue_name, g.venue_court, coalesce(b.group_name, ag.name) AS group_name
            FROM games g
            JOIN access_groups ag ON ag.id = g.group_id AND ag.deleted_at IS NULL
            LEFT JOIN group_whatsapp_bindings b ON b.group_id = ag.id AND b.enabled AND b.broken_at IS NULL
            JOIN LATERAL (
                SELECT id, version FROM team_draws
                WHERE game_id = g.id AND group_id = g.group_id AND published_at IS NOT NULL
                ORDER BY published_at DESC, created_at DESC LIMIT 1
            ) d ON true
            JOIN team_draw_players p ON p.draw_id = d.id AND p.removed_at IS NULL
            -- O convidado usa o ID de quem o convidou, mas nunca a foto.
            LEFT JOIN access_user_photos photos ON p.guest_seq = 0 AND photos.user_id = p.member_user_id
              AND EXISTS (SELECT 1 FROM group_memberships gm WHERE gm.group_id = g.group_id AND gm.user_id = p.member_user_id AND gm.active)
              AND EXISTS (SELECT 1 FROM group_memberships gm WHERE gm.group_id = g.group_id AND gm.user_id = :viewer)
              AND NOT EXISTS (SELECT 1 FROM user_blocks b WHERE b.blocker_id = :viewer AND b.blocked_id = p.member_user_id)
            WHERE g.id = :game AND g.group_id = :group AND g.status IN ('PUBLISHED', 'COMPLETED')
              AND (NOT :live OR (g.status = 'PUBLISHED' AND g.starts_at + make_interval(mins => g.duration_minutes) > now()))
            ORDER BY p.team_number, lower(p.display_name), p.member_user_id, p.guest_seq
            """.trimIndent(),
        ).param("group", groupId).param("game", gameId).param("viewer", viewer).param("live", liveOnly).query { rs, _ ->
            Row(
                rs.getObject("id", UUID::class.java), rs.getLong("version"), rs.getString("group_name"),
                rs.getInt("team_number"), WhatsAppTeamLineup.Player(rs.getString("display_name"), rs.getBytes("photo_bytes")),
                rs.getObject("local_date", LocalDate::class.java), rs.getObject("local_time", LocalTime::class.java),
                rs.getString("venue_name"), rs.getString("venue_court"),
            )
        }.list()
        val game = players.firstOrNull() ?: return null
        val day = game.day.format(LINEUP_DATE).replace(".", "").replaceFirstChar { it.uppercaseChar() }
        val time = game.time.format(if (game.time.minute == 0) HOUR else HOUR_MINUTES)
        val venue = listOfNotNull(game.venue, game.court?.trim()?.takeIf { it.isNotEmpty() }).joinToString(" · ")
        val teams = players.groupBy({ it.team }, { it.player }).mapValues { (_, roster) -> roster.sortedBy { it.name.lowercase() } }
        return PublishedLineup(game.id, game.version, WhatsAppTeamLineup(game.name, "$day · $time", venue, teams))
    }

    private class Row(
        val id: UUID, val version: Long, val name: String, val team: Int, val player: WhatsAppTeamLineup.Player,
        val day: LocalDate, val time: LocalTime, val venue: String, val court: String?,
    )

    private companion object {
        val LINEUP_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.forLanguageTag("pt-BR"))
        val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH'h'")
        val HOUR_MINUTES: DateTimeFormatter = DateTimeFormatter.ofPattern("HH'h'mm")
    }
}
