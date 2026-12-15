package br.com.saqz.sharedkernel.subscription

import java.util.UUID

/**
 * Cross-feature port for plan entitlements.
 * `null` means unlimited; `0` means none allowed (e.g. no active subscription).
 */
interface SubscriptionLimits {
    fun groupLimitFor(ownerId: UUID): Int?

    fun athleteLimitFor(ownerId: UUID): Int?

    /**
     * Jogos por semana de calendário local (segunda a domingo) em cada grupo do dono; `null` = sem limite.
     * Só o plano decide: dono sem plano já é barrado pela escrita, não por aqui.
     */
    fun weeklyGameLimitFor(ownerId: UUID): Int? = null
}
