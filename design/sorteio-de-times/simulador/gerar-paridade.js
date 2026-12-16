/*
 * Gera os casos de paridade entre a lógica do simulador e a do servidor (TeamBalancer): mesma lista, mesma semente,
 * mesma divisão. Uso: node gerar-paridade.js > ../../../backend/features/groups/src/test/kotlin/br/com/saqz/groups/domain/teams/TeamBalancerParityCases.kt
 */
'use strict';
const S = require('./sorteio.js');
const rand = S.seededRandom(20261216);
function normal() { let u = 0; while (u === 0) u = rand(); return Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * rand()); }
const POSITIONS = ['LEVANTADOR', 'PONTA', 'CENTRAL', 'OPOSTO', 'LIBERO'];

function players(n, opts) {
  const cards = [];
  for (let i = 0; i < n; i++) {
    const level = 3 + 0.8 * normal();
    const unrated = rand() < 0.15;
    const skills = unrated ? null : [0, 1, 2, 3, 4, 5].map(() => Math.max(1, Math.min(5, Math.round(level + 0.8 * normal()))));
    const adjustment = rand() < 0.3 ? Math.round((rand() * 2 - 1) * 10) / 10 : 0;
    const r = rand();
    const gender = opts.mixed ? (r < 0.4 ? 'F' : r < 0.95 ? 'M' : null) : null;
    const position = opts.fiveOne ? (rand() < 0.08 ? null : POSITIONS[i % 6 === 0 ? 0 : 1 + Math.floor(rand() * 4)]) : null;
    cards.push({ skills, adjustment, gender, position });
  }
  const avg = S.groupAverage(cards.filter((c) => c.skills));
  return cards.map((c) => ({ skills: S.effectiveSkills(c, avg), gender: c.gender, position: c.position }));
}

const configs = [
  { n: 10, teams: 2, mixed: true }, { n: 12, teams: 2, mixed: true }, { n: 12, teams: 2, mixed: false },
  { n: 13, teams: 2, mixed: true, fiveOne: true }, { n: 15, teams: 2, mixed: true }, { n: 16, teams: 3, mixed: false, fiveOne: true },
  { n: 18, teams: 3, mixed: true }, { n: 18, teams: 3, mixed: true, fiveOne: true }, { n: 20, teams: 3, mixed: true },
  { n: 24, teams: 4, mixed: true }, { n: 14, teams: 2, mixed: false }, { n: 17, teams: 2, mixed: true },
];
const cases = [];
configs.forEach((c, k) => {
  const list = players(c.n, c);
  const seed = Math.floor(rand() * 4294967296);
  const options = { teams: c.teams, fiveOne: !!c.fiveOne, mixed: !!c.mixed, seed };
  const first = S.draw(list, options);
  cases.push({ list, options, avoid: [], result: first });
  if (k % 3 === 0) {
    const again = S.draw(list, Object.assign({}, options, { seed: seed ^ 0x5bd1e995, avoid: [first.signature] }));
    cases.push({ list, options: Object.assign({}, options, { seed: (seed ^ 0x5bd1e995) >>> 0 }), avoid: [first.signature], result: again });
  }
});
const late = cases.slice(0, 6).map((c) => {
  const extra = players(1, c.options)[0];
  const all = c.list.concat([extra]);
  const teamOf = c.result.teamOf.concat([-1]);
  return { list: all, teamOf, options: c.options, team: S.placeLate(all, teamOf, all.length - 1, c.options) };
});

const num = (x) => { const s = String(x); return s.includes('.') || s.includes('e') ? s : s + '.0'; };
const str = (x) => x == null ? 'null' : '"' + x + '"';
const gender = (g) => g === 'F' ? 'PlayerGender.FEMALE' : g === 'M' ? 'PlayerGender.MALE' : 'null';
const position = (p) => p ? 'AthletePosition.' + p : 'null';
const player = (p) => `            BalancePlayer(listOf(${p.skills.map(num).join(', ')}), ${gender(p.gender)}, ${position(p.position)}),`;
const out = [];
out.push('package br.com.saqz.groups.domain.teams');
out.push('');
out.push('import br.com.saqz.groups.domain.AthletePosition');
out.push('');
out.push('// Gerado por design/sorteio-de-times/simulador/gerar-paridade.js: não editar à mão.');
out.push('internal class ParityCase(val players: List<BalancePlayer>, val options: BalanceOptions, val teamOf: List<Int>, val signature: String, val candidates: Int)');
out.push('');
out.push('internal class LateCase(val players: List<BalancePlayer>, val teamOf: List<Int>, val options: BalanceOptions, val team: Int)');
out.push('');
out.push('internal val PARITY_CASES: List<ParityCase> = listOf(');
cases.forEach((c) => {
  out.push('    ParityCase(');
  out.push('        players = listOf(');
  c.list.forEach((p) => out.push(player(p)));
  out.push('        ),');
  out.push(`        options = BalanceOptions(teams = ${c.options.teams}, fiveOne = ${c.options.fiveOne}, mixed = ${c.options.mixed}, seed = ${c.options.seed >>> 0}L, avoid = setOf(${c.avoid.map(str).join(', ')})),`);
  out.push(`        teamOf = listOf(${c.result.teamOf.join(', ')}),`);
  out.push(`        signature = ${str(c.result.signature)},`);
  out.push(`        candidates = ${c.result.candidates},`);
  out.push('    ),');
});
out.push(')');
out.push('');
out.push('internal val LATE_CASES: List<LateCase> = listOf(');
late.forEach((c) => {
  out.push('    LateCase(');
  out.push('        players = listOf(');
  c.list.forEach((p) => out.push(player(p)));
  out.push('        ),');
  out.push(`        teamOf = listOf(${c.teamOf.join(', ')}),`);
  out.push(`        options = BalanceOptions(teams = ${c.options.teams}, fiveOne = ${c.options.fiveOne}, mixed = ${c.options.mixed}, seed = 0L),`);
  out.push(`        team = ${c.team},`);
  out.push('    ),');
});
out.push(')');
console.log(out.join('\n'));
