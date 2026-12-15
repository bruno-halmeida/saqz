package br.com.saqz.subscriptions.application

import java.time.LocalDate
import java.util.UUID

/** Guarda o último dia em que a folha de contagem do teste foi mostrada ao dono (uma por dia, em qualquer aparelho). */
data class TrialSchedule(val firstDue: LocalDate, val priceCents: Long, val plan: String, val cycle: String)

interface TrialPromptStore {
    fun schedule(owner: UUID): TrialSchedule?
    fun record(owner: UUID, id: String, due: LocalDate, cents: Long, now: java.time.Instant)
    fun offerDate(owner: UUID): LocalDate?
    fun claimOffer(owner: UUID, day: LocalDate): Boolean
    fun lastPromptDate(ownerUserId: UUID): LocalDate?

    /** Marca [date] como mostrado; false quando o dono não tem teste. */
    fun markPrompted(ownerUserId: UUID, date: LocalDate): Boolean
}
