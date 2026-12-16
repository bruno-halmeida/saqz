package br.com.saqz.webapp

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import br.com.saqz.designsystem.saqzDashEffect
import br.com.saqz.designsystem.saqzLinearGradient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WebBrushTest {
    @Test
    fun webDrawsTheMatchCardDividerWithoutANativeDashEffect() {
        assertNull(saqzDashEffect(length = 5f, gap = 5f))
    }

    @Test
    fun webUsesSolidPaintWithoutCreatingASkiaGradientShader() {
        val colors = listOf(Color.Blue, Color.White)
        val fallback = Color.Cyan
        assertEquals(SolidColor(fallback), saqzLinearGradient(colors, webColor = fallback))
        assertEquals(SolidColor(fallback), saqzLinearGradient(colors, webColor = fallback, end = Offset(360f, 140f)))
    }
}
