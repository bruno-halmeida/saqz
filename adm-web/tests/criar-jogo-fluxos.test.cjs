// Página do jogo (/criar/jogo/): os dois fluxos (fluxos.js) com uma API de mentira. Nada de rede, conta ou pagamento de verdade.
// Convidado: só grava no toque, sem duplicar. Acerto: abrir o link nunca cobra; Pix e cartão só no toque, com o mesmo
// requestId em toda repetição, valor conferido, resultado incerto consultado sem gerar outro código.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const L = require('../criar/jogo/logica.js');
const F = require('../criar/jogo/fluxos.js');

const GRUPO = '0b5f8a52-6c1e-4f3a-9d7b-2e4c6a8f0d11';
const JOGO = '7c3e1d90-2b4a-4e6f-8a1c-5d9e7f3b2a60';
const OUTRO_JOGO = 'a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d';
const C1 = '11111111-1111-4111-8111-111111111111';
const C2 = '22222222-2222-4222-8222-222222222222';
const C3 = '33333333-3333-4333-8333-333333333333';
const CODIGO_ID = '99999999-9999-4999-8999-999999999999';
const COD_CONVIDADO = 'AbCdEfGhIj-KlMnOpQrSt_UvWxYz0123456789AbCdE';
const COD_ACERTO = 'AbCdEfGh12345678';
const NBSP = ' ';
const PAYLOAD = '00020126580014br.gov.bcb.pix0136quadra@example.invalid5204000053039865406' + '50.00' + '5802BR5909SAQZ TESTE6009SAO PAULO62070503***6304ABCD';
const IMAGEM = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';
const CARTAO_URL = 'https://sandbox.asaas.com/checkoutSession/show?id=teste';
const CPF = '52998224725';

const esperar = async () => { for (let i = 0; i < 20; i++) await new Promise((r) => setImmediate(r)); };
function memoria() {
  const dados = new Map();
  return { dados, getItem: (k) => (dados.has(k) ? dados.get(k) : null), setItem: (k, v) => dados.set(k, String(v)), removeItem: (k) => dados.delete(k) };
}
const resp = (status, dados) => ({ status, ok: status >= 200 && status < 300, dados: dados === undefined ? null : dados });

/** API de mentira: rotas "MÉTODO caminho" → função (corpo, chamadaNúmero) → resposta. Guarda tudo o que foi chamado. */
function servidor(rotas) {
  const chamadas = [];
  const contagem = {};
  async function api(metodo, caminho, corpo) {
    const chave = metodo + ' ' + caminho;
    chamadas.push({ chave, metodo, caminho, corpo });
    contagem[chave] = (contagem[chave] || 0) + 1;
    const rota = rotas[chave];
    if (!rota) return resp(404, { code: 'NOT_FOUND' });
    return typeof rota === 'function' ? rota(corpo, contagem[chave]) : rota;
  }
  const quantas = (inicio) => chamadas.filter((c) => c.chave.startsWith(inicio)).length;
  return { api, chamadas, rotas, quantas };
}
/** Relógio de mentira: guarda o que foi agendado e roda sob demanda. */
function relogio() {
  const tarefas = [];
  return {
    tarefas,
    agendar(fn, ms) { const t = { fn, ms, cancelada: false, feita: false }; tarefas.push(t); return () => { t.cancelada = true; }; },
    pendentes: () => tarefas.filter((t) => !t.cancelada && !t.feita),
    async rodar() {
      const t = tarefas.find((x) => !x.cancelada && !x.feita);
      assert.ok(t, 'nada agendado');
      t.feita = true;
      await t.fn();
      await esperar();
      return t.ms;
    },
  };
}
function novoPedidos() {
  let n = 0;
  return L.criarPedidos(memoria(), () => 1000, () => `00000000-0000-4000-8000-${String(++n).padStart(12, '0')}`);
}
const agora = () => Date.parse('2026-12-15T12:00:00Z');

// =====================================================================================================================
// Convidado
// =====================================================================================================================
const jogo = (extra) => ({
  id: JOGO, groupId: GRUPO, title: 'Vôlei do Parque', venue: { name: 'Arena Sol', court: 'Quadra 2' },
  localDate: '2026-12-19', localTime: '19:00:00', startsAt: '2026-12-19T22:00:00Z', status: 'PUBLISHED', gameFeeCents: 2500, noGameFee: false, ...extra,
});
const presenca = (status, positions) => ({ ownAttendance: status ? { memberId: C1, status } : null, positions: positions || null });
const posicoesDoJogo = [{ position: 'PONTA', slots: 2 }, { position: 'CENTRAL', slots: 2 }, { position: 'OPOSTO', slots: 1 }];
const rotaDoJogo = `/api/groups/${GRUPO}/games/${JOGO}`;

function convidado(opcoes = {}) {
  const rotas = {
    'POST /api/attendance-links/resolve': resp(200, { groupId: GRUPO, gameId: JOGO }),
    ['GET ' + rotaDoJogo]: resp(200, jogo()),
    ['GET ' + rotaDoJogo + '/attendance']: resp(200, presenca('CONFIRMED')),
    ['GET /api/groups/' + GRUPO]: resp(200, { id: GRUPO, name: 'Vôlei do Parque', role: 'ATHLETE' }),
    ['POST ' + rotaDoJogo + '/attendance/guests']: (corpo) => resp(201, { memberId: C1, guestSeq: 1, displayName: corpo.displayName, status: 'WAITLISTED', waitlistPosition: 2, position: corpo.position || null }),
    ...(opcoes.rotas || {}),
  };
  const s = servidor(rotas);
  const pintados = [];
  const sessoes = [];
  const pedidos = opcoes.pedidos || novoPedidos();
  const fluxo = F.criarConvidado({
    api: s.api, codigo: COD_CONVIDADO, pedidos, agora: opcoes.agora || agora,
    pintar: (e) => pintados.push(JSON.parse(JSON.stringify(e))), sessaoExpirou: () => sessoes.push(1),
  });
  return { ...s, fluxo, pintados, sessoes, pedidos };
}

test('convidado: abrir o link resolve, lê o jogo, a presença e o grupo, mostra o formulário e NÃO grava nada', async () => {
  const c = convidado();
  await c.fluxo.iniciar();
  await esperar();
  assert.deepEqual(c.chamadas.map((x) => x.chave), [
    'POST /api/attendance-links/resolve',
    'GET ' + rotaDoJogo,
    'GET ' + rotaDoJogo + '/attendance',
    'GET /api/groups/' + GRUPO,
  ]);
  assert.deepEqual(c.chamadas[0].corpo, { code: COD_CONVIDADO });
  const e = c.fluxo.estado();
  assert.equal(e.tela, 'formulario');
  assert.equal(e.grupo, 'Vôlei do Parque');
  assert.equal(e.quando, 'Sábado, 19/12 às 19:00');
  assert.equal(e.local, 'Arena Sol · Quadra 2');
  assert.equal(e.taxa.texto, `Se a pessoa conseguir uma vaga, a diária de R$${NBSP}25,00 fica por sua conta.`);
  assert.deepEqual(e.posicoes, []);
  assert.equal(c.quantas('POST /api/groups'), 0, 'nenhuma gravação antes do toque');
  assert.equal(c.pintados[0].tela, 'carregando');
});

test('convidado: anfitrião que ainda não respondeu Vou vê a orientação e, depois de responder, "verificar" libera sem gastar outro código', async () => {
  let respondeu = false;
  const c = convidado({ rotas: { ['GET ' + rotaDoJogo + '/attendance']: () => resp(200, presenca(respondeu ? 'WAITLISTED' : 'DECLINED')) } });
  await c.fluxo.iniciar();
  await esperar();
  assert.equal(c.fluxo.estado().tela, 'sem-resposta');
  await c.fluxo.enviar('Rafa', '');
  assert.equal(c.quantas('POST /api/groups'), 0, 'sem confirmar ou esperar, nem o formulário abre');
  respondeu = true;
  await c.fluxo.verificar();
  await esperar();
  assert.equal(c.fluxo.estado().tela, 'formulario');
  assert.equal(c.quantas('POST /api/attendance-links/resolve'), 1, 'o código só é resolvido uma vez');
});

test('convidado: jogo por posição exige escolher a posição entre as que o jogo tem, e a envia', async () => {
  const c = convidado({ rotas: { ['GET ' + rotaDoJogo + '/attendance']: resp(200, presenca('CONFIRMED', posicoesDoJogo)) } });
  await c.fluxo.iniciar();
  await esperar();
  assert.deepEqual(c.fluxo.estado().posicoes.map((p) => p.valor), ['PONTA', 'CENTRAL', 'OPOSTO']);
  await c.fluxo.enviar('Nina', '');
  assert.equal(c.fluxo.estado().campos.posicao, 'Escolha a posição do convidado.');
  await c.fluxo.enviar('Nina', 'LEVANTADOR');
  assert.equal(c.fluxo.estado().campos.posicao, 'Escolha a posição do convidado.', 'posição que o jogo não tem');
  assert.equal(c.quantas('POST /api/groups'), 0);
  await c.fluxo.enviar('Nina', 'PONTA');
  await esperar();
  const post = c.chamadas.find((x) => x.chave === 'POST ' + rotaDoJogo + '/attendance/guests');
  assert.deepEqual(Object.keys(post.corpo).sort(), ['displayName', 'position', 'requestId']);
  assert.equal(post.corpo.position, 'PONTA');
  assert.equal(c.fluxo.estado().convidado.posicao, 'Ponteiro(a)');
});

test('convidado: nome inválido não chega ao servidor; jogo sem posições não manda position', async () => {
  const c = convidado();
  await c.fluxo.iniciar();
  await esperar();
  await c.fluxo.enviar('R', '');
  assert.equal(c.fluxo.estado().campos.nome, 'Use pelo menos duas letras no nome.');
  await c.fluxo.enviar('   ', '');
  assert.equal(c.fluxo.estado().campos.nome, 'Digite o nome do convidado.');
  assert.equal(c.quantas('POST /api/groups'), 0);
  await c.fluxo.enviar('  Rafa   Souza ', 'PONTA');
  await esperar();
  const post = c.chamadas.find((x) => x.chave.endsWith('/attendance/guests'));
  assert.deepEqual(post.corpo, { requestId: post.corpo.requestId, displayName: 'Rafa Souza' });
  assert.ok(L.ehUuid(post.corpo.requestId));
});

test('convidado: sucesso entra na lista de espera, mostra a mensagem e não envia, abre nem compartilha nada sozinho', async () => {
  const c = convidado();
  await c.fluxo.iniciar();
  await esperar();
  await c.fluxo.enviar('Nina', '');
  await esperar();
  const e = c.fluxo.estado();
  assert.equal(e.tela, 'sucesso');
  assert.deepEqual(e.convidado, { nome: 'Nina', status: 'WAITLISTED', posicao: '' });
  assert.equal(e.mensagem, 'Oi, Nina! 🏐 Coloquei seu nome na lista de espera do Vôlei do Parque: sábado, 19/12 às 19:00, em Arena Sol · Quadra 2. Te aviso se a vaga sair!');
  assert.equal(c.quantas('POST /api/groups'), 1);
  assert.equal(c.chamadas.every((x) => !/whatsapp|wa\.me|share/i.test(x.caminho)), true, 'nenhuma chamada de envio');
  assert.equal(e.enviando, false);
});

test('convidado: dois toques seguidos geram um único pedido (o botão trava enquanto envia)', async () => {
  let solta;
  const c = convidado({ rotas: { ['POST ' + rotaDoJogo + '/attendance/guests']: () => new Promise((r) => { solta = () => r(resp(201, { memberId: C1, guestSeq: 1, displayName: 'Nina', status: 'WAITLISTED' })); }) } });
  await c.fluxo.iniciar();
  await esperar();
  const a = c.fluxo.enviar('Nina', '');
  const b = c.fluxo.enviar('Nina', '');
  const d = c.fluxo.enviar('Outro nome', '');
  assert.equal(c.fluxo.estado().enviando, true);
  await Promise.all([b, d]);
  solta();
  await a;
  await esperar();
  assert.equal(c.quantas('POST /api/groups'), 1);
  assert.equal(c.fluxo.estado().tela, 'sucesso');
});

test('convidado: falha de rede ou 503 mantém o formulário e repete o MESMO requestId; outro nome é outro pedido', async () => {
  const falhas = [resp(0, null), resp(503, { code: 'SERVICE_UNAVAILABLE' })];
  const c = convidado({ rotas: { ['POST ' + rotaDoJogo + '/attendance/guests']: (corpo) => falhas.shift() || resp(201, { memberId: C1, guestSeq: 1, displayName: corpo.displayName, status: 'WAITLISTED' }) } });
  await c.fluxo.iniciar();
  await esperar();
  await c.fluxo.enviar('Nina', '');
  assert.equal(c.fluxo.estado().tela, 'formulario');
  assert.match(c.fluxo.estado().aviso.texto, /Não deu para confirmar se o convidado entrou/);
  assert.doesNotMatch(c.fluxo.estado().aviso.texto, /nada é cobrado/i);
  await c.fluxo.enviar('Nina', '');
  assert.equal(c.fluxo.estado().tela, 'formulario');
  await c.fluxo.enviar('Nina', '');
  assert.equal(c.fluxo.estado().tela, 'sucesso');
  const ids = c.chamadas.filter((x) => x.chave.endsWith('/attendance/guests')).map((x) => x.corpo.requestId);
  assert.equal(ids.length, 3);
  assert.equal(new Set(ids).size, 1, 'as três tentativas levaram o mesmo requestId');
});

test('convidado: depois do sucesso, "adicionar outro" com o mesmo nome é um pedido novo (não é o mesmo convidado)', async () => {
  const c = convidado();
  await c.fluxo.iniciar();
  await esperar();
  await c.fluxo.enviar('Rafa', '');
  await esperar();
  c.fluxo.outro();
  assert.equal(c.fluxo.estado().tela, 'formulario');
  assert.equal(c.fluxo.estado().convidado, null);
  await c.fluxo.enviar('Rafa', '');
  await esperar();
  const ids = c.chamadas.filter((x) => x.chave.endsWith('/attendance/guests')).map((x) => x.corpo.requestId);
  assert.equal(ids.length, 2);
  assert.notEqual(ids[0], ids[1]);
});

test('convidado: recarregar a página no meio da falha continua com o mesmo requestId (guardado na sessão da aba)', async () => {
  const sessao = memoria();
  let n = 0;
  const gera = () => `00000000-0000-4000-8000-${String(++n).padStart(12, '0')}`;
  const falha = { ['POST ' + rotaDoJogo + '/attendance/guests']: resp(0, null) };
  const a = convidado({ pedidos: L.criarPedidos(sessao, () => 1000, gera), rotas: falha });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.enviar('Nina', '');
  const depois = convidado({ pedidos: L.criarPedidos(sessao, () => 2000, gera), rotas: falha });
  await depois.fluxo.iniciar();
  await esperar();
  await depois.fluxo.enviar('Nina', '');
  const id = (x) => x.chamadas.find((y) => y.chave.endsWith('/attendance/guests')).corpo.requestId;
  assert.equal(id(depois), id(a));
});

test('convidado: respostas definitivas do servidor (anfitrião fora, lista fechada, nome recusado, conta fora do jogo, plano pausado)', async () => {
  const guests = 'POST ' + rotaDoJogo + '/attendance/guests';
  async function com(resposta, nome = 'Nina') {
    const c = convidado({ rotas: { [guests]: resposta } });
    await c.fluxo.iniciar();
    await esperar();
    await c.fluxo.enviar(nome, '');
    await esperar();
    return c;
  }
  let c = await com(resp(409, { code: 'ATTENDANCE_HOST_NOT_GOING' }));
  assert.equal(c.fluxo.estado().tela, 'sem-resposta');
  c = await com(resp(409, { code: 'ATTENDANCE_FROZEN' }));
  assert.equal(c.fluxo.estado().tela, 'erro');
  assert.equal(c.fluxo.estado().erro.titulo, 'A lista deste jogo está fechada');
  c = await com(resp(400, { code: 'VALIDATION_FAILED', fieldErrors: { displayName: ['is required or invalid'] } }));
  assert.equal(c.fluxo.estado().tela, 'formulario');
  assert.equal(c.fluxo.estado().campos.nome, 'Esse nome não foi aceito. Escreva só o nome da pessoa.');
  c = await com(resp(404, { code: 'GAME_NOT_FOUND' }));
  assert.equal(c.fluxo.estado().erro.trocar, true);
  c = await com(resp(403, { code: 'SUBSCRIPTION_REQUIRED' }));
  assert.equal(c.fluxo.estado().erro.titulo, 'A lista deste grupo está pausada');
  c = await com(resp(403, { code: 'ACCOUNT_SUSPENDED' }));
  assert.equal(c.fluxo.estado().erro.trocar, true);
  c = await com(resp(400, { code: 'VALIDATION_FAILED', fieldErrors: { displayName: ['must be between 2 and 80 characters without controls'] } }));
  assert.equal(c.fluxo.estado().erro.titulo, 'O nome desta conta não foi aceito');
  // Nome recusado: a próxima tentativa (outro nome ou o mesmo corrigido) é outro pedido.
  const recusado = await com(resp(400, { code: 'VALIDATION_FAILED', fieldErrors: { displayName: ['is required or invalid'] } }));
  const antes = recusado.chamadas.filter((x) => x.chave === guests)[0].corpo.requestId;
  await recusado.fluxo.enviar('Nina', '');
  assert.notEqual(recusado.chamadas.filter((x) => x.chave === guests)[1].corpo.requestId, antes);
});

test('convidado: 401 depois de renovar o token pede o login de novo, sem mostrar erro de tela', async () => {
  const c = convidado({ rotas: { 'POST /api/attendance-links/resolve': resp(401, { code: 'AUTHENTICATION_REQUIRED' }) } });
  await c.fluxo.iniciar();
  await esperar();
  assert.equal(c.sessoes.length, 1);
  assert.notEqual(c.fluxo.estado().tela, 'erro');
  const g = convidado({ rotas: { ['POST ' + rotaDoJogo + '/attendance/guests']: resp(401, {}) } });
  await g.fluxo.iniciar();
  await esperar();
  await g.fluxo.enviar('Nina', '');
  assert.equal(g.sessoes.length, 1);
});

test('convidado: link sem jogo, com motivo ou com limite: cada erro com o texto certo, e só o passageiro oferece tentar de novo', async () => {
  const resolver = (r) => ({ 'POST /api/attendance-links/resolve': r });
  async function erro(r) {
    const c = convidado({ rotas: resolver(r) });
    await c.fluxo.iniciar();
    await esperar();
    assert.equal(c.fluxo.estado().tela, 'erro');
    assert.equal(c.quantas('GET'), 0, 'sem link válido, nada mais é lido');
    return c.fluxo.estado().erro;
  }
  const invalido = await erro(resp(404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED' }));
  assert.equal(invalido.titulo, 'Este link não abriu para esta conta');
  assert.equal(invalido.trocar, true);
  assert.equal(invalido.tentar, false);
  assert.equal((await erro(resp(404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED', reason: 'GAME_STARTED' }))).titulo, 'Este jogo já começou');
  assert.equal((await erro(resp(404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED', reason: 'GAME_CANCELLED' }))).titulo, 'Este jogo foi cancelado');
  const naoPublicado = await erro(resp(404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED', reason: 'GAME_UNPUBLISHED' }));
  assert.equal(naoPublicado.tentar, true);
  const limite = await erro(resp(429, { code: 'ATTENDANCE_LINK_ATTEMPT_LIMIT', retryAfterSeconds: 300 }));
  assert.match(limite.texto, /5 minutos/);
  assert.equal(limite.tentar, false);
  assert.equal((await erro(resp(503, { code: 'ATTENDANCE_LINK_UNAVAILABLE' }))).tentar, true);
  assert.equal((await erro(resp(0, null))).titulo, 'Sem conexão com o Saqz');
});

test('convidado: jogo cancelado, rascunho ou começado visto na leitura também fecha a tela; falha ao ler tenta de novo sem novo código', async () => {
  for (const [extra, titulo] of [[{ status: 'CANCELLED' }, 'Este jogo foi cancelado'], [{ status: 'DRAFT' }, 'A lista deste jogo ainda não abriu'], [{ startsAt: '2026-12-15T11:00:00Z' }, 'Este jogo já começou']]) {
    const c = convidado({ rotas: { ['GET ' + rotaDoJogo]: resp(200, jogo(extra)) } });
    await c.fluxo.iniciar();
    await esperar();
    assert.equal(c.fluxo.estado().erro.titulo, titulo);
  }
  let falha = true;
  const c = convidado({ rotas: { ['GET ' + rotaDoJogo + '/attendance']: () => (falha ? resp(503, null) : resp(200, presenca('CONFIRMED'))) } });
  await c.fluxo.iniciar();
  await esperar();
  assert.equal(c.fluxo.estado().erro.acao, 'verificar');
  falha = false;
  await c.fluxo.verificar();
  await esperar();
  assert.equal(c.fluxo.estado().tela, 'formulario');
  assert.equal(c.quantas('POST /api/attendance-links/resolve'), 1);
  const fora = convidado({ rotas: { ['GET ' + rotaDoJogo]: resp(404, { code: 'GAME_NOT_FOUND' }) } });
  await fora.fluxo.iniciar();
  await esperar();
  assert.equal(fora.fluxo.estado().erro.trocar, true);
});

test('convidado: o nome do grupo cai para o título do jogo se a leitura do grupo falha; sem diária, o texto não fala em taxa', async () => {
  const c = convidado({ rotas: { ['GET /api/groups/' + GRUPO]: resp(403, { code: 'ACCESS_FORBIDDEN' }), ['GET ' + rotaDoJogo]: resp(200, jogo({ title: 'Vôlei de sábado', noGameFee: true, gameFeeCents: null })) } });
  await c.fluxo.iniciar();
  await esperar();
  const e = c.fluxo.estado();
  assert.equal(e.tela, 'formulario');
  assert.equal(e.grupo, 'Vôlei de sábado');
  assert.equal(e.taxa.texto, 'Este jogo não tem diária.');
});

test('convidado: depois de encerrar (trocar de conta), respostas atrasadas não mexem na tela', async () => {
  let solta;
  const c = convidado({ rotas: { ['GET ' + rotaDoJogo]: () => new Promise((r) => { solta = () => r(resp(200, jogo())); }) } });
  const andamento = c.fluxo.iniciar();
  await esperar();
  const antes = c.pintados.length;
  c.fluxo.encerrar();
  solta();
  await andamento;
  await esperar();
  assert.equal(c.pintados.length, antes);
  assert.equal(c.fluxo.estado().tela, 'carregando');
});

// =====================================================================================================================
// Acerto
// =====================================================================================================================
const cobranca = (extra) => ({ chargeId: C1, kind: 'GAME', gameId: JOGO, billingMonth: null, guestName: null, dueDate: '2026-12-19', payableCents: 2500, overdue: false, ...extra });
const mensal = (extra) => cobranca({ chargeId: C1, kind: 'MONTHLY', gameId: null, billingMonth: '2026-12-01', dueDate: '2026-12-15', payableCents: 9000, ...extra });
const me = (extra) => ({
  active: true, payeeName: 'Léo Martins', methods: ['PIX', 'CARD'], pixReady: true, hasDocument: false, groupName: 'Vôlei do Parque',
  openCharges: [cobranca({ chargeId: C2 }), cobranca({ chargeId: C3, guestName: 'Rafa' })], totalCents: 5000, recurrence: null, ...extra,
});
const env = (valor, requestId = C1) => resp(200, { value: valor, requestId });
const erroEnv = (status, error) => resp(status, { error, requestId: C1 });
const codigoPix = (extra) => ({ codeId: CODIGO_ID, method: 'PIX', amountCents: 5000, chargeIds: [C2, C3], status: 'PENDING', pix: { payload: PAYLOAD, image: IMAGEM }, card: null, ...extra });
const codigoCartao = (extra) => ({ codeId: CODIGO_ID, method: 'CARD', amountCents: 5000, chargeIds: [C2, C3], status: 'PENDING', pix: null, card: { checkoutUrl: CARTAO_URL }, ...extra });
const rotaCodigos = `/api/receivables/groups/${GRUPO}/payment-codes`;
const rotaCodigo = `/api/receivables/payment-codes/${CODIGO_ID}`;

function acerto(opcoes = {}) {
  const alvo = opcoes.alvo || { groupId: GRUPO, gameId: JOGO, billingMonth: null, groupName: 'Vôlei do Parque' };
  const rotas = {
    ['GET /api/receivables/settle-links/' + COD_ACERTO]: env(alvo),
    ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me()),
    ['POST ' + rotaCodigos]: (corpo) => env(corpo.method === 'PIX' ? codigoPix() : codigoCartao(), corpo.requestId),
    'PUT /api/receivables/me/document': (corpo) => env({ hasDocument: true }, corpo.requestId),
    ['GET ' + rotaCodigo]: () => env(codigoPix()),
    ...(opcoes.rotas || {}),
  };
  const s = servidor(rotas);
  const r = relogio();
  const pedidos = opcoes.pedidos || novoPedidos();
  const sessoes = [];
  let u = 0;
  const fluxo = F.criarAcerto({
    api: s.api, codigo: COD_ACERTO, pedidos, agora, agendar: r.agendar, uuid: () => `00000000-0000-4000-9000-${String(++u).padStart(12, '0')}`,
    pintar: () => {}, sessaoExpirou: () => sessoes.push(1),
  });
  return { ...s, fluxo, relogio: r, sessoes, pedidos };
}
const postsDeCodigo = (a) => a.chamadas.filter((x) => x.chave === 'POST ' + rotaCodigos);

test('acerto: abrir o link lê o destino e as cobranças e NÃO cria código, não grava CPF nem cobra', async () => {
  const a = acerto();
  await a.fluxo.iniciar();
  await esperar();
  assert.deepEqual(a.chamadas.map((x) => x.chave), ['GET /api/receivables/settle-links/' + COD_ACERTO, 'GET /api/receivables/groups/' + GRUPO + '/me']);
  const e = a.fluxo.estado();
  assert.equal(e.tela, 'pagar');
  assert.equal(e.fase, 'escolha');
  assert.equal(e.codigo, null);
  assert.equal(e.podePagar, true);
  assert.deepEqual(e.metodos, ['PIX', 'CARD']);
  assert.equal(e.cabecalho.titulo, 'Pagar meu jogo');
  assert.equal(e.cabecalho.assunto, 'Jogo de sábado · 19/12');
  assert.equal(e.grupo, 'Vôlei do Parque');
  assert.equal(e.resumo.total, `R$${NBSP}50,00`);
  assert.deepEqual(e.resumo.linhas.map((l) => l.rotulo), ['Sua diária', 'Convidado: Rafa']);
  assert.equal(e.resumo.destinatario, 'Quem recebe: Léo Martins, organizador');
  assert.equal(a.chamadas.filter((x) => x.metodo !== 'GET').length, 0);
  assert.equal(a.relogio.pendentes().length, 0, 'nada fica consultando antes do toque');
});

test('acerto: só as cobranças do jogo do link entram (a do atleta e dos convidados dele); o resto do que ele deve fica de fora', async () => {
  const a = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ openCharges: [
    cobranca({ chargeId: C2 }), cobranca({ chargeId: C3, guestName: 'Rafa' }),
    cobranca({ chargeId: '44444444-4444-4444-8444-444444444444', gameId: OUTRO_JOGO, payableCents: 9900 }),
    mensal({ chargeId: '55555555-5555-4555-8555-555555555555' }),
  ] })) } });
  await a.fluxo.iniciar();
  await esperar();
  assert.equal(a.fluxo.estado().resumo.total, `R$${NBSP}50,00`);
  await a.fluxo.gerar();
  await esperar();
  assert.deepEqual(postsDeCodigo(a)[0].corpo.chargeIds, [C2, C3]);
});

test('acerto: mensalidade do mês exato; outro mês e diárias não entram, e o topo mostra mês e vencimento uma vez', async () => {
  const a = acerto({
    alvo: { groupId: GRUPO, gameId: null, billingMonth: '2026-12-01' },
    rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ openCharges: [mensal(), mensal({ chargeId: C2, billingMonth: '2026-11-01', dueDate: '2026-11-15' }), cobranca({ chargeId: C3 })] })) },
  });
  await a.fluxo.iniciar();
  await esperar();
  const e = a.fluxo.estado();
  assert.equal(e.tela, 'pagar');
  assert.equal(e.cabecalho.titulo, 'Pagar mensalidade');
  assert.equal(e.cabecalho.assunto, 'Mensalidade de dezembro · vence em 15/12');
  assert.equal(e.resumo.exibirLinhas, false, 'uma cobrança: só o total e quem recebe');
  assert.equal(e.resumo.total, `R$${NBSP}90,00`);
  await a.fluxo.gerar();
  await esperar();
  assert.deepEqual(postsDeCodigo(a)[0].corpo.chargeIds, [C1]);
});

test('acerto: destino inválido (jogo e mês juntos, nenhum, ids ruins) ou grupo que não bate vira link inválido, sem ler cobranças', async () => {
  for (const alvo of [
    { groupId: GRUPO, gameId: JOGO, billingMonth: '2026-12-01' }, { groupId: GRUPO }, { groupId: 'x', gameId: JOGO }, { groupId: GRUPO, gameId: 'x' }, { groupId: GRUPO, billingMonth: '2026-99-01' },
  ]) {
    const a = acerto({ alvo });
    await a.fluxo.iniciar();
    await esperar();
    const e = a.fluxo.estado();
    assert.equal(e.tela, 'erro', JSON.stringify(alvo));
    assert.equal(e.erro.titulo, 'Não achamos este pagamento nesta conta');
    assert.equal(e.erro.trocar, true);
    assert.equal(a.quantas('GET /api/receivables/groups'), 0);
  }
  for (const resposta of [erroEnv(404, 'NOT_FOUND'), resp(404, { error: 'NOT_FOUND', requestId: C1 })]) {
    const a = acerto({ rotas: { ['GET /api/receivables/settle-links/' + COD_ACERTO]: resposta } });
    await a.fluxo.iniciar();
    await esperar();
    assert.equal(a.fluxo.estado().erro.titulo, 'Não achamos este pagamento nesta conta');
  }
  const naoMembro = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: erroEnv(404, 'NOT_FOUND') } });
  await naoMembro.fluxo.iniciar();
  await esperar();
  assert.equal(naoMembro.fluxo.estado().erro.trocar, true);
});

test('acerto: sem dívida mostra "nada em aberto"; grupo sem recebimento e sem meios mostram o que fazer; nada permite pagar', async () => {
  const sem = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ openCharges: [], totalCents: 0 })) } });
  await sem.fluxo.iniciar();
  await esperar();
  assert.equal(sem.fluxo.estado().tela, 'vazio');
  assert.equal(sem.fluxo.estado().podePagar, false);
  await sem.fluxo.gerar();
  assert.equal(postsDeCodigo(sem).length, 0);

  const inativo = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ active: false, methods: [] })) } });
  await inativo.fluxo.iniciar();
  await esperar();
  assert.equal(inativo.fluxo.estado().tela, 'inativo');
  assert.match(inativo.fluxo.estado().inativo, /direto com o organizador/);
  assert.equal(inativo.fluxo.estado().resumo.total, `R$${NBSP}50,00`);
  await inativo.fluxo.gerar();
  assert.equal(postsDeCodigo(inativo).length, 0);

  const semMeios = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ methods: ['PIX'], pixReady: false })) } });
  await semMeios.fluxo.iniciar();
  await esperar();
  assert.equal(semMeios.fluxo.estado().tela, 'inativo');
  assert.match(semMeios.fluxo.estado().inativo, /ainda estão sendo preparados/);
});

test('acerto: cobrança malformada no alvo, 503 e sem rede param em erro que oferece tentar de novo; nada é gerado', async () => {
  const ruim = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ openCharges: [cobranca({ chargeId: C2, payableCents: 0 })] })) } });
  await ruim.fluxo.iniciar();
  await esperar();
  assert.equal(ruim.fluxo.estado().tela, 'erro');
  assert.equal(ruim.fluxo.estado().erro.tentar, true);
  for (const resposta of [resp(503, null), resp(0, null)]) {
    const a = acerto({ rotas: { ['GET /api/receivables/settle-links/' + COD_ACERTO]: resposta } });
    await a.fluxo.iniciar();
    await esperar();
    assert.equal(a.fluxo.estado().erro.tentar, true);
  }
  const sessao = acerto({ rotas: { ['GET /api/receivables/settle-links/' + COD_ACERTO]: resp(401, {}) } });
  await sessao.fluxo.iniciar();
  await esperar();
  assert.equal(sessao.sessoes.length, 1);
});

test('acerto: Pix só no toque, com requestId, meio e cobranças; o código aparece e a espera começa', async () => {
  const a = acerto();
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  const posts = postsDeCodigo(a);
  assert.equal(posts.length, 1);
  assert.deepEqual(Object.keys(posts[0].corpo).sort(), ['chargeIds', 'method', 'requestId']);
  assert.equal(posts[0].corpo.method, 'PIX');
  assert.deepEqual(posts[0].corpo.chargeIds, [C2, C3]);
  assert.ok(L.ehUuid(posts[0].corpo.requestId));
  const e = a.fluxo.estado();
  assert.equal(e.fase, 'aguardando');
  assert.equal(e.codigo.pix.payload, PAYLOAD);
  assert.equal(e.codigo.pix.imagem, IMAGEM);
  assert.equal(e.codigo.preparando, false);
  assert.equal(a.relogio.pendentes().length, 1);
  assert.equal(a.relogio.pendentes()[0].ms, F.CONSULTA_MS);
});

test('acerto: duplo toque em "Gerar código Pix" faz um único pedido', async () => {
  let solta;
  const a = acerto({ rotas: { ['POST ' + rotaCodigos]: (corpo) => new Promise((r) => { solta = () => r(env(codigoPix(), corpo.requestId)); }) } });
  await a.fluxo.iniciar();
  await esperar();
  const p1 = a.fluxo.gerar();
  const p2 = a.fluxo.gerar();
  const p3 = a.fluxo.gerar();
  solta();
  await Promise.all([p1, p2, p3]);
  await esperar();
  assert.equal(postsDeCodigo(a).length, 1);
});

test('acerto: a consulta do código espera o pagamento e confirma quando o servidor diz PAID; o código pago some da tela', async () => {
  let status = 'PENDING';
  const a = acerto({ rotas: { ['GET ' + rotaCodigo]: () => env(codigoPix({ status })) } });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  await a.relogio.rodar();
  assert.equal(a.fluxo.estado().fase, 'aguardando');
  assert.equal(a.relogio.pendentes().length, 1, 'segue esperando');
  status = 'PAID';
  await a.relogio.rodar();
  const e = a.fluxo.estado();
  assert.equal(e.tela, 'pago');
  assert.equal(e.codigo, null);
  assert.equal(a.relogio.pendentes().length, 0);
  assert.equal(a.quantas('GET ' + rotaCodigo), 2);
});

test('acerto: código vencido pede outro; "gerar outro" relê as cobranças e usa um requestId novo', async () => {
  let consulta = 0;
  const a = acerto({ rotas: { ['GET ' + rotaCodigo]: () => env(codigoPix({ status: ++consulta === 1 ? 'EXPIRED' : 'PENDING' })) } });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  const primeiro = postsDeCodigo(a)[0].corpo.requestId;
  await a.relogio.rodar();
  assert.equal(a.fluxo.estado().fase, 'expirado');
  assert.equal(a.fluxo.estado().codigo, null);
  await a.fluxo.recarregar();
  await esperar();
  assert.equal(a.fluxo.estado().fase, 'escolha');
  assert.equal(a.quantas('GET /api/receivables/groups/' + GRUPO + '/me'), 2);
  await a.fluxo.gerar();
  await esperar();
  const posts = postsDeCodigo(a);
  assert.equal(posts.length, 2);
  assert.notEqual(posts[1].corpo.requestId, primeiro);
});

test('acerto: falha ao gerar (503, sem rede) repete o MESMO requestId; só um resultado definitivo troca o id', async () => {
  const respostas = [erroEnv(503, 'PROVIDER_UNAVAILABLE'), resp(0, null)];
  const a = acerto({ rotas: { ['POST ' + rotaCodigos]: (corpo) => respostas.shift() || env(codigoPix(), corpo.requestId) } });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  assert.equal(a.fluxo.estado().fase, 'escolha');
  assert.match(a.fluxo.estado().aviso.texto, /Tente de novo em instantes/);
  assert.doesNotMatch(a.fluxo.estado().aviso.texto, /cobrad[ao]s? duas vezes|nada foi cobrado/i);
  await a.fluxo.gerar();
  await a.fluxo.gerar();
  await esperar();
  const ids = postsDeCodigo(a).map((x) => x.corpo.requestId);
  assert.equal(ids.length, 3);
  assert.equal(new Set(ids).size, 1);
  assert.equal(a.fluxo.estado().fase, 'aguardando');
});

test('acerto: o mesmo pedido volta depois de recarregar a página (requestId da sessão da aba)', async () => {
  const sessao = memoria();
  let n = 0;
  const gera = () => `00000000-0000-4000-8000-${String(++n).padStart(12, '0')}`;
  const falha = { ['POST ' + rotaCodigos]: resp(0, null) };
  const a = acerto({ pedidos: L.criarPedidos(sessao, () => 1000, gera), rotas: falha });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  const b = acerto({ pedidos: L.criarPedidos(sessao, () => 2000, gera), rotas: falha });
  await b.fluxo.iniciar();
  await esperar();
  await b.fluxo.gerar();
  assert.equal(postsDeCodigo(b)[0].corpo.requestId, postsDeCodigo(a)[0].corpo.requestId);
});

test('acerto: resultado pendente (202) repete o MESMO pedido, sem gerar outro código, e devolve o controle depois de algumas tentativas', async () => {
  const a = acerto({ rotas: { ['POST ' + rotaCodigos]: erroEnv(202, 'RESULT_PENDING') } });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  assert.equal(a.fluxo.estado().fase, 'pendente');
  assert.match(a.fluxo.estado().aviso.texto, /confirmando o seu pedido/);
  while (a.relogio.pendentes().length) await a.relogio.rodar();
  const ids = postsDeCodigo(a).map((x) => x.corpo.requestId);
  assert.ok(ids.length >= 4);
  assert.equal(new Set(ids).size, 1);
  assert.equal(a.fluxo.estado().fase, 'escolha');
  assert.match(a.fluxo.estado().aviso.texto, /Ainda estamos confirmando/);
  assert.doesNotMatch(a.fluxo.estado().aviso.texto, /nada é cobrado/i);
  // Resolveu na segunda tentativa: segue para a espera do pagamento.
  let vez = 0;
  const b = acerto({ rotas: { ['POST ' + rotaCodigos]: (corpo) => (++vez === 1 ? erroEnv(202, 'RESULT_PENDING') : env(codigoPix(), corpo.requestId)) } });
  await b.fluxo.iniciar();
  await esperar();
  await b.fluxo.gerar();
  await b.relogio.rodar();
  assert.equal(b.fluxo.estado().fase, 'aguardando');
  assert.equal(new Set(postsDeCodigo(b).map((x) => x.corpo.requestId)).size, 1);
});

test('acerto: código PENDING sem Pix ou link (servidor ainda criando) só consulta o mesmo codeId, poucas vezes, e nunca pede outro', async () => {
  let consultas = 0;
  const a = acerto({
    rotas: {
      ['POST ' + rotaCodigos]: (corpo) => env(codigoPix({ pix: null }), corpo.requestId),
      ['GET ' + rotaCodigo]: () => (++consultas < 3 ? env(codigoPix({ pix: null })) : env(codigoPix())),
    },
  });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  let e = a.fluxo.estado();
  assert.equal(e.fase, 'aguardando');
  assert.equal(e.codigo.preparando, true);
  assert.equal(e.codigo.pix, null);
  assert.equal(a.relogio.pendentes()[0].ms, F.PREPARO_MS);
  await a.relogio.rodar();
  await a.relogio.rodar();
  assert.equal(a.fluxo.estado().codigo.preparando, true, 'ainda preparando na segunda consulta');
  await a.relogio.rodar();
  e = a.fluxo.estado();
  assert.equal(e.codigo.preparando, false);
  assert.equal(e.codigo.pix.payload, PAYLOAD);
  assert.equal(a.relogio.pendentes()[0].ms, F.CONSULTA_MS);
  assert.equal(postsDeCodigo(a).length, 1, 'nenhum código novo');

  // Nunca fica pronto: depois do limite pausa, e "conferir" consulta de novo (ainda sem outro POST).
  const eterno = acerto({
    rotas: { ['POST ' + rotaCodigos]: (corpo) => env(codigoCartao({ card: null }), corpo.requestId), ['GET ' + rotaCodigo]: () => env(codigoCartao({ card: null })) },
  });
  await eterno.fluxo.iniciar();
  await esperar();
  await eterno.fluxo.escolher('CARD');
  await eterno.fluxo.gerar({ cpf: CPF });
  await esperar();
  while (eterno.relogio.pendentes().length) await eterno.relogio.rodar();
  assert.equal(eterno.fluxo.estado().pausado, true);
  assert.equal(eterno.quantas('GET ' + rotaCodigo), F.PREPAROS_MAXIMOS);
  await eterno.fluxo.retomar();
  await esperar();
  assert.equal(eterno.fluxo.estado().pausado, false);
  assert.equal(postsDeCodigo(eterno).length, 1);
});

test('acerto: o valor do código tem de ser exatamente o total mostrado; se divergir, nada é oferecido e as cobranças são relidas', async () => {
  const a = acerto({ rotas: { ['POST ' + rotaCodigos]: (corpo) => env(codigoPix({ amountCents: 5100 }), corpo.requestId) } });
  await a.fluxo.iniciar();
  await esperar();
  const primeiro = a.pedidos.obter(L.chaveDoPagamento(GRUPO, 'PIX', [C2, C3]));
  await a.fluxo.gerar();
  await esperar();
  const e = a.fluxo.estado();
  assert.equal(e.codigo, null, 'o código com valor diferente não aparece');
  assert.equal(e.fase, 'escolha');
  assert.match(e.aviso.texto, /valor do pagamento mudou/);
  assert.equal(a.quantas('GET /api/receivables/groups/' + GRUPO + '/me'), 2);
  assert.equal(a.relogio.pendentes().length, 0, 'sem consulta de um código recusado');
  assert.notEqual(a.pedidos.obter(L.chaveDoPagamento(GRUPO, 'PIX', [C2, C3])), primeiro, 'esquece o pedido');
  // Divergência no meio da espera também para.
  let valor = 5000;
  const b = acerto({ rotas: { ['GET ' + rotaCodigo]: () => env(codigoPix({ amountCents: valor })) } });
  await b.fluxo.iniciar();
  await esperar();
  await b.fluxo.gerar();
  await esperar();
  valor = 4900;
  await b.relogio.rodar();
  assert.equal(b.fluxo.estado().codigo, null);
  assert.match(b.fluxo.estado().aviso.texto, /valor do pagamento mudou/);
});

test('acerto: a resposta de uma gravação com outro requestId, outro meio ou outras cobranças é recusada', async () => {
  const outroId = acerto({ rotas: { ['POST ' + rotaCodigos]: () => env(codigoPix(), '00000000-0000-4000-8000-0000000000ff') } });
  await outroId.fluxo.iniciar();
  await esperar();
  await outroId.fluxo.gerar();
  assert.equal(outroId.fluxo.estado().codigo, null);
  assert.equal(outroId.fluxo.estado().fase, 'escolha');
  const outroMeio = acerto({ rotas: { ['POST ' + rotaCodigos]: (corpo) => env(codigoCartao(), corpo.requestId) } });
  await outroMeio.fluxo.iniciar();
  await esperar();
  await outroMeio.fluxo.gerar();
  assert.equal(outroMeio.fluxo.estado().codigo, null);
  const outrasCobrancas = acerto({ rotas: { ['POST ' + rotaCodigos]: (corpo) => env(codigoPix({ chargeIds: [C2] }), corpo.requestId) } });
  await outrasCobrancas.fluxo.iniciar();
  await esperar();
  await outrasCobrancas.fluxo.gerar();
  assert.equal(outrasCobrancas.fluxo.estado().codigo, null);
});

test('acerto: cartão sem CPF guardado pede o CPF; CPF inválido não sai da página; válido é gravado uma vez e nunca fica no estado', async () => {
  const a = acerto();
  await a.fluxo.iniciar();
  await esperar();
  assert.equal(a.fluxo.estado().temCpf, false);
  await a.fluxo.escolher('CARD');
  await a.fluxo.gerar({ cpf: '' });
  assert.equal(a.fluxo.estado().cpfErro, 'Digite o seu CPF.');
  await a.fluxo.gerar({ cpf: '529.982.247-24' });
  assert.equal(a.fluxo.estado().cpfErro, 'Confira o CPF.');
  assert.equal(a.chamadas.filter((x) => x.metodo !== 'GET').length, 0, 'CPF ruim não chega ao servidor');
  await a.fluxo.gerar({ cpf: '529.982.247-25' });
  await esperar();
  const quando = a.chamadas.filter((x) => x.metodo !== 'GET');
  assert.deepEqual(quando.map((x) => x.chave), ['PUT /api/receivables/me/document', 'POST ' + rotaCodigos]);
  assert.deepEqual(Object.keys(quando[0].corpo).sort(), ['cpf', 'requestId']);
  assert.equal(quando[0].corpo.cpf, CPF, 'só os dígitos');
  assert.equal(quando[1].corpo.method, 'CARD');
  const e = a.fluxo.estado();
  assert.equal(e.temCpf, true);
  assert.equal(e.fase, 'aguardando');
  assert.equal(e.codigo.cartaoUrl, CARTAO_URL);
  assert.equal(JSON.stringify(e).includes(CPF), false, 'o CPF não fica no estado');
  assert.equal(JSON.stringify(e).includes('529.982'), false);
  // Já com CPF guardado, não pede de novo.
  const b = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ hasDocument: true })) } });
  await b.fluxo.iniciar();
  await esperar();
  await b.fluxo.escolher('CARD');
  await b.fluxo.gerar();
  await esperar();
  assert.equal(b.chamadas.some((x) => x.metodo === 'PUT'), false);
});

test('acerto: o Pix nunca pede CPF; DOCUMENT_REQUIRED vindo do servidor no cartão abre o campo do CPF', async () => {
  const a = acerto();
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  assert.equal(a.chamadas.some((x) => x.metodo === 'PUT'), false);
  const b = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ hasDocument: true })), ['POST ' + rotaCodigos]: erroEnv(409, 'DOCUMENT_REQUIRED') } });
  await b.fluxo.iniciar();
  await esperar();
  await b.fluxo.escolher('CARD');
  await b.fluxo.gerar();
  await esperar();
  assert.equal(b.fluxo.estado().temCpf, false);
  assert.match(b.fluxo.estado().aviso.texto, /precisamos do seu CPF/);
  assert.equal(b.fluxo.estado().fase, 'escolha');
});

test('acerto: CPF recusado pelo servidor (400) volta ao campo; falha de rede ao gravar avisa e não cria código', async () => {
  const recusa = acerto({ rotas: { 'PUT /api/receivables/me/document': erroEnv(400, 'INVALID_INPUT') } });
  await recusa.fluxo.iniciar();
  await esperar();
  await recusa.fluxo.escolher('CARD');
  await recusa.fluxo.gerar({ cpf: CPF });
  assert.equal(recusa.fluxo.estado().cpfErro, 'Confira o CPF.');
  assert.equal(postsDeCodigo(recusa).length, 0);
  const rede = acerto({ rotas: { 'PUT /api/receivables/me/document': resp(0, null) } });
  await rede.fluxo.iniciar();
  await esperar();
  await rede.fluxo.escolher('CARD');
  await rede.fluxo.gerar({ cpf: CPF });
  assert.match(rede.fluxo.estado().aviso.texto, /Não deu para guardar o CPF/);
  assert.equal(postsDeCodigo(rede).length, 0);
});

test('acerto: link do cartão que não é do Asaas, em https, é recusado e nunca chega à tela', async () => {
  for (const url of ['https://evil.test/pague', 'http://www.asaas.com/x', 'javascript:alert(1)', 'saqz://pagar', 'https://asaas.com.evil.test/x']) {
    const a = acerto({
      rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ hasDocument: true })), ['POST ' + rotaCodigos]: (corpo) => env(codigoCartao({ card: { checkoutUrl: url } }), corpo.requestId) },
    });
    await a.fluxo.iniciar();
    await esperar();
    await a.fluxo.escolher('CARD');
    await a.fluxo.gerar();
    await esperar();
    const e = a.fluxo.estado();
    assert.equal(e.codigo, null, url);
    assert.equal(e.fase, 'escolha');
    assert.equal(JSON.stringify(e).includes(url), false);
    assert.equal(a.relogio.pendentes().length, 0);
  }
});

test('acerto: cartão pago na página do Asaas é confirmado pela consulta, sem o usuário voltar ao Saqz por outro caminho', async () => {
  let status = 'PENDING';
  const a = acerto({
    rotas: {
      ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ hasDocument: true })),
      ['GET ' + rotaCodigo]: () => env(codigoCartao({ status })),
    },
  });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.escolher('CARD');
  await a.fluxo.gerar();
  await esperar();
  assert.equal(a.fluxo.estado().codigo.cartaoUrl, CARTAO_URL);
  await a.relogio.rodar();
  assert.equal(a.fluxo.estado().tela, 'pagar');
  status = 'PAID';
  await a.fluxo.retomar();
  await esperar();
  assert.equal(a.fluxo.estado().tela, 'pago');
});

test('acerto: cobrança que mudou (CHARGE_NOT_PAYABLE) relê as cobranças e esquece o pedido; paga em outro lugar vira "nada em aberto"', async () => {
  let aberta = true;
  const a = acerto({
    rotas: {
      ['GET /api/receivables/groups/' + GRUPO + '/me']: () => env(me(aberta ? {} : { openCharges: [], totalCents: 0 })),
      ['POST ' + rotaCodigos]: () => { aberta = false; return erroEnv(409, 'CHARGE_NOT_PAYABLE'); },
    },
  });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  assert.equal(a.fluxo.estado().tela, 'vazio');
  assert.equal(a.quantas('GET /api/receivables/groups/' + GRUPO + '/me'), 2);
  // Com cobrança ainda aberta, a tela volta com o aviso de valor atualizado.
  const b = acerto({ rotas: { ['POST ' + rotaCodigos]: erroEnv(409, 'CHARGE_NOT_PAYABLE') } });
  await b.fluxo.iniciar();
  await esperar();
  await b.fluxo.gerar();
  await esperar();
  assert.equal(b.fluxo.estado().tela, 'pagar');
  assert.match(b.fluxo.estado().aviso.texto, /A cobrança mudou/);
});

test('acerto: Pix ainda não pronto na conta passa ao cartão quando há; sem cartão, vira indisponível; conflito de pedido troca o id uma vez', async () => {
  const a = acerto({ rotas: { ['POST ' + rotaCodigos]: erroEnv(503, 'PIX_NOT_READY') } });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  assert.deepEqual(a.fluxo.estado().metodos, ['CARD']);
  assert.equal(a.fluxo.estado().metodo, 'CARD');
  assert.match(a.fluxo.estado().aviso.texto, /Pix deste grupo ainda está sendo preparado/);
  const so = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ methods: ['PIX'] })), ['POST ' + rotaCodigos]: erroEnv(503, 'PIX_NOT_READY') } });
  await so.fluxo.iniciar();
  await esperar();
  await so.fluxo.gerar();
  assert.equal(so.fluxo.estado().tela, 'inativo');
  let n = 0;
  const c = acerto({ rotas: { ['POST ' + rotaCodigos]: (corpo) => (++n <= 2 ? erroEnv(409, 'CONFLICT') : env(codigoPix(), corpo.requestId)) } });
  await c.fluxo.iniciar();
  await esperar();
  await c.fluxo.gerar();
  await esperar();
  assert.equal(postsDeCodigo(c).length, 2, 'um id novo, uma vez; depois disso, a pessoa decide');
  assert.notEqual(postsDeCodigo(c)[0].corpo.requestId, postsDeCodigo(c)[1].corpo.requestId);
  assert.equal(c.fluxo.estado().fase, 'escolha');
  assert.equal(c.fluxo.estado().aviso.tipo, 'erro');
});

test('acerto: grupo que desligou os recebimentos no meio do caminho (403) mostra o que fazer, sem tentar de novo', async () => {
  const a = acerto({ rotas: { ['POST ' + rotaCodigos]: erroEnv(403, 'OPERATIONS_DISABLED') } });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  assert.equal(a.fluxo.estado().tela, 'inativo');
  assert.equal(a.relogio.pendentes().length, 0);
});

test('acerto: mensalidade no débito automático ativo mostra a recorrência e NÃO deixa pagar de novo; o título do topo muda', async () => {
  const recorrencia = (status, extra) => ({ status, amountCents: 9000, nextChargeDate: '2027-01-15', refusedChargeId: null, history: [], ...extra });
  const base = (rec, abertas = [mensal()]) => acerto({
    alvo: { groupId: GRUPO, gameId: null, billingMonth: '2026-12-01' },
    rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ openCharges: abertas, recurrence: rec })) },
  });
  const ativa = base(recorrencia('ACTIVE'));
  await ativa.fluxo.iniciar();
  await esperar();
  let e = ativa.fluxo.estado();
  assert.equal(e.tela, 'pagar');
  assert.equal(e.podePagar, false);
  assert.equal(e.cabecalho.titulo, 'Mensalidade no cartão');
  assert.equal(e.recorrencia.tipo, 'ativa');
  assert.deepEqual(e.recorrencia.dados.map((d) => d.rotulo), ['Valor no cartão', 'Próxima cobrança']);
  await ativa.fluxo.gerar();
  assert.equal(postsDeCodigo(ativa).length, 0, 'não gera código por baixo do pano');

  const confirmando = base(recorrencia('AUTHORIZING'));
  await confirmando.fluxo.iniciar();
  await esperar();
  assert.equal(confirmando.fluxo.estado().podePagar, false);

  // Mensalidade futura, sem cobrança em aberto no mês do link: a recorrência aparece e nada se oferece.
  const futura = base(recorrencia('ACTIVE'), []);
  await futura.fluxo.iniciar();
  await esperar();
  e = futura.fluxo.estado();
  assert.equal(e.tela, 'vazio');
  assert.equal(e.recorrencia.tipo, 'ativa');
  assert.equal(e.cabecalho.titulo, 'Mensalidade no cartão');
  assert.equal(e.cabecalho.assunto, 'Mensalidade de dezembro');
  assert.equal(e.podePagar, false);
  // Sem recorrência e sem cobrança: título neutro.
  const nada = base(null, []);
  await nada.fluxo.iniciar();
  await esperar();
  assert.equal(nada.fluxo.estado().cabecalho.titulo, 'Minha mensalidade');
  assert.equal(nada.fluxo.estado().recorrencia, null);
});

test('acerto: cartão recusado na recorrência libera pagar a mensalidade avulsa (Pix ou cartão), sem oferecer contratar', async () => {
  const a = acerto({
    alvo: { groupId: GRUPO, gameId: null, billingMonth: '2026-12-01' },
    rotas: {
      ['GET /api/receivables/groups/' + GRUPO + '/me']: env(me({ openCharges: [mensal({ chargeId: C2 })], totalCents: 9000, recurrence: { status: 'REFUSED', amountCents: 9000, nextChargeDate: '2027-01-15', refusedChargeId: C2, history: [] } })),
      ['POST ' + rotaCodigos]: (corpo) => env(codigoPix({ amountCents: 9000, chargeIds: [C2] }), corpo.requestId),
    },
  });
  await a.fluxo.iniciar();
  await esperar();
  const e = a.fluxo.estado();
  assert.equal(e.podePagar, true);
  assert.equal(e.recorrencia.tipo, 'recusada');
  assert.equal(e.cabecalho.titulo, 'Pagar mensalidade');
  await a.fluxo.gerar();
  await esperar();
  assert.equal(a.fluxo.estado().fase, 'aguardando');
});

test('acerto: "escolher outra forma" desiste da espera sem apagar o pedido, e voltar ao Pix devolve o mesmo código', async () => {
  const a = acerto();
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  await a.fluxo.escolher('CARD');
  assert.equal(a.fluxo.estado().metodo, 'PIX', 'com código em espera, trocar o meio é pelo "escolher outra forma"');
  a.fluxo.voltar();
  assert.equal(a.relogio.pendentes().length, 0);
  assert.equal(a.fluxo.estado().fase, 'escolha');
  await a.fluxo.gerar();
  await esperar();
  const ids = postsDeCodigo(a).map((x) => x.corpo.requestId);
  assert.equal(ids.length, 2);
  assert.equal(ids[0], ids[1], 'mesmo pedido, mesmo código no servidor');
});

test('acerto: a espera tem teto (15 minutos), pausa e "conferir" retoma; encerrar (trocar de conta) para tudo e ignora respostas atrasadas', async () => {
  const a = acerto();
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  for (let i = 0; i < F.CONSULTAS_MAXIMAS; i++) await a.relogio.rodar();
  assert.equal(a.fluxo.estado().pausado, true);
  assert.equal(a.relogio.pendentes().length, 0);
  await a.fluxo.retomar();
  await esperar();
  assert.equal(a.fluxo.estado().pausado, false);
  assert.equal(a.relogio.pendentes().length, 1);
  a.fluxo.encerrar();
  assert.equal(a.relogio.pendentes().length, 0);

  let solta;
  const b = acerto({ rotas: { ['GET /api/receivables/groups/' + GRUPO + '/me']: () => new Promise((r) => { solta = () => r(env(me())); }) } });
  const andamento = b.fluxo.iniciar();
  await esperar();
  b.fluxo.encerrar();
  solta();
  await andamento;
  await esperar();
  assert.equal(b.fluxo.estado().tela, 'carregando');
});

test('acerto: 401 na consulta pede o login de novo; código que sumiu (404) pede outro', async () => {
  const a = acerto({ rotas: { ['GET ' + rotaCodigo]: resp(401, {}) } });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  await a.relogio.rodar();
  assert.equal(a.sessoes.length, 1);
  const b = acerto({ rotas: { ['GET ' + rotaCodigo]: erroEnv(404, 'NOT_FOUND') } });
  await b.fluxo.iniciar();
  await esperar();
  await b.fluxo.gerar();
  await esperar();
  await b.relogio.rodar();
  assert.equal(b.fluxo.estado().fase, 'expirado');
});

test('acerto: falha passageira de rede na consulta não derruba a espera', async () => {
  let n = 0;
  const a = acerto({ rotas: { ['GET ' + rotaCodigo]: () => (++n === 1 ? resp(0, null) : env(codigoPix())) } });
  await a.fluxo.iniciar();
  await esperar();
  await a.fluxo.gerar();
  await esperar();
  await a.relogio.rodar();
  assert.equal(a.fluxo.estado().fase, 'aguardando');
  assert.equal(a.relogio.pendentes().length, 1);
});
