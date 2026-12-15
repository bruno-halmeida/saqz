package br.com.saqz.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.theme.SaqzTheme

/**
 * O "+ Lançar" que flutua sobre o Financeiro do organizador: pílula azul com sombra, alvo de
 * toque acima do mínimo. [contentDescription] substitui o rótulo para o leitor de tela quando
 * a ação precisa de mais contexto ("Novo lançamento").
 */
@Composable
fun SaqzFinanceLaunchButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    enabled: Boolean = true,
) {
    val colors = SaqzTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .shadow(10.dp, shape, ambientColor = colors.primary, spotColor = colors.primary)
            .clip(shape)
            .background(if (enabled) colors.primary else colors.disabledSurface, shape)
            .clickable(enabled = enabled, onClickLabel = contentDescription ?: label, role = Role.Button, onClick = onClick)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.grid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (enabled) colors.onPrimary else colors.disabledForeground
        SaqzIcon(SaqzIcons.Plus, tint = ink, size = 22.dp)
        Text(label, style = SaqzTheme.typography.subtitle.copy(fontWeight = FontWeight.Bold), color = ink)
    }
}

/**
 * Botão tonal pequeno no fim de uma linha ("Recebi"): fundo azul claro, texto azul, altura de
 * toque mínima. [contentDescription] diz de quem e de onde ("Recebi de Ana em Vôlei dos Cria").
 */
@Composable
fun SaqzFinanceRowButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = SaqzTheme.colors
    val shape = RoundedCornerShape(SaqzTheme.metrics.inputRadius)
    Box(
        modifier = modifier
            .heightIn(min = SaqzTheme.metrics.minimumTouchTarget)
            .clip(shape)
            .background(colors.surfaceSoft, shape)
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .padding(horizontal = 16.dp, vertical = SaqzTheme.metrics.grid),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            SaqzSpinner(size = 18.dp)
        } else {
            Text(
                label,
                style = SaqzTheme.typography.label.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) colors.primary else colors.disabledForeground,
                maxLines = 1,
            )
        }
    }
}

/**
 * Linha de escolha única dentro de folha (grupo, período): [leading] à esquerda, título e apoio,
 * valor opcional e o círculo de marcação à direita. A linha escolhida ganha fundo azul claro.
 */
@Composable
fun SaqzFinanceChoiceRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    value: String? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) colors.surfaceSoft else colors.surface)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = metrics.minimumTouchTarget)
            .padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap),
        horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke(this)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = SaqzTheme.typography.subtitle,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!supporting.isNullOrBlank()) {
                Text(supporting, style = SaqzTheme.typography.support, color = colors.textSecondary)
            }
        }
        if (value != null) {
            Text(value, style = SaqzTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
        }
        SaqzFinanceRadioMark(selected)
    }
}

@Composable
private fun SaqzFinanceRadioMark(selected: Boolean) {
    val colors = SaqzTheme.colors
    Box(
        modifier = Modifier
            .size(24.dp)
            .border(2.dp, if (selected) colors.primary else colors.textSecondary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) SaqzIcon(SaqzIcons.Check, tint = colors.primary, size = 14.dp)
    }
}

@Preview
@Composable
private fun SaqzFinanceActionsPreview() = SaqzTheme {
    SaqzOrganizerTheme {
        SaqzPreviewGrid {
            SaqzFinanceLaunchButton("Lançar", {})
            SaqzFinanceRowButton("Recebi", {}, contentDescription = "Recebi de Ana em Vôlei dos Cria")
            SaqzFinanceChoiceRow("Todos os grupos", selected = true, onClick = {}, supporting = "R$ 220 a receber", value = "R$ 800")
            SaqzFinanceChoiceRow("Saque de Quinta", selected = false, onClick = {}, supporting = "Tudo em dia", value = "R$ 260")
        }
    }
}
