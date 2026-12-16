package br.com.saqz.groups.domain.group

import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzError
import br.com.saqz.domain.SaqzResult
import br.com.saqz.domain.ValidationDetails
import kotlin.jvm.JvmInline

enum class GroupRole { OWNER, ADMIN, ATHLETE }
enum class GroupModality { COURT_VOLLEYBALL, BEACH_VOLLEYBALL, FOOTVOLLEY }
enum class GroupComposition { WOMEN, MEN, MIXED }
enum class GroupLevel { BEGINNER, INTERMEDIATE, ADVANCED, MIXED_LEVELS, CUSTOM }
enum class GroupPlayStyle { SIX_ZERO, FOUR_TWO, FIVE_ONE, CUSTOM }
enum class GroupProfileStatus { COMPLETE, INCOMPLETE }
enum class GroupPrivacy { PRIVATE }
enum class GroupCurrency { BRL }
enum class GroupWeekday { MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY }
enum class PromotionMode { FIFO, MANUAL }

/** O que cobrar de quem vira mensalista depois do dia de vencimento do mês em que entrou. */
enum class MonthlyLateJoinPolicy { GROUP_DUE_DATE, JOIN_DATE, NEXT_MONTH }

/** Lista no grupo do WhatsApp: nos horários fixos (9h, 12h30, 18h) ou a cada confirmação. */
enum class AttendanceUpdatesMode { SCHEDULED, ON_CHANGE }

@JvmInline value class GroupVersionToken(val value: String)
@JvmInline value class GroupTimeZone(val id: String)

data class GroupVenue(
    val id: String? = null,
    val name: String,
    val address: String,
    val court: String? = null,
)

data class GroupRegularSlot(
    val id: String? = null,
    val weekday: GroupWeekday,
    val startTime: String,
    val durationMinutes: Int,
)

data class GroupProfile(
    val modality: GroupModality?,
    val composition: GroupComposition?,
    val description: String?,
    val city: String?,
    val level: GroupLevel?,
    val customLevel: String?,
    val playStyle: GroupPlayStyle?,
    val customPlayStyle: String?,
    val defaultVenue: GroupVenue?,
    val regularSlots: List<GroupRegularSlot>,
    val defaultCapacity: Int?,
    val defaultConfirmationLeadMinutes: Int?,
    val pixKey: String? = null,
    val pixLabel: String? = null,
    val defaultDurationMinutes: Int? = null,
)

data class GroupGameConfig(
    val mensalistaPriority: Boolean = true,
    val promotionMode: PromotionMode = PromotionMode.FIFO,
    /** Backend antigo não manda o campo: vale o de sempre, por horário. */
    val attendanceUpdatesMode: AttendanceUpdatesMode = AttendanceUpdatesMode.SCHEDULED,
    /** DEB-150: vaga do avulso só com pagamento antecipado; só vale na Escolha manual. */
    val advancePaymentRequired: Boolean = false,
)

data class GroupFinanceDefaults(
    val defaultGameFeeCents: Long?,
    val monthlyFeeCents: Long?,
    val monthlyDueDay: Int?,
    /** Nulo quando o backend não manda o campo (versão antiga): a tela esconde o seletor. */
    val monthlyLateJoinPolicy: MonthlyLateJoinPolicy? = null,
    /** DEB-146: "Sem diária" escolhido de propósito. */
    val defaultNoGameFee: Boolean = false,
    /** DEB-146: sem valor e sem a marca; é o que mostra o cartão do grupo ao gestor. */
    val gameFeeUndefined: Boolean = false,
)

data class Group(
    val id: GroupId,
    val name: String,
    val timeZone: GroupTimeZone,
    val version: Long,
    val role: GroupRole,
    val profileStatus: GroupProfileStatus = GroupProfileStatus.COMPLETE,
    val privacy: GroupPrivacy = GroupPrivacy.PRIVATE,
    val currency: GroupCurrency = GroupCurrency.BRL,
    val profile: GroupProfile? = null,
    val financeDefaults: GroupFinanceDefaults? = null,
    val gameConfig: GroupGameConfig = GroupGameConfig(),
    val entryRequiresApproval: Boolean = false,
    /** JOGO-011: o grupo já teve jogo anterior; só o gestor recebe verdadeiro. */
    val hasPastGames: Boolean = false,
    /** FIN-009: o grupo recebe pelo app; a chave Pix pessoal some para os atletas e entra o "Pagar". */
    val receivablesActive: Boolean = false,
    /** Pessoas do grupo sem ficha do sorteio. Ausente no servidor antigo. */
    val unratedTeamMemberCount: Int? = null,
) {
    constructor(
        id: String,
        name: String,
        timeZone: String,
        version: Long,
        role: GroupRole,
    ) : this(GroupId(id), name, GroupTimeZone(timeZone), version, role)

    val pendingTeamRatings: Int?
        get() = unratedTeamMemberCount?.takeIf {
            it > 0 && role != GroupRole.ATHLETE && profile?.modality == GroupModality.COURT_VOLLEYBALL
        }
}

data class VersionedGroup(val group: Group, val versionToken: GroupVersionToken)

data class GroupSetupForm(
    val name: String = "",
    val modality: GroupModality? = null,
    val composition: GroupComposition? = null,
    val description: String? = null,
    val city: String? = null,
    val level: GroupLevel? = null,
    val customLevel: String? = null,
    val playStyle: GroupPlayStyle? = null,
    val customPlayStyle: String? = null,
    val defaultVenue: GroupVenue? = null,
    val regularSlots: List<GroupRegularSlot> = emptyList(),
    val defaultCapacity: Int? = null,
    val defaultConfirmationLeadMinutes: Int? = null,
    val defaultGameFeeCents: Long? = null,
    val monthlyFeeCents: Long? = null,
    val monthlyDueDay: Int? = null,
    val mensalistaPriority: Boolean = true,
    val promotionMode: PromotionMode = PromotionMode.FIFO,
    val pixKey: String? = null,
    val pixLabel: String? = null,
    /** Nulo = não enviar (o backend mantém o que já tem). */
    val monthlyLateJoinPolicy: MonthlyLateJoinPolicy? = null,
    /** Nulo = não enviar (o backend mantém o que já tem). Só o dono troca. */
    val attendanceUpdatesMode: AttendanceUpdatesMode? = null,
    /** DEB-146: `true` = Sem diária (sem [defaultGameFeeCents]); `null` = não enviar. */
    val defaultNoGameFee: Boolean? = null,
    /** DEB-150: `null` = não enviar (o backend mantém). */
    val advancePaymentRequired: Boolean? = null,
) {
    fun cleaned(): GroupSetupForm = copy(
        name = name.trim(),
        description = description.trimmedOrNull(),
        city = city.trimmedOrNull(),
        customLevel = if (level == GroupLevel.CUSTOM) customLevel.trimmedOrNull() else null,
        playStyle = if (modality == GroupModality.COURT_VOLLEYBALL) playStyle else null,
        customPlayStyle = if (modality == GroupModality.COURT_VOLLEYBALL && playStyle == GroupPlayStyle.CUSTOM) {
            customPlayStyle.trimmedOrNull()
        } else null,
        defaultVenue = defaultVenue?.copy(
            name = defaultVenue.name.trim(),
            address = defaultVenue.address.trim(),
            court = defaultVenue.court.trimmedOrNull(),
        ),
    )
}

data class CreateGroupCommand(
    val commandKey: String,
    val name: String,
    val timeZone: GroupTimeZone,
)

data class UpdateGroupSettingsCommand(
    val groupId: GroupId,
    val versionToken: GroupVersionToken,
    val name: String,
    val timeZone: GroupTimeZone,
    val entryRequiresApproval: Boolean = false,
)

data class CreateGroupProfileCommand(
    val commandKey: String,
    val timeZone: GroupTimeZone,
    val form: GroupSetupForm,
)

data class UpdateGroupProfileCommand(
    val groupId: GroupId,
    val versionToken: GroupVersionToken,
    val form: GroupSetupForm,
)

sealed interface GroupProfileError : SaqzError {
    data class Validation(val details: ValidationDetails) : GroupProfileError
    data class Conflict(val currentVersion: GroupVersionToken? = null) : GroupProfileError
    data class DataFailure(val error: DataError) : GroupProfileError
}

interface GroupGateway {
    suspend fun create(command: CreateGroupCommand): SaqzResult<Group, GroupProfileError>
    suspend fun read(groupId: GroupId): SaqzResult<VersionedGroup, GroupProfileError>
    suspend fun update(command: UpdateGroupSettingsCommand): SaqzResult<VersionedGroup, GroupProfileError>
    suspend fun delete(groupId: GroupId): SaqzResult<Unit, GroupProfileError>
}

interface GroupProfileGateway {
    suspend fun createProfile(command: CreateGroupProfileCommand): SaqzResult<Group, GroupProfileError>
    suspend fun readProfile(groupId: GroupId): SaqzResult<VersionedGroup, GroupProfileError>
    suspend fun updateProfile(command: UpdateGroupProfileCommand): SaqzResult<VersionedGroup, GroupProfileError>
}

private fun String?.trimmedOrNull(): String? = this?.trim()?.takeIf(String::isNotEmpty)
