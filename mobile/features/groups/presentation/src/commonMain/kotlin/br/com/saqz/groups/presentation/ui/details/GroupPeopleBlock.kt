package br.com.saqz.groups.presentation.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzOrganizerAction
import br.com.saqz.designsystem.SaqzStatusChip
import br.com.saqz.groups.resources.group_details_mural_notice_preview
import br.com.saqz.groups.resources.group_org_manage_title
import br.com.saqz.groups.resources.group_org_members
import br.com.saqz.groups.resources.group_org_notices
import br.com.saqz.groups.resources.group_org_whatsapp
import br.com.saqz.groups.resources.group_org_whatsapp_connected
import br.com.saqz.groups.resources.home_admin_shortcuts_create_game
import br.com.saqz.groups.resources.home_admin_shortcuts_invite
import br.com.saqz.groups.presentation.photo.avatarSlot
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import br.com.saqz.designsystem.SaqzAvatarStack
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzDivider
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzSectionHeader
import br.com.saqz.designsystem.saqzViewport
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.communication.GroupWhatsAppStatus
import br.com.saqz.groups.presentation.details.GroupDetailsIntent
import br.com.saqz.groups.presentation.details.GroupDetailsState
import br.com.saqz.groups.presentation.ui.LocalOpenSubscriptionPlans
import br.com.saqz.groups.presentation.ui.components.WaitingRow
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.group_details_group_cash
import br.com.saqz.groups.resources.group_details_home_court_title
import br.com.saqz.groups.resources.group_details_leave
import br.com.saqz.groups.resources.group_details_manage_schedule
import br.com.saqz.groups.resources.group_details_map_failure
import br.com.saqz.groups.resources.group_details_names_more
import br.com.saqz.groups.resources.group_details_names_two
import br.com.saqz.groups.resources.group_details_people_count
import br.com.saqz.groups.resources.group_details_people_count_one
import br.com.saqz.groups.resources.group_details_people_fallback
import br.com.saqz.groups.resources.group_details_people_title
import br.com.saqz.groups.resources.group_details_venue_map
import br.com.saqz.groups.resources.moderation_report_group
import br.com.saqz.groups.resources.reports_row_meta
import br.com.saqz.groups.resources.reports_row_meta_locked
import br.com.saqz.groups.resources.reports_title
import org.jetbrains.compose.resources.stringResource

private const val CrowdAvatarMax = 4

/**
 * A linha da casca do detalhe (mural, galera, gestão): um `WaitingRow` clicável com chevron. A
 * descrição para o leitor de tela é o título seguido da meta.
 */
@Composable
internal fun GroupShellRow(
    icon: ImageVector,
    title: String,
    meta: String?,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    metaMaxLines: Int = 1,
    leading: (@Composable () -> Unit)? = null,
) {
    WaitingRow(
        icon = icon,
        title = title,
        meta = meta,
        contentDescription = listOfNotNull(title, meta).joinToString(". "),
        onClick = onClick,
        tag = tag,
        modifier = modifier,
        metaMaxLines = metaMaxLines,
        leading = leading,
    ) {
        SaqzIcon(SaqzIcons.ChevronRight, tint = SaqzTheme.colors.textSecondary)
    }
}

/** Membro vê a "Galera" (uma linha que abre a lista); gestor vê "Gerenciar grupo". */
@Composable
internal fun GroupPeopleBlock(
    state: GroupDetailsState,
    onIntent: (GroupDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
    heroOffersInvite: Boolean = false,
) {
    if (state.isAdmin) {
        GroupManageSection(state = state, onIntent = onIntent, modifier = modifier, heroOffersInvite = heroOffersInvite)
    } else {
        GroupCrowdSection(state = state, onIntent = onIntent, modifier = modifier)
    }
}

/**
 * `ViewAllMembers` fica no card e o clicável é a linha, DESCENDENTE dele: é assim que o e2e
 * (`ProfileFlowsE2eTest`) acha o alvo. `WaitingRow` exige uma tag no próprio nó, então a linha
 * leva `People`.
 */
@Composable
private fun GroupCrowdSection(
    state: GroupDetailsState,
    onIntent: (GroupDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val people = state.memberPreview.filter { it.name.isNotBlank() }
    val avatars: (@Composable () -> Unit)? = if (people.isEmpty()) {
        null
    } else {
        {
            SaqzAvatarStack(
                names = people.map { it.name },
                photos = people.map { it.photo.avatarSlot(it.name, size = 30.dp) },
                max = CrowdAvatarMax,
            )
        }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.blockGap),
    ) {
        GroupPeopleCard(stringResource(Res.string.group_details_people_title), GroupDetailsTags.ViewAllMembers) {
            GroupShellRow(
                icon = SaqzIcons.Users,
                title = peopleCount(state.memberCount) ?: stringResource(Res.string.group_details_people_fallback),
                meta = crowdNames(names = people.map { it.name }, memberCount = state.memberCount),
                tag = GroupDetailsTags.People,
                onClick = { onIntent(GroupDetailsIntent.ViewAllMembers) },
                leading = avatars,
            )
        }
    }
}

/** Em duas colunas este título fica na altura da faixa azul e precisa do fundo claro do cartão. */
@Composable
private fun GroupPeopleCard(title: String, tag: String, content: @Composable ColumnScope.() -> Unit) {
    val wide = saqzViewport().columns
    val metrics = SaqzTheme.metrics
    Column(verticalArrangement = Arrangement.spacedBy(metrics.blockGap)) {
        if (!wide) SaqzSectionHeader(title)
        SaqzCard(modifier = Modifier.testTag(tag), padded = false) {
            if (wide) {
                SaqzSectionHeader(
                    title,
                    modifier = Modifier.padding(start = metrics.horizontalPadding, top = metrics.horizontalPadding),
                )
            }
            content()
        }
    }
}

/** "1 pessoa" / "26 pessoas"; `null` enquanto a contagem não chegou. */
@Composable
private fun peopleCount(memberCount: Int): String? = when (memberCount) {
    0 -> null
    1 -> stringResource(Res.string.group_details_people_count_one)
    else -> stringResource(Res.string.group_details_people_count, memberCount)
}

/** Um nome inteiro; dois ou mais, primeiros nomes — "Lucas e Bia", "Lucas, Bia e mais 24". */
@Composable
private fun crowdNames(names: List<String>, memberCount: Int): String? {
    val first = names.map { it.substringBefore(' ') }
    val others = memberCount - 2
    return when {
        first.isEmpty() -> null
        first.size == 1 -> names.single()
        first.size == 2 || others <= 0 -> stringResource(Res.string.group_details_names_two, first[0], first[1])
        else -> stringResource(Res.string.group_details_names_more, first[0], first[1], others)
    }
}

/**
 * "Gerenciar grupo": as portas do gestor numa lista compacta — membros, jogos e horários, caixa, mural de avisos,
 * WhatsApp conectado e relatórios — e, embaixo, "Marcar jogo" e "Convidar". Cada destino aparece uma vez só na tela: o
 * WhatsApp que ainda não está ativo mora no alerta do topo; "Marcar jogo" sai daqui quando a agenda já o oferece.
 *
 * A linha do caixa existe sempre que `cashbox != null`, mesmo sem resumo: o resumo vem de outra chamada e a falha dela
 * não pode esconder a porta. A tag `group-details-cashbox` só existe aqui.
 */
@Composable
private fun GroupManageSection(
    state: GroupDetailsState,
    onIntent: (GroupDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
    heroOffersInvite: Boolean = false,
) {
    val colors = SaqzTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().testTag(GroupDetailsTags.People),
        verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.blockGap),
    ) {
        GroupPeopleCard(stringResource(Res.string.group_org_manage_title), GroupDetailsTags.Manage) {
            GroupManageRow(
                icon = SaqzIcons.Users,
                title = stringResource(Res.string.group_org_members),
                meta = peopleCount(state.memberCount),
                tag = GroupDetailsTags.ManageMembers,
                onClick = { onIntent(GroupDetailsIntent.ManageMembers) },
            )
            SaqzDivider()
            GroupManageRow(
                icon = SaqzIcons.Calendar,
                title = stringResource(Res.string.group_details_manage_schedule),
                meta = state.scheduleSummary,
                tag = GroupDetailsTags.ManageSchedule,
                onClick = { onIntent(GroupDetailsIntent.ManageSchedule) },
            )
            state.cashbox?.let { cashbox ->
                SaqzDivider()
                GroupManageRow(
                    icon = SaqzIcons.Wallet,
                    title = stringResource(Res.string.group_details_group_cash),
                    meta = cashbox.summary,
                    tag = GroupDetailsTags.Cashbox,
                    onClick = { onIntent(GroupDetailsIntent.OpenCashbox) },
                    tint = colors.successForeground,
                    tintFill = colors.success,
                )
            }
            SaqzDivider()
            val notice = state.latestNotice
            GroupManageRow(
                icon = SaqzIcons.Megaphone,
                title = stringResource(Res.string.group_org_notices),
                meta = if (notice != null) {
                    stringResource(Res.string.group_details_mural_notice_preview, notice.author, notice.body, notice.timestamp)
                } else {
                    null
                },
                tag = GroupDetailsTags.ShortcutNotices,
                onClick = { onIntent(GroupDetailsIntent.OpenNotices) },
                metaMaxLines = NoticePreviewLines,
            )
            // Só o grupo já conectado vira linha; nos outros estados o alerta do topo é a porta (com a ação certa).
            if (state.whatsApp == GroupWhatsAppStatus.ACTIVE) {
                SaqzDivider()
                GroupManageRow(
                    icon = SaqzIcons.MessageSquare,
                    title = stringResource(Res.string.group_org_whatsapp),
                    meta = null,
                    tag = GroupDetailsTags.ManageWhatsApp,
                    onClick = { onIntent(GroupDetailsIntent.OpenWhatsApp) },
                    tint = colors.successForeground,
                    tintFill = colors.success,
                    pill = { SaqzStatusChip(stringResource(Res.string.group_org_whatsapp_connected), tone = SaqzChipTone.Success) },
                )
            }
            // Relatórios são do plano Ilimitado: o servidor diz se o grupo tem direito. Sem ele a linha
            // aparece com cadeado e leva a "Ver planos".
            state.reportsEnabled?.let { enabled ->
                val openPlans = LocalOpenSubscriptionPlans.current
                SaqzDivider()
                GroupManageRow(
                    icon = if (enabled) SaqzIcons.FileText else SaqzIcons.Lock,
                    title = stringResource(Res.string.reports_title),
                    meta = stringResource(
                        if (enabled) Res.string.reports_row_meta else Res.string.reports_row_meta_locked,
                    ),
                    tag = GroupDetailsTags.ManageReports,
                    onClick = { if (enabled) onIntent(GroupDetailsIntent.OpenReports) else openPlans() },
                )
            }
        }
        GroupManageActions(state = state, onIntent = onIntent, showInvite = !heroOffersInvite)
    }
}

/**
 * "Marcar jogo" e "Convidar" lado a lado. Sem jogo, o "Marcar jogo" é do cartão vazio, e o "Convidar" também quando o
 * cartão o oferece ([showInvite] falso); o "Marcar jogo" também sai quando a agenda já mostra a ação no cabeçalho.
 */
@Composable
private fun GroupManageActions(
    state: GroupDetailsState,
    onIntent: (GroupDetailsIntent) -> Unit,
    showInvite: Boolean,
) {
    val agendaOffersCreate = state.agenda.isNotEmpty() || state.hasPastGames
    val showCreate = state.nextGame != null && !agendaOffersCreate
    if (!showCreate && !showInvite) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.grid),
    ) {
        if (showCreate) {
            SaqzButton(
                label = stringResource(Res.string.home_admin_shortcuts_create_game),
                onClick = { onIntent(GroupDetailsIntent.CreateNextGame) },
                modifier = Modifier.weight(1f).testTag(GroupDetailsTags.CreateNextGame),
                variant = SaqzButtonVariant.Secondary,
                fullWidth = true,
                leadingContent = { tint -> SaqzIcon(SaqzIcons.Calendar, tint = tint, size = ActionIcon) },
            )
        }
        if (showInvite) {
            SaqzButton(
                label = stringResource(Res.string.home_admin_shortcuts_invite),
                onClick = { onIntent(GroupDetailsIntent.InviteByLink) },
                modifier = Modifier.weight(1f).testTag(GroupDetailsTags.ManageInviteLink),
                variant = SaqzButtonVariant.Secondary,
                fullWidth = true,
                leadingContent = { tint -> SaqzIcon(SaqzIcons.UserPlus, tint = tint, size = ActionIcon) },
            )
        }
    }
}

/**
 * Linha compacta de "Gerenciar grupo": ícone num círculo suave, título (e a meta, quando há), o selo opcional e o
 * chevron. A linha inteira é o alvo de toque; a descrição para o leitor de tela é o título seguido da meta.
 */
@Composable
private fun GroupManageRow(
    icon: ImageVector,
    title: String,
    meta: String?,
    tag: String,
    onClick: () -> Unit,
    metaMaxLines: Int = 1,
    tint: Color = SaqzTheme.colors.primary,
    tintFill: Color = SaqzTheme.colors.primary,
    pill: (@Composable () -> Unit)? = null,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val description = listOfNotNull(title, meta).joinToString(". ")
    SaqzOrganizerAction(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ManageRowMinHeight)
            .semantics { contentDescription = description }
            .testTag(tag),
    ) {
        Box(
            modifier = Modifier
                .padding(start = metrics.horizontalPadding)
                .size(ManageIconBadge)
                .background(tintFill.copy(alpha = ManageIconAlpha), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            SaqzIcon(icon, tint = tint, size = ManageIcon)
        }
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = metrics.blockGap, vertical = metrics.grid),
            verticalArrangement = Arrangement.spacedBy(metrics.subGrid / 2),
        ) {
            Text(
                text = title,
                style = SaqzTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            if (meta != null) {
                Text(
                    text = meta,
                    style = SaqzTheme.typography.support,
                    color = colors.textSecondary,
                    maxLines = metaMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        pill?.invoke()
        SaqzIcon(
            SaqzIcons.ChevronRight,
            tint = colors.textSecondary,
            modifier = Modifier.padding(start = metrics.subGrid, end = metrics.horizontalPadding),
        )
    }
}

private val ManageRowMinHeight = 64.dp
private val ManageIconBadge = 40.dp
private val ManageIcon = 20.dp
private val ActionIcon = 18.dp
private const val ManageIconAlpha = 0.12f
private const val NoticePreviewLines = 2

/**
 * "Onde a gente joga": a quadra padrão, só quando NÃO há jogo marcado — com jogo, o endereço e
 * o mapa são do hero. A falha do mapa aparece logo abaixo do card.
 */
@Composable
internal fun GroupHomeCourtBlock(
    state: GroupDetailsState,
    onIntent: (GroupDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val venue = state.venue
    if (state.nextGame != null || venue == null) return
    val colors = SaqzTheme.colors
    val mapLabel = stringResource(Res.string.group_details_venue_map)
    val address = venue.address.takeIf { it.isNotBlank() }
    Column(
        modifier = modifier.fillMaxWidth().testTag(GroupDetailsTags.HomeCourt),
        verticalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.blockGap),
    ) {
        SaqzSectionHeader(title = stringResource(Res.string.group_details_home_court_title))
        SaqzCard(padded = false) {
            // "Ver no mapa" só existe com endereço: o endereço da quadra é opcional (DEB-050).
            WaitingRow(
                icon = SaqzIcons.Pin,
                title = venue.name,
                meta = address,
                contentDescription = if (address != null) {
                    listOfNotNull(mapLabel, venue.name, address).joinToString(". ")
                } else {
                    venue.name
                },
                onClick = if (address != null) ({ onIntent(GroupDetailsIntent.OpenVenueMap) }) else null,
                tag = GroupDetailsTags.HomeCourtMap,
            ) {
                if (address != null) {
                    Text(
                        text = mapLabel,
                        style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.primary,
                    )
                }
            }
        }
        if (state.mapFailed) {
            Text(
                text = stringResource(Res.string.group_details_map_failure),
                style = SaqzTheme.typography.support,
                color = colors.textPrimary,
            )
        }
    }
}

/**
 * Sair e denunciar são discretos de propósito: texto centralizado, sem card. Dono não sai do
 * grupo nem denuncia o próprio grupo.
 */
@Composable
internal fun GroupLeaveBlock(
    state: GroupDetailsState,
    onIntent: (GroupDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.isOwner) return
    val report: @Composable () -> Unit = {
        GroupFooterLink(
            label = stringResource(Res.string.moderation_report_group),
            tag = GroupDetailsTags.ReportGroup,
            onClick = { onIntent(GroupDetailsIntent.ReportGroup) },
        )
    }
    val leave: @Composable () -> Unit = {
        GroupFooterLink(
            label = stringResource(Res.string.group_details_leave),
            tag = GroupDetailsTags.Leave,
            onClick = { onIntent(GroupDetailsIntent.Leave) },
        )
    }
    // Fonte grande: os dois links lado a lado não cabem e "Sair do grupo" quebrava/cortava.
    // Um embaixo do outro, cada um com a largura inteira para quebrar por palavra.
    if (LocalDensity.current.fontScale >= 1.3f) {
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            report()
            leave()
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.grid, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            report()
            leave()
        }
    }
}

@Composable
private fun GroupFooterLink(label: String, tag: String, onClick: () -> Unit) {
    val metrics = SaqzTheme.metrics
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .testTag(tag)
            .heightIn(min = metrics.minimumTouchTarget)
            .padding(horizontal = metrics.horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = SaqzTheme.typography.label,
            color = SaqzTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview
@Composable
private fun GroupShellMemberPreview() = SaqzTheme {
    GroupDetailsScreen(state = GroupShellPreviewData.memberNoGame, onBack = {}, onIntent = {})
}

@Preview
@Composable
private fun GroupShellManagerPreview() = SaqzTheme {
    GroupDetailsScreen(state = GroupShellPreviewData.manager, onBack = {}, onIntent = {})
}
