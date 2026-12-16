package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.saqz.designsystem.ObserveAsEvents
import br.com.saqz.designsystem.RefreshWhenVisible
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzChoiceChip
import br.com.saqz.designsystem.SaqzEmptyState
import br.com.saqz.designsystem.SaqzMemberRow
import br.com.saqz.designsystem.SaqzSectionHeader
import br.com.saqz.designsystem.SaqzSegmented
import br.com.saqz.designsystem.SaqzSpinner
import br.com.saqz.designsystem.SaqzTextLink
import br.com.saqz.designsystem.resources.Res as DesignRes
import br.com.saqz.designsystem.resources.saqz_volleyball
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.teams.FeedbackPlayer
import br.com.saqz.groups.domain.teams.FeedbackTeam
import br.com.saqz.groups.domain.teams.OutlierDirection
import br.com.saqz.groups.domain.teams.PlayerKey
import br.com.saqz.groups.presentation.teams.TeamFeedbackDone
import br.com.saqz.groups.presentation.teams.TeamFeedbackEffect
import br.com.saqz.groups.presentation.teams.TeamFeedbackIntent
import br.com.saqz.groups.presentation.teams.TeamFeedbackState
import br.com.saqz.groups.presentation.teams.TeamFeedbackViewModel
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.teams_card_retry
import br.com.saqz.groups.resources.teams_draw_guest_of
import br.com.saqz.groups.resources.teams_draw_rate
import br.com.saqz.groups.resources.teams_draw_team
import br.com.saqz.groups.resources.teams_feedback_above
import br.com.saqz.groups.resources.teams_feedback_back
import br.com.saqz.groups.resources.teams_feedback_below
import br.com.saqz.groups.resources.teams_feedback_closed
import br.com.saqz.groups.resources.teams_feedback_done_adjusted
import br.com.saqz.groups.resources.teams_feedback_done_balanced
import br.com.saqz.groups.resources.teams_feedback_done_outliers
import br.com.saqz.groups.resources.teams_feedback_done_title
import br.com.saqz.groups.resources.teams_feedback_failed
import br.com.saqz.groups.resources.teams_feedback_load_failed
import br.com.saqz.groups.resources.teams_feedback_no
import br.com.saqz.groups.resources.teams_feedback_outliers
import br.com.saqz.groups.resources.teams_feedback_outliers_hint
import br.com.saqz.groups.resources.teams_feedback_help
import br.com.saqz.groups.resources.teams_feedback_saved_help
import br.com.saqz.groups.resources.teams_feedback_rosters
import br.com.saqz.groups.resources.teams_feedback_privacy
import br.com.saqz.groups.resources.teams_feedback_question
import br.com.saqz.groups.resources.teams_feedback_send
import br.com.saqz.groups.resources.teams_feedback_stronger
import br.com.saqz.groups.resources.teams_feedback_title
import br.com.saqz.groups.resources.teams_feedback_unknown
import br.com.saqz.groups.resources.teams_feedback_unknown_hint
import br.com.saqz.groups.resources.teams_feedback_weaker
import br.com.saqz.groups.resources.teams_feedback_yes
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

object TeamFeedbackTags {
    const val Screen = "team-feedback"
    const val Yes = "team-feedback-yes"
    const val No = "team-feedback-no"
    const val Send = "team-feedback-send"
    const val Done = "team-feedback-done"
    const val DoneCard = "team-feedback-done-card"
    const val Back = "team-feedback-back"

    fun stronger(team: Int) = "team-feedback-stronger-$team"

    fun weaker(team: Int) = "team-feedback-weaker-$team"

    fun above(key: PlayerKey) = "team-feedback-above-${key.memberId}-${key.guestSeq}"

    fun below(key: PlayerKey) = "team-feedback-below-${key.memberId}-${key.guestSeq}"

    fun rate(key: PlayerKey) = "team-feedback-rate-${key.memberId}-${key.guestSeq}"
}

/** Pós-jogo do dono (SORT-005). */
@Composable
fun TeamFeedbackRoot(
    groupId: String,
    gameId: String,
    onBack: () -> Unit,
    onRateMember: (userId: String, mixed: Boolean) -> Unit,
    onRateGuest: (name: String, hostName: String?, mixed: Boolean) -> Unit,
) {
    val viewModel: TeamFeedbackViewModel =
        koinViewModel(key = "team-feedback/$groupId/$gameId", parameters = { parametersOf(groupId, gameId) })
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshWhenVisible { viewModel.onIntent(TeamFeedbackIntent.Refresh) }
    ObserveAsEvents(viewModel.effects) { effect ->
        when (effect) {
            is TeamFeedbackEffect.RateMember -> onRateMember(effect.userId, effect.mixed)
            is TeamFeedbackEffect.RateGuest -> onRateGuest(effect.name, effect.hostName, effect.mixed)
        }
    }
    TeamFeedbackScreen(state, viewModel::onIntent, onBack)
}

@Composable
internal fun TeamFeedbackScreen(
    state: TeamFeedbackState,
    onIntent: (TeamFeedbackIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = SaqzTheme.metrics
    TeamScreenFrame(
        title = stringResource(Res.string.teams_feedback_title),
        help = stringResource(if (state.done != null) Res.string.teams_feedback_saved_help else Res.string.teams_feedback_help),
        onBack = onBack,
        modifier = modifier.testTag(TeamFeedbackTags.Screen),
    ) {
        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SaqzSpinner() }
            state.done != null -> FeedbackDone(state.done, onBack)
            state.closed -> Column(Modifier.fillMaxSize().padding(metrics.horizontalPadding)) {
                SaqzEmptyState(
                    title = stringResource(Res.string.teams_feedback_closed),
                    action = stringResource(Res.string.teams_feedback_back),
                    onAction = onBack,
                )
            }
            state.loadFailed -> Column(Modifier.fillMaxSize().padding(metrics.horizontalPadding)) {
                SaqzEmptyState(
                    title = stringResource(Res.string.teams_feedback_load_failed),
                    action = stringResource(Res.string.teams_card_retry),
                    onAction = { onIntent(TeamFeedbackIntent.Retry) },
                )
            }
            else -> FeedbackForm(state, onIntent, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FeedbackForm(state: TeamFeedbackState, onIntent: (TeamFeedbackIntent) -> Unit, modifier: Modifier = Modifier) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            TeamHero {
                TeamHeaderLine(SaqzIcons.Calendar, state.gameSummary.ifBlank { state.header })
                TeamHeadline(stringResource(Res.string.teams_feedback_question))
                FeedbackAnswer(state, onIntent)
            }
            Column(
                Modifier.fillMaxWidth().padding(metrics.horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(metrics.horizontalPadding),
            ) {
                if (state.teams.isNotEmpty()) TeamRosters(state.teams, initiallyOpen = state.balanced == false)
                if (state.balanced == null) SupportText(stringResource(Res.string.teams_feedback_privacy))
                if (state.balanced == false) {
                    TeamChoice(
                        title = stringResource(Res.string.teams_feedback_stronger),
                        teams = state.teams,
                        selected = state.stronger,
                        tag = TeamFeedbackTags::stronger,
                        onSelect = { onIntent(TeamFeedbackIntent.Stronger(it)) },
                    )
                    if (state.teams.size > 2) {
                        TeamChoice(
                            title = stringResource(Res.string.teams_feedback_weaker),
                            teams = state.teams,
                            selected = state.weaker,
                            tag = TeamFeedbackTags::weaker,
                            onSelect = { onIntent(TeamFeedbackIntent.Weaker(it)) },
                        )
                    }
                }
                if (state.balanced != null && state.ratedPlayers.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                        SaqzSectionHeader(stringResource(Res.string.teams_feedback_outliers))
                        SupportText(stringResource(Res.string.teams_feedback_outliers_hint))
                        SaqzCard(padded = false) {
                            state.ratedPlayers.forEachIndexed { index, player ->
                                OutlierRow(player, state.outliers[player.key], index > 0, onIntent)
                            }
                        }
                    }
                }
                if (state.balanced != null && state.unknownPlayers.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                        SaqzSectionHeader(stringResource(Res.string.teams_feedback_unknown))
                        SupportText(stringResource(Res.string.teams_feedback_unknown_hint))
                        SaqzCard(padded = false) {
                            state.unknownPlayers.forEachIndexed { index, player ->
                                SaqzMemberRow(
                                    name = player.displayName,
                                    meta = player.hostName?.let { stringResource(Res.string.teams_draw_guest_of, it.firstName()) },
                                    divider = index > 0,
                                    trailing = {
                                        SaqzTextLink(
                                            stringResource(Res.string.teams_draw_rate),
                                            { onIntent(TeamFeedbackIntent.Rate(player.key)) },
                                            touchTarget = true,
                                            modifier = Modifier.testTag(TeamFeedbackTags.rate(player.key)),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().background(colors.surface).padding(metrics.horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
        ) {
            if (state.sendFailed) {
                Text(stringResource(Res.string.teams_feedback_failed), style = SaqzTheme.typography.support, color = colors.errorForeground)
            }
            SaqzButton(
                stringResource(Res.string.teams_feedback_send),
                { onIntent(TeamFeedbackIntent.Send) },
                fullWidth = true,
                enabled = state.canSend,
                loading = state.sending,
                modifier = Modifier.testTag(TeamFeedbackTags.Send),
            )
        }
    }
}

@Composable
private fun FeedbackAnswer(state: TeamFeedbackState, onIntent: (TeamFeedbackIntent) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.grid)) {
        listOf(true, false).forEach { answer ->
            val chosen = state.balanced == answer
            val tag = if (answer) TeamFeedbackTags.Yes else TeamFeedbackTags.No
            SaqzButton(
                label = stringResource(if (answer) Res.string.teams_feedback_yes else Res.string.teams_feedback_no),
                onClick = { onIntent(TeamFeedbackIntent.Answer(balanced = answer)) },
                variant = if (chosen) SaqzButtonVariant.Accent else SaqzButtonVariant.Inverse,
                modifier = Modifier.weight(1f).testTag(tag).semantics { selected = chosen },
                enabled = !state.sending,
            )
        }
    }
}

@Composable
private fun TeamChoice(title: String, teams: List<FeedbackTeam>, selected: Int?, tag: (Int) -> String, onSelect: (Int) -> Unit) {
    val metrics = SaqzTheme.metrics
    Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
        SaqzSectionHeader(title)
        SaqzSegmented(
            options = teams.map { stringResource(Res.string.teams_draw_team, it.number) },
            selected = teams.indexOfFirst { it.number == selected },
            onSelect = { onSelect(teams[it].number) },
            optionTags = teams.map { tag(it.number) },
        )
    }
}

/** A escalação pode ser consultada antes de responder e se abre ao indicar desequilíbrio. */
@Composable
private fun TeamRosters(teams: List<FeedbackTeam>, initiallyOpen: Boolean) {
    var expanded by remember(initiallyOpen) { mutableStateOf(initiallyOpen) }
    val metrics = SaqzTheme.metrics
    SaqzCard(padded = false, cornerRadius = metrics.blockRadius) {
        SaqzMemberRow(
            name = stringResource(Res.string.teams_feedback_rosters),
            avatar = {},
            onClick = { expanded = !expanded },
            trailing = { SaqzIcon(if (expanded) SaqzIcons.ChevronUp else SaqzIcons.ChevronDown) },
        )
        if (expanded) {
            teams.forEach { team ->
                Column(Modifier.padding(horizontal = metrics.horizontalPadding).padding(bottom = metrics.blockGap)) {
                    Text(
                        stringResource(Res.string.teams_draw_team, team.number),
                        style = SaqzTheme.typography.subtitle,
                        color = SaqzTheme.colors.textPrimary,
                    )
                    SupportText(team.players.joinToString(", ") { it.displayName })
                }
            }
        }
    }
}

@Composable
private fun OutlierRow(player: FeedbackPlayer, direction: OutlierDirection?, divider: Boolean, onIntent: (TeamFeedbackIntent) -> Unit) {
    val metrics = SaqzTheme.metrics
    SaqzMemberRow(
        name = player.displayName,
        meta = player.hostName?.let { stringResource(Res.string.teams_draw_guest_of, it.firstName()) },
        divider = divider,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                SaqzChoiceChip(
                    stringResource(Res.string.teams_feedback_below),
                    selected = direction == OutlierDirection.Below,
                    onClick = { onIntent(TeamFeedbackIntent.Outlier(player.key, OutlierDirection.Below)) },
                    modifier = Modifier.testTag(TeamFeedbackTags.below(player.key)),
                )
                SaqzChoiceChip(
                    stringResource(Res.string.teams_feedback_above),
                    selected = direction == OutlierDirection.Above,
                    onClick = { onIntent(TeamFeedbackIntent.Outlier(player.key, OutlierDirection.Above)) },
                    modifier = Modifier.testTag(TeamFeedbackTags.above(player.key)),
                )
            }
        },
    )
}

@Composable
private fun FeedbackDone(done: TeamFeedbackDone, onBack: () -> Unit) {
    val metrics = SaqzTheme.metrics
    Column(
        Modifier.fillMaxSize().padding(metrics.horizontalPadding).testTag(TeamFeedbackTags.Done),
        verticalArrangement = Arrangement.spacedBy(metrics.sectionGap),
    ) {
        Box(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) {
            FeedbackDoneCard(done)
        }
        SaqzButton(
            stringResource(Res.string.teams_feedback_back),
            onBack,
            fullWidth = true,
            modifier = Modifier.testTag(TeamFeedbackTags.Back),
        )
    }
}

@Composable
private fun FeedbackDoneCard(done: TeamFeedbackDone) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val lines = buildList {
        if (done.adjusted > 0) add(pluralStringResource(Res.plurals.teams_feedback_done_adjusted, done.adjusted, done.adjusted))
        if (done.outliers > 0) add(stringResource(Res.string.teams_feedback_done_outliers))
        if (isEmpty()) add(stringResource(Res.string.teams_feedback_done_balanced))
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(metrics.blockRadius))
            .background(colors.primary).testTag(TeamFeedbackTags.DoneCard),
    ) {
        Box(Modifier.matchParentSize()) {
            Image(
                painter = painterResource(DesignRes.drawable.saqz_volleyball),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.onPrimary),
                alpha = 0.15f,
                modifier = Modifier.align(Alignment.TopEnd)
                    .offset(x = metrics.grid * 6, y = -metrics.grid * 6)
                    .size(metrics.grid * 25),
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = metrics.sectionGap, vertical = metrics.grid * 4),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
        ) {
            FeedbackDoneBadge()
            Text(
                stringResource(Res.string.teams_feedback_done_title),
                style = SaqzTheme.typography.display,
                color = colors.onPrimary,
                textAlign = TextAlign.Center,
            )
            lines.forEach { Text(it, style = SaqzTheme.typography.body, color = colors.onPrimary, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun FeedbackDoneBadge() {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    Canvas(Modifier.size(metrics.grid * 9).background(colors.accent, CircleShape)) {
        val check = Path().apply {
            moveTo(size.width * 0.27f, size.height * 0.5f)
            lineTo(size.width * 0.43f, size.height * 0.66f)
            lineTo(size.width * 0.74f, size.height * 0.34f)
        }
        drawPath(check, colors.onPrimary, style = Stroke(metrics.grid.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Preview
@Composable
private fun TeamFeedbackPreview() = SaqzTheme {
    TeamFeedbackScreen(
        TeamFeedbackState(
            isLoading = false,
            header = "Jogo de terça, 15/12",
            balanced = false,
            stronger = 2,
            weaker = 1,
            teams = listOf(
                FeedbackTeam(
                    1,
                    listOf(
                        FeedbackPlayer(PlayerKey("1", 0), "Ana Lima", null, true),
                        FeedbackPlayer(PlayerKey("2", 1), "Léo", "Bia", false),
                    ),
                ),
                FeedbackTeam(2, listOf(FeedbackPlayer(PlayerKey("3", 0), "Bruno Prado", null, true))),
            ),
        ),
        {},
        {},
    )
}
