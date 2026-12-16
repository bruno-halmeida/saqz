package br.com.saqz.groups.presentation.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzDivider
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzOrganizerAction
import br.com.saqz.designsystem.SaqzRosterProgress
import br.com.saqz.designsystem.SaqzSelectPill
import br.com.saqz.designsystem.SaqzSelectPillTone
import br.com.saqz.designsystem.SaqzStatusChip
import br.com.saqz.designsystem.SaqzTextLink
import br.com.saqz.designsystem.saqzInitials
import br.com.saqz.designsystem.theme.SaqzColorTokens
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.group.GroupRole
import br.com.saqz.groups.presentation.list.GroupCardAttendance
import br.com.saqz.groups.presentation.list.GroupCardGameUi
import br.com.saqz.groups.presentation.list.GroupCardUi
import br.com.saqz.groups.presentation.photo.GroupRemotePhotoRoot
import br.com.saqz.groups.presentation.ui.teams.TeamRatingsNotice
import br.com.saqz.groups.presentation.ui.teams.TeamDrawAction
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.game_response_confirmed_summary
import br.com.saqz.groups.resources.group_details_people_count
import br.com.saqz.groups.resources.group_details_people_count_one
import br.com.saqz.groups.resources.groups_open_spots
import br.com.saqz.groups.resources.groups_org_answer
import br.com.saqz.groups.resources.groups_org_answer_out
import br.com.saqz.groups.resources.groups_org_closed
import br.com.saqz.groups.resources.groups_org_live
import br.com.saqz.groups.resources.groups_org_open_game
import br.com.saqz.groups.resources.groups_org_open_group
import br.com.saqz.groups.resources.groups_org_pair
import br.com.saqz.groups.resources.groups_org_role_admin
import br.com.saqz.groups.resources.groups_org_role_athlete
import br.com.saqz.groups.resources.groups_org_role_owner
import br.com.saqz.groups.resources.groups_org_schedule
import br.com.saqz.groups.resources.groups_org_schedule_description
import br.com.saqz.groups.resources.home_no_game_hero_title
import br.com.saqz.groups.resources.home_upcoming_status_going
import br.com.saqz.groups.resources.home_upcoming_status_waitlisted
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// Medidas do cartão `.team-card` do protótipo (organizador-topbar.html) que não são token.
private val TitleRowMinHeight = 72.dp
private val ThumbSize = 42.dp
private val ThumbRadius = 14.dp
private val ThumbInitialsSize = 14.sp
private val NameSize = 17.sp
private val CalendarWidth = 40.dp
private val CalendarMinHeight = 45.dp
private val CalendarRadius = 12.dp
private val NoGameMinHeight = 58.dp
private val SmallIcon = 15.dp
private val RowIcon = 20.dp
private val StateMinHeight = 40.dp
private const val CALENDAR_ALPHA = 0.12f
private const val MONOGRAM_ALPHA = 0.16f

/**
 * Um grupo na lista (GER-003): a linha de título (miniatura, nome, papel e pessoas) abre o grupo; embaixo, o resumo do
 * próximo jogo — data, horário, local, a sua resposta, as presenças e a barra — ou "Sem jogo marcado" com o "Marcar" de
 * quem administra. O "Responder" abre a folha do Confirmar, como fazia o botão da foto.
 */
@Composable
internal fun GroupListCard(
    group: GroupCardUi,
    onOpen: () -> Unit,
    onConfirm: () -> Unit,
    onCreateGame: () -> Unit,
    onRate: () -> Unit,
    onOpenTeamDraw: (gameId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = SaqzTheme.metrics
    SaqzCard(modifier = modifier, padded = false) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = metrics.horizontalPadding)) {
            GroupCardTitle(group = group, onOpen = onOpen)
            SaqzDivider()
            val game = group.nextGame
            if (game != null) {
                GroupCardGame(group = group, game = game, onOpen = onOpen, onConfirm = onConfirm)
                if (group.isAdmin && group.unratedTeamMemberCount != null && game.gameId.isNotBlank()) {
                    TeamDrawAction(
                        unratedTeamMemberCount = group.unratedTeamMemberCount,
                        onClick = { onOpenTeamDraw(game.gameId) },
                        tag = GroupListTags.teamDraw(group.id),
                        modifier = Modifier.padding(bottom = metrics.blockGap),
                    )
                }
            } else {
                GroupCardNoGame(group = group, onCreateGame = onCreateGame)
            }
            val unrated = group.unratedTeamMemberCount ?: 0
            if (group.isAdmin && unrated > 0) {
                SaqzDivider()
                TeamRatingsNotice(unrated, onRate, compact = true)
            }
        }
    }
}

@Composable
private fun GroupCardTitle(group: GroupCardUi, onOpen: () -> Unit) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val openLabel = stringResource(Res.string.groups_org_open_group, group.name)
    SaqzOrganizerAction(
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TitleRowMinHeight)
            .semantics { contentDescription = openLabel }
            .testTag(GroupListTags.group(group.id)),
    ) {
        GroupThumb(group = group)
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = metrics.blockGap),
            verticalArrangement = Arrangement.spacedBy(metrics.subGrid / 2),
        ) {
            Text(
                text = group.name,
                style = SaqzTheme.typography.subtitle.copy(fontSize = NameSize, fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = roleLine(group.role, group.memberCount),
                style = SaqzTheme.typography.support,
                color = colors.textSecondary,
                // A tag "admin" continua sendo do grupo que a pessoa administra (contrato do e2e da lista).
                modifier = if (group.isAdmin) Modifier.testTag(GroupListTags.admin(group.id)) else Modifier,
            )
        }
        SaqzIcon(SaqzIcons.ChevronRight, tint = colors.textSecondary, size = RowIcon)
    }
}

/** "Organizador · 20 pessoas"; sem a contagem, só o papel. */
@Composable
internal fun roleLine(role: GroupRole, memberCount: Int?): String {
    val roleLabel = stringResource(
        when (role) {
            GroupRole.OWNER -> Res.string.groups_org_role_owner
            GroupRole.ADMIN -> Res.string.groups_org_role_admin
            GroupRole.ATHLETE -> Res.string.groups_org_role_athlete
        },
    )
    val people = when {
        memberCount == null || memberCount <= 0 -> return roleLabel
        memberCount == 1 -> stringResource(Res.string.group_details_people_count_one)
        else -> stringResource(Res.string.group_details_people_count, memberCount)
    }
    return stringResource(Res.string.groups_org_pair, roleLabel, people)
}

/** A foto do grupo em miniatura; sem foto (ou se ela não carregar), o monograma num tom derivado do nome. */
@Composable
private fun GroupThumb(group: GroupCardUi) {
    val shape = RoundedCornerShape(ThumbRadius)
    Box(Modifier.size(ThumbSize).clip(shape).clearAndSetSemantics {}) {
        GroupRemotePhotoRoot(photoUrl = group.photoUrl, modifier = Modifier.fillMaxSize()) {
            GroupMonogram(name = group.name, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun GroupMonogram(name: String, modifier: Modifier = Modifier, textSize: TextUnit = ThumbInitialsSize) {
    val (fill, ink) = SaqzTheme.colors.monogramTone(name)
    Box(modifier = modifier.background(fill), contentAlignment = Alignment.Center) {
        Text(
            text = saqzInitials(name),
            style = SaqzTheme.typography.label.copy(fontSize = textSize, fontWeight = FontWeight.Bold),
            color = ink,
        )
    }
}

/** O tom do monograma sai do nome: o mesmo grupo tem sempre a mesma cor, e grupos vizinhos tendem a variar. */
private fun SaqzColorTokens.monogramTone(name: String): Pair<Color, Color> {
    val tones = listOf(
        primary.copy(alpha = MONOGRAM_ALPHA) to primary,
        success.copy(alpha = MONOGRAM_ALPHA) to successForeground,
        warning.copy(alpha = MONOGRAM_ALPHA) to warningForeground,
        textSecondary.copy(alpha = MONOGRAM_ALPHA) to textPrimary,
    )
    val index = name.fold(0) { acc, char -> (acc * 31 + char.code) and Int.MAX_VALUE } % tones.size
    return tones[index]
}

@Composable
private fun GroupCardGame(
    group: GroupCardUi,
    game: GroupCardGameUi,
    onOpen: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val whenLabel = stringResource(
        Res.string.groups_org_pair,
        game.dayLabel.ifEmpty { game.weekday },
        game.time,
    )
    val openGame = stringResource(Res.string.groups_org_open_game, group.name)
    Column(modifier = Modifier.fillMaxWidth().padding(top = metrics.blockGap, bottom = metrics.horizontalPadding)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.grid),
        ) {
            SaqzOrganizerAction(
                onClick = onOpen,
                modifier = Modifier.weight(1f).semantics { contentDescription = openGame },
            ) {
                GroupCardCalendar(day = game.day, month = game.month)
                Column(
                    modifier = Modifier.weight(1f).padding(start = metrics.blockGap),
                    verticalArrangement = Arrangement.spacedBy(metrics.subGrid / 2),
                ) {
                    Text(
                        text = whenLabel,
                        style = SaqzTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                    )
                    group.place?.let { place ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(metrics.subGrid),
                        ) {
                            SaqzIcon(SaqzIcons.Pin, tint = colors.textSecondary, size = SmallIcon)
                            Text(
                                text = place,
                                style = SaqzTheme.typography.support,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            GroupCardStatus(group = group, game = game, onConfirm = onConfirm)
        }
        GroupCardRoster(game = game)
        SaqzRosterProgress(confirmed = game.confirmedCount, capacity = game.capacity, compact = true)
    }
}

/** Bloco da data: "18" e "DEZ". Sem o mês (dado antigo) fica só o dia. */
@Composable
private fun GroupCardCalendar(day: String, month: String) {
    val colors = SaqzTheme.colors
    Column(
        modifier = Modifier
            .widthIn(min = CalendarWidth)
            .heightIn(min = CalendarMinHeight)
            .clip(RoundedCornerShape(CalendarRadius))
            .background(colors.primary.copy(alpha = CALENDAR_ALPHA))
            .testTag(GroupListTags.Badge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = day, style = SaqzTheme.typography.dateDay, color = colors.primary, maxLines = 1)
        if (month.isNotEmpty()) {
            Text(text = month, style = SaqzTheme.typography.dateMonth, color = colors.primary, maxLines = 1)
        }
    }
}

/**
 * A sua resposta, à direita da data: "Responder" é o único que age (abre a folha do Confirmar); os outros são rótulo.
 * Em andamento vale "Em jogo".
 */
@Composable
private fun GroupCardStatus(group: GroupCardUi, game: GroupCardGameUi, onConfirm: () -> Unit) {
    val statusTag = Modifier.testTag(GroupListTags.status(group.id))
    when {
        game.live -> SaqzStatusChip(
            text = stringResource(Res.string.groups_org_live),
            tone = SaqzChipTone.Success,
            dot = true,
            modifier = statusTag,
        )
        game.attendance == GroupCardAttendance.Pending -> SaqzSelectPill(
            label = stringResource(Res.string.groups_org_answer),
            onClick = onConfirm,
            tone = SaqzSelectPillTone.Brand,
            modifier = Modifier.testTag(GroupListTags.confirm(group.id)),
        )
        game.attendance == GroupCardAttendance.Going -> SaqzStatusChip(
            text = stringResource(Res.string.home_upcoming_status_going),
            tone = SaqzChipTone.Success,
            icon = SaqzIcons.Check,
            modifier = statusTag,
        )
        game.attendance == GroupCardAttendance.Waitlisted -> SaqzStatusChip(
            text = stringResource(Res.string.home_upcoming_status_waitlisted),
            tone = SaqzChipTone.Warning,
            dot = true,
            modifier = statusTag,
        )
        else -> SaqzStatusChip(
            text = stringResource(Res.string.groups_org_answer_out),
            tone = SaqzChipTone.Neutral,
            modifier = statusTag,
        )
    }
}

/**
 * "17 de 18 confirmados" e, à direita, "4 vagas abertas" ou "Jogo fechado!". Acima da lotação, só "13 confirmados
 * para 12 vagas".
 */
@Composable
private fun GroupCardRoster(game: GroupCardGameUi) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = StateMinHeight).testTag(GroupListTags.Spots),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.grid),
    ) {
        Text(
            text = game.overCapacityLabel ?: pluralStringResource(
                Res.plurals.game_response_confirmed_summary,
                game.capacity,
                game.confirmedCount,
                game.capacity,
            ),
            style = SaqzTheme.typography.support,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        if (game.overCapacityLabel == null) {
            Text(
                text = if (game.openSpots > 0) {
                    pluralStringResource(Res.plurals.groups_open_spots, game.openSpots, game.openSpots)
                } else {
                    stringResource(Res.string.groups_org_closed)
                },
                style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
                color = colors.primary,
            )
        }
    }
}

@Composable
private fun GroupCardNoGame(group: GroupCardUi, onCreateGame: () -> Unit) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = NoGameMinHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.grid),
    ) {
        SaqzIcon(SaqzIcons.Calendar, tint = colors.textSecondary, size = RowIcon)
        Text(
            text = stringResource(Res.string.home_no_game_hero_title),
            style = SaqzTheme.typography.support,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        if (group.isAdmin) {
            val description = stringResource(Res.string.groups_org_schedule_description, group.name)
            SaqzTextLink(
                label = stringResource(Res.string.groups_org_schedule),
                onClick = onCreateGame,
                style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.Bold),
                touchTarget = true,
                modifier = Modifier
                    .semantics { contentDescription = description }
                    .testTag(GroupListTags.schedule(group.id)),
            )
        }
    }
}
