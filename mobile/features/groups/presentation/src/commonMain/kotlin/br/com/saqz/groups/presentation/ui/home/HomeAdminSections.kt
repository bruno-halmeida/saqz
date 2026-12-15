package br.com.saqz.groups.presentation.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import br.com.saqz.designsystem.SaqzBottomSheet
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzDivider
import br.com.saqz.designsystem.SaqzHomeShortcut
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzSheetAction
import br.com.saqz.designsystem.SaqzStatusChip
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.presentation.home.HomeAdminGroupUi
import br.com.saqz.groups.presentation.home.HomeAdminReadModelUi
import br.com.saqz.groups.presentation.home.HomeGameToReviewUi
import br.com.saqz.groups.presentation.home.HomeIntent
import br.com.saqz.groups.presentation.home.HomeNextGameUi
import br.com.saqz.groups.presentation.ui.components.WaitingRow
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.home_admin_cd_shortcut_create_game
import br.com.saqz.groups.resources.home_admin_cd_waiting_entry_requests
import br.com.saqz.groups.resources.home_admin_cd_waiting_monthly
import br.com.saqz.groups.resources.home_admin_cd_waiting_review
import br.com.saqz.groups.resources.home_admin_cd_waiting_settle
import br.com.saqz.groups.resources.home_admin_no_game_description
import br.com.saqz.groups.resources.home_admin_shortcuts_create_game
import br.com.saqz.groups.resources.home_admin_shortcuts_invite
import br.com.saqz.groups.resources.home_admin_waiting_entry_requests
import br.com.saqz.groups.resources.home_admin_waiting_entry_requests_meta
import br.com.saqz.groups.resources.home_admin_waiting_monthly
import br.com.saqz.groups.resources.home_admin_waiting_monthly_meta
import br.com.saqz.groups.resources.home_admin_waiting_review
import br.com.saqz.groups.resources.home_admin_waiting_review_meta
import br.com.saqz.groups.resources.home_admin_waiting_review_more
import br.com.saqz.groups.resources.home_admin_waiting_settle
import br.com.saqz.groups.resources.home_admin_waiting_settle_meta
import br.com.saqz.groups.resources.home_more_actions
import br.com.saqz.groups.resources.home_more_finance
import br.com.saqz.groups.resources.home_more_group
import br.com.saqz.groups.resources.home_more_invite
import br.com.saqz.groups.resources.home_more_roster
import br.com.saqz.groups.resources.home_no_game_hero_title
import br.com.saqz.groups.resources.home_tasks_count_cd
import br.com.saqz.groups.resources.home_tasks_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal object HomeAdminTags {
    const val Hero = "home-admin-hero"
    const val Waiting = "home-admin-waiting"
    const val Shortcuts = "home-admin-shortcuts"
    const val ShortcutCreateGame = "home-admin-shortcut-create-game"
    const val ShortcutInvite = "home-admin-shortcut-invite"
    const val ShortcutMore = "home-admin-shortcut-more"
    const val MoreSheet = "home-admin-more-sheet"
    const val MoreRoster = "home-admin-more-roster"
    const val MoreGroup = "home-admin-more-group"
    const val MoreFinance = "home-admin-more-finance"
    const val WaitingCount = "home-admin-waiting-count"
    const val Score = "home-admin-score"
    const val EmptyCreateGame = "home-admin-empty-create-game"
    const val EmptyInvite = "home-admin-empty-invite"

    fun entryRequests(groupId: String) = "home-admin-entry-requests-$groupId"
    fun monthly(groupId: String) = "home-admin-monthly-$groupId"
    fun settle(groupId: String) = "home-admin-settle-$groupId"
    fun review(groupId: String) = "home-admin-review-$groupId"
}

/**
 * O usuário administra o grupo do próximo jogo? O cartão do jogo segue o papel dele nesse grupo: gestor ganha a
 * fila manual e o placar de quem falta no rodapé; atleta, só a própria resposta. Os dois respondem presença.
 */
internal fun isAdminOfNextGame(
    nextGame: HomeNextGameUi,
    admin: HomeAdminReadModelUi?,
): Boolean = admin?.groups?.any { it.id == nextGame.groupId } == true

/**
 * Gestor sem jogo marcado (organizador-topbar): cartão claro "Sem jogo marcado" com os dois verbos dele, "Marcar
 * jogo" e "Convidar". Sem jogo, os atalhos de baixo somem — eles já estão aqui.
 */
@Composable
internal fun HomeAdminNoGame(
    admin: HomeAdminReadModelUi,
    onIntent: (HomeIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryGroupId = admin.groups.firstOrNull()?.id ?: return
    HomeNoGameCard(
        description = stringResource(Res.string.home_admin_no_game_description),
        modifier = modifier,
    ) {
        SaqzButton(
            label = stringResource(Res.string.home_admin_shortcuts_create_game),
            onClick = { onIntent(HomeIntent.OpenGameEditor(primaryGroupId)) },
            variant = SaqzButtonVariant.Primary,
            fullWidth = true,
            modifier = Modifier.fillMaxWidth().testTag(HomeAdminTags.EmptyCreateGame),
        )
        SaqzButton(
            label = stringResource(Res.string.home_admin_shortcuts_invite),
            onClick = { onIntent(HomeIntent.OpenInvite(primaryGroupId)) },
            variant = SaqzButtonVariant.Secondary,
            fullWidth = true,
            modifier = Modifier.fillMaxWidth().testTag(HomeAdminTags.EmptyInvite),
        )
    }
}

/** O cartão claro de "Sem jogo marcado", do atleta e do gestor: ícone, título, apoio e as ações de cada papel. */
@Composable
internal fun HomeNoGameCard(
    description: String,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    SaqzCard(modifier = modifier.testTag(HomeTags.Empty)) {
        Box(
            modifier = Modifier
                .size(metrics.iconButtonSize)
                .clip(CircleShape)
                .background(colors.surfaceSoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            SaqzIcon(SaqzIcons.Calendar, tint = colors.primary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
            Text(
                text = stringResource(Res.string.home_no_game_hero_title),
                style = SaqzTheme.typography.title,
                color = colors.textPrimary,
            )
            Text(
                text = description,
                style = SaqzTheme.typography.body,
                color = colors.textSecondary,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid), content = actions)
    }
}

/**
 * "Para resolver" (organizador-topbar): um cartão só, com o título e a contagem real das pendências ao lado, e uma
 * linha acionável por pendência de cada grupo administrado — pedidos de entrada, mensalidades em aberto, jogo a
 * acertar e jogo cancelado a revisar. Linhas sem pendência não aparecem; sem nenhuma, o cartão some.
 */
@Composable
internal fun HomeAdminWaitingSection(
    admin: HomeAdminReadModelUi,
    onIntent: (HomeIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val items = admin.groups.flatMap { group -> buildWaitingItems(group) }
    if (items.isEmpty()) return
    val countDescription = pluralStringResource(Res.plurals.home_tasks_count_cd, items.size, items.size)
    SaqzCard(padded = false, modifier = modifier.testTag(HomeAdminTags.Waiting)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = metrics.horizontalPadding, end = metrics.horizontalPadding, top = metrics.horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.subGrid * 2),
        ) {
            Text(
                text = stringResource(Res.string.home_tasks_title),
                style = SaqzTheme.typography.title,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            SaqzStatusChip(
                text = items.size.toString(),
                tone = SaqzChipTone.Brand,
                modifier = Modifier
                    .testTag(HomeAdminTags.WaitingCount)
                    .semantics(mergeDescendants = true) { contentDescription = countDescription },
            )
        }
        items.forEachIndexed { index, item ->
            HomeWaitingRow(item = item, onIntent = onIntent)
            if (index < items.lastIndex) SaqzDivider()
        }
    }
}

private data class HomeWaitingItem(
    val groupId: String,
    val groupName: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val meta: String,
    val a11y: String,
    val tag: String,
    val action: HomeIntent,
)

@Composable
private fun buildWaitingItems(group: HomeAdminGroupUi): List<HomeWaitingItem> = buildList {
    if (group.entryRequestCount > 0) {
        add(
            HomeWaitingItem(
                groupId = group.id,
                groupName = group.name,
                icon = SaqzIcons.Users,
                title = pluralStringResource(
                    Res.plurals.home_admin_waiting_entry_requests,
                    group.entryRequestCount,
                    group.entryRequestCount,
                ),
                meta = stringResource(
                    Res.string.home_admin_waiting_entry_requests_meta,
                    group.name,
                ),
                a11y = pluralStringResource(
                    Res.plurals.home_admin_cd_waiting_entry_requests,
                    group.entryRequestCount,
                    group.entryRequestCount,
                    group.name,
                ),
                tag = HomeAdminTags.entryRequests(group.id),
                action = HomeIntent.OpenInvite(group.id),
            ),
        )
    }
    group.monthlyCharges?.let { charges ->
        add(
            HomeWaitingItem(
                groupId = group.id,
                groupName = group.name,
                icon = SaqzIcons.CreditCard,
                title = pluralStringResource(
                    Res.plurals.home_admin_waiting_monthly,
                    charges.count,
                    charges.count,
                ),
                meta = stringResource(
                    Res.string.home_admin_waiting_monthly_meta,
                    charges.formattedTotal,
                    charges.month,
                ),
                a11y = pluralStringResource(
                    Res.plurals.home_admin_cd_waiting_monthly,
                    charges.count,
                    charges.count,
                    group.name,
                ),
                tag = HomeAdminTags.monthly(group.id),
                action = HomeIntent.OpenCashbox(group.id),
            ),
        )
    }
    group.gameToReview?.let { game ->
        add(
            HomeWaitingItem(
                groupId = group.id,
                groupName = group.name,
                icon = SaqzIcons.Calendar,
                title = stringResource(
                    Res.string.home_admin_waiting_review,
                    game.formattedDate,
                ),
                meta = reviewMeta(game),
                a11y = stringResource(
                    Res.string.home_admin_cd_waiting_review,
                    game.formattedDate,
                    group.name,
                ),
                tag = HomeAdminTags.review(group.id),
                action = HomeIntent.OpenGameSettlement(group.id, game.gameId),
            ),
        )
    }
    group.gameToSettle?.let { game ->
        add(
            HomeWaitingItem(
                groupId = group.id,
                groupName = group.name,
                icon = SaqzIcons.Calendar,
                title = stringResource(
                    Res.string.home_admin_waiting_settle,
                    game.formattedDate,
                ),
                meta = pluralStringResource(
                    Res.plurals.home_admin_waiting_settle_meta,
                    game.diaristCount,
                    game.diaristCount,
                    game.formattedTotal,
                ),
                a11y = stringResource(
                    Res.string.home_admin_cd_waiting_settle,
                    game.formattedDate,
                    group.name,
                ),
                tag = HomeAdminTags.settle(group.id),
                action = HomeIntent.OpenGameSettlement(group.id, game.gameId),
            ),
        )
    }
}

@Composable
private fun reviewMeta(game: HomeGameToReviewUi): String {
    val base = pluralStringResource(Res.plurals.home_admin_waiting_review_meta, game.reviewCount, game.reviewCount)
    if (game.otherGameCount == 0) return base
    return pluralStringResource(Res.plurals.home_admin_waiting_review_more, game.otherGameCount, base, game.otherGameCount)
}

@Composable
private fun HomeWaitingRow(
    item: HomeWaitingItem,
    onIntent: (HomeIntent) -> Unit,
) {
    WaitingRow(
        icon = item.icon,
        title = item.title,
        meta = item.meta,
        contentDescription = item.a11y,
        onClick = { onIntent(item.action) },
        tag = item.tag,
        // A Início nunca limitou a meta; o default de 1 linha é do detalhe do grupo.
        metaMaxLines = Int.MAX_VALUE,
    ) {
        SaqzIcon(SaqzIcons.ChevronRight, tint = SaqzTheme.colors.textSecondary)
    }
}

/**
 * Atalhos do gestor abaixo do "Para resolver" (organizador-topbar): "Marcar jogo" e "Mais ações", que abre a folha
 * com o resto ([HomeMoreActionsSheet]). Valem para o grupo do próximo jogo quando o usuário o administra; senão,
 * para o primeiro grupo administrado.
 */
@Composable
internal fun HomeAdminShortcuts(
    admin: HomeAdminReadModelUi,
    nextGame: HomeNextGameUi?,
    onIntent: (HomeIntent) -> Unit,
    onMoreActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = SaqzTheme.metrics
    val groupId = shortcutGroupId(admin, nextGame) ?: return
    Row(
        modifier = modifier.fillMaxWidth().testTag(HomeAdminTags.Shortcuts),
        horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        SaqzHomeShortcut(
            icon = SaqzIcons.Calendar,
            label = stringResource(Res.string.home_admin_shortcuts_create_game),
            contentDescription = stringResource(Res.string.home_admin_cd_shortcut_create_game),
            onClick = { onIntent(HomeIntent.OpenGameEditor(groupId)) },
            modifier = Modifier.weight(1f).testTag(HomeAdminTags.ShortcutCreateGame),
        )
        SaqzHomeShortcut(
            icon = SaqzIcons.MoreHorizontal,
            label = stringResource(Res.string.home_more_actions),
            onClick = onMoreActions,
            modifier = Modifier.weight(1f).testTag(HomeAdminTags.ShortcutMore),
        )
    }
}

/** O grupo dos atalhos: o do próximo jogo se o usuário o administra, senão o primeiro administrado. */
internal fun shortcutGroupId(admin: HomeAdminReadModelUi, nextGame: HomeNextGameUi?): String? =
    admin.groups.firstOrNull { it.id == nextGame?.groupId }?.id ?: admin.groups.firstOrNull()?.id

/**
 * "Mais ações" do grupo dos atalhos: convidar, conferir a lista do próximo jogo (só quando o jogo é deste grupo),
 * a agenda do grupo e o financeiro. Cada linha fecha a folha e navega pelo mesmo intent que a tela já tinha.
 * Mora no nível da tela (fora da rolagem) para cobrir a Início inteira, como a folha de convite.
 */
@Composable
internal fun HomeMoreActionsSheet(
    open: Boolean,
    admin: HomeAdminReadModelUi?,
    nextGame: HomeNextGameUi?,
    onClose: () -> Unit,
    onIntent: (HomeIntent) -> Unit,
) {
    val groupId = admin?.let { shortcutGroupId(it, nextGame) }
    val group = admin?.groups?.firstOrNull { it.id == groupId }
    val go: (HomeIntent) -> Unit = { intent ->
        onClose()
        onIntent(intent)
    }
    SaqzBottomSheet(
        open = open && group != null,
        onClose = onClose,
        title = stringResource(Res.string.home_more_actions),
        description = group?.name,
        modifier = Modifier.testTag(HomeAdminTags.MoreSheet),
    ) {
        group ?: return@SaqzBottomSheet
        SaqzSheetAction(
            icon = SaqzIcons.UserPlus,
            label = stringResource(Res.string.home_more_invite),
            onClick = { go(HomeIntent.OpenInvite(group.id)) },
            divider = false,
            modifier = Modifier.testTag(HomeAdminTags.ShortcutInvite),
        )
        nextGame?.takeIf { it.groupId == group.id }?.let { game ->
            SaqzSheetAction(
                icon = SaqzIcons.Users,
                label = stringResource(Res.string.home_more_roster),
                hint = game.confirmedSummary,
                onClick = { go(HomeIntent.OpenGame(game.groupId, game.gameId)) },
                modifier = Modifier.testTag(HomeAdminTags.MoreRoster),
            )
        }
        SaqzSheetAction(
            icon = SaqzIcons.Calendar,
            label = stringResource(Res.string.home_more_group),
            hint = group.name,
            onClick = { go(HomeIntent.OpenGroup(group.id)) },
            modifier = Modifier.testTag(HomeAdminTags.MoreGroup),
        )
        SaqzSheetAction(
            icon = SaqzIcons.Wallet,
            label = stringResource(Res.string.home_more_finance),
            hint = group.name,
            onClick = { go(HomeIntent.OpenCashbox(group.id)) },
            modifier = Modifier.testTag(HomeAdminTags.MoreFinance),
        )
    }
}
