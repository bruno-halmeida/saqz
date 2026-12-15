package br.com.saqz.groups.presentation.whatsappbinding

import br.com.saqz.groups.domain.communication.GroupWhatsAppStatus
import androidx.lifecycle.viewModelScope
import br.com.saqz.core.common.mvi.MviViewModel
import br.com.saqz.domain.DataError
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.communication.CommunicationError
import br.com.saqz.groups.domain.communication.GroupWhatsAppBinding
import br.com.saqz.groups.domain.communication.GroupWhatsAppGateway
import kotlinx.coroutines.launch

class WhatsAppBindingViewModel(
    private val groupId: String,
    private val gateway: GroupWhatsAppGateway,
) : MviViewModel<WhatsAppBindingState, WhatsAppBindingIntent, WhatsAppBindingEffect>(WhatsAppBindingState()) {
    private var generation = 0

    init {
        load()
    }

    override fun handleIntent(intent: WhatsAppBindingIntent) {
        when (intent) {
            WhatsAppBindingIntent.Load -> load()
            is WhatsAppBindingIntent.ChangeInviteLink -> update { it.copy(inviteLink = intent.value) }
            WhatsAppBindingIntent.Link -> link()
            is WhatsAppBindingIntent.SetEnabled -> setEnabled(intent.enabled)
            WhatsAppBindingIntent.OpenHowItWorks -> update { it.copy(howItWorksOpen = true) }
            WhatsAppBindingIntent.CloseHowItWorks -> update { it.copy(howItWorksOpen = false) }
        }
    }

    private fun load() {
        val current = ++generation
        update { it.copy(loading = true, error = false, saveFailed = false, conflict = false, invalidLink = false) }
        viewModelScope.launch {
            val result = gateway.binding(GroupId(groupId))
            if (current != generation) return@launch
            applyBinding(result)
        }
    }

    private fun link() {
        if (state.value.saving) return
        val inviteLink = whatsAppInviteFromText(state.value.inviteLink) ?: state.value.inviteLink.trim()
        if (inviteLink.isEmpty()) return
        val current = ++generation
        update {
            it.copy(
                saving = true,
                error = false,
                saveFailed = false,
                conflict = false,
                invalidLink = false,
                confirmedGroupName = null,
                listSent = false,
            )
        }
        viewModelScope.launch {
            val result = gateway.link(GroupId(groupId), inviteLink)
            if (current != generation) return@launch
            when (result) {
                is SaqzResult.Success -> {
                    applyBinding(result)
                    if (result.value.status == GroupWhatsAppStatus.PENDING_APPROVAL) {
                        update { it.copy(inviteLink = result.value.pendingInviteLink ?: inviteLink) }
                    } else {
                        update { it.copy(inviteLink = "", confirmedGroupName = result.value.groupName, listSent = result.value.listSent) }
                        emit(WhatsAppBindingEffect.Saved)
                    }
                }
                is SaqzResult.Failure -> update {
                    it.copy(
                        saving = false,
                        error = true,
                        saveFailed = true,
                        conflict = result.error.cause == DataError.Conflict,
                        invalidLink = result.error.cause is DataError.Validation,
                    )
                }
            }
        }
    }

    private fun setEnabled(enabled: Boolean) {
        val current = state.value
        if (!current.canToggle || current.saving) return
        val currentGeneration = ++generation
        update { it.copy(saving = true, error = false, saveFailed = false, conflict = false, invalidLink = false) }
        viewModelScope.launch {
            val result = gateway.setEnabled(GroupId(groupId), enabled)
            if (currentGeneration != generation) return@launch
            when (result) {
                is SaqzResult.Success -> {
                    applyBinding(result)
                    emit(WhatsAppBindingEffect.Saved)
                }
                is SaqzResult.Failure -> update {
                    it.copy(saving = false, error = true, saveFailed = true, conflict = result.error.cause == DataError.Conflict)
                }
            }
        }
    }

    private fun applyBinding(result: SaqzResult<GroupWhatsAppBinding, CommunicationError>) {
        when (result) {
            is SaqzResult.Success -> update {
                it.copy(
                    loading = false,
                    saving = false,
                    error = false,
                    bound = result.value.bound,
                    groupName = result.value.groupName,
                    status = result.value.status,
                    inviteLink = result.value.pendingInviteLink ?: it.inviteLink,
                )
            }
            is SaqzResult.Failure -> update { it.copy(loading = false, saving = false, error = true) }
        }
    }
}
