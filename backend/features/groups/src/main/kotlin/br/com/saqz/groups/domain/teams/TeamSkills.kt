package br.com.saqz.groups.domain.teams

import kotlin.math.roundToLong

/** Os seis fundamentos da ficha do sorteio (SORT-001), nesta ordem em todo lugar. */
enum class TeamSkill { ATTACK, DEFENSE, BLOCK, SETTING, PASS, SERVE }

/** Gênero do atleta no grupo (SORT-001): só reparte as mulheres no grupo misto; nunca é deduzido pelo nome. */
enum class PlayerGender { FEMALE, MALE }

/** Notas da ficha, de 1 a 5 (3 = média do grupo), na ordem de [TeamSkill]. */
data class SkillRatings(
    val attack: Int,
    val defense: Int,
    val block: Int,
    val setting: Int,
    val pass: Int,
    val serve: Int,
) {
    init {
        require(values().all { it in MIN..MAX }) { "nota fora de $MIN..$MAX" }
    }

    fun values(): List<Int> = listOf(attack, defense, block, setting, pass, serve)

    /** "Jogou acima/abaixo" (SORT-005): todas as notas sobem ou descem, sem sair de 1 a 5. */
    fun shifted(delta: Int): SkillRatings = of(values().map { (it + delta).coerceIn(MIN, MAX) })

    companion object {
        const val MIN = 1
        const val MAX = 5
        const val COUNT = 6

        fun of(values: List<Int>): SkillRatings {
            require(values.size == COUNT) { "são $COUNT notas" }
            return SkillRatings(values[0], values[1], values[2], values[3], values[4], values[5])
        }

        fun isValid(values: List<Int>): Boolean = values.size == COUNT && values.all { it in MIN..MAX }
    }
}

/** Força usada no sorteio: as notas de quem tem ficha (ou a média do grupo) mais o ajuste do app. */
object EffectiveSkills {
    /** Média do grupo em cada fundamento, só de quem tem ficha; sem nenhuma ficha, 3 (o meio da régua). */
    fun groupAverage(cards: List<SkillRatings>): List<Double> = List(SkillRatings.COUNT) { f ->
        if (cards.isEmpty()) 3.0 else cards.sumOf { it.values()[f].toDouble() } / cards.size
    }

    fun of(ratings: SkillRatings?, adjustment: Double, average: List<Double>): List<Double> =
        List(SkillRatings.COUNT) { f -> (ratings?.values()?.get(f)?.toDouble() ?: average[f]) + adjustment }

    /** Força de uma pessoa ou de um time: a média das seis notas efetivas. */
    fun overall(skills: List<Double>): Double = skills.sum() / skills.size

    /** Arredonda para 2 casas, como a força aparece no app. */
    fun rounded(value: Double): Double = (value * 100).roundToLong() / 100.0
}

/**
 * Aprendizado depois do jogo (SORT-005). O passo e o limite vêm da configuração do servidor (sem flag): 0,1 por jogo
 * para quem tem ficha, 0,3 para quem está sem, nunca mais de 1 ponto de distância das notas dadas por pessoa.
 */
data class TeamLearningSettings(
    val ratedStep: Double = 0.1,
    val unratedStep: Double = 0.3,
    val maxAdjustment: Double = 1.0,
) {
    init {
        require(ratedStep in 0.0..1.0 && unratedStep in 0.0..1.0 && maxAdjustment in 0.0..1.0)
    }

    /** Próximo ajuste de quem estava no time mais forte ([sign] = 1) ou no mais fraco ([sign] = -1). */
    fun next(current: Double, rated: Boolean, sign: Int): Double {
        val step = if (rated) ratedStep else unratedStep
        val moved = ((current + sign * step) * 10).roundToLong() / 10.0
        return moved.coerceIn(-maxAdjustment, maxAdjustment)
    }
}
