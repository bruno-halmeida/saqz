package br.com.saqz.groups.application.onboarding

import br.com.saqz.groups.application.attendance.AttendanceCommandResult
import br.com.saqz.groups.application.attendance.RespondAttendance
import br.com.saqz.groups.application.create.CreateGroup
import br.com.saqz.groups.application.create.CreateGroupResult
import br.com.saqz.groups.application.create.GroupCreationRepository
import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.application.game.ChangeGameLifecycle
import br.com.saqz.groups.application.game.CreateGame
import br.com.saqz.groups.application.game.GameCommandResult
import br.com.saqz.groups.application.game.series.ScheduleSeriesSync
import br.com.saqz.groups.domain.attendance.AttendanceIntent
import br.com.saqz.groups.domain.attendance.AttendanceSource
import br.com.saqz.groups.domain.attendance.AttendanceStatus
import br.com.saqz.groups.domain.game.CreateGameInput
import br.com.saqz.groups.domain.game.GameMutation
import br.com.saqz.groups.domain.game.recurrence.WeeklyRecurrenceResolver
import br.com.saqz.groups.domain.group.CourtPlayStyle
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.group.GroupModality
import br.com.saqz.groups.domain.group.GroupProfileDefaultsInput
import br.com.saqz.groups.domain.group.GroupValidationError
import br.com.saqz.groups.domain.group.GroupVenueInput
import br.com.saqz.groups.domain.group.RegularSlotInput
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/**
 * O que a web junta no navegador antes de a conta existir: o grupo, o primeiro jogo e a opção de repetir toda semana.
 * Nulo = o padrão do app ao criar grupo (`GroupSetupDefaults`), menos o valor por jogo: sem valor e sem marca vale o
 * cadastro sem cobrança por jogo. A prioridade de mensalista nasce desligada: o grupo
 * ainda não tem mensalista.
 */
data class GroupWithFirstGameInput(
    val name: String?,
    val modality: GroupModality?,
    val composition: GroupComposition? = null,
    val weekday: DayOfWeek?,
    val startTime: LocalTime?,
    val durationMinutes: Int? = null,
    val venue: GroupVenueInput?,
    val capacity: Int? = null,
    val gameFeeCents: Long? = null,
    val noGameFee: Boolean? = null,
    val repeatWeekly: Boolean = true,
    val monthlyFeeCents: Long? = null,
    val monthlyDueDay: Int? = null,
)

sealed interface GroupWithFirstGameResult {
    /** [created] falso = o rascunho já tinha virado grupo: a resposta repete o que foi gravado na primeira vez. */
    data class Success(val groupId: UUID, val gameId: UUID, val created: Boolean) : GroupWithFirstGameResult
    data class Invalid(val errors: List<GroupValidationError>) : GroupWithFirstGameResult
    data object GroupLimitExceeded : GroupWithFirstGameResult
    /** O primeiro jogo cairia depois do fim do plano de uma conta que já existia (DEB-075). */
    data class AfterPlanEnd(val startsBefore: Instant) : GroupWithFirstGameResult
}

/**
 * Onboarding da web: grava o grupo, o primeiro jogo publicado e o dono confirmado (Vou) numa transação só, pelos mesmos
 * serviços que o app usa (criar grupo, marcar jogo, publicar, responder presença). Com repetição semanal,
 * o horário regular entra no grupo e a série adota o primeiro jogo depois do commit. O jogo único é avulso.
 *
 * Idempotente pelo [draftId] do rascunho, que vira a chave de criação do grupo: repetir a chamada (rede, toque duplo,
 * volta do Google) devolve o mesmo grupo e o mesmo jogo, sem gravar nada de novo.
 *
 * [createGroup] precisa vir sem a sincronização da série: ela abre a própria conexão e não enxerga o grupo antes do
 * commit; aqui ela roda no fim, em [scheduleSeries].
 */
@Suppress("LongParameterList")
class CreateGroupWithFirstGame(
    private val transactionRunner: TransactionRunner,
    private val groups: GroupCreationRepository,
    private val createGroup: CreateGroup,
    private val createGame: CreateGame,
    private val lifecycle: ChangeGameLifecycle,
    private val attendance: RespondAttendance,
    private val scheduleSeries: ScheduleSeriesSync,
    private val clock: Clock,
    private val onSeriesFailure: (UUID, Throwable) -> Unit = { _, _ -> },
) {
    /** Desfaz a transação inteira quando um passo recusa depois de outro já ter gravado. */
    private class Abort(val result: GroupWithFirstGameResult) : RuntimeException(null, null, false, false)

    fun execute(actor: UUID, draftId: UUID, input: GroupWithFirstGameInput, timeZone: String): GroupWithFirstGameResult {
        missingFields(input).takeIf { it.isNotEmpty() }?.let { return GroupWithFirstGameResult.Invalid(it) }
        val result = try {
            transactionRunner.inTransaction { createOrReplay(actor, draftId, input, timeZone) }
        } catch (abort: Abort) {
            return abort.result
        }
        // Fora da transação e por estado: repetir não duplica, e se falhar a rotina de hora em hora cria a série.
        if (input.repeatWeekly) {
            runCatching { scheduleSeries.sync(result.groupId) }.onFailure { onSeriesFailure(result.groupId, it) }
        }
        return result
    }

    private fun createOrReplay(
        actor: UUID,
        draftId: UUID,
        input: GroupWithFirstGameInput,
        timeZone: String,
    ): GroupWithFirstGameResult.Success {
        // A mesma trava do limite de grupos: duas chamadas do mesmo rascunho entram uma de cada vez.
        groups.lockOwnerForGroupLimit(actor)
        groups.findByCreationKey(actor, draftId)?.let {
            return GroupWithFirstGameResult.Success(it.id, firstGameId(it.id), created = false)
        }

        val group = when (val created = createGroup.execute(actor, draftId, input.toProfile(), timeZone)) {
            is CreateGroupResult.Success -> created.group
            is CreateGroupResult.Invalid -> throw Abort(GroupWithFirstGameResult.Invalid(created.errors.map(::groupField)))
            CreateGroupResult.GroupLimitExceeded -> throw Abort(GroupWithFirstGameResult.GroupLimitExceeded)
        }
        val gameId = firstGameId(group.id)
        val zone = ZoneId.of(group.timeZone)
        val time = requireNotNull(input.startTime)
        val weekday = requireNotNull(input.weekday)
        val (date, startsAt) = firstOccurrence(weekday, time, zone, clock.instant())

        val draft = gameStep(
            createGame.execute(
                actor, group.id, gameId,
                CreateGameInput(
                    localDate = date,
                    localTime = time,
                    zoneId = zone.id,
                    startsAt = startsAt,
                    durationMinutes = input.durationMinutes ?: DEFAULT_DURATION_MINUTES,
                ),
            ),
        )
        gameStep(lifecycle.execute(actor, group.id, gameId, draft.version, GameMutation.PUBLISH))
        // O dono entra como no "Colocar no jogo" do organizador, que confirma com vaga em qualquer configuração do grupo
        // (o "Vou" do próprio avulso depende da prioridade de mensalista, regra de 13/10).
        val going = attendance.execute(
            actor, group.id, gameId,
            memberId = actor,
            intent = AttendanceIntent.CONFIRM,
            source = AttendanceSource.ORGANIZER,
            reason = OWNER_ATTENDANCE_REASON,
        )
        when (going) {
            is AttendanceCommandResult.Success -> check(going.attendance.status == AttendanceStatus.CONFIRMED) {
                "owner was not confirmed in the first game: ${going.attendance.status}"
            }
            else -> error("owner could not confirm the first game: $going")
        }
        return GroupWithFirstGameResult.Success(group.id, gameId, created = true)
    }

    private fun gameStep(result: GameCommandResult) = when (result) {
        is GameCommandResult.Success -> result.game
        is GameCommandResult.Invalid -> throw Abort(GroupWithFirstGameResult.Invalid(result.errors.map { GroupValidationError("game.${it.field}", it.message) }))
        is GameCommandResult.AfterPlanEnd -> throw Abort(GroupWithFirstGameResult.AfterPlanEnd(result.startsBefore))
        // Grupo novo do próprio ator, sem outros jogos: qualquer outra recusa é defeito, e desfaz tudo.
        else -> error("first game step failed: $result")
    }

    private fun missingFields(input: GroupWithFirstGameInput) = buildList {
        if (input.weekday == null) add(GroupValidationError("game.weekday", "is required"))
        if (input.startTime == null) add(GroupValidationError("game.startTime", "is required"))
        if (input.venue == null) add(GroupValidationError("game.venue", "is required"))
    }

    private fun GroupWithFirstGameInput.toProfile() = GroupProfileDefaultsInput(
        name = name,
        modality = modality,
        composition = composition ?: GroupComposition.MIXED,
        playStyle = CourtPlayStyle.SIX_ZERO.takeIf { modality == GroupModality.COURT_VOLLEYBALL },
        defaultVenue = venue,
        regularSlots = if (repeatWeekly) {
            listOf(RegularSlotInput(weekday, startTime, durationMinutes ?: DEFAULT_DURATION_MINUTES))
        } else emptyList(),
        defaultCapacity = capacity ?: DEFAULT_CAPACITY,
        defaultConfirmationLeadMinutes = DEFAULT_CONFIRMATION_LEAD_MINUTES,
        monthlyFeeCents = monthlyFeeCents,
        monthlyDueDay = monthlyDueDay,
        defaultGameFeeCents = gameFeeCents,
        defaultNoGameFee = noGameFee ?: (gameFeeCents == null),
        // Decisão do PO (01/12): o grupo nasce sem mensalista, então sem a prioridade deles; o "Vou" do avulso confirma
        // direto com vaga. O grupo do app segue nascendo com ela ligada, e o organizador liga quando quiser.
        mensalistaPriority = false,
    )

    companion object {
        /** Os mesmos padrões do app ao criar grupo (`GroupSetupDefaults` no mobile). */
        const val DEFAULT_CAPACITY = 12
        const val DEFAULT_DURATION_MINUTES = 120
        const val DEFAULT_CONFIRMATION_LEAD_MINUTES = 360

        /** Motivo da presença do dono no histórico de respostas do jogo (o "Colocar no jogo" exige um). */
        const val OWNER_ATTENDANCE_REASON = "Organizador do grupo"

        /** O primeiro jogo tem id derivado do grupo: a repetição do rascunho acha o mesmo jogo sem coluna nova. */
        fun firstGameId(groupId: UUID): UUID = UUID.nameUUIDFromBytes("web-onboarding:first-game:$groupId".toByteArray())

        /**
         * O próximo [weekday] às [time] ainda no futuro, calculado como a série calcula ([WeeklyRecurrenceResolver]):
         * a adoção do jogo avulso pela série exige o mesmo instante de início.
         */
        fun firstOccurrence(weekday: DayOfWeek, time: LocalTime, zone: ZoneId, now: Instant): Pair<LocalDate, Instant> {
            val today = LocalDate.ofInstant(now, zone)
            return (0L..7L).asSequence()
                .map(today::plusDays)
                .filter { it.dayOfWeek == weekday }
                .map { it to WeeklyRecurrenceResolver.resolveInstant(it, time, zone) }
                .first { (_, startsAt) -> startsAt > now }
        }

        /** Os nomes que a web manda: o grupo em `group.*`, o horário e o resto do jogo em `game.*`. */
        internal fun groupField(error: GroupValidationError): GroupValidationError {
            val field = error.field
            val mapped = when {
                field.startsWith("regularSlots[") -> "game." + field.substringAfter("].")
                field.startsWith("defaultVenue") -> "game.venue" + field.removePrefix("defaultVenue")
                field == "defaultCapacity" -> "game.capacity"
                field == "defaultGameFeeCents" -> "game.gameFeeCents"
                field == "defaultNoGameFee" -> "game.noGameFee"
                field == "timeZone" -> field
                else -> "group.$field"
            }
            return error.copy(field = mapped)
        }
    }
}
