package br.com.saqz.groups.application.teams

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.teams.TeamLearningSettings
import java.time.Duration
import java.time.Instant
import java.util.UUID

data class FeedbackPlayer(val ref: PlayerRef, val displayName: String, val hostName: String?, val rated: Boolean)

data class FeedbackTeam(val number: Int, val players: List<FeedbackPlayer>)

data class TeamFeedbackForm(
    val gameId: UUID,
    val startsAt: Instant,
    val zoneId: String,
    /** Até quando dá para responder: 7 dias depois do fim do jogo. */
    val deadline: Instant,
    val teams: List<FeedbackTeam>,
    val answer: StoredFeedback?,
)

data class TeamFeedbackOutcome(val adjustedCount: Int, val outlierCount: Int)

sealed interface TeamFeedbackResult<out T> {
    data class Success<T>(val value: T) : TeamFeedbackResult<T>

    data object Hidden : TeamFeedbackResult<Nothing>

    /** Só o dono responde (SORT-005). */
    data object Forbidden : TeamFeedbackResult<Nothing>

    /** O jogo não terminou, já passou dos 7 dias, não teve times divulgados ou já tem resposta. */
    data object Closed : TeamFeedbackResult<Nothing>

    data class Invalid(val field: String) : TeamFeedbackResult<Nothing>
}

/**
 * Depois do jogo (SORT-005): só o dono responde "Os times ficaram equilibrados?", até 7 dias depois do fim, e só em jogo
 * com times divulgados. Quem destoou tem todas as notas movidas 1 ponto; sem ninguém apontado e com os times apontados, o
 * app ajusta a força de todos do time mais forte (para cima) e do mais fraco (para baixo).
 */
/** Jogos que esperam a resposta do dono (cartão da Início). */
fun interface TeamFeedbackPrompts {
    fun pending(actorId: UUID): List<TeamFeedbackPrompt>
}

class TeamFeedback(
    private val transactions: TransactionRunner,
    private val repository: TeamsRepository,
    private val clock: () -> Instant,
    private val learning: TeamLearningSettings,
) : TeamFeedbackPrompts {
    fun form(actorId: UUID, groupId: UUID, gameId: UUID): TeamFeedbackResult<TeamFeedbackForm> {
        val group = owner(actorId, groupId) ?: return denial(actorId, groupId)
        val game = repository.game(groupId, gameId) ?: return TeamFeedbackResult.Hidden
        val draw = repository.latestPublishedDraw(gameId) ?: return TeamFeedbackResult.Closed
        val cards = repository.cards(group.id)
        val teams = (1..draw.teamCount).map { number ->
            FeedbackTeam(
                number,
                draw.activePlayers.filter { it.team == number }.sortedBy { it.displayName.lowercase() }.map {
                    FeedbackPlayer(it.ref, it.displayName, it.hostName, rated = card(it, cards)?.ratings != null)
                },
            )
        }
        return TeamFeedbackResult.Success(
            TeamFeedbackForm(game.id, game.startsAt, game.zoneId, game.endsAt.plus(WINDOW), teams, repository.feedback(gameId)),
        )
    }

    fun submit(
        actorId: UUID,
        groupId: UUID,
        gameId: UUID,
        requestId: UUID,
        answer: TeamFeedbackAnswer,
    ): TeamFeedbackResult<TeamFeedbackOutcome> = transactions.inTransaction {
        val group = owner(actorId, groupId) ?: return@inTransaction denial(actorId, groupId)
        val game = repository.game(groupId, gameId, lock = true) ?: return@inTransaction TeamFeedbackResult.Hidden
        repository.feedback(gameId)?.let { stored ->
            return@inTransaction if (stored.requestId == requestId) {
                TeamFeedbackResult.Success(TeamFeedbackOutcome(stored.adjustedCount, stored.answer.outliers.size))
            } else {
                TeamFeedbackResult.Closed
            }
        }
        val now = clock()
        if (!answerable(game, now)) return@inTransaction TeamFeedbackResult.Closed
        val draw = repository.latestPublishedDraw(gameId) ?: return@inTransaction TeamFeedbackResult.Closed
        validate(answer, draw)?.let { return@inTransaction TeamFeedbackResult.Invalid(it) }
        val cards = repository.cards(group.id)
        val players = draw.activePlayers.associateBy { it.ref }

        // Quem destoou: todas as notas ±1 e o ajuste zerado; quem está sem ficha não tem nota para mexer.
        answer.outliers.forEach { (ref, direction) ->
            val player = players.getValue(ref)
            val ratings = card(player, cards)?.ratings ?: return@forEach
            val change = CardChange(
                ratings.shifted(direction.delta), 0.0, "OUTLIER_" + direction.name, actorId, gameId, now, rated = true,
            )
            save(group, player, change)
        }

        var adjusted = 0
        if (!answer.balanced && answer.outliers.isEmpty()) {
            listOf(answer.strongerTeam!! to 1, answer.weakerTeam!! to -1).forEach { (team, sign) ->
                draw.activePlayers.filter { it.team == team }.forEach { player ->
                    val card = card(player, cards)
                    // Avaliado depois do sorteio (por exemplo, quem o dono não conhecia): a nota nova já diz tudo.
                    if (card?.ratedAt != null && card.ratedAt.isAfter(draw.createdAt)) return@forEach
                    val current = card?.adjustment ?: 0.0
                    val next = learning.next(current, rated = card?.ratings != null, sign = sign)
                    if (next == current) return@forEach
                    save(group, player, CardChange(card?.ratings, next, "AUTO_ADJUST", null, gameId, now, rated = false))
                    adjusted++
                }
            }
        }
        repository.insertFeedback(group.id, StoredFeedback(gameId, draw.id, requestId, answer, now, adjusted), actorId)
        TeamFeedbackResult.Success(TeamFeedbackOutcome(adjusted, answer.outliers.size))
    }

    /** Jogos que esperam a resposta do dono, para o cartão da Início. */
    override fun pending(actorId: UUID): List<TeamFeedbackPrompt> = repository.pendingFeedback(actorId, clock(), WINDOW)

    private fun answerable(game: TeamsGame, now: Instant): Boolean {
        val ended = game.status == GameStatus.COMPLETED || (game.status == GameStatus.PUBLISHED && !now.isBefore(game.endsAt))
        return ended && now.isBefore(game.endsAt.plus(WINDOW))
    }

    private fun validate(answer: TeamFeedbackAnswer, draw: StoredDraw): String? {
        val teams = 1..draw.teamCount
        if (answer.balanced) {
            if (answer.strongerTeam != null || answer.weakerTeam != null) return "strongerTeam"
        } else {
            val stronger = answer.strongerTeam ?: return "strongerTeam"
            val weaker = answer.weakerTeam ?: return "weakerTeam"
            if (stronger !in teams) return "strongerTeam"
            if (weaker !in teams || weaker == stronger) return "weakerTeam"
        }
        val active = draw.activePlayers.map { it.ref }.toSet()
        if (answer.outliers.keys.any { it !in active }) return "outliers"
        return null
    }

    private fun card(player: StoredDrawPlayer, cards: List<SkillCard>): SkillCard? = if (player.ref.guest) {
        cards.firstOrNull { it.guestKey == GuestKey.of(player.displayName) }
    } else {
        cards.firstOrNull { it.userId == player.ref.memberId }
    }

    private fun save(group: TeamsGroup, player: StoredDrawPlayer, change: CardChange) {
        if (player.ref.guest) {
            val key = GuestKey.of(player.displayName)
            val current = repository.guestCard(group.id, key)
            repository.saveGuestCard(group.id, key, current?.guestName ?: player.displayName, current?.guestGender ?: player.gender, change)
        } else if (repository.isActiveMember(group.id, player.ref.memberId)) {
            repository.saveMemberCard(group.id, player.ref.memberId, change)
        }
    }

    private fun owner(actorId: UUID, groupId: UUID): TeamsGroup? =
        repository.group(actorId, groupId)?.takeIf { it.role == GroupRole.OWNER && it.court }

    private fun denial(actorId: UUID, groupId: UUID): TeamFeedbackResult<Nothing> {
        val group = repository.group(actorId, groupId)
        return if (group?.role != null && group.court) TeamFeedbackResult.Forbidden else TeamFeedbackResult.Hidden
    }

    companion object {
        /** A pergunta vale por 7 dias depois do fim do jogo (cartão da Início e resposta). */
        val WINDOW: Duration = Duration.ofDays(7)
    }
}
