package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonSize
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.saqzLinearGradient
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.team_ratings_action
import br.com.saqz.groups.resources.team_ratings_home
import br.com.saqz.groups.resources.team_ratings_title
import br.com.saqz.groups.resources.teams_divide
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Só a Home precisa identificar o grupo. Na lista o aviso faz parte do cartão já existente. */
@Composable
internal fun TeamRatingsNotice(
    count: Int,
    onRate: () -> Unit,
    groupName: String? = null,
    compact: Boolean = false,
) {
    if (count <= 0) return
    val action = pluralStringResource(Res.plurals.team_ratings_action, count, count)
    if (compact) {
        RatingsContent(action, null, true, onRate)
    } else {
        SaqzCard(padded = false) { RatingsContent(action, groupName, false, onRate) }
    }
}

@Composable
private fun RatingsContent(action: String, groupName: String?, compact: Boolean, onRate: () -> Unit) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val typography = SaqzTheme.typography
    val layout = if (compact) {
        Modifier.padding(vertical = metrics.blockGap)
    } else {
        Modifier.background(saqzLinearGradient(listOf(colors.surface, colors.primary.copy(alpha = 0.06f)), webColor = colors.surface))
            .padding(metrics.horizontalPadding)
    }
    Column(layout.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) metrics.grid else metrics.blockGap)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(metrics.grid)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                if (groupName != null) GroupLabel(groupName)
                Text(
                    stringResource(Res.string.team_ratings_title),
                    style = if (compact) typography.label else typography.subtitle.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                )
                if (!compact) {
                    Text(stringResource(Res.string.team_ratings_home), style = typography.support, color = colors.textSecondary)
                }
            }
            val size = when {
                compact -> metrics.iconButtonSize
                groupName == null -> metrics.grid * 7
                else -> metrics.grid * 8.5f
            }
            Image(painterResource(Res.drawable.teams_divide), contentDescription = null, modifier = Modifier.size(size))
        }
        SaqzButton(
            label = action,
            onClick = onRate,
            modifier = Modifier.testTag("team-ratings-notice"),
            size = SaqzButtonSize.Sm,
            fullWidth = true,
            trailingContent = { SaqzIcon(SaqzIcons.ArrowRight, tint = it, size = metrics.grid * 2) },
        )
    }
}

@Composable
private fun GroupLabel(name: String) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Row(
        modifier = Modifier.background(colors.primary.copy(alpha = 0.08f), CircleShape)
            .padding(horizontal = metrics.grid, vertical = metrics.subGrid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.subGrid),
    ) {
        SaqzIcon(SaqzIcons.Users, tint = colors.primary, size = metrics.grid * 2)
        Text(name, style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.Bold), color = colors.primary)
    }
}
