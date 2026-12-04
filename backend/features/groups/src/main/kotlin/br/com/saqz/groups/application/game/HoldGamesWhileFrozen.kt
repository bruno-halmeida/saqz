package br.com.saqz.groups.application.game

import br.com.saqz.groups.domain.game.GameMutation
import br.com.saqz.sharedkernel.subscription.GameCreationHorizon
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** O que a rotina da recorrência faz com os jogos quando o plano do dono congela o grupo e quando ele volta. */
interface FrozenGroupGames {
    /** Guarda os jogos dos grupos que congelaram; devolve quantos jogos guardou. */
    fun hold(): Int

    /** Publica de novo os jogos guardados dos grupos que voltaram a ter plano; devolve quantos publicou. */
    fun restore(): Int

    companion object {
        val None: FrozenGroupGames = object : FrozenGroupGames {
            override fun hold() = 0
            override fun restore() = 0
        }
    }
}

/** Jogo guardado pelo congelamento: rascunho que já foi publicado e ainda não começou. */
data class HeldGame(
    val groupId: UUID,
    val gameId: UUID,
    val version: Long,
    val ownerId: UUID,
    val startsAt: Instant,
)

interface FrozenGroupGamesRepository {
    /** Grupos ativos com jogo publicado que começa depois de [after]: os candidatos a guardar. */
    fun groupsWithUpcomingPublishedGames(after: Instant): List<UUID>

    /** Leva de volta a rascunho os jogos publicados do grupo que começam depois de [after]; devolve quantos. */
    fun hold(groupId: UUID, after: Instant): Int

    /** Jogos guardados (rascunho com `published_at`) que começam depois de [after], em grupo ativo. */
    fun heldGames(after: Instant): List<HeldGame>
}

/**
 * Grupo congelado (dono sem plano ativo: o teste acabou sem assinatura ou a assinatura venceu, a mesma regra do
 * [GameCreationHorizon] nulo) guarda os jogos em vez de cancelá-los. O jogo publicado que ainda não começou volta a
 * rascunho, com tudo o que tem: horário, local, vagas, série e presenças. Rascunho ninguém vê nem confirma, e não entra
 * em lista, lembrete nem aviso. A série fica como está e só para de gerar e de liberar.
 *
 * Quando o plano volta, o jogo guardado que ainda não começou é publicado pelo mesmo caminho do "Publicar" (os avisos
 * seguem a regra normal da janela), sem o organizador fazer nada; jogo além do fim do plano espera a renovação, como
 * a liberação da série (DEB-075). O que começou durante o congelamento não volta: fica rascunho, como todo jogo passado
 * que não foi publicado. O rascunho que o organizador deixou de propósito nunca foi publicado e não é tocado.
 *
 * É por estado: repetir não guarda nem publica duas vezes.
 */
class HoldGamesWhileFrozen(
    private val repository: FrozenGroupGamesRepository,
    private val lifecycle: ChangeGameLifecycle,
    private val horizon: GameCreationHorizon,
    private val clock: Clock,
    private val onFailure: (String, Throwable) -> Unit = { _, _ -> },
) : FrozenGroupGames {
    override fun hold(): Int {
        val now = clock.instant()
        return repository.groupsWithUpcomingPublishedGames(now)
            .filter { horizon.until(it) == null }
            .sumOf { group ->
                // Um grupo com problema não segura os outros; a próxima rodada tenta de novo.
                runCatching { repository.hold(group, now) }.onFailure { onFailure("group $group", it) }.getOrDefault(0)
            }
    }

    override fun restore(): Int = repository.heldGames(clock.instant())
        .groupBy { it.groupId }
        .mapNotNull { (group, games) -> horizon.startsBefore(group)?.let { limit -> games.filter { it.startsAt < limit } } }
        .flatten()
        .count { game ->
            // Versão mudou ou já publicado à mão: converge sozinho na próxima rodada.
            runCatching {
                lifecycle.execute(
                    actor = game.ownerId,
                    groupId = game.groupId,
                    gameId = game.gameId,
                    expectedVersion = game.version,
                    mutation = GameMutation.PUBLISH,
                    enforceTiming = false,
                ) is GameCommandResult.Success
            }.onFailure { onFailure("game ${game.gameId}", it) }.getOrDefault(false)
        }
}
