package br.com.saqz.groups.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.home_card_score_out
import br.com.saqz.groups.resources.home_card_score_pending
import br.com.saqz.groups.resources.home_card_score_separator
import br.com.saqz.groups.resources.home_card_score_waitlist
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Parte da ação "Ver lista". Os confirmados já aparecem no título e na barra de vagas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MatchAttendanceSummary(waiting: Int, declined: Int, pending: Int, modifier: Modifier = Modifier) {
    if (waiting == 0 && declined == 0 && pending == 0) return
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val type = SaqzTheme.typography
    val secondary = buildList {
        if (declined > 0) add(pluralStringResource(Res.plurals.home_card_score_out, declined, declined))
        if (pending > 0) add(stringResource(Res.string.home_card_score_pending, pending))
    }
    FlowRow(
        modifier.fillMaxWidth().padding(top = metrics.grid)
            .background(colors.surfaceSoft, RoundedCornerShape(metrics.blockGap))
            .padding(metrics.subGrid),
        horizontalArrangement = Arrangement.spacedBy(metrics.grid, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
    ) {
        val tint = if (waiting > 0) colors.primary else colors.textSecondary
        Row(
            Modifier.align(Alignment.CenterVertically)
                .background(tint.copy(alpha = 0.09f), RoundedCornerShape(metrics.grid))
                .padding(horizontal = metrics.grid, vertical = metrics.subGrid),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.subGrid),
        ) {
            SaqzIcon(SaqzIcons.Clock, tint = tint, size = metrics.grid * 2)
            Text(
                stringResource(Res.string.home_card_score_waitlist, waiting),
                style = if (waiting > 0) type.compactTitle else type.support.copy(fontWeight = FontWeight.Medium),
                color = tint,
            )
        }
        if (secondary.isNotEmpty()) {
            Text(
                secondary.joinToString(stringResource(Res.string.home_card_score_separator)),
                modifier = Modifier.align(Alignment.CenterVertically),
                style = type.compactMeta,
                color = colors.textSecondary,
            )
        }
    }
}
