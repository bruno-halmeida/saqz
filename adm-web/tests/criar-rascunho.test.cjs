// Onboarding da web (/criar/): o rascunho do grupo e do jogo, só no navegador, e o corpo da gravação (fatia 1).
const { test } = require('node:test');
const assert = require('node:assert/strict');
const R = require('../criar/rascunho.js');

const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

function memoria() {
  const dados = new Map();
  return {
    dados,
    getItem: (k) => (dados.has(k) ? dados.get(k) : null),
    setItem: (k, v) => dados.set(k, String(v)),
    removeItem: (k) => dados.delete(k),
  };
}
function completo(extra) {
  return Object.assign(R.novo(), { weekday: 'THURSDAY', startTime: '20:00', venue: 'Arena Central' }, extra || {});
}

test('o rascunho começa no nome e sugere 12 vagas, quadra, sem diária e 20:00', () => {
  const r = R.novo();
  assert.equal(R.etapaLiberada(r), 'jogo');
  assert.match(r.draftId, UUID_V4);
  assert.equal(r.capacity, 12);
  assert.equal(r.modality, 'COURT_VOLLEYBALL');
  assert.equal(r.feeMode, 'NONE');
  assert.equal(r.startTime, '20:00');
  assert.equal(r.weekday, null);
  assert.deepEqual(Object.keys(R.errosDoJogo(r)).sort(), ['venue', 'weekday']);
  assert.notEqual(R.novo().draftId, r.draftId);
});

test('rascunho anterior às cinco perguntas mantém a prévia, o nome automático e o draftId', () => {
  const antigo = completo();
  delete antigo.etapa;
  const r = R.normalizar(antigo);
  assert.equal(r.draftId, antigo.draftId);
  assert.equal(R.etapaLiberada(r), 'previa');
  assert.equal(R.nomeDoGrupo(r), 'Vôlei de quinta');
  assert.equal(R.etapaLiberada(R.normalizar({ ...antigo, venue: '' })), 'jogo');
  assert.equal(R.etapaLiberada(R.normalizar({ ...antigo, etapa: 'ignorada' })), 'jogo');
});

test('voltar e apagar uma resposta bloqueia a prévia até corrigir o campo', () => {
  const r = completo({ etapa: 'previa', name: 'Vôlei', nameEdited: true });
  assert.equal(R.etapaLiberada(r), 'previa');
  assert.equal(R.etapaLiberada({ ...r, name: '' }), 'jogo');
  assert.equal(R.etapaLiberada({ ...r, capacity: 3 }), 'vagas');
  assert.equal(R.etapaLiberada({ ...r, venue: ' ' }), 'quando');
  assert.deepEqual(R.PERGUNTAS, ['jogo', 'vagas', 'modalidade', 'quando'], 'sem a pergunta da cobrança');
});

test('uuid sem randomUUID (Safari antigo) continua v4', () => {
  const id = R.uuid({ getRandomValues: (b) => { for (let i = 0; i < b.length; i++) b[i] = i * 17; return b; } });
  assert.match(id, UUID_V4);
});

test('o nome acompanha o dia ("Vôlei de <dia>") até a pessoa digitar outro', () => {
  let r = completo();
  assert.equal(R.nomeDoGrupo(r), 'Vôlei de quinta');
  r.weekday = 'SATURDAY';
  assert.equal(R.nomeDoGrupo(r), 'Vôlei de sábado');
  r.modality = 'FOOTVOLLEY';
  assert.equal(R.nomeDoGrupo(r), 'Futevôlei de sábado');
  r = R.comNome(r, '  Vôlei   da Firma ');
  assert.equal(r.nameEdited, true);
  assert.equal(R.nomeDoGrupo(r), 'Vôlei da Firma');
  r.weekday = 'MONDAY';
  assert.equal(R.nomeDoGrupo(r), 'Vôlei da Firma', 'nome digitado não muda com o dia');
  r = R.comNome(r, '');
  assert.equal(r.nameEdited, false);
  assert.equal(R.nomeDoGrupo(r), 'Futevôlei de segunda');
  r = R.comNome(r, 'Futevôlei de segunda');
  assert.equal(r.nameEdited, false, 'igual ao padrão volta a acompanhar o dia');
});

test('passo 1 recusa local curto e horário vazio; ajuste recusa nome, vagas e diária fora do limite', () => {
  assert.deepEqual(R.errosDoJogo(completo({ venue: ' A ' })), { venue: 'Diga onde é o jogo (pelo menos 2 letras).' });
  assert.ok(R.errosDoJogo(completo({ startTime: '' })).startTime);
  assert.ok(R.jogoCompleto(completo()));
  assert.deepEqual(R.errosDoAjuste(completo()), {});
  assert.ok(R.errosDoAjuste(Object.assign(completo(), { name: 'A', nameEdited: true })).name);
  assert.ok(R.errosDoAjuste(completo({ capacity: 3 })).capacity);
  assert.ok(R.errosDoAjuste(completo({ capacity: 101 })).capacity);
  assert.ok(R.errosDoAjuste(completo({ feeMode: 'CHARGE', gameFeeCents: null })).gameFeeCents);
  assert.deepEqual(R.errosDoAjuste(completo({ feeMode: 'CHARGE', gameFeeCents: 1500 })), {});
});

test('corpo da gravação segue o contrato da fatia 1, com o mesmo draftId', () => {
  const r = completo({ venue: '  Arena Central  ' });
  assert.deepEqual(R.pedido(r, 'America/Recife'), {
    draftId: r.draftId,
    timeZone: 'America/Recife',
    group: { name: 'Vôlei de quinta', modality: 'COURT_VOLLEYBALL' },
    game: { weekday: 'THURSDAY', repeatWeekly: false, startTime: '20:00', venue: { name: 'Arena Central' }, capacity: 12, noGameFee: true },
  });
  const cobrando = R.pedido(completo({ feeMode: 'CHARGE', gameFeeCents: 2000, capacity: 18, modality: 'BEACH_VOLLEYBALL' }));
  assert.equal(cobrando.timeZone, 'America/Sao_Paulo');
  assert.deepEqual(cobrando.game, { weekday: 'THURSDAY', repeatWeekly: false, startTime: '20:00', venue: { name: 'Arena Central' }, capacity: 18, gameFeeCents: 2000 });
  assert.equal(cobrando.group.modality, 'BEACH_VOLLEYBALL');
  assert.equal('noGameFee' in cobrando.game, false, 'noGameFee com valor dá 400 no backend');
});

test('rascunho sobrevive no armazenamento e volta igual (ida e volta do Google, aba fechada)', () => {
  const storage = memoria();
  const r = completo({ coupon: 'arena 10', capacity: 20 });
  r.coupon = R.cupom(r.coupon);
  assert.equal(R.guardar(storage, r), true);
  assert.deepEqual(R.carregar(storage), r);
  R.apagar(storage);
  assert.equal(R.carregar(storage), null);
});

test('armazenamento estragado ou bloqueado não derruba a página', () => {
  const quebrado = { getItem() { throw new Error('SecurityError'); }, setItem() { throw new Error('QuotaExceeded'); }, removeItem() { throw new Error('x'); } };
  assert.equal(R.carregar(quebrado), null);
  assert.equal(R.guardar(quebrado, R.novo()), false);
  R.apagar(quebrado);
  const storage = memoria();
  storage.setItem(R.CHAVE, '{nao é json');
  assert.equal(R.carregar(storage), null);
  storage.setItem(R.CHAVE, JSON.stringify({ v: 1, draftId: 'x', weekday: 'FUNDAY', startTime: '25:00', capacity: 999, modality: 'TENIS', feeMode: 'CHARGE', gameFeeCents: -5, venue: 7, coupon: 'a-b c' }));
  const lido = R.carregar(storage);
  assert.match(lido.draftId, UUID_V4);
  assert.equal(lido.weekday, null);
  assert.equal(lido.startTime, '20:00');
  assert.equal(lido.capacity, 12);
  assert.equal(lido.modality, 'COURT_VOLLEYBALL');
  assert.equal(lido.gameFeeCents, null);
  assert.equal(lido.venue, '');
  assert.equal(lido.coupon, 'ABC');
  storage.setItem(R.CHAVE, JSON.stringify({ v: 2 }));
  assert.equal(R.carregar(storage), null, 'versão desconhecida começa de novo');
});

test('valor da diária em reais vira centavos', () => {
  assert.equal(R.centavos('15'), 1500);
  assert.equal(R.centavos('15,5'), 1550);
  assert.equal(R.centavos('R$ 1.250,00'), 125000);
  assert.equal(R.centavos('12.50'), 1250);
  assert.equal(R.centavos('0'), null);
  assert.equal(R.centavos('abc'), null);
  assert.equal(R.centavos(''), null);
  assert.equal(R.reais(125000), 'R$ 1.250,00');
  assert.equal(R.reais(1505), 'R$ 15,05');
});

test('cartão do jogo único mostra a próxima data, o local, as vagas e a modalidade, sem falar de cobrança', () => {
  assert.deepEqual(R.resumo(completo(), new Date(2026, 11, 1, 10)), {
    titulo: 'Vôlei de quinta',
    vagas: 12,
    modalidade: 'Quadra',
    diaHora: 'Quinta, 03/12 às 20:00',
    quando: 'Quinta, 03/12 às 20:00',
    onde: 'Arena Central',
    quandoEOnde: 'Quinta, 03/12 às 20:00 · Arena Central',
    detalhes: '12 vagas · Quadra',
  });
  assert.equal(R.resumo(completo({ modality: 'FOOTVOLLEY' })).detalhes, '12 vagas · Futevôlei');
  assert.equal(R.resumo(completo({ feeMode: 'CHARGE', gameFeeCents: 1500 })).detalhes, '12 vagas · Quadra', 'o cartão não mostra a diária: R$\u00a015,00/jogo');
});

test('exemplo da prévia usa o próximo dia e hora do jogo, sem a linha de prioridade de mensalista', () => {
  const terca = new Date(2026, 11, 1, 10, 0); // terça, 1/12/2026
  const ex = R.exemplo(completo(), terca);
  assert.equal(ex.dataCurta, 'quinta, 3/12');
  assert.equal(ex.dataTitulo, 'Quinta, 3/12');
  assert.equal('prazo' in ex, false, 'o grupo da web nasce sem a prioridade de mensalista');
  assert.equal(ex.vagas, 12);
  const quintaDepois = new Date(2026, 11, 3, 21, 0);
  assert.equal(R.exemplo(completo(), quintaDepois).dataCurta, 'quinta, 10/12', 'horário já passou: semana seguinte');
  assert.equal(R.exemplo(R.novo(), terca), null);
});

test('a pergunta da conversa de exemplo usa o dia do jogo do rascunho ("Sábado tem jogo?")', () => {
  const terca = new Date(2026, 11, 1, 10, 0);
  assert.equal(R.exemplo(completo(), terca).pergunta, 'Quinta tem jogo?');
  assert.equal(R.exemplo(completo({ weekday: 'SATURDAY' }), terca).pergunta, 'Sábado tem jogo?');
  assert.equal(R.exemplo(completo({ weekday: 'TUESDAY' }), terca).pergunta, 'Terça tem jogo?');
});

test('erros 400 do backend levam ao campo, com o passo 1 primeiro', () => {
  const recusa = R.errosDoBackend({ 'group.name': ['objectionable'], 'game.venue.name': ['must be between 2 and 120 characters'] });
  assert.deepEqual(recusa.primeiro, { tela: 'jogo', campo: 'venue' });
  assert.equal(recusa.erros.name, 'Escolha outro nome para o grupo.');
  assert.ok(recusa.erros.venue);
  assert.deepEqual(R.errosDoBackend({ 'game.capacity': ['x'] }).primeiro, { tela: 'ajuste', campo: 'capacity' });
  // A cobrança não aparece no onboarding: erro nela vira o aviso genérico, não um campo que a pessoa não vê.
  for (const campo of ['game.noGameFee', 'game.gameFeeCents', 'group.monthlyFeeCents', 'group.monthlyDueDay']) {
    assert.equal(R.errosDoBackend({ [campo]: ['x'] }).primeiro, null, campo);
  }
  assert.equal(R.errosDoBackend({ timeZone: ['x'] }).primeiro, null, 'campo que a pessoa não vê vira erro genérico');
});

test('fuso do navegador, com America/Sao_Paulo quando não der para ler', () => {
  assert.equal(R.fusoDoNavegador({ DateTimeFormat: () => ({ resolvedOptions: () => ({ timeZone: 'America/Manaus' }) }) }), 'America/Manaus');
  assert.equal(R.fusoDoNavegador({ DateTimeFormat: () => { throw new Error('x'); } }), 'America/Sao_Paulo');
});

test('o horário define se o jogo de hoje será hoje ou na semana seguinte, inclusive na virada do ano', () => {
  const agora = new Date(2026, 11, 31, 19, 30);
  const r = completo({ startTime: '19:31' });
  assert.equal(R.resumo(r, agora).quando, 'Quinta, 31/12 às 19:31');
  r.startTime = '19:30';
  assert.equal(R.resumo(r, agora).quando, 'Quinta, 07/01 às 19:30');
  assert.equal(R.proximoJogo(r, agora).getFullYear(), 2027);
  r.startTime = '19:29';
  assert.equal(R.resumo(r, agora).quando, 'Quinta, 07/01 às 19:29');
  r.weekday = 'FRIDAY';
  assert.equal(R.resumo(r, agora).quando, 'Sexta, 01/01 às 19:29');
});

test('a recorrência é opcional, guardada no rascunho e enviada sem fixar uma data', () => {
  const storage = memoria();
  const agora = new Date(2026, 11, 15, 12);
  const r = completo({ localDate: '2026-12-24', venueAddress: 'Rua da Quadra, 123 - Santos, SP' });
  assert.equal(r.repeatWeekly, false);
  for (const semanal of [false, true, false]) {
    R.guardar(storage, { ...r, repeatWeekly: semanal });
    const salvo = R.carregar(storage);
    const jogo = R.pedido(salvo).game;
    assert.equal(salvo.repeatWeekly, semanal);
    assert.equal(jogo.repeatWeekly, semanal);
    assert.equal('localDate' in jogo, false);
    assert.equal('localDate' in salvo, false);
    assert.equal(R.exemplo(salvo, agora).dataCurta, 'quinta, 17/12');
    assert.equal(R.resumo(salvo, agora).diaHora, 'Quinta, 17/12 às 20:00');
    assert.equal(R.resumo(salvo, agora).quando, 'Quinta, 17/12 às 20:00' + (semanal ? ' · Toda semana' : ''));
    assert.deepEqual(jogo.venue, { name: 'Arena Central', address: r.venueAddress });
  }
  assert.equal(R.normalizar({ ...r, repeatWeekly: 'false' }).repeatWeekly, false);
  assert.deepEqual(R.pedido({ ...r, venueAddress: 'SP' }).game.venue, { name: 'Arena Central' });
});

test('o contrato da gravação segue aceitando mensalidade e diária (compatibilidade da API)', () => {
  const r = completo({ etapa: 'previa', feeMode: 'BOTH', monthlyFeeCents: 8000, gameFeeCents: 1550, monthlyDueDay: 7 });
  assert.equal(R.novo().monthlyDueDay, 10);
  assert.equal(R.valores(r).replace(/\u00a0/g, ' '), 'R$ 80,00/mês · R$ 15,50/jogo');
  assert.equal(R.etapaLiberada(r), 'previa');
  for (const feeMode of ['NONE', 'MONTHLY', 'CHARGE', 'BOTH']) {
    const pedido = R.pedido({ ...r, feeMode });
    const mensal = ['MONTHLY', 'BOTH'].includes(feeMode);
    const diaria = ['CHARGE', 'BOTH'].includes(feeMode);
    assert.equal(pedido.group.monthlyFeeCents, mensal ? 8000 : undefined);
    assert.equal(pedido.group.monthlyDueDay, mensal ? 7 : undefined);
    assert.equal(pedido.game.gameFeeCents, diaria ? 1550 : undefined);
    assert.equal(pedido.game.noGameFee, diaria ? undefined : true);
  }
});

test('rascunho de antes (com cobrança ou parado em #valor) chega sem cobrança e na prévia', () => {
  const antigo = completo({ etapa: 'valor', feeMode: 'BOTH', monthlyFeeCents: 7000, gameFeeCents: 1500, monthlyDueDay: 5 });
  const r = R.normalizar(antigo);
  assert.equal(r.draftId, antigo.draftId);
  assert.equal(r.etapa, 'previa');
  assert.equal(R.etapaLiberada(r), 'previa');
  assert.equal(r.feeMode, 'NONE');
  assert.equal(r.gameFeeCents, null);
  assert.equal(r.monthlyFeeCents, null);
  assert.equal(r.monthlyDueDay, 10);
  const pedido = R.pedido(r);
  assert.equal(pedido.game.noGameFee, true);
  assert.equal('gameFeeCents' in pedido.game, false);
  assert.equal('monthlyFeeCents' in pedido.group, false);
  // Parado em #valor sem dia ou local: volta à pergunta que falta, não pula para a prévia.
  assert.equal(R.etapaLiberada(R.normalizar({ ...antigo, venue: '' })), 'quando');
});
