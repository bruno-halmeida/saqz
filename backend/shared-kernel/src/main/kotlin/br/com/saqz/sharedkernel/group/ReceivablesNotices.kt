package br.com.saqz.sharedkernel.group

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * WhatsApp particular junto do push (FIN-012/FIN-013): texto, botão de URL e, numa segunda mensagem, só o copia e cola.
 * Sai pela chave de WhatsApp de cobranças e para o telefone confirmado, como a cobrança.
 */
data class PrivateWhatsApp(val text: String, val buttonLabel: String? = null, val buttonUrl: String? = null,
    val followUp: String? = null)

/** Para onde o toque no push leva: o pagamento daquele jogo ou daquela mensalidade (mesmo destino do link do acerto). */
data class SettleTarget(val gameId: UUID? = null, val billingMonth: LocalDate? = null)

/** O tipo do aviso no push (`paymentKind`): o app decide para onde o toque leva. */
enum class PaymentNoticeKind { PAID, REVIEW, CONFIRMED, SETTLE, REFUSED, PRICE_CHANGE, AUTOPAY_CANCELLED }

/** Mesma janela e mesma chave de idempotência para o checkout e o Pix do grupo. */
data class SettleReminder(val groupId: UUID, val game: FinishedGame? = null, val dueOn: LocalDate? = null) {
    init {
        require((game == null) != (dueOn == null))
        require(game == null || game.groupId == groupId)
    }

    val month = dueOn?.withDayOfMonth(1)
    val requestId: UUID = UUID.nameUUIDFromBytes(
        (if (game != null) "settle-game-group:${game.gameId}" else "settle-month-group:$groupId:$month").toByteArray(),
    )

    companion object {
        val AFTER_END: Duration = Duration.ofMinutes(30)
        val LOOKBACK: Duration = Duration.ofHours(6)
        val MONTHLY_START: LocalTime = LocalTime.of(9, 0)
    }
}

/**
 * Avisos do recebimento pelo app (FIN-012, FIN-013, FIN-014) pela fila dos grupos. Implementada em grupos; participa da
 * transação de quem chama, então o aviso só sai se o que o motivou for gravado. [requestId] fixo deixa repetir sem duplicar.
 */
interface ReceivablesNotices {
    fun publish(groupId: UUID, recipients: Set<UUID>, title: String, body: String, requestId: UUID,
                whatsApp: PrivateWhatsApp? = null, target: SettleTarget? = null, kind: PaymentNoticeKind? = null)

    /** Mensagem no grupo do WhatsApp vinculado (hora do acerto), sem expor o devedor. URL nula pede cópia da chave Pix. */
    fun groupWhatsApp(reminder: SettleReminder, buttonUrl: String?) {}

    companion object {
        val NONE = object : ReceivablesNotices {
            override fun publish(groupId: UUID, recipients: Set<UUID>, title: String, body: String, requestId: UUID,
                                 whatsApp: PrivateWhatsApp?, target: SettleTarget?, kind: PaymentNoticeKind?) = Unit
        }
    }
}
