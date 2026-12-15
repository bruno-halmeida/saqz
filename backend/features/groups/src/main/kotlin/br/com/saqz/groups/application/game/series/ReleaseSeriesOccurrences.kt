package br.com.saqz.groups.application.game.series

import br.com.saqz.groups.application.game.ChangeGameLifecycle
import br.com.saqz.groups.application.game.WeeklyGameLimitReachedException
import br.com.saqz.groups.domain.game.GameMutation
import br.com.saqz.sharedkernel.subscription.GameCreationHorizon
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** Quem libera o próximo jogo de cada horário da série: um grupo depois da sincronização, todos na rotina. */
interface SeriesOccurrenceRelease {
    fun release(groupId: UUID)
    fun releaseAll()

    companion object {
        val None: SeriesOccurrenceRelease = object : SeriesOccurrenceRelease {
            override fun release(groupId: UUID) = Unit
            override fun releaseAll() = Unit
        }
    }
}

/** Ocorrência da série ainda em rascunho e o dono do grupo, que responde pela publicação automática. */
data class ReleasableOccurrence(
    val groupId: UUID,
    val gameId: UUID,
    val version: Long,
    val ownerId: UUID,
    val startsAt: Instant = Instant.EPOCH,
)

interface ReleasableOccurrenceRepository {
    /**
     * O próximo rascunho de cada horário (grupo, série, slot) que começa depois de [after], em grupo ativo.
     * Um por horário: o seguinte só conta depois que este começar.
     */
    fun nextOccurrences(after: Instant, groupId: UUID?): List<ReleasableOccurrence>
}

/**
 * Liberação da série: os jogos nascem mês a mês em rascunho e ficam invisíveis até aqui. O próximo jogo de cada
 * horário sai publicado qualquer que seja a distância, para o grupo nunca ficar sem ver o próximo jogo (DEB-163);
 * o que espera são os avisos, que só saem a partir de [br.com.saqz.groups.application.communication.GAME_NOTICE_LEAD_DAYS]
 * dias antes. Vale o mesmo caminho do "Publicar" manual (presença aberta, mensalistas confirmados), e nunca depois do
 * fim do plano ou do teste. É por estado: repetir não publica duas vezes e um rascunho publicado à mão não é tocado.
 */
class ReleaseSeriesOccurrences(
    private val repository: ReleasableOccurrenceRepository,
    private val lifecycle: ChangeGameLifecycle,
    private val horizon: GameCreationHorizon,
    private val clock: Clock,
    private val onFailure: (String, Throwable) -> Unit = { _, _ -> },
) : SeriesOccurrenceRelease {
    override fun release(groupId: UUID) = releaseNext(groupId)
    override fun releaseAll() = releaseNext(groupId = null)

    private fun releaseNext(groupId: UUID?) {
        repository.nextOccurrences(clock.instant(), groupId)
            .groupBy { it.groupId }
            // Grupo congelado (dono sem plano ativo): os jogos ficam guardados em rascunho; nada a liberar até o plano voltar.
            // Jogo no limite do plano ou depois fica em rascunho e sai sozinho quando o plano renova (DEB-075).
            .mapNotNull { (group, occurrences) -> horizon.startsBefore(group)?.let { limit -> occurrences.filter { it.startsAt < limit } } }
            .flatten()
            .forEach { occurrence ->
                // Um jogo com problema não segura os outros; o resultado que não é sucesso
                // (versão mudou, já publicado) converge sozinho na próxima rodada.
                runCatching {
                    lifecycle.execute(
                        actor = occurrence.ownerId,
                        groupId = occurrence.groupId,
                        gameId = occurrence.gameId,
                        expectedVersion = occurrence.version,
                        mutation = GameMutation.PUBLISH,
                        enforceTiming = false,
                    )
                }.onFailure {
                    // Semana já com o jogo do gestor no limite do plano (Titular): a ocorrência cede e fica em rascunho.
                    if (it !is WeeklyGameLimitReachedException) onFailure("game ${occurrence.gameId}", it)
                }
            }
    }
}
