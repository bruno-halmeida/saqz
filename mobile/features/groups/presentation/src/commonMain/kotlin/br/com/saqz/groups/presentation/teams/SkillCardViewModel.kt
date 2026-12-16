package br.com.saqz.groups.presentation.teams

import androidx.lifecycle.viewModelScope
import br.com.saqz.core.common.mvi.MviViewModel
import br.com.saqz.domain.GroupId
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.group.GroupComposition
import br.com.saqz.groups.domain.teams.TeamCardMember
import br.com.saqz.groups.domain.teams.TeamSkills
import br.com.saqz.groups.domain.teams.TeamCardsGateway
import br.com.saqz.groups.presentation.photo.memberPhoto
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** O que a rota da ficha traz: um membro, a sequência de quem está sem ficha ou um convidado pelo nome. */
data class SkillCardTarget(
    val groupId: String,
    val userId: String? = null,
    val guestName: String? = null,
    val hostName: String? = null,
    val guestGender: AthleteGender? = null,
    val mixed: Boolean = false,
    val mode: SkillCardMode = SkillCardMode.Single,
)

/**
 * Ficha do sorteio (SORT-001): seis notas de 1 a 5 e o gênero no grupo misto. A ficha nova começa em 3 (a média); quem
 * avalia mexe só no que foge dela. Na sequência, salvar leva à próxima pessoa sem ficha.
 */
internal class SkillCardViewModel(
    private val target: SkillCardTarget,
    private val gateway: TeamCardsGateway,
) : MviViewModel<SkillCardState, SkillCardIntent, SkillCardEffect>(SkillCardState(mode = target.mode)) {
    private var queue: List<TeamCardMember> = emptyList()
    private var index = 0
    private var originalGender: AthleteGender? = null

    init {
        load()
    }

    override fun handleIntent(intent: SkillCardIntent) {
        val current = state.value
        if (current.isLoading && intent != SkillCardIntent.Retry) return
        when (intent) {
            SkillCardIntent.Retry -> load()
            is SkillCardIntent.Rate -> if (!current.saving) {
                update { it.copy(skills = (it.skills ?: TeamSkills.Average).with(intent.skill, intent.value), saveFailed = false) }
            }
            is SkillCardIntent.SelectGender -> if (!current.saving) update { it.copy(gender = intent.gender) }
            SkillCardIntent.Save -> save(clear = false)
            SkillCardIntent.Clear -> save(clear = true)
            SkillCardIntent.Skip -> next()
            SkillCardIntent.Unknown -> unknown()
        }
    }

    private fun load() {
        if (target.guestName != null) {
            originalGender = target.guestGender
            update {
                SkillCardState(
                    isLoading = false, mode = target.mode, name = target.guestName, guest = true, hostName = target.hostName,
                    showGender = target.mixed, gender = target.guestGender,
                )
            }
            return
        }
        update { SkillCardState(isLoading = true, mode = target.mode) }
        viewModelScope.launch {
            when (val result = gateway.cards(GroupId(target.groupId))) {
                is SaqzResult.Failure -> update { it.copy(isLoading = false, loadFailed = true) }
                is SaqzResult.Success -> {
                    val cards = result.value
                    val mixed = cards.composition == GroupComposition.MIXED
                    queue = when (target.mode) {
                        SkillCardMode.Sequence -> cards.unrated
                        else -> cards.members.filter { it.userId == target.userId }
                    }
                    index = queue.indexOfFirst { it.userId == target.userId }.coerceAtLeast(0)
                    if (queue.isEmpty()) {
                        val sequence = target.mode == SkillCardMode.Sequence
                        update { it.copy(isLoading = false, allDone = sequence, loadFailed = !sequence) }
                    } else {
                        show(queue[index], mixed)
                    }
                }
            }
        }
    }

    private fun show(member: TeamCardMember, mixed: Boolean) {
        originalGender = member.gender
        update {
            SkillCardState(
                isLoading = false,
                mode = target.mode,
                name = member.displayName,
                photo = memberPhoto(target.groupId, member.userId, member.photoTag),
                level = member.level,
                showGender = mixed,
                gender = member.gender,
                skills = member.skills,
                hadCard = member.skills != null,
                adjustment = member.adjustment,
                updatedBy = member.ratedByName,
                updatedAt = member.ratedAt?.let(::dayMonth),
                position = index + 1,
                total = queue.size,
            )
        }
    }

    private fun save(clear: Boolean) {
        val current = state.value
        if (current.saving) return
        update { it.copy(saving = true, saveFailed = false) }
        val gender = current.gender.takeIf { current.showGender && it != originalGender }
        viewModelScope.launch {
            val ok = if (current.guest) {
                val skills = current.skills ?: TeamSkills.Average
                gateway.saveGuestCard(GroupId(target.groupId), current.name, skills, current.gender) is SaqzResult.Success
            } else {
                val member = queue.getOrNull(index) ?: return@launch
                gateway.saveMemberCard(
                    GroupId(target.groupId), member.userId, if (clear) null else current.skills ?: TeamSkills.Average, clear, gender,
                ) is SaqzResult.Success
            }
            if (!ok) {
                update { it.copy(saving = false, saveFailed = true) }
            } else if (target.mode == SkillCardMode.Sequence) {
                next()
            } else {
                emit(SkillCardEffect.Done)
            }
        }
    }

    /** "Não sei"/"Não conheço": volta sem notas; o gênero escolhido agora fica gravado. */
    private fun unknown() {
        val current = state.value
        if (current.saving) return
        val gender = current.gender.takeIf { current.showGender && it != null && it != originalGender }
        if (gender == null) return emit(SkillCardEffect.Done)
        update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            val ok = if (current.guest) {
                gateway.saveGuestCard(GroupId(target.groupId), current.name, null, gender) is SaqzResult.Success
            } else {
                val member = queue.getOrNull(index) ?: return@launch
                gateway.saveMemberCard(GroupId(target.groupId), member.userId, null, false, gender) is SaqzResult.Success
            }
            if (ok) emit(SkillCardEffect.Done) else update { it.copy(saving = false, saveFailed = true) }
        }
    }

    private fun next() {
        if (target.mode != SkillCardMode.Sequence) return
        index++
        val member = queue.getOrNull(index)
        if (member == null) {
            emit(SkillCardEffect.Done)
        } else {
            show(member, state.value.showGender)
        }
    }

    private fun dayMonth(iso: String): String? = runCatching {
        val date = Instant.parse(iso).toLocalDateTime(TimeZone.currentSystemDefault()).date
        "${date.day.toString().padStart(2, '0')}/${(date.month.ordinal + 1).toString().padStart(2, '0')}"
    }.getOrNull()
}
