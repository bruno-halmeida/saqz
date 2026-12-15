package br.com.saqz.groups.application.game.recurrence

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.domain.game.GameCapacity
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.game.recurrence.RecurrenceValidationError
import br.com.saqz.groups.domain.game.recurrence.WeeklyRecurrenceResolver
import br.com.saqz.groups.domain.game.recurrence.WeeklyRecurrenceResult
import br.com.saqz.groups.domain.game.recurrence.WeeklySeriesRule
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import br.com.saqz.sharedkernel.subscription.GameCreationHorizon
import br.com.saqz.sharedkernel.subscription.GroupWriteAccess
import br.com.saqz.groups.domain.game.recurrence.ResolvedWeeklyOccurrence

data class MaterializedGameOccurrence(
    val id: UUID,
    val occurrence: br.com.saqz.groups.domain.game.recurrence.ResolvedWeeklyOccurrence,
    val status: GameStatus,
    val createdAt: Instant,
)

/** Jogo só nasce no futuro e dentro do horizonte mensal do plano ([GameCreationHorizon]). */
fun List<ResolvedWeeklyOccurrence>.creatableBetween(now: Instant, until: Instant): List<ResolvedWeeklyOccurrence> =
    filter { it.startsAt > now && it.startsAt < until }

fun interface ScheduleMaterializationPolicy { fun isPaused(groupId: UUID): Boolean }

fun interface GameIdFactory { fun create(): UUID }

fun interface OccurrenceMaterializationRepository {
    fun insertIfAbsent(occurrences: List<MaterializedGameOccurrence>): Int

    /** Com [weeklyGameLimit], a ocorrência que estouraria a semana não nasce (conferido na transação, com trava). */
    fun insertIfAbsent(occurrences: List<MaterializedGameOccurrence>, weeklyGameLimit: Int?): Int = insertIfAbsent(occurrences)
}

sealed interface MaterializeWeeklySeriesResult {
    data class Success(val generated: Int, val inserted: Int) : MaterializeWeeklySeriesResult
    data class Invalid(val errors: List<RecurrenceValidationError>) : MaterializeWeeklySeriesResult
}

class MaterializeWeeklySeries(
    private val transactionRunner: TransactionRunner,
    private val repository: OccurrenceMaterializationRepository,
    private val ids: GameIdFactory,
    private val clock: Clock,
    private val writeAccess: GroupWriteAccess = GroupWriteAccess.Unrestricted,
    private val schedulePolicy: ScheduleMaterializationPolicy = ScheduleMaterializationPolicy { false },
    private val horizon: GameCreationHorizon = GameCreationHorizon.Unlimited,
    private val weeklyAllowance: br.com.saqz.groups.application.game.WeeklyGameAllowance =
        br.com.saqz.groups.application.game.WeeklyGameAllowance.Unlimited,
) {
    fun execute(rule: WeeklySeriesRule, from: LocalDate): MaterializeWeeklySeriesResult {
        val resolved = when (val result = WeeklyRecurrenceResolver.resolve(rule, from, GameCapacity.LEGACY_MIN)) {
            is WeeklyRecurrenceResult.Invalid -> return MaterializeWeeklySeriesResult.Invalid(result.errors)
            is WeeklyRecurrenceResult.Valid -> result.occurrences
        }
        val createdAt = clock.instant()
        val until = horizon.until(rule.groupId) ?: return MaterializeWeeklySeriesResult.Success(0, 0)
        val materialized = resolved.creatableBetween(createdAt, until).map { MaterializedGameOccurrence(ids.create(), it, GameStatus.DRAFT, createdAt) }
        return transactionRunner.inTransaction {
            if (!writeAccess.canWrite(rule.groupId) || schedulePolicy.isPaused(rule.groupId)) return@inTransaction MaterializeWeeklySeriesResult.Success(0, 0)
            val limit = weeklyAllowance.limitFor(rule.groupId)
            val inserted = if (limit == null) repository.insertIfAbsent(materialized) else repository.insertIfAbsent(materialized, limit)
            MaterializeWeeklySeriesResult.Success(materialized.size, inserted)
        }
    }
}
