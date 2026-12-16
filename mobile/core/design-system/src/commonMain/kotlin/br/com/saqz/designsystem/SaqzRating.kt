package br.com.saqz.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.theme.SaqzTheme

/**
 * Nota de 1 a [max] em bolinhas (ficha do sorteio de times, SORT-001): toque na bolinha N dá a nota N, e as de antes
 * ficam cheias. [value] nulo = sem nota (todas vazias, com o contorno mais claro). Cada bolinha tem alvo de toque de
 * 44 e diz "[label], N de [max]" para o leitor de tela.
 */
@Composable
fun SaqzRatingDots(
    value: Int?,
    onSelect: (Int) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    max: Int = 5,
    enabled: Boolean = true,
    tagPrefix: String? = null,
) {
    val colors = SaqzTheme.colors
    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (score in 1..max) {
            val filled = value != null && score <= value
            val outline = when {
                filled -> colors.primary
                value == null -> colors.border
                else -> colors.textPlaceholder
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .selectable(selected = value == score, enabled = enabled, role = Role.RadioButton) { onSelect(score) }
                    .semantics { contentDescription = "$label, $score de $max" }
                    .then(if (tagPrefix != null) Modifier.testTag("$tagPrefix-$score") else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(DOT_SIZE)
                        .background(if (filled) colors.primary else colors.surface, CircleShape)
                        .border(2.dp, outline, CircleShape),
                )
            }
        }
    }
}

private val DOT_SIZE = 20.dp
