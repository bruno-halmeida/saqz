package br.com.saqz.groups.adapter.output.jdbc.game

import br.com.saqz.groups.application.game.FrozenGroupGamesRepository
import br.com.saqz.groups.application.game.HeldGame
import org.springframework.jdbc.core.simple.JdbcClient
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource

/**
 * Jogo guardado = rascunho com `published_at`: o gatilho `games_published_at` (V85) carimba a primeira publicação e
 * nunca limpa, e só [hold] leva um jogo publicado de volta a rascunho. Por isso não precisa de coluna nova.
 */
class JdbcFrozenGroupGamesRepository(dataSource: DataSource) : FrozenGroupGamesRepository {
    private val jdbc = JdbcClient.create(dataSource)

    override fun groupsWithUpcomingPublishedGames(after: Instant): List<UUID> = jdbc.sql(UPCOMING_PUBLISHED_GROUPS)
        .param("after", Timestamp.from(after))
        .query(UUID::class.java)
        .list()
        .filterNotNull()

    override fun hold(groupId: UUID, after: Instant): Int = jdbc.sql(HOLD)
        .param("groupId", groupId)
        .param("after", Timestamp.from(after))
        .update()

    override fun heldGames(after: Instant): List<HeldGame> = jdbc.sql(HELD_GAMES)
        .param("after", Timestamp.from(after))
        .query { rs, _ ->
            HeldGame(
                groupId = rs.getObject("group_id", UUID::class.java),
                gameId = rs.getObject("id", UUID::class.java),
                version = rs.getLong("version"),
                ownerId = rs.getObject("owner_user_id", UUID::class.java),
                startsAt = rs.getTimestamp("starts_at").toInstant(),
            )
        }
        .list()

    private companion object {
        const val UPCOMING_PUBLISHED_GROUPS = """
            SELECT DISTINCT g.group_id
            FROM games g
            JOIN access_groups groups ON groups.id = g.group_id AND groups.deleted_at IS NULL
            WHERE g.status = 'PUBLISHED' AND g.starts_at > :after
        """

        // Só o status muda: horário, local, vagas, série, presenças e cobranças ficam como estão. A versão sobe para o
        // app que ainda tem o jogo aberto não gravar por cima.
        const val HOLD = """
            UPDATE games SET status = 'DRAFT', version = version + 1, updated_at = now()
            WHERE group_id = :groupId AND status = 'PUBLISHED' AND starts_at > :after
        """

        const val HELD_GAMES = """
            SELECT g.group_id, g.id, g.version, g.starts_at, groups.owner_user_id
            FROM games g
            JOIN access_groups groups ON groups.id = g.group_id AND groups.deleted_at IS NULL
            WHERE g.status = 'DRAFT' AND g.published_at IS NOT NULL AND g.starts_at > :after
            ORDER BY g.group_id, g.starts_at, g.id
        """
    }
}
