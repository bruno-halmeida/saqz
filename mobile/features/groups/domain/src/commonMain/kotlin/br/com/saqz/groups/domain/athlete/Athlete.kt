package br.com.saqz.groups.domain.athlete

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzError
import br.com.saqz.domain.SaqzResult
import br.com.saqz.domain.ValidationDetails
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.group.GroupModality
import br.com.saqz.groups.domain.group.GroupRole

enum class AthletePosition { LIBERO, PONTA, CENTRAL, OPOSTO, LEVANTADOR }

enum class AthleteLevel { INICIANTE, INTERMEDIARIO, AVANCADO }

enum class AthletePreferredSide { DIREITA, ESQUERDA, TANTO_FAZ }

enum class AthleteMembershipType { MENSALISTA, AVULSO }

/** Gênero no grupo (SORT-001): só reparte as mulheres no sorteio do grupo misto; o app nunca deduz pelo nome. */
enum class AthleteGender { FEMALE, MALE }

enum class AthleteFinancialStatus { EM_DIA, PENDENTE, DESCONHECIDO }

data class AthleteRosterEntry(
    val userId: String,
    val displayName: String,
    val phone: String?,
    val position: AthletePosition?,
    val membershipType: AthleteMembershipType,
    val active: Boolean,
    val financialStatus: AthleteFinancialStatus,
    val nickname: String? = null,
    val secondaryPosition: AthletePosition? = null,
    val level: AthleteLevel? = null,
    val preferredSide: AthletePreferredSide? = null,
    val heightCm: Int? = null,
    val monthlyFeeCents: Long? = null,
    val monthlyDueDay: Int? = null,
    /** Mensalista com isenção da mensalidade (DEB-115): continua mensalista, sem mensalidade. */
    val monthlyFeeExempt: Boolean = false,
    /** ISO-8601 vindo da API; a apresentação é dona de formatá-lo. */
    val joinedAt: String = "",
    val role: GroupRole = GroupRole.ATHLETE,
    /** Resumo da foto de perfil (MEM-006); nulo sem foto ou quando quem olha bloqueou a pessoa. */
    val photoTag: String? = null,
    /** Só dono e admins recebem (SORT-001). */
    val gender: AthleteGender? = null,
)

data class AthleteRosterFilter(
    val search: String? = null,
    val membershipType: AthleteMembershipType? = null,
    val position: AthletePosition? = null,
    val financialStatus: AthleteFinancialStatus? = null,
    val includeInactive: Boolean = false,
)

data class Athlete(
    val userId: String,
    val displayName: String,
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
    val gender: AthleteGender? = null,
)

data class UpdateAthleteCommand(
    val groupId: GroupId,
    val userId: String,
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
    /** Sempre enviado com o valor atual: o backend trata ausente como "mantém". */
    val monthlyFeeExempt: Boolean = false,
    /** Nulo não vai no corpo: o backend mantém o gênero gravado. */
    val gender: AthleteGender? = null,
)

data class UpdateOwnAthleteProfileCommand(
    val groupId: GroupId,
    val nickname: String?,
    val position: AthletePosition?,
    val secondaryPosition: AthletePosition?,
    val level: AthleteLevel?,
    val preferredSide: AthletePreferredSide?,
    val heightCm: Int?,
    /** Nulo não vai no corpo: o backend mantém o gênero gravado. */
    val gender: AthleteGender? = null,
)

/** Cadastro de atleta guardado no pedido de entrada, antes de o organizador aprovar. */
data class EntryRequestAthleteProfile(
    val nickname: String? = null,
    val position: AthletePosition? = null,
    val secondaryPosition: AthletePosition? = null,
    val level: AthleteLevel? = null,
    val preferredSide: AthletePreferredSide? = null,
    val heightCm: Int? = null,
)

/** O pedido de entrada da própria pessoa: o que ela pode ver do grupo antes de ser membro. */
data class OwnEntryRequest(
    val groupId: GroupId,
    val groupName: String,
    val modality: GroupModality?,
    val composition: GroupComposition?,
    val city: String?,
    val athleteProfile: EntryRequestAthleteProfile?,
)

data class AthleteStats(
    val games: Int,
    val attendanceRate: Int?,
    val absences: Int,
    /** PRES-016: "faltou sem avisar"; só o gestor recebe (nulo para o atleta). */
    val noShows: Int? = null,
)

data class OwnAthleteMembership(
    val groupId: GroupId,
    val groupName: String,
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
    val joinedAt: String = "",
    val gender: AthleteGender? = null,
)

data class OwnAthleteProfile(
    val userId: String,
    val displayName: String,
    val phone: String?,
    val memberships: List<OwnAthleteMembership>,
)

sealed interface AthleteError : SaqzError {
    data class Validation(val details: ValidationDetails) : AthleteError
    data class DataFailure(val error: DataError) : AthleteError
}

interface AthleteGateway {
    suspend fun roster(
        groupId: GroupId,
        filter: AthleteRosterFilter,
    ): SaqzResult<List<AthleteRosterEntry>, AthleteError>

    suspend fun updateOwnPosition(
        groupId: GroupId,
        position: AthletePosition?,
    ): SaqzResult<Athlete, AthleteError>

    /** Compatibilidade com o port do cadastro de atleta enquanto o fluxo 3j/3k evolui. */
    suspend fun updateOwnProfile(
        command: UpdateOwnAthleteProfileCommand,
    ): SaqzResult<Athlete, AthleteError> = updateOwnPosition(command.groupId, command.position)

    /**
     * Pedido de entrada pendente da pessoa neste grupo. `NotFound` também quando o backend ainda não
     * tem a rota (404/405): quem chama segue sem o cadastro, sem perder o pedido.
     */
    suspend fun ownEntryRequest(groupId: GroupId): SaqzResult<OwnEntryRequest, AthleteError> =
        SaqzResult.Failure(AthleteError.DataFailure(DataError.NotFound))

    /** Guarda o cadastro no pedido pendente; o organizador o recebe junto com a aprovação. */
    suspend fun saveEntryRequestProfile(
        command: UpdateOwnAthleteProfileCommand,
    ): SaqzResult<Unit, AthleteError> = SaqzResult.Failure(AthleteError.DataFailure(DataError.NotFound))

    suspend fun updateAthlete(command: UpdateAthleteCommand): SaqzResult<Athlete, AthleteError>

    suspend fun stats(groupId: GroupId, userId: String): SaqzResult<AthleteStats, AthleteError>

    suspend fun removeAthlete(groupId: GroupId, userId: String): SaqzResult<Unit, AthleteError>

    suspend fun ownProfile(): SaqzResult<OwnAthleteProfile, AthleteError>
}
