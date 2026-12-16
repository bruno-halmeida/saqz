package br.com.saqz.groups.application.teams

import br.com.saqz.groups.application.create.TransactionRunner
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Marca do aviso do pós-jogo (SORT-005), no canal FIRST_MEMBER, como o "valor por jogo". */
const val TEAM_FEEDBACK_EVENT = "TEAM_FEEDBACK"

fun teamFeedbackTitle(groupName: String) = "$groupName: os times ficaram equilibrados?"

fun teamFeedbackBody(localDate: LocalDate): String =
    "Conte como foi o jogo de ${WEEKDAYS.getValue(localDate.dayOfWeek)}, ${localDate.format(DAY_MONTH)}. " +
        "O próximo sorteio aprende com a sua resposta."

private val DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM")
private val WEEKDAYS = mapOf(
    DayOfWeek.MONDAY to "segunda", DayOfWeek.TUESDAY to "terça", DayOfWeek.WEDNESDAY to "quarta", DayOfWeek.THURSDAY to "quinta",
    DayOfWeek.FRIDAY to "sexta", DayOfWeek.SATURDAY to "sábado", DayOfWeek.SUNDAY to "domingo",
)

interface TeamFeedbackNoticeRepository {
    /** Jogos encerrados há menos de [since], com times divulgados, sem resposta e sem o aviso. */
    fun pending(now: Instant, since: Instant): List<UUID>

    /** Grava e entrega o aviso só ao dono, uma vez por jogo; falso se já foi ou se o jogo já tem resposta. */
    fun publish(gameId: UUID): Boolean
}

/**
 * Pergunta do pós-jogo por notificação (SORT-005): quando o jogo com times divulgados é encerrado, só o dono recebe o
 * aviso. Rodar de novo não repete (índice único por jogo e `request_id` fixo).
 */
class TeamFeedbackNotices(
    private val transactions: TransactionRunner,
    private val repository: TeamFeedbackNoticeRepository,
    private val clock: () -> Instant,
) {
    fun run(): Int {
        val now = clock()
        return repository.pending(now, now.minus(LOOKBACK))
            .count { game -> transactions.inTransaction { repository.publish(game) } }
    }

    private companion object {
        /** Jogo encerrado há mais tempo que isso não recebe o aviso (a primeira rodada não acorda jogos antigos). */
        val LOOKBACK: java.time.Duration = java.time.Duration.ofDays(2)
    }
}
