package br.com.saqz.groups.data.teams

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.athlete.AthleteLevel
import br.com.saqz.groups.domain.athlete.AthletePosition
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.teams.DrawParticipant
import br.com.saqz.groups.domain.teams.FeedbackPlayer
import br.com.saqz.groups.domain.teams.FeedbackTeam
import br.com.saqz.groups.domain.teams.GameTeams
import br.com.saqz.groups.domain.teams.GuestCard
import br.com.saqz.groups.domain.teams.OutlierDirection
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.domain.teams.Team
import br.com.saqz.groups.domain.teams.TeamCardMember
import br.com.saqz.groups.domain.teams.TeamCards
import br.com.saqz.groups.domain.teams.TeamDraw
import br.com.saqz.groups.domain.teams.TeamFeedbackAnswer
import br.com.saqz.groups.domain.teams.TeamFeedbackForm
import br.com.saqz.groups.domain.teams.TeamFeedbackOutcome
import br.com.saqz.groups.domain.teams.TeamPlayer
import br.com.saqz.groups.domain.teams.TeamSetup
import br.com.saqz.groups.domain.teams.TeamSkills
import br.com.saqz.groups.domain.teams.TeamsError
import br.com.saqz.groups.domain.teams.TeamCardsGateway
import br.com.saqz.groups.domain.teams.TeamsGateway
import br.com.saqz.network.AuthenticatedNetworkClient
import br.com.saqz.network.NetworkError
import br.com.saqz.network.NetworkRequest
import br.com.saqz.network.NetworkResult
import br.com.saqz.network.RetrySafety
import br.com.saqz.network.retryTransport
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class SkillsTransport(val attack: Int, val defense: Int, val block: Int, val setting: Int, val pass: Int, val serve: Int)

@Serializable
internal data class TeamCardMemberTransport(
    val userId: String,
    val displayName: String,
    val gender: String? = null,
    val level: String? = null,
    val position: String? = null,
    val skills: SkillsTransport? = null,
    val adjustment: Double = 0.0,
    val ratedAt: String? = null,
    val ratedByName: String? = null,
    val photoTag: String? = null,
)

@Serializable
internal data class TeamCardsTransport(
    val composition: String? = null,
    val members: List<TeamCardMemberTransport> = emptyList(),
)

@Serializable
internal data class GuestCardTransport(
    val name: String,
    val gender: String? = null,
    val skills: SkillsTransport? = null,
    val adjustment: Double = 0.0,
)

@Serializable
internal data class TeamPlayerTransport(
    val memberId: String,
    val guestSeq: Int,
    val displayName: String,
    val hostName: String? = null,
    val gender: String? = null,
    val position: String? = null,
    val rated: Boolean? = null,
    val strength: Double? = null,
    val late: Boolean = false,
    val setter: Boolean = false,
)

@Serializable
internal data class TeamTransport(val number: Int, val strength: Double? = null, val players: List<TeamPlayerTransport> = emptyList())

@Serializable
internal data class DrawTransport(
    val id: String,
    val status: String,
    val version: Long,
    val teamCount: Int,
    val createdAt: String,
    val publishedAt: String? = null,
    val candidates: Int? = null,
    val teams: List<TeamTransport> = emptyList(),
)

@Serializable
internal data class SetupParticipantTransport(
    val memberId: String,
    val guestSeq: Int,
    val displayName: String,
    val hostName: String? = null,
    val gender: String? = null,
    val position: String? = null,
    val level: String? = null,
    val rated: Boolean = false,
    val inDraw: Boolean = false,
)

@Serializable
internal data class SetupTransport(
    val fiveOne: Boolean = false,
    val mixed: Boolean = false,
    val suggestedTeams: Int = 2,
    val open: Boolean = false,
    val participants: List<SetupParticipantTransport> = emptyList(),
)

@Serializable
internal data class TeamsTransport(
    val canManage: Boolean = false,
    val draw: DrawTransport? = null,
    val groupSeesPublished: Boolean = false,
    val setup: SetupTransport? = null,
    val lateTeam: Int? = null,
    val feedbackPending: Boolean = false,
)

@Serializable
internal data class PlayerRefTransport(val memberId: String, val guestSeq: Int)

@Serializable
private data class MemberCardRequest(val skills: SkillsTransport? = null, val clear: Boolean? = null, val gender: String? = null)

@Serializable
private data class GuestCardRequest(val name: String, val skills: SkillsTransport? = null, val gender: String? = null)

@Serializable
private data class DrawRequest(val requestId: String, val teamCount: Int, val participants: List<PlayerRefTransport>? = null)

@Serializable
private data class SwapRequest(val a: PlayerRefTransport, val b: PlayerRefTransport)

@Serializable
private data class MoveRequest(val player: PlayerRefTransport, val team: Int)

@Serializable
private data class LateRequest(val player: PlayerRefTransport)

@Serializable
private data class OutlierTransport(val memberId: String, val guestSeq: Int, val direction: String)

@Serializable
private data class FeedbackRequest(
    val requestId: String,
    val balanced: Boolean,
    val strongerTeam: Int? = null,
    val weakerTeam: Int? = null,
    val outliers: List<OutlierTransport> = emptyList(),
)

@Serializable
internal data class FeedbackPlayerTransport(
    val memberId: String,
    val guestSeq: Int,
    val displayName: String,
    val hostName: String? = null,
    val rated: Boolean = false,
)

@Serializable
internal data class FeedbackTeamTransport(val number: Int, val players: List<FeedbackPlayerTransport> = emptyList())

@Serializable
internal data class FeedbackAnswerTransport(val balanced: Boolean)

@Serializable
internal data class FeedbackFormTransport(
    val gameId: String,
    val startsAt: String,
    val zoneId: String,
    val deadline: String,
    val teams: List<FeedbackTeamTransport> = emptyList(),
    val answer: FeedbackAnswerTransport? = null,
)

@Serializable
internal data class FeedbackOutcomeTransport(val adjustedCount: Int = 0, val outlierCount: Int = 0)

/** Leitura e escrita comuns das duas portas do sorteio: rede, tradução de erro e versão no `If-Match`. */
internal class TeamsHttp(private val network: AuthenticatedNetworkClient) {
    val json: Json = Json { explicitNulls = false }

    suspend fun <T, R> read(path: String, serializer: KSerializer<T>, map: (T) -> R): SaqzResult<R, TeamsError> =
        when (val result = retryTransport(RetrySafety.Read) { network.execute(HttpMethod.Get, path, serializer) }) {
            is NetworkResult.Success -> SaqzResult.Success(map(result.value))
            is NetworkResult.Failure -> SaqzResult.Failure(result.error.toDomain())
        }

    suspend fun <T, R> write(
        method: HttpMethod,
        path: String,
        body: String?,
        serializer: KSerializer<T>,
        safety: RetrySafety,
        headers: Map<String, String> = emptyMap(),
        map: (T) -> R,
    ): SaqzResult<R, TeamsError> =
        when (val result = retryTransport(safety) { network.execute(method, path, serializer, NetworkRequest(body, headers)) }) {
            is NetworkResult.Success -> SaqzResult.Success(map(result.value))
            is NetworkResult.Failure -> SaqzResult.Failure(result.error.toDomain())
        }

    /** Mudança nos times: a versão vai em `If-Match`; sem `requestId`, não repete sozinha (versão velha daria conflito). */
    suspend fun change(method: HttpMethod, path: String, version: Long, body: String?): SaqzResult<GameTeams, TeamsError> =
        write(method, path, body ?: "{}", TeamsTransport.serializer(), RetrySafety.Never, mapOf(HttpHeaders.IfMatch to "\"$version\"")) {
            it.toDomain()
        }
}

/** Fichas do sorteio (SORT-001). PUT com o estado inteiro: repetir depois de falha de rede grava o mesmo. */
class KtorTeamCardsGateway(network: AuthenticatedNetworkClient) : TeamCardsGateway {
    private val http = TeamsHttp(network)

    override suspend fun cards(groupId: GroupId): SaqzResult<TeamCards, TeamsError> =
        http.read("api/groups/${groupId.value}/teams/cards", TeamCardsTransport.serializer()) { it.toDomain() }

    override suspend fun saveMemberCard(
        groupId: GroupId,
        userId: String,
        skills: TeamSkills?,
        clear: Boolean,
        gender: AthleteGender?,
    ): SaqzResult<TeamCardMember, TeamsError> = http.write(
        HttpMethod.Put,
        "api/groups/${groupId.value}/teams/cards/members/$userId",
        http.json.encodeToString(MemberCardRequest(skills?.toTransport(), clear.takeIf { it }, gender?.name)),
        TeamCardMemberTransport.serializer(),
        RetrySafety.IdempotentWrite,
    ) { it.toDomain() }

    override suspend fun saveGuestCard(
        groupId: GroupId,
        name: String,
        skills: TeamSkills?,
        gender: AthleteGender?,
    ): SaqzResult<GuestCard, TeamsError> = http.write(
        HttpMethod.Put,
        "api/groups/${groupId.value}/teams/cards/guests",
        http.json.encodeToString(GuestCardRequest(name, skills?.toTransport(), gender?.name)),
        GuestCardTransport.serializer(),
        RetrySafety.IdempotentWrite,
    ) { GuestCard(it.name, it.gender.gender(), it.skills?.toDomain(), it.adjustment) }
}

/** Sorteio de times (SORT-002 a SORT-005). Mudança nos times leva a versão do sorteio em `If-Match`. */
class KtorTeamsGateway(private val network: AuthenticatedNetworkClient) : TeamsGateway {
    private val http = TeamsHttp(network)
    private val json = http.json

    override suspend fun teams(groupId: GroupId, gameId: String): SaqzResult<GameTeams, TeamsError> =
        http.read(path(groupId, gameId), TeamsTransport.serializer()) { it.toDomain() }

    override suspend fun publishedImage(
        groupId: GroupId,
        gameId: String,
        drawId: String,
        version: Long,
    ): SaqzResult<ByteArray, TeamsError> = when (
        val result = retryTransport(RetrySafety.Read) {
            network.readBinary(
                "${path(groupId, gameId)}/image",
                NetworkRequest(query = mapOf("drawId" to drawId, "version" to version.toString())),
            )
        }
    ) {
        is NetworkResult.Failure -> SaqzResult.Failure(result.error.toDomain())
        is NetworkResult.Success -> {
            val image = result.value
            if (image.contentType.substringBefore(';').trim().equals("image/jpeg", ignoreCase = true) && image.bytes.isNotEmpty()) {
                SaqzResult.Success(image.bytes)
            } else {
                SaqzResult.Failure(TeamsError.Data(DataError.InvalidResponse))
            }
        }
    }

    override suspend fun draw(
        groupId: GroupId,
        gameId: String,
        requestId: String,
        teamCount: Int,
        participants: List<PlayerKey>?,
    ): SaqzResult<GameTeams, TeamsError> = http.write(
        HttpMethod.Post,
        path(groupId, gameId, "/draw"),
        json.encodeToString(DrawRequest(requestId, teamCount, participants?.map { it.toTransport() })),
        TeamsTransport.serializer(),
        // Com requestId o servidor devolve o mesmo sorteio no reenvio.
        RetrySafety.IdempotentWrite,
    ) { it.toDomain() }

    override suspend fun swap(groupId: GroupId, gameId: String, version: Long, a: PlayerKey, b: PlayerKey) =
        http.change(
            HttpMethod.Post, path(groupId, gameId, "/swap"), version, json.encodeToString(SwapRequest(a.toTransport(), b.toTransport())),
        )

    override suspend fun move(groupId: GroupId, gameId: String, version: Long, player: PlayerKey, team: Int) =
        http.change(HttpMethod.Post, path(groupId, gameId, "/move"), version, json.encodeToString(MoveRequest(player.toTransport(), team)))

    override suspend fun addLate(groupId: GroupId, gameId: String, version: Long, player: PlayerKey) =
        http.change(HttpMethod.Post, path(groupId, gameId, "/players"), version, json.encodeToString(LateRequest(player.toTransport())))

    override suspend fun remove(groupId: GroupId, gameId: String, version: Long, player: PlayerKey) =
        http.change(HttpMethod.Delete, path(groupId, gameId, "/players/${player.memberId}/${player.guestSeq}"), version, body = null)

    override suspend fun publish(groupId: GroupId, gameId: String, version: Long) =
        http.change(HttpMethod.Post, path(groupId, gameId, "/publish"), version, null)

    override suspend fun feedbackForm(groupId: GroupId, gameId: String): SaqzResult<TeamFeedbackForm, TeamsError> =
        http.read(path(groupId, gameId, "/feedback"), FeedbackFormTransport.serializer()) { it.toDomain() }

    override suspend fun sendFeedback(
        groupId: GroupId,
        gameId: String,
        requestId: String,
        answer: TeamFeedbackAnswer,
    ): SaqzResult<TeamFeedbackOutcome, TeamsError> = http.write(
        HttpMethod.Post,
        path(groupId, gameId, "/feedback"),
        json.encodeToString(
            FeedbackRequest(
                requestId, answer.balanced, answer.strongerTeam, answer.weakerTeam,
                answer.outliers.map { (key, direction) ->
                    OutlierTransport(key.memberId, key.guestSeq, if (direction == OutlierDirection.Above) "ABOVE" else "BELOW")
                },
            ),
        ),
        FeedbackOutcomeTransport.serializer(),
        RetrySafety.IdempotentWrite,
    ) { TeamFeedbackOutcome(it.adjustedCount, it.outlierCount) }

    private fun path(groupId: GroupId, gameId: String, suffix: String = "") = "api/groups/${groupId.value}/games/$gameId/teams$suffix"
}

private fun FeedbackFormTransport.toDomain() = TeamFeedbackForm(
    gameId, startsAt, zoneId, deadline,
    teams.map { team ->
        FeedbackTeam(
            team.number,
            team.players.map { FeedbackPlayer(PlayerKey(it.memberId, it.guestSeq), it.displayName, it.hostName, it.rated) },
        )
    },
    answered = answer != null,
)

private fun NetworkError.toDomain(): TeamsError = when (this) {
    is NetworkError.ApiProblemError -> when (problem.code) {
        "GAME_NOT_FOUND", "GROUP_NOT_FOUND" -> TeamsError.Hidden
        "VERSION_CONFLICT" -> TeamsError.Conflict
        "ATTENDANCE_FROZEN" -> TeamsError.Closed
        "VALIDATION_FAILED" -> TeamsError.Validation(problem.fieldErrors?.keys?.firstOrNull())
        else -> when (problem.status) {
            403 -> TeamsError.Forbidden
            404 -> TeamsError.Hidden
            else -> TeamsError.Data(problem.status.toDataError())
        }
    }
    is NetworkError.HttpStatus -> when (status) {
        403 -> TeamsError.Forbidden
        404 -> TeamsError.Hidden
        else -> TeamsError.Data(status.toDataError())
    }
    NetworkError.Timeout -> TeamsError.Data(DataError.Timeout)
    NetworkError.Connectivity -> TeamsError.Data(DataError.Connectivity)
    NetworkError.InvalidResponse -> TeamsError.Data(DataError.InvalidResponse)
    NetworkError.PayloadTooLarge -> TeamsError.Data(DataError.PayloadTooLarge)
    NetworkError.Unavailable, NetworkError.Unknown -> TeamsError.Data(DataError.Unknown)
}

private fun Int.toDataError() = when (this) {
    401 -> DataError.Unauthenticated
    403 -> DataError.Forbidden
    404 -> DataError.NotFound
    409 -> DataError.Conflict
    413 -> DataError.PayloadTooLarge
    in 500..599 -> DataError.Server
    else -> DataError.Unknown
}

private fun String?.gender(): AthleteGender? = this?.let { value -> AthleteGender.entries.firstOrNull { it.name == value } }
private fun String?.position(): AthletePosition? = this?.let { value -> AthletePosition.entries.firstOrNull { it.name == value } }
private fun String?.level(): AthleteLevel? = this?.let { value -> AthleteLevel.entries.firstOrNull { it.name == value } }

private fun SkillsTransport.toDomain() = TeamSkills(attack, defense, block, setting, pass, serve)
private fun TeamSkills.toTransport() = SkillsTransport(attack, defense, block, setting, pass, serve)
private fun PlayerKey.toTransport() = PlayerRefTransport(memberId, guestSeq)

private fun TeamCardMemberTransport.toDomain() = TeamCardMember(
    userId, displayName, gender.gender(), level.level(), position.position(), skills?.toDomain(), adjustment, ratedAt, ratedByName,
    photoTag?.takeIf(String::isNotBlank),
)

private fun TeamCardsTransport.toDomain() = TeamCards(
    composition = composition?.let { value -> GroupComposition.entries.firstOrNull { it.name == value } },
    members = members.map { it.toDomain() },
)

private fun TeamsTransport.toDomain() = GameTeams(
    canManage = canManage,
    draw = draw?.let { draw ->
        TeamDraw(
            draw.id, draw.status == "PUBLISHED", draw.version, draw.teamCount, draw.createdAt, draw.publishedAt, draw.candidates,
            draw.teams.map { team ->
                Team(
                    team.number, team.strength,
                    team.players.map {
                        TeamPlayer(
                            PlayerKey(it.memberId, it.guestSeq), it.displayName, it.hostName, it.gender.gender(), it.position.position(),
                            it.rated, it.strength, it.late, it.setter,
                        )
                    },
                )
            },
        )
    },
    groupSeesPublished = groupSeesPublished,
    setup = setup?.let { setup ->
        TeamSetup(
            setup.fiveOne, setup.mixed, setup.suggestedTeams, setup.open,
            setup.participants.map {
                DrawParticipant(
                    PlayerKey(it.memberId, it.guestSeq), it.displayName, it.hostName, it.gender.gender(), it.position.position(),
                    it.level.level(), it.rated, it.inDraw,
                )
            },
        )
    },
    lateTeam = lateTeam,
    feedbackPending = feedbackPending,
)
