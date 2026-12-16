package br.com.saqz.groups.adapter.input.http

import br.com.saqz.groups.application.teams.CardRatingsUpdate
import br.com.saqz.groups.application.teams.DrawView
import br.com.saqz.groups.application.teams.OutlierDirection
import br.com.saqz.groups.application.teams.PlayerRef
import br.com.saqz.groups.application.teams.SkillCard
import br.com.saqz.groups.application.teams.TeamCards
import br.com.saqz.groups.application.teams.TeamCardsResult
import br.com.saqz.groups.application.teams.TeamDrawResult
import br.com.saqz.groups.application.teams.TeamDraws
import br.com.saqz.groups.application.teams.TeamFeedback
import br.com.saqz.groups.application.teams.TeamFeedbackAnswer
import br.com.saqz.groups.application.teams.TeamFeedbackResult
import br.com.saqz.groups.application.teams.TeamMember
import br.com.saqz.groups.application.teams.TeamsView
import br.com.saqz.groups.application.photo.MemberPhotoDirectory
import br.com.saqz.groups.application.photo.NoMemberPhotos
import br.com.saqz.groups.application.photo.tagsOf
import br.com.saqz.groups.domain.teams.PlayerGender
import br.com.saqz.groups.domain.teams.SkillRatings
import br.com.saqz.sharedkernel.RequestIdentity
import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

data class SkillsBody @JsonCreator constructor(
    @JsonProperty("attack") val attack: Int?,
    @JsonProperty("defense") val defense: Int?,
    @JsonProperty("block") val block: Int?,
    @JsonProperty("setting") val setting: Int?,
    @JsonProperty("pass") val pass: Int?,
    @JsonProperty("serve") val serve: Int?,
)

data class MemberCardRequest @JsonCreator constructor(
    /** Notas novas; ausente mantém as atuais. */
    @JsonProperty("skills") val skills: SkillsBody? = null,
    /** "Deixar sem ficha": apaga as notas. */
    @JsonProperty("clear") val clear: Boolean? = null,
    /** FEMALE ou MALE; ausente mantém. */
    @JsonProperty("gender") val gender: String? = null,
)

data class GuestCardRequest @JsonCreator constructor(
    @JsonProperty("name") val name: String?,
    /** Notas do convidado; ausente = "Não conheço" (entra pela média do grupo, grava só o gênero). */
    @JsonProperty("skills") val skills: SkillsBody? = null,
    @JsonProperty("gender") val gender: String? = null,
)

data class PlayerRefBody @JsonCreator constructor(
    @JsonProperty("memberId") val memberId: UUID?,
    @JsonProperty("guestSeq") val guestSeq: Int?,
)

data class DrawRequest @JsonCreator constructor(
    @JsonProperty("requestId") val requestId: UUID?,
    @JsonProperty("teamCount") val teamCount: Int?,
    /** Quem está aqui; ausente = todos os confirmados. */
    @JsonProperty("participants") val participants: List<PlayerRefBody>? = null,
)

data class SwapRequest @JsonCreator constructor(
    @JsonProperty("a") val a: PlayerRefBody?,
    @JsonProperty("b") val b: PlayerRefBody?,
)

data class MoveRequest @JsonCreator constructor(
    @JsonProperty("player") val player: PlayerRefBody?,
    @JsonProperty("team") val team: Int?,
)

data class LateRequest @JsonCreator constructor(@JsonProperty("player") val player: PlayerRefBody?)

data class OutlierBody @JsonCreator constructor(
    @JsonProperty("memberId") val memberId: UUID?,
    @JsonProperty("guestSeq") val guestSeq: Int?,
    @JsonProperty("direction") val direction: String?,
)

data class FeedbackRequest @JsonCreator constructor(
    @JsonProperty("requestId") val requestId: UUID?,
    @JsonProperty("balanced") val balanced: Boolean?,
    @JsonProperty("strongerTeam") val strongerTeam: Int? = null,
    @JsonProperty("weakerTeam") val weakerTeam: Int? = null,
    @JsonProperty("outliers") val outliers: List<OutlierBody>? = null,
)

data class SkillsResponse(val attack: Int, val defense: Int, val block: Int, val setting: Int, val pass: Int, val serve: Int)

data class TeamCardMemberResponse(
    val userId: UUID,
    val displayName: String,
    val gender: String?,
    val level: String?,
    val position: String?,
    /** Nulo = sem ficha. */
    val skills: SkillsResponse?,
    /** Ajuste do app depois dos jogos, de -1 a 1 (some ao editar as notas). */
    val adjustment: Double,
    val ratedAt: Instant?,
    val ratedByName: String?,
    val photoTag: String? = null,
)

data class TeamCardsResponse(
    val composition: String?,
    val average: List<Double>,
    val members: List<TeamCardMemberResponse>,
)

data class GuestCardResponse(
    val name: String,
    val gender: String?,
    val skills: SkillsResponse?,
    val adjustment: Double,
)

data class TeamPlayerResponse(
    val memberId: UUID,
    val guestSeq: Int,
    val displayName: String,
    val hostName: String?,
    val gender: String? = null,
    val position: String? = null,
    val rated: Boolean? = null,
    val strength: Double? = null,
    val late: Boolean = false,
    val setter: Boolean = false,
)

data class TeamResponse(val number: Int, val strength: Double?, val players: List<TeamPlayerResponse>)

data class DrawResponse(
    val id: UUID,
    val status: String,
    val version: Long,
    val teamCount: Int,
    val createdAt: Instant,
    val publishedAt: Instant?,
    val candidates: Int?,
    val teams: List<TeamResponse>,
)

data class SetupParticipantResponse(
    val memberId: UUID,
    val guestSeq: Int,
    val displayName: String,
    val hostName: String?,
    val gender: String?,
    val position: String?,
    val level: String?,
    val rated: Boolean,
    val inDraw: Boolean,
)

data class TeamSetupResponse(
    val fiveOne: Boolean,
    val mixed: Boolean,
    val suggestedTeams: Int,
    val open: Boolean,
    val participants: List<SetupParticipantResponse>,
)

data class TeamsResponse(
    val canManage: Boolean,
    val draw: DrawResponse?,
    val groupSeesPublished: Boolean,
    val setup: TeamSetupResponse?,
    val lateTeam: Int?,
    val feedbackPending: Boolean = false,
)

data class FeedbackPlayerResponse(val memberId: UUID, val guestSeq: Int, val displayName: String, val hostName: String?, val rated: Boolean)

data class FeedbackTeamResponse(val number: Int, val players: List<FeedbackPlayerResponse>)

data class FeedbackAnswerResponse(
    val balanced: Boolean,
    val strongerTeam: Int?,
    val weakerTeam: Int?,
    val answeredAt: Instant,
    val adjustedCount: Int,
)

data class FeedbackFormResponse(
    val gameId: UUID,
    val startsAt: Instant,
    val zoneId: String,
    val deadline: Instant,
    val teams: List<FeedbackTeamResponse>,
    val answer: FeedbackAnswerResponse?,
)

data class FeedbackOutcomeResponse(val adjustedCount: Int, val outlierCount: Int)

/** Sorteio de times (SORT-001 a SORT-005): fichas, sorteio, mudanças à mão, divulgação e pós-jogo. */
@RestController
class TeamsController(
    private val actors: VerifiedGroupActorResolver,
    private val cards: TeamCards,
    private val draws: TeamDraws,
    private val feedback: TeamFeedback,
    private val photos: MemberPhotoDirectory = NoMemberPhotos,
) {
    @GetMapping("/api/groups/{groupId}/teams/cards")
    fun listCards(@AuthenticationPrincipal identity: RequestIdentity, @PathVariable groupId: String): TeamCardsResponse {
        val actor = actors.resolve(identity)
        val group = groupId(groupId)
        return when (val result = cards.list(actor, group)) {
            is TeamCardsResult.Success -> {
                val tags = photos.tagsOf(actor, group, result.value.members.map { it.userId })
                TeamCardsResponse(
                    result.value.composition?.name,
                    result.value.average.map { Math.round(it * 100) / 100.0 },
                    result.value.members.map { it.response(tags[it.userId]) },
                )
            }
            else -> cardsFailure(result)
        }
    }

    @PutMapping("/api/groups/{groupId}/teams/cards/members/{userId}")
    fun saveMember(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable userId: String,
        @RequestBody request: MemberCardRequest,
    ): TeamCardMemberResponse {
        val update = when {
            request.clear == true -> CardRatingsUpdate.Clear
            request.skills != null -> CardRatingsUpdate.Rate(ratings(request.skills))
            else -> CardRatingsUpdate.Keep
        }
        val actor = actors.resolve(identity)
        val group = groupId(groupId)
        return when (val result = cards.saveMember(actor, group, groupId(userId), update, gender(request.gender))) {
            is TeamCardsResult.Success -> result.value.response(photos.tagsOf(actor, group, listOf(result.value.userId))[result.value.userId])
            else -> cardsFailure(result)
        }
    }

    @PutMapping("/api/groups/{groupId}/teams/cards/guests")
    fun saveGuest(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @RequestBody request: GuestCardRequest,
    ): GuestCardResponse {
        val name = request.name ?: invalid("name")
        val update = request.skills?.let { CardRatingsUpdate.Rate(ratings(it)) } ?: CardRatingsUpdate.Keep
        return when (val result = cards.saveGuest(actors.resolve(identity), groupId(groupId), name, update, gender(request.gender))) {
            is TeamCardsResult.Success -> result.value.guestResponse()
            else -> cardsFailure(result)
        }
    }

    @GetMapping("/api/groups/{groupId}/games/{gameId}/teams")
    fun teams(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
    ): ResponseEntity<TeamsResponse> = respond(draws.view(actors.resolve(identity), gameRef(groupId), gameRef(gameId)))

    @PostMapping("/api/groups/{groupId}/games/{gameId}/teams/draw")
    fun draw(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
        @RequestBody request: DrawRequest,
    ): ResponseEntity<TeamsResponse> {
        val requestId = request.requestId ?: invalid("requestId")
        val teamCount = request.teamCount ?: invalid("teamCount")
        val participants = request.participants?.map { ref(it, "participants") }
        return respond(
            draws.draw(actors.resolve(identity), gameRef(groupId), gameRef(gameId), requestId, teamCount, participants),
            HttpStatus.CREATED,
        )
    }

    @PostMapping("/api/groups/{groupId}/games/{gameId}/teams/swap")
    fun swap(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
        @RequestHeader("If-Match", required = false) ifMatch: String?,
        @RequestBody request: SwapRequest,
    ): ResponseEntity<TeamsResponse> = respond(
        draws.swap(actors.resolve(identity), gameRef(groupId), gameRef(gameId), version(ifMatch), ref(request.a, "a"), ref(request.b, "b")),
    )

    @PostMapping("/api/groups/{groupId}/games/{gameId}/teams/move")
    fun move(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
        @RequestHeader("If-Match", required = false) ifMatch: String?,
        @RequestBody request: MoveRequest,
    ): ResponseEntity<TeamsResponse> = respond(
        draws.move(
            actors.resolve(identity), gameRef(groupId), gameRef(gameId), version(ifMatch), ref(request.player, "player"),
            request.team ?: invalid("team"),
        ),
    )

    @PostMapping("/api/groups/{groupId}/games/{gameId}/teams/players")
    fun addLate(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
        @RequestHeader("If-Match", required = false) ifMatch: String?,
        @RequestBody request: LateRequest,
    ): ResponseEntity<TeamsResponse> = respond(
        draws.addLate(actors.resolve(identity), gameRef(groupId), gameRef(gameId), version(ifMatch), ref(request.player, "player")),
    )

    @DeleteMapping("/api/groups/{groupId}/games/{gameId}/teams/players/{memberId}/{guestSeq}")
    fun remove(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
        @PathVariable memberId: String,
        @PathVariable guestSeq: Int,
        @RequestHeader("If-Match", required = false) ifMatch: String?,
    ): ResponseEntity<TeamsResponse> = respond(
        draws.remove(
            actors.resolve(identity), gameRef(groupId), gameRef(gameId), version(ifMatch),
            PlayerRef(gameRef(memberId), guestSeq.takeIf { it >= 0 } ?: invalid("guestSeq")),
        ),
    )

    @PostMapping("/api/groups/{groupId}/games/{gameId}/teams/publish")
    fun publish(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
        @RequestHeader("If-Match", required = false) ifMatch: String?,
    ): ResponseEntity<TeamsResponse> =
        respond(draws.publish(actors.resolve(identity), gameRef(groupId), gameRef(gameId), version(ifMatch)))

    @GetMapping("/api/groups/{groupId}/games/{gameId}/teams/feedback")
    fun feedbackForm(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
    ): FeedbackFormResponse = when (val result = feedback.form(actors.resolve(identity), gameRef(groupId), gameRef(gameId))) {
        is TeamFeedbackResult.Success -> result.value.let { form ->
            FeedbackFormResponse(
                form.gameId, form.startsAt, form.zoneId, form.deadline,
                form.teams.map { team ->
                    FeedbackTeamResponse(team.number, team.players.map { FeedbackPlayerResponse(it.ref.memberId, it.ref.guestSeq, it.displayName, it.hostName, it.rated) })
                },
                form.answer?.let { FeedbackAnswerResponse(it.answer.balanced, it.answer.strongerTeam, it.answer.weakerTeam, it.answeredAt, it.adjustedCount) },
            )
        }
        else -> feedbackFailure(result)
    }

    @PostMapping("/api/groups/{groupId}/games/{gameId}/teams/feedback")
    fun sendFeedback(
        @AuthenticationPrincipal identity: RequestIdentity,
        @PathVariable groupId: String,
        @PathVariable gameId: String,
        @RequestBody request: FeedbackRequest,
    ): FeedbackOutcomeResponse {
        val requestId = request.requestId ?: invalid("requestId")
        val outliers = request.outliers.orEmpty().associate { body ->
            PlayerRef(body.memberId ?: invalid("outliers"), body.guestSeq?.takeIf { it >= 0 } ?: invalid("outliers")) to
                (body.direction?.let { runCatching { OutlierDirection.valueOf(it) }.getOrNull() } ?: invalid("outliers"))
        }
        val answer = TeamFeedbackAnswer(request.balanced ?: invalid("balanced"), request.strongerTeam, request.weakerTeam, outliers)
        return when (val result = feedback.submit(actors.resolve(identity), gameRef(groupId), gameRef(gameId), requestId, answer)) {
            is TeamFeedbackResult.Success -> FeedbackOutcomeResponse(result.value.adjustedCount, result.value.outlierCount)
            else -> feedbackFailure(result)
        }
    }

    private fun respond(result: TeamDrawResult, status: HttpStatus = HttpStatus.OK): ResponseEntity<TeamsResponse> = when (result) {
        is TeamDrawResult.Success -> {
            val body = result.view.response()
            val builder = ResponseEntity.status(status)
            (if (body.canManage && body.draw != null) builder.eTag(body.draw.version.toString()) else builder).body(body)
        }
        TeamDrawResult.Hidden -> throw GameNotFoundException()
        TeamDrawResult.Forbidden -> throw AccessForbiddenException()
        TeamDrawResult.Closed -> throw AttendanceFrozenException()
        TeamDrawResult.Conflict -> throw VersionConflictException()
        is TeamDrawResult.Invalid -> invalid(result.field)
    }

    private fun cardsFailure(result: TeamCardsResult<*>): Nothing = when (result) {
        TeamCardsResult.Hidden -> throw GroupNotFoundException()
        TeamCardsResult.Forbidden -> throw AccessForbiddenException()
        is TeamCardsResult.Invalid -> invalid(result.field)
        is TeamCardsResult.Success -> error("sucesso não é falha")
    }

    private fun feedbackFailure(result: TeamFeedbackResult<*>): Nothing = when (result) {
        TeamFeedbackResult.Hidden -> throw GameNotFoundException()
        TeamFeedbackResult.Forbidden -> throw AccessForbiddenException()
        TeamFeedbackResult.Closed -> throw AttendanceFrozenException()
        is TeamFeedbackResult.Invalid -> invalid(result.field)
        is TeamFeedbackResult.Success -> error("sucesso não é falha")
    }

    private fun ratings(body: SkillsBody): SkillRatings {
        val values = listOf(body.attack, body.defense, body.block, body.setting, body.pass, body.serve)
        if (values.any { it == null }) invalid("skills")
        val numbers = values.map { it!! }
        if (!SkillRatings.isValid(numbers)) invalid("skills")
        return SkillRatings.of(numbers)
    }

    private fun gender(value: String?): PlayerGender? =
        value?.let { runCatching { PlayerGender.valueOf(it) }.getOrNull() ?: invalid("gender") }

    private fun ref(body: PlayerRefBody?, field: String): PlayerRef {
        val memberId = body?.memberId ?: invalid(field)
        val guestSeq = body.guestSeq?.takeIf { it >= 0 } ?: invalid(field)
        return PlayerRef(memberId, guestSeq)
    }

    private fun groupId(value: String): UUID = runCatching { UUID.fromString(value) }.getOrElse { throw GroupNotFoundException() }
    private fun gameRef(value: String): UUID = runCatching { UUID.fromString(value) }.getOrElse { throw GameNotFoundException() }
    private fun version(value: String?): Long {
        if (value == null) throw PreconditionRequiredException()
        return Regex("(?:W/)?\"?([1-9][0-9]*)\"?").matchEntire(value.trim())?.groupValues?.get(1)?.toLong() ?: invalid("ifMatch")
    }
    private fun invalid(field: String): Nothing = throw InvalidGroupRequestException(mapOf(field to listOf("is required or invalid")))
}

private fun SkillRatings.response() = SkillsResponse(attack, defense, block, setting, pass, serve)

private fun TeamMember.response(photoTag: String? = null) = TeamCardMemberResponse(
    userId, displayName, gender?.name, level?.name, position?.name, card?.ratings?.response(), card?.adjustment ?: 0.0,
    card?.ratedAt, card?.ratedByName, photoTag,
)

private fun SkillCard.guestResponse() = GuestCardResponse(guestName.orEmpty(), guestGender?.name, ratings?.response(), adjustment)

private fun DrawView.response() = DrawResponse(
    id, if (published) "PUBLISHED" else "DRAFT", version, teamCount, createdAt, publishedAt, candidates,
    teams.map { team ->
        TeamResponse(
            team.number, team.strength,
            team.players.map {
                TeamPlayerResponse(
                    it.ref.memberId, it.ref.guestSeq, it.displayName, it.hostName, it.gender?.name, it.position?.name, it.rated,
                    it.strength, it.late, it.setter,
                )
            },
        )
    },
)

private fun TeamsView.response() = TeamsResponse(
    canManage = canManage,
    draw = draw?.response(),
    groupSeesPublished = groupSeesPublished,
    setup = setup?.let { setup ->
        TeamSetupResponse(
            setup.fiveOne, setup.mixed, setup.suggestedTeams, setup.open,
            setup.participants.map {
                SetupParticipantResponse(
                    it.ref.memberId, it.ref.guestSeq, it.displayName, it.hostName, it.gender?.name, it.position?.name, it.level?.name,
                    it.rated, it.inDraw,
                )
            },
        )
    },
    lateTeam = lateTeam,
    feedbackPending = feedbackPending,
)
