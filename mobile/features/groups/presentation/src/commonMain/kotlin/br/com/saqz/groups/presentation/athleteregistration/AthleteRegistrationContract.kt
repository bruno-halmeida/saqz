package br.com.saqz.groups.presentation.athleteregistration

import androidx.compose.runtime.Immutable
import br.com.saqz.groups.domain.athlete.AthleteLevel
import br.com.saqz.groups.domain.athlete.AthletePosition
import br.com.saqz.groups.domain.athlete.AthletePreferredSide
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.group.GroupModality
import br.com.saqz.groups.presentation.GroupUiError

@Immutable
data class AthleteRegistrationState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val error: GroupUiError? = null,
    val groupName: String = "",
    val modality: GroupModality? = null,
    val composition: GroupComposition? = null,
    val city: String = "",
    val displayName: String = "",
    val nickname: String = "",
    val position: AthletePosition? = null,
    val secondaryPosition: AthletePosition? = null,
    val level: AthleteLevel? = null,
    val preferredSide: AthletePreferredSide? = null,
    /** Altura em cm escolhida no seletor; nulo = sem altura (opcional). */
    val heightCm: Int? = null,
    /** A altura carregada está fora de 1,00 m a 2,50 m: o aviso aparece no campo, não no cartão genérico. */
    val heightError: Boolean = false,
    val isSaving: Boolean = false,
    /** O cadastro já tinha nível, posição ou lado: é edição, não a primeira entrada no grupo. */
    val isEditing: Boolean = false,
    /** Pedido de entrada ainda sem aprovação: o cadastro fica guardado no pedido, não num vínculo. */
    val isPendingRequest: Boolean = false,
    /** SORT-001: gênero no grupo misto, opcional; o organizador também pode completar. */
    val gender: br.com.saqz.groups.domain.athlete.AthleteGender? = null,
) {
    val isCourt: Boolean get() = modality == GroupModality.COURT_VOLLEYBALL

    /** O gênero só aparece no grupo misto de quadra, para quem já é do grupo (o pedido de entrada não o guarda). */
    val asksGender: Boolean get() = isCourt && composition == GroupComposition.MIXED && !isPendingRequest
}

sealed interface AthleteRegistrationIntent {
    data object Retry : AthleteRegistrationIntent
    data class NicknameChanged(val value: String) : AthleteRegistrationIntent
    data class PositionSelected(val value: AthletePosition) : AthleteRegistrationIntent
    data class SecondaryPositionSelected(val value: AthletePosition) : AthleteRegistrationIntent
    data class LevelSelected(val value: AthleteLevel) : AthleteRegistrationIntent
    data class PreferredSideSelected(val value: AthletePreferredSide) : AthleteRegistrationIntent
    data class GenderSelected(val value: br.com.saqz.groups.domain.athlete.AthleteGender) : AthleteRegistrationIntent
    /** Altura em cm vinda do seletor; `null` limpa. */
    data class HeightSelected(val value: Int?) : AthleteRegistrationIntent
    data object Save : AthleteRegistrationIntent
}

sealed interface AthleteRegistrationEffect {
    data object Saved : AthleteRegistrationEffect

    /**
     * Pedido pendente sem a rota do cadastro (backend antigo) ou já sem pedido: segue para o "Pedido
     * enviado" sem travar e sem perder o pedido.
     */
    data object Unavailable : AthleteRegistrationEffect
}
