package br.com.saqz.groups.domain.teams

import br.com.saqz.groups.domain.AthletePosition

/** Quem entra no sorteio, já com as notas efetivas (na ordem de [TeamSkill]). */
data class BalancePlayer(
    val skills: List<Double>,
    val gender: PlayerGender? = null,
    val position: AthletePosition? = null,
) {
    init {
        require(skills.size == SkillRatings.COUNT)
    }
}

/** Folgas de cada regra de melhor esforço; a regra de cima tem a folga menor (SORT-003). */
data class BalanceTuning(
    /** Regra 4: diferença da média geral por jogador, na régua de 1 a 5. */
    val strengthStep: Double = 0.10,
    /** Regra 5: pontos que faltam ao melhor levantador de um time. */
    val setterStep: Double = 0.5,
    /** Regra 6: diferença da média de um fundamento. */
    val skillStep: Double = 0.33,
    /** Regra 7: quanto as mulheres do time com uma a mais devem ficar acima; é só um viés leve. */
    val womenMargin: Double = 0.25,
    val womenWeight: Double = 0.25,
    /** Regra 8: divisões até esta distância da melhor entram no acaso... */
    val tolerance: Double = 0.7,
    /** ...e, com poucas assim, as 6 melhores até a folga máxima. */
    val minCandidates: Int = 6,
    val maxTolerance: Double = 2.0,
    /** Pontos de partida da busca. */
    val restarts: Int = 200,
)

data class BalanceOptions(
    val teams: Int,
    val fiveOne: Boolean,
    val mixed: Boolean,
    /** Semente de 32 bits: a mesma semente refaz o mesmo sorteio (no servidor e no simulador). */
    val seed: Long,
    /** Divisões já sorteadas para este jogo ([TeamBalancer.signature]): "sortear de novo" traz outra. */
    val avoid: Set<String> = emptySet(),
    val tuning: BalanceTuning = BalanceTuning(),
)

data class BalanceResult(
    /** Time (0 a teams-1) de cada jogador, na ordem da lista. */
    val teamOf: List<Int>,
    val seed: Long,
    val signature: String,
    /** Quantas divisões quase iguais havia para o acaso escolher. */
    val candidates: Int,
    val cost: Double,
)

/** Números de um time para a tela do organizador e para conferir as regras. */
data class BalanceTeamStats(
    val size: Int,
    val women: Int,
    val overall: Double,
    val skills: List<Double>,
    /** Índice do melhor levantador do time (entre os que contam para a regra 5); -1 sem nenhum. */
    val bestSetter: Int,
)

data class BalanceEvaluation(
    val teams: List<BalanceTeamStats>,
    val cost: Double,
    val sizesOk: Boolean,
    val formationOk: Boolean,
    val genderOk: Boolean,
    val settersOk: Boolean,
    /** Regra 7: diferença entre as mulheres dos times com uma a mais e as dos outros; nulo quando não se aplica. */
    val womenGap: Double?,
)

/**
 * Sorteio de times equilibrados (SORT-003). Porte fiel de `design/sorteio-de-times/simulador/sorteio.js`: mesma semente,
 * mesma divisão. Regras que nunca quebram: tamanho (diferença máxima de 1), formação no 5-1 (cada posição repartida) e
 * gênero no misto (mulheres e homens repartidos). Melhor esforço, a de cima pesando mais: força, levantadores separados,
 * cada fundamento, viés das mulheres e, por último, o acaso entre as divisões quase iguais.
 */
object TeamBalancer {
    private const val SETTING = 3
    private const val MAX_KEPT = 4000
    private const val SEEDS = 40
    private const val NONE = "-"
    private const val ANY = "*"
    private const val FEMALE = "F"

    fun draw(players: List<BalancePlayer>, options: BalanceOptions): BalanceResult {
        val teams = options.teams
        require(teams >= 2) { "são pelo menos 2 times" }
        require(players.size >= teams) { "há menos participantes do que times" }
        val tuning = options.tuning
        val seed = options.seed and 0xFFFFFFFFL
        val rand = SeededRandom(seed)
        val ctx = Context.of(players, options.fiveOne, options.mixed, teams, tuning)

        val found = HashMap<String, Entry>()
        val order = ArrayList<String>()
        fun keep(state: State, value: Double) {
            if (order.size >= MAX_KEPT) return
            val key = signature(state.teamOf, teams)
            if (found.containsKey(key)) return
            val gap = womenGap(ctx, state)
            found[key] = Entry(state.teamOf.copyOf(), value, key, missingSetter(ctx, state) < 1e-9, gap == null || gap > 0)
            order.add(key)
        }

        var best = Double.POSITIVE_INFINITY
        repeat(tuning.restarts) {
            val state = State.of(ctx, initialDivision(ctx.posClass, ctx.genClass, teams, rand))
            val value = improve(ctx, state, rand)
            if (value < best) best = value
            keep(state, value)
        }

        // Regra 8: junta as divisões a uma troca de distância das melhores que também ficam dentro da folga máxima.
        val wide = best + tuning.maxTolerance
        val seeds = order.map { found.getValue(it) }.filter { it.cost <= wide }.sortedWith(BY_COST).take(SEEDS)
        seeds.forEach { entry ->
            val state = State.of(ctx, entry.teamOf)
            for (i in 0 until ctx.count) {
                for (j in i + 1 until ctx.count) {
                    if (state.teamOf[i] == state.teamOf[j] || !swapAllowed(ctx, state, i, j)) continue
                    applySwap(ctx, state, i, j)
                    val value = cost(ctx, state)
                    if (value <= wide) keep(state, value)
                    applySwap(ctx, state, i, j)
                }
            }
        }

        val ranked = order.map { found.getValue(it) }.filter { it.cost <= wide }.sortedWith(BY_COST)
        var candidates = ranked.filter { it.cost <= best + tuning.tolerance }
        if (candidates.size < tuning.minCandidates) candidates = ranked.take(tuning.minCandidates)
        // O acaso vem depois das outras regras: entre as quase iguais ficam as que separam os levantadores (regra 5) e,
        // dessas, as que dão mulheres mais fortes ao time com uma a mais (regra 7), quando existem.
        val preferred = prefer(prefer(candidates) { it.settersOk }) { it.womenOk }
        fun fresh(list: List<Entry>) = list.filter { it.key !in options.avoid }
        // Sortear de novo pede outra divisão: uma nova das preferidas; sem nenhuma, uma nova das quase iguais.
        var choices = fresh(preferred)
        if (choices.isEmpty()) choices = fresh(candidates)
        if (choices.isEmpty()) choices = preferred
        val chosen = choices[(rand.next() * choices.size).toInt()]
        return BalanceResult(chosen.teamOf.toList(), seed, chosen.key, candidates.size, chosen.cost)
    }

    /**
     * Quem chegou depois do sorteio entra num dos times menores, sem mexer em ninguém: o que respeita as regras que nunca
     * quebram (com o total novo) e deixa a divisão mais equilibrada; se nenhum respeitar, o de menor custo entre os menores.
     * [teamOf] traz -1 em [newIndex].
     */
    fun placeLate(players: List<BalancePlayer>, teamOf: List<Int>, newIndex: Int, options: BalanceOptions): Int {
        val teams = options.teams
        val ctx = Context.of(players, options.fiveOne, options.mixed, teams, options.tuning)
        val size = IntArray(teams)
        teamOf.forEachIndexed { i, t -> if (i != newIndex && t >= 0) size[t]++ }
        val smallest = size.min()
        var bestTeam = -1
        var bestCost = 0.0
        var bestHard = false
        for (t in 0 until teams) {
            if (size[t] != smallest) continue
            val trial = teamOf.toIntArray()
            trial[newIndex] = t
            val state = State.of(ctx, trial)
            val hard = hardOk(ctx, state)
            val value = cost(ctx, state)
            if (bestTeam < 0 || (hard && !bestHard) || (hard == bestHard && value < bestCost - 1e-9)) {
                bestTeam = t
                bestCost = value
                bestHard = hard
            }
        }
        return bestTeam
    }

    /** Medidas de uma divisão (serve também depois de uma troca à mão). */
    fun evaluate(players: List<BalancePlayer>, teamOf: List<Int>, options: BalanceOptions): BalanceEvaluation {
        val ctx = Context.of(players, options.fiveOne, options.mixed, options.teams, options.tuning)
        val state = State.of(ctx, teamOf.toIntArray())
        val stats = (0 until ctx.teams).map { t ->
            val skills = state.sum[t].map { if (state.size[t] == 0) 0.0 else it / state.size[t] }
            var setter = -1
            for (i in 0 until ctx.count) {
                if (state.teamOf[i] != t || !ctx.inPool[i]) continue
                if (setter == -1 || ctx.skills[i][SETTING] > ctx.skills[setter][SETTING]) setter = i
            }
            BalanceTeamStats(state.size[t], state.gen[t][FEMALE] ?: 0, skills.sum() / skills.size, skills, setter)
        }
        val sizes = stats.map { it.size }
        val gap = womenGap(ctx, state)
        return BalanceEvaluation(
            teams = stats,
            cost = cost(ctx, state),
            sizesOk = sizes.max() - sizes.min() <= 1,
            formationOk = within(ctx, ctx.posBounds) { state.pos[it] },
            genderOk = within(ctx, ctx.genBounds) { state.gen[it] },
            settersOk = missingSetter(ctx, state) < 1e-9,
            womenGap = gap,
        )
    }

    /** Identidade de uma divisão, sem depender do número de cada time: os índices de cada time, ordenados. */
    fun signature(teamOf: IntArray, teams: Int): String {
        val groups = List(teams) { ArrayList<Int>() }
        teamOf.forEachIndexed { i, t -> groups[t].add(i) }
        return groups.map { it.joinToString(".") }.sorted().joinToString("|")
    }

    /**
     * Divisão inicial que cumpre as três regras que nunca quebram. Cada participante é uma aresta entre a sua classe de
     * posição e a sua classe de gênero; pintar as arestas de um grafo bipartido com K cores de modo que, em cada vértice,
     * as cores apareçam com diferença de no máximo 1 é sempre possível (de Werra, 1971): parte-se cada vértice em blocos
     * de até K arestas e pinta-se sem repetir cor no bloco (König). Depois os tamanhos são acertados invertendo caminhos
     * alternados de duas cores.
     */
    internal fun initialDivision(classA: List<String>, classB: List<String>, teams: Int, rand: SeededRandom): IntArray {
        val count = classA.size
        var vertexCount = 0

        fun blocksOf(classes: List<String>): IntArray {
            val byClass = HashMap<String, MutableList<Int>>()
            val names = ArrayList<String>()
            shuffled(count, rand).forEach { i ->
                val name = classes[i]
                byClass.getOrPut(name) { names.add(name); ArrayList() }.add(i)
            }
            val block = IntArray(count)
            names.forEach { name ->
                val members = byClass.getValue(name)
                members.forEachIndexed { k, i -> block[i] = vertexCount + k / teams }
                vertexCount += (members.size + teams - 1) / teams
            }
            return block
        }

        val endA = blocksOf(classA)
        val endB = blocksOf(classB)
        val color = IntArray(count) { -1 }
        val at = Array(vertexCount) { IntArray(teams) { -1 } }

        fun freeColor(vertex: Int): Int {
            val start = (rand.next() * teams).toInt()
            for (k in 0 until teams) {
                val c = (start + k) % teams
                if (at[vertex][c] == -1) return c
            }
            error("bloco sem cor livre")
        }

        // Caminho que sai de [vertex] alternando as cores [first] e [second].
        fun alternatingPath(vertex: Int, first: Int, second: Int): List<Int> {
            val path = ArrayList<Int>()
            var current = vertex
            var c = first
            while (true) {
                val edge = at[current][c]
                if (edge == -1) return path
                path.add(edge)
                current = if (endA[edge] == current) endB[edge] else endA[edge]
                c = if (c == first) second else first
            }
        }

        fun invert(path: List<Int>, first: Int, second: Int) {
            path.forEach { edge -> at[endA[edge]][color[edge]] = -1; at[endB[edge]][color[edge]] = -1 }
            path.forEach { edge ->
                color[edge] = if (color[edge] == first) second else first
                at[endA[edge]][color[edge]] = edge
                at[endB[edge]][color[edge]] = edge
            }
        }

        shuffled(count, rand).forEach { edge ->
            val a = freeColor(endA[edge])
            if (at[endB[edge]][a] != -1) {
                // `a` está livre de um lado e ocupada do outro: troca `a` e `b` no caminho que sai do lado ocupado.
                val b = freeColor(endB[edge])
                invert(alternatingPath(endB[edge], a, b), a, b)
            }
            color[edge] = a
            at[endA[edge]][a] = edge
            at[endB[edge]][a] = edge
        }

        val size = IntArray(teams)
        color.forEach { size[it]++ }
        while (true) {
            var big = 0
            var small = 0
            for (c in 1 until teams) {
                if (size[c] > size[big]) big = c
                if (size[c] < size[small]) small = c
            }
            if (size[big] - size[small] <= 1) break
            var moved = false
            var vertex = 0
            while (vertex < vertexCount && !moved) {
                if (at[vertex][big] != -1 && at[vertex][small] == -1) {
                    val path = alternatingPath(vertex, big, small)
                    if (path.size % 2 == 1) { // começa e termina na cor do time maior: um participante a mais dela
                        invert(path, big, small)
                        size[big]--
                        size[small]++
                        moved = true
                    }
                }
                vertex++
            }
            check(moved) { "não foi possível igualar os tamanhos" }
        }
        return color
    }

    private fun shuffled(count: Int, rand: SeededRandom): IntArray {
        val order = IntArray(count) { it }
        for (k in count - 1 downTo 1) {
            val j = (rand.next() * (k + 1)).toInt()
            val tmp = order[k]
            order[k] = order[j]
            order[j] = tmp
        }
        return order
    }

    /** Melhora a divisão trocando dois participantes de cada vez, até nenhuma troca ajudar. */
    private fun improve(ctx: Context, state: State, rand: SeededRandom): Double {
        var current = cost(ctx, state)
        val pairs = ArrayList<IntArray>()
        for (i in 0 until ctx.count) for (j in i + 1 until ctx.count) pairs.add(intArrayOf(i, j))
        var better = true
        while (better) {
            better = false
            val order = shuffled(pairs.size, rand)
            for (k in order.indices) {
                val a = pairs[order[k]][0]
                val b = pairs[order[k]][1]
                if (state.teamOf[a] == state.teamOf[b] || !swapAllowed(ctx, state, a, b)) continue
                applySwap(ctx, state, a, b)
                val next = cost(ctx, state)
                if (next < current - 1e-9) {
                    current = next
                    better = true
                } else {
                    applySwap(ctx, state, a, b)
                }
            }
        }
        return current
    }

    private fun withinBounds(bounds: Map<String, IntArray>, counts: Map<String, Int>, name: String, delta: Int): Boolean {
        val limit = bounds[name] ?: return true
        val after = (counts[name] ?: 0) + delta
        return after >= limit[0] && after <= limit[1]
    }

    /** Uma troca só vale se as regras que nunca quebram continuarem inteiras (o tamanho não muda numa troca). */
    private fun swapAllowed(ctx: Context, state: State, i: Int, j: Int): Boolean {
        val s = state.teamOf[i]
        val u = state.teamOf[j]
        val p = ctx.posClass[i]
        val q = ctx.posClass[j]
        if (p != q) {
            if (!withinBounds(ctx.posBounds, state.pos[s], p, -1) || !withinBounds(ctx.posBounds, state.pos[u], p, 1)) return false
            if (!withinBounds(ctx.posBounds, state.pos[u], q, -1) || !withinBounds(ctx.posBounds, state.pos[s], q, 1)) return false
        }
        val g = ctx.genClass[i]
        val h = ctx.genClass[j]
        if (g != h) {
            if (!withinBounds(ctx.genBounds, state.gen[s], g, -1) || !withinBounds(ctx.genBounds, state.gen[u], g, 1)) return false
            if (!withinBounds(ctx.genBounds, state.gen[u], h, -1) || !withinBounds(ctx.genBounds, state.gen[s], h, 1)) return false
        }
        return true
    }

    /** Troca dois participantes de time; chamar de novo com os mesmos dois desfaz. */
    private fun applySwap(ctx: Context, state: State, i: Int, j: Int) {
        val s = state.teamOf[i]
        val u = state.teamOf[j]
        state.add(ctx, i, s, -1)
        state.add(ctx, j, u, -1)
        state.teamOf[i] = u
        state.teamOf[j] = s
        state.add(ctx, i, u, 1)
        state.add(ctx, j, s, 1)
        state.best[s] = state.bestSetter(ctx, s)
        state.best[u] = state.bestSetter(ctx, u)
    }

    /** Regra 7: quanto as mulheres dos times com uma a mais estão acima das dos outros (nulo se não se aplica). */
    private fun womenGap(ctx: Context, state: State): Double? {
        if (!ctx.mixed) return null
        var most = 0
        var least = Int.MAX_VALUE
        for (t in 0 until ctx.teams) {
            val n = state.gen[t][FEMALE] ?: 0
            if (n > most) most = n
            if (n < least) least = n
        }
        if (most == least || least == 0) return null
        var high = 0.0
        var highTeams = 0
        var low = 0.0
        var lowTeams = 0
        for (u in 0 until ctx.teams) {
            val women = state.gen[u][FEMALE] ?: 0
            if (women == most) {
                high += state.womenSum[u] / women
                highTeams++
            } else {
                low += state.womenSum[u] / women
                lowTeams++
            }
        }
        return high / highTeams - low / lowTeams
    }

    private fun missingSetter(ctx: Context, state: State): Double {
        var missing = 0.0
        for (t in 0 until ctx.teams) if (state.best[t] < ctx.setterLevel) missing += ctx.setterLevel - state.best[t]
        return missing
    }

    private fun cost(ctx: Context, state: State): Double {
        val tuning = ctx.tuning
        var strength = 0.0
        var skill = 0.0
        var missing = 0.0
        for (t in 0 until ctx.teams) {
            // Time vazio só acontece depois de tirar gente à mão; no sorteio todo time tem pelo menos 2.
            if (state.size[t] == 0) continue
            var total = 0.0
            for (f in 0 until SkillRatings.COUNT) {
                val mean = state.sum[t][f] / state.size[t]
                total += mean
                skill += (mean - ctx.mean[f]) * (mean - ctx.mean[f])
            }
            strength += (total / 6 - ctx.meanOverall) * (total / 6 - ctx.meanOverall)
            if (state.best[t] < ctx.setterLevel) missing += ctx.setterLevel - state.best[t]
        }
        val gap = womenGap(ctx, state)
        val women = if (gap == null) 0.0 else ((tuning.womenMargin - gap) / (2 * tuning.womenMargin)).coerceIn(0.0, 1.0)
        return 2 * strength / (tuning.strengthStep * tuning.strengthStep) +
            (missing / tuning.setterStep) * (missing / tuning.setterStep) +
            2 * skill / (6 * tuning.skillStep * tuning.skillStep) +
            tuning.womenWeight * women
    }

    private fun hardOk(ctx: Context, state: State): Boolean =
        within(ctx, ctx.posBounds) { state.pos[it] } && within(ctx, ctx.genBounds) { state.gen[it] }

    private fun within(ctx: Context, bounds: Map<String, IntArray>, pick: (Int) -> Map<String, Int>): Boolean =
        bounds.all { (name, limit) -> (0 until ctx.teams).all { t -> (pick(t)[name] ?: 0) in limit[0]..limit[1] } }

    private fun prefer(list: List<Entry>, flag: (Entry) -> Boolean): List<Entry> {
        val kept = list.filter(flag)
        return kept.ifEmpty { list }
    }

    private val BY_COST = Comparator<Entry> { a, b ->
        val byCost = a.cost.compareTo(b.cost)
        if (a.cost - b.cost != 0.0) byCost else a.key.compareTo(b.key)
    }

    private class Entry(val teamOf: IntArray, val cost: Double, val key: String, val settersOk: Boolean, val womenOk: Boolean)

    /** Tudo o que não muda de uma divisão para outra. */
    private class Context(
        val teams: Int,
        val count: Int,
        val skills: List<List<Double>>,
        val overall: DoubleArray,
        val posClass: List<String>,
        val genClass: List<String>,
        val posBounds: Map<String, IntArray>,
        val genBounds: Map<String, IntArray>,
        val inPool: BooleanArray,
        val setterLevel: Double,
        val mean: DoubleArray,
        val meanOverall: Double,
        val mixed: Boolean,
        val tuning: BalanceTuning,
    ) {
        companion object {
            fun of(players: List<BalancePlayer>, fiveOne: Boolean, mixed: Boolean, teams: Int, tuning: BalanceTuning): Context {
                val count = players.size
                val skills = players.map { it.skills }
                val overall = DoubleArray(count) { i -> skills[i].let { s -> (s[0] + s[1] + s[2] + s[3] + s[4] + s[5]) / 6 } }
                val posClass = players.map { if (fiveOne) it.position?.name ?: NONE else ANY }
                val genClass = players.map { if (mixed) it.gender?.let { g -> if (g == PlayerGender.FEMALE) FEMALE else "M" } ?: NONE else ANY }

                fun bounds(classes: List<String>): Map<String, IntArray> {
                    val total = LinkedHashMap<String, Int>()
                    classes.forEach { total[it] = (total[it] ?: 0) + 1 }
                    // Quem está sem posição ou sem gênero informado não entra na regra: só as notas contam.
                    return total.filterKeys { it != ANY && it != NONE }
                        .mapValues { (_, n) -> intArrayOf(n / teams, (n + teams - 1) / teams) }
                }

                // Regra 5. No 5-1 valem os levantadores da lista do jogo, se houver um para cada time; senão, todo mundo.
                val setters = if (fiveOne) players.indices.filter { players[it].position == AthletePosition.LEVANTADOR } else emptyList()
                val pool = if (setters.size >= teams) setters else players.indices.toList()
                val inPool = BooleanArray(count)
                pool.forEach { inPool[it] = true }
                val ranked = pool.map { skills[it][SETTING] }.sortedDescending()
                val setterLevel = ranked.getOrElse(teams - 1) { 0.0 }

                val mean = DoubleArray(SkillRatings.COUNT)
                skills.forEach { s -> for (f in 0 until SkillRatings.COUNT) mean[f] += s[f] / count }
                val meanOverall = (mean[0] + mean[1] + mean[2] + mean[3] + mean[4] + mean[5]) / 6
                return Context(
                    teams, count, skills, overall, posClass, genClass, bounds(posClass), bounds(genClass), inPool,
                    setterLevel, mean, meanOverall, mixed, tuning,
                )
            }
        }
    }

    private class State(
        val teamOf: IntArray,
        val size: IntArray,
        val sum: Array<DoubleArray>,
        val pos: Array<HashMap<String, Int>>,
        val gen: Array<HashMap<String, Int>>,
        val womenSum: DoubleArray,
        val best: DoubleArray,
    ) {
        fun add(ctx: Context, i: Int, team: Int, sign: Int) {
            size[team] += sign
            for (f in 0 until SkillRatings.COUNT) sum[team][f] += sign * ctx.skills[i][f]
            pos[team][ctx.posClass[i]] = (pos[team][ctx.posClass[i]] ?: 0) + sign
            gen[team][ctx.genClass[i]] = (gen[team][ctx.genClass[i]] ?: 0) + sign
            if (ctx.genClass[i] == FEMALE) womenSum[team] += sign * ctx.overall[i]
        }

        fun bestSetter(ctx: Context, team: Int): Double {
            var best = 0.0
            for (i in 0 until ctx.count) {
                if (teamOf[i] == team && ctx.inPool[i] && ctx.skills[i][SETTING] > best) best = ctx.skills[i][SETTING]
            }
            return best
        }

        companion object {
            fun of(ctx: Context, teamOf: IntArray): State {
                val state = State(
                    teamOf.copyOf(), IntArray(ctx.teams), Array(ctx.teams) { DoubleArray(SkillRatings.COUNT) },
                    Array(ctx.teams) { HashMap() }, Array(ctx.teams) { HashMap() }, DoubleArray(ctx.teams), DoubleArray(ctx.teams),
                )
                for (i in 0 until ctx.count) state.add(ctx, i, state.teamOf[i], 1)
                for (u in 0 until ctx.teams) state.best[u] = state.bestSetter(ctx, u)
                return state
            }
        }
    }
}

/** Acaso com semente (mulberry32, o mesmo do simulador): a mesma semente refaz o mesmo sorteio. */
class SeededRandom(seed: Long) {
    private var a: Int = seed.toInt()

    fun next(): Double {
        a += 0x6D2B79F5
        var t = a
        t = (t xor (t ushr 15)) * (t or 1)
        t = t xor (t + (t xor (t ushr 7)) * (t or 61))
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
    }
}
