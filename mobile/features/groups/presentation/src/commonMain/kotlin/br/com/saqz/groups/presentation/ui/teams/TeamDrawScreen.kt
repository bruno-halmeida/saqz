package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.saqz.designsystem.ObserveAsEvents
import br.com.saqz.designsystem.RefreshWhenVisible
import br.com.saqz.designsystem.SaqzBottomSheet
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzEmptyState
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIconButton
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzMemberRow
import br.com.saqz.designsystem.SaqzSectionHeader
import br.com.saqz.designsystem.SaqzSheetAction
import br.com.saqz.designsystem.SaqzSpinner
import br.com.saqz.designsystem.SaqzStatusChip
import br.com.saqz.designsystem.SaqzStepper
import br.com.saqz.designsystem.SaqzTextLink
import br.com.saqz.designsystem.SaqzToast
import br.com.saqz.designsystem.SaqzToastText
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.athlete.AthletePosition
import br.com.saqz.groups.domain.teams.DrawParticipant
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.domain.teams.Team
import br.com.saqz.groups.domain.teams.TeamDraw
import br.com.saqz.groups.domain.teams.TeamPlayer
import br.com.saqz.groups.domain.teams.TeamSkills
import br.com.saqz.groups.presentation.teams.TeamDrawBusy
import br.com.saqz.groups.presentation.teams.TeamDrawEffect
import br.com.saqz.groups.presentation.teams.TeamDrawIntent
import br.com.saqz.groups.presentation.teams.TeamDrawNotice
import br.com.saqz.groups.presentation.teams.TeamDrawPhase
import br.com.saqz.groups.presentation.teams.TeamDrawState
import br.com.saqz.groups.presentation.teams.TeamDrawViewModel
import br.com.saqz.groups.presentation.ui.singularLabel
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.teams_setup_headline
import br.com.saqz.groups.resources.teams_setup_help
import br.com.saqz.groups.resources.teams_result_title
import br.com.saqz.groups.resources.teams_result_headline
import br.com.saqz.groups.resources.teams_result_published
import br.com.saqz.groups.resources.teams_result_private
import br.com.saqz.groups.resources.teams_result_public
import br.com.saqz.groups.resources.teams_result_help
import br.com.saqz.groups.resources.teams_result_shared_help
import br.com.saqz.groups.resources.teams_draw_equal_sizes
import br.com.saqz.groups.resources.teams_card_retry
import br.com.saqz.groups.resources.teams_draw_again
import br.com.saqz.groups.resources.teams_draw_and
import br.com.saqz.groups.resources.teams_draw_average_tag
import br.com.saqz.groups.resources.teams_draw_button
import br.com.saqz.groups.resources.teams_draw_cancel
import br.com.saqz.groups.resources.teams_draw_change_list
import br.com.saqz.groups.resources.teams_draw_closed
import br.com.saqz.groups.resources.teams_draw_conflict
import br.com.saqz.groups.resources.teams_draw_draft_notice
import br.com.saqz.groups.resources.teams_draw_failed
import br.com.saqz.groups.resources.teams_draw_guest_of
import br.com.saqz.groups.resources.teams_draw_guest_of_female
import br.com.saqz.groups.resources.teams_draw_guest_of_male
import br.com.saqz.groups.resources.teams_draw_here
import br.com.saqz.groups.resources.teams_draw_here_hint
import br.com.saqz.groups.resources.teams_draw_late
import br.com.saqz.groups.resources.teams_draw_late_done
import br.com.saqz.groups.resources.teams_draw_late_empty
import br.com.saqz.groups.resources.teams_draw_late_tag
import br.com.saqz.groups.resources.teams_draw_late_title
import br.com.saqz.groups.resources.teams_draw_load_failed
import br.com.saqz.groups.resources.teams_draw_min
import br.com.saqz.groups.resources.teams_draw_move
import br.com.saqz.groups.resources.teams_draw_player_actions
import br.com.saqz.groups.resources.teams_draw_player_score
import br.com.saqz.groups.resources.teams_draw_old_published
import br.com.saqz.groups.resources.teams_draw_publish
import br.com.saqz.groups.resources.teams_draw_published_done
import br.com.saqz.groups.resources.teams_draw_published_notice
import br.com.saqz.groups.resources.teams_draw_rate
import br.com.saqz.groups.resources.teams_draw_remove
import br.com.saqz.groups.resources.teams_draw_selected
import br.com.saqz.groups.resources.teams_draw_setter
import br.com.saqz.groups.resources.teams_draw_share
import br.com.saqz.groups.resources.teams_draw_share_failed
import br.com.saqz.groups.resources.teams_draw_sizes
import br.com.saqz.groups.resources.teams_draw_strength
import br.com.saqz.groups.resources.teams_draw_swap_done
import br.com.saqz.groups.resources.teams_draw_swap_hint
import br.com.saqz.groups.resources.teams_draw_team
import br.com.saqz.groups.resources.teams_draw_teams
import br.com.saqz.groups.resources.teams_draw_title
import br.com.saqz.groups.resources.teams_draw_unrated_hint
import br.com.saqz.groups.resources.teams_draw_unrated_title
import br.com.saqz.groups.resources.teams_female
import br.com.saqz.groups.resources.teams_gender_female
import br.com.saqz.groups.resources.teams_gender_male
import br.com.saqz.groups.resources.teams_male
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

object TeamDrawTags {
    const val Screen = "team-draw"
    const val Draw = "team-draw-draw"
    const val Redraw = "team-draw-redraw"
    const val Publish = "team-draw-publish"
    const val Share = "team-draw-share"
    const val Late = "team-draw-late"
    const val ChangeList = "team-draw-change-list"
    const val Teams = "team-draw-teams"
    const val Notice = "team-draw-notice"

    fun present(key: PlayerKey) = "team-draw-present-${key.memberId}-${key.guestSeq}"

    fun rate(key: PlayerKey) = "team-draw-rate-${key.memberId}-${key.guestSeq}"

    fun player(key: PlayerKey) = "team-draw-player-${key.memberId}-${key.guestSeq}"

    fun score(key: PlayerKey) = "team-draw-score-${key.memberId}-${key.guestSeq}"

    fun actions(key: PlayerKey) = "team-draw-actions-${key.memberId}-${key.guestSeq}"

    fun team(number: Int) = "team-draw-team-$number"

    fun move(number: Int) = "team-draw-move-$number"

    const val Remove = "team-draw-remove"

    fun late(key: PlayerKey) = "team-draw-late-${key.memberId}-${key.guestSeq}"
}

/** Sortear times (SORT-002 a SORT-004), dono e admins. */
@Composable
fun TeamDrawRoot(
    groupId: String,
    gameId: String,
    onBack: () -> Unit,
    onRateMember: (userId: String, mixed: Boolean) -> Unit,
    onRateGuest: (name: String, hostName: String?, gender: AthleteGender?, mixed: Boolean) -> Unit,
) {
    val viewModel: TeamDrawViewModel = koinViewModel(key = "team-draw/$groupId/$gameId", parameters = { parametersOf(groupId, gameId) })
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Volta da ficha avaliada: quem estava sem ficha passa a ter.
    RefreshWhenVisible { viewModel.onIntent(TeamDrawIntent.Refresh) }
    ObserveAsEvents(viewModel.effects) { effect ->
        when (effect) {
            is TeamDrawEffect.RateMember -> onRateMember(effect.userId, effect.mixed)
            is TeamDrawEffect.RateGuest -> onRateGuest(effect.name, effect.hostName, effect.gender, effect.mixed)
        }
    }
    TeamDrawScreen(state, viewModel::onIntent, onBack)
}

@Composable
internal fun TeamDrawScreen(state: TeamDrawState, onIntent: (TeamDrawIntent) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val metrics = SaqzTheme.metrics
    Box(modifier.fillMaxSize().background(SaqzTheme.colors.background).testTag(TeamDrawTags.Screen)) {
        val result = state.draw.takeIf { state.phase == TeamDrawPhase.Result }
        val help = when {
            result == null -> Res.string.teams_setup_help
            result.published -> Res.string.teams_result_shared_help
            else -> Res.string.teams_result_help
        }
        val title = if (result == null) {
            state.groupName.ifBlank { stringResource(Res.string.teams_draw_title) }
        } else {
            stringResource(Res.string.teams_result_title)
        }
        TeamScreenFrame(
            title = title,
            help = stringResource(help),
            onBack = onBack,
        ) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SaqzSpinner() }
                state.loadFailed -> Column(Modifier.fillMaxSize().padding(metrics.horizontalPadding)) {
                    SaqzEmptyState(
                        title = stringResource(Res.string.teams_draw_load_failed),
                        action = stringResource(Res.string.teams_card_retry),
                        onAction = { onIntent(TeamDrawIntent.Retry) },
                    )
                }
                result == null -> TeamSetupContent(state, onIntent, Modifier.weight(1f))
                else -> TeamResultContent(state, result, onIntent, Modifier.weight(1f))
            }
        }
        state.playerSheet?.let { TeamPlayerSheet(state, it, onIntent) }
        if (state.lateSheetOpen) TeamLateSheet(state, onIntent)
        SaqzToast(
            visible = state.notice != null,
            onDismiss = { onIntent(TeamDrawIntent.DismissNotice) },
            modifier = Modifier.align(Alignment.BottomCenter).padding(metrics.horizontalPadding).testTag(TeamDrawTags.Notice),
        ) {
            state.notice?.let { SaqzToastText(noticeText(it)) }
        }
    }
}

@Composable
private fun noticeText(notice: TeamDrawNotice): String = when (notice) {
    TeamDrawNotice.Conflict -> stringResource(Res.string.teams_draw_conflict)
    TeamDrawNotice.Closed -> stringResource(Res.string.teams_draw_closed)
    TeamDrawNotice.Failed -> stringResource(Res.string.teams_draw_failed)
    TeamDrawNotice.Min -> stringResource(Res.string.teams_draw_min)
    TeamDrawNotice.Published -> stringResource(Res.string.teams_draw_published_done)
    TeamDrawNotice.ShareFailed -> stringResource(Res.string.teams_draw_share_failed)
    is TeamDrawNotice.Swapped -> stringResource(Res.string.teams_draw_swap_done, notice.first, notice.second)
    is TeamDrawNotice.Late -> stringResource(Res.string.teams_draw_late_done, notice.name, notice.team)
}

@Composable
private fun TeamSetupContent(state: TeamDrawState, onIntent: (TeamDrawIntent) -> Unit, modifier: Modifier = Modifier) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            TeamHero(firstCard = { TeamCountCard(state, onIntent) }) {
                TeamHeadline(stringResource(Res.string.teams_setup_headline))
                TeamHeaderLine(SaqzIcons.Calendar, state.gameSummary.ifBlank { state.header })
            }
            Column(
                Modifier.fillMaxWidth().padding(metrics.horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionGap),
            ) {
                if (state.unrated.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                        SaqzSectionHeader(title = stringResource(Res.string.teams_draw_unrated_title) + " (${state.unrated.size})")
                        SupportText(stringResource(Res.string.teams_draw_unrated_hint))
                        SaqzCard(padded = false) {
                            state.unrated.forEachIndexed { index, participant ->
                                SaqzMemberRow(
                                    name = participant.displayName,
                                    meta = participantMeta(participant, state),
                                    nameSuffix = { GenderIcon(participant.gender.takeIf { state.mixed }) },
                                    compact = true,
                                    stackTrailingOnLargeFont = true,
                                    divider = index > 0,
                                    trailing = {
                                        SaqzTextLink(
                                            stringResource(Res.string.teams_draw_rate),
                                            { onIntent(TeamDrawIntent.Rate(participant.key)) },
                                            touchTarget = true,
                                            modifier = Modifier.testTag(TeamDrawTags.rate(participant.key)),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                    val here = stringResource(Res.string.teams_draw_here)
                    SaqzSectionHeader(title = "$here (${state.present.size}/${state.participants.size})")
                    SupportText(stringResource(Res.string.teams_draw_here_hint))
                    SaqzCard(padded = false) {
                        state.participants.forEachIndexed { index, participant ->
                            val present = participant.key !in state.excluded
                            val meta = participantMeta(participant, state)
                            SaqzMemberRow(
                                name = participant.displayName,
                                meta = meta,
                                nameSuffix = { GenderIcon(participant.gender.takeIf { state.mixed }) },
                                compact = true,
                                divider = index > 0,
                                onClick = { onIntent(TeamDrawIntent.TogglePresent(participant.key)) },
                                nameColor = if (present) colors.textPrimary else colors.textPlaceholder,
                                modifier = Modifier.testTag(TeamDrawTags.present(participant.key))
                                    .playerDescription(participant.displayName, meta),
                                trailing = {
                                    SaqzIcon(
                                        if (present) SaqzIcons.Check else SaqzIcons.Plus,
                                        tint = if (present) colors.primary else colors.textPlaceholder,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        BottomBar {
            SaqzButton(
                stringResource(Res.string.teams_draw_button),
                { onIntent(TeamDrawIntent.Draw) },
                fullWidth = true,
                enabled = state.canDraw,
                loading = state.busy == TeamDrawBusy.Drawing,
                modifier = Modifier.testTag(TeamDrawTags.Draw),
            )
        }
    }
}

@Composable
private fun TeamCountCard(state: TeamDrawState, onIntent: (TeamDrawIntent) -> Unit) {
    val metrics = SaqzTheme.metrics
    val sizes = state.sizes
    SaqzCard(padded = false, cornerRadius = metrics.blockRadius) {
        Column(Modifier.padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap)) {
            SaqzStepper(
                value = state.teamCount,
                onValueChange = { onIntent(TeamDrawIntent.SetTeams(it)) },
                min = TeamDrawState.MIN_TEAMS,
                max = state.maxTeams,
                label = stringResource(Res.string.teams_draw_teams),
                labelStyle = SaqzTheme.typography.subtitle,
            )
            val summary = if (sizes.first() == sizes.last() && sizes.first() >= 2) {
                stringResource(Res.string.teams_draw_equal_sizes, sizes.first())
            } else {
                val sizesText = joinPt(sizes.map(Int::toString), stringResource(Res.string.teams_draw_and))
                stringResource(Res.string.teams_draw_sizes, state.present.size, sizesText)
            }
            SupportText(summary)
        }
    }
}

@Composable
private fun TeamResultHeader(draw: TeamDraw) {
    TeamHero {
        TeamHeadline(stringResource(if (draw.published) Res.string.teams_result_published else Res.string.teams_result_headline))
        TeamHeaderLine(
            if (draw.published) SaqzIcons.Check else SaqzIcons.Lock,
            stringResource(if (draw.published) Res.string.teams_result_public else Res.string.teams_result_private),
        )
        TeamStrengths(draw.teams)
    }
}

@Composable
private fun TeamResultContent(
    state: TeamDrawState,
    draw: TeamDraw,
    onIntent: (TeamDrawIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag(TeamDrawTags.Teams)) {
            TeamResultHeader(draw)
            Column(
                Modifier.fillMaxWidth().padding(metrics.horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(metrics.grid)) {
                    SupportText(
                        stringResource(if (draw.published) Res.string.teams_draw_published_notice else Res.string.teams_draw_draft_notice),
                        colors.textPrimary,
                    )
                    if (state.groupSeesOld) {
                        SupportText(stringResource(Res.string.teams_draw_old_published), colors.warningForeground)
                    }
                    Text(
                        state.selected?.let { stringResource(Res.string.teams_draw_selected, state.nameOf(it)) }
                            ?: stringResource(Res.string.teams_draw_swap_hint),
                        style = SaqzTheme.typography.support,
                        color = colors.textSecondary,
                    )
                }
                draw.teams.forEach { team -> TeamCard(team, state, onIntent) }
                Row(horizontalArrangement = Arrangement.spacedBy(metrics.blockGap)) {
                    SaqzTextLink(
                        stringResource(Res.string.teams_draw_late),
                        { onIntent(TeamDrawIntent.OpenLate) },
                        touchTarget = true,
                        modifier = Modifier.testTag(TeamDrawTags.Late),
                    )
                    SaqzTextLink(
                        stringResource(Res.string.teams_draw_change_list),
                        { onIntent(TeamDrawIntent.ChangeList) },
                        touchTarget = true,
                        modifier = Modifier.testTag(TeamDrawTags.ChangeList),
                    )
                }
            }
        }
        BottomBar {
            if (draw.published) {
                SaqzButton(
                    stringResource(Res.string.teams_draw_share), { onIntent(TeamDrawIntent.Share) }, fullWidth = true,
                    loading = state.busy == TeamDrawBusy.Sharing,
                    enabled = state.busy == null,
                    modifier = Modifier.testTag(TeamDrawTags.Share),
                )
            } else {
                SaqzButton(
                    stringResource(Res.string.teams_draw_publish), { onIntent(TeamDrawIntent.Publish) }, fullWidth = true,
                    loading = state.busy == TeamDrawBusy.Publishing,
                    enabled = state.busy == null && state.open,
                    modifier = Modifier.testTag(TeamDrawTags.Publish),
                )
            }
            SaqzButton(
                stringResource(Res.string.teams_draw_again), { onIntent(TeamDrawIntent.Redraw) }, fullWidth = true,
                variant = SaqzButtonVariant.Secondary,
                loading = state.busy == TeamDrawBusy.Drawing,
                enabled = state.busy == null && state.open,
                modifier = Modifier.testTag(TeamDrawTags.Redraw),
            )
        }
    }
}

@Composable
private fun TeamCard(team: Team, state: TeamDrawState, onIntent: (TeamDrawIntent) -> Unit) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    SaqzCard(padded = false, modifier = Modifier.testTag(TeamDrawTags.team(team.number))) {
        Row(
            Modifier.fillMaxWidth().background(colors.primary).padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.teams_draw_team, team.number),
                style = SaqzTheme.typography.title,
                color = colors.onPrimary,
                modifier = Modifier.weight(1f),
            )
            team.strength?.let {
                SaqzStatusChip(stringResource(Res.string.teams_draw_strength, decimal(it)), tone = SaqzChipTone.Inverse)
            }
        }
        team.players.forEachIndexed { index, player ->
            val selected = state.selected == player.key
            val meta = playerMeta(player)
            Box(
                Modifier.fillMaxWidth()
                    .background(if (selected) colors.primary.copy(alpha = SELECTED_ALPHA) else colors.surface, RoundedCornerShape(0)),
            ) {
                SaqzMemberRow(
                    name = player.displayName,
                    meta = meta,
                    nameSuffix = { GenderIcon(player.gender) },
                    compact = true,
                    stackTrailingOnLargeFont = true,
                    divider = index > 0,
                    onClick = { onIntent(TeamDrawIntent.Pick(player.key)) },
                    modifier = Modifier.testTag(TeamDrawTags.player(player.key))
                        .playerDescription(player.displayName, meta).semantics { this.selected = selected },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                            player.strength?.let { PlayerScore(it, player.key, selected) }
                            SaqzIconButton(
                                onClick = { onIntent(TeamDrawIntent.OpenPlayer(player.key)) },
                                contentDescription = stringResource(Res.string.teams_draw_player_actions, player.displayName),
                                modifier = Modifier.testTag(TeamDrawTags.actions(player.key)),
                            ) { SaqzIcon(SaqzIcons.MoreVertical, tint = colors.textSecondary) }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun TeamPlayerSheet(state: TeamDrawState, key: PlayerKey, onIntent: (TeamDrawIntent) -> Unit) {
    val draw = state.draw ?: return
    val current = draw.teamOf(key)
    SaqzBottomSheet(open = true, onClose = { onIntent(TeamDrawIntent.DismissPlayer) }, title = state.nameOf(key)) {
        val others = (1..draw.teamCount).filter { it != current }
        others.forEachIndexed { index, number ->
            SaqzSheetAction(
                icon = SaqzIcons.ArrowRight,
                label = stringResource(Res.string.teams_draw_move, number),
                onClick = { onIntent(TeamDrawIntent.Move(key, number)) },
                divider = index > 0,
                modifier = Modifier.testTag(TeamDrawTags.move(number)),
            )
        }
        SaqzSheetAction(
            icon = SaqzIcons.Trash,
            label = stringResource(Res.string.teams_draw_remove),
            onClick = { onIntent(TeamDrawIntent.Remove(key)) },
            destructive = true,
            modifier = Modifier.testTag(TeamDrawTags.Remove),
        )
    }
}

@Composable
private fun TeamLateSheet(state: TeamDrawState, onIntent: (TeamDrawIntent) -> Unit) {
    val candidates = state.lateCandidates
    SaqzBottomSheet(
        open = true,
        onClose = { onIntent(TeamDrawIntent.DismissLate) },
        title = stringResource(Res.string.teams_draw_late_title),
        description = if (candidates.isEmpty()) stringResource(Res.string.teams_draw_late_empty) else null,
        footer = {
            SaqzButton(
                stringResource(Res.string.teams_draw_cancel),
                { onIntent(TeamDrawIntent.DismissLate) },
                fullWidth = true,
                variant = SaqzButtonVariant.Secondary,
            )
        },
    ) {
        candidates.forEachIndexed { index, participant ->
            val meta = participantMeta(participant, state)
            SaqzMemberRow(
                avatar = { SaqzIcon(SaqzIcons.UserPlus, tint = SaqzTheme.colors.primary) },
                name = participant.displayName,
                nameSuffix = { GenderIcon(participant.gender.takeIf { state.mixed }) },
                meta = meta,
                onClick = { onIntent(TeamDrawIntent.AddLate(participant.key)) },
                divider = index > 0,
                modifier = Modifier.testTag(TeamDrawTags.late(participant.key)).playerDescription(participant.displayName, meta),
            )
        }
    }
}

@Composable
private fun BottomBar(content: @Composable () -> Unit) {
    val metrics = SaqzTheme.metrics
    Column(
        Modifier.fillMaxWidth().background(SaqzTheme.colors.surface).padding(metrics.horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
    ) { content() }
}

@Composable
private fun participantMeta(participant: DrawParticipant, state: TeamDrawState): String? = listOfNotNull(
    participant.position?.takeIf { state.fiveOne }?.singularLabel(),
    stringResource(Res.string.teams_draw_average_tag).takeIf { !participant.rated },
    participant.hostName?.let { guestOf(it, participant.gender) },
).joinToString(" · ").ifEmpty { null }

@Composable
private fun playerMeta(player: TeamPlayer): String? = listOfNotNull(
    player.position?.singularLabel(),
    // No 5-1 a posição já diz quem levanta.
    stringResource(Res.string.teams_draw_setter).takeIf { player.setter && player.position == null },
    stringResource(Res.string.teams_draw_average_tag).takeIf { player.rated == false },
    stringResource(Res.string.teams_draw_late_tag).takeIf { player.late },
    player.hostName?.let { guestOf(it, player.gender) },
).joinToString(" · ").ifEmpty { null }

/** "convidado de Bruno": com o primeiro nome de quem levou e no gênero de quem foi, a linha de apoio cabe numa linha só. */
@Composable
private fun guestOf(host: String, gender: AthleteGender?): String = stringResource(
    when (gender) {
        AthleteGender.FEMALE -> Res.string.teams_draw_guest_of_female
        AthleteGender.MALE -> Res.string.teams_draw_guest_of_male
        null -> Res.string.teams_draw_guest_of
    },
    host.firstName(),
)

/** "Bruno Prado" → "Bruno". */
internal fun String.firstName(): String = trim().substringBefore(' ').ifBlank { trim() }

/** Ao agrupar as descrições do ícone e da nota, o leitor deve anunciar também o nome e os detalhes. */
private fun Modifier.playerDescription(name: String, meta: String?) = semantics {
    contentDescription = listOfNotNull(name, meta).joinToString(", ")
}

@Composable
private fun GenderIcon(gender: AthleteGender?) {
    val colors = SaqzTheme.colors
    val (icon, label, tint) = when (gender) {
        AthleteGender.FEMALE -> Triple(Res.drawable.teams_female, Res.string.teams_gender_female, colors.femaleSymbol)
        AthleteGender.MALE -> Triple(Res.drawable.teams_male, Res.string.teams_gender_male, colors.primary)
        null -> return
    }
    Image(
        painterResource(icon),
        contentDescription = stringResource(label),
        colorFilter = ColorFilter.tint(tint),
    )
}

@Composable
private fun PlayerScore(strength: Double, key: PlayerKey, selected: Boolean) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val score = decimal(strength, 1)
    val label = stringResource(Res.string.teams_draw_player_score, score, TeamSkills.MAX)
    Box(
        modifier = Modifier.testTag(TeamDrawTags.score(key))
            .clearAndSetSemantics { contentDescription = label }
            .background(if (selected) colors.primary else colors.surface, RoundedCornerShape(metrics.inputRadius))
            .sizeIn(minWidth = metrics.grid * 6, minHeight = metrics.grid * 4 + metrics.subGrid)
            .padding(metrics.subGrid),
        contentAlignment = Alignment.Center,
    ) {
        if (!selected) {
            Box(
                Modifier.align(Alignment.BottomCenter).size(width = metrics.grid * 5, height = metrics.subGrid * 0.75f)
                    .background(colors.accent, RoundedCornerShape(metrics.subGrid)),
            )
        }
        Text(
            score, color = if (selected) colors.onPrimary else colors.textPrimary, maxLines = 1,
            style = SaqzTheme.typography.display.copy(fontSize = 18.sp, lineHeight = 23.sp, fontFeatureSettings = "tnum"),
        )
    }
}

/** "3,42" */
internal fun decimal(value: Double, digits: Int = 2): String {
    val factor = if (digits == 1) 10 else 100
    val scaled = kotlin.math.round(value * factor).toLong()
    val integer = scaled / factor
    val fraction = (scaled % factor).toString().padStart(digits, '0')
    return "$integer,$fraction"
}

/** "6, 6 e 6" */
internal fun joinPt(items: List<String>, and: String): String = when (items.size) {
    0 -> ""
    1 -> items.first()
    else -> items.dropLast(1).joinToString(", ") + " $and " + items.last()
}

private const val SELECTED_ALPHA = 0.08f

@Preview
@Composable
private fun TeamDrawResultPreview() = SaqzTheme {
    val players = listOf("Ana Lima", "Bruno Prado", "Carla Mendes", "Diego Ramos", "Gabi Torres", "Igor Santos")
    TeamDrawScreen(
        TeamDrawState(
            isLoading = false,
            header = "Jogo de terça, 15/12 · 19h30",
            phase = TeamDrawPhase.Result,
            mixed = true,
            draw = TeamDraw(
                "1", false, 3, 2, "", null, 31,
                listOf(
                    Team(
                        1, 3.42,
                        players.take(3).mapIndexed { i, name ->
                            TeamPlayer(PlayerKey("$i", 0), name, null, strength = 3.4, setter = i == 0)
                        },
                    ),
                    Team(2, 3.40, players.drop(3).mapIndexed { i, name -> TeamPlayer(PlayerKey("b$i", 0), name, null, strength = 3.3) }),
                ),
            ),
        ),
        {},
        {},
    )
}

@Preview
@Composable
private fun TeamDrawSetupPreview() = SaqzTheme {
    TeamDrawScreen(
        TeamDrawState(
            isLoading = false,
            header = "Jogo de terça, 15/12 · 19h30",
            teamCount = 2,
            participants = listOf(
                DrawParticipant(PlayerKey("1", 0), "Ana Lima", null, AthleteGender.FEMALE, AthletePosition.LEVANTADOR, null, true, false),
                DrawParticipant(PlayerKey("1", 1), "Léo", "Ana Lima", null, null, null, false, false),
                DrawParticipant(PlayerKey("2", 0), "Bruno Prado", null, AthleteGender.MALE, null, null, true, false),
                DrawParticipant(PlayerKey("3", 0), "Carla Mendes", null, AthleteGender.FEMALE, null, null, false, false),
            ),
            mixed = true,
        ),
        {},
        {},
    )
}
