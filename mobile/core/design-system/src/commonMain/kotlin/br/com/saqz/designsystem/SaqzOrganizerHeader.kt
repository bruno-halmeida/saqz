package br.com.saqz.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.saqz.designsystem.resources.Res
import br.com.saqz.designsystem.resources.action_back
import br.com.saqz.designsystem.resources.organizer_brand
import br.com.saqz.designsystem.resources.saqz_signature
import br.com.saqz.designsystem.resources.saqz_volleyball
import br.com.saqz.designsystem.theme.SaqzTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** A faixa continua sob o primeiro cartão sem deslocá-lo nem capturar os toques dele. */
@Composable
fun SaqzOrganizerHeader(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    greeting: String? = null,
    onBack: (() -> Unit)? = null,
    backLabel: String? = null,
    action: @Composable () -> Unit = {},
) {
    val colors = SaqzTheme.colors
    val type = SaqzTheme.typography
    val headerStyle = type.title.copy(fontSize = 22.sp, lineHeight = 27.sp)
    val metrics = SaqzTheme.metrics
    val ball = painterResource(Res.drawable.saqz_volleyball)
    Row(
        modifier = modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .drawWithCache {
                val height = size.height + 62.dp.toPx()
                val radius = 40.dp.toPx()
                val gradient = saqzLinearGradient(
                    colors = listOf(Color(0xFF0638DF), Color(0xFF0C3BD7), Color(0xFF1234B1)),
                    webColor = colors.primary,
                    end = Offset(size.width, height),
                )
                val diameter = (size.width * 0.40f).coerceAtMost(260.dp.toPx())
                val position = when {
                    size.width > 600.dp.toPx() -> 0.5f
                    onBack != null -> 0.69f
                    else -> 0.46f
                }
                val tint = ColorFilter.tint(Color(0xFFA0D9FF))
                onDrawBehind {
                    clipRect(bottom = height) {
                        // O topo fica reto e a curva inferior aparece nas laterais da foto.
                        drawRoundRect(
                            brush = gradient,
                            topLeft = Offset(0f, -radius),
                            size = Size(size.width, height + radius),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
                        )
                        val x = size.width * position - diameter / 2
                        val y = size.height - 52.dp.toPx() - diameter / 2
                        translate(x, y) {
                            with(ball) { draw(Size(diameter, diameter), alpha = 0.15f, colorFilter = tint) }
                        }
                    }
                }
            }
            .heightIn(min = 72.dp)
            .padding(start = if (onBack == null) metrics.horizontalPadding else metrics.subGrid)
            .padding(end = metrics.horizontalPadding, top = metrics.blockGap, bottom = metrics.blockGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            val label = backLabel ?: stringResource(Res.string.action_back)
            Box(
                Modifier.size(metrics.minimumTouchTarget).clip(CircleShape).semantics { contentDescription = label }
                    .clickable(role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                SaqzIcon(SaqzIcons.ChevronLeft, tint = colors.onPrimary, size = 25.dp)
            }
        }
        if (title == null) {
            val wide = saqzViewport().sideMenu
            if (!wide) {
                androidx.compose.foundation.Image(
                    painterResource(Res.drawable.saqz_signature),
                    stringResource(Res.string.organizer_brand),
                    modifier = Modifier.size(97.dp, 31.dp),
                )
            }
            Column(
                Modifier.weight(1f).padding(horizontal = metrics.grid),
                horizontalAlignment = if (wide) Alignment.Start else Alignment.End,
            ) {
                if (!greeting.isNullOrBlank()) {
                    Text(
                        greeting, style = if (wide) headerStyle else type.support.copy(fontWeight = FontWeight.SemiBold),
                        textAlign = if (wide) TextAlign.Start else TextAlign.End,
                        color = colors.onPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = type.caption, color = Color(0xFFE3EBFF))
            }
        } else {
            Column(Modifier.weight(1f).padding(end = metrics.grid)) {
                Text(
                    title, style = if (onBack == null) headerStyle else type.subtitle,
                    modifier = Modifier.semantics { heading() }, color = colors.onPrimary,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = type.caption, color = Color(0xFFE3EBFF))
                }
            }
        }
        action()
    }
}

@Composable
fun SaqzHeaderAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    showChevron: Boolean = false,
    showDot: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = SaqzTheme.colors
    val ink = colors.onPrimary.copy(alpha = if (enabled) 1f else 0.72f)
    val shape = if (label == null) CircleShape else RoundedCornerShape(SaqzTheme.metrics.inputRadius)
    val touch = SaqzTheme.metrics.minimumTouchTarget
    val gap = SaqzTheme.metrics.subGrid
    Box(
        modifier = modifier.then(if (label == null) Modifier.size(touch) else Modifier.heightIn(min = touch))
            .clip(shape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .then(if (label == null) Modifier.size(38.dp) else Modifier.heightIn(min = 38.dp))
                .background(ink.copy(alpha = 0.13f), shape)
                .border(1.dp, ink.copy(alpha = 0.18f), shape)
                .then(if (label == null) Modifier else Modifier.padding(horizontal = 12.dp, vertical = gap)),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SaqzIcon(icon, tint = ink, size = if (label == null) 21.dp else 17.dp)
            if (label != null) {
                Text(label, style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold), color = ink)
            }
            if (showChevron) SaqzIcon(SaqzIcons.ChevronDown, tint = ink, size = 16.dp)
        }
        if (showDot) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 11.dp, end = 11.dp)
                    .size(10.dp).background(colors.accent, CircleShape).border(1.5.dp, colors.primary, CircleShape),
            )
        }
    }
}

/** A área interativa inclui a linha toda, mesmo se o rótulo ou ícone for menor. */
@Composable
fun SaqzOrganizerAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = SaqzTheme.metrics.iconButtonSize),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
