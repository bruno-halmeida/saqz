package br.com.saqz.groups.presentation.ui.details

import br.com.saqz.designsystem.SaqzColumns
import br.com.saqz.designsystem.saqzViewport
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import br.com.saqz.designsystem.SaqzOrganizerTheme
import br.com.saqz.designsystem.SaqzPullToRefresh
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.presentation.details.GroupDetailsIntent
import br.com.saqz.groups.presentation.details.GroupDetailsState
import br.com.saqz.groups.presentation.ui.teams.TeamRatingsNotice
import br.com.saqz.groups.presentation.ui.GroupLoadFailure
import br.com.saqz.groups.presentation.ui.finance.PixKeyNotice

/**
 * A tela só empilha, e cada bloco mora no próprio arquivo, com um único dono:
 * barra azul · jogo · alerta do WhatsApp · cobrança em aberto · esperando você · gerenciar grupo · agenda · quadra ·
 * mural · pessoas · cobranças em dia · sair. Bloco sem conteúdo não emite nada — é o que mantém o `spacedBy`
 * sem buracos. O contêiner é `Column` + `verticalScroll` de propósito: o e2e rola até os
 * nós com `performScrollTo`, que exige todos compostos (com `LazyColumn` ele quebra).
 *
 * No tema do organizador o primeiro cartão começa onde a barra azul termina: o conteúdo não tem respiro em cima.
 */
@Composable
internal fun GroupDetailsScreen(
    state: GroupDetailsState,
    onBack: () -> Unit,
    onIntent: (GroupDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
    photoFailed: Boolean = false,
    onlyOwnedGroup: Boolean = false,
) = SaqzOrganizerTheme {
    val metrics = SaqzTheme.metrics
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SaqzTheme.colors.background)
            .testTag(GroupDetailsTags.Screen),
    ) {
        GroupTopBar(state = state, onBack = onBack, onIntent = onIntent)
        when {
            state.isLoading -> GroupDetailsLoading()
            state.loadFailed -> GroupLoadFailure(error = state.error, onRetry = { onIntent(GroupDetailsIntent.Retry) })
            else -> SaqzPullToRefresh(
                refreshing = state.isRefreshing,
                onRefresh = { onIntent(GroupDetailsIntent.PullRefresh) },
                modifier = Modifier.fillMaxSize(),
            ) {
                val wide = saqzViewport().columns
                // O cartão vazio do gestor já tem "Convidar pessoas" (menos no "Grupo criado!", que só marca o jogo).
                val heroOffersInvite = state.isAdmin && state.nextGame == null &&
                    !(onlyOwnedGroup && state.needsFirstGame)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = metrics.horizontalPadding, end = metrics.horizontalPadding, bottom = metrics.sectionGap)
                        .testTag(GroupDetailsTags.Content),
                    verticalArrangement = Arrangement.spacedBy(metrics.sectionGap),
                ) {
                    SaqzColumns(primary = {
                        GroupHeroBlock(state = state, onIntent = onIntent, onlyOwnedGroup = onlyOwnedGroup)
                        GroupTopContent(photoFailed = photoFailed)
                        if (state.isAdmin) {
                            GroupWhatsAppAlert(status = state.whatsApp, onOpen = { onIntent(GroupDetailsIntent.OpenWhatsApp) })
                        }
                        // DEB-146: só gestor; o servidor manda o "não definido" e a VM já filtrou o atleta.
                        state.gameFeeUndefined?.takeIf { state.isAdmin }?.let { notice ->
                            GroupGameFeeCard(notice = notice, onDefine = { onIntent(GroupDetailsIntent.DefineGameFee) })
                        }
                        if (state.isAdmin && state.pixKeyNotice) {
                            PixKeyNotice(
                                onOpenSetup = { onIntent(GroupDetailsIntent.OpenPixSetup) },
                                modifier = Modifier.testTag(GroupDetailsTags.PixKeyNotice),
                            )
                        }
                        GroupOwnDebtBlock(state = state, onIntent = onIntent)
                        GroupWaitingBlock(state = state, onIntent = onIntent)
                        if (state.isAdmin) {
                            TeamRatingsNotice(
                                count = state.unratedTeamMemberCount ?: 0,
                                onRate = { onIntent(GroupDetailsIntent.RateMembers) },
                            )
                        }
                        // No celular, "Gerenciar grupo" vem logo abaixo do jogo e do que espera o gestor.
                        if (!wide && state.isAdmin) {
                            GroupPeopleBlock(state = state, onIntent = onIntent, heroOffersInvite = heroOffersInvite)
                        }
                        GroupAgendaBlock(state = state, onIntent = onIntent)
                    }, secondary = {
                        if (wide) GroupPeopleBlock(state = state, onIntent = onIntent, heroOffersInvite = heroOffersInvite)
                        GroupHomeCourtBlock(state = state, onIntent = onIntent)
                        GroupMuralBlock(state = state, onIntent = onIntent)
                        if (!wide && !state.isAdmin) GroupPeopleBlock(state = state, onIntent = onIntent)
                        GroupOwnChargesSettledBlock(state = state)
                        GroupPixBlock(state = state, onIntent = onIntent)
                        GroupLeaveBlock(state = state, onIntent = onIntent)
                    })
                }
                GroupToastBlock(
                    state = state,
                    onIntent = onIntent,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
    GroupLeaveSheet(state = state, onIntent = onIntent)
}

@Preview
@Composable
private fun GroupDetailsAdminPreview() = SaqzTheme {
    GroupDetailsScreen(state = GroupDetailsPreviewData.admin, onBack = {}, onIntent = {})
}

@Preview
@Composable
private fun GroupDetailsMemberPreview() = SaqzTheme {
    GroupDetailsScreen(state = GroupDetailsPreviewData.member, onBack = {}, onIntent = {})
}

@Preview
@Composable
private fun GroupDetailsLoadingPreview() = SaqzTheme {
    GroupDetailsScreen(state = GroupDetailsState(), onBack = {}, onIntent = {})
}
