package br.com.saqz.groups.domain.game

import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.IanaTimeZone
import br.com.saqz.groups.domain.group.PromotionMode
import br.com.saqz.sharedkernel.moderation.ObjectionableText
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

enum class GameStatus { DRAFT, PUBLISHED, CANCELLED, COMPLETED }
enum class GameMutation { EDIT, PUBLISH, CANCEL, COMPLETE }

data class GameValidationError(val field: String, val message: String)

/**
 * Capacidade de um jogo. [MIN] vale ao criar ou salvar (futevôlei e vôlei de praia pedem 4);
 * jogo ou horário antigo com 2 ou 3 vagas segue vivo, só não passa por um novo salvamento. O banco
 * guarda [LEGACY_MIN] de propósito: um CHECK mais apertado barraria o UPDATE de qualquer linha antiga.
 */
object GameCapacity {
    const val MIN = 4
    const val MAX = 100
    const val LEGACY_MIN = 2
}

data class GameVenueInput(
    val venueId: UUID? = null,
    val name: String?,
    val address: String?,
    val court: String? = null,
)

data class GameDraftInput(
    val title: String?,
    val venue: GameVenueInput?,
    val localDate: LocalDate?,
    val localTime: LocalTime?,
    val zoneId: String?,
    val startsAt: Instant?,
    val durationMinutes: Int?,
    val capacity: Int?,
    val confirmationDeadline: Instant?,
    val gameFeeCents: Long? = null,
    val notes: String? = null,
    /** "Sem diária" (DEB-146): escolha explícita, só com [gameFeeCents] vazio. */
    val noGameFee: Boolean = false,
)

data class GameVenueSnapshot(
    val venueId: UUID?,
    val name: String,
    val address: String,
    val court: String?,
)

data class GameSnapshot(
    val title: String,
    val venue: GameVenueSnapshot,
    val localDate: LocalDate,
    val localTime: LocalTime,
    val zoneId: IanaTimeZone,
    val startsAt: Instant,
    val durationMinutes: Int,
    val capacity: Int,
    val confirmationDeadline: Instant,
    val gameFeeCents: Long?,
    val notes: String?,
    /** "Sem diária" (DEB-146). Vazio sem a marca é "não definido": só app antigo e grupo legado produzem. */
    val noGameFee: Boolean = false,
)

sealed interface GameDraftValidation {
    data class Valid(val snapshot: GameSnapshot) : GameDraftValidation
    data class Invalid(val errors: List<GameValidationError>) : GameDraftValidation
}

object GameDraftValidator {
    fun validate(input: GameDraftInput): GameDraftValidation {
        val errors = mutableListOf<GameValidationError>()
        val title = requiredText(input.title, "title", 2, 120, errors)
        if (title != null && ObjectionableText.contains(title)) errors += GameValidationError("title", "objectionable")
        val venue = validateVenue(input.venue, errors)
        val zone = input.zoneId?.let { runCatching { IanaTimeZone.from(it.trim()) }.getOrNull() }
        if (input.localDate == null) errors += required("localDate")
        if (input.localTime == null) errors += required("localTime")
        if (input.zoneId.isNullOrBlank()) errors += required("zoneId")
        else if (zone == null) errors += GameValidationError("zoneId", "must be a valid IANA timezone")
        if (input.startsAt == null) errors += required("startsAt")
        else if (input.localDate != null && input.localTime != null && zone != null) {
            val expected = java.time.ZonedDateTime.of(input.localDate, input.localTime, java.time.ZoneId.of(zone.value)).toInstant()
            if (expected.truncatedTo(java.time.temporal.ChronoUnit.SECONDS) != input.startsAt.truncatedTo(java.time.temporal.ChronoUnit.SECONDS)) {
                errors += GameValidationError("startsAt", "must match localDate and localTime in zoneId")
            }
        }
        range(input.durationMinutes, "durationMinutes", 15, 480, errors)
        range(input.capacity, "capacity", GameCapacity.MIN, GameCapacity.MAX, errors)
        if (input.confirmationDeadline == null) errors += required("confirmationDeadline")
        if (input.startsAt != null && input.confirmationDeadline != null && input.confirmationDeadline > input.startsAt) {
            errors += GameValidationError("confirmationDeadline", "must be at or before startsAt")
        }
        if (input.gameFeeCents != null && input.gameFeeCents !in 1..99_999_999) {
            errors += GameValidationError("gameFeeCents", "must be between 1 and 99999999 cents")
        }
        if (input.noGameFee && input.gameFeeCents != null) {
            errors += GameValidationError("noGameFee", "must be false when gameFeeCents is present")
        }
        val notes = optionalText(input.notes, "notes", 2, 500, errors)

        return if (errors.isNotEmpty()) GameDraftValidation.Invalid(errors) else GameDraftValidation.Valid(
            GameSnapshot(
                title = title!!,
                venue = venue!!,
                localDate = input.localDate!!,
                localTime = input.localTime!!,
                zoneId = zone!!,
                startsAt = input.startsAt!!,
                durationMinutes = input.durationMinutes!!,
                capacity = input.capacity!!,
                confirmationDeadline = input.confirmationDeadline!!,
                gameFeeCents = input.gameFeeCents,
                notes = notes,
                noGameFee = input.noGameFee,
            ),
        )
    }

    private fun validateVenue(input: GameVenueInput?, errors: MutableList<GameValidationError>): GameVenueSnapshot? {
        if (input == null) {
            errors += required("venue")
            return null
        }
        val name = requiredText(input.name, "venue.name", 2, 120, errors)
        val address = optionalText(input.address, "venue.address", 5, 300, errors).orEmpty()
        val court = optionalText(input.court, "venue.court", 1, 80, errors)
        return if (name != null) GameVenueSnapshot(input.venueId, name, address, court) else null
    }

    private fun requiredText(
        raw: String?,
        field: String,
        min: Int,
        max: Int,
        errors: MutableList<GameValidationError>,
    ): String? {
        val value = raw?.takeUnless(String::isBlank)?.trim()
        if (value == null) {
            errors += required(field)
            return null
        }
        text(value, field, min, max, errors)
        return value
    }

    private fun optionalText(
        raw: String?,
        field: String,
        min: Int,
        max: Int,
        errors: MutableList<GameValidationError>,
    ): String? {
        val value = raw?.takeUnless(String::isBlank)?.trim() ?: return null
        text(value, field, min, max, errors)
        return value
    }

    private fun text(value: String, field: String, min: Int, max: Int, errors: MutableList<GameValidationError>) {
        if (value.codePointCount(0, value.length) !in min..max) {
            errors += GameValidationError(field, "must be between $min and $max characters")
        }
        if (value.codePoints().anyMatch(Character::isISOControl)) {
            errors += GameValidationError(field, "must not contain control characters")
        }
    }

    private fun range(value: Int?, field: String, min: Int, max: Int, errors: MutableList<GameValidationError>) {
        if (value == null) errors += required(field)
        else if (value !in min..max) errors += GameValidationError(field, "must be between $min and $max")
    }

    private fun required(field: String) = GameValidationError(field, "is required")
}

/** Regras que dependem do relógio: o jogo novo ou publicado não nasce no passado. */
object GameTimingValidator {
    fun startsAtInFuture(startsAt: Instant, now: Instant): List<GameValidationError> =
        if (startsAt.isAfter(now)) emptyList() else listOf(GameValidationError("startsAt", "must be in the future"))

    fun deadlineNotInPast(deadline: Instant, now: Instant): List<GameValidationError> =
        if (deadline.isBefore(now)) listOf(GameValidationError("confirmationDeadline", "must not be in the past")) else emptyList()

    fun check(snapshot: GameSnapshot, now: Instant): List<GameValidationError> =
        startsAtInFuture(snapshot.startsAt, now) + deadlineNotInPast(snapshot.confirmationDeadline, now)
}

data class GroupGameDefaults(
    val title: String? = null,
    val venue: GameVenueSnapshot? = null,
    val durationMinutes: Int? = null,
    val capacity: Int? = null,
    val confirmationLeadMinutes: Int? = null,
    val gameFeeCents: Long? = null,
    val mensalistaPriority: Boolean = true,
    val promotionMode: PromotionMode = PromotionMode.FIFO,
    val noGameFee: Boolean = false,
    val advancePaymentRequired: Boolean = false,
)

sealed interface NullableGameFeeOverride {
    data object UseDefault : NullableGameFeeOverride
    data class Value(val cents: Long?) : NullableGameFeeOverride
    /** "Sem diária" explícito (DEB-146). */
    data object NoFee : NullableGameFeeOverride

    companion object {
        /**
         * O pedido sem valor e sem marca (app antigo) leva o padrão do grupo; `useDefaultGameFee` deixou de
         * importar (DEB-146). Os dois juntos chegam ao validador, que recusa em `noGameFee`.
         */
        fun of(gameFeeCents: Long?, noGameFee: Boolean?): NullableGameFeeOverride = when {
            gameFeeCents != null -> Value(gameFeeCents)
            noGameFee == true -> NoFee
            else -> UseDefault
        }
    }
}

data class CreateGameInput(
    val title: String? = null,
    val venue: GameVenueInput? = null,
    val localDate: LocalDate?,
    val localTime: LocalTime?,
    val zoneId: String?,
    val startsAt: Instant?,
    val durationMinutes: Int? = null,
    val capacity: Int? = null,
    val confirmationDeadline: Instant? = null,
    val gameFee: NullableGameFeeOverride = NullableGameFeeOverride.UseDefault,
    val notes: String? = null,
)

object GameDefaultSnapshotFactory {
    fun copy(defaults: GroupGameDefaults, input: CreateGameInput): GameDraftInput {
        val startsAt = input.startsAt
        return GameDraftInput(
            title = input.title ?: defaults.title,
            venue = input.venue ?: defaults.venue?.let { GameVenueInput(it.venueId, it.name, it.address, it.court) },
            localDate = input.localDate,
            localTime = input.localTime,
            zoneId = input.zoneId,
            startsAt = startsAt,
            durationMinutes = input.durationMinutes ?: defaults.durationMinutes,
            // O padrão do grupo pode ser antigo (2 ou 3): o jogo novo nasce com o mínimo de hoje.
            capacity = input.capacity ?: defaults.capacity?.coerceAtLeast(GameCapacity.MIN),
            confirmationDeadline = input.confirmationDeadline ?: startsAt?.let { start ->
                defaults.confirmationLeadMinutes?.let { start.minusSeconds(it.toLong() * 60) }
            },
            gameFeeCents = when (val fee = input.gameFee) {
                NullableGameFeeOverride.UseDefault -> defaults.gameFeeCents
                is NullableGameFeeOverride.Value -> fee.cents
                NullableGameFeeOverride.NoFee -> null
            },
            notes = input.notes,
            noGameFee = when (input.gameFee) {
                NullableGameFeeOverride.UseDefault -> defaults.noGameFee && defaults.gameFeeCents == null
                is NullableGameFeeOverride.Value -> false
                NullableGameFeeOverride.NoFee -> true
            },
        )
    }
}

data class Game(
    val id: UUID,
    val groupId: UUID,
    val snapshot: GameSnapshot,
    val status: GameStatus = GameStatus.DRAFT,
    val version: Long = 1,
    val detachedFromSeries: Boolean = false,
    val financeReviewRequired: Boolean = false,
    /** Linhagem da série semanal que gerou o jogo; nulo no jogo avulso. */
    val seriesId: UUID? = null,
    /** Opção do grupo na hora da leitura (DEB-150, PROM-010); não é gravada no jogo. */
    val advancePaymentRequired: Boolean = false,
    /**
     * Já saiu publicado alguma vez (`games.published_at`, que nunca volta a nulo). Rascunho assim é jogo guardado pelo
     * congelamento do grupo ([br.com.saqz.groups.application.game.HoldGamesWhileFrozen]): só a rotina leva um jogo
     * publicado de volta a rascunho. Só leitura: não é gravado pelo repositório.
     */
    val wasPublished: Boolean = false,
)

object GameLifecyclePolicy {
    fun canMutate(status: GameStatus, mutation: GameMutation): Boolean = when (mutation) {
        GameMutation.EDIT -> status == GameStatus.DRAFT || status == GameStatus.PUBLISHED
        GameMutation.PUBLISH -> status == GameStatus.DRAFT
        GameMutation.CANCEL -> status == GameStatus.DRAFT || status == GameStatus.PUBLISHED
        GameMutation.COMPLETE -> status == GameStatus.PUBLISHED
    }

    fun target(mutation: GameMutation): GameStatus? = when (mutation) {
        GameMutation.EDIT -> null
        GameMutation.PUBLISH -> GameStatus.PUBLISHED
        GameMutation.CANCEL -> GameStatus.CANCELLED
        GameMutation.COMPLETE -> GameStatus.COMPLETED
    }

    fun visibleTo(status: GameStatus, role: GroupRole?): Boolean = when {
        role == null -> false
        status == GameStatus.DRAFT -> role == GroupRole.OWNER || role == GroupRole.ADMIN
        else -> true
    }

    /**
     * A série nasce mês a mês em rascunho e a rotina libera (publica) só o próximo jogo de cada
     * horário. Até lá a ocorrência não existe para o app, nem para o gestor: ele só cancela o que
     * já foi liberado. O rascunho avulso continua sendo do gestor, e o jogo da série guardado pelo
     * congelamento também: ele já foi liberado e o gestor o vê como rascunho até voltar publicado.
     */
    fun visibleTo(game: Game, role: GroupRole?): Boolean =
        visibleTo(game.status, role) && !isUnreleasedOccurrence(game)

    fun isUnreleasedOccurrence(game: Game): Boolean =
        game.status == GameStatus.DRAFT && game.seriesId != null && !game.wasPublished
}
