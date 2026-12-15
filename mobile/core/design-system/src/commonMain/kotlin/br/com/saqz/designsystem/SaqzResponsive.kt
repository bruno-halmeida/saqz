package br.com.saqz.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.resources.Res
import br.com.saqz.designsystem.resources.saqz_mark
import br.com.saqz.designsystem.theme.SaqzTheme
import org.jetbrains.compose.resources.painterResource

internal expect val isWebHost: Boolean

enum class SaqzViewport(val sideMenu: Boolean, val columns: Boolean) {
    Compact(false, false),
    Tablet(true, false),
    Wide(true, true),
    Desktop(true, true),
}

@Composable
fun saqzViewport(): SaqzViewport {
    if (!isWebHost) return SaqzViewport.Compact
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    return when {
        width >= 1160.dp -> SaqzViewport.Desktop
        width >= 960.dp -> SaqzViewport.Wide
        width >= 760.dp -> SaqzViewport.Tablet
        else -> SaqzViewport.Compact
    }
}

/** Em telas estreitas os blocos continuam na coluna original e compartilham a rolagem. */
@Composable
fun SaqzColumns(
    primary: @Composable ColumnScope.() -> Unit,
    secondary: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = Arrangement.spacedBy(SaqzTheme.metrics.sectionGap)
    if (!saqzViewport().columns) {
        Column(modifier.fillMaxWidth(), verticalArrangement = gap) {
            primary()
            secondary()
        }
        return
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = gap) {
        Column(Modifier.weight(1.15f), verticalArrangement = gap, content = primary)
        Column(Modifier.weight(1f), verticalArrangement = gap, content = secondary)
    }
}

@Composable
fun SaqzSideNav(
    items: List<SaqzNavItem>,
    activeId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val expanded = saqzViewport() == SaqzViewport.Desktop
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Column(
        modifier = modifier.width(if (expanded) 224.dp else 100.dp)
            .fillMaxHeight().background(colors.surface).verticalScroll(rememberScrollState())
            .padding(horizontal = if (expanded) metrics.horizontalPadding else metrics.grid, vertical = metrics.sectionGap)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(metrics.grid),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = metrics.sectionGap),
            horizontalArrangement = Arrangement.spacedBy(metrics.grid, if (expanded) Alignment.Start else Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(Res.drawable.saqz_mark), null, Modifier.size(40.dp))
            if (expanded) Text("Saqz", style = SaqzTheme.typography.title, color = colors.primary)
        }
        items.forEach { item ->
            val selected = activeId == item.id
            val tint = if (selected) colors.onPrimary else colors.textPrimary
            val tab = Modifier.fillMaxWidth().clip(RoundedCornerShape(metrics.cardRadius))
                .background(if (selected) colors.primary else colors.surface)
                .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(item.id) })
                .heightIn(min = metrics.minimumTouchTarget)
            if (expanded) {
                Row(
                    modifier = tab.padding(horizontal = metrics.horizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SaqzIcon(item.icon, tint = tint)
                    Text(item.label, style = SaqzTheme.typography.label, color = tint)
                }
            } else {
                Column(
                    modifier = tab.padding(vertical = metrics.grid),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
                ) {
                    SaqzIcon(item.icon, tint = tint)
                    Text(item.label, style = SaqzTheme.typography.caption, color = tint)
                }
            }
        }
    }
}

/** O mesmo conteúdo permanece em uma só lista no celular. No desktop cada painel rola separadamente. */
@Composable
fun SaqzPaneLists(
    contentPadding: PaddingValues,
    primary: LazyListScope.() -> Unit,
    modifier: Modifier = Modifier,
    secondary: LazyListScope.() -> Unit,
) {
    val spacing = Arrangement.spacedBy(SaqzTheme.metrics.blockGap)
    if (saqzViewport().columns) {
        Row(modifier) {
            LazyColumn(Modifier.weight(1f), contentPadding = contentPadding, verticalArrangement = spacing, content = primary)
            LazyColumn(Modifier.weight(1f), contentPadding = contentPadding, verticalArrangement = spacing, content = secondary)
        }
    } else {
        LazyColumn(modifier, contentPadding = contentPadding, verticalArrangement = spacing) {
            primary()
            secondary()
        }
    }
}
