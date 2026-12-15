package br.com.saqz.subscriptions.adapter.output.jdbc

import br.com.saqz.subscriptions.application.TrialPromptStore
import org.springframework.jdbc.core.simple.JdbcClient
import java.time.LocalDate
import java.util.UUID
import javax.sql.DataSource

class JdbcTrialPromptStore(dataSource: DataSource) : TrialPromptStore {
    private val jdbc = JdbcClient.create(dataSource)

    override fun schedule(owner: UUID) = jdbc.sql(
        """SELECT t.first_due,t.price_cents,s.plan,s.cycle FROM trial_card_schedules t
            JOIN subscriptions s ON s.asaas_subscription_id=t.asaas_subscription_id AND s.owner_user_id=t.owner_user_id
            WHERE t.owner_user_id=:owner AND s.first_confirmed_at IS NULL AND s.canceled_at IS NULL AND s.status='PAST_DUE'""",
    ).param("owner", owner).query { r, _ ->
        br.com.saqz.subscriptions.application.TrialSchedule(r.getObject(1, LocalDate::class.java), r.getLong(2), r.getString(3), r.getString(4))
    }.optional().orElse(null)

    override fun record(owner: UUID, id: String, due: LocalDate, cents: Long, now: java.time.Instant) {
        jdbc.sql("""INSERT INTO trial_card_schedules(asaas_subscription_id,owner_user_id,first_due,price_cents,authorized_at)
            VALUES (:id,:owner,:due,:price,:at)""").param("id", id).param("owner", owner)
            .param("due", due).param("price", cents).param("at", java.sql.Timestamp.from(now)).update()
    }

    override fun offerDate(owner: UUID) = jdbc.sql(
        "SELECT offer_date FROM organizer_trial_prompts WHERE owner_user_id=:owner AND offer_date IS NOT NULL",
    ).param("owner", owner).query(LocalDate::class.java).optional().orElse(null)

    override fun claimOffer(owner: UUID, day: LocalDate) = jdbc.sql(
        """INSERT INTO organizer_trial_prompts(owner_user_id,last_prompt_date,offer_date) SELECT :owner,:day,:day WHERE NOT EXISTS (
               SELECT 1 FROM organizer_trial_notices WHERE owner_user_id=:owner
               AND (sent_at AT TIME ZONE 'America/Sao_Paulo')::date=:day
           )
           ON CONFLICT(owner_user_id) DO UPDATE SET offer_date=:day,last_prompt_date=:day
           WHERE organizer_trial_prompts.offer_date IS NULL""",
    ).param("owner", owner).param("day", day).update() == 1

    override fun lastPromptDate(ownerUserId: UUID): LocalDate? =
        jdbc.sql("SELECT last_prompt_date FROM organizer_trial_prompts WHERE owner_user_id = :owner")
            .param("owner", ownerUserId).query(LocalDate::class.java).optional().orElse(null)

    override fun markPrompted(ownerUserId: UUID, date: LocalDate): Boolean = jdbc.sql(
        """
        INSERT INTO organizer_trial_prompts (owner_user_id, last_prompt_date)
        SELECT owner_user_id, :date FROM organizer_trials WHERE owner_user_id = :owner
        ON CONFLICT (owner_user_id) DO UPDATE
            SET last_prompt_date = GREATEST(organizer_trial_prompts.last_prompt_date, EXCLUDED.last_prompt_date)
        """.trimIndent(),
    ).param("owner", ownerUserId).param("date", date).update() > 0
}
