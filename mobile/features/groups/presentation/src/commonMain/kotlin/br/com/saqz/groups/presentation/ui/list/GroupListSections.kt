package br.com.saqz.groups.presentation.ui.list

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.saqz.designsystem.SaqzBottomSheet
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzDashedRow
import br.com.saqz.groups.presentation.ui.components.GroupWelcomeCard
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzSkeleton
import br.com.saqz.designsystem.resources.saqz_volleyball
import br.com.saqz.designsystem.saqzInitials
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.attendance.AttendanceIntent
import br.com.saqz.groups.presentation.GroupUiError
import br.com.saqz.groups.presentation.list.GroupCardGameUi
import br.com.saqz.groups.presentation.list.GroupCardUi
import br.com.saqz.groups.presentation.photo.GroupRemotePhotoRoot
import br.com.saqz.groups.presentation.ui.GroupLoadFailure
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.groups_confirm_sheet_no
import br.com.saqz.groups.resources.groups_confirm_sheet_title
import br.com.saqz.groups.resources.groups_confirm_sheet_yes
import br.com.saqz.groups.resources.groups_empty_create
import br.com.saqz.groups.resources.groups_empty_join
import br.com.saqz.groups.resources.groups_empty_owner_body
import br.com.saqz.groups.resources.groups_empty_owner_title
import br.com.saqz.groups.resources.groups_first_access_body
import br.com.saqz.groups.resources.groups_first_access_create
import br.com.saqz.groups.resources.groups_first_access_create_body
import br.com.saqz.groups.resources.groups_first_access_invite_body
import br.com.saqz.groups.resources.groups_first_access_kicker
import br.com.saqz.groups.resources.groups_first_access_paste
import br.com.saqz.groups.resources.groups_first_access_title
import br.com.saqz.groups.resources.groups_game_live
import br.com.saqz.groups.resources.groups_open_spots
import br.com.saqz.groups.resources.groups_spots_full
import br.com.saqz.groups.resources.groups_spots_going
import br.com.saqz.groups.resources.home_response_error
import br.com.saqz.groups.resources.home_response_offline
import br.com.saqz.groups.resources.subscription_paused_athlete
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import br.com.saqz.designsystem.resources.Res as DesignRes

// Medidas da linha H do desenho (gerar.py: h_row, g_media, h_when, h_vagas_section) que não são token do fluxo 10.
private val TightGap = 2.dp
private val InitialsSize = 26.sp
private val BallSize = 124.dp
private val BallOffsetX = 42.dp
private val BallOffsetY = 38.dp
private const val BALL_ALPHA = 0.07f
private val PlaceGlyph = 13.dp
private val PlaceSize = 13.sp
private val PlaceLine = 18.sp
private val BadgeWidth = 29.dp
private val BadgeRadius = 6.dp
private val BadgeWeekdaySize = 6.5.sp
private val BadgeWeekdayLine = 8.sp
private val BadgeDaySize = 11.sp
private val BadgeDayLine = 13.sp
private val BadgeTimeSize = 7.5.sp
private val BadgeTimeLine = 9.sp
private val SpotsRadius = 10.dp
private val SpotsPaddingX = 12.dp
private val SpotsPaddingY = 10.dp
private val SpotsGap = 6.dp
private val SlotHeight = 4.dp
private val SlotRadius = 2.dp
private val SlotGap = 2.dp
private val SpotsTextSize = 13.sp
private val SpotsTextLine = 16.sp
private val SheetPhoto = 48.dp
private val SheetPhotoRadius = 12.dp
private val SheetNameSize = 17.sp
private val SheetQuestionSize = 18.sp
private val SkeletonTitleWidth = 150.dp
private val SkeletonMetaWidth = 110.dp
private val SkeletonMetaHeight = 12.dp
private const val SKELETON_ROWS = 3
private val SkeletonThumb = 42.dp

/** Até aqui, um traço por vaga; acima, barra contínua (GER-003). O jogo aceita até 100 vagas. */
private const val MAX_SLOT_TICKS = 24
private val NameLine = 22.sp

/** Sem foto: fundo claro, as iniciais em Anybody e a bola do Saqz ao fundo; o fio à direita separa do texto. */
@Composable
internal fun GroupInitialsTile(
    name: String,
    modifier: Modifier = Modifier,
    textSize: TextUnit = InitialsSize,
) {
    val colors = SaqzTheme.colors
    Box(
        modifier = modifier
            .background(colors.surfaceSoft)
            .drawWithContent {
                drawContent()
                val stroke = 1.dp.toPx()
                drawLine(colors.border, Offset(size.width - stroke / 2, 0f), Offset(size.width - stroke / 2, size.height), stroke)
            }
            .clip(RectangleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(DesignRes.drawable.saqz_volleyball),
            contentDescription = null,
            colorFilter = ColorFilter.tint(colors.primary),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = BallOffsetX, y = BallOffsetY)
                .size(BallSize)
                .alpha(BALL_ALPHA),
        )
        Text(
            text = saqzInitials(name),
            style = SaqzTheme.typography.display.copy(fontSize = textSize, lineHeight = textSize),
            color = colors.primary,
        )
    }
}

/** "CERET — Quadra 2" com o pino. A quadra não se separa: o nome longo só quebra no travessão. */
@Composable
internal fun GroupPlaceLine(place: String, modifier: Modifier = Modifier) {
    val colors = SaqzTheme.colors
    val text = place.split(" — ", limit = 2).let { parts ->
        if (parts.size == 2) "${parts[0]} — ${parts[1].replace(' ', ' ')}" else place
    }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid)) {
        SaqzIcon(SaqzIcons.Pin, tint = colors.textSecondary, size = PlaceGlyph, modifier = Modifier.padding(top = TightGap))
        Text(
            text = text,
            style = SaqzTheme.typography.support.copy(fontSize = PlaceSize, lineHeight = PlaceLine),
            color = colors.textSecondary,
        )
    }
}

/** Selo de calendário: faixa azul com o dia da semana (ou "AGORA" em lima), o dia em Anybody e o horário. */
@Composable
internal fun GroupCalendarBadge(game: GroupCardGameUi, modifier: Modifier = Modifier) {
    val colors = SaqzTheme.colors
    val shape = RoundedCornerShape(BadgeRadius)
    // Selo de 29 dp fixos: o texto não cresce com a fonte do sistema (quebrava "19h/30"); dia e hora seguem no leitor de tela.
    val unscale = 1f / LocalDensity.current.fontScale
    Column(
        modifier = modifier
            .width(BadgeWidth)
            .clip(shape)
            .background(colors.surface, shape)
            .border(1.dp, colors.border, shape)
            .testTag(GroupListTags.Badge),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (game.live) stringResource(Res.string.groups_game_live) else game.weekday,
            style = SaqzTheme.typography.caption.copy(
                fontSize = BadgeWeekdaySize * unscale,
                lineHeight = BadgeWeekdayLine * unscale,
                fontWeight = FontWeight.Bold,
            ),
            color = if (game.live) colors.accent else colors.onPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().background(colors.primary).padding(vertical = 1.dp),
        )
        Text(
            text = game.day,
            style = SaqzTheme.typography.display.copy(fontSize = BadgeDaySize * unscale, lineHeight = BadgeDayLine * unscale),
            color = colors.textPrimary,
            modifier = Modifier.padding(top = TightGap),
        )
        Text(
            text = game.time,
            style = SaqzTheme.typography.caption.copy(
                fontSize = BadgeTimeSize * unscale,
                lineHeight = BadgeTimeLine * unscale,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.textPrimary,
            modifier = Modifier.padding(start = TightGap, end = TightGap, bottom = TightGap),
        )
    }
}

/**
 * As vagas como bloco próprio: um traço por vaga e, embaixo, "14 de 18 vão" e "4 vagas abertas" (ou "Completo"). Acima
 * da lotação, só "13 confirmados para 12 vagas", na linha toda.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupSpots(game: GroupCardGameUi, modifier: Modifier = Modifier) {
    val colors = SaqzTheme.colors
    val countStyle = SaqzTheme.typography.support.copy(fontSize = SpotsTextSize, lineHeight = SpotsTextLine)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceSoft, RoundedCornerShape(SpotsRadius))
            .padding(horizontal = SpotsPaddingX, vertical = SpotsPaddingY)
            .testTag(GroupListTags.Spots),
        verticalArrangement = Arrangement.spacedBy(SpotsGap),
    ) {
        if (game.capacity in 1..MAX_SLOT_TICKS) {
            Row(
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(SlotGap),
            ) {
                repeat(game.capacity) { index ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(SlotHeight)
                            .background(
                                if (index < game.confirmedCount) colors.primary else colors.border,
                                RoundedCornerShape(SlotRadius),
                            ),
                    )
                }
            }
        } else if (game.capacity > MAX_SLOT_TICKS) {
            // Acima de 24 vagas os traços viravam só vão: trilho contínuo com o preenchimento na proporção (cheio acima da
            // lotação).
            val fill = (game.confirmedCount.toFloat() / game.capacity).coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(SlotHeight)
                    .background(colors.border, RoundedCornerShape(SlotRadius))
                    // Decorativo para o leitor (o texto embaixo diz as vagas); só a tag fica, para os testes.
                    .clearAndSetSemantics { testTag = GroupListTags.SpotsTrack },
            ) {
                if (fill > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(fill)
                            .height(SlotHeight)
                            .background(colors.primary, RoundedCornerShape(SlotRadius)),
                    )
                }
            }
        }
        val over = game.overCapacityLabel
        if (over != null) {
            Text(text = over.boldLeadingNumber(colors.textPrimary), style = countStyle, color = colors.textSecondary)
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(TightGap),
            ) {
                Text(
                    text = stringResource(Res.string.groups_spots_going, game.confirmedCount, game.capacity)
                        .boldLeadingNumber(colors.textPrimary),
                    style = countStyle,
                    color = colors.textSecondary,
                )
                Text(
                    text = if (game.openSpots > 0) {
                        pluralStringResource(Res.plurals.groups_open_spots, game.openSpots, game.openSpots)
                    } else {
                        stringResource(Res.string.groups_spots_full)
                    },
                    style = countStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = if (game.openSpots > 0) colors.primary else colors.textSecondary,
                )
            }
        }
    }
}

/** "14 de 18 vão" com o "14" em semibold marinho: o número é o que se lê primeiro. */
private fun String.boldLeadingNumber(color: Color): AnnotatedString {
    val end = indexOfFirst { !it.isDigit() }.let { if (it < 0) length else it }
    return buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = color)) { append(this@boldLeadingNumber.take(end)) }
        append(this@boldLeadingNumber.drop(end))
    }
}

/**
 * A folha do "Confirmar": foto, nome, onde e o selo; as vagas; "Você vai nesse jogo?" e Vou / Não vou. Tocar fora fecha
 * sem responder. Falha mostra o aviso da Início e a folha fica.
 */
@Composable
internal fun GroupConfirmSheet(
    group: GroupCardUi?,
    responding: Boolean,
    errorText: String?,
    onRespond: (AttendanceIntent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    // Vou e Não vou no rodapé da folha: fica sempre à vista e o resumo do jogo rola por dentro se não couber.
    SaqzBottomSheet(
        open = group != null,
        onClose = onClose,
        modifier = modifier,
        splitFooter = {
            SaqzButton(
                label = stringResource(Res.string.groups_confirm_sheet_yes),
                onClick = { onRespond(AttendanceIntent.Confirm) },
                enabled = !responding,
                fullWidth = true,
                modifier = Modifier.weight(1f).testTag(GroupListTags.ConfirmYes),
            )
            SaqzButton(
                label = stringResource(Res.string.groups_confirm_sheet_no),
                onClick = { onRespond(AttendanceIntent.Decline) },
                variant = SaqzButtonVariant.Secondary,
                enabled = !responding,
                fullWidth = true,
                modifier = Modifier.weight(1f).testTag(GroupListTags.ConfirmNo),
            )
        },
    ) {
        val game = group?.nextGame ?: return@SaqzBottomSheet
        Column(
            modifier = Modifier.fillMaxWidth().testTag(GroupListTags.ConfirmSheet),
            verticalArrangement = Arrangement.spacedBy(metrics.horizontalPadding),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
            ) {
                // O fallback da foto ocupa o que o pai der: o Box fixa os 48x48 para foto e iniciais.
                Box(Modifier.size(SheetPhoto).clip(RoundedCornerShape(SheetPhotoRadius))) {
                    GroupRemotePhotoRoot(photoUrl = group.photoUrl, modifier = Modifier.fillMaxSize()) {
                        GroupInitialsTile(name = group.name, modifier = Modifier.fillMaxSize(), textSize = SheetNameSize)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TightGap)) {
                    Text(
                        text = group.name,
                        style = SaqzTheme.typography.subtitle.copy(fontSize = SheetNameSize, lineHeight = NameLine),
                        color = colors.textPrimary,
                    )
                    group.place?.let { GroupPlaceLine(it) }
                }
                GroupCalendarBadge(game)
            }
            GroupSpots(game)
            Text(
                text = stringResource(Res.string.groups_confirm_sheet_title),
                style = SaqzTheme.typography.subtitle.copy(fontSize = SheetQuestionSize, fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.padding(top = metrics.subGrid),
            )
            if (errorText != null) {
                Text(
                    text = errorText,
                    style = SaqzTheme.typography.support,
                    color = colors.errorForeground,
                    modifier = Modifier.testTag(GroupListTags.ConfirmError),
                )
            }
        }
    }
}

/** O aviso da Início para a resposta que falhou: sem conexão, grupo congelado ou o erro geral. */
@Composable
internal fun groupResponseErrorText(failed: Boolean, planPaused: Boolean, offline: Boolean): String? = when {
    offline -> stringResource(Res.string.home_response_offline)
    planPaused -> stringResource(Res.string.subscription_paused_athlete)
    failed -> stringResource(Res.string.home_response_error)
    else -> null
}

/**
 * 2o — primeiro acesso. Atleta: o azul é entrar pelo convite e a linha tracejada é criar um grupo. Dono com plano
 * ativo ([isPlanOwner]): o inverso. O destaque fica no botão azul da ação principal.
 */
@Composable
internal fun GroupListEmpty(
    onCreate: () -> Unit,
    onInvite: () -> Unit,
    modifier: Modifier = Modifier,
    isPlanOwner: Boolean = false,
) {
    val metrics = SaqzTheme.metrics
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = metrics.horizontalPadding)
            .testTag(GroupListTags.Empty),
        verticalArrangement = Arrangement.spacedBy(metrics.horizontalPadding),
    ) {
        if (isPlanOwner) {
            GroupWelcomeCard(
                kicker = null,
                title = stringResource(Res.string.groups_empty_owner_title),
                meta = stringResource(Res.string.groups_empty_owner_body),
            ) {
                SaqzButton(
                    label = stringResource(Res.string.groups_empty_create),
                    onClick = onCreate,
                    variant = SaqzButtonVariant.Primary,
                    fullWidth = true,
                    modifier = Modifier.padding(top = metrics.subGrid).testTag(GroupListTags.EmptyCreate),
                )
            }
            SaqzDashedRow(
                icon = SaqzIcons.UserPlus,
                label = stringResource(Res.string.groups_empty_join),
                supporting = stringResource(Res.string.groups_first_access_invite_body),
                onClick = onInvite,
                modifier = Modifier.testTag(GroupListTags.EmptyInvite),
            )
        } else {
            GroupWelcomeCard(
                kicker = stringResource(Res.string.groups_first_access_kicker),
                title = stringResource(Res.string.groups_first_access_title),
                meta = stringResource(Res.string.groups_first_access_body),
            ) {
                SaqzButton(
                    label = stringResource(Res.string.groups_first_access_paste),
                    onClick = onInvite,
                    variant = SaqzButtonVariant.Primary,
                    fullWidth = true,
                    modifier = Modifier.padding(top = metrics.subGrid).testTag(GroupListTags.EmptyInvite),
                )
            }
            SaqzDashedRow(
                icon = SaqzIcons.Plus,
                label = stringResource(Res.string.groups_first_access_create),
                supporting = stringResource(Res.string.groups_first_access_create_body),
                onClick = onCreate,
                modifier = Modifier.testTag(GroupListTags.EmptyCreate),
            )
        }
    }
}

/** Falha de carga não está desenhada: vazio com o erro e a saída de `Retry`. */
@Composable
internal fun GroupListFailure(
    error: GroupUiError?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GroupLoadFailure(error, onRetry, modifier.fillMaxSize(), GroupListTags.Failure)
}

/** Carregando: três cartões na forma do cartão novo (miniatura, duas linhas e o resumo do jogo). */
@Composable
internal fun GroupListSkeleton(modifier: Modifier = Modifier) {
    val metrics = SaqzTheme.metrics
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = metrics.horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        repeat(SKELETON_ROWS) {
            SaqzCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
                ) {
                    SaqzSkeleton(width = SkeletonThumb, height = SkeletonThumb, radius = metrics.inputRadius)
                    Column(verticalArrangement = Arrangement.spacedBy(metrics.grid)) {
                        SaqzSkeleton(width = SkeletonTitleWidth)
                        SaqzSkeleton(width = SkeletonMetaWidth, height = SkeletonMetaHeight)
                    }
                }
                SaqzSkeleton(height = SkeletonMetaHeight)
            }
        }
    }
}
