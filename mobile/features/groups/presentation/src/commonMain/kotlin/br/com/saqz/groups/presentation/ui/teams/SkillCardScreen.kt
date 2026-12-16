package br.com.saqz.groups.presentation.ui.teams

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag as semanticsTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.saqz.designsystem.ObserveAsEvents
import br.com.saqz.designsystem.SaqzButton
import br.com.saqz.designsystem.SaqzButtonVariant
import br.com.saqz.designsystem.SaqzCard
import br.com.saqz.designsystem.SaqzChipTone
import br.com.saqz.designsystem.SaqzDivider
import br.com.saqz.designsystem.SaqzEmptyState
import br.com.saqz.designsystem.SaqzIcons
import br.com.saqz.designsystem.SaqzRatingDotsDefaults
import br.com.saqz.designsystem.SaqzSegmented
import br.com.saqz.designsystem.SaqzSpinner
import br.com.saqz.designsystem.SaqzStatusChip
import br.com.saqz.designsystem.SaqzTextLink
import br.com.saqz.designsystem.resources.Res as DesignRes
import br.com.saqz.designsystem.resources.saqz_volleyball
import br.com.saqz.designsystem.saqzLinearGradient
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.athlete.AthleteLevel
import br.com.saqz.groups.domain.teams.TeamSkill
import br.com.saqz.groups.domain.teams.TeamSkills
import br.com.saqz.groups.presentation.teams.SkillCardEffect
import br.com.saqz.groups.presentation.teams.SkillCardIntent
import br.com.saqz.groups.presentation.teams.SkillCardMode
import br.com.saqz.groups.presentation.teams.SkillCardState
import br.com.saqz.groups.presentation.teams.SkillCardTarget
import br.com.saqz.groups.presentation.teams.SkillCardViewModel
import br.com.saqz.groups.presentation.photo.GroupRemotePhotoRoot
import br.com.saqz.groups.resources.Res
import br.com.saqz.groups.resources.member_editor_advanced
import br.com.saqz.groups.resources.member_editor_beginner
import br.com.saqz.groups.resources.member_editor_intermediate
import br.com.saqz.groups.resources.teams_card_adjustment
import br.com.saqz.groups.resources.teams_card_all_done
import br.com.saqz.groups.resources.teams_card_clear
import br.com.saqz.groups.resources.teams_card_guest
import br.com.saqz.groups.resources.teams_card_guest_of
import br.com.saqz.groups.resources.teams_card_help
import br.com.saqz.groups.resources.teams_card_hint
import br.com.saqz.groups.resources.teams_card_level_hint
import br.com.saqz.groups.resources.teams_card_load_failed
import br.com.saqz.groups.resources.teams_card_no_rating
import br.com.saqz.groups.resources.teams_card_privacy
import br.com.saqz.groups.resources.teams_card_progress
import br.com.saqz.groups.resources.teams_card_ratings
import br.com.saqz.groups.resources.teams_card_retry
import br.com.saqz.groups.resources.teams_card_save
import br.com.saqz.groups.resources.teams_card_save_failed
import br.com.saqz.groups.resources.teams_card_save_next
import br.com.saqz.groups.resources.teams_card_score
import br.com.saqz.groups.resources.teams_card_skip
import br.com.saqz.groups.resources.teams_card_title
import br.com.saqz.groups.resources.teams_card_unknown_guest
import br.com.saqz.groups.resources.teams_card_unknown_member
import br.com.saqz.groups.resources.teams_card_updated
import br.com.saqz.groups.resources.teams_feedback_back
import br.com.saqz.groups.resources.teams_gender
import br.com.saqz.groups.resources.teams_gender_female
import br.com.saqz.groups.resources.teams_gender_hint
import br.com.saqz.groups.resources.teams_gender_male
import br.com.saqz.groups.resources.teams_skill_attack
import br.com.saqz.groups.resources.teams_skill_block
import br.com.saqz.groups.resources.teams_skill_defense
import br.com.saqz.groups.resources.teams_skill_pass
import br.com.saqz.groups.resources.teams_skill_serve
import br.com.saqz.groups.resources.teams_skill_setting
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

object SkillCardTags {
    const val Screen = "skill-card"
    const val Save = "skill-card-save"
    const val Skip = "skill-card-skip"
    const val Unknown = "skill-card-unknown"
    const val Clear = "skill-card-clear"
    const val Figurine = "skill-card-figurine"
    const val Progress = "skill-card-progress"
    const val Female = "skill-card-female"
    const val Male = "skill-card-male"
    const val Ratings = "skill-card-ratings"

    fun skill(skill: TeamSkill) = "skill-card-${skill.name.lowercase()}"

    fun score(fundamental: TeamSkill, value: Int) = "${skill(fundamental)}-$value"
}

internal val TeamSkill.label: StringResource
    get() = when (this) {
        TeamSkill.Attack -> Res.string.teams_skill_attack
        TeamSkill.Defense -> Res.string.teams_skill_defense
        TeamSkill.Block -> Res.string.teams_skill_block
        TeamSkill.Setting -> Res.string.teams_skill_setting
        TeamSkill.Pass -> Res.string.teams_skill_pass
        TeamSkill.Serve -> Res.string.teams_skill_serve
    }

/** Ficha do sorteio (SORT-001). [target] diz quem avaliar e de onde a ficha foi aberta. */
@Composable
fun SkillCardRoot(target: SkillCardTarget, onDone: () -> Unit, onBack: () -> Unit) {
    val key = "skill-card/${target.groupId}/${target.userId}/${target.guestName}/${target.mode}"
    val viewModel: SkillCardViewModel = koinViewModel(key = key, parameters = { parametersOf(target) })
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.effects) { effect ->
        when (effect) {
            SkillCardEffect.Done -> onDone()
        }
    }
    SkillCardScreen(state, viewModel::onIntent, onBack)
}

@Composable
internal fun SkillCardScreen(
    state: SkillCardState,
    onIntent: (SkillCardIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = SaqzTheme.metrics
    TeamScreenFrame(
        title = stringResource(Res.string.teams_card_title),
        help = stringResource(Res.string.teams_card_help),
        onBack = onBack,
        modifier = modifier.testTag(SkillCardTags.Screen),
    ) {
        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SaqzSpinner() }
            state.allDone -> Column(
                Modifier.fillMaxSize().padding(metrics.horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
            ) {
                SaqzEmptyState(title = stringResource(Res.string.teams_card_all_done))
                SaqzButton(stringResource(Res.string.teams_feedback_back), onBack, fullWidth = true)
            }
            state.loadFailed -> Column(
                Modifier.fillMaxSize().padding(metrics.horizontalPadding),
                verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
            ) {
                SaqzEmptyState(title = stringResource(Res.string.teams_card_load_failed))
                SaqzButton(stringResource(Res.string.teams_card_retry), { onIntent(SkillCardIntent.Retry) }, fullWidth = true)
            }
            else -> SkillCardContent(state, onIntent, Modifier.weight(1f))
        }
    }
}

/** O 3 em azul claro é a referência de uma ficha nova. Só notas preenchidas ficam selecionadas. */
@Composable
private fun RatingScale(skill: TeamSkill, label: String, value: Int?, enabled: Boolean, onRate: (TeamSkill, Int) -> Unit) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    Row(Modifier.selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        for (score in TeamSkills.MIN..TeamSkills.MAX) {
            val selected = value == score
            val reference = value == null && score == TeamSkills.AVERAGE
            val description = stringResource(Res.string.teams_card_score, label, score, TeamSkills.MAX)
            val background = when {
                selected -> colors.primary
                reference -> colors.primary.copy(alpha = 0.09f)
                else -> colors.surfaceSoft
            }
            val foreground = when {
                selected -> colors.onPrimary
                reference -> colors.primary
                else -> colors.textSecondary
            }
            val outline = when {
                selected -> colors.primary
                reference -> colors.primary.copy(alpha = 0.45f)
                else -> colors.border
            }
            Box(
                Modifier.size(SaqzRatingDotsDefaults.TouchTarget).clip(CircleShape)
                    .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) { onRate(skill, score) }
                    .semantics { contentDescription = description }
                    .testTag(SkillCardTags.score(skill, score)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(SaqzRatingDotsDefaults.TouchTarget - metrics.grid)
                        .background(background, CircleShape).border(Dp.Hairline, outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = score.toString(),
                        modifier = Modifier.clearAndSetSemantics {},
                        color = foreground,
                        style = SaqzTheme.typography.label,
                    )
                }
            }
        }
    }
}

/** Quando "Levantamento" não cabe ao lado da escala, os seis nomes passam para cima das notas. */
@Composable
private fun SkillRatingRows(skills: TeamSkills?, enabled: Boolean, onRate: (TeamSkill, Int) -> Unit) {
    val colors = SaqzTheme.colors
    val metrics = SaqzTheme.metrics
    val style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.SemiBold)
    val labels = TeamSkill.entries.map { stringResource(it.label) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = remember(labels, style, density) { with(density) { labels.maxOf { measurer.measure(it, style).size.width }.toDp() } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inline = widest + metrics.subGrid + SaqzRatingDotsDefaults.width(TeamSkills.MAX) <= maxWidth
        Column(Modifier.fillMaxWidth()) {
            TeamSkill.entries.forEachIndexed { index, skill ->
                val scale: @Composable () -> Unit = { RatingScale(skill, labels[index], skills?.of(skill), enabled, onRate) }
                if (index > 0) SaqzDivider()
                if (inline) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(labels[index], style = style, color = colors.textPrimary, modifier = Modifier.weight(1f))
                        scale()
                    }
                } else {
                    Column(Modifier.fillMaxWidth().padding(top = metrics.grid)) {
                        Text(labels[index], style = style, color = colors.textPrimary)
                        scale()
                    }
                }
            }
        }
    }
}

@Composable
private fun AthleteSummary(state: SkillCardState, onIntent: (SkillCardIntent) -> Unit) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val text = colors.onPrimary
    val subtitle = when {
        state.guest -> state.hostName?.let { stringResource(Res.string.teams_card_guest_of, it) }
            ?: stringResource(Res.string.teams_card_guest)
        state.level != null -> stringResource(Res.string.teams_card_level_hint, stringResource(state.level.label()))
        else -> null
    }
    TeamHero(firstCard = { SkillRatingsCard(state, onIntent) }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(metrics.subGrid)) {
                if (state.mode == SkillCardMode.Sequence && state.total > 0) {
                    Box(
                        Modifier.clip(CircleShape).background(colors.accent)
                            .padding(horizontal = metrics.subGrid + metrics.grid, vertical = metrics.subGrid)
                            .testTag(SkillCardTags.Progress),
                    ) {
                        Text(
                            stringResource(Res.string.teams_card_progress, state.position, state.total),
                            color = colors.textPrimary,
                            style = SaqzTheme.typography.support.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
                TeamHeadline(state.name, accentPunctuation = false)
                subtitle?.let { Text(it, style = SaqzTheme.typography.support, color = text) }
                TeamHeaderLine(SaqzIcons.Lock, stringResource(Res.string.teams_card_privacy))
            }
            AthleteSticker(
                name = state.name,
                photoUrl = state.photo?.url,
                modifier = Modifier.padding(start = metrics.blockGap),
            )
        }
    }
}

/** Figurinha decorativa: foto real do perfil ou iniciais; nunca substituímos uma foto por imagem fictícia. */
@Composable
private fun AthleteSticker(name: String, photoUrl: String?, modifier: Modifier = Modifier) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    val shape = RoundedCornerShape(metrics.grid + metrics.subGrid)
    val initials = name.trim().split(Regex("\\s+")).filter(String::isNotBlank).take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
    Column(
        modifier.width(metrics.avatarSize).height(metrics.avatarSize * 1.15f)
            .rotate(6f)
            .shadow(metrics.subGrid, shape)
            .clip(shape)
            .background(colors.primaryPressed)
            .border(metrics.subGrid / 2, colors.onPrimary, shape)
            .clearAndSetSemantics { semanticsTag = SkillCardTags.Figurine },
    ) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (photoUrl == null) {
                StickerInitials(initials)
            } else {
                GroupRemotePhotoRoot(
                    photoUrl = photoUrl,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, -0.28f),
                ) {
                    StickerInitials(initials)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(metrics.grid * 2.25f).padding(horizontal = metrics.subGrid),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(metrics.subGrid / 2)) {
                Box(Modifier.width(metrics.grid * 4).height(metrics.subGrid / 2).clip(CircleShape).background(colors.accent))
                Box(Modifier.width(metrics.grid * 5).height(metrics.subGrid / 2).clip(CircleShape).background(colors.accent))
                Box(Modifier.width(metrics.grid * 2.75f).height(metrics.subGrid / 2).clip(CircleShape).background(colors.accent))
            }
            Image(
                painterResource(DesignRes.drawable.saqz_volleyball),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.onPrimary),
                modifier = Modifier.size(metrics.grid * 1.75f),
            )
        }
    }
}

@Composable
private fun StickerInitials(initials: String) {
    val colors = SaqzTheme.colors
    Box(
        Modifier.fillMaxSize().background(
            saqzLinearGradient(
                colors = listOf(colors.primary.copy(alpha = 0.25f), colors.surfaceSoft, colors.primary.copy(alpha = 0.25f)),
                webColor = colors.surfaceSoft,
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials,
            color = colors.primary,
            style = SaqzTheme.typography.display.copy(fontSize = 23.sp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SkillRatingsCard(state: SkillCardState, onIntent: (SkillCardIntent) -> Unit) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    SaqzCard(
        modifier = Modifier.testTag(SkillCardTags.Ratings),
        padded = false,
        cornerRadius = metrics.blockRadius,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = metrics.blockGap, vertical = metrics.horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(metrics.grid),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(metrics.grid)) {
                Text(
                    stringResource(Res.string.teams_card_ratings), modifier = Modifier.weight(1f),
                    style = SaqzTheme.typography.subtitle, color = colors.textPrimary,
                )
                if (state.skills == null) SaqzStatusChip(stringResource(Res.string.teams_card_no_rating))
            }
            SupportText(stringResource(Res.string.teams_card_hint))
            SkillRatingRows(state.skills, enabled = !state.saving) { skill, score -> onIntent(SkillCardIntent.Rate(skill, score)) }
            if (state.showGender) {
                SaqzDivider()
                Text(stringResource(Res.string.teams_gender), style = SaqzTheme.typography.subtitle, color = colors.textPrimary)
                SaqzSegmented(
                    options = listOf(stringResource(Res.string.teams_gender_female), stringResource(Res.string.teams_gender_male)),
                    selected = when (state.gender) {
                        AthleteGender.FEMALE -> 0
                        AthleteGender.MALE -> 1
                        null -> -1
                    },
                    onSelect = { onIntent(SkillCardIntent.SelectGender(if (it == 0) AthleteGender.FEMALE else AthleteGender.MALE)) },
                    optionTags = listOf(SkillCardTags.Female, SkillCardTags.Male),
                )
                SupportText(stringResource(Res.string.teams_gender_hint))
            }
        }
    }
}

@Composable
private fun SkillCardContent(state: SkillCardState, onIntent: (SkillCardIntent) -> Unit, modifier: Modifier = Modifier) {
    val metrics = SaqzTheme.metrics
    val colors = SaqzTheme.colors
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            AthleteSummary(state, onIntent)
            Column(
                Modifier.padding(horizontal = metrics.horizontalPadding, vertical = metrics.blockGap),
                verticalArrangement = Arrangement.spacedBy(metrics.blockGap),
            ) {
                if (state.adjustment != 0.0) {
                    SupportText(stringResource(Res.string.teams_card_adjustment, signedTenths(state.adjustment)))
                }
                if (state.updatedBy != null && state.updatedAt != null) {
                    SupportText(stringResource(Res.string.teams_card_updated, state.updatedBy, state.updatedAt))
                }
                if (state.mode == SkillCardMode.Single && state.hadCard) {
                    SaqzTextLink(
                        stringResource(Res.string.teams_card_clear),
                        { onIntent(SkillCardIntent.Clear) },
                        modifier = Modifier.testTag(SkillCardTags.Clear),
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().background(colors.surface).padding(metrics.horizontalPadding),
            verticalArrangement = Arrangement.spacedBy(metrics.subGrid),
        ) {
            if (state.saveFailed) {
                SupportText(stringResource(Res.string.teams_card_save_failed), colors.errorForeground)
            }
            // Na última pessoa da sequência não há "próxima".
            val hasNext = state.mode == SkillCardMode.Sequence && state.position < state.total
            SaqzButton(
                label = stringResource(if (hasNext) Res.string.teams_card_save_next else Res.string.teams_card_save),
                onClick = { onIntent(SkillCardIntent.Save) },
                fullWidth = true,
                loading = state.saving,
                modifier = Modifier.testTag(SkillCardTags.Save),
            )
            when (state.mode) {
                SkillCardMode.Sequence -> SaqzButton(
                    stringResource(Res.string.teams_card_skip), { onIntent(SkillCardIntent.Skip) },
                    variant = SaqzButtonVariant.Secondary,
                    fullWidth = true,
                    enabled = !state.saving,
                    modifier = Modifier.testTag(SkillCardTags.Skip),
                )
                SkillCardMode.Quick -> SaqzButton(
                    stringResource(if (state.guest) Res.string.teams_card_unknown_guest else Res.string.teams_card_unknown_member),
                    { onIntent(SkillCardIntent.Unknown) },
                    variant = SaqzButtonVariant.Secondary,
                    fullWidth = true,
                    enabled = !state.saving,
                    modifier = Modifier.testTag(SkillCardTags.Unknown),
                )
                SkillCardMode.Single -> Unit
            }
        }
    }
}

@Composable
internal fun SupportText(text: String, color: androidx.compose.ui.graphics.Color = SaqzTheme.colors.textSecondary) =
    Text(text, style = SaqzTheme.typography.support, color = color)

private fun AthleteLevel.label(): StringResource = when (this) {
    AthleteLevel.INICIANTE -> Res.string.member_editor_beginner
    AthleteLevel.INTERMEDIARIO -> Res.string.member_editor_intermediate
    AthleteLevel.AVANCADO -> Res.string.member_editor_advanced
}

/** "+0,2" / "−0,3" */
internal fun signedTenths(value: Double): String {
    val tenths = kotlin.math.round(kotlin.math.abs(value) * 10).toInt()
    val sign = if (value > 0) "+" else if (value < 0) "−" else ""
    return "$sign${tenths / 10},${tenths % 10}"
}


@Preview
@Composable
private fun SkillCardPreview() = SaqzTheme {
    SkillCardScreen(
        SkillCardState(
            isLoading = false, mode = SkillCardMode.Sequence, name = "Ana Lima", level = AthleteLevel.INTERMEDIARIO, showGender = true,
            gender = AthleteGender.FEMALE, skills = TeamSkills(2, 4, 2, 5, 4, 3), position = 3, total = 8,
        ),
        {},
        {},
    )
}
