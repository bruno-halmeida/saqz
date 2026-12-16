package br.com.saqz.groups.presentation.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.saqz.groups.presentation.ui.list.GroupMonogram
import br.com.saqz.designsystem.SaqzMatchCard
import br.com.saqz.groups.presentation.photo.GroupCoverAlignment
import br.com.saqz.groups.presentation.photo.GroupRemotePhotoRoot
import br.com.saqz.groups.resources.group_org_invite_people
import br.com.saqz.groups.resources.group_org_next_game
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.presentation.details.GroupDetailsIntent
import br.com.saqz.groups.presentation.details.GroupDetailsState
import br.com.saqz.groups.presentation.details.NextGameUi
import br.com.saqz.groups.presentation.home.HomeWaitlistKind
import br.com.saqz.groups.presentation.ui.home.HomeWaitlistBellCard
import br.com.saqz.groups.presentation.ui.home.HomeWaitlistConfirmedSection
import br.com.saqz.groups.presentation.ui.home.HomeWaitlistPositionLine
import br.com.saqz.groups.presentation.ui.home.HomeWaitlistQueueSection
import br.com.saqz.groups.presentation.ui.home.HomeWaitlistUpsellCard
import br.com.saqz.groups.presentation.ui.components.MatchAttendanceSummary
import br.com.saqz.groups.presentation.ui.teams.TeamDrawAction
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.group_details_hero_empty_admin
import br.com.saqz.groups.resources.group_details_hero_first_body
import br.com.saqz.groups.resources.group_details_hero_first_trial_body
import br.com.saqz.groups.resources.group_details_hero_first_title
import br.com.saqz.groups.resources.home_admin_shortcuts_create_game
import br.com.saqz.groups.resources.home_no_game_description
import br.com.saqz.groups.resources.home_no_game_hero_title
import br.com.saqz.groups.resources.onboarding_create_action
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Tudo que é do próximo jogo DESTE grupo: o cartão do jogo do organizador (`SaqzMatchCard`), a intro do atleta e — em
 * espera — a fila.
 *
 * O bloco sempre emite: sem jogo o cartão vira o convite a marcar (gestor) ou o aviso de que ainda não há jogo
 * (membro). "Avisar quem falta" mora no [GroupWaitingBlock].
 */
@Composable
internal fun GroupHeroBlock(
    state: GroupDetailsState,
    onIntent: (GroupDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
    onlyOwnedGroup: Boolean = false,
) {
    val game = state.nextGame
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.blockGap),
    ) {
        if (game != null) {
            GroupGameHero(state = state, game = game, onIntent = onIntent)
        } else {
            GroupNoGameHero(state = state, onIntent = onIntent, onlyOwnedGroup = onlyOwnedGroup)
        }
        if (state.athleteIntroVisible && !state.isAdmin && !state.responding) {
            AthleteOnboardingCard(state.athleteShareFailed, onIntent)
        }
        if (game != null) GroupWaitlistExtras(state = state, game = game)
    }
}

/**
 * O cartão do próximo jogo (`SaqzMatchCard`): a foto do grupo só aqui, "Próximo jogo" com a resposta à direita, a data,
 * o horário, o local (abre o mapa quando o jogo tem endereço) e "Ver lista". O rodapé claro leva a resposta e os avisos.
 */
@Composable
private fun GroupGameHero(
    state: GroupDetailsState,
    game: NextGameUi,
    onIntent: (GroupDetailsIntent) -> Unit,
) {
    // Trocar a resposta abre os botões no rodapé; volta sozinho quando a resposta muda.
    var editing by remember(state.memberResponse?.status) { mutableStateOf(false) }
    val photoUrl = state.header?.photoUrl
    val hasAddress = game.address.isNotEmpty()
    SaqzMatchCard(
        title = stringResource(Res.string.group_org_next_game),
        day = game.day,
        month = game.month,
        weekday = game.weekday,
        time = game.time.ifEmpty { game.display },
        venue = game.venue,
        confirmed = game.confirmedCount,
        capacity = game.capacity,
        onRoster = { onIntent(GroupDetailsIntent.ViewGame) },
        modifier = Modifier.testTag(GroupDetailsTags.Hero),
        onVenue = if (hasAddress) ({ onIntent(GroupDetailsIntent.OpenVenueMap) }) else null,
        photo = photoUrl?.let { url ->
            @Composable {
                GroupRemotePhotoRoot(photoUrl = url, modifier = Modifier.fillMaxSize(), alignment = GroupCoverAlignment) {
                    // Sem foto (ou se ela não carregar) entra o monograma do nome do grupo, sem imagem inventada.
                    GroupMonogram(name = state.header?.name.orEmpty(), modifier = Modifier.fillMaxSize(), textSize = PhotoInitials)
                }
            }
        },
        status = { GroupMatchStatus(state = state, game = game, onToggleEditing = { editing = !editing }) },
        rosterModifier = Modifier.testTag(GroupDetailsTags.ViewGame),
        rosterSummary = {
            if (state.isAdmin) state.attendance?.let {
                MatchAttendanceSummary(
                    waiting = it.waiting, declined = it.notGoing, pending = it.pending,
                    modifier = Modifier.testTag(GroupDetailsTags.Score),
                )
            }
        },
        venueModifier = if (hasAddress) Modifier.testTag(GroupDetailsTags.HeroMap) else Modifier,
    ) {
        GroupMatchFooter(
            state = state,
            game = game,
            editing = editing,
            onStopEditing = { editing = false },
            onIntent = onIntent,
        )
        if (state.isAdmin && state.unratedTeamMemberCount != null && game.gameId.isNotBlank()) {
            TeamDrawAction(
                unratedTeamMemberCount = state.unratedTeamMemberCount,
                onClick = { onIntent(GroupDetailsIntent.OpenTeamDraw) },
                tag = GroupDetailsTags.TeamDraw,
            )
        }
    }
}

/**
 * Sem jogo: o ícone do calendário, "Sem jogo marcado" e a frase de cada papel. O gestor ganha "Marcar jogo" e
 * "Convidar pessoas"; o primeiro grupo sem jogos ("Grupo criado!") tem só a ação de marcar a primeira partida.
 */
@Composable
private fun GroupNoGameHero(
    state: GroupDetailsState,
    onIntent: (GroupDetailsIntent) -> Unit,
    onlyOwnedGroup: Boolean,
) {
    val first = state.isAdmin && onlyOwnedGroup && state.needsFirstGame
    val title = if (first) Res.string.group_details_hero_first_title else Res.string.home_no_game_hero_title
    val trialDays = state.trialDays.takeIf { first }
    val meta = when {
        trialDays != null -> pluralStringResource(Res.plurals.group_details_hero_first_trial_body, trialDays, trialDays)
        first -> stringResource(Res.string.group_details_hero_first_body)
        state.isAdmin -> stringResource(Res.string.group_details_hero_empty_admin)
        else -> stringResource(Res.string.home_no_game_description)
    }
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    SaqzCard(modifier = Modifier.testTag(GroupDetailsTags.Hero)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = metrics.blockGap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
        ) {
            Box(
                modifier = Modifier
                    .size(NoGameBadge)
                    .background(colors.primary.copy(alpha = NoGameBadgeAlpha), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                SaqzIcon(SaqzIcons.Calendar, tint = colors.primary, size = NoGameIcon)
            }
            Text(
                text = stringResource(title),
                style = SaqzTheme.typography.title,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = meta,
                style = SaqzTheme.typography.support,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            if (state.isAdmin) HeroNoGameActions(first = first, onIntent = onIntent)
        }
    }
}

@Composable
private fun HeroNoGameActions(
    first: Boolean,
    onIntent: (GroupDetailsIntent) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = SaqzTheme.metrics.subGrid),
        verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.grid),
    ) {
        SaqzButton(
            label = stringResource(
                if (first) Res.string.onboarding_create_action else Res.string.home_admin_shortcuts_create_game,
            ),
            onClick = { onIntent(GroupDetailsIntent.CreateNextGame) },
            modifier = Modifier.testTag(GroupDetailsTags.CreateNextGame),
            variant = SaqzButtonVariant.Primary,
            fullWidth = true,
        )
        if (!first) {
            SaqzButton(
                label = stringResource(Res.string.group_org_invite_people),
                onClick = { onIntent(GroupDetailsIntent.InviteByLink) },
                modifier = Modifier.testTag(GroupDetailsTags.HeroInvite),
                variant = SaqzButtonVariant.Secondary,
                fullWidth = true,
            )
        }
    }
}

/**
 * Em espera, abaixo de tudo: reserva mostra os confirmados e o sino; lista do avulso mostra a
 * posição, a fila e o upsell. As peças são as da Início, como estão. É extensão de
 * `ColumnScope` porque emite irmãos direto na coluna do bloco.
 */
@Composable
private fun ColumnScope.GroupWaitlistExtras(state: GroupDetailsState, game: NextGameUi) {
    val waitlist = state.waitlist ?: return
    when (waitlist.kind) {
        HomeWaitlistKind.Reserva, HomeWaitlistKind.Manual, HomeWaitlistKind.AfterDeadline -> {
            HomeWaitlistConfirmedSection(
                confirmedRoster = game.confirmedNames,
                confirmedPhotos = game.confirmedPhotos,
                confirmedCount = game.confirmedCount,
                capacity = game.capacity,
            )
            if (waitlist.kind == HomeWaitlistKind.Reserva && game.bellLabel.isNotEmpty()) HomeWaitlistBellCard(label = game.bellLabel)
        }
        HomeWaitlistKind.AvulsoList -> {
            state.memberResponse?.waitlistPosition?.let { position ->
                HomeWaitlistPositionLine(position = position, confirmedCount = game.confirmedCount)
            }
            HomeWaitlistQueueSection(rows = waitlist.rows)
            HomeWaitlistUpsellCard()
        }
    }
}

private val NoGameBadge = 56.dp
private val PhotoInitials = 40.sp
private val NoGameIcon = 26.dp
private const val NoGameBadgeAlpha = 0.12f

@Preview
@Composable
private fun GroupHeroPendingPreview() = SaqzTheme {
    GroupHeroBlock(state = GroupHeroPreviewData.pending, onIntent = {})
}

@Preview
@Composable
private fun GroupHeroAdminNoGamePreview() = SaqzTheme {
    GroupHeroBlock(state = GroupHeroPreviewData.adminNoGame, onIntent = {})
}
