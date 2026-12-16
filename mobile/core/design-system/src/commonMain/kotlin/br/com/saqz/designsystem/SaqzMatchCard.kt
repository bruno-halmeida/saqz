package br.com.saqz.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.resources.Res
import br.com.saqz.designsystem.resources.match_confirmed
import br.com.saqz.designsystem.resources.match_count
import br.com.saqz.designsystem.resources.match_full
import br.com.saqz.designsystem.resources.match_place
import br.com.saqz.designsystem.resources.match_place_pending
import br.com.saqz.designsystem.resources.match_roster
import br.com.saqz.designsystem.resources.match_single
import br.com.saqz.designsystem.theme.SaqzTheme
import org.jetbrains.compose.resources.stringResource

/** Próximo jogo do Início e do detalhe. A jornada decide quais ações a pessoa pode executar. */
@Composable
fun SaqzMatchCard(
    title: String,
    day: String,
    month: String,
    weekday: String,
    time: String,
    venue: String,
    confirmed: Int,
    capacity: Int,
    onRoster: () -> Unit,
    modifier: Modifier = Modifier,
    rosterModifier: Modifier = Modifier,
    venueModifier: Modifier = Modifier,
    onTitle: (() -> Unit)? = null,
    onVenue: (() -> Unit)? = null,
    photo: (@Composable () -> Unit)? = null,
    status: (@Composable () -> Unit)? = null,
    rosterSummary: @Composable () -> Unit = {},
    showFooter: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val shape = RoundedCornerShape(metrics.blockRadius)
    Column(modifier.fillMaxWidth().shadow(3.dp, shape).background(colors.surface, shape)) {
        if (photo != null) {
            Box(Modifier.fillMaxWidth().heightIn(max = 228.dp).aspectRatio(2.32f)) { photo() }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = metrics.horizontalPadding)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 54.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.grid),
            ) {
                Row(
                    Modifier.weight(1f).withAction(onTitle),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title, Modifier.weight(1f, fill = false), color = colors.textPrimary,
                        style = SaqzTheme.typography.subtitle.copy(fontWeight = FontWeight.Bold),
                    )
                    if (onTitle != null) SaqzIcon(SaqzIcons.ChevronRight, tint = colors.textSecondary, size = 17.dp)
                }
                status?.invoke()
            }
            MatchSchedule(day, month, weekday, time, venue, onVenue, venueModifier)
            SaqzDivider()
            SaqzOrganizerAction(onRoster, rosterModifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(bottom = metrics.blockGap)) {
                    MatchRoster(confirmed, capacity)
                    SaqzRosterProgress(confirmed, capacity)
                    rosterSummary()
                }
            }
        }
        if (showFooter) MatchActions(content)
    }
}

@Composable
private fun Modifier.withAction(action: (() -> Unit)?): Modifier = if (action == null) this else {
    clip(RoundedCornerShape(SaqzTheme.metrics.grid))
        .clickable(role = Role.Button, onClick = action)
        .heightIn(min = SaqzTheme.metrics.iconButtonSize)
}

@Composable
private fun MatchSchedule(
    day: String,
    month: String,
    weekday: String,
    time: String,
    venue: String,
    onVenue: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val type = SaqzTheme.typography
    Row(
        Modifier.fillMaxWidth().padding(bottom = metrics.blockGap).height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(0.46f).padding(end = metrics.grid),
            horizontalArrangement = Arrangement.spacedBy(metrics.grid),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (day.isNotBlank()) {
                Column(
                    modifier = Modifier.widthIn(min = 44.dp).heightIn(min = 48.dp)
                        .background(colors.primary, RoundedCornerShape(metrics.blockGap))
                        .padding(horizontal = metrics.subGrid),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(day, color = colors.onPrimary, style = type.dateDay)
                    if (month.isNotBlank()) Text(month, color = colors.onPrimary, style = type.dateMonth)
                }
            }
            Column {
                if (weekday.isNotBlank()) Text(weekday, color = colors.textSecondary, style = type.caption)
                Text(time, color = colors.textPrimary, style = type.subtitle)
            }
        }
        SaqzDivider(vertical = true, modifier = Modifier.padding(vertical = metrics.subGrid))
        Column(
            modifier = Modifier.weight(0.54f).then(modifier).withAction(onVenue).padding(start = metrics.blockGap),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                SaqzIcon(SaqzIcons.Pin, tint = colors.primary, size = 15.dp)
                Text(stringResource(Res.string.match_place), color = colors.textSecondary, style = type.caption)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    venue.ifBlank { stringResource(Res.string.match_place_pending) },
                    Modifier.weight(1f, fill = false), color = colors.textPrimary, style = type.subtitle,
                )
                if (onVenue != null) SaqzIcon(SaqzIcons.ChevronRight, tint = colors.textSecondary, size = 16.dp)
            }
        }
    }
}

@Composable
private fun MatchRoster(confirmed: Int, capacity: Int) {
    val colors = SaqzTheme.colors
    val type = SaqzTheme.typography
    val count = if (capacity > 0) stringResource(Res.string.match_count, confirmed, capacity) else confirmed.toString()
    val full = capacity > 0 && confirmed == capacity
    val format = if (confirmed == 1) Res.string.match_single else Res.string.match_confirmed
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = SaqzTheme.metrics.iconButtonSize),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid),
    ) {
        Text(
            text = if (full) stringResource(Res.string.match_full, confirmed, capacity) else stringResource(format, count),
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (full) colors.successForeground else colors.textPrimary,
            style = type.subtitle.copy(fontWeight = FontWeight.Bold),
        )
        Text(stringResource(Res.string.match_roster), color = colors.primary, style = type.compactTitle)
        SaqzIcon(SaqzIcons.ChevronRight, tint = colors.primary, size = 16.dp)
    }
}

@Composable
private fun MatchActions(content: @Composable ColumnScope.() -> Unit) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.surfaceSoft)
            .drawWithCache {
                val dash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
                onDrawWithContent {
                    drawContent()
                    if (size.height > 0) {
                        drawLine(colors.primary.copy(alpha = 0.3f), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx(), pathEffect = dash)
                        drawCircle(colors.background, 6.dp.toPx(), Offset.Zero)
                        drawCircle(colors.background, 6.dp.toPx(), Offset(size.width, 0f))
                    }
                }
            }
            .padding(horizontal = metrics.horizontalPadding)
            // O rodapé vazio não reserva espaço em partidas sem ações.
            .layout { measurable, constraints ->
                val child = measurable.measure(constraints)
                val pad = if (child.height > 0) metrics.blockGap.roundToPx() else 0
                layout(child.width, child.height + pad * 2) { child.placeRelative(0, pad) }
            },
        verticalArrangement = Arrangement.spacedBy(metrics.grid),
        content = content,
    )
}
