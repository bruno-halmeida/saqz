package br.com.saqz.groups.application.home

import br.com.saqz.groups.domain.AthleteMembershipType
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.attendance.AttendanceStatus
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

data class HomeMemberGroup(
    val id: UUID,
    val name: String,
    val role: GroupRole,
    val memberCount: Int,
    val gamesPlayed: Int,
    /** Versão da foto do grupo; nula sem foto. */
    val photoVersion: Long? = null,
    /** SORT-001: só quem organiza um grupo de vôlei de quadra vê quantos membros ativos estão sem ficha. */
    val unratedTeamMemberCount: Int? = null,
)

data class HomeRosterMember(
    val displayName: String,
    val waitlistPosition: Long?,
    /** Nulo para convidado sem conta. */
    val userId: UUID? = null,
)

data class HomeRosterPreview(
    val confirmed: List<HomeRosterMember>,
    val waitlisted: List<HomeRosterMember>,
)

data class HomeOwnAttendance(
    val status: AttendanceStatus,
    val waitlistPosition: Long?,
)

data class HomeNextGame(
    val groupId: UUID,
    val groupName: String,
    val gameId: UUID,
    val local: String,
    val zoneId: String,
    val startsAt: Instant,
    val confirmationDeadline: Instant,
    val capacity: Int,
    val confirmedCount: Int,
    val declinedCount: Int,
    val pendingCount: Int,
    val waitlistCount: Int,
    val ownAttendance: HomeOwnAttendance?,
    val membershipType: AthleteMembershipType,
    val mensalistaPriority: Boolean,
    val rosterPreview: HomeRosterPreview,
    val promotionMode: br.com.saqz.groups.domain.group.PromotionMode = br.com.saqz.groups.domain.group.PromotionMode.FIFO,
)

/** Um jogo depois do hero (até 3, todos os grupos), só com o que a linha da Home mostra. */
data class HomeUpcomingGame(
    val groupId: UUID,
    val groupName: String,
    val gameId: UUID,
    val zoneId: String,
    val startsAt: Instant,
    val confirmationDeadline: Instant,
    val capacity: Int,
    val confirmedCount: Int,
    /** `null` = o usuário ainda não respondeu. */
    val ownStatus: AttendanceStatus?,
)

data class HomeLastCompletedGame(
    val groupId: UUID,
    val groupName: String,
    val gameId: UUID,
    val zoneId: String,
    val startsAt: Instant,
    val confirmedCount: Int,
    val ownPlayed: Boolean,
)

/** Pedido de entrada do próprio usuário ainda sem resposta do organizador. */
data class HomePendingEntryRequest(
    val groupId: UUID,
    val groupName: String,
    val requestedAt: Instant,
)

data class HomeMemberReadModel(
    val nextGame: HomeNextGame?,
    val lastCompletedGame: HomeLastCompletedGame?,
    val groups: List<HomeMemberGroup>,
    val upcomingGames: List<HomeUpcomingGame> = emptyList(),
    val pendingEntryRequests: List<HomePendingEntryRequest> = emptyList(),
)

data class HomeMonthlyCharges(
    val count: Int,
    val totalCents: Long,
    val billingMonth: YearMonth,
)

data class HomeGameToSettle(
    val gameId: UUID,
    val startsAt: Instant,
    val zoneId: String,
    val pendingCount: Int,
    val totalCents: Long,
)

/** O jogo cancelado mais antigo com cobrança a revisar (DEB-059) e quantos jogos assim o grupo tem. */
data class HomeGameToReview(
    val gameId: UUID,
    val startsAt: Instant,
    val zoneId: String,
    val reviewCount: Int,
    val gameCount: Int,
)

data class HomeAdminGroup(
    val id: UUID,
    val name: String,
    val entryRequestCount: Int,
    val monthlyCharges: HomeMonthlyCharges,
    val gameToSettle: HomeGameToSettle?,
    val gameToReview: HomeGameToReview? = null,
)

data class HomeAdminReadModel(
    val groups: List<HomeAdminGroup>,
)

/** Competência da cobrança pendente mais antiga do usuário no grupo. */
sealed interface HomeOwnChargeOldest {
    val dueDate: LocalDate

    data class Monthly(val month: YearMonth, override val dueDate: LocalDate) : HomeOwnChargeOldest

    data class Game(
        val gameId: UUID,
        val startsAt: Instant,
        val zoneId: String,
        override val dueDate: LocalDate,
        val guestDisplayName: String? = null,
    ) : HomeOwnChargeOldest
}

data class HomeOwnChargeGroup(
    val groupId: UUID,
    val groupName: String,
    val count: Int,
    val totalCents: Long,
    val nextDueDate: LocalDate,
    val overdue: Boolean,
    val pixKey: String?,
    val pixLabel: String?,
    val oldest: HomeOwnChargeOldest,
)

data class HomeOwnChargesReadModel(
    val groupCount: Int,
    val totalCents: Long,
    val groups: List<HomeOwnChargeGroup>,
)

data class HomeReadModel(
    val member: HomeMemberReadModel,
    val admin: HomeAdminReadModel?,
    val ownCharges: HomeOwnChargesReadModel? = null,
)

interface HomeRepository {
    /** [today] é a data no fuso de cobrança: dele saem a competência corrente e o "vencida". */
    fun find(actorId: UUID, now: Instant, today: LocalDate): HomeReadModel
}

class HomeQuery(
    private val repository: HomeRepository,
    private val clock: Clock,
    private val zoneId: ZoneId,
) {
    fun execute(actorId: UUID): HomeReadModel {
        val now = Instant.now(clock)
        return repository.find(actorId, now, now.atZone(zoneId).toLocalDate())
    }
}
