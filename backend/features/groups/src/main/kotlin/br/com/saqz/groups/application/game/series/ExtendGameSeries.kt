package br.com.saqz.groups.application.game.series

import br.com.saqz.groups.application.game.FrozenGroupGames
import br.com.saqz.groups.application.game.recurrence.MaterializeWeeklySeries
import br.com.saqz.sharedkernel.subscription.GameCreationHorizon
import br.com.saqz.sharedkernel.job.JobLog
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/**
 * Rotina da recorrência: jogos nascem mês a mês, conforme o plano do dono renova
 * ([GameCreationHorizon]), e o próximo de cada horário fica sempre liberado
 * ([ReleaseSeriesOccurrences]). Grupo congelado (dono sem plano ativo) não perde nada: a série fica
 * como está e os jogos publicados voltam a rascunho, guardados; quando o plano volta, eles são
 * publicados de novo e a série volta a gerar e liberar ([FrozenGroupGames]).
 * Tudo aqui é por estado, então rodar duas vezes (ou em duas instâncias) não duplica nada.
 */
class ExtendGameSeries(
    private val series: WeeklySeriesRepository,
    private val schedules: ScheduleSeriesDefaultsRepository,
    private val materialize: MaterializeWeeklySeries,
    private val scheduleSeries: ScheduleSeriesSync,
    private val horizon: GameCreationHorizon,
    private val clock: Clock,
    private val release: SeriesOccurrenceRelease = SeriesOccurrenceRelease.None,
    private val frozen: FrozenGroupGames = FrozenGroupGames.None,
    private val onFailure: (String, Throwable) -> Unit = { _, _ -> },
) {
    /**
     * Quantas séries e quantos grupos de agenda a rodada percorreu, quantos passos falharam, e quantos jogos ela
     * guardou (grupo congelado) e publicou de volta (plano voltou).
     */
    data class Outcome(val series: Int, val groups: Int, val failed: Int, val held: Int = 0, val restored: Int = 0)

    fun run(): Outcome {
        var failed = 0
        val open = series.openSeries()
        open.forEach { (groupId, lineageId) ->
            guarded("series $lineageId", groupId, failed = { failed++ }) {
                val current = series.find(groupId, lineageId) ?: return@guarded
                val today = LocalDate.ofInstant(clock.instant(), ZoneId.of(current.rule.zoneId))
                // Sem horizonte = grupo congelado: a série fica guardada, sem gerar nada, até o plano voltar.
                if (horizon.until(groupId) != null) materialize.execute(current.rule, today)
            }
        }
        // Cobre agenda que ficou sem série e quem voltou a ter plano com a série cancelada pela regra antiga do
        // congelamento (ela renasce numa geração nova).
        val scheduled = schedules.groupsWithRegularSlots()
        scheduled.forEach { groupId -> guarded("group $groupId", groupId, failed = { failed++ }) { scheduleSeries.sync(groupId) } }
        var held = 0
        guarded("hold", null, failed = { failed++ }) { held = frozen.hold() }
        // Antes da liberação: o jogo guardado volta publicado e a série segue dele para a frente.
        var restored = 0
        guarded("restore", null, failed = { failed++ }) { restored = frozen.restore() }
        // Também as séries sem horário regular (criadas pelo editor de jogo em grupos antigos).
        guarded("release", null, failed = { failed++ }) { release.releaseAll() }
        return Outcome(open.size, scheduled.size, failed, held, restored)
    }

    // Um grupo com conflito de horário não pode parar a rotina dos outros.
    private fun guarded(what: String, groupId: java.util.UUID?, failed: () -> Unit, block: () -> Unit) =
        runCatching(block).onFailure {
            failed()
            JobLog.itemFailed("extend_game_series", "step_failed", it, "groupId" to groupId, "step" to what.substringBefore(' '))
            onFailure(what, it)
        }
}
