package br.com.saqz.groups.presentation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.theme.SaqzTheme

/** O primeiro acesso tem o mesmo fundo claro do cartão de jogo, também na aba Grupos. */
@Composable
internal fun GroupWelcomeCard(
    title: String,
    meta: String,
    modifier: Modifier = Modifier,
    kicker: String? = null,
    actions: @Composable () -> Unit,
) {
    val colors = SaqzTheme.colors
    val type = SaqzTheme.typography
    SaqzCard(modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.grid),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SaqzIcon(SaqzIcons.Users, tint = colors.primary)
            if (kicker != null) Text(kicker, style = type.eyebrow, color = colors.primary)
        }
        Text(title, style = type.title, color = colors.textPrimary, modifier = Modifier.semantics { heading() })
        Text(meta, style = type.body, color = colors.textSecondary)
        actions()
    }
}
