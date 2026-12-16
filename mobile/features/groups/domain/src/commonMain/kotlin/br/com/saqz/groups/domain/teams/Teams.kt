package br.com.saqz.groups.domain.teams

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzError
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.athlete.AthleteLevel
import br.com.saqz.groups.domain.athlete.AthletePosition
import br.com.saqz.groups.domain.group.GroupComposition

/** Uma pessoa da lista do jogo: o membro (`guestSeq` 0) ou um convidado dele. */
data class PlayerKey(val memberId: String, val guestSeq: Int) {
    val guest: Boolean get() = guestSeq > 0
}

/** Os seis fundamentos da ficha (SORT-001), de 1 a 5; 3 é a média do grupo. */
data class TeamSkills(
    val attack: Int,
    val defense: Int,
    val block: Int,
    val setting: Int,
    val pass: Int,
    val serve: Int,
) {
    fun values(): List<Int> = listOf(attack, defense, block, setting, pass, serve)

    fun with(skill: TeamSkill, value: Int): TeamSkills = when (skill) {
        TeamSkill.Attack -> copy(attack = value)
        TeamSkill.Defense -> copy(defense = value)
        TeamSkill.Block -> copy(block = value)
        TeamSkill.Setting -> copy(setting = value)
        TeamSkill.Pass -> copy(pass = value)
        TeamSkill.Serve -> copy(serve = value)
    }

    fun of(skill: TeamSkill): Int = values()[skill.ordinal]

    companion object {
        const val MIN = 1
        const val MAX = 5
        const val AVERAGE = 3

        /** Ficha nova começa na média: quem avalia mexe só no que foge dela. */
        val Average = TeamSkills(AVERAGE, AVERAGE, AVERAGE, AVERAGE, AVERAGE, AVERAGE)
    }
}

enum class TeamSkill { Attack, Defense, Block, Setting, Pass, Serve }

/** Ficha de um membro do grupo; [skills] nulo = sem ficha (entra pela média do grupo). */
data class TeamCardMember(
    val userId: String,
    val displayName: String,
    val gender: AthleteGender?,
    val level: AthleteLevel?,
    val position: AthletePosition?,
    val skills: TeamSkills?,
    /** Ajuste do app depois dos jogos, de -1 a 1; some quando dono ou admin editam as notas. */
    val adjustment: Double,
    val ratedAt: String?,
    val ratedByName: String?,
    /** Chave de cache privada da foto que a organização pode ver neste grupo. */
    val photoTag: String? = null,
)

data class TeamCards(
    val composition: GroupComposition?,
    val members: List<TeamCardMember>,
) {
    val unrated: List<TeamCardMember> get() = members.filter { it.skills == null }
}

data class GuestCard(val name: String, val gender: AthleteGender?, val skills: TeamSkills?, val adjustment: Double)

data class TeamPlayer(
    val key: PlayerKey,
    val displayName: String,
    val hostName: String?,
    val gender: AthleteGender? = null,
    val position: AthletePosition? = null,
    /** Só para dono e admins: tinha ficha no sorteio. */
    val rated: Boolean? = null,
    /** Só para dono e admins: a força da pessoa (média das seis notas). */
    val strength: Double? = null,
    val late: Boolean = false,
    val setter: Boolean = false,
)

data class Team(val number: Int, val strength: Double?, val players: List<TeamPlayer>)

data class TeamDraw(
    val id: String,
    val published: Boolean,
    val version: Long,
    val teamCount: Int,
    val createdAt: String,
    val publishedAt: String?,
    val candidates: Int?,
    val teams: List<Team>,
) {
    val players: List<TeamPlayer> get() = teams.flatMap { it.players }

    fun teamOf(key: PlayerKey): Int? = teams.firstOrNull { team -> team.players.any { it.key == key } }?.number
}

data class DrawParticipant(
    val key: PlayerKey,
    val displayName: String,
    val hostName: String?,
    val gender: AthleteGender?,
    val position: AthletePosition?,
    val level: AthleteLevel?,
    val rated: Boolean,
    val inDraw: Boolean,
)

data class TeamSetup(
    val fiveOne: Boolean,
    val mixed: Boolean,
    val suggestedTeams: Int,
    /** O jogo está publicado: dá para sortear e mexer. */
    val open: Boolean,
    val participants: List<DrawParticipant>,
)

/** Os times do jogo para quem olha: dono e admins recebem o sorteio que vale e a lista para sortear. */
data class GameTeams(
    val canManage: Boolean,
    val draw: TeamDraw?,
    val groupSeesPublished: Boolean,
    val setup: TeamSetup?,
    val lateTeam: Int? = null,
    /** Só o dono: o jogo terminou com times divulgados e espera a resposta do pós-jogo. */
    val feedbackPending: Boolean = false,
)

data class FeedbackPlayer(val key: PlayerKey, val displayName: String, val hostName: String?, val rated: Boolean)

data class FeedbackTeam(val number: Int, val players: List<FeedbackPlayer>)

data class TeamFeedbackForm(
    val gameId: String,
    val startsAt: String,
    val zoneId: String,
    val deadline: String,
    val teams: List<FeedbackTeam>,
    val answered: Boolean,
)

enum class OutlierDirection { Above, Below }

data class TeamFeedbackAnswer(
    val balanced: Boolean,
    val strongerTeam: Int?,
    val weakerTeam: Int?,
    val outliers: Map<PlayerKey, OutlierDirection>,
)

data class TeamFeedbackOutcome(val adjustedCount: Int, val outlierCount: Int)

sealed interface TeamsError : SaqzError {
    /** Grupo ou jogo que a pessoa não vê (404). */
    data object Hidden : TeamsError

    /** Só dono e admins (ou só o dono, no pós-jogo). */
    data object Forbidden : TeamsError

    /** O jogo não aceita mais mudança nos times (ou a pergunta do pós-jogo fechou). */
    data object Closed : TeamsError

    /** Outra pessoa mexeu nos times antes: recarregar. */
    data object Conflict : TeamsError

    data class Validation(val field: String?) : TeamsError

    data class Data(val error: DataError) : TeamsError
}

/** Fichas do sorteio (SORT-001): só dono e admins. */
interface TeamCardsGateway {
    suspend fun cards(groupId: GroupId): SaqzResult<TeamCards, TeamsError>

    /** [skills] nulo mantém as notas; [clear] apaga ("sem ficha"); [gender] nulo mantém o gênero. */
    suspend fun saveMemberCard(
        groupId: GroupId,
        userId: String,
        skills: TeamSkills?,
        clear: Boolean,
        gender: AthleteGender?,
    ): SaqzResult<TeamCardMember, TeamsError>

    /** [skills] nulo = "Não conheço": grava só o gênero. */
    suspend fun saveGuestCard(
        groupId: GroupId,
        name: String,
        skills: TeamSkills?,
        gender: AthleteGender?,
    ): SaqzResult<GuestCard, TeamsError>
}

/** Sorteio, mudanças à mão, divulgação e pós-jogo (SORT-002 a SORT-005). */
interface TeamsGateway {
    suspend fun teams(groupId: GroupId, gameId: String): SaqzResult<GameTeams, TeamsError>

    /** JPEG fiel dos times publicados para compartilhamento manual. */
    suspend fun publishedImage(
        groupId: GroupId,
        gameId: String,
        drawId: String,
        version: Long,
    ): SaqzResult<ByteArray, TeamsError>

    suspend fun draw(
        groupId: GroupId,
        gameId: String,
        requestId: String,
        teamCount: Int,
        participants: List<PlayerKey>?,
    ): SaqzResult<GameTeams, TeamsError>

    suspend fun swap(groupId: GroupId, gameId: String, version: Long, a: PlayerKey, b: PlayerKey): SaqzResult<GameTeams, TeamsError>

    suspend fun move(groupId: GroupId, gameId: String, version: Long, player: PlayerKey, team: Int): SaqzResult<GameTeams, TeamsError>

    suspend fun addLate(groupId: GroupId, gameId: String, version: Long, player: PlayerKey): SaqzResult<GameTeams, TeamsError>

    suspend fun remove(groupId: GroupId, gameId: String, version: Long, player: PlayerKey): SaqzResult<GameTeams, TeamsError>

    suspend fun publish(groupId: GroupId, gameId: String, version: Long): SaqzResult<GameTeams, TeamsError>

    suspend fun feedbackForm(groupId: GroupId, gameId: String): SaqzResult<TeamFeedbackForm, TeamsError>

    suspend fun sendFeedback(
        groupId: GroupId,
        gameId: String,
        requestId: String,
        answer: TeamFeedbackAnswer,
    ): SaqzResult<TeamFeedbackOutcome, TeamsError>
}
