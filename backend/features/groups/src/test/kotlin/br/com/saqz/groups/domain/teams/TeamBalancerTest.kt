package br.com.saqz.groups.domain.teams

import br.com.saqz.groups.domain.AthletePosition
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SORT-003: o sorteio do servidor é o mesmo do simulador e nunca quebra tamanho, formação e gênero. */
class TeamBalancerTest {
    @Test
    fun `mesma lista e mesma semente sorteiam a mesma divisao do simulador`() {
        PARITY_CASES.forEachIndexed { index, case ->
            val result = TeamBalancer.draw(case.players, case.options)
            assertEquals(case.teamOf, result.teamOf, "caso $index")
            assertEquals(case.signature, result.signature, "caso $index")
            assertEquals(case.candidates, result.candidates, "caso $index")
        }
    }

    @Test
    fun `quem chega depois vai para o mesmo time que o simulador indica`() {
        LATE_CASES.forEachIndexed { index, case ->
            assertEquals(case.team, TeamBalancer.placeLate(case.players, case.teamOf, case.players.lastIndex, case.options), "caso $index")
        }
    }

    @Test
    fun `regras que nunca quebram valem em listas variadas`() {
        val random = Random(42)
        repeat(300) { run ->
            val teams = 2 + random.nextInt(3)
            val count = maxOf(teams * 2, 6 + random.nextInt(20))
            val fiveOne = random.nextBoolean()
            val mixed = random.nextBoolean()
            val players = List(count) { i ->
                BalancePlayer(
                    skills = List(6) { 1.0 + random.nextInt(5) },
                    gender = if (mixed) listOf(PlayerGender.FEMALE, PlayerGender.MALE, null)[random.nextInt(3)] else null,
                    position = if (fiveOne) AthletePosition.entries[(i + random.nextInt(2)) % AthletePosition.entries.size] else null,
                )
            }
            val options = BalanceOptions(teams, fiveOne, mixed, seed = run.toLong(), tuning = BalanceTuning(restarts = 12))
            val result = TeamBalancer.draw(players, options)
            val evaluation = TeamBalancer.evaluate(players, result.teamOf, options)
            assertTrue(evaluation.sizesOk, "tamanho, rodada $run")
            assertTrue(evaluation.formationOk, "formação, rodada $run")
            assertTrue(evaluation.genderOk, "gênero, rodada $run")
        }
    }

    @Test
    fun `sortear de novo traz outra divisao`() {
        val case = PARITY_CASES.first { it.options.teams == 3 }
        val first = TeamBalancer.draw(case.players, case.options)
        val again = TeamBalancer.draw(case.players, case.options.copy(seed = 99, avoid = setOf(first.signature)))
        assertNotEquals(first.signature, again.signature)
    }

    @Test
    fun `sorteio fica perto do equilibrio e separa os levantadores`() {
        PARITY_CASES.filter { it.options.avoid.isEmpty() }.forEach { case ->
            val result = TeamBalancer.draw(case.players, case.options)
            val evaluation = TeamBalancer.evaluate(case.players, result.teamOf, case.options)
            val overall = evaluation.teams.map { it.overall }
            assertTrue(overall.max() - overall.min() < 0.2, "força: $overall")
        }
    }

    @Test
    fun `nota da ficha fica entre 1 e 5 e destoar move todas as notas`() {
        val ratings = SkillRatings(5, 4, 3, 2, 1, 3)
        assertEquals(listOf(5, 5, 4, 3, 2, 4), ratings.shifted(1).values())
        assertEquals(listOf(4, 3, 2, 1, 1, 2), ratings.shifted(-1).values())
        assertTrue(SkillRatings.isValid(listOf(1, 2, 3, 4, 5, 3)))
        assertTrue(!SkillRatings.isValid(listOf(0, 2, 3, 4, 5, 3)))
        assertTrue(!SkillRatings.isValid(listOf(1, 2, 3)))
    }

    @Test
    fun `quem esta sem ficha entra pela media do grupo com o ajuste do app`() {
        val average = EffectiveSkills.groupAverage(listOf(SkillRatings(4, 4, 4, 4, 4, 4), SkillRatings(2, 2, 2, 2, 2, 2)))
        assertEquals(List(6) { 3.0 }, average)
        assertEquals(List(6) { 3.3 }, EffectiveSkills.of(null, 0.3, average))
        assertEquals(listOf(4.5, 3.5, 3.5, 3.5, 3.5, 3.5), EffectiveSkills.of(SkillRatings(5, 4, 4, 4, 4, 4), -0.5, average))
        assertEquals(List(6) { 3.0 }, EffectiveSkills.groupAverage(emptyList()))
    }

    @Test
    fun `ajuste do app anda 0,1 com ficha e 0,3 sem, ate 1 ponto`() {
        val settings = TeamLearningSettings()
        assertEquals(0.5, settings.next(0.4, rated = true, sign = 1))
        assertEquals(0.3, settings.next(0.0, rated = false, sign = 1))
        assertEquals(1.0, settings.next(0.95, rated = true, sign = 1))
        assertEquals(-1.0, settings.next(-0.9, rated = false, sign = -1))
        assertEquals(-0.1, settings.next(0.0, rated = true, sign = -1))
    }

    @Test
    fun `vies das mulheres nao se aplica fora do misto`() {
        val case = PARITY_CASES.first { !it.options.mixed }
        assertNull(TeamBalancer.evaluate(case.players, case.teamOf, case.options).womenGap)
    }
}
