package br.com.saqz.groups.application.whatsapp

import java.util.UUID

/**
 * Persistência do vínculo grupo Saqz ↔ grupo WhatsApp.
 *
 * Um grupo tem no máximo um vínculo e um JID pertence a no máximo um grupo Saqz.
 * [upsert] substitui o vínculo existente do grupo (novo link colado).
 */
interface GroupWhatsAppBindingRepository {
    fun find(groupId: UUID): GroupWhatsAppBinding?

    /** Vínculo detentor do JID, se houver — o anti-colisão do vínculo por JID. */
    fun findByJid(whatsappJid: String): GroupWhatsAppBinding?

    fun upsert(binding: GroupWhatsAppBinding)

    /**
     * Cancela os jobs `PENDING` da fila de grupo daquele grupo Saqz (`status='CANCELLED'`,
     * `completed_at=now()`), devolvendo quantos foram cancelados. Cancelado não incrementa
     * `attempts`, como no worker. Usado ao substituir o vínculo por um novo JID.
     */
    fun cancelPendingByGroup(groupId: UUID): Int

    fun setEnabled(groupId: UUID, enabled: Boolean)

    fun markBroken(groupId: UUID)

    /** Telefones dos membros ativos (só dígitos), incluindo o owner — insumo do anti-sequestro. */
    fun memberPhones(groupId: UUID): List<String>

    /**
     * Trava o grupo Saqz até o fim da transação: dois vínculos simultâneos do mesmo grupo entram um de cada vez, e a
     * lista que sai ao ligar o grupo sai uma vez só.
     */
    fun lockGroup(groupId: UUID)

    fun findJoinRequest(groupId: UUID): WhatsAppJoinRequest?

    /**
     * Grava o pedido de entrada do grupo (um por grupo Saqz). O mesmo JID de novo só registra a conferência e mantém a
     * hora do primeiro pedido; outro JID substitui o pedido.
     */
    fun saveJoinRequest(
        groupId: UUID,
        whatsappJid: String,
        inviteCode: String,
        groupName: String,
        requestedBy: UUID,
    ): WhatsAppJoinRequest

    fun deleteJoinRequest(groupId: UUID)
}
