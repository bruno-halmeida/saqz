/*
 * Confere a lógica do sorteio: as regras que nunca quebram em milhares de listas, a busca contra a melhor divisão
 * possível (todas as divisões enumeradas em listas pequenas) e o ganho sobre o sorteio puro.
 * Uso: node teste.js
 */
'use strict';
const S = require('./sorteio.js');

function normal(rand) {
  let u = 0;
  while (u === 0) u = rand();
  return Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * rand());
}
const clamp = (x) => Math.max(1, Math.min(5, Math.round(x)));

/* Grupo parecido com um de verdade: cada atleta tem um nível geral e varia por fundamento. */
function group(rand, n, opts) {
  const positions = [];
  if (opts.fiveOne) {
    const teams = opts.teams;
    const exact = opts.exactFormation;
    for (let i = 0; i < n; i++) {
      if (exact) {
        const slot = i % 6;
        positions.push(i >= 6 * teams ? 'PONTA' : slot === 0 ? 'LEVANTADOR' : slot === 1 ? 'OPOSTO' : slot < 4 ? 'PONTA' : 'CENTRAL');
      } else {
        const r = rand();
        positions.push(r < 0.15 ? 'LEVANTADOR' : r < 0.5 ? 'PONTA' : r < 0.78 ? 'CENTRAL' : r < 0.92 ? 'OPOSTO' : 'LIBERO');
      }
    }
  }
  const players = [];
  for (let i = 0; i < n; i++) {
    const level = 3 + 0.8 * normal(rand);
    const woman = rand() < (opts.womenShare === undefined ? 0.4 : opts.womenShare);
    const unknown = opts.mixed && rand() < (opts.unknownShare || 0);
    const position = opts.fiveOne ? positions[i] : null;
    const noCard = rand() < (opts.noCardShare || 0);
    let skills = null;
    if (!noCard) {
      skills = [0, 1, 2, 3, 4, 5].map((f) => {
        let v = level + 0.8 * normal(rand);
        if (f === 3 && (position === 'LEVANTADOR' || (!opts.fiveOne && rand() < 0.15))) v += 1.5;
        if (opts.mixed && woman && (f === 0 || f === 2)) v -= 0.5; // régua única: ataque e bloqueio
        return clamp(v);
      });
    }
    players.push({ skills, gender: opts.mixed ? (unknown ? null : woman ? 'F' : 'M') : null, position });
  }
  const avg = S.groupAverage(players);
  return players.map((p) => ({ skills: S.effectiveSkills(p, avg), gender: p.gender, position: p.position }));
}

function hardRulesHold(players, teamOf, opts) {
  const teams = opts.teams;
  const count = (pick) => {
    const out = Array.from({ length: teams }, () => 0);
    teamOf.forEach((t, i) => { if (pick(players[i])) out[t]++; });
    return Math.max(...out) - Math.min(...out);
  };
  if (count(() => true) > 1) return 'tamanho';
  if (opts.fiveOne) for (const pos of S.POSITIONS) if (count((p) => p.position === pos) > 1) return 'formação ' + pos;
  if (opts.mixed) {
    if (count((p) => p.gender === 'F') > 1) return 'mulheres';
    if (count((p) => p.gender === 'M') > 1) return 'homens';
  }
  return null;
}

let failures = 0;
function check(name, ok, detail) {
  if (!ok) failures++;
  console.log((ok ? 'ok   ' : 'FALHA') + ' ' + name + (detail ? ' — ' + detail : ''));
}

/* 1. A divisão inicial cumpre as três regras em qualquer combinação de classes, mesmo esquisita. */
(function () {
  const rand = S.seededRandom(11);
  let bad = 0;
  const runs = 20000;
  for (let r = 0; r < runs; r++) {
    const teams = 2 + Math.floor(rand() * 5);
    const n = teams + Math.floor(rand() * 40);
    const nA = 1 + Math.floor(rand() * 6);
    const nB = 1 + Math.floor(rand() * 3);
    const skewA = rand(), skewB = rand();
    const a = [], b = [];
    for (let i = 0; i < n; i++) {
      a.push('a' + Math.floor(Math.pow(rand(), 1 + 3 * skewA) * nA));
      b.push('b' + Math.floor(Math.pow(rand(), 1 + 3 * skewB) * nB));
    }
    const color = S.initialDivision(a, b, teams, rand);
    const spread = (pick) => {
      const out = Array.from({ length: teams }, () => 0);
      color.forEach((c, i) => { if (pick(i)) out[c]++; });
      return Math.max(...out) - Math.min(...out);
    };
    let ok = spread(() => true) <= 1;
    for (const name of new Set(a)) ok = ok && spread((i) => a[i] === name) <= 1;
    for (const name of new Set(b)) ok = ok && spread((i) => b[i] === name) <= 1;
    if (!ok) bad++;
  }
  check('divisão inicial: tamanho, posição e gênero repartidos em ' + runs + ' listas', bad === 0, bad + ' com defeito');
}());

/* 2. O sorteio inteiro nunca quebra as três regras. */
(function () {
  const rand = S.seededRandom(23);
  let bad = 0;
  const reasons = {};
  const runs = 1500;
  for (let r = 0; r < runs; r++) {
    const teams = 2 + Math.floor(rand() * 4);
    const n = Math.max(teams * 2, 6 + Math.floor(rand() * 26));
    const opts = {
      teams, fiveOne: rand() < 0.5, mixed: rand() < 0.6, womenShare: rand(), unknownShare: rand() < 0.3 ? 0.2 : 0,
      noCardShare: rand() < 0.4 ? 0.3 : 0, exactFormation: rand() < 0.5
    };
    const players = group(rand, n, opts);
    const result = S.draw(players, { teams, fiveOne: opts.fiveOne, mixed: opts.mixed, seed: r, tuning: { restarts: 20 } });
    const why = hardRulesHold(players, result.teamOf, opts);
    if (why) { bad++; reasons[why] = (reasons[why] || 0) + 1; }
  }
  check('sorteio: regras que nunca quebram em ' + runs + ' listas', bad === 0, JSON.stringify(reasons));
}());

/* 3. Mesma semente, mesmo sorteio. */
(function () {
  const players = group(S.seededRandom(5), 18, { teams: 3, mixed: true });
  const a = S.draw(players, { teams: 3, mixed: true, seed: 777 });
  const b = S.draw(players, { teams: 3, mixed: true, seed: 777 });
  const c = S.draw(players, { teams: 3, mixed: true, seed: 778, avoid: [a.signature] });
  check('mesma semente refaz o mesmo sorteio', a.signature === b.signature);
  check('sortear de novo não repete a divisão', c.signature !== a.signature, c.candidates + ' divisões quase iguais');
}());

/* 4. A busca contra a melhor divisão possível, enumerando todas. */
function allDivisions(ctx, teams, n, visit) {
  const base = Math.floor(n / teams);
  const extra = n % teams;
  const cap = Array.from({ length: teams }, (_, t) => base + (t < extra ? 1 : 0));
  const teamOf = new Array(n).fill(-1);
  const used = new Array(teams).fill(0);
  (function place(i) {
    if (i === n) { visit(teamOf); return; }
    let openedEmpty = false;
    for (let t = 0; t < teams; t++) {
      if (used[t] === cap[t]) continue;
      // times vazios do mesmo tamanho são iguais: basta abrir o primeiro
      if (used[t] === 0) { if (openedEmpty && cap[t] === cap[t - 1]) continue; openedEmpty = true; }
      teamOf[i] = t; used[t]++;
      place(i + 1);
      used[t]--;
    }
  }(0));
}

function optimum(players, opts) {
  const tuning = Object.assign({}, S.TUNING);
  const ctx = S.internals.prepare(players, opts, tuning);
  let best = Infinity;
  let near = 0;
  const costs = [];
  allDivisions(ctx, opts.teams, players.length, (teamOf) => {
    if (hardRulesHold(players, teamOf, opts)) return;
    const value = S.internals.cost(ctx, S.internals.newState(ctx, teamOf));
    costs.push(value);
    if (value < best) best = value;
  });
  for (const value of costs) if (value <= best + tuning.tolerance) near++;
  return { best, near, total: costs.length };
}

(function () {
  const rand = S.seededRandom(99);
  const cases = [
    { n: 12, teams: 2, mixed: true }, { n: 12, teams: 2, mixed: false }, { n: 13, teams: 2, mixed: true },
    { n: 14, teams: 2, mixed: true }, { n: 15, teams: 2, mixed: true }, { n: 16, teams: 2, mixed: true },
    { n: 12, teams: 3, mixed: true }, { n: 15, teams: 3, mixed: true }, { n: 12, teams: 2, mixed: true, fiveOne: true, exactFormation: true },
    { n: 14, teams: 2, mixed: false, fiveOne: true }, { n: 15, teams: 3, mixed: false, fiveOne: true }
  ];
  let worstGap = 0;
  let exact = 0;
  let runs = 0;
  let chosenOutside = 0;
  const lines = [];
  for (const c of cases) {
    const reps = c.teams === 3 && c.n >= 15 ? 4 : 12;
    let nearSum = 0, totalSum = 0;
    for (let r = 0; r < reps; r++) {
      const players = group(rand, c.n, Object.assign({ unknownShare: 0, noCardShare: 0.1 }, c));
      const opts = { teams: c.teams, fiveOne: !!c.fiveOne, mixed: !!c.mixed };
      const truth = optimum(players, opts);
      const result = S.draw(players, Object.assign({ seed: 1000 + r }, opts));
      const gap = result.best - truth.best;
      if (gap > worstGap) worstGap = gap;
      if (gap < 1e-9) exact++;
      if (result.cost > truth.best + S.TUNING.maxTolerance + 1e-9) chosenOutside++;
      nearSum += truth.near; totalSum += truth.total;
      runs++;
    }
    lines.push(`     ${c.n} em ${c.teams}${c.fiveOne ? ' (5-1)' : ''}${c.mixed ? ' misto' : ''}: ${Math.round(totalSum / reps)} divisões possíveis, ${Math.round(nearSum / reps)} quase iguais à melhor`);
  }
  check('busca acha a melhor divisão possível', exact === runs, `${exact} de ${runs}; pior distância ${worstGap.toFixed(4)}`);
  check('a divisão escolhida fica dentro da folga máxima da melhor', chosenOutside === 0, chosenOutside + ' fora');
  console.log(lines.join('\n'));
}());

/* 5. Ganho sobre o sorteio puro (que só respeita as regras que nunca quebram). */
(function () {
  const rand = S.seededRandom(2026);
  const cases = [
    { n: 12, teams: 2, mixed: true }, { n: 15, teams: 2, mixed: true }, { n: 18, teams: 3, mixed: true },
    { n: 18, teams: 3, mixed: true, fiveOne: true, exactFormation: true }, { n: 24, teams: 4, mixed: true }, { n: 10, teams: 2, mixed: true }
  ];
  console.log('\n     Sorteio equilibrado × sorteio puro (médias de 60 grupos; diferença na régua de 1 a 5)');
  for (const c of cases) {
    const acc = { s: 0, r: 0, setOk: 0, setOkR: 0, sk: 0, skR: 0, cand: 0, ms: 0, womenOk: 0, womenN: 0, worst: 0 };
    const reps = 60;
    for (let k = 0; k < reps; k++) {
      const players = group(rand, c.n, Object.assign({ noCardShare: 0.1 }, c));
      const opts = { teams: c.teams, fiveOne: !!c.fiveOne, mixed: !!c.mixed };
      const t0 = Date.now();
      const result = S.draw(players, Object.assign({ seed: k }, opts));
      acc.ms += Date.now() - t0;
      const e = S.evaluate(players, result.teamOf, opts);
      const pure = S.evaluate(players, S.initialDivision(players.map((p) => opts.fiveOne ? p.position : '*'), players.map((p) => opts.mixed ? (p.gender || '-') : '*'), c.teams, rand), opts);
      acc.s += e.rules.strength.range; acc.r += pure.rules.strength.range;
      acc.worst = Math.max(acc.worst, e.rules.strength.range);
      acc.setOk += e.rules.setters.ok ? 1 : 0; acc.setOkR += pure.rules.setters.ok ? 1 : 0;
      acc.sk += Math.max(...e.rules.skills.ranges); acc.skR += Math.max(...pure.rules.skills.ranges);
      acc.cand += result.candidates;
      if (e.rules.women.applies) { acc.womenN++; if (e.rules.women.gap > 0) acc.womenOk++; }
    }
    console.log(`     ${String(c.n).padStart(2)} em ${c.teams}${c.fiveOne ? ' (5-1)' : '      '}: força ${(acc.s / reps).toFixed(3)} × ${(acc.r / reps).toFixed(3)} (pior ${acc.worst.toFixed(2)}) | levantadores separados ${Math.round(100 * acc.setOk / reps)}% × ${Math.round(100 * acc.setOkR / reps)}% | pior fundamento ${(acc.sk / reps).toFixed(2)} × ${(acc.skR / reps).toFixed(2)} | mulheres mais fortes no time com uma a mais ${acc.womenN ? Math.round(100 * acc.womenOk / acc.womenN) + '%' : '—'} | ${Math.round(acc.cand / reps)} divisões quase iguais | ${Math.round(acc.ms / reps)} ms`);
  }
}());


/* 6. Quem chegou depois entra num time menor sem quebrar as regras que nunca quebram. */
(function () {
  const rand = S.seededRandom(77);
  let bad = 0;
  const runs = 400;
  for (let r = 0; r < runs; r++) {
    const teams = 2 + Math.floor(rand() * 3);
    const n = teams * 4 + Math.floor(rand() * 10);
    const opts = { teams, mixed: true, fiveOne: rand() < 0.5, womenShare: 0.4, exactFormation: true };
    const all = group(rand, n + 1, opts);
    const players = all.slice(0, n);
    const result = S.draw(players, { teams, mixed: true, fiveOne: opts.fiveOne, seed: r, tuning: { restarts: 15 } });
    const teamOf = result.teamOf.concat([-1]);
    const team = S.placeLate(all, teamOf, n, { teams, mixed: true, fiveOne: opts.fiveOne });
    teamOf[n] = team;
    const sizes = Array.from({ length: teams }, () => 0);
    teamOf.forEach((t) => sizes[t]++);
    if (Math.max(...sizes) - Math.min(...sizes) > 1) bad++;
  }
  check('quem chegou depois entra sem desequilibrar o tamanho dos times', bad === 0, bad + ' com defeito');
}());

/* 7. Aprendizado: quem destoou, ajuste automático, limite e quem foi avaliado depois do sorteio. */
(function () {
  const cards = [
    { skills: [3, 3, 3, 3, 3, 3], adjustment: 0.4 }, // 0, time 0
    { skills: [5, 5, 5, 5, 5, 5], adjustment: 0.95 }, // 1, time 0
    { skills: null, adjustment: 0 },                  // 2, time 0, sem ficha
    { skills: [2, 2, 2, 2, 2, 2], adjustment: 0 },   // 3, time 1
    { skills: null, adjustment: -0.9 },              // 4, time 1, sem ficha
    { skills: [4, 4, 4, 4, 4, 4], adjustment: 0 },   // 5, time 1, avaliado depois do sorteio
  ];
  const teams = [[0, 1, 2], [3, 4, 5]];
  const copy = () => cards.map((c) => ({ skills: c.skills && c.skills.slice(), adjustment: c.adjustment }));
  let c = copy();
  let n = S.applyFeedback(c, teams, { balanced: false, stronger: 0, weaker: 1, skip: { 5: true } });
  check('ajuste automático: +0,1 com ficha, +0,3 sem ficha, até 1 ponto', c[0].adjustment === 0.5 && c[1].adjustment === 1 && c[2].adjustment === 0.3, JSON.stringify(c.map((x) => x.adjustment)));
  check('ajuste automático: o mais fraco desce, até -1, e quem foi avaliado depois fica', c[3].adjustment === -0.1 && c[4].adjustment === -1 && c[5].adjustment === 0 && n === 5, 'ajustados ' + n);
  c = copy();
  n = S.applyFeedback(c, teams, { balanced: false, stronger: 0, weaker: 1, outliers: { 3: 1, 2: 1 } });
  check('quem destoou: todas as notas +1, ajuste zerado e nada automático', c[3].skills.join() === '3,3,3,3,3,3' && c[3].adjustment === 0 && c[0].adjustment === 0.4 && c[2].skills === null && n === 0);
  c = copy();
  S.applyFeedback(c, teams, { balanced: false, stronger: 0, weaker: 1, outliers: { 1: 1, 3: -1 } });
  check('quem destoou: a nota não passa de 5 nem fica abaixo de 1', c[1].skills.join() === '5,5,5,5,5,5' && c[3].skills.join() === '1,1,1,1,1,1');
  c = copy();
  n = S.applyFeedback(c, teams, { balanced: true });
  check('times equilibrados não mexem em nada', n === 0 && c[0].adjustment === 0.4);
}());

console.log(failures ? '\n' + failures + ' FALHA(S)' : '\ntudo certo');
process.exit(failures ? 1 : 0);
