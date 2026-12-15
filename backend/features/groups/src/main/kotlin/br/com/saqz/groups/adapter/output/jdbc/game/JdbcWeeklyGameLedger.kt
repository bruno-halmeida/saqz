package br.com.saqz.groups.adapter.output.jdbc.game

import br.com.saqz.groups.application.game.WeeklyGameLedger
import org.springframework.jdbc.datasource.DataSourceUtils
import java.sql.Connection
import java.time.LocalDate
import java.util.UUID
import javax.sql.DataSource

/**
 * Jogos da semana na conexão da transação que escreve o jogo. A trava é um advisory lock de transação por grupo:
 * só quem cria, move ou publica jogo de grupo com limite semanal espera, e ela sai no commit ou no rollback.
 */
class ConnectionWeeklyGameLedger(private val connection: Connection) : WeeklyGameLedger {
    override fun lock(groupId: UUID) {
        connection.prepareStatement(LOCK).use { statement ->
            statement.setString(1, "weekly-games:$groupId")
            statement.executeQuery().close()
        }
    }

    override fun count(groupId: UUID, weekStart: LocalDate, excludingGameId: UUID?, includeHidden: Boolean): Int =
        connection.prepareStatement(COUNT).use { statement ->
            statement.setObject(1, groupId)
            statement.setObject(2, weekStart)
            statement.setObject(3, weekStart.plusDays(7))
            statement.setObject(4, excludingGameId ?: NO_GAME)
            statement.setBoolean(5, includeHidden)
            statement.executeQuery().use { result -> result.next(); result.getInt(1) }
        }

    private companion object {
        val NO_GAME = UUID(0, 0)

        const val LOCK = "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))"

        // Oculta = ocorrência da série ainda não liberada (mesma definição do conflito de horário). Jogo guardado pelo
        // congelamento (rascunho com published_at) é visível e conta.
        const val COUNT = """
            SELECT count(*) FROM games
            WHERE group_id = ?
              AND local_date >= ? AND local_date < ?
              AND status <> 'CANCELLED'
              AND id <> ?
              AND (? OR NOT (status = 'DRAFT' AND series_id IS NOT NULL AND published_at IS NULL))
        """
    }
}

/** O mesmo, na conexão da transação do Spring aberta pelo `TransactionRunner` (comandos de jogo). */
class TransactionalWeeklyGameLedger(private val dataSource: DataSource) : WeeklyGameLedger {
    override fun lock(groupId: UUID) = withConnection { it.lock(groupId) }

    override fun count(groupId: UUID, weekStart: LocalDate, excludingGameId: UUID?, includeHidden: Boolean): Int =
        withConnection { it.count(groupId, weekStart, excludingGameId, includeHidden) }

    private fun <T> withConnection(block: (WeeklyGameLedger) -> T): T {
        check(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            "weekly game limit must be checked inside the write transaction"
        }
        val connection = DataSourceUtils.getConnection(dataSource)
        try {
            return block(ConnectionWeeklyGameLedger(connection))
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource)
        }
    }
}
