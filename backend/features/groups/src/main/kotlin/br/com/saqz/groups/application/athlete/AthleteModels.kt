package br.com.saqz.groups.application.athlete

import br.com.saqz.groups.domain.AccessName
import br.com.saqz.groups.domain.AthleteMembershipType
import br.com.saqz.groups.domain.AthleteLevel
import br.com.saqz.groups.domain.AthletePosition
import br.com.saqz.groups.domain.AthletePreferredSide
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.teams.PlayerGender
import java.time.Instant
import java.util.UUID

data class AthleteMembership(
    val userId: UUID,
    val displayName: AccessName,
    val role: GroupRole,
    val position: AthletePosition?,
    val membershipType: AthleteMembershipType,
    val active: Boolean,
    val nickname: String? = null,
    val secondaryPosition: AthletePosition? = null,
    val level: AthleteLevel? = null,
    val preferredSide: AthletePreferredSide? = null,
    val heightCm: Int? = null,
    val monthlyFeeCents: Long? = null,
    val monthlyDueDay: Int? = null,
    val monthlyFeeExempt: Boolean = false,
    /** Gênero no grupo (SORT-001): só reparte as mulheres no sorteio do grupo misto. */
    val gender: PlayerGender? = null,
)

/** Gênero vindo do app: nulo mantém o atual (os apps das lojas não mandam), [Clear] apaga. */
sealed interface GenderUpdate {
    data class Set(val gender: PlayerGender) : GenderUpdate

    data object Clear : GenderUpdate
}

data class UpdateAthleteCommand(
    val groupId: UUID,
    val userId: UUID,
    val position: AthletePosition?,
    val membershipType: AthleteMembershipType,
    val active: Boolean,
    val nickname: String? = null,
    val secondaryPosition: AthletePosition? = null,
    val level: AthleteLevel? = null,
    val preferredSide: AthletePreferredSide? = null,
    val heightCm: Int? = null,
    val monthlyFeeCents: Long? = null,
    val monthlyDueDay: Int? = null,
    // Nulo mantém o valor atual: os apps das lojas não mandam o campo e não podem apagar a isenção (DEB-115).
    val monthlyFeeExempt: Boolean? = null,
    val gender: GenderUpdate? = null,
)

data class UpdateOwnAthleteProfileCommand(
    val groupId: UUID,
    val userId: UUID,
    val nickname: String?,
    val position: AthletePosition?,
    val secondaryPosition: AthletePosition?,
    val level: AthleteLevel?,
    val preferredSide: AthletePreferredSide?,
    val heightCm: Int?,
    val gender: GenderUpdate? = null,
)

sealed interface UpdateOwnAthleteProfileResult {
    data class Success(val athlete: AthleteMembership) : UpdateOwnAthleteProfileResult

    data object GroupNotFound : UpdateOwnAthleteProfileResult

    data class Invalid(val fieldErrors: Map<String, List<String>>) : UpdateOwnAthleteProfileResult
}

sealed interface UpdateAthleteResult {
    data class Success(val athlete: AthleteMembership) : UpdateAthleteResult

    data object GroupNotFound : UpdateAthleteResult

    data object AccessForbidden : UpdateAthleteResult

    data class Invalid(val fieldErrors: Map<String, List<String>>) : UpdateAthleteResult
}

sealed interface RemoveAthleteResult {
    data object Success : RemoveAthleteResult

    data object GroupNotFound : RemoveAthleteResult

    data object AccessForbidden : RemoveAthleteResult

    data object OwnerImmutable : RemoveAthleteResult
}

enum class FinancialStatus {
    EM_DIA,
    PENDENTE,
    DESCONHECIDO,
}

data class AthleteRosterFilter(
    val search: String? = null,
    val membershipType: AthleteMembershipType? = null,
    val position: AthletePosition? = null,
    val financialStatus: FinancialStatus? = null,
    val includeInactive: Boolean = false,
)

data class AthleteRosterEntry(
    val userId: UUID,
    val displayName: AccessName,
    val phone: String?,
    val position: AthletePosition?,
    val membershipType: AthleteMembershipType,
    val active: Boolean,
    val financialStatus: FinancialStatus,
    val nickname: String? = null,
    val secondaryPosition: AthletePosition? = null,
    val level: AthleteLevel? = null,
    val preferredSide: AthletePreferredSide? = null,
    val heightCm: Int? = null,
    val monthlyFeeCents: Long? = null,
    val monthlyDueDay: Int? = null,
    val monthlyFeeExempt: Boolean = false,
    val joinedAt: Instant = Instant.EPOCH,
    val role: GroupRole = GroupRole.ATHLETE,
    val gender: PlayerGender? = null,
)

sealed interface ListAthletesResult {
    data class Success(val athletes: List<AthleteRosterEntry>) : ListAthletesResult

    data object GroupNotFound : ListAthletesResult

    data object AccessForbidden : ListAthletesResult
}

data class OwnAthleteMembership(
    val groupId: UUID,
    val groupName: AccessName,
    val role: GroupRole,
    val position: AthletePosition?,
    val membershipType: AthleteMembershipType,
    val active: Boolean,
    val nickname: String? = null,
    val secondaryPosition: AthletePosition? = null,
    val level: AthleteLevel? = null,
    val preferredSide: AthletePreferredSide? = null,
    val heightCm: Int? = null,
    val monthlyFeeCents: Long? = null,
    val monthlyDueDay: Int? = null,
    val joinedAt: Instant = Instant.EPOCH,
    /** Versão da foto do grupo; nula sem foto. */
    val photoVersion: Long? = null,
    val gender: PlayerGender? = null,
)

data class OwnAthleteProfile(
    val userId: UUID,
    val displayName: AccessName,
    val phone: String?,
    val memberships: List<OwnAthleteMembership>,
)

sealed interface GetOwnAthleteProfileResult {
    data class Success(val profile: OwnAthleteProfile) : GetOwnAthleteProfileResult

    data object NotFound : GetOwnAthleteProfileResult
}
