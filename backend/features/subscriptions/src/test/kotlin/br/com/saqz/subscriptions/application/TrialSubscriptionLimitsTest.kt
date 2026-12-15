package br.com.saqz.subscriptions.application

import br.com.saqz.subscriptions.domain.OrganizerTrial
import br.com.saqz.subscriptions.domain.Plan
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TrialSubscriptionLimitsTest {
    private val owner = UUID.randomUUID()
    private val trial = OrganizerTrial.start(owner, Instant.parse("2026-09-12T12:00:00Z"))
    private val repository = object : OrganizerTrialRepository {
        override fun find(ownerUserId: UUID) = trial.takeIf { ownerUserId == owner }
        override fun insert(trial: OrganizerTrial) = error("limits must be read only")
    }

    @Test
    fun `active trial grants organizador quotas and no access to another owner`() {
        val limits = limits(trial.endsAt.minusNanos(1))
        assertEquals(3, limits.groupLimitFor(owner))
        assertNull(limits.athleteLimitFor(owner))
        assertNull(limits.weeklyGameLimitFor(owner))
        assertEquals(0, limits.groupLimitFor(UUID.randomUUID()))
        assertEquals(0, limits.athleteLimitFor(UUID.randomUUID()))
    }

    @Test
    fun `free trial lasts twenty one days`() {
        assertEquals(trial.startedAt.plus(java.time.Duration.ofDays(21)), trial.endsAt)
    }

    @Test
    fun `trial expires at the exact instant and does not renew`() {
        for (now in listOf(trial.endsAt, trial.endsAt.plusSeconds(1))) {
            assertEquals(0, limits(now).groupLimitFor(owner))
            assertEquals(0, limits(now).athleteLimitFor(owner))
        }
    }

    @Test
    fun `paid plans take precedence over active or expired trial including pending downgrade`() {
        for (now in listOf(trial.startedAt, trial.endsAt)) {
            val unlimited = limits(now, EntitlingSubscription(Plan.ILIMITADO))
            assertNull(unlimited.groupLimitFor(owner))
            assertNull(unlimited.athleteLimitFor(owner))
            val downgrade = limits(now, EntitlingSubscription(Plan.ILIMITADO, Plan.TITULAR))
            assertEquals(1, downgrade.groupLimitFor(owner))
            assertNull(downgrade.athleteLimitFor(owner))
            assertEquals(1, downgrade.weeklyGameLimitFor(owner))
        }
    }

    @Test
    fun `pending titular checkout caps trial growth without granting paid access`() {
        val lookup = object : SubscriptionPlanLookup {
            override fun findEntitlingPlan(ownerId: UUID): EntitlingSubscription? = null
            override fun findPendingCheckoutPlan(ownerId: UUID) = Plan.TITULAR
        }
        val active = SubscriptionLimitsAdapter(lookup, repository, Clock.fixed(trial.startedAt, ZoneOffset.UTC))
        assertEquals(1, active.groupLimitFor(owner))
        assertNull(active.athleteLimitFor(owner))
        assertEquals(1, active.weeklyGameLimitFor(owner))
        val expired = SubscriptionLimitsAdapter(lookup, repository, Clock.fixed(trial.endsAt, ZoneOffset.UTC))
        assertEquals(0, expired.groupLimitFor(owner))
        assertEquals(0, expired.athleteLimitFor(owner))
        assertNull(expired.weeklyGameLimitFor(owner))
    }

    private fun limits(now: Instant, paid: EntitlingSubscription? = null) =
        SubscriptionLimitsAdapter(SubscriptionPlanLookup { paid }, repository, Clock.fixed(now, ZoneOffset.UTC))
}
