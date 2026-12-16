package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.teams.Team
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.teams_draw_team
import br.com.saqz.groups.resources.teams_result_strength
import org.jetbrains.compose.resources.stringResource

/** O servidor só devolve a força no resultado da organização. */
@Composable
internal fun TeamStrengths(teams: List<Team>) {
    if (teams.isEmpty() || teams.any { it.strength == null }) return
    val metrics = SaqzTheme.metrics
    val color = SaqzTheme.colors.onPrimary
    val type = SaqzTheme.typography
    val gap = metrics.grid
    val minWidth = metrics.grid * 11 * LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = ((maxWidth - gap * (teams.size - 1)) / teams.size).coerceAtLeast(minWidth)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(gap)) {
            teams.forEach { team ->
                Column(
                    Modifier.width(width).semantics(mergeDescendants = true) {}
                        .background(color.copy(alpha = 0.12f), RoundedCornerShape(metrics.cardRadius))
                        .padding(vertical = metrics.blockGap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
                ) {
                    Text(stringResource(Res.string.teams_draw_team, team.number), style = type.support, color = color)
                    Text(
                        decimal(requireNotNull(team.strength)),
                        style = type.display.copy(fontSize = 23.sp, lineHeight = 25.sp),
                        color = color,
                    )
                    Text(
                        stringResource(Res.string.teams_result_strength),
                        style = type.caption.copy(fontWeight = FontWeight.Medium),
                        color = color,
                    )
                }
            }
        }
    }
}
