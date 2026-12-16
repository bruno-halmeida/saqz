package br.com.saqz.groups.application.teams

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.teams.EffectiveSkills
import br.com.saqz.groups.domain.teams.PlayerGender
import br.com.saqz.groups.domain.teams.SkillRatings
import java.time.Instant
import java.util.UUID

data class TeamCardsList(
    val composition: GroupComposition?,
    /** Média do grupo em cada fundamento (quem está sem ficha entra por ela). */
    val average: List<Double>,
    val members: List<TeamMember>,
)

sealed interface TeamCardsResult<out T> {
    data class Success<T>(val value: T) : TeamCardsResult<T>

    /** Não é do grupo, grupo excluído ou não é vôlei de quadra. */
    data object Hidden : TeamCardsResult<Nothing>

    /** Atleta: as notas são só de dono e admins (SORT-001). */
    data object Forbidden : TeamCardsResult<Nothing>

    data class Invalid(val field: String) : TeamCardsResult<Nothing>
}

/** Como a ficha muda: notas novas, "sem ficha" (apaga as notas) ou só o gênero. */
sealed interface CardRatingsUpdate {
    data class Rate(val ratings: SkillRatings) : CardRatingsUpdate

    data object Clear : CardRatingsUpdate

    data object Keep : CardRatingsUpdate
}

/**
 * Ficha do sorteio (SORT-001): dono e admins dão as notas, uma ficha por atleta no grupo (a última edição vale, com quem e
 * quando). Editar as notas zera o ajuste do app. O convidado tem ficha pelo nome dentro do grupo.
 */
class TeamCards(
    private val transactions: TransactionRunner,
    private val repository: TeamsRepository,
    private val clock: () -> Instant,
) {
    fun list(actorId: UUID, groupId: UUID): TeamCardsResult<TeamCardsList> {
        val group = organizerGroup(actorId, groupId) ?: return denial(actorId, groupId)
        return TeamCardsResult.Success(
            TeamCardsList(group.composition, EffectiveSkills.groupAverage(repository.cards(groupId).mapNotNull { it.ratings }), repository.members(groupId)),
        )
    }

    fun saveMember(
        actorId: UUID,
        groupId: UUID,
        userId: UUID,
        update: CardRatingsUpdate,
        gender: PlayerGender?,
    ): TeamCardsResult<TeamMember> = transactions.inTransaction {
        organizerGroup(actorId, groupId) ?: return@inTransaction denial(actorId, groupId)
        if (!repository.isActiveMember(groupId, userId)) return@inTransaction TeamCardsResult.Hidden
        if (gender != null) repository.setMemberGender(groupId, userId, gender)
        change(update, actorId)?.let { repository.saveMemberCard(groupId, userId, it) }
        val member = repository.members(groupId).firstOrNull { it.userId == userId } ?: return@inTransaction TeamCardsResult.Hidden
        TeamCardsResult.Success(member)
    }

    /** "Não conheço" grava só o gênero (se veio) e deixa o convidado sem notas: entra pela média do grupo. */
    fun saveGuest(
        actorId: UUID,
        groupId: UUID,
        name: String,
        update: CardRatingsUpdate,
        gender: PlayerGender?,
    ): TeamCardsResult<SkillCard> = transactions.inTransaction {
        organizerGroup(actorId, groupId) ?: return@inTransaction denial(actorId, groupId)
        val trimmed = name.trim()
        if (trimmed.length !in 2..80) return@inTransaction TeamCardsResult.Invalid("name")
        val key = GuestKey.of(trimmed)
        val current = repository.guestCard(groupId, key)
        TeamCardsResult.Success(
            repository.saveGuestCard(groupId, key, trimmed, gender ?: current?.guestGender, change(update, actorId)),
        )
    }

    private fun change(update: CardRatingsUpdate, actorId: UUID): CardChange? = when (update) {
        is CardRatingsUpdate.Rate -> CardChange(update.ratings, 0.0, "RATED", actorId, null, clock(), rated = true)
        CardRatingsUpdate.Clear -> CardChange(null, 0.0, "CLEARED", actorId, null, clock(), rated = true)
        CardRatingsUpdate.Keep -> null
    }

    private fun organizerGroup(actorId: UUID, groupId: UUID): TeamsGroup? =
        repository.group(actorId, groupId)?.takeIf { it.organizer && it.court }

    private fun denial(actorId: UUID, groupId: UUID): TeamCardsResult<Nothing> {
        val group = repository.group(actorId, groupId)
        return if (group?.role != null && group.court) TeamCardsResult.Forbidden else TeamCardsResult.Hidden
    }
}
