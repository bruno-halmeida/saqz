package br.com.saqz.groups.application.teams

import br.com.saqz.groups.application.communication.WhatsAppTeamLineup
import java.util.UUID

/** Versão e dados públicos da última divulgação, lidos juntos, sem fichas ou notas. */
class PublishedLineup(val drawId: UUID, val version: Long, val lineup: WhatsAppTeamLineup)

fun interface PublishedLineupReader {
    fun latest(groupId: UUID, gameId: UUID, viewer: UUID): PublishedLineup?
}

fun interface LineupRenderer {
    fun jpeg(lineup: WhatsAppTeamLineup): ByteArray
}

sealed interface TeamImageResult {
    class Image(val bytes: ByteArray) : TeamImageResult
    data object Hidden : TeamImageResult
    data object Forbidden : TeamImageResult
    data object Conflict : TeamImageResult
}

/** Compartilhar manualmente só lê a escalação. Nunca publica ou cria uma mensagem. */
class TeamLineupImages(
    private val teams: TeamsRepository,
    private val published: PublishedLineupReader,
    private val renderer: LineupRenderer,
) {
    fun read(actorId: UUID, groupId: UUID, gameId: UUID, drawId: UUID, version: Long): TeamImageResult {
        val group = teams.group(actorId, groupId)?.takeIf { it.court && it.role != null } ?: return TeamImageResult.Hidden
        if (!group.organizer) return TeamImageResult.Forbidden
        val result = published.latest(groupId, gameId, actorId) ?: return TeamImageResult.Hidden
        // A versão reinicia a cada novo sorteio. Ela só identifica a imagem junto do id.
        if (result.drawId != drawId || result.version != version) return TeamImageResult.Conflict
        return TeamImageResult.Image(renderer.jpeg(result.lineup))
    }
}
