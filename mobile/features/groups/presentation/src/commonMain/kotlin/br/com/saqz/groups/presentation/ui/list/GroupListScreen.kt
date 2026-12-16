package br.com.saqz.groups.presentation.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.SaqzBottomNav
import br.com.saqz.designsystem.SaqzHeaderAction
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzNavItem
import br.com.saqz.designsystem.SaqzOrganizerHeader
import br.com.saqz.designsystem.SaqzOrganizerTheme
import br.com.saqz.designsystem.SaqzPullToRefresh
import br.com.saqz.designsystem.SaqzTextLink
import br.com.saqz.designsystem.saqzViewport
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.group.GroupRole
import br.com.saqz.groups.presentation.list.GroupCardAttendance
import br.com.saqz.groups.presentation.list.GroupCardGameUi
import br.com.saqz.groups.presentation.list.GroupCardUi
import br.com.saqz.groups.presentation.list.GroupListIntent
import br.com.saqz.groups.presentation.list.GroupListState
import br.com.saqz.groups.presentation.ui.RefreshFailedToast
import br.com.saqz.groups.presentation.ui.invite.InviteLinkSheet
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.groups_empty_join
import br.com.saqz.groups.resources.groups_org_new_group
import br.com.saqz.groups.resources.groups_summary_awaiting
import br.com.saqz.groups.resources.groups_summary_count
import br.com.saqz.groups.resources.groups_summary_count_one
import br.com.saqz.groups.resources.groups_title
import org.jetbrains.compose.resources.stringResource

internal object GroupListTags {
    const val Create = "group-list-create"
    const val Summary = "group-list-summary"
    const val Empty = "group-list-empty"
    const val EmptyCreate = "group-list-empty-create"
    const val Failure = "group-list-failure"
    const val EmptyInvite = "group-list-empty-invite"
    const val Invite = "group-list-invite"
    const val InviteSheetField = "group-list-invite-sheet-field"
    const val InviteSheetSubmit = "group-list-invite-sheet-submit"
    const val Badge = "group-list-badge"
    const val Spots = "group-list-spots"
    const val SpotsTrack = "group-list-spots-track"
    const val ConfirmSheet = "group-list-confirm-sheet"
    const val ConfirmYes = "group-list-confirm-yes"
    const val ConfirmNo = "group-list-confirm-no"
    const val ConfirmError = "group-list-confirm-error"

    fun group(id: String) = "group-list-group-$id"
    fun confirm(id: String) = "group-list-confirm-$id"
    fun status(id: String) = "group-list-status-$id"
    fun admin(id: String) = "group-list-admin-$id"
    fun schedule(id: String) = "group-list-schedule-$id"
    fun teamDraw(id: String) = "group-list-team-draw-$id"
}

// O rodapé de 20 do export não tem token: a lista respira embaixo da barra do shell.
private val ListBottomPadding = 20.dp

/**
 * 2n · lista de grupos e 2o · primeiro acesso, no tema do organizador: a barra azul com "Grupos" e "Novo grupo" e os
 * cartões começando onde a barra termina. A tela não desenha: empilha as seções.
 *
 * O `SaqzBottomNav` é do shell — entra no ticket de ligação, não aqui.
 */
@Composable
fun GroupListScreen(
    state: GroupListState,
    onIntent: (GroupListIntent) -> Unit,
    modifier: Modifier = Modifier,
    isPlanOwner: Boolean = false,
) = SaqzOrganizerTheme {
    val metrics = SaqzTheme.metrics
    val onCreate: () -> Unit = { onIntent(GroupListIntent.CreateGroup) }
    // Box por causa da folha "Tenho um convite": ela é um overlay na mesma janela e precisa
    // cobrir a lista inteira, não entrar na coluna como mais uma seção.
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SaqzTheme.colors.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GroupListHeader(
                groupCount = state.groups.size,
                awaitingConfirmation = state.awaitingConfirmation,
                // 2o não tem o "Novo grupo": a única saída são os botões do centro.
                onCreate = onCreate.takeUnless { state.isEmpty || state.isLoading || state.loadFailed },
            )
            when {
                state.isLoading -> GroupListSkeleton()
                state.loadFailed -> GroupListFailure(
                    error = state.error,
                    onRetry = { onIntent(GroupListIntent.Retry) },
                )
                state.isEmpty -> GroupListEmpty(
                    onCreate = onCreate,
                    onInvite = { onIntent(GroupListIntent.OpenInviteSheet) },
                    isPlanOwner = isPlanOwner,
                )

                else -> SaqzPullToRefresh(
                    refreshing = state.isRefreshing,
                    onRefresh = { onIntent(GroupListIntent.PullRefresh) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val wide = saqzViewport().columns
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (wide) 2 else 1),
                        horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
                        modifier = Modifier.fillMaxSize(),
                        // Sem respiro em cima: o primeiro cartão começa onde a barra azul termina.
                        contentPadding = PaddingValues(
                            start = metrics.horizontalPadding,
                            end = metrics.horizontalPadding,
                            bottom = ListBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
                    ) {
                        items(state.groups, key = { it.id }) { group ->
                            GroupListCard(
                                group = group,
                                onOpen = { onIntent(GroupListIntent.OpenGroup(group.id)) },
                                onOpenTeamDraw = { gameId -> onIntent(GroupListIntent.OpenTeamDraw(group.id, gameId)) },
                                onRate = { onIntent(GroupListIntent.RateMembers(group.id)) },
                                onConfirm = { onIntent(GroupListIntent.OpenConfirm(group.id)) },
                                onCreateGame = { onIntent(GroupListIntent.CreateGame(group.id)) },
                            )
                        }
                        item(key = GroupListTags.Invite, span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                SaqzTextLink(
                                    label = stringResource(Res.string.groups_empty_join),
                                    onClick = { onIntent(GroupListIntent.OpenInviteSheet) },
                                    style = SaqzTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
                                    touchTarget = true,
                                    modifier = Modifier.testTag(GroupListTags.Invite),
                                )
                            }
                        }
                    }
                }
            }
        }
        RefreshFailedToast(
            visible = state.refreshFailed,
            onDismiss = { onIntent(GroupListIntent.DismissRefreshFailed) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        InviteLinkSheet(
            open = state.inviteSheetOpen,
            link = state.inviteLink,
            invalid = state.inviteLinkInvalid,
            onLinkChange = { onIntent(GroupListIntent.InviteLinkChanged(it)) },
            onClose = { onIntent(GroupListIntent.CloseInviteSheet) },
            onSubmit = { onIntent(GroupListIntent.SubmitInviteLink) },
            fieldTag = GroupListTags.InviteSheetField,
            submitTag = GroupListTags.InviteSheetSubmit,
        )
        GroupConfirmSheet(
            group = state.confirmGroup,
            responding = state.responding,
            errorText = groupResponseErrorText(
                failed = state.responseFailed,
                planPaused = state.responsePlanPaused,
                offline = state.responseOffline,
            ),
            onRespond = { onIntent(GroupListIntent.Respond(it)) },
            onClose = { onIntent(GroupListIntent.CloseConfirm) },
        )
    }
}

/**
 * A barra azul de 2n: "Grupos", o resumo ("3 grupos · 1 esperando sua resposta", contrato do e2e da lista) e o
 * "Novo grupo". [onCreate] nulo esconde a ação, que é como 2o se desenha.
 */
@Composable
internal fun GroupListHeader(
    groupCount: Int,
    awaitingConfirmation: Int,
    onCreate: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val summary = if (groupCount > 0) {
        val count = stringResource(
            if (groupCount == 1) Res.string.groups_summary_count_one else Res.string.groups_summary_count,
            groupCount,
        )
        if (awaitingConfirmation > 0) stringResource(Res.string.groups_summary_awaiting, count, awaitingConfirmation) else count
    } else {
        null
    }
    SaqzOrganizerHeader(
        title = stringResource(Res.string.groups_title),
        subtitle = summary,
        modifier = if (summary != null) modifier.testTag(GroupListTags.Summary) else modifier,
        action = {
            if (onCreate != null) {
                SaqzHeaderAction(
                    icon = SaqzIcons.Plus,
                    contentDescription = stringResource(Res.string.groups_org_new_group),
                    label = stringResource(Res.string.groups_org_new_group),
                    onClick = onCreate,
                    modifier = Modifier.testTag(GroupListTags.Create),
                )
            }
        },
    )
}

// Dado de cena das previews e das capturas Roborazzi: a linha H do canvas da lista de grupos (gerar.py, board_h_list
// e board_h_states). O CERET tem 18 vagas (traço por vaga); o "Vôlei do clube" tem 40, acima das 24 em que a barra
// vira contínua. O jogo aceita até 100 vagas (`GameCapacityLimits.Max`).
internal object GroupListSamples {
    private val ceretGame = GroupCardGameUi(
        gameId = "ceret-qui",
        weekday = "QUI",
        day = "29",
        time = "19h30",
        month = "OUT",
        dayLabel = "Hoje",
        live = false,
        confirmedCount = 14,
        capacity = 18,
        attendance = GroupCardAttendance.Pending,
        startsAtEpochSeconds = 1,
    )

    val ceret = GroupCardUi(
        id = "ceret",
        name = "Vôlei do CERET",
        role = GroupRole.OWNER,
        memberCount = 20,
        photoUrl = "https://saqz.example/ceret.png",
        place = "CERET — Quadra 2",
        nextGame = ceretGame,
    )

    val filled = GroupListState(
        isLoading = false,
        groups = listOf(
            ceret,
            GroupCardUi(
                id = "ibira",
                name = "Areia do Ibira",
                role = GroupRole.ATHLETE,
                place = "Parque Ibirapuera — Quadra 3",
                nextGame = ceretGame.copy(
                    gameId = "ibira-sab", weekday = "SÁB", dayLabel = "Sábado", month = "OUT",
                    day = "31", time = "09h00",
                    confirmedCount = 6, capacity = 8, attendance = GroupCardAttendance.Going, startsAtEpochSeconds = 2,
                ),
            ),
            GroupCardUi(id = "vila", name = "Futevôlei da Vila", role = GroupRole.ADMIN, place = "Vila Mariana", memberCount = 14),
        ),
    )

    /** Em andamento sem outro jogo (AGORA, lotado), acima da lotação, na espera e não vai. */
    val states = GroupListState(
        isLoading = false,
        groups = listOf(
            ceret.copy(
                nextGame = ceretGame.copy(
                    weekday = "QUA", dayLabel = "Quarta", month = "OUT", day = "28", live = true, confirmedCount = 18,
                    attendance = GroupCardAttendance.Going,
                ),
            ),
            GroupCardUi(
                id = "firma",
                name = "Vôlei da firma",
                role = GroupRole.ATHLETE,
                photoUrl = "https://saqz.example/firma.png",
                place = "Sesc Pinheiros — Quadra 1",
                nextGame = ceretGame.copy(
                    gameId = "firma-sex", weekday = "SEX", dayLabel = "Sexta", month = "OUT",
                    day = "30", time = "18h00", confirmedCount = 13, capacity = 12,
                    overCapacityLabel = "13 confirmados para 12 vagas", attendance = GroupCardAttendance.Going,
                ),
            ),
            GroupCardUi(
                id = "ibira",
                name = "Areia do Ibira",
                role = GroupRole.ATHLETE,
                place = "Parque Ibirapuera — Quadra 3",
                nextGame = ceretGame.copy(
                    gameId = "ibira-sab", weekday = "SÁB", dayLabel = "Sábado", month = "OUT",
                    day = "31", time = "09h00", confirmedCount = 8, capacity = 8,
                    attendance = GroupCardAttendance.Waitlisted,
                ),
            ),
            GroupCardUi(
                id = "clube",
                name = "Vôlei do clube",
                role = GroupRole.ATHLETE,
                place = "Clube Pinheiros — Ginásio 1",
                nextGame = ceretGame.copy(
                    gameId = "clube-dom", weekday = "DOM", dayLabel = "Domingo", month = "NOV",
                    day = "01", time = "10h00", confirmedCount = 30, capacity = 40,
                    attendance = GroupCardAttendance.Going,
                ),
            ),
            GroupCardUi(
                id = "terca",
                name = "Vôlei de terça",
                role = GroupRole.ATHLETE,
                place = "Clube Atlético Mooca — Ginásio",
                nextGame = ceretGame.copy(
                    gameId = "terca-ter", weekday = "TER", dayLabel = "Terça", month = "NOV",
                    day = "03", time = "20h00", confirmedCount = 3, capacity = 12,
                    attendance = GroupCardAttendance.Out,
                ),
            ),
        ),
    )

    /** A folha do "Confirmar" aberta sobre a lista. */
    val confirming = filled.copy(confirmGroupId = "ceret")

    val empty = GroupListState(isLoading = false)

    val loading = GroupListState()

    val failed = GroupListState(isLoading = false, loadFailed = true)

    // A barra do membro comum (VUL-200): Jogos saiu do app e a Caixa só aparece para quem
    // administra grupo. Uma amostra serve as quatro cenas da 2n, e o caso base é este — a
    // cena da lista cheia tem um grupo com selo Admin, então aquela pessoa veria a quarta
    // aba; a barra aqui é cenário da célula do export, não retrato do papel. Quem manda é
    // o `shellNavItems` do `SaqzAppShell`; aqui é amostra, porque a feature não enxerga o
    // shell.
    val navItems = listOf(
        SaqzNavItem(id = "inicio", label = "Início", icon = SaqzIcons.Home),
        SaqzNavItem(id = "grupos", label = "Grupos", icon = SaqzIcons.Users),
        SaqzNavItem(id = "perfil", label = "Perfil", icon = SaqzIcons.User),
    )
}

// A barra entra só na cena, para o print bater com a célula do export.
@Composable
internal fun GroupListShell(state: GroupListState, isPlanOwner: Boolean = false) = SaqzTheme {
    Column(modifier = Modifier.fillMaxSize()) {
        GroupListScreen(state = state, onIntent = {}, modifier = Modifier.weight(1f), isPlanOwner = isPlanOwner)
        SaqzBottomNav(items = GroupListSamples.navItems, activeId = "grupos", onSelect = {})
    }
}

@Preview(name = "2n — lista cheia", widthDp = 390, heightDp = 844)
@Composable
private fun GroupListFilledPreview() = GroupListShell(GroupListSamples.filled)

@Preview(name = "2n — estados", widthDp = 390, heightDp = 844)
@Composable
private fun GroupListStatesPreview() = GroupListShell(GroupListSamples.states)

@Preview(name = "2n — folha do Confirmar", widthDp = 390, heightDp = 844)
@Composable
private fun GroupListConfirmingPreview() = GroupListShell(GroupListSamples.confirming)

@Preview(name = "2o — primeiro acesso do dono", widthDp = 390, heightDp = 844)
@Composable
private fun GroupListOwnerEmptyPreview() = GroupListShell(GroupListSamples.empty, isPlanOwner = true)

@Preview(name = "2o — primeiro acesso", widthDp = 390, heightDp = 844)
@Composable
private fun GroupListEmptyPreview() = GroupListShell(GroupListSamples.empty)

@Preview(name = "2n — carregando", widthDp = 390, heightDp = 844)
@Composable
private fun GroupListLoadingPreview() = GroupListShell(GroupListSamples.loading)

@Preview(name = "2n — falha de carga", widthDp = 390, heightDp = 844)
@Composable
private fun GroupListFailurePreview() = GroupListShell(GroupListSamples.failed)
