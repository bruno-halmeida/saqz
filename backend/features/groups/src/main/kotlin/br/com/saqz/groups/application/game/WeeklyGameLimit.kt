package br.com.saqz.groups.application.game

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/**
 * Limite de jogos por semana do plano do dono do grupo (Titular: 1). `null` = sem limite.
 *
 * A semana é a de calendário local do jogo (`local_date`, segunda a domingo). Jogo cancelado não conta; concluído,
 * publicado e rascunho contam. A ocorrência da série ainda não liberada (rascunho invisível) só conta para a própria
 * série: o gestor nunca a viu, então o que ele cria, move ou publica à mão passa na frente dela, e ela fica em rascunho
 * (a liberação recusa). As rotinas da série não criam ocorrência em semana já cheia.
 */
fun interface WeeklyGameAllowance {
    fun limitFor(groupId: UUID): Int?

    companion object {
        val Unlimited = WeeklyGameAllowance { null }
    }
}

/** O plano não comporta mais um jogo na semana que começa em [weekStart]. */
class WeeklyGameLimitReachedException(val limit: Int, val weekStart: LocalDate) :
    RuntimeException("weekly game limit reached", null, false, false)

/** Segunda-feira da semana de calendário de [this]. */
fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Leitura e trava dos jogos da semana; roda na transação de quem escreve o jogo. */
interface WeeklyGameLedger {
    /** Serializa, até o fim da transação, quem cria, move ou publica jogo do grupo. */
    fun lock(groupId: UUID)

    /** Jogos não cancelados do grupo na semana de [weekStart]; [includeHidden] conta a ocorrência ainda não liberada. */
    fun count(groupId: UUID, weekStart: LocalDate, excludingGameId: UUID?, includeHidden: Boolean): Int
}

object WeeklyGameRoom {
    /** Jogo que o gestor vê: trava e recusa com [WeeklyGameLimitReachedException] se a semana já está cheia. */
    fun require(ledger: WeeklyGameLedger, limit: Int?, groupId: UUID, localDate: LocalDate, excludingGameId: UUID?) {
        if (limit == null) return
        ledger.lock(groupId)
        val week = localDate.weekStart()
        if (ledger.count(groupId, week, excludingGameId, includeHidden = false) >= limit) {
            throw WeeklyGameLimitReachedException(limit, week)
        }
    }

    /**
     * Ocorrências da série que cabem, da mais cedo para a mais tarde, contando tudo o que já existe na semana (inclusive
     * as ocorrências escondidas). Devolve na ordem recebida. Repetir uma que já está gravada é inócuo: ela conta a si
     * mesma, sai da lista e a gravação, que já ignorava a repetida, não muda.
     */
    fun <T> fitting(ledger: WeeklyGameLedger, limit: Int?, groupId: UUID, candidates: List<T>, dateOf: (T) -> LocalDate): List<T> {
        if (limit == null || candidates.isEmpty()) return candidates
        ledger.lock(groupId)
        val used = mutableMapOf<LocalDate, Int>()
        val kept = candidates.withIndex().sortedBy { dateOf(it.value) }.filter { (_, candidate) ->
            val week = dateOf(candidate).weekStart()
            val count = used.getOrPut(week) { ledger.count(groupId, week, null, includeHidden = true) }
            (count < limit).also { fits -> if (fits) used[week] = count + 1 }
        }.map { it.index }.toSet()
        return candidates.filterIndexed { index, _ -> index in kept }
    }

    /** Uma ocorrência nova da série cabe na semana (contando as escondidas)? Trava antes de contar. */
    fun hasRoomForOccurrence(ledger: WeeklyGameLedger, limit: Int?, groupId: UUID, localDate: LocalDate): Boolean {
        if (limit == null) return true
        ledger.lock(groupId)
        return ledger.count(groupId, localDate.weekStart(), null, includeHidden = true) < limit
    }
}

/** Limite do plano mais a leitura na transação da escrita: o que os comandos de jogo recebem. */
class WeeklyGameQuota(private val allowance: WeeklyGameAllowance, private val ledger: WeeklyGameLedger?) {
    fun limitFor(groupId: UUID): Int? = allowance.limitFor(groupId)

    fun require(groupId: UUID, localDate: LocalDate, excludingGameId: UUID?) {
        val limit = allowance.limitFor(groupId) ?: return
        WeeklyGameRoom.require(requireNotNull(ledger), limit, groupId, localDate, excludingGameId)
    }

    companion object {
        val Unlimited = WeeklyGameQuota(WeeklyGameAllowance.Unlimited, null)
    }
}
