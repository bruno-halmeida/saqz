package br.com.saqz.groups.presentation.ui.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonSize
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzOrganizerAction
import br.com.saqz.designsystem.SaqzSelectPill
import br.com.saqz.designsystem.SaqzSelectPillTone
import br.com.saqz.designsystem.SaqzStatusChip
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.athlete.AthleteMembershipType
import br.com.saqz.groups.domain.attendance.AttendanceIntent
import br.com.saqz.groups.presentation.details.AttendanceSummaryUi
import br.com.saqz.groups.presentation.details.GroupDetailsIntent
import br.com.saqz.groups.presentation.details.GroupDetailsResponseStatus
import br.com.saqz.groups.presentation.details.GroupDetailsState
import br.com.saqz.groups.presentation.details.NextGameUi
import br.com.saqz.groups.presentation.home.HomeWaitlistKind
import br.com.saqz.groups.presentation.ui.components.lateNoticeText
import br.com.saqz.groups.presentation.ui.home.HomeWaitlistTags
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.game_response_closed_by_deadline
import br.com.saqz.groups.resources.game_response_day_member_fee
import br.com.saqz.groups.resources.game_response_deadline_closed
import br.com.saqz.groups.resources.game_response_no
import br.com.saqz.groups.resources.game_response_request_failed
import br.com.saqz.groups.resources.game_response_retry_roster
import br.com.saqz.groups.resources.game_response_roster_stale
import br.com.saqz.groups.resources.game_response_yes
import br.com.saqz.groups.resources.group_details_map_failure
import br.com.saqz.groups.resources.group_org_change_answer
import br.com.saqz.groups.resources.group_org_score_going
import br.com.saqz.groups.resources.group_org_score_out
import br.com.saqz.groups.resources.group_org_score_pending
import br.com.saqz.groups.resources.group_org_score_waiting
import br.com.saqz.groups.resources.groups_org_answer_out
import br.com.saqz.groups.resources.home_admin_cd_scoreboard_open
import br.com.saqz.groups.resources.home_attendance_cancel
import br.com.saqz.groups.resources.home_response_offline
import br.com.saqz.groups.resources.home_spots_left
import br.com.saqz.groups.resources.home_upcoming_status_going
import br.com.saqz.groups.resources.home_waitlist_avulso_box_body
import br.com.saqz.groups.resources.home_waitlist_avulso_box_title
import br.com.saqz.groups.resources.home_waitlist_avulso_chip
import br.com.saqz.groups.resources.home_waitlist_avulso_leave
import br.com.saqz.groups.resources.home_waitlist_joined_box_title
import br.com.saqz.groups.resources.home_waitlist_late_box_body
import br.com.saqz.groups.resources.home_waitlist_manual_box_body
import br.com.saqz.groups.resources.home_waitlist_open_spots_box_title
import br.com.saqz.groups.resources.home_waitlist_reserva_box_body
import br.com.saqz.groups.resources.home_waitlist_reserva_box_title
import br.com.saqz.groups.resources.home_waitlist_reserva_chip
import br.com.saqz.groups.resources.home_waitlist_reserva_chip_no_position
import br.com.saqz.groups.resources.home_waitlist_reserva_leave
import br.com.saqz.groups.resources.subscription_paused_athlete
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * As peças de resposta do cartão do próximo jogo (`SaqzMatchCard`) no rodapé claro do organizador: texto escuro, sem
 * repetir o que o cartão já diz (data, local, "N de M confirmados" e "Ver lista" são do cartão). Substituem, só no
 * detalhe do grupo, o seletor branco sobre o azul de `HeroAttendanceControls`, com o mesmo comportamento e as mesmas
 * tags (`GroupGameResponseTags`, `HomeWaitlistTags` e o placar em `GroupDetailsTags`), que são contrato dos testes e do e2e.
 */
private val CheckSize = 18.dp
private val InlineIcon = 16.dp

/** Escassez que muda comportamento: abaixo disso aparece "Restam N vagas" (mesmo corte da Início). */
private const val SpotsLeftMax = 3

/** O "Vou"/"Não vou" ainda vale: jogo por começar, respostas abertas e o roster não está recarregando. */
internal fun GroupDetailsState.answerEnabled(game: NextGameUi): Boolean = game.canRespond && !rosterRefreshing

/**
 * A resposta registrada, à direita de "Próximo jogo": "Você vai ⌄" / "Não vou ⌄" abrem a troca no rodapé; na espera é
 * o chip da fila. Sem resposta não há nada aqui — os botões grandes estão no rodapé.
 */
@Composable
internal fun GroupMatchStatus(
    state: GroupDetailsState,
    game: NextGameUi,
    onToggleEditing: () -> Unit,
) {
    val response = state.memberResponse ?: return
    when (response.status) {
        GroupDetailsResponseStatus.Waitlisted -> {
            val kind = state.waitlist?.kind ?: HomeWaitlistKind.Reserva
            val text = when (kind) {
                HomeWaitlistKind.AvulsoList -> stringResource(Res.string.home_waitlist_avulso_chip)
                else -> response.waitlistPosition?.let {
                    stringResource(Res.string.home_waitlist_reserva_chip, it.toInt())
                } ?: stringResource(Res.string.home_waitlist_reserva_chip_no_position)
            }
            SaqzStatusChip(
                text = text,
                tone = SaqzChipTone.Warning,
                dot = true,
                modifier = Modifier.testTag(
                    if (kind == HomeWaitlistKind.AvulsoList) HomeWaitlistTags.AvulsoChip else HomeWaitlistTags.ReservaChip,
                ),
            )
        }
        GroupDetailsResponseStatus.Confirmed, GroupDetailsResponseStatus.Declined -> {
            val going = response.status == GroupDetailsResponseStatus.Confirmed
            val label = stringResource(if (going) Res.string.home_upcoming_status_going else Res.string.groups_org_answer_out)
            SaqzSelectPill(
                label = label,
                onClick = onToggleEditing,
                tone = if (going) SaqzSelectPillTone.Success else SaqzSelectPillTone.Neutral,
                clickDescription = stringResource(Res.string.group_org_change_answer, label),
                enabled = state.answerEnabled(game) && !state.responding,
                modifier = Modifier.testTag(GroupGameResponseTags.Change),
            )
        }
    }
}

/**
 * O rodapé do cartão: a linha do prazo, a espera, os botões de resposta (sem resposta ou trocando), os avisos (depois do
 * prazo, falha, taxa do avulso, lista desatualizada, mapa) e, para quem administra, o placar ou a meia quadra.
 */
@Composable
internal fun ColumnScope.GroupMatchFooter(
    state: GroupDetailsState,
    game: NextGameUi,
    editing: Boolean,
    onStopEditing: () -> Unit,
    onIntent: (GroupDetailsIntent) -> Unit,
) {
    val status = state.memberResponse?.status
    val answerEnabled = state.answerEnabled(game)
    GroupMatchDeadline(game)
    when {
        status == GroupDetailsResponseStatus.Waitlisted -> GroupMatchWaitlist(
            state = state,
            game = game,
            enabled = answerEnabled,
            onLeave = { onIntent(GroupDetailsIntent.Respond(AttendanceIntent.Decline)) },
        )
        status == null || editing -> GroupMatchAnswer(
            status = status,
            enabled = answerEnabled,
            responding = state.responding,
            onRespond = { onIntent(GroupDetailsIntent.Respond(it)) },
            onCancel = onStopEditing.takeIf { status != null },
        )
    }
    // Depois do prazo o "Vou" continua valendo, mas entra pela lista de espera.
    if (!game.confirmationOpen && answerEnabled &&
        (status == null || status == GroupDetailsResponseStatus.Declined)
    ) {
        GroupMatchNote(text = lateNoticeText(game.promotionMode), tag = LateNoticeTag)
    }
    if (state.responseFailed || state.responsePlanPaused) {
        GroupMatchAlert(
            text = when {
                state.responseOffline -> stringResource(Res.string.home_response_offline)
                state.responsePlanPaused -> stringResource(Res.string.subscription_paused_athlete)
                else -> stringResource(Res.string.game_response_request_failed)
            },
            tag = GroupGameResponseTags.Error,
        )
    }
    if (state.membershipType == AthleteMembershipType.AVULSO && game.hasGameFee && game.canRespond) {
        GroupMatchNote(
            text = stringResource(Res.string.game_response_day_member_fee),
            tag = GroupDetailsTags.HeroFeeNote,
            icon = SaqzIcons.CreditCard,
        )
    }
    if (state.rosterStale) {
        GroupMatchAlert(
            text = stringResource(Res.string.game_response_roster_stale),
            tag = GroupDetailsTags.HeroRosterStale,
        ) {
            SaqzButton(
                label = stringResource(Res.string.game_response_retry_roster),
                onClick = { onIntent(GroupDetailsIntent.RetryRoster) },
                modifier = Modifier.testTag(GroupDetailsTags.HeroRosterRetry),
                variant = SaqzButtonVariant.Ghost,
                size = SaqzButtonSize.Sm,
                enabled = !state.rosterRefreshing && !state.responding,
                loading = state.rosterRefreshing,
            )
        }
    }
    if (state.mapFailed) {
        GroupMatchAlert(text = stringResource(Res.string.group_details_map_failure), tag = GroupDetailsTags.HeroMapFailure)
    }
    val attendance = state.attendance
    val court = attendance?.court
    when {
        state.isAdmin && attendance != null && court != null ->
            GroupPositionsPanel(attendance, court, onClick = { onIntent(GroupDetailsIntent.ViewGame) })
        state.isAdmin && attendance != null ->
            GroupMatchScore(attendance, onClick = { onIntent(GroupDetailsIntent.ViewGame) })
        // Quem ainda não respondeu vê a escassez; a contagem em si já está no cartão.
        state.waitlist == null && status == null && game.confirmationOpen && game.responseOpen &&
            game.availableSpots in 1..SpotsLeftMax -> GroupMatchNote(
            text = pluralStringResource(Res.plurals.home_spots_left, game.availableSpots, game.availableSpots),
            emphasis = true,
        )
    }
}

/** A frase do prazo: aberta ("Prioridade dos mensalistas até…"), recusada pelo servidor ou fechada pelo início. */
@Composable
private fun GroupMatchDeadline(game: NextGameUi) {
    val text = when {
        game.closedByDeadline -> stringResource(Res.string.game_response_closed_by_deadline)
        game.confirmationOpen -> game.deadlineLine
        !game.responseOpen -> stringResource(Res.string.game_response_deadline_closed)
        else -> ""
    }
    if (text.isNotEmpty()) GroupMatchNote(text = text, icon = SaqzIcons.Clock)
}

/**
 * "Vou" (azul) e "Não vou" (contorno). Trocando a resposta, a marcada leva o check e "Cancelar" volta para o rótulo do
 * cartão.
 */
@Composable
private fun GroupMatchAnswer(
    status: GroupDetailsResponseStatus?,
    enabled: Boolean,
    responding: Boolean,
    onRespond: (AttendanceIntent) -> Unit,
    onCancel: (() -> Unit)?,
) {
    val metrics = SaqzTheme.metrics
    val check: @Composable (Color) -> Unit = { tint ->
        SaqzIcon(SaqzIcons.Check, tint = tint, size = CheckSize)
    }
    Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(metrics.grid)) {
            SaqzButton(
                label = stringResource(Res.string.game_response_yes),
                onClick = { onRespond(AttendanceIntent.Confirm) },
                modifier = Modifier.weight(1f).testTag(GroupGameResponseTags.Going),
                variant = SaqzButtonVariant.Primary,
                fullWidth = true,
                enabled = enabled && !responding,
                loading = responding && status == GroupDetailsResponseStatus.Confirmed,
                leadingContent = check.takeIf { status == GroupDetailsResponseStatus.Confirmed },
            )
            SaqzButton(
                label = stringResource(Res.string.game_response_no),
                onClick = { onRespond(AttendanceIntent.Decline) },
                modifier = Modifier.weight(1f).testTag(GroupGameResponseTags.NotGoing),
                variant = SaqzButtonVariant.Secondary,
                fullWidth = true,
                enabled = enabled && !responding,
                loading = responding && status == GroupDetailsResponseStatus.Declined,
                leadingContent = check.takeIf { status == GroupDetailsResponseStatus.Declined },
            )
        }
        if (onCancel != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SaqzButton(
                    label = stringResource(Res.string.home_attendance_cancel),
                    onClick = onCancel,
                    variant = SaqzButtonVariant.Ghost,
                    size = SaqzButtonSize.Sm,
                    enabled = !responding,
                    modifier = Modifier.testTag(GroupGameResponseTags.Cancel),
                )
            }
        }
    }
}

/** Na espera: o porquê (reserva, lista do avulso, manual ou depois do prazo) e a saída da fila. */
@Composable
private fun GroupMatchWaitlist(
    state: GroupDetailsState,
    game: NextGameUi,
    enabled: Boolean,
    onLeave: () -> Unit,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val kind = state.waitlist?.kind ?: HomeWaitlistKind.Reserva
    val spotsOpen = game.confirmedCount < game.capacity
    val title = when (kind) {
        HomeWaitlistKind.Reserva ->
            if (spotsOpen) Res.string.home_waitlist_open_spots_box_title else Res.string.home_waitlist_reserva_box_title
        HomeWaitlistKind.AvulsoList -> Res.string.home_waitlist_avulso_box_title
        HomeWaitlistKind.Manual, HomeWaitlistKind.AfterDeadline -> Res.string.home_waitlist_joined_box_title
    }
    val body = when (kind) {
        HomeWaitlistKind.Reserva ->
            if (spotsOpen) Res.string.home_waitlist_late_box_body else Res.string.home_waitlist_reserva_box_body
        HomeWaitlistKind.AvulsoList -> Res.string.home_waitlist_avulso_box_body
        HomeWaitlistKind.Manual -> Res.string.home_waitlist_manual_box_body
        HomeWaitlistKind.AfterDeadline -> Res.string.home_waitlist_late_box_body
    }
    Column(verticalArrangement = Arrangement.spacedBy(metrics.grid)) {
        Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
            Text(
                text = stringResource(title),
                style = SaqzTheme.typography.body.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
            Text(text = stringResource(body), style = SaqzTheme.typography.support, color = colors.textSecondary)
        }
        val avulso = kind == HomeWaitlistKind.AvulsoList
        SaqzButton(
            label = stringResource(if (avulso) Res.string.home_waitlist_avulso_leave else Res.string.home_waitlist_reserva_leave),
            onClick = onLeave,
            modifier = Modifier.fillMaxWidth().testTag(if (avulso) HomeWaitlistTags.AvulsoLeave else HomeWaitlistTags.ReservaLeave),
            variant = SaqzButtonVariant.Secondary,
            size = SaqzButtonSize.Sm,
            fullWidth = true,
            loading = state.responding,
            enabled = enabled && !state.responding,
        )
    }
}

/**
 * O placar de quem administra, numa linha só e escura: vão, não vão, na espera e sem resposta. A linha inteira abre a
 * lista de presença do jogo, como o placar de quatro colunas fazia.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupMatchScore(attendance: AttendanceSummaryUi, onClick: () -> Unit) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val items = listOf(
        Triple(stringResource(Res.string.group_org_score_going, attendance.going), GroupDetailsTags.ScoreGoing, colors.textPrimary),
        Triple(stringResource(Res.string.group_org_score_out, attendance.notGoing), GroupDetailsTags.ScoreOut, colors.textSecondary),
        Triple(
            stringResource(Res.string.group_org_score_waiting, attendance.waiting),
            GroupDetailsTags.ScoreWaiting,
            colors.warningForeground,
        ),
        Triple(stringResource(Res.string.group_org_score_pending, attendance.pending), GroupDetailsTags.ScorePending, colors.primary),
    )
    val openLabel = stringResource(Res.string.home_admin_cd_scoreboard_open)
    // O destino da linha para o leitor de tela; os números são lidos pelos próprios textos.
    SaqzOrganizerAction(onClick = onClick, modifier = Modifier.fillMaxWidth().semantics { contentDescription = openLabel }) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
            verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
        ) {
            items.forEach { (text, tag, color) ->
                Text(
                    text = text,
                    style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
                    color = color,
                    modifier = Modifier.testTag(tag),
                )
            }
        }
        SaqzIcon(SaqzIcons.ChevronRight, tint = colors.textSecondary, size = InlineIcon)
    }
}

@Composable
private fun GroupMatchNote(
    text: String,
    tag: String? = null,
    icon: ImageVector? = null,
    emphasis: Boolean = false,
) {
    val colors = SaqzTheme.colors
    val color = if (emphasis) colors.primary else colors.textSecondary
    Row(
        modifier = (if (tag != null) Modifier.testTag(tag) else Modifier).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) SaqzIcon(icon, tint = color, size = InlineIcon)
        Text(
            text = text,
            style = SaqzTheme.typography.support.copy(fontWeight = if (emphasis) FontWeight.SemiBold else FontWeight.Medium),
            color = color,
        )
    }
}

/** Aviso no rodapé: ícone de alerta e texto escuro; [action] entra à direita. */
@Composable
private fun GroupMatchAlert(
    text: String,
    tag: String,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = SaqzTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SaqzIcon(SaqzIcons.CircleAlert, tint = colors.errorForeground, size = InlineIcon)
        Text(
            text = text,
            style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.Medium),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

/** Mesma tag do aviso do prazo vencido em `HeroAttendanceTags`. */
private const val LateNoticeTag = "hero-late-notice"
