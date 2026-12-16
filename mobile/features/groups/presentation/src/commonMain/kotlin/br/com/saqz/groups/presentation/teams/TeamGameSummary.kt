package br.com.saqz.groups.presentation.teams

import br.com.saqz.groups.domain.game.Game
import br.com.saqz.groups.presentation.game.gameShortMonthLabel
import br.com.saqz.groups.presentation.game.gameTimeLabel
import br.com.saqz.groups.presentation.game.gameWeekdayLabel
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.home_game_date_time
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.getString

/** Data e hora já estão no fuso do jogo. A quadra tem prioridade sobre o nome do local. */
internal suspend fun Game.teamGameSummary(): String {
    val local = runCatching { LocalDateTime.parse("${localDate}T$localTime") }.getOrNull() ?: return ""
    val schedule = getString(
        Res.string.home_game_date_time,
        local.date.dayOfWeek.gameWeekdayLabel().take(3),
        "${local.day} ${gameShortMonthLabel(local.month.ordinal + 1).lowercase()}",
        local.gameTimeLabel().removeSuffix("00"),
    )
    val place = venue.court?.trim().orEmpty().ifBlank { venue.name.trim() }
    return if (place.isBlank()) schedule else "$schedule · $place"
}
