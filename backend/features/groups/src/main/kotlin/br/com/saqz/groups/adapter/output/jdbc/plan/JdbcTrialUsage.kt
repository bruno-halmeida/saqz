package br.com.saqz.groups.adapter.output.jdbc.plan

import br.com.saqz.sharedkernel.subscription.TrialUsage
import br.com.saqz.sharedkernel.subscription.TrialUsageLookup
import org.springframework.jdbc.core.simple.JdbcClient
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource

/**
 * Uso do teste do Organizador nos grupos de que ele é dono: jogos publicados (inclusive os guardados pelo
 * congelamento) ou encerrados no período, atletas distintos que confirmaram presença nesses jogos e entradas no
 * caixa (cobranças pagas e lançamentos de entrada), com o mesmo critério do caixa do app.
 */
class JdbcTrialUsage(dataSource: DataSource) : TrialUsageLookup {
    private val jdbc = JdbcClient.create(dataSource)

    override fun usageOf(ownerId: UUID, since: Instant, until: Instant): TrialUsage = jdbc.sql(
        """
        WITH owned AS (SELECT id, name FROM access_groups WHERE owner_user_id = :owner AND deleted_at IS NULL),
        trial_games AS (
            SELECT g.id FROM games g JOIN owned ON owned.id = g.group_id
            -- Rascunho com published_at é jogo guardado pelo congelamento: foi publicado no teste e continua contando.
            WHERE (g.status IN ('PUBLISHED', 'COMPLETED') OR (g.status = 'DRAFT' AND g.published_at IS NOT NULL))
              AND g.published_at >= :since AND g.published_at <= :until
        )
        , delivered AS (
            SELECT g.id, g.group_id, g.local_date FROM games g JOIN owned o ON o.id=g.group_id
            WHERE g.status='COMPLETED' AND g.starts_at BETWEEN :since AND :until
              AND EXISTS (SELECT 1 FROM group_messages m
                JOIN notification_whatsapp_group_queue q ON q.message_id=m.id
                WHERE m.group_id=g.group_id AND m.game_id=g.id AND m.channel='REMINDER'
                  AND (m.reminder_origin IS NOT NULL OR m.whatsapp_intro IS NOT NULL)
                  AND q.status='ACCEPTED' AND q.completed_at BETWEEN :since AND :until)
        ), best AS (
            SELECT group_id, count(*) AS total FROM delivered GROUP BY group_id
            ORDER BY total DESC, group_id LIMIT 1
        )
        SELECT
            (SELECT total FROM best) AS automatic_games,
            (SELECT name FROM owned JOIN best ON best.group_id=owned.id) AS automatic_group,
            (SELECT count(DISTINCT (a.game_id,a.member_user_id)) FROM game_attendance a
             JOIN delivered d ON d.id=a.game_id JOIN best b ON b.group_id=d.group_id
             WHERE a.status='CONFIRMED') AS automatic_confirmations,
            CASE WHEN (SELECT count(*) FROM owned)>3 THEN 'ILIMITADO'
                 WHEN (SELECT count(*) FROM owned)>1 OR EXISTS (
                     SELECT 1 FROM games g JOIN owned o ON o.id=g.group_id
                     WHERE g.status <> 'CANCELLED' AND g.starts_at>=:since
                     GROUP BY date_trunc('week',g.local_date::timestamp) HAVING count(*)>1
                 ) THEN 'ORGANIZADOR' ELSE 'TITULAR' END AS recommendation,
            (SELECT count(*) FROM trial_games) AS games,
            (SELECT count(DISTINCT a.member_user_id) FROM game_attendance a JOIN trial_games tg ON tg.id = a.game_id
              WHERE a.status = 'CONFIRMED') AS athletes,
            COALESCE((SELECT sum(c.amount_cents) FROM group_charges c JOIN owned ON owned.id = c.group_id
              WHERE c.status = 'PAID' AND EXISTS (
                  SELECT 1 FROM group_charge_events e WHERE e.charge_id = c.id AND e.new_status = 'PAID'
                    AND e.occurred_at >= :since AND e.occurred_at <= :until)), 0)
            + COALESCE((SELECT sum(x.amount_cents) FROM group_expenses x JOIN owned ON owned.id = x.group_id
              WHERE x.status = 'ACTIVE' AND x.direction = 'IN' AND x.created_at >= :since AND x.created_at <= :until), 0) AS cash
        """.trimIndent(),
    ).param("owner", ownerId).param("since", Timestamp.from(since)).param("until", Timestamp.from(until))
        .query { rs, _ -> TrialUsage(rs.getInt("games"), rs.getInt("athletes"), rs.getLong("cash"),
            rs.getInt("automatic_games"), rs.getInt("automatic_confirmations"), rs.getString("automatic_group"),
            rs.getString("recommendation")) }.single()
}
