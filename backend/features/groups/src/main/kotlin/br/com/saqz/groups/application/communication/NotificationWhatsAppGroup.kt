package br.com.saqz.groups.application.communication

import java.util.UUID

/** Rótulo e URL de um botão de menu na mensagem do grupo. */
data class WhatsAppGroupButton(val label: String, val url: String, val copy: Boolean = false) {
    fun choice(): String = if (copy) "$label|copy:$url" else "$label|$url"
    override fun toString() = "WhatsAppGroupButton(label=$label, copy=$copy)"
}

/**
 * Entrega de uma mensagem de grupo (NOTICE/REMINDER) ao grupo do WhatsApp vinculado.
 *
 * O destino é um JID (`...@g.us`), não um telefone: nenhuma normalização nem validação de
 * telefone se aplica aqui. Reaproveita [WhatsAppDelivery] — a classificação de erro é a mesma
 * do sender individual.
 */
fun interface NotificationWhatsAppGroupSender {
    /**
     * [buttons] vira botão de URL na mensagem; o texto nunca carrega a URL crua. Lista vazia
     * envia texto puro.
     */
    fun send(jid: String, messageId: UUID, text: String, buttons: List<WhatsAppGroupButton>): WhatsAppDelivery

    /** Com [imageUrl], a imagem do topo é essa (hora do acerto) em vez da do lembrete. */
    fun send(jid: String, messageId: UUID, text: String, buttons: List<WhatsAppGroupButton>, imageUrl: String?): WhatsAppDelivery =
        send(jid, messageId, text, buttons)

    /** Escalação: a imagem é o conteúdo. A legenda sozinha não serve de alternativa. */
    fun sendTeams(jid: String, messageId: UUID, lineup: WhatsAppTeamLineup): WhatsAppDelivery = WhatsAppDelivery.Failed
}

/** Dados públicos da escalação. Nunca incluir notas nem nomes no log. */
class WhatsAppTeamLineup(
    val groupName: String,
    val schedule: String,
    val venue: String,
    val teams: Map<Int, List<Player>>,
) {
    class Player(val name: String, val photo: ByteArray? = null)
}
