package br.com.saqz.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.theme.SaqzTheme

/** Tom da pílula de resposta do cartão do jogo: verde para "Você vai", neutro para "Você não vai". */
enum class SaqzHomeStatusTone { Going, NotGoing }

/**
 * Pílula da própria resposta no canto do cartão do jogo ("✓ Você vai ⌄"): mostra a resposta e, no toque, abre a
 * troca. O alvo de toque tem a altura mínima de toque; a pílula visível é menor, como no protótipo da Início.
 * [contentDescription] fala a resposta inteira ("Presença confirmada") e o toque anuncia "Alterar".
 */
@Composable
fun SaqzHomeStatusButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: SaqzHomeStatusTone = SaqzHomeStatusTone.Going,
    contentDescription: String = label,
    onClickLabel: String? = null,
    enabled: Boolean = true,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val (foreground, container) = when (tone) {
        SaqzHomeStatusTone.Going -> colors.successForeground to colors.success.copy(alpha = StatusContainerAlpha)
        SaqzHomeStatusTone.NotGoing -> colors.textSecondary to colors.surfaceSoft
    }
    Box(
        modifier = modifier
            .heightIn(min = metrics.minimumTouchTarget)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .alpha(if (enabled) 1f else DisabledAlpha)
                .background(container, CircleShape)
                .heightIn(min = StatusPillHeight)
                .padding(horizontal = metrics.blockGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.subGrid),
        ) {
            if (tone == SaqzHomeStatusTone.Going) SaqzIcon(SaqzIcons.Check, tint = foreground, size = StatusIconSize)
            Text(
                text = label,
                style = SaqzTheme.typography.support.copy(fontWeight = FontWeight(700)),
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (enabled) SaqzIcon(SaqzIcons.ChevronDown, tint = foreground, size = StatusIconSize)
        }
    }
}

/**
 * Atalho em linha da Início ("Marcar jogo", "Mais ações"): cartão claro com contorno, ícone azul e rótulo escuro,
 * lado a lado na largura. Diferente do [SaqzShortcutCard] (ícone em cima), aqui o rótulo cabe numa linha só.
 */
@Composable
fun SaqzHomeShortcut(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = label,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val shape = RoundedCornerShape(metrics.cardRadius)
    Row(
        modifier = modifier
            .heightIn(min = metrics.buttonHeight)
            .clip(shape)
            .background(colors.surface, shape)
            .border(ShortcutBorder, colors.border, shape)
            .clickable(onClickLabel = contentDescription, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { this.contentDescription = contentDescription }
            .padding(horizontal = metrics.blockGap, vertical = metrics.subGrid),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.subGrid * 2, Alignment.CenterHorizontally),
    ) {
        SaqzIcon(icon = icon, tint = colors.primary)
        Text(
            text = label,
            style = SaqzTheme.typography.label,
            color = colors.textPrimary,
            maxLines = 2,
        )
    }
}

private const val StatusContainerAlpha = 0.14f
private const val DisabledAlpha = 0.6f
private val StatusPillHeight = 36.dp
private val StatusIconSize = 18.dp
private val ShortcutBorder = 1.dp

@Preview(name = "Ações da Início", widthDp = 390)
@Composable
private fun SaqzHomeActionsPreview() = SaqzTheme {
    SaqzPreviewGrid {
        SaqzHomeStatusButton(label = "Você vai", onClick = {})
        SaqzHomeStatusButton(label = "Você não vai", onClick = {}, tone = SaqzHomeStatusTone.NotGoing)
        SaqzHomeStatusButton(label = "Você vai", onClick = {}, enabled = false)
        Row(horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.blockGap)) {
            SaqzHomeShortcut(icon = SaqzIcons.Calendar, label = "Marcar jogo", onClick = {}, modifier = Modifier.weight(1f))
            SaqzHomeShortcut(icon = SaqzIcons.MoreHorizontal, label = "Mais ações", onClick = {}, modifier = Modifier.weight(1f))
        }
    }
}
