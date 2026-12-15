package br.com.saqz.groups.domain.communication

import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult

/** Estado do vínculo do grupo Saqz com um grupo do WhatsApp. `NONE` = sem vínculo. */
enum class GroupWhatsAppStatus { ACTIVE, DISABLED, BROKEN, PENDING_APPROVAL, NONE }

/**
 * Enquanto o admin não aprovar, o grupo é conhecido mas [bound] é falso.
 * O link de convite permite conferir o pedido em outro aparelho.
 */
data class GroupWhatsAppBinding(
    val bound: Boolean,
    val groupJid: String? = null,
    val groupName: String? = null,
    val status: GroupWhatsAppStatus = GroupWhatsAppStatus.NONE,
    val pendingInviteLink: String? = null,
    val listSent: Boolean = false,
)

interface GroupWhatsAppGateway {
    /** Se o WhatsApp do Saqz está ligado no servidor; quem decide é o backend, nunca o app. */
    suspend fun availability(): SaqzResult<Boolean, CommunicationError>

    suspend fun binding(groupId: GroupId): SaqzResult<GroupWhatsAppBinding, CommunicationError>

    suspend fun link(groupId: GroupId, inviteLink: String): SaqzResult<GroupWhatsAppBinding, CommunicationError>

    suspend fun setEnabled(groupId: GroupId, enabled: Boolean): SaqzResult<GroupWhatsAppBinding, CommunicationError>
}
