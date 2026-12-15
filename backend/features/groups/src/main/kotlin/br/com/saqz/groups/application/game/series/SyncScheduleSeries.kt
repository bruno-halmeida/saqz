package br.com.saqz.groups.application.game.series

import br.com.saqz.groups.application.game.recurrence.GameIdFactory
import br.com.saqz.groups.application.game.recurrence.MaterializedGameOccurrence
import br.com.saqz.groups.application.game.recurrence.creatableBetween
import br.com.saqz.sharedkernel.subscription.GameCreationHorizon
import br.com.saqz.groups.domain.game.GameCapacity
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.game.GameVenueSnapshot
import br.com.saqz.groups.domain.game.recurrence.WeeklyRecurrenceResolver
import br.com.saqz.groups.domain.game.recurrence.WeeklyRecurrenceResult
import br.com.saqz.groups.domain.game.recurrence.WeeklySeriesRule
import br.com.saqz.groups.domain.game.recurrence.WeeklySlotRule
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** Roda depois do commit de quem chamou; é por estado, então repetir a chamada não duplica nada. */
fun interface ScheduleSeriesSync { fun sync(groupId: UUID) }

data class ScheduleSeriesSlot(val weekday: DayOfWeek, val startTime: LocalTime, val durationMinutes: Int)
data class ScheduleSeriesDefaults(
    val title: String,
    val zoneId: String,
    val paused: Boolean,
    val venue: GameVenueSnapshot?,
    val capacity: Int,
    val confirmationLeadMinutes: Int,
    val gameFeeCents: Long?,
    val slots: List<ScheduleSeriesSlot>,
    /** "Sem diária" do grupo (DEB-146): o horário regular e os jogos dele copiam a marca. */
    val noGameFee: Boolean = false,
)
interface ScheduleSeriesDefaultsRepository {
    fun seriesDefaults(groupId: UUID): ScheduleSeriesDefaults?
    /** Grupos ativos com horário regular: os que a rotina mantém com série. */
    fun groupsWithRegularSlots(): List<UUID> = emptyList()
}

/** Mantém a série semanal do grupo igual aos horários regulares: cria, edita daqui para frente ou cancela. */
class SyncScheduleSeries(
    private val defaults: ScheduleSeriesDefaultsRepository,
    private val series: WeeklySeriesRepository,
    private val boundary: ApplySeriesBoundary,
    private val ids: GameIdFactory,
    private val clock: Clock,
    private val horizon: GameCreationHorizon = GameCreationHorizon.Unlimited,
    private val release: SeriesOccurrenceRelease = SeriesOccurrenceRelease.None,
    private val weeklyAllowance: br.com.saqz.groups.application.game.WeeklyGameAllowance =
        br.com.saqz.groups.application.game.WeeklyGameAllowance.Unlimited,
) : ScheduleSeriesSync {
    override fun sync(groupId: UUID) {
        // A série recém-criada ou editada libera o próximo jogo de cada horário na hora. A rotina de hora em hora também
        // passa aqui: sem mudança, quem libera é o `releaseAll`, logo depois.
        if (syncSeries(groupId)) release.release(groupId)
    }

    /** True quando a série foi criada ou editada. */
    private fun syncSeries(groupId: UUID): Boolean {
        val group = defaults.seriesDefaults(groupId) ?: return false
        // Pausa = "para de criar novos jogos; os já criados continuam" (group_schedule_pause_help).
        if (group.paused) return false
        // A série exige local (venue_name/venue_address NOT NULL); sem quadra padrão não há o que gerar.
        val venue = group.venue ?: return false
        // Sem horizonte = grupo congelado (dono sem plano ativo): a série fica guardada como está, sem criar nem cancelar
        // nada; os jogos já publicados ficam em rascunho pela rotina e voltam quando o plano volta (HoldGamesWhileFrozen).
        val until = horizon.until(groupId) ?: return false
        val now = clock.instant()
        val today = LocalDate.ofInstant(now, ZoneId.of(group.zoneId))

        // ponytail: a geração da série mora no id derivado, sem coluna nova. Série cancelada (recorrência
        // desligada) fica fechada e a próxima ativação abre a geração seguinte; custa 1 SELECT por ativação passada.
        var generation = 0
        var current = series.find(groupId, lineageId(groupId, generation))
        var start = today
        while (current != null && current.rule.activeThroughDate != null) {
            // A geração nova nunca começa antes do fim da anterior.
            start = maxOf(start, current.rule.activeThroughDate!!.plusDays(1))
            generation++
            current = series.find(groupId, lineageId(groupId, generation))
        }
        // Jogo avulso já marcado no horário de um slot (o "marcar jogo" com repetição faz isso de
        // propósito) não vira conflito: a série não cria essa ocorrência. Se o avulso está publicado,
        // ele é adotado como o primeiro jogo do horário; rascunho avulso segue do gestor, só pulado.
        val occupied = series.occupiedStartsAt(groupId, lineageId(groupId, generation), now)
        val ranges = series.occupiedRanges(groupId, lineageId(groupId, generation), now)
        val adoptable = series.adoptableStartsAt(groupId, lineageId(groupId, generation), now)
        val slots = group.slots.map { slot ->
            WeeklySlotRule(
                // Chave por dia+hora: horário que não mudou mantém os mesmos jogos (e presenças) na edição.
                slotKey = derivedId(groupId, "slot:${slot.weekday}:${slot.startTime}"),
                weekday = slot.weekday,
                localTime = slot.startTime,
                durationMinutes = slot.durationMinutes,
                venue = venue,
                // O padrão do grupo pode ser antigo (2 ou 3): o horário regular nasce com o mínimo de hoje.
                capacity = group.capacity.coerceAtLeast(GameCapacity.MIN),
                confirmationLeadMinutes = group.confirmationLeadMinutes,
                gameFeeCents = group.gameFeeCents,
                title = group.title,
                noGameFee = group.gameFeeCents == null && group.noGameFee,
            )
        }
        when {
            current == null && slots.isEmpty() -> return false
            current == null -> create(groupId, generation, group.zoneId, start, slots, until, occupied, ranges, adoptable)
            current.rule.slots.toSet() == slots.toSet() -> return false
            // Vale a partir de agora: a fronteira é hoje e o repositório não toca em jogo que já começou.
            else -> boundary.thisAndFuture(
                groupId = groupId,
                currentRevisionId = current.rule.revisionId,
                expectedVersion = current.version,
                successorRule = current.rule.copy(
                    revisionId = ids.create(),
                    localStartDate = maxOf(today, current.rule.localStartDate),
                    // CANCEL ainda grava a revisão sucessora e ela precisa de slots válidos.
                    slots = slots.ifEmpty { current.rule.slots },
                ),
                revisionNumber = current.revisionNumber + 1,
                boundary = maxOf(today, current.rule.localStartDate),
                action = if (slots.isEmpty()) SeriesBoundaryAction.CANCEL else SeriesBoundaryAction.EDIT,
                skipStartsAt = occupied,
                skipRanges = ranges,
                adoptStartsAt = adoptable,
            )
        }
        return true
    }

    @Suppress("LongParameterList")
    private fun create(
        groupId: UUID,
        generation: Int,
        zoneId: String,
        start: LocalDate,
        slots: List<WeeklySlotRule>,
        until: java.time.Instant,
        occupied: Set<java.time.Instant>,
        ranges: List<OccupiedRange>,
        adoptable: Set<java.time.Instant>,
    ) {
        val rule = WeeklySeriesRule(
            groupId = groupId,
            seriesId = lineageId(groupId, generation),
            revisionId = derivedId(groupId, "revision:$generation"),
            zoneId = zoneId,
            localStartDate = start,
            slots = slots,
        )
        val resolved = when (val result = WeeklyRecurrenceResolver.resolve(rule, start)) {
            is WeeklyRecurrenceResult.Invalid -> return
            is WeeklyRecurrenceResult.Valid -> result.occurrences
        }
        val now = clock.instant()
        // O horário de hoje que já passou não vira jogo.
        // O resto nasce mês a mês, pela ExtendGameSeries.
        val creatable = resolved.creatableBetween(now, until)
        val materialized = creatable.filterNot { occurrence -> occurrence.startsAt in occupied || ranges.any { it.overlaps(occurrence.startsAt, occurrence.slot.durationMinutes) } }
            .map { MaterializedGameOccurrence(ids.create(), it, GameStatus.DRAFT, now) }
        val adopted = creatable.filter { it.startsAt in adoptable }
        series.createWithin(weeklyAllowance, rule, materialized, adopted)
    }

    private fun lineageId(groupId: UUID, generation: Int) = derivedId(groupId, "series:$generation")
    private fun derivedId(groupId: UUID, part: String) =
        UUID.nameUUIDFromBytes("schedule-series:$groupId:$part".toByteArray())
}
