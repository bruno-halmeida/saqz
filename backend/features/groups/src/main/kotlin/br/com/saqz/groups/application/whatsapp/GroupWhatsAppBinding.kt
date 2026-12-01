package br.com.saqz.groups.application.whatsapp

import java.time.Instant
import java.util.UUID

/**
 * Vínculo de um grupo Saqz a um grupo do WhatsApp.
 *
 * O canal nasce habilitado no vínculo; [brokenAt] registra a quebra detectada na
 * revalidação de entrega (nunca uma falha de envio) e nunca é limpo por [enabled].
 */
data class GroupWhatsAppBinding(
    val groupId: UUID,
    val whatsappJid: String,
    val inviteCode: String,
    val groupName: String,
    val instanceJid: String,
    val enabled: Boolean,
    val brokenAt: Instant?,
    val createdBy: UUID,
) {
    fun status(): GroupWhatsAppBindingStatus = when {
        brokenAt != null -> GroupWhatsAppBindingStatus.BROKEN
        !enabled -> GroupWhatsAppBindingStatus.DISABLED
        else -> GroupWhatsAppBindingStatus.ACTIVE
    }
}

enum class GroupWhatsAppBindingStatus { ACTIVE, DISABLED, BROKEN }

/**
 * Pedido de entrada do Saqz num grupo do WhatsApp que ainda não confirmou a entrada: o grupo pede aprovação de um admin
 * (ou a entrada não apareceu no `group/info` por outro motivo, que é tratado igual). Um por grupo Saqz; a conferência
 * seguinte parte dele e ele some quando o vínculo se conclui. [requestedAt] é o primeiro pedido para esse JID.
 */
data class WhatsAppJoinRequest(
    val groupId: UUID,
    val whatsappJid: String,
    val inviteCode: String,
    val groupName: String,
    val requestedBy: UUID,
    val requestedAt: Instant,
)