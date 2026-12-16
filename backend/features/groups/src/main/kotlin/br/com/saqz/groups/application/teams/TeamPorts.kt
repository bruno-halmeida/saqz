package br.com.saqz.groups.application.teams

import br.com.saqz.groups.domain.AthleteLevel
import br.com.saqz.groups.domain.AthletePosition
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.group.GroupModality
import br.com.saqz.groups.domain.teams.PlayerGender
import br.com.saqz.groups.domain.teams.SkillRatings
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** O grupo visto por quem pede: papel (nulo = não é do grupo), dono e o que o sorteio precisa saber. */
data class TeamsGroup(
    val id: UUID,
    val name: String,
    val ownerId: UUID,
    val role: GroupRole?,
    val modality: GroupModality?,
    val composition: GroupComposition?,
) {
    val organizer: Boolean get() = role == GroupRole.OWNER || role == GroupRole.ADMIN

    /** v1 é só vôlei de quadra (SORT-002). */
    val court: Boolean get() = modality == GroupModality.COURT_VOLLEYBALL

    val mixed: Boolean get() = composition == GroupComposition.MIXED
}

data class TeamsGame(
    val id: UUID,
    val groupId: UUID,
    val status: GameStatus,
    val startsAt: Instant,
    val durationMinutes: Int,
    val zoneId: String,
    val localDate: LocalDate,
    val localTime: LocalTime,
    /** O jogo tem vagas por posição (5-1): a formação de cada time segue a posição da lista do jogo. */
    val fiveOne: Boolean,
) {
    val endsAt: Instant get() = startsAt.plusSeconds(durationMinutes * 60L)
}

/** Uma pessoa da lista do jogo: o membro (`guestSeq` 0) ou um convidado dele (1..n). */
data class PlayerRef(val memberId: UUID, val guestSeq: Int) : Comparable<PlayerRef> {
    val guest: Boolean get() = guestSeq > 0

    override fun compareTo(other: PlayerRef): Int =
        compareValuesBy(this, other, { it.memberId.toString() }, { it.guestSeq })

    fun key(): String = "$memberId:$guestSeq"
}

/** Confirmado no jogo, com o que o sorteio usa e o que a tela mostra. */
data class TeamParticipant(
    val ref: PlayerRef,
    val displayName: String,
    val hostName: String?,
    val position: AthletePosition?,
    val gender: PlayerGender?,
    /** Nível que o próprio atleta marcou: só dica na ficha. */
    val level: AthleteLevel?,
)

/** Ficha do sorteio de um membro ([userId]) ou de um convidado ([guestKey], pelo nome dentro do grupo). */
data class SkillCard(
    val id: UUID,
    val userId: UUID?,
    val guestKey: String?,
    val guestName: String?,
    val guestGender: PlayerGender?,
    /** Nulo = sem ficha: entra pela média do grupo. */
    val ratings: SkillRatings?,
    val adjustment: Double,
    val ratedAt: Instant?,
    val ratedBy: UUID?,
    val ratedByName: String?,
)

/** Membro do grupo para a lista de fichas. */
data class TeamMember(
    val userId: UUID,
    val displayName: String,
    val gender: PlayerGender?,
    val level: AthleteLevel?,
    val position: AthletePosition?,
    val card: SkillCard?,
)

data class StoredDrawPlayer(
    val ref: PlayerRef,
    /** Time de agora, de 1 a teamCount. */
    val team: Int,
    val initialTeam: Int?,
    val displayName: String,
    val hostName: String?,
    val gender: PlayerGender?,
    val position: AthletePosition?,
    val rated: Boolean,
    /** Notas efetivas usadas no sorteio (com o ajuste do app), na ordem dos fundamentos. */
    val skills: List<Double>,
    val addedLate: Boolean = false,
    val removedAt: Instant? = null,
) {
    val active: Boolean get() = removedAt == null
}

data class StoredDraw(
    val id: UUID,
    val groupId: UUID,
    val gameId: UUID,
    val requestId: UUID,
    val teamCount: Int,
    val seed: Long,
    /** Divisão pela identidade das pessoas (não pelos índices), para "sortear de novo" não repetir. */
    val signature: String,
    val candidates: Int,
    val fiveOne: Boolean,
    val mixed: Boolean,
    val current: Boolean,
    val createdBy: UUID,
    val createdAt: Instant,
    val publishedAt: Instant?,
    val swapCount: Int,
    val version: Long,
    val players: List<StoredDrawPlayer>,
) {
    val published: Boolean get() = publishedAt != null
    val activePlayers: List<StoredDrawPlayer> get() = players.filter { it.active }
}

enum class OutlierDirection(val delta: Int) { ABOVE(1), BELOW(-1) }

data class TeamFeedbackAnswer(
    val balanced: Boolean,
    val strongerTeam: Int?,
    val weakerTeam: Int?,
    val outliers: Map<PlayerRef, OutlierDirection>,
)

data class StoredFeedback(
    val gameId: UUID,
    val drawId: UUID,
    val requestId: UUID,
    val answer: TeamFeedbackAnswer,
    val answeredAt: Instant,
    val adjustedCount: Int,
)

/** Jogo que espera a resposta do dono (cartão da Início e aviso). */
data class TeamFeedbackPrompt(
    val groupId: UUID,
    val groupName: String,
    val gameId: UUID,
    val startsAt: Instant,
    val zoneId: String,
    val localDate: LocalDate,
)

/** Mudança numa ficha (histórico): [kind] é RATED, CLEARED, OUTLIER_ABOVE, OUTLIER_BELOW ou AUTO_ADJUST. */
data class CardChange(
    val ratings: SkillRatings?,
    val adjustment: Double,
    val kind: String,
    val actorId: UUID?,
    val gameId: UUID?,
    val at: Instant,
    /** Notas mudaram (zera o ajuste e grava quem e quando). */
    val rated: Boolean,
)

interface TeamsRepository {
    fun group(actorId: UUID, groupId: UUID): TeamsGroup?

    /** [lock] trava a linha do jogo: dois sorteios ou duas respostas do mesmo jogo não se cruzam. */
    fun game(groupId: UUID, gameId: UUID, lock: Boolean = false): TeamsGame?

    /** Confirmados do jogo (membros e convidados), com gênero (do membro ou da ficha do convidado). */
    fun participants(groupId: UUID, gameId: UUID): List<TeamParticipant>

    fun members(groupId: UUID): List<TeamMember>

    /** Todas as fichas do grupo (membros e convidados); a média do grupo sai das que têm notas. */
    fun cards(groupId: UUID): List<SkillCard>

    fun memberCard(groupId: UUID, userId: UUID): SkillCard?

    fun guestCard(groupId: UUID, guestKey: String): SkillCard?

    fun saveMemberCard(groupId: UUID, userId: UUID, change: CardChange): SkillCard

    fun saveGuestCard(groupId: UUID, guestKey: String, guestName: String, gender: PlayerGender?, change: CardChange?): SkillCard

    fun setMemberGender(groupId: UUID, userId: UUID, gender: PlayerGender?)

    fun isActiveMember(groupId: UUID, userId: UUID): Boolean

    fun currentDraw(gameId: UUID): StoredDraw?

    fun latestPublishedDraw(gameId: UUID): StoredDraw?

    fun drawByRequest(gameId: UUID, requestId: UUID): StoredDraw?

    fun drawSignatures(gameId: UUID): List<String>

    /** Grava o sorteio novo como o que vale (o anterior deixa de valer, mas fica gravado). */
    fun insertDraw(draw: StoredDraw)

    /** Grava os jogadores do sorteio e soma 1 na versão; falso se a versão mudou no meio. */
    fun updatePlayers(drawId: UUID, expectedVersion: Long, players: List<StoredDrawPlayer>, countsAsChange: Boolean): Boolean

    fun publish(drawId: UUID, expectedVersion: Long, actorId: UUID, at: Instant): Boolean

    fun feedback(gameId: UUID): StoredFeedback?

    fun insertFeedback(groupId: UUID, feedback: StoredFeedback, actorId: UUID)

    fun pendingFeedback(ownerId: UUID, now: Instant, window: java.time.Duration): List<TeamFeedbackPrompt>
}

/** Chave do convidado no grupo: o nome sem acento, minúsculo e com espaços simples ("Léo  Lima" = "leo lima"). */
object GuestKey {
    private val marks = Regex("\\p{M}+")
    private val spaces = Regex("\\s+")

    fun of(name: String): String =
        Normalizer.normalize(name.trim(), Normalizer.Form.NFD).replace(marks, "").lowercase().replace(spaces, " ").take(80)
}
