package br.com.saqz.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor

/**
 * No Chrome do iPhone, o Skia/Wasm pode devolver um shader nulo para o degradê
 * linear. Isso interrompe o desenho do quadro inteiro, inclusive do cabeçalho.
 */
fun saqzLinearGradient(
    colors: List<Color>,
    webColor: Color,
    end: Offset = Offset.Infinite,
): Brush = if (isWebHost) SolidColor(webColor) else Brush.linearGradient(colors, end = end)

/** Sem efeito de traço no Wasm, onde o Skia também pode retornar um ponteiro nulo para o tracejado. */
fun saqzDashEffect(length: Float, gap: Float): PathEffect? =
    if (isWebHost) null else PathEffect.dashPathEffect(floatArrayOf(length, gap))
