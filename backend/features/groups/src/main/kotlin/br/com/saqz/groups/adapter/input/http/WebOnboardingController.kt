package br.com.saqz.groups.adapter.input.http

import br.com.saqz.groups.application.game.GameReadResult
import br.com.saqz.groups.application.game.GetGame
import br.com.saqz.groups.application.onboarding.CreateGroupWithFirstGame
import br.com.saqz.groups.application.onboarding.GroupWithFirstGameInput
import br.com.saqz.groups.application.onboarding.GroupWithFirstGameResult
import br.com.saqz.groups.application.read.GetGroup
import br.com.saqz.groups.application.read.GetGroupResult
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.group.GroupModality
import br.com.saqz.groups.domain.group.GroupVenueInput
import br.com.saqz.sharedkernel.RequestIdentity
import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.UUID

data class WebOnboardingRequest @JsonCreator constructor(
    /** Identificador do rascunho que a web gerou no navegador: repetir com o mesmo devolve o mesmo grupo e jogo. */
    @JsonProperty("draftId") val draftId: String?,
    @JsonProperty("timeZone") val timeZone: String?,
    @JsonProperty("group") val group: WebOnboardingGroupRequest?,
    @JsonProperty("game") val game: WebOnboardingGameRequest?,
)

data class WebOnboardingGroupRequest @JsonCreator constructor(
    @JsonProperty("name") val name: String?,
    /** Quadra, praia ou futevôlei. */
    @JsonProperty("modality") val modality: GroupModality?,
    /** A web não pergunta: ausente = MIXED, o padrão do app. */
    @JsonProperty("composition") val composition: GroupComposition? = null,
    @JsonProperty("monthlyFeeCents") val monthlyFeeCents: Long? = null,
    @JsonProperty("monthlyDueDay") val monthlyDueDay: Int? = null,
)

data class WebOnboardingGameRequest @JsonCreator constructor(
    /** O primeiro jogo é a próxima ocorrência futura desse dia e horário, no fuso do grupo. */
    @JsonProperty("weekday") val weekday: DayOfWeek?,
    @JsonProperty("startTime") val startTime: LocalTime?,
    /** Clientes anteriores sempre criavam um horário regular. */
    @JsonProperty("repeatWeekly") val repeatWeekly: Boolean? = null,
    @JsonProperty("durationMinutes") val durationMinutes: Int? = null,
    @JsonProperty("venue") val venue: CreateGroupVenueRequest?,
    @JsonProperty("capacity") val capacity: Int? = null,
    /** Valor da diária; com ele, `noGameFee` fica falso ou ausente. Sem os dois, o jogo nasce "Sem diária". */
    @JsonProperty("gameFeeCents") val gameFeeCents: Long? = null,
    @JsonProperty("noGameFee") val noGameFee: Boolean? = null,
)

/** As mesmas formas de `POST /api/groups` e de `GET /api/groups/{groupId}/games/{gameId}`. */
data class WebOnboardingResponse(
    val group: GroupReadResponse,
    val game: GameResponse,
)

/**
 * Onboarding da web: logo depois do login, o grupo e o primeiro jogo montados no navegador vão numa chamada só.
 * 201 quando grava; 200 quando o rascunho já tinha virado grupo (a repetição devolve o mesmo grupo e jogo).
 */
@RestController
class WebOnboardingController(
    private val actorResolver: VerifiedGroupActorResolver,
    private val createGroupWithFirstGame: CreateGroupWithFirstGame,
    private val getGroup: GetGroup,
    private val getGame: GetGame,
) {
    @PostMapping("/api/onboarding/group-and-game")
    fun create(
        @AuthenticationPrincipal identity: RequestIdentity,
        @RequestBody request: WebOnboardingRequest,
    ): ResponseEntity<WebOnboardingResponse> {
        val actor = actorResolver.resolve(identity)
        val draftId = request.draftId?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: invalid("draftId", "must be a UUID")
        val timeZone = request.timeZone ?: invalid("timeZone", "is required")
        val group = request.group ?: invalid("group", "is required")
        val game = request.game ?: invalid("game", "is required")
        val input = GroupWithFirstGameInput(
            name = group.name,
            modality = group.modality,
            composition = group.composition,
            monthlyFeeCents = group.monthlyFeeCents,
            monthlyDueDay = group.monthlyDueDay,
            weekday = game.weekday,
            repeatWeekly = game.repeatWeekly ?: true,
            startTime = game.startTime,
            durationMinutes = game.durationMinutes,
            venue = game.venue?.let { GroupVenueInput(it.name, it.address, it.court) },
            capacity = game.capacity,
            gameFeeCents = game.gameFeeCents,
            noGameFee = game.noGameFee,
        )
        return when (val result = createGroupWithFirstGame.execute(actor, draftId, input, timeZone)) {
            is GroupWithFirstGameResult.Success -> ResponseEntity
                .status(if (result.created) HttpStatus.CREATED else HttpStatus.OK)
                .body(WebOnboardingResponse(readGroup(actor, result.groupId), readGame(actor, result.groupId, result.gameId)))
            is GroupWithFirstGameResult.Invalid -> throw InvalidGroupRequestException(
                result.errors.groupBy({ it.field }, { it.message }),
            )
            GroupWithFirstGameResult.GroupLimitExceeded -> throw GroupLimitExceededException()
            is GroupWithFirstGameResult.AfterPlanEnd -> throw GameAfterPlanEndException(result.startsBefore)
        }
    }

    private fun readGroup(actor: UUID, groupId: UUID): GroupReadResponse = when (val result = getGroup.execute(actor, groupId)) {
        is GetGroupResult.Success -> result.group.toResponse()
        // Só some se o dono apagou o grupo entre a primeira chamada e a repetição.
        GetGroupResult.GroupNotFound, GetGroupResult.AccessForbidden -> throw GroupNotFoundException()
    }

    private fun readGame(actor: UUID, groupId: UUID, gameId: UUID): GameResponse = when (val result = getGame.execute(actor, groupId, gameId)) {
        is GameReadResult.Success -> result.game.toResponse()
        GameReadResult.GameNotFound -> throw GameNotFoundException()
    }

    private fun invalid(field: String, message: String): Nothing =
        throw InvalidGroupRequestException(mapOf(field to listOf(message)))
}
