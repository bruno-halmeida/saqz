package br.com.saqz.groups.presentation.ui.home

import br.com.saqz.designsystem.SaqzColumns
import br.com.saqz.groups.presentation.photo.GroupRemotePhotoRoot
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import br.com.saqz.designsystem.SaqzHeaderAction
import br.com.saqz.designsystem.SaqzOrganizerHeader
import br.com.saqz.designsystem.SaqzOrganizerTheme
import org.jetbrains.compose.resources.StringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzDivider
import br.com.saqz.designsystem.SaqzEmptyState
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzSectionHeader
import br.com.saqz.designsystem.SaqzSkeleton
import br.com.saqz.designsystem.SaqzStatusChip
import br.com.saqz.designsystem.SaqzPullToRefresh
import br.com.saqz.designsystem.SaqzToast
import br.com.saqz.designsystem.SaqzToastText
import br.com.saqz.designsystem.saqzInitials
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.attendance.AttendanceStatus
import br.com.saqz.groups.presentation.home.HomeGroupUi
import br.com.saqz.groups.presentation.home.HomeIntent
import br.com.saqz.groups.presentation.home.HomeMemberUi
import br.com.saqz.groups.presentation.home.HomeNextGameUi
import br.com.saqz.groups.presentation.home.HomeState
import br.com.saqz.groups.presentation.home.HomeToast
import br.com.saqz.groups.presentation.home.HomeWaitlistKind
import br.com.saqz.groups.presentation.ui.teams.TeamRatingsNotice
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.teams_home_action
import br.com.saqz.groups.resources.teams_home_title
import br.com.saqz.groups.resources.home_error_message
import br.com.saqz.groups.resources.home_error_title
import br.com.saqz.groups.resources.home_admin_group_chip
import br.com.saqz.groups.resources.home_groups_title
import br.com.saqz.groups.resources.home_groups_view_all
import br.com.saqz.groups.resources.home_greeting
import br.com.saqz.groups.resources.home_first_access_subtitle
import br.com.saqz.groups.resources.home_no_game_action
import br.com.saqz.groups.resources.home_no_game_description
import br.com.saqz.groups.resources.home_notifications_cd
import br.com.saqz.groups.resources.home_retry
import br.com.saqz.groups.resources.home_toast_confirmed
import br.com.saqz.groups.resources.home_toast_declined
import br.com.saqz.groups.resources.home_toast_entry_request_cancel_failed
import br.com.saqz.groups.resources.home_toast_entry_request_canceled
import br.com.saqz.groups.resources.pix_copied
import br.com.saqz.groups.resources.home_toast_waitlisted
import br.com.saqz.groups.resources.home_toast_waitlisted_late
import br.com.saqz.groups.resources.home_toast_waitlisted_manual
import br.com.saqz.groups.resources.refresh_failed
import br.com.saqz.groups.resources.home_toast_map_failed
import org.jetbrains.compose.resources.stringResource

internal object HomeTags {
    fun teamFeedback(gameId: String) = "home-team-feedback-$gameId"
    const val TeamDraw = "home-team-draw"
    const val Content = "home-content"
    const val Error = "home-error"
    const val Loading = "home-loading"
    const val Retry = "home-retry"
    const val NextGame = "home-next-game"
    const val NextGameRoster = "home-next-game-roster"
    const val NextGamePhoto = "home-next-game-photo"
    const val NextGameVenue = "home-next-game-venue"
    const val NextGameDeadline = "home-next-game-deadline"
    const val NextGamePick = "home-next-game-pick"
    const val NextGamePickAction = "home-next-game-pick-action"
    const val LateNotice = "home-late-notice"
    const val Empty = "home-empty"
    const val Groups = "home-groups"
    const val Notifications = "home-notifications"
    const val ResponseYes = "home-response-yes"
    const val ResponseNo = "home-response-no"
    const val ResponseChange = "home-response-change"
    const val ResponseCancel = "home-response-cancel"
    const val ResponseError = "home-response-error"
    const val Toast = "home-toast"
    const val OwnCharges = "home-own-charges"
    const val OwnChargesBanner = "home-own-charges-banner"
    const val OwnChargesBannerAction = "home-own-charges-banner-action"
    const val FirstAccess = "home-first-access"
    const val FirstAccessCreate = "home-first-access-create"
    const val FirstAccessInvite = "home-first-access-invite"
    const val Steps = "home-steps"
    const val InviteSheetField = "home-invite-sheet-field"
    const val InviteSheetSubmit = "home-invite-sheet-submit"

    fun step(number: Int) = "home-step-$number"

    fun group(id: String) = "home-group-$id"
    fun groupPhoto(id: String) = "home-group-photo-$id"

    fun ownCharge(id: String) = "home-own-charge-$id"

    fun ownChargePixCopy(id: String) = "home-own-charge-pix-copy-$id"
    fun ownChargePay(id: String) = "home-own-charge-pay-$id"
}

@Composable
fun HomeScreen(
    state: HomeState,
    onIntent: (HomeIntent) -> Unit,
    modifier: Modifier = Modifier,
    trialProgress: @Composable () -> Unit = {},
) = SaqzOrganizerTheme {
    val metrics = SaqzTheme.metrics
    val member = state.member
    val tag = when {
        state.isLoading -> HomeTags.Loading
        state.loadFailed -> HomeTags.Error
        else -> HomeTags.Content
    }
    val loaded = !state.isLoading && !state.loadFailed
    var moreActionsOpen by rememberSaveable { mutableStateOf(false) }
    Box(
        modifier = modifier.fillMaxSize().background(SaqzTheme.colors.background).testTag(tag),
    ) {
        SaqzPullToRefresh(
            refreshing = state.isRefreshing,
            onRefresh = { onIntent(if (state.loadFailed) HomeIntent.Retry else HomeIntent.PullRefresh) },
            modifier = Modifier.fillMaxSize(),
        ) {
            val scroll = if (loaded) Modifier.verticalScroll(rememberScrollState()) else Modifier
            Column(Modifier.fillMaxSize().then(scroll)) {
                // Mantém a mesma composição enquanto a marca carrega de forma assíncrona na web.
                HomeTopBar(
                    displayName = state.displayName,
                    onIntent = onIntent,
                    subtitle = stringResource(Res.string.home_first_access_subtitle).takeIf { loaded && member?.firstAccess == true },
                )
                when {
                    state.isLoading -> HomeSkeleton()
                    state.loadFailed -> HomeFailure(onIntent)
                    else -> Column(
                        modifier = Modifier.fillMaxWidth()
                            .padding(start = metrics.horizontalPadding, end = metrics.horizontalPadding, bottom = metrics.sectionGap),
                        verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
                    ) {
                        HomeBody(state = state, member = member, onIntent = onIntent, trialProgress = trialProgress) {
                            moreActionsOpen = true
                        }
                    }
                }
            }
        }
        if (!loaded) return@Box
        HomeInviteSheet(state = state, onIntent = onIntent)
        HomeCancelEntryRequestSheet(state = state, onIntent = onIntent)
        HomeMoreActionsSheet(
            open = moreActionsOpen,
            admin = member?.admin,
            nextGame = member?.nextGame,
            onClose = { moreActionsOpen = false },
            onIntent = onIntent,
        )
        state.toast?.let { toast ->
            SaqzToast(
                visible = true,
                onDismiss = { onIntent(HomeIntent.DismissToast) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(metrics.horizontalPadding)
                    .testTag(HomeTags.Toast),
            ) {
                SaqzToastText(text = stringResource(toast.message()))
            }
        }
    }
}

/**
 * Cabeçalho azul da Início (organizador-topbar): marca, "Fala, <nome>!" e o sino de Notificações. Sem ponto de não
 * lidas: o agregado da Início não traz contagem. Aparece também no carregamento e no erro, como no protótipo.
 */
@Composable
private fun HomeTopBar(displayName: String?, onIntent: (HomeIntent) -> Unit, subtitle: String? = null) {
    SaqzOrganizerHeader(
        title = null,
        subtitle = subtitle,
        greeting = displayName?.let { stringResource(Res.string.home_greeting, it) },
        action = {
            SaqzHeaderAction(
                icon = SaqzIcons.Bell,
                contentDescription = stringResource(Res.string.home_notifications_cd),
                onClick = { onIntent(HomeIntent.OpenNotifications) },
                modifier = Modifier.testTag(HomeTags.Notifications),
            )
        },
    )
}

@Composable
private fun HomeSkeleton() {
    val metrics = SaqzTheme.metrics
    Column(
        modifier = Modifier.padding(horizontal = metrics.horizontalPadding),
        verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        SaqzCard {
            SaqzSkeleton(height = metrics.buttonHeight * 3)
            SaqzSkeleton(width = metrics.buttonHeight * 5, height = metrics.buttonHeight / 2)
            SaqzSkeleton(height = metrics.buttonHeight)
            SaqzSkeleton(height = metrics.buttonHeight / 3)
        }
        SaqzCard {
            SaqzSkeleton(width = metrics.buttonHeight * 3, height = metrics.buttonHeight / 2)
            SaqzSkeleton(height = metrics.avatarSize)
            SaqzSkeleton(height = metrics.avatarSize)
        }
    }
}

@Composable
private fun HomeFailure(onIntent: (HomeIntent) -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        SaqzEmptyState(
            title = stringResource(Res.string.home_error_title),
            description = stringResource(Res.string.home_error_message),
            action = stringResource(Res.string.home_retry),
            onAction = { onIntent(HomeIntent.Retry) },
            modifier = Modifier.testTag(HomeTags.Retry),
        )
    }
}

/**
 * O miolo da Início abaixo do cabeçalho. Avisos primeiro (teste encerrado ou o progresso do teste, pedidos de
 * entrada), depois o estado: primeiro acesso guia; com grupo, o cartão do próximo jogo e a dívida vencida na coluna
 * principal, e "Para resolver", os atalhos do gestor, os próximos jogos e os grupos na secundária (lado a lado só
 * na tela larga, empilhadas no celular).
 */
@Composable
private fun HomeBody(
    state: HomeState,
    member: HomeMemberUi?,
    onIntent: (HomeIntent) -> Unit,
    trialProgress: @Composable () -> Unit,
    onMoreActions: () -> Unit,
) {
    val firstAccess = member?.firstAccess == true
    if (state.ownerTrialEnded) HomeTrialEndedNotice() else trialProgress()
    // SORT-005: o pós-jogo do dono, por 7 dias depois do fim do jogo com times divulgados.
    state.teamFeedback.forEach { HomeTeamFeedbackCard(it, onIntent) }
    member?.pendingRequests?.forEach {
        HomePendingRequestNotice(it, cancelEnabled = !state.cancelingEntry, onIntent = onIntent)
    }
    when {
        member == null -> Text(
            text = stringResource(Res.string.home_error_message),
            style = SaqzTheme.typography.body,
            color = SaqzTheme.colors.textSecondary,
        )
        // O guia da Início só aparece enquanto não há grupo.
        firstAccess -> if (member.pendingRequests.isNotEmpty()) {
            HomePendingCreateGroup(onIntent)
        } else {
            SaqzColumns(primary = { HomeFirstAccessHero(onIntent) }, secondary = { HomeFirstAccessSteps(onIntent) })
        }
        else -> SaqzColumns(
            primary = { HomePrimaryColumn(state, member, onIntent) },
            secondary = { HomeSecondaryColumn(member, onIntent, onMoreActions) },
        )
    }
}

@Composable
private fun HomePrimaryColumn(state: HomeState, member: HomeMemberUi, onIntent: (HomeIntent) -> Unit) {
    member.nextGame?.let { game ->
        val nextGameGroup = member.groups.firstOrNull { it.id == game.groupId }
        HomeNextGameCard(
            game = game,
            isAdmin = isAdminOfNextGame(game, member.admin),
            canDivideTeams = game.gameId.isNotBlank() && nextGameGroup?.isAdmin == true &&
                nextGameGroup.unratedTeamMemberCount != null,
            unratedTeamMemberCount = nextGameGroup?.unratedTeamMemberCount,
            responding = state.responding,
            responseFailed = state.responseFailed,
            planPaused = state.responsePlanPaused,
            responseOffline = state.responseOffline,
            onIntent = onIntent,
        )
        // Fora do cartão: quem está na reserva vê a fila, gestor ou não.
        HomeWaitlistExtras(game = game)
    } ?: member.admin?.let { admin -> HomeAdminNoGame(admin = admin, onIntent = onIntent) } ?: HomeNoGame(onIntent)
    // Dívida vencida é tão pessoal quanto o RSVP: vem logo abaixo do cartão do jogo (VUL-220).
    state.ownCharges?.takeIf { it.overdueGroups.isNotEmpty() }?.let {
        HomeOwnChargesSection(ownCharges = it, pixCopiedGroupId = state.pixCopiedGroupId, onIntent = onIntent)
    }
    // Um convite por vez, priorizando o grupo do próximo jogo.
    val eligible = member.groups.filter { it.isAdmin && (it.unratedTeamMemberCount ?: 0) > 0 }
    (eligible.firstOrNull { it.id == member.nextGame?.groupId } ?: eligible.firstOrNull())?.let { group ->
        TeamRatingsNotice(
            count = group.unratedTeamMemberCount ?: 0,
            groupName = group.name,
            onRate = { onIntent(HomeIntent.RateMembers(group.id)) },
        )
    }
}

@Composable
private fun HomeSecondaryColumn(member: HomeMemberUi, onIntent: (HomeIntent) -> Unit, onMoreActions: () -> Unit) {
    // Para o gestor, o que o grupo espera dele vem antes dos atalhos, dos próximos jogos e dos grupos (VUL-202).
    member.admin?.let { admin ->
        HomeAdminWaitingSection(admin = admin, onIntent = onIntent)
        // Sem jogo marcado os dois verbos já estão no cartão de "Sem jogo marcado".
        if (member.nextGame != null) {
            HomeAdminShortcuts(admin = admin, nextGame = member.nextGame, onIntent = onIntent, onMoreActions = onMoreActions)
        }
    }
    HomeUpcomingSection(games = member.upcomingGames, onIntent = onIntent)
    HomeGroups(member.groups, member.nextGame?.photoUrl, onIntent)
}

private fun HomeToast.message(): StringResource = when (this) {
    HomeToast.Confirmed -> Res.string.home_toast_confirmed
    HomeToast.Declined -> Res.string.home_toast_declined
    HomeToast.Waitlisted -> Res.string.home_toast_waitlisted
    HomeToast.WaitlistedManual -> Res.string.home_toast_waitlisted_manual
    HomeToast.WaitlistedAfterDeadline -> Res.string.home_toast_waitlisted_late
    HomeToast.PixCopied -> Res.string.pix_copied
    HomeToast.EntryRequestCanceled -> Res.string.home_toast_entry_request_canceled
    HomeToast.EntryRequestCancelFailed -> Res.string.home_toast_entry_request_cancel_failed
    HomeToast.RefreshFailed -> Res.string.refresh_failed
    HomeToast.MapOpenFailed -> Res.string.home_toast_map_failed
}

/**
 * Seções extras que aparecem abaixo do cartão só quando o membro está em espera:
 * reserva (6b) mostra os confirmados e o card sino; lista do avulso (6e) mostra a
 * linha de posição, a fila e o upsell. Decomposto em `HomeWaitlistSections.kt`
 * porque o detalhe do grupo reutiliza as peças.
 */
@Composable
private fun HomeWaitlistExtras(
    game: HomeNextGameUi,
) {
    if (game.ownAttendance != AttendanceStatus.Waitlisted) return
    val kind = game.waitlistKind ?: HomeWaitlistKind.Reserva
    when (kind) {
        HomeWaitlistKind.Reserva, HomeWaitlistKind.Manual, HomeWaitlistKind.AfterDeadline -> {
            HomeWaitlistConfirmedSection(
                confirmedRoster = game.confirmedRoster,
                confirmedPhotos = game.confirmedPhotos,
                confirmedCount = game.confirmedCount,
                capacity = game.capacity,
            )
            if (kind == HomeWaitlistKind.Reserva && game.deadlineBellLabel.isNotEmpty()) {
                HomeWaitlistBellCard(label = game.deadlineBellLabel)
            }
        }
        HomeWaitlistKind.AvulsoList -> {
            game.waitlistPosition?.let { position ->
                HomeWaitlistPositionLine(
                    position = position,
                    confirmedCount = game.confirmedCountTotal,
                )
            }
            HomeWaitlistQueueSection(rows = game.waitlistedRoster)
            HomeWaitlistUpsellCard()
        }
    }
}

/** Atleta sem jogo marcado: o cartão claro de "Sem jogo marcado" leva aos grupos. */
@Composable
private fun HomeNoGame(onIntent: (HomeIntent) -> Unit) {
    HomeNoGameCard(description = stringResource(Res.string.home_no_game_description)) {
        SaqzButton(
            label = stringResource(Res.string.home_no_game_action),
            onClick = { onIntent(HomeIntent.OpenGroups) },
            variant = SaqzButtonVariant.Secondary,
            fullWidth = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun HomeGroups(groups: List<HomeGroupUi>, featuredPhoto: String?, onIntent: (HomeIntent) -> Unit) {
    // Cabeçalho sem lista embaixo parece erro, não vazio: sem grupo a seção some inteira.
    if (groups.isEmpty()) return
    Column(
        modifier = Modifier.testTag(HomeTags.Groups),
        verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.blockGap),
    ) {
        SaqzSectionHeader(
            title = stringResource(Res.string.home_groups_title),
            action = stringResource(Res.string.home_groups_view_all),
            onAction = { onIntent(HomeIntent.OpenGroups) },
        )
        if (groups.isNotEmpty()) {
            SaqzCard(padded = false) {
                groups.forEachIndexed { index, group ->
                    HomeGroupRow(group, featuredPhoto, onClick = { onIntent(HomeIntent.OpenGroup(group.id)) })
                    if (index < groups.lastIndex) SaqzDivider()
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HomeGroupRow(group: HomeGroupUi, featuredPhoto: String?, onClick: () -> Unit) {
    val metrics = SaqzTheme.metrics
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = metrics.minimumTouchTarget)
            .clickable(onClickLabel = group.name, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = group.name }
            .testTag(HomeTags.group(group.id))
            .padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        Box(
            modifier = Modifier
                .size(metrics.iconButtonSize - metrics.subGrid / 2)
                .clip(RoundedCornerShape(metrics.inputRadius + metrics.subGrid / 2))
                .background(SaqzTheme.colors.surfaceSoft),
            contentAlignment = Alignment.Center,
        ) {
            GroupRemotePhotoRoot(
                photoUrl = group.photoUrl?.takeUnless { it == featuredPhoto },
                modifier = Modifier.fillMaxSize().testTag(HomeTags.groupPhoto(group.id)),
            ) {
                Text(
                    text = saqzInitials(group.name),
                    style = SaqzTheme.typography.label,
                    color = SaqzTheme.colors.primary,
                )
            }
        }
        // Chip ao lado do nome, meta embaixo: no fim da linha ele espremia a coluna e a
        // meta quebrava em duas linhas.
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(metrics.subGrid / 2)) {
            // FlowRow: com fonte grande o chip "Administrador" desce para a linha de baixo, inteiro.
            FlowRow(
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.grid),
                verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
            ) {
                Text(
                    text = group.name,
                    style = SaqzTheme.typography.compactTitle,
                    color = SaqzTheme.colors.textPrimary,
                )
                if (group.isAdmin) {
                    SaqzStatusChip(
                        text = stringResource(Res.string.home_admin_group_chip),
                        tone = SaqzChipTone.Brand,
                    )
                }
            }
            Text(
                text = group.meta,
                style = SaqzTheme.typography.compactMeta,
                color = SaqzTheme.colors.textSecondary,
            )
        }
        SaqzIcon(SaqzIcons.ChevronRight, tint = SaqzTheme.colors.textSecondary)
    }
}

@Preview(name = "Home carregando", widthDp = 390, heightDp = 844)
@Composable
private fun HomeLoadingPreview() = SaqzTheme {
    HomeScreen(HomeState(), onIntent = {})
}

@Preview(name = "Home erro", widthDp = 390, heightDp = 844)
@Composable
private fun HomeFailurePreview() = SaqzTheme {
    HomeScreen(HomeState(isLoading = false, loadFailed = true), onIntent = {})
}

@Preview(name = "Home com próximo jogo", widthDp = 390, heightDp = 844)
@Composable
private fun HomeContentPreview() = SaqzTheme {
    HomeScreen(previewState(), onIntent = {})
}

@Preview(name = "Home com cobrança no prazo", widthDp = 390, heightDp = 1000)
@Composable
private fun HomeOwnChargesPreview() = SaqzTheme {
    HomeScreen(previewState().copy(ownCharges = previewOwnCharges()), onIntent = {})
}

@Preview(name = "Home com cobrança vencida", widthDp = 390, heightDp = 1200)
@Composable
private fun HomeOwnChargesOverduePreview() = SaqzTheme {
    HomeScreen(previewState().copy(ownCharges = previewOwnChargesOverdue()), onIntent = {})
}

@Preview(name = "Home sem jogo", widthDp = 390, heightDp = 844)
@Composable
private fun HomeEmptyPreview() = SaqzTheme {
    HomeScreen(previewState(nextGame = null), onIntent = {})
}

@Preview(name = "Home primeiro acesso", widthDp = 390, heightDp = 844)
@Composable
private fun HomeFirstAccessPreview() = SaqzTheme {
    HomeScreen(firstAccessPreviewState(), onIntent = {})
}

@Preview(name = "Home primeiro acesso · folha de convite", widthDp = 390, heightDp = 844)
@Composable
private fun HomeInviteSheetPreview() = SaqzTheme {
    HomeScreen(
        firstAccessPreviewState().copy(
            inviteSheetOpen = true,
            inviteLink = "https://saqz.app/",
            inviteLinkInvalid = true,
        ),
        onIntent = {},
    )
}

private fun firstAccessPreviewState() = HomeState(
    isLoading = false,
    displayName = "Bruna",
    member = HomeMemberUi(nextGame = null, groups = emptyList()),
)

@Preview(name = "Home reserva (6b)", widthDp = 390, heightDp = 1200)
@Composable
private fun HomeReservaPreview() = SaqzTheme {
    HomeScreen(previewState(nextGame = reservaPreviewGame()), onIntent = {})
}

@Preview(name = "Home lista de espera do avulso (6e)", widthDp = 390, heightDp = 1200)
@Composable
private fun HomeAvulsoListPreview() = SaqzTheme {
    HomeScreen(previewState(nextGame = avulsoListPreviewGame()), onIntent = {})
}

private fun previewState(
    nextGame: HomeNextGameUi? = HomeNextGameUi(
        groupId = "ceret",
        gameId = "game-1",
        groupName = "Vôlei do CERET",
        dateTime = "Ter, 28/07 · 19h30",
        local = "CERET — Quadra 2 · Tatuapé",
        deadline = "Prioridade dos mensalistas até hoje às 18h.",
        confirmedSummary = "9 de 12 confirmados",
        confirmedCount = 9,
        capacity = 12,
        rosterNames = listOf("Ana Souza", "Bruna Lima", "Caio", "Duda"),
        ownAttendance = null,
        weekday = "terça",
        time = "19h30",
        calendarDay = "28",
        calendarMonth = "JUL",
        dayLabel = "Terça",
        display = "Terça, 19h30",
        meta = "28 de julho · CERET — Quadra 2 · Tatuapé",
    ),
) = HomeState(
    isLoading = false,
    displayName = "Bruna",
    member = HomeMemberUi(
        nextGame = nextGame,
        groups = listOf(
            HomeGroupUi("ceret", "Vôlei do CERET", "26 pessoas · 18 jogos", isAdmin = true),
            HomeGroupUi("pacaembu", "Vôlei Pacaembu", "14 pessoas · 6 jogos"),
        ),
    ),
)

private fun reservaPreviewGame() = HomeNextGameUi(
    groupId = "ceret",
    gameId = "game-1",
    groupName = "Vôlei do CERET",
    dateTime = "Ter, 28/07 · 19h30",
    local = "CERET — Quadra 2 · Tatuapé",
    deadline = "Prioridade dos mensalistas até hoje às 18h.",
    confirmedSummary = "12 de 12 confirmados",
    confirmedCount = 12,
    capacity = 12,
    rosterNames = listOf("Ana Souza", "Bruna Lima", "Caio", "Duda"),
    ownAttendance = AttendanceStatus.Waitlisted,
    weekday = "terça",
    time = "19h30",
    calendarDay = "28",
    calendarMonth = "JUL",
    dayLabel = "Terça",
    display = "Terça, 19h30",
    meta = "28 de julho · CERET — Quadra 2 · Tatuapé",
    confirmationOpen = true,
    waitlistKind = HomeWaitlistKind.Reserva,
    waitlistPosition = 1,
    confirmedRoster = listOf("Ana Souza", "Bruna Lima", "Caio", "Duda", "Eva", "Tiago"),
    deadlineBellLabel = "Se você subir, sua presença aparece aqui. Confira antes do jogo.",
)

private fun avulsoListPreviewGame() = HomeNextGameUi(
    groupId = "ceret",
    gameId = "game-1",
    groupName = "Vôlei do CERET",
    dateTime = "Ter, 28/07 · 19h30",
    local = "CERET — Quadra 2 · Tatuapé",
    deadline = "Prioridade dos mensalistas até hoje às 18h.",
    confirmedSummary = "9 de 12 confirmados",
    confirmedCount = 9,
    capacity = 12,
    rosterNames = listOf("Ana Souza", "Bruna Lima", "Caio"),
    ownAttendance = AttendanceStatus.Waitlisted,
    weekday = "terça",
    time = "19h30",
    calendarDay = "28",
    calendarMonth = "JUL",
    dayLabel = "Terça",
    display = "Terça, 19h30",
    meta = "28 de julho · CERET — Quadra 2 · Tatuapé",
    confirmationOpen = true,
    waitlistKind = HomeWaitlistKind.AvulsoList,
    waitlistPosition = 2,
    confirmedRoster = listOf("Ana Souza", "Bruna Lima", "Caio"),
    waitlistedRoster = listOf(
        br.com.saqz.groups.presentation.home.HomeWaitlistRowUi(name = "Lucas Pereira", position = 1, isSelf = false),
        br.com.saqz.groups.presentation.home.HomeWaitlistRowUi(name = "Bruna Silva", position = 2, isSelf = true),
        br.com.saqz.groups.presentation.home.HomeWaitlistRowUi(name = "Tiago Moraes", position = 3, isSelf = false),
    ),
    confirmedCountTotal = 9,
)

@Preview(name = "Home organizador · fila manual e Para resolver", widthDp = 390, heightDp = 1100)
@Composable
private fun HomeOrganizerPreview() = SaqzTheme {
    val base = previewState()
    val game = checkNotNull(base.member?.nextGame).copy(
        groupName = "Vôlei dos Cria",
        local = "Santa Arena",
        time = "20h30",
        calendarDay = "18",
        calendarMonth = "DEZ",
        dayLabel = "Hoje",
        confirmedCount = 17,
        capacity = 18,
        ownAttendance = AttendanceStatus.Confirmed,
        promotionMode = br.com.saqz.groups.domain.group.PromotionMode.MANUAL,
        waitlistCount = 2,
        waitlistedRoster = listOf(
            br.com.saqz.groups.presentation.home.HomeWaitlistRowUi(name = "Duda Lima", position = 1, isSelf = false),
            br.com.saqz.groups.presentation.home.HomeWaitlistRowUi(name = "Theo Alves", position = 2, isSelf = false),
        ),
    )
    HomeScreen(
        base.copy(
            displayName = "Bruno",
            member = base.member?.copy(
                nextGame = game.copy(groupId = "ceret"),
                admin = br.com.saqz.groups.presentation.home.HomeAdminReadModelUi(
                    groups = listOf(
                        br.com.saqz.groups.presentation.home.HomeAdminGroupUi(
                            id = "ceret",
                            name = "Vôlei dos Cria",
                            entryRequestCount = 1,
                            monthlyCharges = br.com.saqz.groups.presentation.home.HomeMonthlyChargesUi(2, "R$ 80,00", "DEZ"),
                            gameToSettle = null,
                        ),
                    ),
                ),
            ),
        ),
        onIntent = {},
    )
}

/** SORT-005: "Os times ficaram equilibrados?" no azul da marca, com o botão branco. */
@Composable
private fun HomeTeamFeedbackCard(prompt: br.com.saqz.groups.presentation.home.HomeTeamFeedbackUi, onIntent: (HomeIntent) -> Unit) {
    br.com.saqz.designsystem.SaqzHeroCard(
        kicker = prompt.meta,
        title = stringResource(Res.string.teams_home_title),
        modifier = Modifier.testTag(HomeTags.teamFeedback(prompt.gameId)),
    ) {
        br.com.saqz.designsystem.SaqzButton(
            stringResource(Res.string.teams_home_action),
            { onIntent(HomeIntent.OpenTeamFeedback(prompt.groupId, prompt.gameId)) },
            variant = br.com.saqz.designsystem.SaqzButtonVariant.Inverse,
            fullWidth = true,
        )
    }
}
