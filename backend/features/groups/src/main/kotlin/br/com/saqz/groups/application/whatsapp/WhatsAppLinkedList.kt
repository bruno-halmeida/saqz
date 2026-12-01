package br.com.saqz.groups.application.whatsapp

import java.util.UUID

/**
 * A lista que sai na hora ao ligar o grupo do WhatsApp (onboarding na web, fatia 3), feita pela comunicação do grupo. Roda
 * dentro da transação do vínculo, depois de gravado, para o gatilho da fila do grupo já enxergar o vínculo ativo.
 */
fun interface WhatsAppLinkedList {
    /** Publica a lista do próximo jogo de [groupId] só no grupo do WhatsApp; false quando não sai nada (grupo sem jogo). */
    fun publish(actor: UUID, groupId: UUID): Boolean
}
