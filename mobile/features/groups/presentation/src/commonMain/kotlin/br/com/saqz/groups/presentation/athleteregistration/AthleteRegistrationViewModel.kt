package br.com.saqz.groups.presentation.athleteregistration

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import br.com.saqz.core.common.mvi.MviViewModel
import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.athlete.AthleteError
import br.com.saqz.groups.domain.athlete.AthleteGateway
import br.com.saqz.groups.domain.athlete.AthletePosition
import br.com.saqz.groups.domain.athlete.UpdateOwnAthleteProfileCommand
import br.com.saqz.groups.domain.group.GroupGateway
import br.com.saqz.groups.domain.group.GroupModality
import br.com.saqz.groups.presentation.GroupUiError
import br.com.saqz.groups.presentation.toUiError
import kotlinx.coroutines.launch

class AthleteRegistrationViewModel(
    private val groupId: String,
    private val savedState: SavedStateHandle,
    private val groupGateway: GroupGateway,
    private val athleteGateway: AthleteGateway,
    private val pendingRequest: Boolean = false,
) : MviViewModel<AthleteRegistrationState, AthleteRegistrationIntent, AthleteRegistrationEffect>(
    AthleteRegistrationState(isPendingRequest = pendingRequest).restoreDraft(savedState),
) {
    private var generation = 0L

    init {
        load()
    }

    override fun handleIntent(intent: AthleteRegistrationIntent) {
        when (intent) {
            AthleteRegistrationIntent.Retry -> load()
            is AthleteRegistrationIntent.NicknameChanged -> {
                savedState[KEY_NICKNAME] = intent.value
                update { it.copy(nickname = intent.value, error = null) }
            }
            is AthleteRegistrationIntent.PositionSelected -> selectPosition(intent.value)
            is AthleteRegistrationIntent.SecondaryPositionSelected -> selectSecondaryPosition(intent.value)
            is AthleteRegistrationIntent.GenderSelected -> update { it.copy(gender = intent.value, error = null) }
            is AthleteRegistrationIntent.LevelSelected -> {
                savedState[KEY_LEVEL] = intent.value.name
                update { it.copy(level = intent.value, error = null) }
            }
            is AthleteRegistrationIntent.PreferredSideSelected -> {
                savedState[KEY_SIDE] = intent.value.name
                update { it.copy(preferredSide = intent.value, error = null) }
            }
            is AthleteRegistrationIntent.HeightSelected -> {
                savedState[KEY_HEIGHT] = intent.value
                update { it.copy(heightCm = intent.value, heightError = false, error = null) }
            }
            AthleteRegistrationIntent.Save -> save()
        }
    }

    private fun load() {
        val requestGeneration = nextGeneration()
        update { it.copy(isLoading = true, loadFailed = false, error = null, isSaving = false) }
        if (pendingRequest) return loadPendingRequest(requestGeneration)
        viewModelScope.launch {
            val group = when (val result = groupGateway.read(GroupId(groupId))) {
                is SaqzResult.Failure -> return@launch showLoadFailure(requestGeneration, result.error.toUiError())
                is SaqzResult.Success -> result.value.group
            }
            if (requestGeneration != generation) return@launch

            val profile = group.profile
            val modality = profile?.modality
            if (modality == null) return@launch showLoadFailure(requestGeneration, GroupUiError.Unknown)

            val ownProfile = when (val result = athleteGateway.ownProfile()) {
                is SaqzResult.Failure -> return@launch showLoadFailure(requestGeneration, result.error.toUiError())
                is SaqzResult.Success -> result.value
            }
            if (requestGeneration != generation) return@launch

            val membership = ownProfile.memberships.firstOrNull { it.groupId == GroupId(groupId) }
                ?: return@launch showLoadFailure(requestGeneration, GroupUiError.NotFound)
            update {
                it.copy(
                    isLoading = false,
                    loadFailed = false,
                    error = null,
                    groupName = group.name,
                    modality = modality,
                    composition = profile.composition,
                    city = profile.city.orEmpty(),
                    displayName = ownProfile.displayName,
                    nickname = membership.nickname.orEmpty(),
                    position = membership.position,
                    secondaryPosition = membership.secondaryPosition,
                    level = membership.level,
                    preferredSide = membership.preferredSide,
                    heightCm = membership.heightCm,
                    gender = membership.gender,
                    isEditing = membership.level != null || membership.position != null ||
                        membership.preferredSide != null,
                ).restoreDraft(savedState)
            }
        }
    }

    /** Quem só pediu entrada ainda não lê o grupo nem tem vínculo: o contexto vem do próprio pedido. */
    private fun loadPendingRequest(requestGeneration: Long) {
        viewModelScope.launch {
            val request = when (val result = athleteGateway.ownEntryRequest(GroupId(groupId))) {
                is SaqzResult.Failure -> {
                    if (requestGeneration != generation) return@launch
                    if (result.error.isMissing()) return@launch emit(AthleteRegistrationEffect.Unavailable)
                    return@launch showLoadFailure(requestGeneration, result.error.toUiError())
                }
                is SaqzResult.Success -> result.value
            }
            if (requestGeneration != generation) return@launch
            // Sem modalidade não dá para saber quais campos valem: não inventa formulário.
            val modality = request.modality
                ?: return@launch showLoadFailure(requestGeneration, GroupUiError.Unknown)
            val saved = request.athleteProfile
            update {
                it.copy(
                    isLoading = false,
                    loadFailed = false,
                    error = null,
                    groupName = request.groupName,
                    modality = modality,
                    composition = request.composition,
                    city = request.city.orEmpty(),
                    nickname = saved?.nickname.orEmpty(),
                    position = saved?.position,
                    secondaryPosition = saved?.secondaryPosition,
                    level = saved?.level,
                    preferredSide = saved?.preferredSide,
                    heightCm = saved?.heightCm,
                    isEditing = saved != null,
                ).restoreDraft(savedState)
            }
        }
    }

    private fun AthleteError.isMissing() = this is AthleteError.DataFailure && error == DataError.NotFound

    private fun selectPosition(value: AthletePosition) {
        savedState[KEY_POSITION] = value.name
        savedState[KEY_SECONDARY_POSITION] = null
        update { it.copy(position = value, secondaryPosition = null, error = null) }
    }

    private fun selectSecondaryPosition(value: AthletePosition) {
        val current = state.value
        if (!current.isCourt || current.position == value) return
        val selected = if (current.secondaryPosition == value) null else value
        savedState[KEY_SECONDARY_POSITION] = selected?.name
        update { it.copy(secondaryPosition = selected, error = null) }
    }

    private fun save() {
        val current = state.value
        if (current.isLoading || current.loadFailed || current.isSaving) return
        val heightCm = current.heightCm
        // O seletor só entrega 1,00 m a 2,50 m; sobra a altura antiga carregada do servidor fora da faixa.
        if (current.isCourt && heightCm != null && heightCm !in MIN_HEIGHT_CM..MAX_HEIGHT_CM) {
            update { it.copy(heightError = true) }
            return
        }

        val requestGeneration = nextGeneration()
        update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val command = UpdateOwnAthleteProfileCommand(
                groupId = GroupId(groupId),
                nickname = current.nickname.trim().takeIf(String::isNotEmpty),
                position = current.position.takeIf { current.isCourt },
                secondaryPosition = current.secondaryPosition.takeIf { current.isCourt },
                level = current.level,
                preferredSide = current.preferredSide.takeUnless { current.isCourt },
                heightCm = heightCm.takeIf { current.isCourt },
                gender = current.gender.takeIf { current.asksGender },
            )
            val failure = if (pendingRequest) {
                (athleteGateway.saveEntryRequestProfile(command) as? SaqzResult.Failure)?.error
            } else {
                (athleteGateway.updateOwnProfile(command) as? SaqzResult.Failure)?.error
            }
            if (requestGeneration != generation) return@launch
            when {
                failure == null -> {
                    clearDraft()
                    update { it.copy(isSaving = false, error = null) }
                    emit(AthleteRegistrationEffect.Saved)
                }
                pendingRequest && failure.isMissing() -> {
                    clearDraft()
                    update { it.copy(isSaving = false, error = null) }
                    emit(AthleteRegistrationEffect.Unavailable)
                }
                else -> update { it.copy(isSaving = false, error = failure.toUiError()) }
            }
        }
    }

    private fun showLoadFailure(requestGeneration: Long, error: GroupUiError) {
        if (requestGeneration != generation) return
        update { it.copy(isLoading = false, loadFailed = true, error = error) }
    }

    private fun nextGeneration(): Long {
        generation += 1
        return generation
    }

    private fun clearDraft() {
        DraftKeys.forEach { savedState.remove<Any?>(it) }
    }
}

private fun AthleteRegistrationState.restoreDraft(savedState: SavedStateHandle): AthleteRegistrationState = copy(
    nickname = savedState.get<String>(KEY_NICKNAME) ?: nickname,
    position = savedState.get<String>(KEY_POSITION)?.toEnumOrNull() ?: position,
    secondaryPosition = if (savedState.contains(KEY_SECONDARY_POSITION)) {
        savedState.get<String>(KEY_SECONDARY_POSITION)?.toEnumOrNull()
    } else {
        secondaryPosition
    },
    level = savedState.get<String>(KEY_LEVEL)?.toEnumOrNull() ?: level,
    preferredSide = savedState.get<String>(KEY_SIDE)?.toEnumOrNull() ?: preferredSide,
    heightCm = if (savedState.contains(KEY_HEIGHT)) savedState.get<Int>(KEY_HEIGHT) else heightCm,
)

private inline fun <reified T : Enum<T>> String.toEnumOrNull(): T? =
    runCatching { enumValueOf<T>(this) }.getOrNull()

private const val KEY_NICKNAME = "athlete-registration-nickname"
private const val KEY_POSITION = "athlete-registration-position"
private const val KEY_SECONDARY_POSITION = "athlete-registration-secondary-position"
private const val KEY_LEVEL = "athlete-registration-level"
private const val KEY_SIDE = "athlete-registration-side"
private const val KEY_HEIGHT = "athlete-registration-height"
private const val MIN_HEIGHT_CM = 100
private const val MAX_HEIGHT_CM = 250

private val DraftKeys = listOf(
    KEY_NICKNAME,
    KEY_POSITION,
    KEY_SECONDARY_POSITION,
    KEY_LEVEL,
    KEY_SIDE,
    KEY_HEIGHT,
)
