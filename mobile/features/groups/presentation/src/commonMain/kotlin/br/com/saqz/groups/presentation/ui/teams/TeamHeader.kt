package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import br.com.saqz.designsystem.SaqzBottomSheet
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIconButton
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.resources.Res as DesignRes
import br.com.saqz.designsystem.resources.action_back
import br.com.saqz.designsystem.resources.saqz_volleyball
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.how_it_works_got_it
import br.com.saqz.groups.resources.how_it_works_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

internal object TeamHeaderTags {
    const val Title = "teams-top-title"
    const val Back = "teams-top-back"
    const val Help = "teams-top-help"
    const val CloseHelp = "teams-help-close"
}

/** A barra fica fixa. A continuação azul e os controles de cada etapa rolam com o conteúdo. */
@Composable
internal fun TeamScreenFrame(
    title: String,
    help: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val helpTitle = stringResource(Res.string.how_it_works_title)
    var showHelp by remember(help) { mutableStateOf(false) }
    Box(modifier.fillMaxSize().background(colors.background)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(if (useTeamStatusBar()) colors.primary else colors.background)
                    .windowInsetsPadding(WindowInsets.statusBars).background(colors.primary)
                    .heightIn(min = metrics.minimumTouchTarget + metrics.grid)
                    .padding(horizontal = metrics.grid),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SaqzIconButton(onBack, stringResource(DesignRes.string.action_back), Modifier.testTag(TeamHeaderTags.Back)) {
                    SaqzIcon(SaqzIcons.ChevronLeft, tint = colors.onPrimary)
                }
                Text(
                    title, textAlign = TextAlign.Center, color = colors.onPrimary,
                    style = SaqzTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() }.testTag(TeamHeaderTags.Title),
                )
                SaqzIconButton({ showHelp = true }, helpTitle, Modifier.testTag(TeamHeaderTags.Help)) {
                    SaqzIcon(SaqzIcons.CircleHelp, tint = colors.onPrimary)
                }
            }
            content()
        }
        SaqzBottomSheet(
            open = showHelp,
            onClose = { showHelp = false },
            title = helpTitle,
            description = help,
            footer = {
                SaqzButton(
                    stringResource(Res.string.how_it_works_got_it), { showHelp = false },
                    fullWidth = true, modifier = Modifier.testTag(TeamHeaderTags.CloseHelp),
                )
            },
        )
    }
}

/** O primeiro cartão pode se sobrepor à borda arredondada, sem deslocar os toques. */
@Composable
internal fun TeamHero(
    firstCard: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val shape = RoundedCornerShape(bottomStart = metrics.sheetRadius, bottomEnd = metrics.sheetRadius)
    val overlap = if (firstCard == null) Dp.Hairline else metrics.sectionGap
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(-overlap)) {
        Box(Modifier.fillMaxWidth().clip(shape).background(colors.primary)) {
            Box(Modifier.matchParentSize()) {
                Image(
                    painterResource(DesignRes.drawable.saqz_volleyball),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colors.onPrimary),
                    alpha = 0.12f,
                    modifier = Modifier.align(Alignment.TopEnd)
                        .offset(x = metrics.grid * 7, y = -metrics.grid * 6)
                        .wrapContentSize(Alignment.TopEnd, unbounded = true)
                        .size(metrics.grid * 26),
                )
            }
            Column(
                Modifier.fillMaxWidth().padding(
                    start = metrics.blockRadius, end = metrics.blockRadius,
                    top = metrics.blockGap, bottom = metrics.blockRadius + overlap,
                ),
                verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
                content = content,
            )
        }
        if (firstCard != null) Box(Modifier.fillMaxWidth().padding(horizontal = metrics.horizontalPadding)) { firstCard() }
    }
}

@Composable
internal fun TeamHeadline(text: String, modifier: Modifier = Modifier, accentPunctuation: Boolean = true) {
    val colors = SaqzTheme.colors
    Text(
        buildAnnotatedString {
            append(text)
            if (accentPunctuation && (text.endsWith('?') || text.endsWith('!'))) {
                addStyle(SpanStyle(color = colors.accent), text.lastIndex, text.length)
            }
        },
        style = SaqzTheme.typography.display.copy(fontSize = 29.sp, lineHeight = 32.sp),
        color = colors.onPrimary,
        modifier = modifier,
    )
}

@Composable
internal fun TeamHeaderLine(icon: ImageVector, text: String) {
    if (text.isBlank()) return
    val metrics = SaqzTheme.metrics
    val color = SaqzTheme.colors.onPrimary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(metrics.grid)) {
        SaqzIcon(icon, tint = color, size = metrics.photoIconSize)
        Text(text, style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.Medium), color = color)
    }
}
