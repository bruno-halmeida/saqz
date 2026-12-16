package br.com.saqz.groups.application.teams

import br.com.saqz.groups.application.create.TransactionRunner
import br.com.saqz.groups.domain.AthleteLevel
import br.com.saqz.groups.domain.AthletePosition
import br.com.saqz.groups.domain.game.GameStatus
import br.com.saqz.groups.domain.teams.BalanceOptions
import br.com.saqz.groups.domain.teams.BalancePlayer
import br.com.saqz.groups.domain.teams.EffectiveSkills
import br.com.saqz.groups.domain.teams.PlayerGender
import br.com.saqz.groups.domain.teams.TeamBalancer
import java.time.Instant
import java.util.UUID

data class TeamPlayerView(
    val ref: PlayerRef,
    val displayName: String,
    val hostName: String?,
    /** Só para dono e admins; o grupo vê só os nomes (SORT-004). */
    val gender: PlayerGender? = null,
    val position: AthletePosition? = null,
    val rated: Boolean? = null,
    val strength: Double? = null,
    val late: Boolean = false,
    /** O melhor levantador do time (regra 5). */
    val setter: Boolean = false,
)

data class TeamView(val number: Int, val strength: Double?, val players: List<TeamPlayerView>)

data class DrawView(
    val id: UUID,
    val published: Boolean,
    val version: Long,
    val teamCount: Int,
    val createdAt: Instant,
    val publishedAt: Instant?,
    /** Divisões quase iguais entre as quais o acaso escolheu (só para dono e admins). */
    val candidates: Int?,
    val teams: List<TeamView>,
)

data class SetupParticipant(
    val ref: PlayerRef,
    val displayName: String,
    val hostName: String?,
    val gender: PlayerGender?,
    val position: AthletePosition?,
    val level: AthleteLevel?,
    val rated: Boolean,
    /** Está num time do sorteio que vale agora. */
    val inDraw: Boolean,
)

data class TeamSetup(
    val fiveOne: Boolean,
    val mixed: Boolean,
    /** Um time a cada 6 confirmados, no mínimo 2 (SORT-002). */
    val suggestedTeams: Int,
    /** O jogo está publicado: dá para sortear e mexer nos times. */
    val open: Boolean,
    val participants: List<SetupParticipant>,
)

data class TeamsView(
    val canManage: Boolean,
    /** Dono e admins: o sorteio que vale; o grupo: o último divulgado. */
    val draw: DrawView?,
    /** Dono e admins: o grupo vê times divulgados antes (o que vale agora pode ser um rascunho refeito). */
    val groupSeesPublished: Boolean,
    val setup: TeamSetup?,
    /** Quem chegou depois entrou neste time. */
    val lateTeam: Int? = null,
    /** Só o dono: o jogo terminou, teve times divulgados e espera "Os times ficaram equilibrados?" (SORT-005). */
    val feedbackPending: Boolean = false,
)

sealed interface TeamDrawResult {
    data class Success(val view: TeamsView) : TeamDrawResult

    data object Hidden : TeamDrawResult

    data object Forbidden : TeamDrawResult

    /** O jogo não está publicado (rascunho, cancelado ou encerrado): os times não mudam mais. */
    data object Closed : TeamDrawResult

    /** Outra pessoa mexeu nos times antes (versão diferente) ou não há sorteio para mexer. */
    data object Conflict : TeamDrawResult

    data class Invalid(val field: String) : TeamDrawResult
}

/**
 * Sortear times (SORT-002 a SORT-004). Dono e admins sorteiam a partir dos confirmados do jogo publicado, mexem à mão
 * (troca, mover, incluir quem chegou, tirar quem desistiu), sorteiam de novo (vale o último) e divulgam. O grupo vê só o
 * último sorteio divulgado, com os nomes de cada time. Todo sorteio fica gravado.
 */
class TeamDraws(
    private val transactions: TransactionRunner,
    private val repository: TeamsRepository,
    private val clock: () -> Instant,
    private val seeds: () -> Long,
    private val ids: () -> UUID = UUID::randomUUID,
) {
    fun view(actorId: UUID, groupId: UUID, gameId: UUID): TeamDrawResult {
        val group = repository.group(actorId, groupId)?.takeIf { it.role != null && it.court } ?: return TeamDrawResult.Hidden
        val game = repository.game(groupId, gameId) ?: return TeamDrawResult.Hidden
        return TeamDrawResult.Success(viewFor(group, game))
    }

    fun draw(
        actorId: UUID,
        groupId: UUID,
        gameId: UUID,
        requestId: UUID,
        teamCount: Int,
        chosen: List<PlayerRef>?,
    ): TeamDrawResult = transactions.inTransaction {
        val group = organizer(actorId, groupId) ?: return@inTransaction denial(actorId, groupId)
        val game = repository.game(groupId, gameId, lock = true) ?: return@inTransaction TeamDrawResult.Hidden
        if (repository.drawByRequest(gameId, requestId) != null) return@inTransaction TeamDrawResult.Success(viewFor(group, game))
        if (game.status != GameStatus.PUBLISHED) return@inTransaction TeamDrawResult.Closed
        val participants = repository.participants(groupId, gameId)
        val selected = if (chosen == null) participants else chosen.toSet().let { set -> participants.filter { it.ref in set } }
        val ordered = selected.sortedBy { it.ref }
        if (ordered.size < MIN_TEAMS * 2) return@inTransaction TeamDrawResult.Invalid("participants")
        if (teamCount !in MIN_TEAMS..MAX_TEAMS || ordered.size < teamCount * 2) return@inTransaction TeamDrawResult.Invalid("teamCount")
        val players = snapshot(groupId, ordered, game)
        val balance = players.map { it.balance(group, game) }
        val refs = ordered.map { it.ref }
        val avoid = repository.drawSignatures(gameId).mapNotNull { indexSignature(it, refs, teamCount) }.toSet()
        val seed = seeds() and 0xFFFFFFFFL
        val result = TeamBalancer.draw(balance, BalanceOptions(teamCount, game.fiveOne, group.mixed, seed, avoid))
        val placed = players.mapIndexed { i, p -> p.copy(team = result.teamOf[i] + 1, initialTeam = result.teamOf[i] + 1) }
        repository.insertDraw(
            StoredDraw(
                id = ids(), groupId = groupId, gameId = gameId, requestId = requestId, teamCount = teamCount, seed = seed,
                signature = refSignature(placed), candidates = result.candidates, fiveOne = game.fiveOne, mixed = group.mixed,
                current = true, createdBy = actorId, createdAt = clock(), publishedAt = null, swapCount = 0, version = 1,
                players = placed,
            ),
        )
        TeamDrawResult.Success(viewFor(group, game))
    }

    fun swap(actorId: UUID, groupId: UUID, gameId: UUID, version: Long, a: PlayerRef, b: PlayerRef): TeamDrawResult =
        mutate(actorId, groupId, gameId, version) { draw, _, _ ->
            val first = draw.activePlayers.firstOrNull { it.ref == a } ?: return@mutate Change.Invalid("a")
            val second = draw.activePlayers.firstOrNull { it.ref == b } ?: return@mutate Change.Invalid("b")
            if (first.team == second.team) return@mutate Change.Invalid("b")
            Change.Players(
                draw.players.map {
                    when (it.ref) {
                        a -> it.copy(team = second.team)
                        b -> it.copy(team = first.team)
                        else -> it
                    }
                },
            )
        }

    fun move(actorId: UUID, groupId: UUID, gameId: UUID, version: Long, ref: PlayerRef, team: Int): TeamDrawResult =
        mutate(actorId, groupId, gameId, version) { draw, _, _ ->
            val player = draw.activePlayers.firstOrNull { it.ref == ref } ?: return@mutate Change.Invalid("player")
            if (team !in 1..draw.teamCount || team == player.team) return@mutate Change.Invalid("team")
            Change.Players(draw.players.map { if (it.ref == ref) it.copy(team = team) else it })
        }

    /** Quem chegou depois entra no time que o app indica (um dos menores, sem mexer em ninguém). */
    fun addLate(actorId: UUID, groupId: UUID, gameId: UUID, version: Long, ref: PlayerRef): TeamDrawResult =
        mutate(actorId, groupId, gameId, version) { draw, game, group ->
            if (draw.activePlayers.any { it.ref == ref }) return@mutate Change.Invalid("player")
            val participant = repository.participants(groupId, gameId).firstOrNull { it.ref == ref }
                ?: return@mutate Change.Invalid("player")
            val newcomer = snapshot(groupId, listOf(participant), game).single().copy(addedLate = true)
            val active = draw.activePlayers
            val balance = (active + newcomer).map { it.balance(group, game) }
            val teamOf = active.map { it.team - 1 } + -1
            val team = TeamBalancer.placeLate(balance, teamOf, active.size, BalanceOptions(draw.teamCount, game.fiveOne, group.mixed, 0)) + 1
            val placed = newcomer.copy(team = team)
            val players = if (draw.players.any { it.ref == ref }) {
                draw.players.map { if (it.ref == ref) placed else it }
            } else {
                draw.players + placed
            }
            Change.Players(players, lateTeam = team)
        }

    fun remove(actorId: UUID, groupId: UUID, gameId: UUID, version: Long, ref: PlayerRef): TeamDrawResult =
        mutate(actorId, groupId, gameId, version) { draw, _, _ ->
            if (draw.activePlayers.none { it.ref == ref }) return@mutate Change.Invalid("player")
            val at = clock()
            Change.Players(draw.players.map { if (it.ref == ref) it.copy(removedAt = at) else it })
        }

    fun publish(actorId: UUID, groupId: UUID, gameId: UUID, version: Long): TeamDrawResult =
        mutate(actorId, groupId, gameId, version) { draw, _, _ ->
            if (draw.published) Change.None else Change.Publish
        }

    private sealed interface Change {
        data class Players(val players: List<StoredDrawPlayer>, val lateTeam: Int? = null) : Change

        data object Publish : Change

        data object None : Change

        data class Invalid(val field: String) : Change
    }

    private fun mutate(
        actorId: UUID,
        groupId: UUID,
        gameId: UUID,
        version: Long,
        apply: (StoredDraw, TeamsGame, TeamsGroup) -> Change,
    ): TeamDrawResult = transactions.inTransaction {
        val group = organizer(actorId, groupId) ?: return@inTransaction denial(actorId, groupId)
        val game = repository.game(groupId, gameId, lock = true) ?: return@inTransaction TeamDrawResult.Hidden
        if (game.status != GameStatus.PUBLISHED) return@inTransaction TeamDrawResult.Closed
        val draw = repository.currentDraw(gameId) ?: return@inTransaction TeamDrawResult.Conflict
        if (draw.version != version) return@inTransaction TeamDrawResult.Conflict
        when (val change = apply(draw, game, group)) {
            is Change.Invalid -> TeamDrawResult.Invalid(change.field)
            Change.None -> TeamDrawResult.Success(viewFor(group, game))
            Change.Publish -> if (repository.publish(draw.id, version, actorId, clock())) {
                TeamDrawResult.Success(viewFor(group, game))
            } else {
                TeamDrawResult.Conflict
            }
            is Change.Players -> if (repository.updatePlayers(draw.id, version, change.players, countsAsChange = true)) {
                TeamDrawResult.Success(viewFor(group, game).copy(lateTeam = change.lateTeam))
            } else {
                TeamDrawResult.Conflict
            }
        }
    }

    private fun viewFor(group: TeamsGroup, game: TeamsGame): TeamsView {
        val published = repository.latestPublishedDraw(game.id)
        if (!group.organizer) return TeamsView(canManage = false, draw = published?.let { athleteView(it) }, groupSeesPublished = published != null, setup = null)
        val now = clock()
        val ended = game.status == GameStatus.COMPLETED || (game.status == GameStatus.PUBLISHED && !now.isBefore(game.endsAt))
        val feedbackPending = group.role == br.com.saqz.groups.domain.GroupRole.OWNER && published != null && ended &&
            now.isBefore(game.endsAt.plus(TeamFeedback.WINDOW)) && repository.feedback(game.id) == null
        val current = repository.currentDraw(game.id)
        val inDraw = current?.activePlayers?.map { it.ref }?.toSet().orEmpty()
        val cards = repository.cards(group.id)
        val participants = repository.participants(group.id, game.id)
        val setup = TeamSetup(
            fiveOne = game.fiveOne,
            mixed = group.mixed,
            suggestedTeams = maxOf(MIN_TEAMS, participants.size / TEAM_SIZE),
            open = game.status == GameStatus.PUBLISHED,
            participants = participants.map {
                SetupParticipant(it.ref, it.displayName, it.hostName, it.gender, it.position, it.level, cardFor(it, cards)?.ratings != null, it.ref in inDraw)
            },
        )
        return TeamsView(
            canManage = true,
            draw = current?.let { organizerView(it, game, group) },
            groupSeesPublished = published != null,
            setup = setup,
            feedbackPending = feedbackPending,
        )
    }

    private fun organizerView(draw: StoredDraw, game: TeamsGame, group: TeamsGroup): DrawView {
        val active = draw.activePlayers
        val evaluation = TeamBalancer.evaluate(
            active.map { it.balance(group, game) },
            active.map { it.team - 1 },
            BalanceOptions(draw.teamCount, draw.fiveOne, draw.mixed, 0),
        )
        val setters = evaluation.teams.mapNotNull { it.bestSetter.takeIf { index -> index >= 0 } }.map { active[it].ref }.toSet()
        val teams = (1..draw.teamCount).map { number ->
            val members = active.filter { it.team == number }.sortedWith(order(draw.fiveOne))
            TeamView(
                number = number,
                strength = evaluation.teams[number - 1].takeIf { it.size > 0 }?.let { EffectiveSkills.rounded(it.overall) },
                players = members.map {
                    TeamPlayerView(
                        ref = it.ref, displayName = it.displayName, hostName = it.hostName, gender = it.gender.takeIf { draw.mixed },
                        position = it.position.takeIf { draw.fiveOne }, rated = it.rated,
                        strength = EffectiveSkills.rounded(EffectiveSkills.overall(it.skills)), late = it.addedLate, setter = it.ref in setters,
                    )
                },
            )
        }
        return DrawView(draw.id, draw.published, draw.version, draw.teamCount, draw.createdAt, draw.publishedAt, draw.candidates, teams)
    }

    /** O grupo vê os nomes de cada time e mais nada (SORT-004). */
    private fun athleteView(draw: StoredDraw): DrawView {
        val teams = (1..draw.teamCount).map { number ->
            TeamView(
                number = number,
                strength = null,
                players = draw.activePlayers.filter { it.team == number }.sortedWith(order(fiveOne = false))
                    .map { TeamPlayerView(it.ref, it.displayName, it.hostName) },
            )
        }
        return DrawView(draw.id, true, draw.version, draw.teamCount, draw.createdAt, draw.publishedAt, null, teams)
    }

    private fun snapshot(groupId: UUID, participants: List<TeamParticipant>, game: TeamsGame): List<StoredDrawPlayer> {
        val cards = repository.cards(groupId)
        val average = EffectiveSkills.groupAverage(cards.mapNotNull { it.ratings })
        return participants.map { participant ->
            val card = cardFor(participant, cards)
            StoredDrawPlayer(
                ref = participant.ref,
                team = 1,
                initialTeam = null,
                displayName = participant.displayName,
                hostName = participant.hostName,
                gender = participant.gender,
                position = participant.position.takeIf { game.fiveOne },
                rated = card?.ratings != null,
                skills = EffectiveSkills.of(card?.ratings, card?.adjustment ?: 0.0, average),
            )
        }
    }

    private fun StoredDrawPlayer.balance(group: TeamsGroup, game: TeamsGame) =
        BalancePlayer(skills, gender.takeIf { group.mixed }, position.takeIf { game.fiveOne })

    private fun organizer(actorId: UUID, groupId: UUID): TeamsGroup? =
        repository.group(actorId, groupId)?.takeIf { it.organizer && it.court }

    private fun denial(actorId: UUID, groupId: UUID): TeamDrawResult {
        val group = repository.group(actorId, groupId)
        return if (group?.role != null && group.court) TeamDrawResult.Forbidden else TeamDrawResult.Hidden
    }

    companion object {
        const val MIN_TEAMS = 2
        const val MAX_TEAMS = 12
        const val TEAM_SIZE = 6
        private val POSITION_ORDER = listOf(
            AthletePosition.LEVANTADOR, AthletePosition.OPOSTO, AthletePosition.PONTA, AthletePosition.CENTRAL, AthletePosition.LIBERO,
        )

        /** Ficha de quem está na lista: o membro pela conta, o convidado pelo nome dentro do grupo. */
        fun cardFor(participant: TeamParticipant, cards: List<SkillCard>): SkillCard? = if (participant.ref.guest) {
            val key = GuestKey.of(participant.displayName)
            cards.firstOrNull { it.guestKey == key }
        } else {
            cards.firstOrNull { it.userId == participant.ref.memberId }
        }

        /** Divisão pela identidade das pessoas: cada time com as pessoas em ordem, e os times em ordem. */
        fun refSignature(players: List<StoredDrawPlayer>): String =
            players.filter { it.active }.groupBy { it.team }.values
                .map { team -> team.map { it.ref }.sorted().joinToString(",") { it.key() } }
                .sorted().joinToString("|")

        /** A mesma divisão nos índices da lista de agora; nula se alguém não está mais na lista ou o número de times mudou. */
        fun indexSignature(signature: String, refs: List<PlayerRef>, teams: Int): String? {
            val index = refs.withIndex().associate { (i, ref) -> ref.key() to i }
            val groups = signature.split("|")
            if (groups.size != teams) return null
            val mapped = groups.map { group -> group.split(",").map { index[it] ?: return null }.sorted() }
            if (mapped.sumOf { it.size } != refs.size) return null
            return mapped.map { it.joinToString(".") }.sorted().joinToString("|")
        }

        private fun order(fiveOne: Boolean): Comparator<StoredDrawPlayer> =
            compareBy<StoredDrawPlayer> { if (fiveOne) POSITION_ORDER.indexOf(it.position).let { i -> if (i < 0) POSITION_ORDER.size else i } else 0 }
                .thenBy { it.displayName.lowercase() }
    }
}
