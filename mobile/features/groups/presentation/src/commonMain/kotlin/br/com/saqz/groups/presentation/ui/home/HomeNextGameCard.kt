package br.com.saqz.groups.presentation.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.saqz.designsystem.SaqzAvatarStack
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonSize
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzHomeStatusButton
import br.com.saqz.designsystem.SaqzHomeStatusTone
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzMatchCard
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.attendance.AttendanceIntent
import br.com.saqz.groups.domain.attendance.AttendanceStatus
import br.com.saqz.groups.domain.group.PromotionMode
import br.com.saqz.groups.presentation.home.HomeIntent
import br.com.saqz.groups.presentation.home.HomeNextGameUi
import br.com.saqz.groups.presentation.home.HomeWaitlistKind
import br.com.saqz.groups.presentation.photo.GroupCoverAlignment
import br.com.saqz.groups.presentation.photo.GroupRemotePhotoRoot
import br.com.saqz.groups.presentation.photo.avatarSlot
import br.com.saqz.groups.presentation.ui.components.lateNoticeText
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.game_response_closed_by_deadline
import br.com.saqz.groups.resources.game_response_deadline_closed
import br.com.saqz.groups.resources.home_attendance_cancel
import br.com.saqz.groups.resources.home_attendance_change
import br.com.saqz.groups.resources.home_card_pick_action
import br.com.saqz.groups.resources.home_card_pick_cd
import br.com.saqz.groups.resources.home_card_pick_last_spot
import br.com.saqz.groups.resources.home_card_pick_spots
import br.com.saqz.groups.resources.home_card_pick_waiting_many
import br.com.saqz.groups.resources.home_card_pick_waiting_one
import br.com.saqz.groups.resources.home_card_pick_waiting_two
import br.com.saqz.groups.resources.home_card_question
import br.com.saqz.groups.resources.home_card_score_out
import br.com.saqz.groups.resources.home_card_score_pending
import br.com.saqz.groups.resources.home_card_score_separator
import br.com.saqz.groups.resources.home_card_score_waitlist
import br.com.saqz.groups.resources.home_card_status_going
import br.com.saqz.groups.resources.home_card_status_out
import br.com.saqz.groups.resources.home_response_error
import br.com.saqz.groups.resources.home_response_no
import br.com.saqz.groups.resources.home_response_offline
import br.com.saqz.groups.resources.home_response_yes
import br.com.saqz.groups.resources.home_spots_left
import br.com.saqz.groups.resources.home_status_confirmed
import br.com.saqz.groups.resources.home_status_declined
import br.com.saqz.groups.resources.subscription_paused_athlete
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * O próximo jogo na Início (organizador-topbar): o `SaqzMatchCard` com a foto do grupo (só aqui, uma vez), o
 * calendário, o local e "Ver lista"; a própria resposta mora no canto ("Você vai ⌄") e o rodapé claro leva o que
 * pede ação agora — responder, a espera, e para o gestor a fila manual com vaga e o placar de quem falta.
 *
 * O mesmo cartão para atleta e gestor: o gestor também joga e responde no mesmo lugar que todo mundo. A tag é a
 * de sempre de cada papel ([HomeTags.NextGame] × [HomeAdminTags.Hero]), porque as jornadas dependem dela.
 */
@Composable
internal fun HomeNextGameCard(
    game: HomeNextGameUi,
    isAdmin: Boolean,
    responding: Boolean,
    responseFailed: Boolean,
    planPaused: Boolean,
    responseOffline: Boolean,
    onIntent: (HomeIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Estado visual: "Alterar" reabre os botões; some sozinho quando a resposta muda.
    var editing by remember(game.gameId, game.ownAttendance) { mutableStateOf(false) }
    val openGame = { onIntent(HomeIntent.OpenGame(game.groupId, game.gameId)) }
    SaqzMatchCard(
        title = game.groupName,
        day = game.calendarDay,
        month = game.calendarMonth,
        weekday = game.dayLabel,
        time = game.time,
        venue = game.local,
        confirmed = game.confirmedCount,
        capacity = game.capacity,
        onRoster = openGame,
        modifier = modifier.testTag(if (isAdmin) HomeAdminTags.Hero else HomeTags.NextGame),
        onTitle = { onIntent(HomeIntent.OpenGroup(game.groupId)) },
        // Sem endereço não há mapa a abrir: o local fica só como texto.
        onVenue = if (game.local.isNotBlank()) {
            { onIntent(HomeIntent.OpenVenueMap) }
        } else {
            null
        },
        venueModifier = Modifier.testTag(HomeTags.NextGameVenue),
        photo = game.photoUrl?.let { url -> { HomeCardPhoto(url) } },
        status = if (game.ownAttendance == null) {
            null
        } else {
            { HomeCardStatus(game, responding, editing, onToggleEditing = { editing = !editing }) }
        },
        rosterModifier = Modifier.testTag(HomeTags.NextGameRoster),
        // Atleta já respondido, sem prazo nem aviso: nada a pedir, e o recorte do rodapé não é desenhado vazio.
        showFooter = hasCardFooter(game, isAdmin, editing, failed = responseFailed || planPaused),
    ) {
        HomeCardFooter(
            game = game,
            isAdmin = isAdmin,
            editing = editing,
            onStopEditing = { editing = false },
            responding = responding,
            responseFailed = responseFailed,
            planPaused = planPaused,
            responseOffline = responseOffline,
            onOpenGame = openGame,
            onIntent = onIntent,
        )
    }
}

@Composable
private fun HomeCardPhoto(url: String) {
    val colors = SaqzTheme.colors
    GroupRemotePhotoRoot(
        photoUrl = url,
        alignment = GroupCoverAlignment,
        modifier = Modifier.fillMaxSize().testTag(HomeTags.NextGamePhoto),
    ) {
        // Enquanto carrega (ou se falhar) a faixa fica no azul suave, sem ícone de erro.
        Box(Modifier.fillMaxSize().background(colors.surfaceSoft))
    }
}

/** A própria resposta no canto do cartão: a espera vira o chip da fila; respondido, a pílula que abre a troca. */
@Composable
private fun HomeCardStatus(
    game: HomeNextGameUi,
    responding: Boolean,
    editing: Boolean,
    onToggleEditing: () -> Unit,
) {
    val status = game.ownAttendance ?: return
    if (status == AttendanceStatus.Waitlisted) {
        HomeWaitlistChip(kind = game.waitlistKind ?: HomeWaitlistKind.Reserva, position = game.waitlistPosition, onLight = true)
        return
    }
    val going = status == AttendanceStatus.Confirmed
    SaqzHomeStatusButton(
        label = stringResource(if (going) Res.string.home_card_status_going else Res.string.home_card_status_out),
        // O leitor de tela ouve a frase inteira da resposta, como no painel antigo do hero.
        contentDescription = stringResource(if (going) Res.string.home_status_confirmed else Res.string.home_status_declined),
        onClickLabel = stringResource(if (editing) Res.string.home_attendance_cancel else Res.string.home_attendance_change),
        onClick = onToggleEditing,
        tone = if (going) SaqzHomeStatusTone.Going else SaqzHomeStatusTone.NotGoing,
        enabled = game.canRespond && !responding,
        modifier = Modifier.testTag(HomeTags.ResponseChange),
    )
}

/**
 * O rodapé tem algo a mostrar? Espelha [HomeCardFooter] item por item (prazo, espera, respostas, aviso pós-prazo,
 * erro e as linhas do gestor), para o cartão não desenhar o recorte de ingresso vazio.
 */
internal fun hasCardFooter(game: HomeNextGameUi, isAdmin: Boolean, editing: Boolean, failed: Boolean): Boolean {
    val status = game.ownAttendance
    val deadline = game.closedByDeadline || !game.responseOpen || (game.confirmationOpen && game.deadline.isNotBlank())
    val answers = status == null || editing || status == AttendanceStatus.Waitlisted
    val lateNotice = !game.confirmationOpen && game.canRespond && status == AttendanceStatus.Declined
    val adminLine = isAdmin && status != AttendanceStatus.Waitlisted && !editing &&
        (canPickFromWaitlist(game) || game.declinedCount > 0 || game.pendingCount > 0 || game.waitlistCount > 0)
    return deadline || answers || lateNotice || failed || adminLine
}

@Composable
private fun ColumnScope.HomeCardFooter(
    game: HomeNextGameUi,
    isAdmin: Boolean,
    editing: Boolean,
    onStopEditing: () -> Unit,
    responding: Boolean,
    responseFailed: Boolean,
    planPaused: Boolean,
    responseOffline: Boolean,
    onOpenGame: () -> Unit,
    onIntent: (HomeIntent) -> Unit,
) {
    val status = game.ownAttendance
    val respond: (AttendanceIntent) -> Unit = { onIntent(HomeIntent.Respond(it)) }
    HomeCardDeadline(game)
    when {
        status == AttendanceStatus.Waitlisted -> {
            val kind = game.waitlistKind ?: HomeWaitlistKind.Reserva
            HomeWaitlistInfoBox(kind = kind, spotsOpen = game.confirmedCount < game.capacity, onLight = true)
            HomeWaitlistActions(
                kind = kind,
                responding = responding,
                confirmationOpen = game.canRespond,
                onLeave = { respond(AttendanceIntent.Decline) },
                onViewGame = onOpenGame,
                onLight = true,
            )
        }
        status == null || editing -> HomeCardAnswers(
            game = game,
            responding = responding,
            onRespond = respond,
            onCancel = if (editing) onStopEditing else null,
        )
    }
    // Depois do prazo o "Vou" continua valendo, mas entra pela espera; quem já está na espera tem a caixa própria.
    if (!game.confirmationOpen && game.canRespond && (status == null || status == AttendanceStatus.Declined)) {
        Text(
            text = lateNoticeText(game.promotionMode),
            style = SaqzTheme.typography.support,
            color = SaqzTheme.colors.textSecondary,
            modifier = Modifier.testTag(HomeTags.LateNotice),
        )
    }
    if (responseFailed || planPaused) HomeCardAlert(planPaused = planPaused, offline = responseOffline)
    if (isAdmin && status != AttendanceStatus.Waitlisted && !editing) {
        if (canPickFromWaitlist(game)) HomeCardPick(game, onPick = onOpenGame) else HomeCardScore(game)
    }
}

/**
 * Linha do prazo, a mesma regra do hero antigo: encerrada pelo servidor diz que as confirmações encerraram, jogo
 * começado diz "Em andamento", prazo vencido com o jogo por começar cala (quem explica é o aviso da espera).
 */
@Composable
private fun HomeCardDeadline(game: HomeNextGameUi) {
    val text = when {
        game.closedByDeadline -> stringResource(Res.string.game_response_closed_by_deadline)
        game.confirmationOpen -> game.deadline
        !game.responseOpen -> stringResource(Res.string.game_response_deadline_closed)
        else -> ""
    }
    if (text.isBlank()) return
    val color = SaqzTheme.colors.textSecondary
    Row(
        modifier = Modifier.testTag(HomeTags.NextGameDeadline),
        horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SaqzIcon(SaqzIcons.Clock, tint = color, size = CardLineIconSize)
        Text(
            text = text,
            style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
            color = color,
        )
    }
}

/**
 * "Você vai?" com "Vou" e "Não vou". Sem resposta é o momento do toque; respondido, só aparece a pedido da pílula
 * do canto, com "Cancelar" para voltar sem mudar nada. A resposta marcada leva o check.
 */
@Composable
private fun HomeCardAnswers(
    game: HomeNextGameUi,
    responding: Boolean,
    onRespond: (AttendanceIntent) -> Unit,
    onCancel: (() -> Unit)?,
) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val status = game.ownAttendance
    val enabled = game.canRespond && !responding
    val spotsLeft = game.capacity - game.confirmedCount
    Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            itemVerticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(Res.string.home_card_question),
                style = SaqzTheme.typography.body.copy(fontWeight = FontWeight(700)),
                color = colors.textPrimary,
            )
            // Escassez que muda comportamento: abaixo de [SpotsLeftMax] o "9 de 12" vira "restam N".
            if (status == null && game.canRespond && spotsLeft in 1..SpotsLeftMax) {
                Text(
                    text = pluralStringResource(Res.plurals.home_spots_left, spotsLeft, spotsLeft),
                    style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.warningForeground,
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
            HomeCardAnswerButton(
                label = stringResource(Res.string.home_response_yes),
                variant = SaqzButtonVariant.Primary,
                selected = status == AttendanceStatus.Confirmed,
                loading = responding && status == AttendanceStatus.Confirmed,
                enabled = enabled,
                onClick = { onRespond(AttendanceIntent.Confirm) },
                modifier = Modifier.weight(1f).testTag(HomeTags.ResponseYes),
            )
            HomeCardAnswerButton(
                label = stringResource(Res.string.home_response_no),
                variant = SaqzButtonVariant.Secondary,
                selected = status == AttendanceStatus.Declined,
                loading = responding && status == AttendanceStatus.Declined,
                enabled = enabled,
                onClick = { onRespond(AttendanceIntent.Decline) },
                modifier = Modifier.weight(1f).testTag(HomeTags.ResponseNo),
            )
        }
        if (onCancel != null) {
            SaqzButton(
                label = stringResource(Res.string.home_attendance_cancel),
                onClick = onCancel,
                variant = SaqzButtonVariant.Ghost,
                size = SaqzButtonSize.Sm,
                enabled = !responding,
                modifier = Modifier.align(Alignment.End).testTag(HomeTags.ResponseCancel),
            )
        }
    }
}

@Composable
private fun HomeCardAnswerButton(
    label: String,
    variant: SaqzButtonVariant,
    selected: Boolean,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = SaqzButton(
    label = label,
    onClick = onClick,
    modifier = modifier,
    variant = variant,
    size = SaqzButtonSize.Sm,
    fullWidth = true,
    enabled = enabled,
    loading = loading,
    leadingContent = if (selected) {
        { tint -> SaqzIcon(SaqzIcons.Check, tint = tint, size = CardCheckSize) }
    } else {
        null
    },
)

@Composable
private fun HomeCardAlert(planPaused: Boolean, offline: Boolean) {
    val color = SaqzTheme.colors.errorForeground
    Row(
        modifier = Modifier.testTag(HomeTags.ResponseError),
        horizontalArrangement = Arrangement.spacedBy(SaqzTheme.metrics.subGrid),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SaqzIcon(SaqzIcons.CircleAlert, tint = color, size = CardLineIconSize)
        Text(
            text = stringResource(
                when {
                    offline -> Res.string.home_response_offline
                    planPaused -> Res.string.subscription_paused_athlete
                    else -> Res.string.home_response_error
                },
            ),
            style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.Medium),
            color = color,
        )
    }
}

/**
 * Fila manual com vaga aberta: o gestor escolhe quem entra. Só para quem administra o grupo do jogo, com o jogo
 * por começar e alguém na espera — no automático a fila sobe sozinha e não há escolha a fazer.
 */
internal fun canPickFromWaitlist(game: HomeNextGameUi): Boolean =
    game.promotionMode == PromotionMode.MANUAL &&
        game.canRespond &&
        game.openSpots > 0 &&
        game.ownAttendance != AttendanceStatus.Waitlisted &&
        maxOf(game.waitlistCount, game.waitlistedRoster.count { it.name.isNotBlank() }) > 0

/**
 * "Última vaga · Duda e Theo na espera · Escolher". O "Escolher" leva à fila de verdade, na tela do jogo: lá a
 * promoção passa pelas regras que a Início não tem (diária a receber, posição, motivo). Sem promover daqui.
 */
@Composable
private fun HomeCardPick(game: HomeNextGameUi, onPick: () -> Unit) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val rows = game.waitlistedRoster.filter { it.name.isNotBlank() }
    val total = maxOf(game.waitlistCount, rows.size)
    val firstNames = rows.map { it.name.trim().substringBefore(' ') }
    val title = if (game.openSpots == 1) {
        stringResource(Res.string.home_card_pick_last_spot)
    } else {
        pluralStringResource(Res.plurals.home_card_pick_spots, game.openSpots, game.openSpots)
    }
    val waiting = when {
        total == 1 && firstNames.size == 1 -> stringResource(Res.string.home_card_pick_waiting_one, firstNames[0])
        total == 2 && firstNames.size == 2 -> stringResource(Res.string.home_card_pick_waiting_two, firstNames[0], firstNames[1])
        else -> stringResource(Res.string.home_card_pick_waiting_many, total)
    }
    val description = stringResource(Res.string.home_card_pick_cd, title, waiting)
    Row(
        modifier = Modifier.fillMaxWidth().testTag(HomeTags.NextGamePick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        if (rows.isNotEmpty()) {
            SaqzAvatarStack(
                names = rows.map { it.name },
                size = PickAvatarSize,
                max = PickAvatarMax,
                ring = colors.surface,
                photos = rows.map { it.photo.avatarSlot(it.name, size = PickAvatarSize) },
            )
        }
        Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(
                text = title,
                style = SaqzTheme.typography.body.copy(fontWeight = FontWeight(700)),
                color = colors.textPrimary,
            )
            Text(
                text = waiting,
                style = SaqzTheme.typography.support,
                color = colors.textSecondary,
            )
        }
        SaqzButton(
            label = stringResource(Res.string.home_card_pick_action),
            onClick = onPick,
            variant = SaqzButtonVariant.Primary,
            size = SaqzButtonSize.Sm,
            modifier = Modifier
                .testTag(HomeTags.NextGamePickAction)
                .semantics { contentDescription = description },
        )
    }
}

/**
 * O resto do placar para o gestor ("2 não vão · 5 sem resposta · 1 na espera"): os confirmados já estão na barra do
 * cartão, então só entra o que falta e só o que não é zero. Tocar no cartão ("Ver lista") abre quem é quem.
 */
@Composable
private fun HomeCardScore(game: HomeNextGameUi) {
    val parts = buildList {
        if (game.declinedCount > 0) add(pluralStringResource(Res.plurals.home_card_score_out, game.declinedCount, game.declinedCount))
        if (game.pendingCount > 0) add(stringResource(Res.string.home_card_score_pending, game.pendingCount))
        if (game.waitlistCount > 0) add(stringResource(Res.string.home_card_score_waitlist, game.waitlistCount))
    }
    if (parts.isEmpty()) return
    Text(
        text = parts.joinToString(stringResource(Res.string.home_card_score_separator)),
        style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
        color = SaqzTheme.colors.textSecondary,
        modifier = Modifier.testTag(HomeAdminTags.Score),
    )
}

/** Escassez que muda comportamento: abaixo disso o "9 de 12" vira "restam N". */
private const val SpotsLeftMax = 3
private const val PickAvatarMax = 2
private val PickAvatarSize = 36.dp
private val CardLineIconSize = 15.dp
private val CardCheckSize = 18.dp
