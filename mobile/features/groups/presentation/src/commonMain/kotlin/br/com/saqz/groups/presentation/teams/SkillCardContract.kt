package br.com.saqz.groups.presentation.teams

import androidx.compose.runtime.Immutable
import br.com.saqz.groups.domain.athlete.AthleteGender
import br.com.saqz.groups.domain.athlete.AthleteLevel
import br.com.saqz.groups.domain.teams.TeamSkill
import br.com.saqz.groups.domain.teams.TeamSkills
import br.com.saqz.groups.presentation.photo.MemberPhoto

/** De onde a ficha foi aberta: decide os botões e para onde vai depois de salvar. */
enum class SkillCardMode {
    /** Do editor do membro: salvar e voltar. */
    Single,

    /** "Avaliar" da lista de membros: uma a uma, só quem está sem ficha. */
    Sequence,

    /** Sem ficha na hora do sorteio ou no pós-jogo: salvar, ou "Não sei"/"Não conheço" sem gravar notas. */
    Quick,
}

@Immutable
data class SkillCardState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val mode: SkillCardMode = SkillCardMode.Single,
    val name: String = "",
    val guest: Boolean = false,
    val photo: MemberPhoto? = null,
    val hostName: String? = null,
    val level: AthleteLevel? = null,
    /** Grupo misto: o gênero aparece para quem avalia completar. */
    val showGender: Boolean = false,
    val gender: AthleteGender? = null,
    /** Nulo = sem ficha; o primeiro toque cria a ficha com 3 em tudo. */
    val skills: TeamSkills? = null,
    /** Já tinha ficha ao abrir: "Deixar sem ficha" aparece. */
    val hadCard: Boolean = false,
    val adjustment: Double = 0.0,
    val updatedBy: String? = null,
    /** "12/12" */
    val updatedAt: String? = null,
    /** Na sequência: posição de quem está na tela e o total de quem estava sem ficha. */
    val position: Int = 0,
    val total: Int = 0,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    /** Sequência sem ninguém sem ficha. */
    val allDone: Boolean = false,
)

sealed interface SkillCardIntent {
    data object Retry : SkillCardIntent

    data class Rate(val skill: TeamSkill, val value: Int) : SkillCardIntent

    data class SelectGender(val gender: AthleteGender) : SkillCardIntent

    data object Save : SkillCardIntent

    /** Sequência: passa para a próxima sem gravar. */
    data object Skip : SkillCardIntent

    /** "Não sei" / "Não conheço": não grava notas (o gênero escolhido, sim). */
    data object Unknown : SkillCardIntent

    /** "Deixar sem ficha": apaga as notas. */
    data object Clear : SkillCardIntent
}

sealed interface SkillCardEffect {
    data object Done : SkillCardEffect
}
