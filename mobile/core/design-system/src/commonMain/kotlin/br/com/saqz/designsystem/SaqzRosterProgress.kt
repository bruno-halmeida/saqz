package br.com.saqz.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.resources.Res
import br.com.saqz.designsystem.resources.saqz_volleyball
import br.com.saqz.designsystem.theme.SaqzTheme
import org.jetbrains.compose.resources.painterResource

/** Uma marca por vaga. Em listas muito grandes a escala passa a ser contínua. */
@Composable
fun SaqzRosterProgress(
    confirmed: Int,
    capacity: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    if (capacity <= 0) return
    val fraction = (confirmed.toFloat() / capacity).coerceIn(0f, 1f)
    val motion = SaqzTheme.motion
    val fill = animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(motion.thumbDurationMillis * 2, easing = motion.emphasized),
        label = "rosterProgress",
    )
    val colors = SaqzTheme.colors
    val ball = if (compact) null else painterResource(Res.drawable.saqz_volleyball)
    val track = Color(0xFFCAD5EB)
    val blue = Color(0xFF1D4EE9)
    Canvas(
        modifier.fillMaxWidth().height(if (compact) 5.dp else 20.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
    ) {
        val height = if (compact) size.height else 6.dp.toPx()
        val gap = 2.5.dp.toPx()
        val bars = if (size.width / capacity > gap * 2) capacity else 1
        val stride = (size.width + gap) / bars
        val width = (stride - gap).coerceAtLeast(0f)
        val position = fill.value * bars
        val active = if (fill.value >= 1f) colors.successForeground else blue
        val corners = CornerRadius(2.dp.toPx())
        repeat(bars) { i ->
            val start = Offset(stride * i, (size.height - height) / 2)
            drawRoundRect(track, start, Size(width, height), corners)
            val part = (position - i).coerceIn(0f, 1f)
            if (part > 0) drawRoundRect(active, start, Size(width * part, height), corners)
        }
        if (ball != null && fill.value > 0f) {
            val x = (size.width * fill.value).coerceIn(0f, size.width)
            val diameter = 18.dp.toPx()
            drawCircle(colors.surface, radius = size.height / 2, center = Offset(x, center.y))
            drawCircle(colors.primary, radius = diameter / 2, center = Offset(x, center.y))
            drawCircle(colors.surface, radius = diameter / 2 - 1.dp.toPx(), center = Offset(x, center.y))
            translate(x - diameter / 2, center.y - diameter / 2) {
                with(ball) { draw(Size(diameter, diameter)) }
            }
        }
    }
}
