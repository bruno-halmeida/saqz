package br.com.saqz.groups.presentation.ui.gamedetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzCardTone
import br.com.saqz.designsystem.SaqzHeroCard
import br.com.saqz.designsystem.SaqzSectionHeader
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.presentation.gamedetail.GameDetailIntent
import br.com.saqz.groups.presentation.gamedetail.GameDetailState
import br.com.saqz.groups.presentation.gamedetail.GameTeamUi
import br.com.saqz.groups.presentation.gamedetail.GameTeamsStatus
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.teams_draw_team
import br.com.saqz.groups.resources.teams_game_draft
import br.com.saqz.groups.resources.teams_game_draft_over_published
import br.com.saqz.groups.resources.teams_game_draw_action
import br.com.saqz.groups.resources.teams_game_draw_hint
import br.com.saqz.groups.resources.teams_game_edit_action
import br.com.saqz.groups.resources.teams_game_feedback_action
import br.com.saqz.groups.resources.teams_game_feedback_body
import br.com.saqz.groups.resources.teams_game_feedback_title
import br.com.saqz.groups.resources.teams_game_title
import br.com.saqz.groups.resources.teams_game_view_action
import br.com.saqz.groups.resources.teams_game_you
import org.jetbrains.compose.resources.stringResource

internal object GameTeamsTags {
    const val Section = "game-teams"
    const val Draw = "game-teams-draw"
    const val View = "game-teams-view"
    const val Edit = "game-teams-edit"
    const val Feedback = "game-teams-feedback"

    fun team(number: Int) = "game-teams-team-$number"
}

/**
 * Times do jogo (SORT-004): o grupo vê os times divulgados, só os nomes, com a própria linha marcada; o gestor ainda vê
 * o "Sortear times" (jogo publicado sem sorteio) ou o rascunho; o dono, no jogo encerrado, a pergunta do pós-jogo.
 */
@Composable
internal fun GameTeamsSection(state: GameDetailState, onIntent: (GameDetailIntent) -> Unit, modifier: Modifier = Modifier) {
    val teams = state.teams ?: return
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val showDraw = teams.status == GameTeamsStatus.None && teams.canDraw
    val showDraft = teams.status == GameTeamsStatus.Draft && teams.canManage
    val showTeams = teams.status == GameTeamsStatus.Published && teams.teams.isNotEmpty()
    if (!teams.feedbackPending && !showDraw && !showDraft && !showTeams) return
    Column(modifier.fillMaxWidth().testTag(GameTeamsTags.Section), verticalArrangement = Arrangement.spacedBy(metrics.blockGap)) {
        if (teams.feedbackPending) {
            SaqzHeroCard(
                kicker = null,
                title = stringResource(Res.string.teams_game_feedback_title),
                meta = stringResource(Res.string.teams_game_feedback_body),
            ) {
                SaqzButton(
                    stringResource(Res.string.teams_game_feedback_action),
                    { onIntent(GameDetailIntent.OpenTeamFeedback) },
                    variant = SaqzButtonVariant.Secondary,
                    fullWidth = true,
                    modifier = Modifier.testTag(GameTeamsTags.Feedback),
                )
            }
        }
        when {
            showTeams -> {
                SaqzSectionHeader(
                    title = stringResource(Res.string.teams_game_title),
                    action = if (teams.canManage && teams.canDraw) stringResource(Res.string.teams_game_edit_action) else null,
                    onAction = if (teams.canManage && teams.canDraw) ({ onIntent(GameDetailIntent.OpenTeamDraw) }) else null,
                    modifier = Modifier.testTag(GameTeamsTags.Edit),
                )
                val you = state.confirmedRoster.firstOrNull { it.isYou }?.id
                teams.teams.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(metrics.blockGap)) {
                        row.forEach { team -> TeamNames(team, you, Modifier.weight(1f)) }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            showDraft -> SaqzCard(tone = SaqzCardTone.Soft) {
                val draft = if (teams.groupSeesPublished) Res.string.teams_game_draft_over_published else Res.string.teams_game_draft
                Text(
                    stringResource(draft),
                    style = SaqzTheme.typography.body,
                    color = colors.textPrimary,
                )
                SaqzButton(
                    stringResource(Res.string.teams_game_view_action),
                    { onIntent(GameDetailIntent.OpenTeamDraw) },
                    variant = SaqzButtonVariant.Secondary,
                    fullWidth = true,
                    modifier = Modifier.testTag(GameTeamsTags.View),
                )
            }
            showDraw -> SaqzCard {
                Text(stringResource(Res.string.teams_game_title), style = SaqzTheme.typography.subtitle, color = colors.textPrimary)
                Text(stringResource(Res.string.teams_game_draw_hint), style = SaqzTheme.typography.support, color = colors.textSecondary)
                SaqzButton(
                    stringResource(Res.string.teams_game_draw_action),
                    { onIntent(GameDetailIntent.OpenTeamDraw) },
                    fullWidth = true,
                    modifier = Modifier.testTag(GameTeamsTags.Draw),
                )
            }
        }
    }
}

@Composable
private fun TeamNames(team: GameTeamUi, you: String?, modifier: Modifier = Modifier) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    SaqzCard(modifier = modifier.testTag(GameTeamsTags.team(team.number))) {
        Text(stringResource(Res.string.teams_draw_team, team.number), style = SaqzTheme.typography.subtitle, color = colors.primary)
        Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid), modifier = Modifier.padding(top = metrics.subGrid)) {
            team.players.forEach { player ->
                val mine = player.guestSeq == 0 && player.memberId == you
                Text(
                    if (mine) stringResource(Res.string.teams_game_you, player.name) else player.name,
                    style = if (mine) SaqzTheme.typography.body.copy(fontWeight = FontWeight.Bold) else SaqzTheme.typography.body,
                    color = if (mine) colors.primary else colors.textPrimary,
                )
            }
        }
    }
}
