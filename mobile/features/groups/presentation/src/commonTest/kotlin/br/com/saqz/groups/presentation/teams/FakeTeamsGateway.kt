package br.com.saqz.groups.presentation.teams

import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.teams.DrawParticipant
import br.com.saqz.groups.domain.teams.GameTeams
import br.com.saqz.groups.domain.teams.GuestCard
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

/** Fake em memória do sorteio: devolve o que o teste preparar e anota cada chamada. */
class FakeTeamsGateway(
    var teamsResult: SaqzResult<GameTeams, TeamsError> = SaqzResult.Success(setupOnly()),
    var changeResult: SaqzResult<GameTeams, TeamsError>? = null,
    var cardsResult: SaqzResult<TeamCards, TeamsError> = SaqzResult.Success(TeamCards(GroupComposition.MIXED, emptyList())),
    var publishedImageResult: SaqzResult<ByteArray, TeamsError> = SaqzResult.Success(byteArrayOf(1, 2, 3)),
    var formResult: SaqzResult<TeamFeedbackForm, TeamsError>? = null,
    var feedbackResult: SaqzResult<TeamFeedbackOutcome, TeamsError> = SaqzResult.Success(TeamFeedbackOutcome(0, 0)),
) : TeamsGateway, TeamCardsGateway {
    val calls = mutableListOf<String>()
    var lastDraw: Pair<Int, List<PlayerKey>?>? = null
    var lastSwap: Triple<Long, PlayerKey, PlayerKey>? = null
    var lastMemberCard: Triple<String, TeamSkills?, AthleteGender?>? = null
    var lastGuestCard: Triple<String, TeamSkills?, AthleteGender?>? = null
    var lastAnswer: TeamFeedbackAnswer? = null
    var lastPublishedImageRequest: Triple<String, String, Long>? = null

    override suspend fun cards(groupId: GroupId) = cardsResult.also { calls += "cards" }

    override suspend fun saveMemberCard(groupId: GroupId, userId: String, skills: TeamSkills?, clear: Boolean, gender: AthleteGender?): SaqzResult<TeamCardMember, TeamsError> {
        calls += "member:$userId"
        lastMemberCard = Triple(userId, skills, gender)
        return SaqzResult.Success(TeamCardMember(userId, "Pessoa", gender, null, null, skills, 0.0, null, null))
    }

    override suspend fun saveGuestCard(groupId: GroupId, name: String, skills: TeamSkills?, gender: AthleteGender?): SaqzResult<GuestCard, TeamsError> {
        calls += "guest:$name"
        lastGuestCard = Triple(name, skills, gender)
        return SaqzResult.Success(GuestCard(name, gender, skills, 0.0))
    }

    override suspend fun teams(groupId: GroupId, gameId: String) = teamsResult.also { calls += "teams" }

    override suspend fun publishedImage(groupId: GroupId, gameId: String, drawId: String, version: Long) =
        publishedImageResult.also {
            calls += "published-image"
            lastPublishedImageRequest = Triple(drawId, gameId, version)
        }

    override suspend fun draw(groupId: GroupId, gameId: String, requestId: String, teamCount: Int, participants: List<PlayerKey>?): SaqzResult<GameTeams, TeamsError> {
        calls += "draw"
        lastDraw = teamCount to participants
        return changeResult ?: SaqzResult.Success(drawn())
    }

    override suspend fun swap(groupId: GroupId, gameId: String, version: Long, a: PlayerKey, b: PlayerKey): SaqzResult<GameTeams, TeamsError> {
        calls += "swap"
        lastSwap = Triple(version, a, b)
        return changeResult ?: SaqzResult.Success(drawn(version = version + 1))
    }

    override suspend fun move(groupId: GroupId, gameId: String, version: Long, player: PlayerKey, team: Int) =
        (changeResult ?: SaqzResult.Success(drawn(version = version + 1))).also { calls += "move:$team" }

    override suspend fun addLate(groupId: GroupId, gameId: String, version: Long, player: PlayerKey) =
        (changeResult ?: SaqzResult.Success(drawn(version = version + 1).copy(lateTeam = 2))).also { calls += "late" }

    override suspend fun remove(groupId: GroupId, gameId: String, version: Long, player: PlayerKey) =
        (changeResult ?: SaqzResult.Success(drawn(version = version + 1))).also { calls += "remove" }

    override suspend fun publish(groupId: GroupId, gameId: String, version: Long) =
        (changeResult ?: SaqzResult.Success(drawn(version = version + 1, published = true))).also { calls += "publish" }

    override suspend fun feedbackForm(groupId: GroupId, gameId: String): SaqzResult<TeamFeedbackForm, TeamsError> =
        (formResult ?: SaqzResult.Failure(TeamsError.Hidden)).also { calls += "form" }

    override suspend fun sendFeedback(groupId: GroupId, gameId: String, requestId: String, answer: TeamFeedbackAnswer): SaqzResult<TeamFeedbackOutcome, TeamsError> {
        calls += "feedback"
        lastAnswer = answer
        return feedbackResult
    }

    companion object {
        val ANA = PlayerKey("ana", 0)
        val BRUNO = PlayerKey("bruno", 0)
        val CARLA = PlayerKey("carla", 0)
        val DIEGO = PlayerKey("diego", 0)
        val LEO = PlayerKey("bruno", 1)

        fun participants(inDraw: Boolean = false) = listOf(
            DrawParticipant(ANA, "Ana", null, AthleteGender.FEMALE, null, null, rated = true, inDraw = inDraw),
            DrawParticipant(BRUNO, "Bruno", null, AthleteGender.MALE, null, null, rated = true, inDraw = inDraw),
            DrawParticipant(CARLA, "Carla", null, AthleteGender.FEMALE, null, null, rated = false, inDraw = inDraw),
            DrawParticipant(DIEGO, "Diego", null, AthleteGender.MALE, null, null, rated = true, inDraw = inDraw),
            DrawParticipant(LEO, "Léo", "Bruno", null, null, null, rated = false, inDraw = false),
        )

        fun setupOnly() = GameTeams(
            canManage = true,
            draw = null,
            groupSeesPublished = false,
            setup = TeamSetup(fiveOne = false, mixed = true, suggestedTeams = 2, open = true, participants = participants()),
        )

        fun drawn(version: Long = 1, published: Boolean = false) = GameTeams(
            canManage = true,
            draw = TeamDraw(
                "d1", published, version, 2, "2026-12-15T22:00:00Z", null, 6,
                listOf(
                    Team(1, 3.1, listOf(TeamPlayer(ANA, "Ana", null), TeamPlayer(BRUNO, "Bruno", null))),
                    Team(2, 3.0, listOf(TeamPlayer(CARLA, "Carla", null), TeamPlayer(DIEGO, "Diego", null))),
                ),
            ),
            groupSeesPublished = published,
            setup = TeamSetup(fiveOne = false, mixed = true, suggestedTeams = 2, open = true, participants = participants(inDraw = true)),
        )
    }
}
