package br.com.saqz.groups.adapter.output.jdbc.communication

import br.com.saqz.groups.adapter.output.jdbc.finance.JdbcGroupChargeLedger
import br.com.saqz.groups.application.communication.WhatsAppGroupButton
import br.com.saqz.sharedkernel.group.GroupReceivables
import br.com.saqz.sharedkernel.group.SettleReminder
import org.springframework.jdbc.core.simple.JdbcClient
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.sql.DataSource

/** Manual e automático usam a mesma fila e o mesmo request_id. A chave Pix nunca entra no histórico. */
class JdbcWhatsAppSettlement(
    dataSource: DataSource,
    linksDomain: String,
    private val receivables: GroupReceivables = GroupReceivables.NONE,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val jdbc = JdbcClient.create(dataSource)
    private val ledger = JdbcGroupChargeLedger(dataSource)
    private val notices = JdbcReceivablesNotices(dataSource)
    private val assets = linksDomain.trimEnd('/') + "/assets"
    private val zone = ZoneId.of("America/Sao_Paulo")

    /** Funciona inclusive quando o processamento de pagamentos do Saqz está desligado. */
    fun enqueueManual() {
        val now = clock.instant().atZone(zone)
        val until = now.toInstant().minus(SettleReminder.AFTER_END)
        ledger.finishedGames(until.minus(SettleReminder.LOOKBACK), until.plusMillis(1), manualPix = true).forEach { game ->
            enqueue(SettleReminder(game.groupId, game = game))
        }
        if (now.toLocalTime() < SettleReminder.MONTHLY_START) return
        val today = now.toLocalDate()
        ledger.monthlyDueOn(today, manualPix = true).forEach { (group, dues) ->
            enqueue(SettleReminder(group, dueOn = today), dues.keys)
        }
    }

    private fun enqueue(reminder: SettleReminder, payers: Set<UUID> = emptySet()) {
        val group = reminder.groupId
        if (receivables.linked(group)) return
        if (reminder.month != null && (payers - receivables.recurringMembers(group)).isEmpty()) return
        notices.groupWhatsApp(reminder, null)
    }

    data class Content(val text: String, val button: WhatsAppGroupButton, val imageUrl: String)

    /** Revalida dívida, forma de recebimento, validade e chave inclusive nas novas tentativas. */
    fun content(messageId: UUID): Content? {
        val now = clock.instant().atZone(zone)
        val target = jdbc.sql("""
            SELECT m.group_id, m.body, m.settle_month, m.settle_game_id, m.whatsapp_button_label,
                   m.whatsapp_button_url, g.pix_key, game.starts_at + make_interval(mins => game.duration_minutes) AS ends_at
            FROM group_messages m JOIN access_groups g ON g.id=m.group_id AND g.deleted_at IS NULL
            LEFT JOIN games game ON game.id=m.settle_game_id AND game.group_id=m.group_id
                AND game.status IN ('PUBLISHED','COMPLETED')
            WHERE m.id=:id AND m.event_kind='SETTLE_TIME'
        """).param("id", messageId).query { rs, _ ->
            Target(rs.getObject("group_id", UUID::class.java), rs.getString("body"),
                rs.getObject("settle_month", LocalDate::class.java), rs.getObject("settle_game_id", UUID::class.java),
                rs.getString("whatsapp_button_label"), rs.getString("whatsapp_button_url"),
                rs.getString("pix_key")?.trim(), rs.getTimestamp("ends_at")?.toInstant())
        }.optional().orElse(null) ?: return null
        val group = target.group
        val audience = when {
            target.game != null -> {
                val endsAt = target.endsAt ?: return null
                val after = now.toInstant().minus(SettleReminder.AFTER_END)
                if (endsAt > after || endsAt < after.minus(SettleReminder.LOOKBACK)) return null
                if (ledger.gameDebts(group, target.game).values.none { it > 0 }) return null
                "avulsos"
            }
            target.month != null -> {
                val today = now.toLocalDate()
                if (target.month != today.withDayOfMonth(1) || now.toLocalTime() < SettleReminder.MONTHLY_START) return null
                val payers = jdbc.sql("""
                    SELECT member_user_id FROM group_charges
                    WHERE group_id=:group AND kind='MONTHLY' AND status='PENDING' AND billing_month=:month
                      AND due_date=:today AND coalesce(payable_cents,amount_cents)>0
                """).param("group", group).param("month", target.month).param("today", today).query(UUID::class.java).list()
                if ((payers - receivables.recurringMembers(group)).isEmpty()) return null
                "mensalistas"
            }
            else -> return null
        }
        val button = if (target.url != null) {
            if (!receivables.active(group)) return null
            WhatsAppGroupButton(target.label, target.url)
        } else {
            if (receivables.linked(group)) return null
            val key = target.pix?.takeIf { it.isNotBlank() && it.none { ch -> ch == '|' || ch.isISOControl() } } ?: return null
            WhatsAppGroupButton(target.label, key, copy = true)
        }
        return Content(target.body, button, "$assets/whatsapp-$audience-v1.jpg")
    }

    private class Target(
        val group: UUID, val body: String, val month: LocalDate?, val game: UUID?, val label: String,
        val url: String?, val pix: String?, val endsAt: java.time.Instant?,
    )
}
