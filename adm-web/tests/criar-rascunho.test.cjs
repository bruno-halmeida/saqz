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

test('rascunho novo já vem pronto: 12 vagas, quadra, sem diária, 20:00, e só falta dia e local', () => {
  const r = R.novo();
  assert.match(r.draftId, UUID_V4);
  assert.equal(r.capacity, 12);
  assert.equal(r.modality, 'COURT_VOLLEYBALL');
  assert.equal(r.feeMode, 'NONE');
  assert.equal(r.startTime, '20:00');
  assert.equal(r.weekday, null);
  assert.deepEqual(Object.keys(R.errosDoJogo(r)).sort(), ['venue', 'weekday']);
  assert.notEqual(R.novo().draftId, r.draftId);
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
  assert.equal(R.jogoCompleto(completo({ feeMode: 'CHARGE', gameFeeCents: null })), false, 'cobrar diária sem valor impede avançar');
  assert.deepEqual(R.errosDoAjuste(completo({ feeMode: 'CHARGE', gameFeeCents: 1500 })), {});
});

test('corpo da gravação segue o contrato da fatia 1, com o mesmo draftId', () => {
  const r = completo({ venue: '  Arena Central  ' });
  assert.deepEqual(R.pedido(r, 'America/Recife'), {
    draftId: r.draftId,
    timeZone: 'America/Recife',
    group: { name: 'Vôlei de quinta', modality: 'COURT_VOLLEYBALL' },
    game: { weekday: 'THURSDAY', startTime: '20:00', venue: { name: 'Arena Central' }, capacity: 12, noGameFee: true },
  });
  const comEndereco = R.pedido(completo({ venue: 'Arena Central', venueAddress: '  Av. Paulista, 1000 - São Paulo  ' }));
  assert.deepEqual(comEndereco.game.venue, { name: 'Arena Central', address: 'Av. Paulista, 1000 - São Paulo' });
  const enderecoCurto = R.pedido(completo({ venue: 'Arena Central', venueAddress: 'Rua' }));
  assert.deepEqual(enderecoCurto.game.venue, { name: 'Arena Central' }, 'endereço abaixo do mínimo não trava a gravação');
  const cobrando = R.pedido(completo({ feeMode: 'CHARGE', gameFeeCents: 2000, capacity: 18, modality: 'BEACH_VOLLEYBALL' }));
  assert.equal(cobrando.timeZone, 'America/Sao_Paulo');
  assert.deepEqual(cobrando.game, { weekday: 'THURSDAY', startTime: '20:00', venue: { name: 'Arena Central' }, capacity: 18, gameFeeCents: 2000 });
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

test('cartão do jogo: "Quintas, 20:00 · Arena Central" e "12 vagas · Quadra · Sem diária"', () => {
  assert.deepEqual(R.resumo(completo()), {
    titulo: 'Vôlei de quinta',
    quando: 'Quintas, 20:00',
    onde: 'Arena Central',
    quandoEOnde: 'Quintas, 20:00 · Arena Central',
    detalhes: '12 vagas · Quadra · Sem diária',
  });
  assert.equal(R.resumo(completo({ feeMode: 'CHARGE', gameFeeCents: 1500, modality: 'FOOTVOLLEY' })).detalhes, '12 vagas · Futevôlei · Diária R$ 15,00');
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

test('erros 400 do backend levam ao campo no passo 1', () => {
  const recusa = R.errosDoBackend({ 'group.name': ['objectionable'], 'game.venue.name': ['must be between 2 and 120 characters'] });
  assert.deepEqual(recusa.primeiro, { tela: 'jogo', campo: 'name' });
  assert.equal(recusa.erros.name, 'Escolha outro nome para o grupo.');
  assert.ok(recusa.erros.venue);
  assert.deepEqual(R.errosDoBackend({ 'game.capacity': ['x'] }).primeiro, { tela: 'jogo', campo: 'capacity' });
  assert.deepEqual(R.errosDoBackend({ 'game.noGameFee': ['x'] }).primeiro, { tela: 'jogo', campo: 'gameFeeCents' });
  assert.equal(R.errosDoBackend({ timeZone: ['x'] }).primeiro, null, 'campo que a pessoa não vê vira erro genérico');
});

test('fuso do navegador, com America/Sao_Paulo quando não der para ler', () => {
  assert.equal(R.fusoDoNavegador({ DateTimeFormat: () => ({ resolvedOptions: () => ({ timeZone: 'America/Manaus' }) }) }), 'America/Manaus');
  assert.equal(R.fusoDoNavegador({ DateTimeFormat: () => { throw new Error('x'); } }), 'America/Sao_Paulo');
});
