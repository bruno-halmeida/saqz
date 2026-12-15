package br.com.saqz.groups.presentation.ui.home

import androidx.compose.ui.unit.dp
import br.com.saqz.groups.presentation.photo.MemberPhoto
import br.com.saqz.groups.presentation.photo.avatarSlot
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import br.com.saqz.designsystem.SaqzAvatar
import br.com.saqz.designsystem.SaqzAvatarStack
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonSize
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzDivider
import br.com.saqz.designsystem.SaqzIcon
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzSectionHeader
import br.com.saqz.designsystem.SaqzStatusChip
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.presentation.home.HomeWaitlistKind
import br.com.saqz.groups.presentation.home.HomeWaitlistRowUi
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.home_waitlist_avulso_box_body
import br.com.saqz.groups.resources.home_waitlist_avulso_box_title
import br.com.saqz.groups.resources.home_waitlist_avulso_chip
import br.com.saqz.groups.resources.home_waitlist_avulso_leave
import br.com.saqz.groups.resources.home_waitlist_avulso_position
import br.com.saqz.groups.resources.home_waitlist_joined_box_title
import br.com.saqz.groups.resources.home_waitlist_late_box_body
import br.com.saqz.groups.resources.home_waitlist_manual_box_body
import br.com.saqz.groups.resources.home_waitlist_open_spots_box_title
import br.com.saqz.groups.resources.home_waitlist_avulso_upsell_body
import br.com.saqz.groups.resources.home_waitlist_avulso_upsell_title
import br.com.saqz.groups.resources.home_waitlist_position
import br.com.saqz.groups.resources.home_waitlist_reserva_bell
import br.com.saqz.groups.resources.home_waitlist_reserva_box_body
import br.com.saqz.groups.resources.home_waitlist_reserva_box_title
import br.com.saqz.groups.resources.home_waitlist_reserva_chip
import br.com.saqz.groups.resources.home_waitlist_reserva_chip_no_position
import br.com.saqz.groups.resources.home_waitlist_reserva_leave
import br.com.saqz.groups.resources.home_waitlist_row_a11y
import br.com.saqz.groups.resources.home_waitlist_section_confirmed
import br.com.saqz.groups.resources.game_detail_confirmed_over_capacity
import br.com.saqz.groups.resources.home_waitlist_section_confirmed_action
import br.com.saqz.groups.resources.home_waitlist_section_queue
import br.com.saqz.groups.resources.home_waitlist_view_game
import br.com.saqz.groups.resources.home_waitlist_you
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal object HomeWaitlistTags {
    const val ReservaChip = "home-reserva-chip"
    const val ReservaLeave = "home-reserva-leave"
    const val ReservaViewGame = "home-reserva-view-game"
    const val AvulsoChip = "home-avulso-chip"
    const val AvulsoLeave = "home-avulso-leave"
    const val AvulsoViewGame = "home-avulso-view-game"
    const val ConfirmedSection = "home-confirmed-section"
    const val QueueSection = "home-queue-section"

    fun queueRow(position: Long) = "home-queue-row-$position"
}

/**
 * Chip de espera do hero — Inverse com dot, sobre o azul (VUL-218). O texto varia conforme o tipo de espera.
 * A posição só aparece quando conhecida; sem ela o chip omite o número (não mostra "0º").
 */
@Composable
internal fun HomeWaitlistChip(
    kind: HomeWaitlistKind,
    position: Long?,
    modifier: Modifier = Modifier,
    /** Sobre o cartão claro da Início: tom da marca em vez do branco translúcido do hero azul. */
    onLight: Boolean = false,
) {
    val text = when (kind) {
        HomeWaitlistKind.Reserva, HomeWaitlistKind.Manual, HomeWaitlistKind.AfterDeadline -> position?.let {
            stringResource(Res.string.home_waitlist_reserva_chip, it.toInt())
        } ?: stringResource(Res.string.home_waitlist_reserva_chip_no_position)
        HomeWaitlistKind.AvulsoList -> stringResource(Res.string.home_waitlist_avulso_chip)
    }
    SaqzStatusChip(
        text = text,
        tone = if (onLight) SaqzChipTone.Brand else SaqzChipTone.Inverse,
        dot = true,
        modifier = modifier.testTag(
            if (kind != HomeWaitlistKind.AvulsoList) HomeWaitlistTags.ReservaChip else HomeWaitlistTags.AvulsoChip,
        ),
    )
}

/**
 * Caixa branca a 12% sobre o azul, ícone em círculo branco a 16%. Relógio na reserva
 * (6b), circle-alert na lista do avulso (6e).
 */
@Composable
internal fun HomeWaitlistInfoBox(
    kind: HomeWaitlistKind,
    modifier: Modifier = Modifier,
    spotsOpen: Boolean = false,
    /** No rodapé claro do cartão da Início: texto escuro e caixa azul suave. */
    onLight: Boolean = false,
) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val icon = if (kind != HomeWaitlistKind.AvulsoList) SaqzIcons.Clock else SaqzIcons.CircleAlert
    val iconColor = if (onLight) colors.primary else colors.onPrimary
    val ink = if (onLight) colors.textPrimary else colors.onPrimary
    val bodyInk = if (onLight) colors.textSecondary else colors.onPrimary.copy(alpha = WaitBodyAlpha)
    val tint = if (onLight) colors.primary else colors.onPrimary
    val title = when (kind) {
        HomeWaitlistKind.Reserva -> if (spotsOpen) {
            Res.string.home_waitlist_open_spots_box_title
        } else {
            Res.string.home_waitlist_reserva_box_title
        }
        HomeWaitlistKind.AvulsoList -> Res.string.home_waitlist_avulso_box_title
        HomeWaitlistKind.Manual, HomeWaitlistKind.AfterDeadline -> Res.string.home_waitlist_joined_box_title
    }
    val body = when (kind) {
        HomeWaitlistKind.Reserva -> if (spotsOpen) {
            Res.string.home_waitlist_late_box_body
        } else {
            Res.string.home_waitlist_reserva_box_body
        }
        HomeWaitlistKind.AvulsoList -> Res.string.home_waitlist_avulso_box_body
        HomeWaitlistKind.Manual -> Res.string.home_waitlist_manual_box_body
        HomeWaitlistKind.AfterDeadline -> Res.string.home_waitlist_late_box_body
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(metrics.cardRadius + metrics.subGrid / 2))
            .background(if (onLight) colors.surface else colors.onPrimary.copy(alpha = WaitBoxAlpha))
            .padding(metrics.blockGap),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(metrics.subGrid * 2),
    ) {
        Box(
            modifier = Modifier
                .size(metrics.iconButtonSize - metrics.subGrid / 2)
                .clip(CircleShape)
                .background(tint.copy(alpha = WaitIconAlpha), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            SaqzIcon(icon = icon, tint = iconColor)
        }
        Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
            Text(
                text = stringResource(title),
                style = SaqzTheme.typography.body.copy(fontWeight = FontWeight(700)),
                color = ink,
            )
            Text(
                text = stringResource(body),
                style = SaqzTheme.typography.support,
                color = bodyInk,
            )
        }
    }
}

/**
 * Ver o jogo (branco sólido) em cima, Sair (fantasma branco) embaixo; Sair desabilita com o
 * prazo encerrado, Ver o jogo continua habilitado — navegação, não resposta. [onViewGame] nulo
 * tira o botão: na própria tela do jogo ele levaria a lugar nenhum.
 */
@Composable
internal fun HomeWaitlistActions(
    kind: HomeWaitlistKind,
    responding: Boolean,
    confirmationOpen: Boolean,
    onLeave: () -> Unit,
    onViewGame: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** No rodapé claro do cartão da Início: "Ver o jogo" azul sólido e "Sair" fantasma azul. */
    onLight: Boolean = false,
) {
    val metrics = SaqzTheme.metrics
    val leaveLabel = when (kind) {
        HomeWaitlistKind.AvulsoList -> stringResource(Res.string.home_waitlist_avulso_leave)
        else -> stringResource(Res.string.home_waitlist_reserva_leave)
    }
    val viewLabel = stringResource(Res.string.home_waitlist_view_game)
    val leaveTag = if (kind != HomeWaitlistKind.AvulsoList) HomeWaitlistTags.ReservaLeave else HomeWaitlistTags.AvulsoLeave
    val viewTag = if (kind != HomeWaitlistKind.AvulsoList) HomeWaitlistTags.ReservaViewGame else HomeWaitlistTags.AvulsoViewGame
    val colors = SaqzTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
    ) {
        if (onViewGame != null) {
            SaqzButton(
                label = viewLabel,
                onClick = onViewGame,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(viewTag)
                    .semantics { contentDescription = viewLabel },
                variant = if (onLight) SaqzButtonVariant.Primary else SaqzButtonVariant.Inverse,
                size = SaqzButtonSize.Sm,
                fullWidth = true,
                enabled = !responding,
            )
        }
        SaqzButton(
            label = leaveLabel,
            onClick = onLeave,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(leaveTag)
                .semantics { contentDescription = leaveLabel },
            variant = SaqzButtonVariant.Ghost,
            contentColor = if (onLight) colors.primary else colors.onPrimary,
            size = SaqzButtonSize.Sm,
            fullWidth = true,
            loading = responding,
            enabled = confirmationOpen && !responding,
        )
    }
}

/**
 * Card informativo da reserva: onde conferir se subiu da fila (sem prometer aviso).
 * Só aparece na reserva (6b).
 */
@Composable
internal fun HomeWaitlistBellCard(label: String, modifier: Modifier = Modifier) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(metrics.cardRadius))
            .background(colors.surfaceSoft, RoundedCornerShape(metrics.cardRadius))
            .padding(metrics.blockGap),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(metrics.subGrid * 2),
    ) {
        SaqzIcon(icon = SaqzIcons.Clock, tint = colors.primary)
        Text(
            text = label,
            style = SaqzTheme.typography.support,
            color = colors.textPrimary,
        )
    }
}

/**
 * Card upsell estático do avulso (6e): ícone cartão, título e body — sem ação.
 */
@Composable
internal fun HomeWaitlistUpsellCard(modifier: Modifier = Modifier) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(metrics.cardRadius))
            .background(colors.surfaceSoft, RoundedCornerShape(metrics.cardRadius))
            .padding(metrics.blockGap),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(metrics.subGrid * 2),
    ) {
        SaqzIcon(icon = SaqzIcons.CreditCard, tint = colors.primary)
        Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
            Text(
                text = stringResource(Res.string.home_waitlist_avulso_upsell_title),
                style = SaqzTheme.typography.body.copy(fontWeight = FontWeight(700)),
                color = colors.textPrimary,
            )
            Text(
                text = stringResource(Res.string.home_waitlist_avulso_upsell_body),
                style = SaqzTheme.typography.support,
                color = colors.textSecondary,
            )
        }
    }
}

/**
 * Linha muted do avulso (6e): "{posição}º na lista · {N} confirmados".
 */
@Composable
internal fun HomeWaitlistPositionLine(position: Long, confirmedCount: Int, modifier: Modifier = Modifier) {
    Text(
        text = pluralStringResource(Res.plurals.home_waitlist_avulso_position, confirmedCount, position.toInt(), confirmedCount),
        style = SaqzTheme.typography.support,
        color = SaqzTheme.colors.textSecondary,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Seção "Confirmados" (6b): header com ação "{confirmedCount} de {capacity}" e
 * card com avatares de iniciais em wrap. "+{N}" quando estourar o máximo.
 */
@Composable
internal fun HomeWaitlistConfirmedSection(
    confirmedRoster: List<String>,
    confirmedCount: Int,
    capacity: Int,
    modifier: Modifier = Modifier,
    confirmedPhotos: List<MemberPhoto?> = emptyList(),
) {
    val metrics = SaqzTheme.metrics
    Column(
        modifier = modifier.testTag(HomeWaitlistTags.ConfirmedSection),
        verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        SaqzSectionHeader(
            title = stringResource(Res.string.home_waitlist_section_confirmed),
            action = if (confirmedCount > capacity) {
                pluralStringResource(Res.plurals.game_detail_confirmed_over_capacity, capacity, confirmedCount, capacity)
            } else {
                stringResource(Res.string.home_waitlist_section_confirmed_action, confirmedCount, capacity)
            },
        )
        SaqzCard {
            if (confirmedRoster.isEmpty()) {
                Text(
                    text = "—",
                    style = SaqzTheme.typography.support,
                    color = SaqzTheme.colors.textSecondary,
                )
            } else {
                SaqzAvatarStack(
                    names = confirmedRoster,
                    photos = confirmedRoster.mapIndexed { index, name -> confirmedPhotos.getOrNull(index).avatarSlot(name, size = 30.dp) },
                )
            }
        }
    }
}

/**
 * Seção "Como está a lista" (6e): linhas de `rosterPreview.waitlisted` em ordem de
 * posição. A linha do usuário destacada: fundo ice, "Você" no lugar do nome,
 * texto da posição em azul/600.
 */
@Composable
internal fun HomeWaitlistQueueSection(
    rows: List<HomeWaitlistRowUi>,
    modifier: Modifier = Modifier,
) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    Column(
        modifier = modifier.testTag(HomeWaitlistTags.QueueSection),
        verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        SaqzSectionHeader(title = stringResource(Res.string.home_waitlist_section_queue))
        SaqzCard(padded = false) {
            rows.forEachIndexed { index, row ->
                if (index > 0) SaqzDivider()
                HomeWaitlistQueueRow(row)
            }
        }
    }
}

@Composable
private fun HomeWaitlistQueueRow(row: HomeWaitlistRowUi) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val nameColor = if (row.isSelf) colors.primary else colors.textPrimary
    val positionColor = if (row.isSelf) colors.primary else colors.textSecondary
    val nameText = if (row.isSelf) {
        stringResource(Res.string.home_waitlist_you)
    } else {
        row.name
    }
    val a11yLabel = stringResource(Res.string.home_waitlist_row_a11y, nameText, row.position.toInt())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (row.isSelf) Modifier.background(colors.surfaceSoft) else Modifier)
            .testTag(HomeWaitlistTags.queueRow(row.position))
            .semantics { contentDescription = a11yLabel }
            .padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.blockGap),
    ) {
        SaqzAvatar(
            name = nameText,
            initialsColor = colors.primary,
            photo = row.photo.avatarSlot(nameText, initialsColor = colors.primary),
        )
        Text(
            text = nameText,
            style = SaqzTheme.typography.body.copy(fontWeight = FontWeight.SemiBold),
            color = nameColor,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(Res.string.home_waitlist_position, row.position.toInt()),
            style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold),
            color = positionColor,
        )
    }
}

private const val WaitBoxAlpha = 0.12f
private const val WaitIconAlpha = 0.16f
private const val WaitBodyAlpha = 0.82f
