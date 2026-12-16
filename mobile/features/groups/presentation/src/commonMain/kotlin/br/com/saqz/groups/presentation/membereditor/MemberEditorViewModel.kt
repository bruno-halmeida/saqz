package br.com.saqz.groups.presentation.membereditor

import br.com.saqz.groups.presentation.photo.memberPhoto
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import br.com.saqz.core.common.mvi.MviViewModel
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.athlete.Athlete
import br.com.saqz.groups.domain.athlete.AthleteGateway
import br.com.saqz.groups.domain.athlete.AthleteMembershipType
import br.com.saqz.groups.domain.athlete.AthleteRosterEntry
import br.com.saqz.groups.domain.athlete.AthleteRosterFilter
import br.com.saqz.groups.domain.athlete.UpdateAthleteCommand
import br.com.saqz.groups.domain.finance.ChargeKind
import br.com.saqz.groups.domain.finance.ChargeStatus
import br.com.saqz.groups.domain.finance.OrganizerFinanceGateway
import br.com.saqz.groups.domain.group.GroupRole
import br.com.saqz.groups.domain.group.GroupTrialAccessPort
import br.com.saqz.groups.domain.membership.AssignableGroupRole
import br.com.saqz.groups.domain.membership.ChangeMembershipRoleCommand
import br.com.saqz.groups.domain.membership.GroupMembershipGateway
import br.com.saqz.groups.domain.membership.isExpectedRosterAccessFailure
import br.com.saqz.groups.domain.group.GroupGateway
import br.com.saqz.groups.presentation.GroupUiError
import br.com.saqz.groups.presentation.toUiError
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class MemberEditorViewModel(
    private val groupId: String,
    private val userId: String,
    private val savedState: SavedStateHandle,
    private val athleteGateway: AthleteGateway,
    private val membershipGateway: GroupMembershipGateway,
    private val groupGateway: GroupGateway,
    private val trialAccess: GroupTrialAccessPort? = null,
    private val organizerFinanceGateway: OrganizerFinanceGateway? = null,
) : MviViewModel<MemberEditorState, MemberEditorIntent, MemberEditorEffect>(
    MemberEditorState().restoreDraft(savedState),
) {
    private var generation = 0
    private var member: AthleteRosterEntry? = null

    init {
        load()
    }

    override fun handleIntent(intent: MemberEditorIntent) {
        when (intent) {
            MemberEditorIntent.Retry -> load()
            is MemberEditorIntent.NicknameChanged -> {
                savedState[KEY_NICKNAME] = intent.value
                update { it.copy(nickname = intent.value, error = null) }
            }
            is MemberEditorIntent.PositionSelected -> selectPosition(intent)
            is MemberEditorIntent.SecondaryPositionSelected -> {
                savedState[KEY_SECONDARY_POSITION] = intent.value?.name
                update { it.copy(secondaryPosition = intent.value, error = null) }
            }
            is MemberEditorTeamsIntent -> handleTeams(intent)
            is MemberEditorIntent.LevelSelected -> {
                savedState[KEY_LEVEL] = intent.value?.name
                update { it.copy(level = intent.value, error = null) }
            }
            is MemberEditorIntent.PreferredSideSelected -> {
                savedState[KEY_PREFERRED_SIDE] = intent.value?.name
                update { it.copy(preferredSide = intent.value, error = null) }
            }
            is MemberEditorIntent.HeightSelected -> {
                savedState[KEY_HEIGHT] = intent.value
                update { it.copy(heightCm = intent.value, heightError = false, error = null) }
            }
            is MemberEditorIntent.MembershipSelected -> selectMembership(intent.value)
            MemberEditorIntent.OpenBilling, MemberEditorIntent.OpenRemove -> openSheet(intent)
            is MemberEditorIntent.BillingAmountChanged -> {
                savedState[KEY_BILLING_AMOUNT] = intent.value
                update { it.copy(billingAmountText = intent.value, error = null) }
            }
            is MemberEditorIntent.BillingDueDaySelected -> {
                savedState[KEY_BILLING_DUE_DAY] = intent.value
                update { it.copy(billingDueDay = intent.value, error = null) }
            }
            MemberEditorIntent.SaveBilling -> saveBilling()
            is MemberEditorIntent.AdminChanged -> changeRole(intent.value)
            is MemberEditorExemptionIntent -> handleExemption(intent)
            MemberEditorIntent.Save -> save()
            MemberEditorIntent.ConfirmRemove -> remove()
            MemberEditorIntent.DismissBilling,
            MemberEditorIntent.DismissRemove,
            MemberEditorIntent.DismissSubscriptionRequired,
            -> dismissSheet(intent)
        }
    }

    private fun openSheet(intent: MemberEditorIntent) = if (intent == MemberEditorIntent.OpenBilling) openBilling() else openRemove()

    private fun handleTeams(intent: MemberEditorTeamsIntent) = when (intent) {
        is MemberEditorIntent.GenderSelected -> update { it.copy(gender = intent.value, error = null) }
        MemberEditorIntent.OpenSkillCard -> if (state.value.isCourt) emit(MemberEditorEffect.OpenSkillCard(state.value.isMixed)) else Unit
    }

    /** As folhas que a tela abre por cima do formulário fecham da mesma forma: baixando a bandeira. */
    private fun dismissSheet(intent: MemberEditorIntent) = update {
        when (intent) {
            MemberEditorIntent.DismissBilling -> it.copy(billingSheetOpen = false)
            MemberEditorIntent.DismissRemove -> it.copy(removeSheetOpen = false)
            else -> it.copy(subscriptionRequired = false)
        }
    }

    private fun selectPosition(intent: MemberEditorIntent.PositionSelected) {
        val secondary = state.value.secondaryPosition.takeUnless { it == intent.value }
        savedState[KEY_POSITION] = intent.value?.name
        savedState[KEY_SECONDARY_POSITION] = secondary?.name
        update { it.copy(position = intent.value, secondaryPosition = secondary, error = null) }
    }

    private fun openRemove() {
        if (state.value.canRemove) update { it.copy(removeSheetOpen = true) }
    }

    private fun load() {
        val requestGeneration = nextGeneration()
        update { it.copy(isLoading = true, loadFailed = false, error = null, operation = null) }
        viewModelScope.launch {
            val group = when (val result = groupGateway.read(GroupId(groupId))) {
                is SaqzResult.Failure -> return@launch showLoadFailure(requestGeneration, result.error.toUiError())
                is SaqzResult.Success -> result.value.group
            }
            if (requestGeneration != generation) return@launch

            val roster = when (val result = athleteGateway.roster(GroupId(groupId), AthleteRosterFilter(includeInactive = true))) {
                is SaqzResult.Failure -> return@launch showLoadFailure(requestGeneration, result.error.toUiError())
                is SaqzResult.Success -> result.value
            }
            val entry = roster.firstOrNull { it.userId == userId }
                ?: return@launch showLoadFailure(requestGeneration, GroupUiError.NotFound)
            if (requestGeneration != generation) return@launch

            val stats = when (val result = athleteGateway.stats(GroupId(groupId), userId)) {
                is SaqzResult.Failure -> return@launch showLoadFailure(requestGeneration, result.error.toUiError())
                is SaqzResult.Success -> result.value
            }
            if (requestGeneration != generation) return@launch

            val listedRole = when (val result = membershipGateway.listMemberships(GroupId(groupId))) {
                is SaqzResult.Failure -> {
                    if (!result.error.isExpectedRosterAccessFailure()) {
                        return@launch showLoadFailure(requestGeneration, result.error.toUiError())
                    }
                    null
                }
                is SaqzResult.Success -> result.value.firstOrNull { it.userId == userId }?.role
            }
            if (requestGeneration != generation) return@launch
            val role = listedRole ?: entry.role

            // Só avisa a troca de tipo: se o financeiro não carregar, a tela abre sem o aviso.
            val hasPendingMonthly = entry.membershipType == AthleteMembershipType.MENSALISTA &&
                organizerFinanceGateway.hasPendingMonthlyCharge(groupId, userId)
            if (requestGeneration != generation) return@launch

            applyLoadedMember(group, entry, stats, role, hasPendingMonthly)
        }
    }

    private fun applyLoadedMember(
        group: br.com.saqz.groups.domain.group.Group,
        entry: AthleteRosterEntry,
        stats: br.com.saqz.groups.domain.athlete.AthleteStats,
        role: GroupRole,
        hasPendingMonthly: Boolean,
    ) {
        member = entry
        val defaultFee = group.financeDefaults?.monthlyFeeCents
        val defaultDueDay = group.financeDefaults?.monthlyDueDay
        val currentFee = entry.monthlyFeeCents ?: defaultFee
        val currentDueDay = entry.monthlyDueDay ?: defaultDueDay ?: DEFAULT_DUE_DAY
        update {
            it.copy(
                isLoading = false,
                loadFailed = false,
                error = null,
                name = entry.nickname?.takeIf(String::isNotBlank) ?: entry.displayName,
                photo = memberPhoto(groupId, userId, entry.photoTag),
                displayName = entry.displayName,
                nickname = entry.nickname.orEmpty(),
                joinedAtLabel = joinedAtMonth(entry.joinedAt),
                games = stats.games,
                attendanceRate = stats.attendanceRate,
                absences = stats.absences,
                modality = group.profile?.modality,
                composition = group.profile?.composition,
                position = entry.position,
                secondaryPosition = entry.secondaryPosition,
                level = entry.level,
                preferredSide = entry.preferredSide,
                heightCm = entry.heightCm,
                gender = entry.gender,
                membershipType = entry.membershipType,
                persistedMembershipType = entry.membershipType,
                hasPendingMonthly = hasPendingMonthly,
                active = entry.active,
                monthlyFeeOverrideCents = entry.monthlyFeeCents,
                monthlyDueDayOverride = entry.monthlyDueDay,
                monthlyFeeExempt = entry.monthlyFeeExempt,
                defaultMonthlyFeeCents = defaultFee,
                defaultMonthlyDueDay = defaultDueDay,
                billingAmountText = formatCents(currentFee),
                billingDueDay = currentDueDay,
                role = role,
                canManageRoles = group.role == GroupRole.OWNER,
            ).restoreDraft(savedState)
        }
    }

    private fun selectMembership(value: AthleteMembershipType) {
        if (state.value.operation != null) return
        savedState[KEY_MEMBERSHIP] = value.name
        update { it.copy(membershipType = value, error = null) }
        if (value == AthleteMembershipType.MENSALISTA) openBilling()
    }

    private fun openBilling() {
        val current = state.value
        if (current.operation != null) return
        update {
            it.copy(
                billingSheetOpen = true,
                billingAmountText = current.billingAmountText.ifBlank { formatCents(current.effectiveMonthlyFeeCents) },
                billingDueDay = if (current.billingAmountText.isBlank()) {
                    current.effectiveMonthlyDueDay ?: DEFAULT_DUE_DAY
                } else {
                    current.billingDueDay
                },
            )
        }
    }

    private fun saveBilling() {
        val current = state.value
        val amount = parseCents(current.billingAmountText)
        if (amount == null || amount <= 0L) {
            update { it.copy(error = GroupUiError.Validation) }
            return
        }
        val persisted = member ?: return
        patch(
            operation = MemberEditorOperation.Billing,
            command = persisted.toBillingUpdateCommand(
                groupId = groupId,
                membershipType = AthleteMembershipType.MENSALISTA,
                monthlyFeeCents = amount,
                monthlyDueDay = current.billingDueDay,
            ),
        )
    }

    private fun handleExemption(intent: MemberEditorExemptionIntent) = when (intent) {
        is MemberEditorIntent.ExemptionChanged -> changeExemption(intent.value)
        MemberEditorIntent.ConfirmExemption -> saveExemption(true)
        MemberEditorIntent.DismissExemption -> update { it.copy(exemptionConfirmOpen = false) }
    }

    private fun changeExemption(value: Boolean) {
        val current = state.value
        if (!current.showsExemption || current.operation != null || value == current.monthlyFeeExempt) return
        if (value) update { it.copy(exemptionConfirmOpen = true, error = null) } else saveExemption(false)
    }

    /** Grava só a isenção sobre o membro gravado, como o "Alterar cobrança": o rascunho do formulário fica. */
    private fun saveExemption(value: Boolean) {
        val persisted = member ?: return
        if (persisted.membershipType != AthleteMembershipType.MENSALISTA) return
        patch(
            operation = MemberEditorOperation.Exemption,
            command = persisted.toBillingUpdateCommand(
                groupId = groupId,
                membershipType = persisted.membershipType,
                monthlyFeeCents = persisted.monthlyFeeCents,
                monthlyDueDay = persisted.monthlyDueDay,
            ).copy(monthlyFeeExempt = value),
        )
    }

    private fun save() {
        val current = state.value
        // O seletor só entrega 1,00 m a 2,50 m; sobra a altura antiga carregada do servidor fora da faixa.
        if (current.heightCm != null && current.heightCm !in MIN_HEIGHT_CM..MAX_HEIGHT_CM) {
            update { it.copy(heightError = true) }
            return
        }
        patch(MemberEditorOperation.Save, current.toUpdateCommand(groupId, userId))
    }

    private fun patch(operation: MemberEditorOperation, command: UpdateAthleteCommand) {
        if (state.value.operation != null) return
        val requestGeneration = nextGeneration()
        update { it.copy(operation = operation, error = null) }
        viewModelScope.launch {
            when (val result = athleteGateway.updateAthlete(command)) {
                is SaqzResult.Failure -> {
                    if (requestGeneration != generation) return@launch
                    showOperationFailure(result.error.toUiError())
                }
                is SaqzResult.Success -> {
                    if (requestGeneration != generation) return@launch
                    applyAthlete(result.value, operation)
                }
            }
        }
    }

    private fun applyAthlete(athlete: Athlete, operation: MemberEditorOperation) {
        member = member?.copy(
            nickname = athlete.nickname,
            position = athlete.position,
            secondaryPosition = athlete.secondaryPosition,
            level = athlete.level,
            preferredSide = athlete.preferredSide,
            heightCm = athlete.heightCm,
            membershipType = athlete.membershipType,
            active = athlete.active,
            monthlyFeeCents = athlete.monthlyFeeCents,
            monthlyDueDay = athlete.monthlyDueDay,
            monthlyFeeExempt = athlete.monthlyFeeExempt,
        )
        update {
            if (operation == MemberEditorOperation.Exemption) {
                it.copy(
                    operation = null,
                    error = null,
                    monthlyFeeExempt = athlete.monthlyFeeExempt,
                    exemptionConfirmOpen = false,
                )
            } else if (operation == MemberEditorOperation.Billing) {
                it.copy(
                    operation = null,
                    error = null,
                    membershipType = athlete.membershipType,
                    persistedMembershipType = athlete.membershipType,
                    monthlyFeeOverrideCents = athlete.monthlyFeeCents,
                    monthlyDueDayOverride = athlete.monthlyDueDay,
                    monthlyFeeExempt = athlete.monthlyFeeExempt,
                    billingSheetOpen = false,
                )
            } else {
                it.copy(
                    operation = null,
                    error = null,
                    name = athlete.nickname?.takeIf(String::isNotBlank) ?: it.displayName,
                    nickname = athlete.nickname.orEmpty(),
                    position = athlete.position,
                    secondaryPosition = athlete.secondaryPosition,
                    level = athlete.level,
                    preferredSide = athlete.preferredSide,
                    heightCm = athlete.heightCm,
                    gender = athlete.gender ?: it.gender,
                    membershipType = athlete.membershipType,
                    persistedMembershipType = athlete.membershipType,
                    active = athlete.active,
                    monthlyFeeOverrideCents = athlete.monthlyFeeCents,
                    monthlyDueDayOverride = athlete.monthlyDueDay,
                    monthlyFeeExempt = athlete.monthlyFeeExempt,
                    billingSheetOpen = it.billingSheetOpen,
                )
            }
        }
        if (operation == MemberEditorOperation.Save) emit(MemberEditorEffect.Close)
        if (operation == MemberEditorOperation.Save) clearDraft()
    }

    private fun changeRole(admin: Boolean) {
        val current = state.value
        if (current.isOwner || !current.canManageRoles || current.operation != null) return
        val requestGeneration = nextGeneration()
        update { it.copy(operation = MemberEditorOperation.Role, error = null) }
        viewModelScope.launch {
            val requestedRole = if (admin) AssignableGroupRole.ADMIN else AssignableGroupRole.ATHLETE
            when (val result = membershipGateway.changeRole(
                ChangeMembershipRoleCommand(GroupId(groupId), userId, requestedRole),
            )) {
                is SaqzResult.Failure -> {
                    if (requestGeneration != generation) return@launch
                    showOperationFailure(result.error.toUiError())
                }
                is SaqzResult.Success -> {
                    if (requestGeneration != generation) return@launch
                    update { it.copy(operation = null, role = result.value.role, error = null) }
                }
            }
        }
    }

    private fun remove() {
        if (!state.value.canRemove || state.value.operation != null) return
        val requestGeneration = nextGeneration()
        update { it.copy(operation = MemberEditorOperation.Remove, error = null) }
        viewModelScope.launch {
            when (val result = athleteGateway.removeAthlete(GroupId(groupId), userId)) {
                is SaqzResult.Failure -> {
                    if (requestGeneration != generation) return@launch
                    showOperationFailure(result.error.toUiError())
                }
                is SaqzResult.Success -> {
                    if (requestGeneration != generation) return@launch
                    update { it.copy(operation = null, removeSheetOpen = false, error = null) }
                    emit(MemberEditorEffect.Removed)
                }
            }
        }
    }

    /**
     * Gravar, trocar papel ou remover que falha não derruba a tela. Sem plano ativo "tentar de novo"
     * nunca resolve (e o aviso do topo some da vista quando a tela está rolada, deixando o toggle
     * voltar calado): a folha da assinatura abre, como na lista de membros. O resto vira o aviso.
     */
    private fun showOperationFailure(error: GroupUiError) {
        if (error != GroupUiError.SubscriptionRequired) {
            update { it.copy(operation = null, error = error) }
            return
        }
        update { it.copy(operation = null, error = null) }
        viewModelScope.launch {
            val trialEnded = trialAccess?.read(GroupId(groupId))?.trialEnded == true
            update { it.copy(subscriptionRequired = true, trialEnded = trialEnded) }
        }
    }

    private fun showLoadFailure(requestGeneration: Int, error: GroupUiError) {
        if (requestGeneration != generation) return
        update { it.copy(isLoading = false, loadFailed = true, error = error) }
    }

    private fun nextGeneration(): Int {
        generation += 1
        return generation
    }

    private fun clearDraft() {
        listOf(
            KEY_NICKNAME,
            KEY_POSITION,
            KEY_SECONDARY_POSITION,
            KEY_LEVEL,
            KEY_PREFERRED_SIDE,
            KEY_HEIGHT,
            KEY_MEMBERSHIP,
            KEY_BILLING_AMOUNT,
            KEY_BILLING_DUE_DAY,
        ).forEach { key -> savedState.remove<Any>(key) }
    }

    private companion object {
        const val DEFAULT_DUE_DAY = 10
    }
}

private fun MemberEditorState.toUpdateCommand(groupId: String, userId: String) = UpdateAthleteCommand(
    groupId = GroupId(groupId),
    userId = userId,
    position = position,
    membershipType = membershipType,
    active = active,
    nickname = nickname.trim().takeIf(String::isNotEmpty),
    secondaryPosition = secondaryPosition.takeUnless { it == position },
    level = level,
    preferredSide = preferredSide,
    heightCm = heightCm,
    monthlyFeeCents = monthlyFeeOverrideCents,
    monthlyDueDay = monthlyDueDayOverride,
    // Avulso não tem isenção; o backend zera de qualquer forma.
    monthlyFeeExempt = monthlyFeeExempt && membershipType == AthleteMembershipType.MENSALISTA,
    // Só no misto; nulo não vai no corpo e o backend mantém o gravado (SORT-001).
    gender = gender.takeIf { composition == br.com.saqz.groups.domain.group.GroupComposition.MIXED },
)

private fun AthleteRosterEntry.toBillingUpdateCommand(
    groupId: String,
    membershipType: AthleteMembershipType,
    monthlyFeeCents: Long?,
    monthlyDueDay: Int?,
) = UpdateAthleteCommand(
    groupId = GroupId(groupId),
    userId = userId,
    position = position,
    membershipType = membershipType,
    active = active,
    nickname = nickname,
    secondaryPosition = secondaryPosition,
    level = level,
    preferredSide = preferredSide,
    heightCm = heightCm,
    monthlyFeeCents = monthlyFeeCents,
    monthlyDueDay = monthlyDueDay,
    monthlyFeeExempt = monthlyFeeExempt && membershipType == AthleteMembershipType.MENSALISTA,
)

private fun MemberEditorState.restoreDraft(savedState: SavedStateHandle): MemberEditorState {
    val restoredMembership = savedState.get<String>(KEY_MEMBERSHIP).toEnumOrNull<AthleteMembershipType>()
    return copy(
        nickname = savedState.get<String>(KEY_NICKNAME) ?: nickname,
        position = savedState.restoreNullableEnum(KEY_POSITION, position),
        secondaryPosition = savedState.restoreNullableEnum(KEY_SECONDARY_POSITION, secondaryPosition),
        level = savedState.restoreNullableEnum(KEY_LEVEL, level),
        preferredSide = savedState.restoreNullableEnum(KEY_PREFERRED_SIDE, preferredSide),
        heightCm = if (savedState.contains(KEY_HEIGHT)) savedState.get<Int>(KEY_HEIGHT) else heightCm,
        membershipType = if (savedState.contains(KEY_MEMBERSHIP)) restoredMembership ?: membershipType else membershipType,
        billingAmountText = savedState.get<String>(KEY_BILLING_AMOUNT) ?: billingAmountText,
        billingDueDay = savedState.get<Int>(KEY_BILLING_DUE_DAY) ?: billingDueDay,
    )
}

private inline fun <reified T : Enum<T>> SavedStateHandle.restoreNullableEnum(
    key: String,
    fallback: T?,
): T? = if (contains(key)) get<String>(key).toEnumOrNull() else fallback

private inline fun <reified T : Enum<T>> String?.toEnumOrNull(): T? =
    this?.let { runCatching { enumValueOf<T>(it) }.getOrNull() }

private val MONTH_NAMES = listOf(
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
)

private const val KEY_NICKNAME = "member-editor-nickname"
private const val KEY_POSITION = "member-editor-position"
private const val KEY_SECONDARY_POSITION = "member-editor-secondary-position"
private const val KEY_LEVEL = "member-editor-level"
private const val KEY_PREFERRED_SIDE = "member-editor-preferred-side"
private const val KEY_HEIGHT = "member-editor-height"
private const val MIN_HEIGHT_CM = 100
private const val MAX_HEIGHT_CM = 250
private const val KEY_MEMBERSHIP = "member-editor-membership"
private const val KEY_BILLING_AMOUNT = "member-editor-billing-amount"
private const val KEY_BILLING_DUE_DAY = "member-editor-billing-due-day"

/** Sem a leitura do financeiro (ou sem o port) não há como saber: segue como se não houvesse pendência. */
private suspend fun OrganizerFinanceGateway?.hasPendingMonthlyCharge(groupId: String, userId: String): Boolean {
    val gateway = this ?: return false
    return when (val result = gateway.charges(GroupId(groupId))) {
        is SaqzResult.Failure -> false
        is SaqzResult.Success -> result.value.charges.any {
            it.memberId == userId && it.kind == ChargeKind.Monthly && it.status == ChargeStatus.Pending
        }
    }
}

private fun joinedAtMonth(joinedAt: String): String {
    val month = runCatching {
        Instant.parse(joinedAt).toLocalDateTime(TimeZone.UTC).month.ordinal + 1
    }.getOrNull() ?: return ""
    return MONTH_NAMES[month - 1]
}

private fun formatCents(cents: Long?): String {
    if (cents == null) return ""
    val reais = cents / 100
    val centavos = (cents % 100).toString().padStart(2, '0')
    return "$reais,$centavos"
}

private fun parseCents(value: String): Long? {
    val normalized = value.trim().removePrefix("R$").replace(" ", "")
    if (normalized.isEmpty()) return null
    val parts = normalized.replace('.', ',').split(',')
    if (parts.size > 2 || parts.any { it.isEmpty() }) return null
    val reais = parts[0].toLongOrNull() ?: return null
    val fraction = parts.getOrNull(1)
    val centavos = when {
        fraction == null -> 0L
        fraction.length > 2 -> null
        else -> fraction.padEnd(2, '0').toLongOrNull()
    }
    return centavos?.let { reais * 100 + it }
}
