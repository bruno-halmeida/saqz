package br.com.saqz.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import br.com.saqz.designsystem.theme.LocalSaqzColors
import br.com.saqz.designsystem.theme.LocalSaqzMetrics
import br.com.saqz.designsystem.theme.LocalSaqzTypography
import br.com.saqz.designsystem.theme.SaqzTheme

/** Escopo das telas do organizador. Mantém a fonte da plataforma e as preferências de acessibilidade. */
@Composable
fun SaqzOrganizerTheme(content: @Composable () -> Unit) {
    val palette = SaqzTheme.colors
    val dimensions = SaqzTheme.metrics
    val type = SaqzTheme.typography
    val colors = remember(palette) {
        palette.copy(
            background = Color(0xFFDFE6F3),
            surface = Color(0xFFF7FAFF),
            surfaceSoft = Color(0xFFE2ECFF),
            primary = Color(0xFF103CD6),
            textPrimary = Color(0xFF172339),
            textSecondary = Color(0xFF465675),
            textPlaceholder = Color(0xFF5B6C87),
            border = Color(0xFFCFDBF0),
            successForeground = Color(0xFF006546),
            chrome = Color(0xFFECF1FA),
        )
    }
    val metrics = remember(dimensions) {
        dimensions.copy(
            sectionGap = 16.dp,
            cardRadius = 20.dp,
            blockRadius = 22.dp,
            sheetRadius = 24.dp,
            buttonHeight = 48.dp,
            inputRadius = 14.dp,
        )
    }
    val typography = remember(type) {
        type.copy(
            title = type.title.copy(fontSize = 18.sp, lineHeight = 23.sp, letterSpacing = (-0.032).em),
            subtitle = type.subtitle.copy(fontSize = 17.sp, fontWeight = FontWeight(660), letterSpacing = (-0.032).em),
            body = type.body.copy(fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = (-0.014).em),
            support = type.support.copy(letterSpacing = (-0.012).em),
            label = type.label.copy(letterSpacing = (-0.02).em),
            caption = type.caption.copy(fontSize = 13.sp, lineHeight = 17.sp),
            navigation = type.navigation.copy(fontSize = 12.sp, lineHeight = 15.sp),
        )
    }
    CompositionLocalProvider(
        LocalSaqzColors provides colors,
        LocalSaqzMetrics provides metrics,
        LocalSaqzTypography provides typography,
        content = content,
    )
}
