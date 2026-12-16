/*
 * Sorteio de times equilibrados: lógica de referência do simulador.
 * A versão do servidor (Kotlin) segue esta, regra por regra. Sem dependências; roda no navegador e no Node.
 *
 * Regras que nunca quebram:
 *   1. tamanho dos times com diferença de no máximo 1;
 *   2. grupo 5-1: cada posição repartida entre os times, diferença de no máximo 1 por posição;
 *   3. grupo misto: mulheres repartidas (e homens também), diferença de no máximo 1 por time.
 * Regras de melhor esforço, a de cima pesando mais:
 *   4. força parecida (média geral por jogador);
 *   5. melhores levantadores separados, um em cada time;
 *   6. cada fundamento parecido entre os times;
 *   7. grupo misto: o time com uma mulher a mais fica com mulheres mais fortes (viés leve);
 *   8. acaso entre as divisões quase iguais.
 */
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.Sorteio = factory();
}(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  var SKILLS = ['ataque', 'defesa', 'bloqueio', 'levantamento', 'passe', 'saque'];
  var SETTING = 3;
  var SETTER = 'LEVANTADOR';
  var POSITIONS = ['LEVANTADOR', 'PONTA', 'CENTRAL', 'OPOSTO', 'LIBERO'];

  /* Folgas: quanto de diferença já pesa em cada regra de melhor esforço. A regra de cima tem a folga menor. */
  var TUNING = {
    strengthStep: 0.10, // regra 4: diferença da média geral por jogador, na régua de 1 a 5
    setterStep: 0.5,    // regra 5: pontos que faltam ao melhor levantador de um time
    skillStep: 0.33,    // regra 6: diferença da média de um fundamento
    womenMargin: 0.25,  // regra 7: quanto as mulheres do time com uma a mais devem ficar acima
    womenWeight: 0.25,  // regra 7 é só um viés leve
    tolerance: 0.7,     // regra 8: divisões até esta distância da melhor entram no acaso
    minCandidates: 6,   // regra 8: com poucas divisões assim, entram as 6 melhores...
    maxTolerance: 2.0,  // ...desde que fiquem até esta distância da melhor
    restarts: 200       // pontos de partida da busca
  };

  /* Aprendizado depois do jogo (passo por jogo e limite em volta das notas dadas por pessoa). */
  var LEARNING = { ratedStep: 0.1, unratedStep: 0.3, maxAdjustment: 1.0 };

  /* Acaso com semente: a mesma semente refaz o mesmo sorteio. */
  function seededRandom(seed) {
    var a = seed >>> 0;
    return function () {
      a = (a + 0x6D2B79F5) >>> 0;
      var t = a;
      t = Math.imul(t ^ (t >>> 15), t | 1);
      t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  function shuffled(count, rand) {
    var order = [];
    for (var i = 0; i < count; i++) order.push(i);
    for (var k = count - 1; k > 0; k--) {
      var j = Math.floor(rand() * (k + 1));
      var tmp = order[k]; order[k] = order[j]; order[j] = tmp;
    }
    return order;
  }

  /* Média do grupo em cada fundamento, só de quem tem nota. Sem nota nenhuma, vale 3 (o meio da régua). */
  function groupAverage(athletes) {
    var sum = [0, 0, 0, 0, 0, 0];
    var count = [0, 0, 0, 0, 0, 0];
    athletes.forEach(function (athlete) {
      if (!athlete.skills) return;
      for (var f = 0; f < 6; f++) {
        if (typeof athlete.skills[f] === 'number') { sum[f] += athlete.skills[f]; count[f]++; }
      }
    });
    return sum.map(function (s, f) { return count[f] ? s / count[f] : 3; });
  }

  /* Quem está sem ficha entra pela média do grupo; o ajuste do app soma em todos os fundamentos. */
  function effectiveSkills(athlete, average) {
    var out = [];
    var adjustment = athlete.adjustment || 0;
    for (var f = 0; f < 6; f++) {
      var value = athlete.skills ? athlete.skills[f] : null;
      out.push((typeof value === 'number' ? value : average[f]) + adjustment);
    }
    return out;
  }

  /*
   * Divisão inicial que cumpre as três regras que nunca quebram.
   * Cada participante é uma aresta entre a sua classe de posição e a sua classe de gênero. Pintar as arestas de um grafo
   * bipartido com K cores de modo que, em cada vértice, as cores apareçam com diferença de no máximo 1 é sempre
   * possível (de Werra, 1971): parte-se cada vértice em blocos de até K arestas e pinta-se sem repetir cor no bloco
   * (König). Depois os tamanhos dos times são acertados invertendo caminhos alternados de duas cores.
   */
  function initialDivision(classA, classB, teams, rand) {
    var count = classA.length;
    var vertexCount = 0;

    function blocksOf(classes) {
      var byClass = {};
      var names = [];
      shuffled(count, rand).forEach(function (i) {
        var name = classes[i];
        if (!byClass[name]) { byClass[name] = []; names.push(name); }
        byClass[name].push(i);
      });
      var block = new Array(count);
      names.forEach(function (name) {
        byClass[name].forEach(function (i, k) { block[i] = vertexCount + Math.floor(k / teams); });
        vertexCount += Math.ceil(byClass[name].length / teams);
      });
      return block;
    }

    var endA = blocksOf(classA);
    var endB = blocksOf(classB);
    var color = new Array(count).fill(-1);
    var at = [];
    for (var v = 0; v < vertexCount; v++) at.push(new Array(teams).fill(-1));

    function freeColor(vertex) {
      var start = Math.floor(rand() * teams);
      for (var k = 0; k < teams; k++) {
        var c = (start + k) % teams;
        if (at[vertex][c] === -1) return c;
      }
      throw new Error('bloco sem cor livre');
    }

    /* Caminho que sai de `vertex` alternando as cores `first` e `second`. */
    function alternatingPath(vertex, first, second) {
      var path = [];
      var current = vertex;
      var c = first;
      for (;;) {
        var edge = at[current][c];
        if (edge === -1) return path;
        path.push(edge);
        current = endA[edge] === current ? endB[edge] : endA[edge];
        c = c === first ? second : first;
      }
    }

    function invert(path, first, second) {
      path.forEach(function (edge) { at[endA[edge]][color[edge]] = -1; at[endB[edge]][color[edge]] = -1; });
      path.forEach(function (edge) {
        color[edge] = color[edge] === first ? second : first;
        at[endA[edge]][color[edge]] = edge;
        at[endB[edge]][color[edge]] = edge;
      });
    }

    shuffled(count, rand).forEach(function (edge) {
      var a = freeColor(endA[edge]);
      if (at[endB[edge]][a] !== -1) {
        // `a` está livre de um lado e ocupada do outro: troca `a` e `b` no caminho que sai do lado ocupado.
        var b = freeColor(endB[edge]);
        invert(alternatingPath(endB[edge], a, b), a, b);
      }
      color[edge] = a;
      at[endA[edge]][a] = edge;
      at[endB[edge]][a] = edge;
    });

    var size = new Array(teams).fill(0);
    color.forEach(function (c) { size[c]++; });
    for (;;) {
      var big = 0;
      var small = 0;
      for (var c = 1; c < teams; c++) {
        if (size[c] > size[big]) big = c;
        if (size[c] < size[small]) small = c;
      }
      if (size[big] - size[small] <= 1) break;
      var moved = false;
      for (var vertex = 0; vertex < vertexCount && !moved; vertex++) {
        if (at[vertex][big] === -1 || at[vertex][small] !== -1) continue;
        var path = alternatingPath(vertex, big, small);
        if (path.length % 2 === 1) { // começa e termina na cor do time maior: um participante a mais dela
          invert(path, big, small);
          size[big]--;
          size[small]++;
          moved = true;
        }
      }
      if (!moved) throw new Error('não foi possível igualar os tamanhos');
    }
    return color;
  }

  /* Tudo o que não muda de uma divisão para outra. */
  function prepare(players, options, tuning) {
    var teams = options.teams;
    var count = players.length;
    var skills = players.map(function (p) { return p.skills; });
    var overall = skills.map(function (s) { return (s[0] + s[1] + s[2] + s[3] + s[4] + s[5]) / 6; });
    var posClass = players.map(function (p) { return options.fiveOne ? (p.position || '-') : '*'; });
    var genClass = players.map(function (p) { return options.mixed ? (p.gender || '-') : '*'; });

    function bounds(classes) {
      var total = {};
      classes.forEach(function (name) { total[name] = (total[name] || 0) + 1; });
      var out = {};
      Object.keys(total).forEach(function (name) {
        // Quem está sem posição ou sem gênero informado não entra na regra: só as notas contam.
        if (name === '*' || name === '-') return;
        out[name] = [Math.floor(total[name] / teams), Math.ceil(total[name] / teams)];
      });
      return out;
    }

    // Regra 5. No 5-1 valem os levantadores da lista do jogo, se houver um para cada time; senão, todo mundo.
    var setters = [];
    if (options.fiveOne) players.forEach(function (p, i) { if (p.position === SETTER) setters.push(i); });
    var pool = setters.length >= teams ? setters : players.map(function (_, i) { return i; });
    var inPool = new Array(count).fill(false);
    pool.forEach(function (i) { inPool[i] = true; });
    var ranked = pool.map(function (i) { return skills[i][SETTING]; }).sort(function (a, b) { return b - a; });
    var setterLevel = ranked.length >= teams ? ranked[teams - 1] : 0;

    var mean = [0, 0, 0, 0, 0, 0];
    skills.forEach(function (s) { for (var f = 0; f < 6; f++) mean[f] += s[f] / count; });
    var meanOverall = (mean[0] + mean[1] + mean[2] + mean[3] + mean[4] + mean[5]) / 6;

    return {
      teams: teams, count: count, skills: skills, overall: overall,
      posClass: posClass, genClass: genClass, posBounds: bounds(posClass), genBounds: bounds(genClass),
      inPool: inPool, setterLevel: setterLevel, mean: mean, meanOverall: meanOverall,
      mixed: !!options.mixed, fiveOne: !!options.fiveOne, tuning: tuning
    };
  }

  function newState(ctx, teamOf) {
    var state = {
      teamOf: teamOf.slice(), size: [], sum: [], pos: [], gen: [], womenSum: [], best: []
    };
    for (var t = 0; t < ctx.teams; t++) {
      state.size.push(0);
      state.sum.push([0, 0, 0, 0, 0, 0]);
      state.pos.push({});
      state.gen.push({});
      state.womenSum.push(0);
      state.best.push(0);
    }
    for (var i = 0; i < ctx.count; i++) addPlayer(ctx, state, i, state.teamOf[i], 1);
    for (var u = 0; u < ctx.teams; u++) state.best[u] = bestSetter(ctx, state, u);
    return state;
  }

  function addPlayer(ctx, state, i, team, sign) {
    state.size[team] += sign;
    for (var f = 0; f < 6; f++) state.sum[team][f] += sign * ctx.skills[i][f];
    state.pos[team][ctx.posClass[i]] = (state.pos[team][ctx.posClass[i]] || 0) + sign;
    state.gen[team][ctx.genClass[i]] = (state.gen[team][ctx.genClass[i]] || 0) + sign;
    if (ctx.genClass[i] === 'F') state.womenSum[team] += sign * ctx.overall[i];
  }

  function bestSetter(ctx, state, team) {
    var best = 0;
    for (var i = 0; i < ctx.count; i++) {
      if (state.teamOf[i] === team && ctx.inPool[i] && ctx.skills[i][SETTING] > best) best = ctx.skills[i][SETTING];
    }
    return best;
  }

  function withinBounds(bounds, counts, name, delta) {
    var limit = bounds[name];
    if (!limit) return true;
    var after = (counts[name] || 0) + delta;
    return after >= limit[0] && after <= limit[1];
  }

  /* Uma troca só vale se as regras que nunca quebram continuarem inteiras (o tamanho não muda numa troca). */
  function swapAllowed(ctx, state, i, j) {
    var s = state.teamOf[i];
    var u = state.teamOf[j];
    var p = ctx.posClass[i];
    var q = ctx.posClass[j];
    if (p !== q) {
      if (!withinBounds(ctx.posBounds, state.pos[s], p, -1) || !withinBounds(ctx.posBounds, state.pos[u], p, 1)) return false;
      if (!withinBounds(ctx.posBounds, state.pos[u], q, -1) || !withinBounds(ctx.posBounds, state.pos[s], q, 1)) return false;
    }
    var g = ctx.genClass[i];
    var h = ctx.genClass[j];
    if (g !== h) {
      if (!withinBounds(ctx.genBounds, state.gen[s], g, -1) || !withinBounds(ctx.genBounds, state.gen[u], g, 1)) return false;
      if (!withinBounds(ctx.genBounds, state.gen[u], h, -1) || !withinBounds(ctx.genBounds, state.gen[s], h, 1)) return false;
    }
    return true;
  }

  /* Troca dois participantes de time. Chamar de novo com os mesmos dois desfaz. */
  function applySwap(ctx, state, i, j) {
    var s = state.teamOf[i];
    var u = state.teamOf[j];
    addPlayer(ctx, state, i, s, -1);
    addPlayer(ctx, state, j, u, -1);
    state.teamOf[i] = u;
    state.teamOf[j] = s;
    addPlayer(ctx, state, i, u, 1);
    addPlayer(ctx, state, j, s, 1);
    state.best[s] = bestSetter(ctx, state, s);
    state.best[u] = bestSetter(ctx, state, u);
  }

  /* Regra 7: quanto as mulheres dos times com uma a mais estão acima das mulheres dos outros (null se não se aplica). */
  function womenGap(ctx, state) {
    if (!ctx.mixed) return null;
    var most = 0;
    var least = Infinity;
    for (var t = 0; t < ctx.teams; t++) {
      var n = state.gen[t].F || 0;
      if (n > most) most = n;
      if (n < least) least = n;
    }
    if (most === least || least === 0) return null;
    var high = 0, highTeams = 0, low = 0, lowTeams = 0;
    for (var u = 0; u < ctx.teams; u++) {
      var women = state.gen[u].F || 0;
      if (women === most) { high += state.womenSum[u] / women; highTeams++; }
      else { low += state.womenSum[u] / women; lowTeams++; }
    }
    return high / highTeams - low / lowTeams;
  }

  function parts(ctx, state) {
    var tuning = ctx.tuning;
    var strength = 0;
    var skill = 0;
    var missing = 0;
    for (var t = 0; t < ctx.teams; t++) {
      // Time vazio só acontece depois de tirar gente à mão; no sorteio todo time tem pelo menos 2.
      if (state.size[t] === 0) continue;
      var total = 0;
      for (var f = 0; f < 6; f++) {
        var mean = state.sum[t][f] / state.size[t];
        total += mean;
        skill += (mean - ctx.mean[f]) * (mean - ctx.mean[f]);
      }
      strength += (total / 6 - ctx.meanOverall) * (total / 6 - ctx.meanOverall);
      if (state.best[t] < ctx.setterLevel) missing += ctx.setterLevel - state.best[t];
    }
    var gap = womenGap(ctx, state);
    var women = gap === null ? 0 : Math.min(1, Math.max(0, (tuning.womenMargin - gap) / (2 * tuning.womenMargin)));
    return {
      strength: 2 * strength / (tuning.strengthStep * tuning.strengthStep),
      setters: (missing / tuning.setterStep) * (missing / tuning.setterStep),
      skills: 2 * skill / (6 * tuning.skillStep * tuning.skillStep),
      women: tuning.womenWeight * women
    };
  }

  function cost(ctx, state) {
    var p = parts(ctx, state);
    return p.strength + p.setters + p.skills + p.women;
  }

  /* Melhora a divisão trocando dois participantes de cada vez, até nenhuma troca ajudar. */
  function improve(ctx, state, rand) {
    var current = cost(ctx, state);
    var pairs = [];
    for (var i = 0; i < ctx.count; i++) for (var j = i + 1; j < ctx.count; j++) pairs.push([i, j]);
    var better = true;
    while (better) {
      better = false;
      var order = shuffled(pairs.length, rand);
      for (var k = 0; k < order.length; k++) {
        var a = pairs[order[k]][0];
        var b = pairs[order[k]][1];
        if (state.teamOf[a] === state.teamOf[b] || !swapAllowed(ctx, state, a, b)) continue;
        applySwap(ctx, state, a, b);
        var next = cost(ctx, state);
        if (next < current - 1e-9) { current = next; better = true; } else applySwap(ctx, state, a, b);
      }
    }
    return current;
  }

  /* Identidade de uma divisão, sem depender do número de cada time. */
  function signature(teamOf, teams) {
    var groups = [];
    for (var t = 0; t < teams; t++) groups.push([]);
    teamOf.forEach(function (team, i) { groups[team].push(i); });
    return groups.map(function (g) { return g.join('.'); }).sort().join('|');
  }

  /*
   * Sorteia os times.
   * players: [{ skills: [6 números], gender: 'F' | 'M' | null, position: 'LEVANTADOR' | ... | null }]
   * options: { teams, fiveOne, mixed, seed, avoid: [assinaturas já sorteadas], tuning }
   * Devolve { teamOf, seed, signature, candidates, cost }.
   */
  function draw(players, options) {
    var teams = options.teams;
    if (!(teams >= 2)) throw new Error('são pelo menos 2 times');
    if (players.length < teams) throw new Error('há menos participantes do que times');
    var tuning = mergeTuning(options.tuning);
    var seed = (options.seed === undefined || options.seed === null ? Math.floor(Math.random() * 4294967296) : options.seed) >>> 0;
    var rand = seededRandom(seed);
    var ctx = prepare(players, options, tuning);

    var found = {};
    var order = [];
    var maxKept = 4000;
    function keep(state, value) {
      if (order.length >= maxKept) return;
      var key = signature(state.teamOf, teams);
      if (found[key]) return;
      var gap = womenGap(ctx, state);
      found[key] = {
        teamOf: state.teamOf.slice(), cost: value, key: key,
        settersOk: missingSetter(ctx, state) < 1e-9,
        womenOk: gap === null || gap > 0
      };
      order.push(key);
    }

    var best = Infinity;
    for (var r = 0; r < tuning.restarts; r++) {
      var state = newState(ctx, initialDivision(ctx.posClass, ctx.genClass, teams, rand));
      var value = improve(ctx, state, rand);
      if (value < best) best = value;
      keep(state, value);
    }

    // Regra 8: junta as divisões a uma troca de distância das melhores que também ficam dentro da folga máxima.
    var wide = best + tuning.maxTolerance;
    var seeds = order.map(function (key) { return found[key]; })
      .filter(function (entry) { return entry.cost <= wide; })
      .sort(byCost)
      .slice(0, 40);
    seeds.forEach(function (entry) {
      var state = newState(ctx, entry.teamOf);
      for (var i = 0; i < ctx.count; i++) {
        for (var j = i + 1; j < ctx.count; j++) {
          if (state.teamOf[i] === state.teamOf[j] || !swapAllowed(ctx, state, i, j)) continue;
          applySwap(ctx, state, i, j);
          var value = cost(ctx, state);
          if (value <= wide) keep(state, value);
          applySwap(ctx, state, i, j);
        }
      }
    });

    var ranked = order.map(function (key) { return found[key]; })
      .filter(function (entry) { return entry.cost <= wide; })
      .sort(byCost);
    var candidates = ranked.filter(function (entry) { return entry.cost <= best + tuning.tolerance; });
    if (candidates.length < tuning.minCandidates) candidates = ranked.slice(0, tuning.minCandidates);
    // O acaso (regra 8) vem depois das outras: entre as quase iguais, ficam as que separam os levantadores (regra 5) e,
    // dessas, as que dão mulheres mais fortes ao time com uma a mais (regra 7), quando existem.
    var preferred = prefer(prefer(candidates, 'settersOk'), 'womenOk');
    var avoid = {};
    (options.avoid || []).forEach(function (key) { avoid[key] = true; });
    function fresh(list) { return list.filter(function (entry) { return !avoid[entry.key]; }); }
    // Sortear de novo pede outra divisão: uma nova das preferidas; sem nenhuma, uma nova das quase iguais.
    var choices = fresh(preferred);
    if (!choices.length) choices = fresh(candidates);
    if (!choices.length) choices = preferred;
    var chosen = choices[Math.floor(rand() * choices.length)];
    return { teamOf: chosen.teamOf, seed: seed, signature: chosen.key, candidates: candidates.length, cost: chosen.cost, best: best };
  }

  function prefer(list, flag) {
    var kept = list.filter(function (entry) { return entry[flag]; });
    return kept.length ? kept : list;
  }

  function missingSetter(ctx, state) {
    var missing = 0;
    for (var t = 0; t < ctx.teams; t++) if (state.best[t] < ctx.setterLevel) missing += ctx.setterLevel - state.best[t];
    return missing;
  }

  function byCost(a, b) { return a.cost - b.cost || (a.key < b.key ? -1 : a.key > b.key ? 1 : 0); }

  /*
   * Quem chegou depois do sorteio entra num dos times menores, sem mexer em ninguém: o que respeita as regras que nunca
   * quebram (com o total novo) e deixa a divisão mais equilibrada. Se nenhum respeitar, o menor custo entre os menores.
   * players inclui quem chegou, no índice newIndex; teamOf traz -1 para ele.
   */
  function placeLate(players, teamOf, newIndex, options) {
    var tuning = mergeTuning(options.tuning);
    var teams = options.teams;
    var ctx = prepare(players, options, tuning);
    var size = new Array(teams).fill(0);
    teamOf.forEach(function (t, i) { if (i !== newIndex && t >= 0) size[t]++; });
    var smallest = Math.min.apply(null, size);
    var best = null;
    for (var t = 0; t < teams; t++) {
      if (size[t] !== smallest) continue;
      var trial = teamOf.slice();
      trial[newIndex] = t;
      var state = newState(ctx, trial);
      var hard = hardOk(ctx, state);
      var value = cost(ctx, state);
      if (!best || (hard && !best.hard) || (hard === best.hard && value < best.cost - 1e-9)) best = { team: t, cost: value, hard: hard };
    }
    return best.team;
  }

  function hardOk(ctx, state) {
    function within(bounds, pick) {
      return Object.keys(bounds).every(function (name) {
        for (var t = 0; t < ctx.teams; t++) {
          var n = pick(t)[name] || 0;
          if (n < bounds[name][0] || n > bounds[name][1]) return false;
        }
        return true;
      });
    }
    return within(ctx.posBounds, function (t) { return state.pos[t]; }) && within(ctx.genBounds, function (t) { return state.gen[t]; });
  }

  function mergeTuning(extra) {
    var tuning = {};
    Object.keys(TUNING).forEach(function (key) { tuning[key] = TUNING[key]; });
    Object.keys(extra || {}).forEach(function (key) { tuning[key] = extra[key]; });
    return tuning;
  }

  /*
   * Depois do jogo, só o dono responde. Quem destoou ("jogou acima/abaixo") tem todas as notas movidas 1 ponto e o ajuste
   * zerado. Sem ninguém apontado, com o time mais forte e o mais fraco apontados, o app sobe a força de todos do mais
   * forte e baixa a do mais fraco: 0,1 por jogo para quem tem ficha, 0,3 para quem está sem, até 1 ponto.
   * cards: [{ skills: [6] | null, adjustment }]; teams: [[índices em cards]]; feedback: { balanced, stronger, weaker,
   * outliers: { índice: +1 | -1 }, skip: { índice: true } } (skip = avaliado depois do sorteio).
   * Devolve quantos atletas tiveram a força ajustada pelo app.
   */
  function applyFeedback(cards, teams, feedback, learning) {
    var settings = learning || LEARNING;
    var outliers = feedback.outliers || {};
    var skip = feedback.skip || {};
    Object.keys(outliers).forEach(function (key) {
      var card = cards[key];
      if (!card || !card.skills) return;
      card.skills = card.skills.map(function (v) { return Math.max(1, Math.min(5, v + outliers[key])); });
      card.adjustment = 0;
    });
    var adjusted = 0;
    if (feedback.balanced || Object.keys(outliers).length || feedback.stronger == null || feedback.weaker == null) return adjusted;
    function move(team, sign) {
      teams[team].forEach(function (index) {
        if (skip[index]) return;
        var card = cards[index];
        var step = card.skills ? settings.ratedStep : settings.unratedStep;
        var next = Math.round((card.adjustment + sign * step) * 10) / 10;
        next = Math.max(-settings.maxAdjustment, Math.min(settings.maxAdjustment, next));
        if (next !== card.adjustment) { card.adjustment = next; adjusted++; }
      });
    }
    move(feedback.stronger, 1);
    move(feedback.weaker, -1);
    return adjusted;
  }
  /* Medidas de uma divisão, para mostrar e para conferir as regras (serve também depois de uma troca à mão). */
  function evaluate(players, teamOf, options) {
    var tuning = mergeTuning(options.tuning);
    var ctx = prepare(players, options, tuning);
    var state = newState(ctx, teamOf);
    var teams = [];
    for (var t = 0; t < ctx.teams; t++) {
      var skills = state.sum[t].map(function (s) { return s / state.size[t]; });
      var setter = -1;
      for (var i = 0; i < ctx.count; i++) {
        if (state.teamOf[i] !== t || !ctx.inPool[i]) continue;
        if (setter === -1 || ctx.skills[i][SETTING] > ctx.skills[setter][SETTING]) setter = i;
      }
      teams.push({
        size: state.size[t],
        women: state.gen[t].F || 0,
        men: state.gen[t].M || 0,
        overall: (skills[0] + skills[1] + skills[2] + skills[3] + skills[4] + skills[5]) / 6,
        skills: skills,
        bestSetter: setter,
        bestSetterValue: setter === -1 ? 0 : ctx.skills[setter][SETTING],
        positions: state.pos[t]
      });
    }

    function range(values) { return Math.max.apply(null, values) - Math.min.apply(null, values); }
    function classOk(bounds, pick) {
      return Object.keys(bounds).every(function (name) {
        return teams.every(function (_, t) {
          var n = pick(t)[name] || 0;
          return n >= bounds[name][0] && n <= bounds[name][1];
        });
      });
    }

    var gap = womenGap(ctx, state);
    var missing = 0;
    teams.forEach(function (team) { if (team.bestSetterValue < ctx.setterLevel) missing += ctx.setterLevel - team.bestSetterValue; });
    return {
      teams: teams,
      cost: cost(ctx, state),
      parts: parts(ctx, state),
      rules: {
        sizes: { ok: range(teams.map(function (team) { return team.size; })) <= 1 },
        formation: { applies: ctx.fiveOne, ok: classOk(ctx.posBounds, function (t) { return state.pos[t]; }) },
        gender: { applies: ctx.mixed, ok: classOk(ctx.genBounds, function (t) { return state.gen[t]; }) },
        strength: { range: range(teams.map(function (team) { return team.overall; })) },
        setters: { ok: missing < 1e-9, missing: missing, level: ctx.setterLevel },
        skills: { ranges: SKILLS.map(function (_, f) { return range(teams.map(function (team) { return team.skills[f]; })); }) },
        women: { applies: gap !== null, gap: gap, ok: gap === null || gap >= 0 }
      }
    };
  }

  return {
    SKILLS: SKILLS, POSITIONS: POSITIONS, TUNING: TUNING, LEARNING: LEARNING,
    seededRandom: seededRandom, groupAverage: groupAverage, effectiveSkills: effectiveSkills,
    initialDivision: initialDivision, draw: draw, evaluate: evaluate, signature: signature,
    placeLate: placeLate, applyFeedback: applyFeedback,
    internals: { prepare: prepare, newState: newState, cost: cost, swapAllowed: swapAllowed }
  };
}));
