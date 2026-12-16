package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.teams_divide_action
import org.jetbrains.compose.resources.stringResource

/** Abre o sorteio do jogo; zero explícito de avaliações é o único estado que recebe destaque principal. */
@Composable
internal fun TeamDrawAction(
    unratedTeamMemberCount: Int?,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    SaqzButton(
        label = stringResource(Res.string.teams_divide_action),
        onClick = onClick,
        modifier = modifier.testTag(tag),
        variant = if (unratedTeamMemberCount == 0) SaqzButtonVariant.Primary else SaqzButtonVariant.Secondary,
        fullWidth = true,
    )
}
