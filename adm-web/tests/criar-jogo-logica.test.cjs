// Página do jogo (/criar/jogo/): convidado (?convidado=) e acerto (?acerto=). O que não depende da tela: o link, os pedidos
// repetíveis, os textos, as respostas da API, o recorte das cobranças, o Pix e o cartão, o CPF e as chamadas autenticadas.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const L = require('../criar/jogo/logica.js');

const GRUPO = '0b5f8a52-6c1e-4f3a-9d7b-2e4c6a8f0d11';
const JOGO = '7c3e1d90-2b4a-4e6f-8a1c-5d9e7f3b2a60';
const OUTRO_JOGO = 'a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d';
const C1 = '11111111-1111-4111-8111-111111111111';
const C2 = '22222222-2222-4222-8222-222222222222';
const C3 = '33333333-3333-4333-8333-333333333333';
const COD_CONVIDADO = 'AbCdEfGhIj-KlMnOpQrSt_UvWxYz0123456789AbCdE'; // 43
const COD_ACERTO = 'AbCdEfGh12345678'; // 16
const NBSP = ' ';

function memoria() {
  const dados = new Map();
  return { dados, getItem: (k) => (dados.has(k) ? dados.get(k) : null), setItem: (k, v) => dados.set(k, String(v)), removeItem: (k) => dados.delete(k) };
}
const travada = { getItem() { throw new Error('bloqueado'); }, setItem() { throw new Error('bloqueado'); }, removeItem() { throw new Error('bloqueado'); } };

test('os códigos de exemplo têm o tamanho dos links reais (43 e 16)', () => {
  assert.equal(COD_CONVIDADO.length, 43);
  assert.equal(COD_ACERTO.length, 16);
});

// ---------- O link ----------
test('link: convidado de 43 caracteres e acerto de 16; qualquer outro tamanho, ou os dois juntos, é inválido', () => {
  assert.deepEqual(L.lerLink('?convidado=' + COD_CONVIDADO, null), { tipo: 'convidado', codigo: COD_CONVIDADO, daUrl: true });
  assert.deepEqual(L.lerLink('?acerto=' + COD_ACERTO, null), { tipo: 'acerto', codigo: COD_ACERTO, daUrl: true });
  assert.deepEqual(L.lerLink('?convidado=' + COD_CONVIDADO.slice(1), null), { erro: 'invalido' });
  assert.deepEqual(L.lerLink('?acerto=' + COD_ACERTO + 'x', null), { erro: 'invalido' });
  assert.deepEqual(L.lerLink('?acerto=' + COD_CONVIDADO, null), { erro: 'invalido' });
  assert.deepEqual(L.lerLink('?convidado=' + COD_CONVIDADO + '&acerto=' + COD_ACERTO, null), { erro: 'invalido' });
  assert.deepEqual(L.lerLink('?convidado=abc%20def' + 'x'.repeat(35), null), { erro: 'invalido' });
  assert.deepEqual(L.lerLink('?acerto=', null), { erro: 'invalido' });
  assert.deepEqual(L.lerLink('', null), { erro: 'sem-link' });
  assert.deepEqual(L.lerLink('?outro=1', null), { erro: 'sem-link' });
});

test('link: guardado na sessão da aba, o endereço pode ser limpo e a página recarregada continua com o mesmo link', () => {
  const sessao = memoria();
  const agora = () => 1_000_000;
  const link = L.lerLink('?acerto=' + COD_ACERTO, sessao, agora);
  assert.equal(L.guardarLink(sessao, link, agora), true);
  assert.deepEqual(L.lerLink('', sessao, agora), { tipo: 'acerto', codigo: COD_ACERTO, daUrl: false });
  // Link novo no endereço vale mais que o guardado.
  assert.equal(L.lerLink('?convidado=' + COD_CONVIDADO, sessao, agora).tipo, 'convidado');
  // Vence em um dia.
  assert.deepEqual(L.lerLink('', sessao, () => 1_000_000 + 24 * 3600 * 1000 + 1), { erro: 'sem-link' });
  // Guardado adulterado não vale.
  sessao.setItem(L.CHAVE_LINK, JSON.stringify({ tipo: 'acerto', codigo: 'curto', em: 1_000_000 }));
  assert.deepEqual(L.lerLink('', sessao, agora), { erro: 'sem-link' });
  sessao.setItem(L.CHAVE_LINK, '{nada');
  assert.deepEqual(L.lerLink('', sessao, agora), { erro: 'sem-link' });
});

test('link: sessão bloqueada (aba anônima, navegador embutido) não guarda, e a página então NÃO limpa o endereço', () => {
  const link = { tipo: 'convidado', codigo: COD_CONVIDADO };
  assert.equal(L.guardarLink(travada, link), false);
  assert.equal(L.guardarLink(null, link), false);
  assert.equal(L.guardarLink(memoria(), { tipo: 'convidado', codigo: 'curto' }), false);
  const semLeitura = { getItem: () => null, setItem() {}, removeItem() {} };
  assert.equal(L.guardarLink(semLeitura, link), false, 'só conta se a sessão devolve o que guardou');
});

// ---------- Pedidos repetíveis ----------
test('pedidos: o mesmo requestId para a mesma chave, outro para outra; esquecer troca; sobrevive a recarregar', () => {
  const sessao = memoria();
  let n = 0;
  const gera = () => `00000000-0000-4000-8000-${String(++n).padStart(12, '0')}`;
  const a = L.criarPedidos(sessao, () => 5000, gera);
  const id1 = a.obter('x');
  assert.equal(a.obter('x'), id1);
  assert.notEqual(a.obter('y'), id1);
  const depoisDeRecarregar = L.criarPedidos(sessao, () => 6000, gera);
  assert.equal(depoisDeRecarregar.obter('x'), id1);
  depoisDeRecarregar.esquecer('x');
  assert.notEqual(depoisDeRecarregar.obter('x'), id1);
  depoisDeRecarregar.limpar();
  assert.equal(sessao.getItem(L.CHAVE_PEDIDOS), null);
});

test('pedidos: vencem em um dia, lixo da sessão é ignorado e, sem sessão, a memória da página basta', () => {
  const sessao = memoria();
  let t = 0;
  const p = L.criarPedidos(sessao, () => t);
  const id = p.obter('k');
  t = 24 * 3600 * 1000 + 1;
  assert.notEqual(L.criarPedidos(sessao, () => t).obter('k'), id);
  sessao.setItem(L.CHAVE_PEDIDOS, JSON.stringify({ k: { id: 'não é uuid', em: t } }));
  assert.match(L.criarPedidos(sessao, () => t).obter('k'), /^[0-9a-f-]{36}$/);
  const semSessao = L.criarPedidos(travada, () => 1);
  assert.equal(semSessao.obter('k'), semSessao.obter('k'));
  assert.match(L.uuid(), /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
});

test('pedidos: as chaves distinguem jogo, nome (sem diferenciar espaços e caixa), posição, meio e cobranças', () => {
  assert.equal(L.chaveDoConvidado(JOGO, ' Rafa  Souza ', 'PONTA'), L.chaveDoConvidado(JOGO, 'rafa souza', 'PONTA'));
  assert.notEqual(L.chaveDoConvidado(JOGO, 'Rafa', 'PONTA'), L.chaveDoConvidado(JOGO, 'Rafa', 'CENTRAL'));
  assert.notEqual(L.chaveDoConvidado(JOGO, 'Rafa', ''), L.chaveDoConvidado(OUTRO_JOGO, 'Rafa', ''));
  assert.equal(L.chaveDoPagamento(GRUPO, 'PIX', [C2, C1]), L.chaveDoPagamento(GRUPO, 'PIX', [C1, C2]));
  assert.notEqual(L.chaveDoPagamento(GRUPO, 'PIX', [C1]), L.chaveDoPagamento(GRUPO, 'CARD', [C1]));
  assert.notEqual(L.chaveDoPagamento(GRUPO, 'PIX', [C1]), L.chaveDoPagamento(GRUPO, 'PIX', [C1, C2]));
});

// ---------- Datas e valores ----------
test('data e hora do jogo como o servidor mandou; valor em reais sem depender do Intl', () => {
  assert.equal(L.quando('2026-12-19', '19:00:00'), 'Sábado, 19/12 às 19:00');
  assert.equal(L.quando('2026-12-14', '08:05'), 'Segunda, 14/12 às 08:05');
  assert.equal(L.quando('2026-02-30', '19:00'), '', 'data que não existe');
  assert.equal(L.quando('', '19:00'), '');
  assert.equal(L.diaMes('2026-12-19'), '19/12');
  assert.equal(L.nomeDoMes('2026-12-01'), 'dezembro');
  assert.equal(L.nomeDoMes('2026-03'), 'março');
  assert.equal(L.brl(2500), `R$${NBSP}25,00`);
  assert.equal(L.brl(5), `R$${NBSP}0,05`);
  assert.equal(L.brl(123456), `R$${NBSP}1.234,56`);
  assert.equal(L.brl(0), `R$${NBSP}0,00`);
  assert.equal(L.brl('x'), '');
});

// ---------- Erros da API ----------
test('classificar: status e código viram um tipo; o corpo em dois formatos (ApiProblem e envelope)', () => {
  assert.equal(L.classificar(0, null).tipo, 'REDE');
  assert.equal(L.classificar(401, { code: 'AUTHENTICATION_REQUIRED' }).tipo, 'SESSAO');
  assert.equal(L.classificar(403, { code: 'ACCOUNT_SUSPENDED' }).tipo, 'SUSPENSA');
  assert.equal(L.classificar(403, { code: 'EMAIL_NOT_VERIFIED' }).tipo, 'EMAIL');
  assert.equal(L.classificar(403, { code: 'SUBSCRIPTION_REQUIRED' }).tipo, 'PAUSADA');
  assert.equal(L.classificar(403, { code: 'ACCESS_FORBIDDEN' }).tipo, 'PROIBIDO');
  assert.deepEqual(L.classificar(429, { code: 'ATTENDANCE_LINK_ATTEMPT_LIMIT', retryAfterSeconds: 130 }).segundos, 130);
  assert.equal(L.classificar(429, {}).segundos, 60);
  assert.equal(L.classificar(404, { code: 'GAME_NOT_FOUND' }).tipo, 'NAO_ACHOU');
  assert.equal(L.classificar(404, { error: 'NOT_FOUND', requestId: C1 }).codigoApi, 'NOT_FOUND');
  assert.equal(L.classificar(400, { code: 'VALIDATION_FAILED', fieldErrors: { displayName: ['x'] } }).tipo, 'VALIDACAO');
  assert.equal(L.classificar(409, { code: 'ATTENDANCE_FROZEN' }).tipo, 'CONFLITO');
  assert.equal(L.classificar(503, null).tipo, 'INDISPONIVEL');
  assert.equal(L.classificar(500, {}).tipo, 'INDISPONIVEL');
  assert.equal(L.classificar(418, {}).tipo, 'OUTRO');
});

test('textos gerais: limite diz os minutos certos; nenhuma mensagem manda ao app nem promete o que não controla', () => {
  assert.match(L.mensagemGeral('LIMITE', { segundos: 130 }).texto, /3 minutos/);
  assert.match(L.mensagemGeral('LIMITE', { segundos: 20 }).texto, /1 minuto /);
  assert.equal(L.mensagemGeral('REDE').tentar, true);
  assert.equal(L.mensagemGeral('SUSPENSA').trocar, true);
  const todas = ['REDE', 'INDISPONIVEL', 'SUSPENSA', 'EMAIL', 'PAUSADA', 'LIMITE', 'NOME_DA_CONTA', 'x'].map((t) => JSON.stringify(L.mensagemGeral(t, { segundos: 60 })));
  for (const texto of todas) assert.doesNotMatch(texto, /\bapp\b|aplicativo|baixe|loja|nada é cobrado|Nada foi cobrado/i);
});

test('chamadas autenticadas: Bearer só no cabeçalho, 401 renova o token uma vez, rede e tempo viram status 0', async () => {
  const chamadas = [];
  const tokens = [];
  const resposta = (status, corpo) => ({ status, ok: status >= 200 && status < 300, text: async () => (corpo === undefined ? '' : JSON.stringify(corpo)) });
  const fila = [resposta(401, { code: 'AUTHENTICATION_REQUIRED' }), resposta(200, { ok: true })];
  const api = L.criarApi({
    base: 'https://api.exemplo.test/',
    token: async (renovar) => { tokens.push(renovar); return renovar ? 'novo' : 'velho'; },
    fetch: async (url, opcoes) => { chamadas.push([url, opcoes]); return fila.shift(); },
  });
  const r = await api('POST', '/api/x', { a: 1 });
  assert.deepEqual(r, { status: 200, ok: true, dados: { ok: true } });
  assert.deepEqual(tokens, [false, true]);
  assert.equal(chamadas[0][0], 'https://api.exemplo.test/api/x');
  assert.equal(chamadas[0][1].headers.Authorization, 'Bearer velho');
  assert.equal(chamadas[1][1].headers.Authorization, 'Bearer novo');
  assert.equal(chamadas[0][1].headers['Content-Type'], 'application/json');
  assert.equal(chamadas[0][1].body, JSON.stringify({ a: 1 }));
  assert.equal(chamadas[0][1].referrerPolicy, 'no-referrer');
  assert.equal(JSON.stringify(r).includes('velho'), false, 'o token nunca volta no resultado');

  // GET sem corpo não leva Content-Type; erro 4xx diferente de 401 não repete.
  let n = 0;
  const so = L.criarApi({ base: '', token: async () => 't', fetch: async (u, o) => { n++; assert.equal(o.headers['Content-Type'], undefined); assert.equal(o.body, undefined); return resposta(404, { code: 'X' }); } });
  assert.equal((await so('GET', '/a')).status, 404);
  assert.equal(n, 1);

  // 401 de novo depois de renovar: devolve o 401 (a página sai da conta).
  const duro = L.criarApi({ base: '', token: async () => 't', fetch: async () => resposta(401, {}) });
  assert.equal((await duro('GET', '/a')).status, 401);

  // Sem rede: status 0, sem lançar.
  const semRede = L.criarApi({ base: '', token: async () => 't', fetch: async () => { throw new TypeError('Failed to fetch'); } });
  assert.deepEqual(await semRede('GET', '/a'), { status: 0, ok: false, dados: null });

  // Tempo esgotado: o AbortController corta e vira status 0.
  const lenta = L.criarApi({
    base: '', token: async () => 't', tempoMs: 5,
    fetch: (u, o) => new Promise((resolve, reject) => { o.signal.addEventListener('abort', () => reject(new Error('abortado'))); }),
  });
  assert.equal((await lenta('GET', '/a')).status, 0);

  // Corpo que não é JSON não derruba.
  const texto = L.criarApi({ base: '', token: async () => 't', fetch: async () => ({ status: 502, ok: false, text: async () => '<html>' }) });
  assert.deepEqual(await texto('GET', '/a'), { status: 502, ok: false, dados: null });

  // Token que não sai: erro de rede do Firebase é falta de conexão; o resto é sessão vencida.
  const semToken = L.criarApi({ base: '', token: async () => { const e = new Error('x'); e.code = 'auth/network-request-failed'; throw e; }, fetch: async () => resposta(200, {}) });
  assert.equal((await semToken('GET', '/a')).status, 0);
  const contaApagada = L.criarApi({ base: '', token: async () => { const e = new Error('x'); e.code = 'auth/user-token-expired'; throw e; }, fetch: async () => resposta(200, {}) });
  assert.equal((await contaApagada('GET', '/a')).status, 401);
});

// ---------- Convidado ----------
test('posições do jogo vêm da presença, na ordem do app; sem posições, o convidado não escolhe', () => {
  const lista = L.posicoesDoJogo({ positions: [{ position: 'OPOSTO' }, { position: 'PONTA' }, { position: 'LIBERO' }, { position: 'DESCONHECIDA' }] });
  assert.deepEqual(lista.map((p) => p.valor), ['PONTA', 'OPOSTO', 'LIBERO']);
  assert.deepEqual(lista.map((p) => p.rotulo), ['Ponteiro(a)', 'Oposto(a)', 'Líbero']);
  assert.deepEqual(L.posicoesDoJogo({ positions: null }), []);
  assert.deepEqual(L.posicoesDoJogo({}), []);
  assert.deepEqual(L.posicoesDoJogo(null), []);
  assert.equal(L.rotuloDaPosicao('CENTRAL'), 'Central');
  assert.equal(L.rotuloDaPosicao('XYZ'), '');
});

test('o anfitrião só chama convidado se está confirmado ou na espera', () => {
  assert.equal(L.anfitriaoPodeChamar({ ownAttendance: { status: 'CONFIRMED' } }), true);
  assert.equal(L.anfitriaoPodeChamar({ ownAttendance: { status: 'WAITLISTED' } }), true);
  assert.equal(L.anfitriaoPodeChamar({ ownAttendance: { status: 'DECLINED' } }), false);
  assert.equal(L.anfitriaoPodeChamar({ ownAttendance: null }), false);
  assert.equal(L.anfitriaoPodeChamar({}), false);
  assert.equal(L.anfitriaoPodeChamar(null), false);
});

test('jogo que não aceita mais convidado: cancelado, rascunho, terminado ou já começado', () => {
  const agora = Date.parse('2026-12-15T12:00:00Z');
  const aberto = { status: 'PUBLISHED', startsAt: '2026-12-19T22:00:00Z' };
  assert.equal(L.motivoDoJogoFechado(aberto, agora), null);
  assert.equal(L.motivoDoJogoFechado({ ...aberto, status: 'CANCELLED' }, agora), 'JOGO_CANCELADO');
  assert.equal(L.motivoDoJogoFechado({ ...aberto, status: 'DRAFT' }, agora), 'JOGO_NAO_PUBLICADO');
  assert.equal(L.motivoDoJogoFechado({ ...aberto, status: 'COMPLETED' }, agora), 'JOGO_COMECOU');
  assert.equal(L.motivoDoJogoFechado({ ...aberto, startsAt: '2026-12-15T11:59:00Z' }, agora), 'JOGO_COMECOU');
  assert.equal(L.motivoDoJogoFechado({ ...aberto, startsAt: 'lixo' }, agora), 'JOGO_COMECOU');
  assert.equal(L.motivoDoJogoFechado(null, agora), 'JOGO_COMECOU');
});

test('taxa do convidado: a diária fica por conta de quem chama, com o valor do jogo; sem diária, o aviso muda', () => {
  const com = L.taxaDoConvidado({ gameFeeCents: 2500 });
  assert.equal(com.tipo, 'valor');
  assert.equal(com.texto, `Se a pessoa conseguir uma vaga, a diária de R$${NBSP}25,00 fica por sua conta.`);
  // Valor não definido (nulo, ausente ou zero sem a marca): a responsabilidade fica, sem inventar valor.
  for (const jogo of [{}, { gameFeeCents: null }, { gameFeeCents: 0 }, { gameFeeCents: null, noGameFee: false }]) {
    const sem = L.taxaDoConvidado(jogo);
    assert.equal(sem.tipo, 'semValor', JSON.stringify(jogo));
    assert.equal(sem.texto, 'Se a pessoa conseguir uma vaga, a diária do jogo fica por sua conta.');
  }
  // Só a marca "sem diária" tira a responsabilidade.
  for (const jogo of [{ noGameFee: true, gameFeeCents: 2500 }, { noGameFee: true, gameFeeCents: null }, { noGameFee: true }]) {
    const sem = L.taxaDoConvidado(jogo);
    assert.equal(sem.tipo, 'semDiaria', JSON.stringify(jogo));
    assert.equal(sem.texto, 'Este jogo não tem diária.');
    assert.doesNotMatch(sem.texto, /por sua conta/);
  }
  assert.equal(L.taxaDoConvidado(null).tipo, 'semValor');
});

test('nome do convidado: 2 a 80 letras, sem controle; posição só em jogo com posições; espaços sobrando saem', () => {
  const posicoes = L.POSICOES.slice(0, 2);
  assert.deepEqual(L.validarConvidado('  Rafa   Souza ', [], ''), { ok: true, nome: 'Rafa Souza', posicao: '' });
  assert.equal(L.validarConvidado('', [], '').campo, 'nome');
  assert.equal(L.validarConvidado('   ', [], '').texto, 'Digite o nome do convidado.');
  assert.equal(L.validarConvidado('R', [], '').campo, 'nome');
  assert.equal(L.validarConvidado('Jo', [], '').ok, true);
  assert.equal(L.validarConvidado('😀😀', [], '').ok, true, 'conta letras (pontos de código), não bytes');
  assert.equal(L.validarConvidado('a'.repeat(80), [], '').ok, true);
  assert.equal(L.validarConvidado('a'.repeat(81), [], '').ok, false);
  assert.equal(L.validarConvidado('Ra\u0007fa', [], '').ok, false);
  assert.equal(L.validarConvidado('Rafa', posicoes, '').campo, 'posicao');
  assert.equal(L.validarConvidado('Rafa', posicoes, 'OPOSTO').campo, 'posicao', 'posição que o jogo não tem');
  assert.deepEqual(L.validarConvidado('Rafa', posicoes, 'PONTA'), { ok: true, nome: 'Rafa', posicao: 'PONTA' });
  assert.equal(L.validarConvidado('Rafa', [], 'PONTA').posicao, '', 'jogo sem posições ignora a posição');
});

test('resposta de POST .../attendance/guests: criado, anfitrião fora, lista fechada, nome, posição, fora do grupo e erro geral', () => {
  const criado = L.resultadoDoConvidado(201, { memberId: C1, guestSeq: 1, displayName: 'Rafa', status: 'WAITLISTED', waitlistPosition: 3, position: 'PONTA' });
  assert.deepEqual(criado, { tipo: 'criado', convidado: { nome: 'Rafa', status: 'WAITLISTED', posicao: 'PONTA' } });
  assert.equal(L.resultadoDoConvidado(201, { guestSeq: 0, displayName: 'Rafa' }).tipo, 'erro', '201 sem convidado de verdade não vale');
  assert.deepEqual(L.resultadoDoConvidado(409, { code: 'ATTENDANCE_HOST_NOT_GOING' }), { tipo: 'anfitriao' });
  assert.deepEqual(L.resultadoDoConvidado(409, { code: 'ATTENDANCE_FROZEN' }), { tipo: 'fechada' });
  assert.deepEqual(L.resultadoDoConvidado(409, { code: 'ATTENDANCE_DEADLINE_PASSED' }), { tipo: 'fechada' });
  assert.deepEqual(L.resultadoDoConvidado(400, { code: 'VALIDATION_FAILED', fieldErrors: { displayName: ['is required or invalid'] } }), { tipo: 'nome' });
  assert.deepEqual(L.resultadoDoConvidado(400, { code: 'VALIDATION_FAILED', fieldErrors: { position: ['is required or invalid'] } }), { tipo: 'posicao' });
  // O nome da CONTA recusado (outro texto, mesmo campo) não é culpa do nome do convidado.
  assert.deepEqual(L.resultadoDoConvidado(400, { code: 'VALIDATION_FAILED', fieldErrors: { displayName: ['must be between 2 and 80 characters without controls'] } }), { tipo: 'erro', erro: 'NOME_DA_CONTA' });
  assert.deepEqual(L.resultadoDoConvidado(404, { code: 'GAME_NOT_FOUND' }), { tipo: 'fora' });
  assert.deepEqual(L.resultadoDoConvidado(403, { code: 'ACCESS_FORBIDDEN' }), { tipo: 'fora' });
  assert.equal(L.resultadoDoConvidado(403, { code: 'SUBSCRIPTION_REQUIRED' }).erro, 'PAUSADA');
  assert.equal(L.resultadoDoConvidado(401, {}).erro, 'SESSAO');
  assert.equal(L.resultadoDoConvidado(0, null).erro, 'REDE');
  assert.equal(L.resultadoDoConvidado(503, null).erro, 'INDISPONIVEL');
});

test('resposta de POST /api/attendance-links/resolve: ok, motivos do jogo fechado, limite e erros gerais', () => {
  assert.deepEqual(L.resultadoDaResolucao(200, { groupId: GRUPO, gameId: JOGO, registrationRequired: true }), { tipo: 'ok', groupId: GRUPO, gameId: JOGO });
  assert.equal(L.resultadoDaResolucao(200, { groupId: 'x', gameId: JOGO }).tipo, 'erro');
  const motivo = (reason) => L.resultadoDaResolucao(404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED', reason }).erro;
  assert.equal(motivo('GAME_STARTED'), 'JOGO_COMECOU');
  assert.equal(motivo('GAME_CANCELLED'), 'JOGO_CANCELADO');
  assert.equal(motivo('GAME_UNPUBLISHED'), 'JOGO_NAO_PUBLICADO');
  assert.equal(motivo(undefined), 'LINK_INVALIDO');
  assert.deepEqual(L.resultadoDaResolucao(429, { code: 'ATTENDANCE_LINK_ATTEMPT_LIMIT', retryAfterSeconds: 90 }), { tipo: 'erro', erro: 'LIMITE', segundos: 90 });
  assert.equal(L.resultadoDaResolucao(503, { code: 'ATTENDANCE_LINK_UNAVAILABLE' }).erro, 'INDISPONIVEL');
  assert.equal(L.resultadoDaResolucao(401, {}).erro, 'SESSAO');
  assert.equal(L.resultadoDaResolucao(0, null).erro, 'REDE');
  assert.equal(L.resultadoDaResolucao(400, { fieldErrors: { code: ['x'] } }).erro, 'LINK_INVALIDO');
});

test('textos do convidado: cada erro diz o que fazer, sem mandar ao app; a conta errada oferece trocar', () => {
  for (const erro of ['LINK_INVALIDO', 'JOGO_COMECOU', 'JOGO_CANCELADO', 'JOGO_NAO_PUBLICADO', 'FECHADA', 'FORA', 'REDE', 'LIMITE', 'PAUSADA']) {
    const m = L.mensagemDoConvidado(erro, { segundos: 600 });
    assert.ok(m.titulo && m.texto, erro);
    assert.doesNotMatch(m.titulo + m.texto, /\bapp\b|aplicativo|baixe|loja/i, erro);
  }
  assert.equal(L.mensagemDoConvidado('LINK_INVALIDO').trocar, true);
  assert.equal(L.mensagemDoConvidado('FORA').trocar, true);
  assert.equal(L.mensagemDoConvidado('JOGO_COMECOU').tentar, false);
  assert.equal(L.mensagemDoConvidado('REDE').tentar, true);
});

test('convite para a pessoa: o jogo e o horário, sem link, sem código e sem entrar no grupo', () => {
  const texto = L.mensagemDoConvite({ nome: ' Nina ', grupo: 'Vôlei do Parque', quando: 'Sábado, 19/12 às 19:00', local: 'Arena Sol · Quadra 2' });
  assert.equal(texto, 'Oi, Nina! 🏐 Coloquei seu nome na lista de espera do Vôlei do Parque: sábado, 19/12 às 19:00, em Arena Sol · Quadra 2. Te aviso se a vaga sair!');
  assert.doesNotMatch(texto, /https?:|saqz\.app|grupo do/i);
  assert.equal(L.mensagemDoConvite({ nome: 'Nina' }), 'Oi, Nina! 🏐 Coloquei seu nome na lista de espera do jogo. Te aviso se a vaga sair!');
});

test('compartilhar só abre o WhatsApp quando chamado (no toque), pelo celular ou pelo wa.me, e respeita o cancelamento', async () => {
  const abertos = [];
  const texto = 'Oi, Nina! 🏐 & 100%';
  assert.equal(L.urlDoWhatsApp(texto), 'https://wa.me/?text=' + encodeURIComponent(texto));
  assert.equal(L.urlDoWhatsApp(texto).startsWith('https://wa.me/'), true);
  assert.equal(abertos.length, 0, 'montar o endereço não abre nada');
  // Computador: wa.me.
  assert.equal(await L.compartilhar(texto, { navigator: {}, telaDeToque: false, abrir: (u) => abertos.push(u) }), 'abriu');
  assert.deepEqual(abertos, [L.urlDoWhatsApp(texto)]);
  // Celular com compartilhar nativo.
  const dados = [];
  assert.equal(await L.compartilhar(texto, { navigator: { share: async (d) => { dados.push(d); } }, telaDeToque: true, abrir: (u) => abertos.push(u) }), 'compartilhou');
  assert.deepEqual(dados, [{ text: texto }]);
  assert.equal(abertos.length, 1);
  // Fechou a lista de apps: não abre nada por conta própria.
  const cancelou = await L.compartilhar(texto, { navigator: { share: async () => { const e = new Error('x'); e.name = 'AbortError'; throw e; } }, telaDeToque: true, abrir: (u) => abertos.push(u) });
  assert.equal(cancelou, 'cancelou');
  assert.equal(abertos.length, 1);
  // Falha do compartilhar nativo: cai no wa.me.
  assert.equal(await L.compartilhar(texto, { navigator: { share: async () => { throw new Error('indisponível'); } }, telaDeToque: true, abrir: (u) => abertos.push(u) }), 'abriu');
  assert.equal(abertos.length, 2);
});

// ---------- Acerto: o alvo e as cobranças ----------
test('alvo do acerto: um jogo OU um mês do grupo; nenhum dos dois, os dois ou ids ruins recusam', () => {
  assert.deepEqual(L.alvoDoAcerto({ groupId: GRUPO, gameId: JOGO, billingMonth: null, groupName: 'X' }), { groupId: GRUPO, gameId: JOGO, mes: null });
  assert.deepEqual(L.alvoDoAcerto({ groupId: GRUPO, billingMonth: '2026-12-01' }), { groupId: GRUPO, gameId: null, mes: '2026-12' });
  assert.deepEqual(L.alvoDoAcerto({ groupId: GRUPO, billingMonth: '2026-12' }), { groupId: GRUPO, gameId: null, mes: '2026-12' });
  assert.equal(L.alvoDoAcerto({ groupId: GRUPO }), null);
  assert.equal(L.alvoDoAcerto({ groupId: GRUPO, gameId: JOGO, billingMonth: '2026-12-01' }), null);
  assert.equal(L.alvoDoAcerto({ groupId: GRUPO, gameId: 'x' }), null);
  assert.equal(L.alvoDoAcerto({ groupId: 'x', gameId: JOGO }), null);
  assert.equal(L.alvoDoAcerto({ groupId: GRUPO, billingMonth: '2026-13-01' }), null);
  assert.equal(L.alvoDoAcerto({ groupId: GRUPO, billingMonth: '2026-12-15' }), null, 'o mês do link é o dia 1');
  assert.equal(L.alvoDoAcerto(null), null);
  assert.equal(L.alvoDoAcerto('x'), null);
});

const cobranca = (extra) => ({ chargeId: C1, kind: 'GAME', gameId: JOGO, billingMonth: null, guestName: null, dueDate: '2026-12-19', payableCents: 2500, overdue: false, ...extra });

test('cobranças do link de jogo: só kind GAME daquele jogo, a do atleta e as dos convidados dele', () => {
  const alvo = { groupId: GRUPO, gameId: JOGO, mes: null };
  const abertas = [
    cobranca({ chargeId: C1 }),
    cobranca({ chargeId: C2, guestName: 'Rafa' }),
    cobranca({ chargeId: C3, gameId: OUTRO_JOGO }),
    cobranca({ chargeId: '44444444-4444-4444-8444-444444444444', kind: 'MONTHLY', gameId: null, billingMonth: '2026-12-01' }),
    cobranca({ chargeId: '55555555-5555-4555-8555-555555555555', kind: 'OTHER' }),
  ];
  const certas = L.cobrancasDoAlvo(abertas, alvo);
  assert.deepEqual(certas.map((c) => c.chargeId), [C1, C2]);
  assert.deepEqual(L.cobrancasDoAlvo([], alvo), []);
});

test('cobranças do link de mensalidade: só MONTHLY do mês exato; outro mês, jogo e diária não entram', () => {
  const alvo = { groupId: GRUPO, gameId: null, mes: '2026-12' };
  const mensal = (id, mes) => cobranca({ chargeId: id, kind: 'MONTHLY', gameId: null, billingMonth: mes, dueDate: mes.slice(0, 7) + '-15', payableCents: 9000 });
  const abertas = [mensal(C1, '2026-12-01'), mensal(C2, '2026-11-01'), mensal(C3, '2027-12-01'), cobranca({ chargeId: '44444444-4444-4444-8444-444444444444' })];
  assert.deepEqual(L.cobrancasDoAlvo(abertas, alvo).map((c) => c.chargeId), [C1]);
});

test('cobrança malformada no alvo (valor, id, tipo ou repetida) recusa tudo em vez de adivinhar o valor', () => {
  const alvo = { groupId: GRUPO, gameId: JOGO, mes: null };
  for (const ruim of [{ payableCents: 0 }, { payableCents: -1 }, { payableCents: 25.5 }, { payableCents: '2500' }, { chargeId: 'x' }, { kind: 'GAME', payableCents: null }]) {
    assert.equal(L.cobrancasDoAlvo([cobranca(ruim)], alvo), null, JSON.stringify(ruim));
  }
  assert.equal(L.cobrancasDoAlvo([cobranca(), cobranca()], alvo), null, 'a mesma cobrança duas vezes');
  // Lixo fora do alvo não atrapalha.
  assert.deepEqual(L.cobrancasDoAlvo([cobranca(), cobranca({ chargeId: 'x', gameId: OUTRO_JOGO, payableCents: 0 })], alvo).length, 1);
  assert.equal(L.cobrancasDoAlvo(undefined, alvo), null);
});

test('resumo do pagamento: uma cobrança só mostra o total e quem recebe; várias mostram uma linha cada', () => {
  const me = { payeeName: 'Léo Martins', groupName: ' Vôlei do Parque ' };
  const unica = L.resumoDoAcerto(me, { gameId: JOGO, mes: null }, [cobranca()]);
  assert.equal(unica.exibirLinhas, false);
  assert.equal(unica.total, `R$${NBSP}25,00`);
  assert.equal(unica.totalCentavos, 2500);
  assert.equal(unica.titulo, 'Pagar meu jogo');
  assert.equal(unica.assunto, 'Jogo de sábado · 19/12');
  assert.equal(unica.destinatario, 'Quem recebe: Léo Martins, organizador');
  assert.equal(unica.grupo, 'Vôlei do Parque');

  const varias = L.resumoDoAcerto(me, { gameId: JOGO, mes: null }, [cobranca(), cobranca({ chargeId: C2, guestName: 'Rafa', payableCents: 3000 })]);
  assert.equal(varias.exibirLinhas, true);
  assert.deepEqual(varias.linhas, [{ rotulo: 'Sua diária', valor: `R$${NBSP}25,00` }, { rotulo: 'Convidado: Rafa', valor: `R$${NBSP}30,00` }]);
  assert.equal(varias.total, `R$${NBSP}55,00`);
  assert.equal(varias.totalCentavos, 5500);

  const mes = L.resumoDoAcerto({ payeeName: null }, { gameId: null, mes: '2026-12' }, [cobranca({ kind: 'MONTHLY', gameId: null, billingMonth: '2026-12-01', dueDate: '2026-12-15', payableCents: 9000, overdue: true })]);
  assert.equal(mes.titulo, 'Pagar mensalidade');
  assert.equal(mes.assunto, 'Mensalidade de dezembro · venceu em 15/12');
  assert.equal(mes.destinatario, 'Quem recebe: o organizador do grupo');
  assert.equal(mes.exibirLinhas, false);
  assert.equal(mes.atrasada, true);
});

test('meios de pagamento: os que o /me liberou; o Pix só com a chave da conta pronta', () => {
  assert.deepEqual(L.metodosDoAcerto({ methods: ['PIX', 'CARD'], pixReady: true }), ['PIX', 'CARD']);
  assert.deepEqual(L.metodosDoAcerto({ methods: ['PIX', 'CARD'], pixReady: false }), ['CARD']);
  assert.deepEqual(L.metodosDoAcerto({ methods: ['PIX'], pixReady: true }), ['PIX']);
  assert.deepEqual(L.metodosDoAcerto({ methods: ['CARD'], pixReady: true }), ['CARD']);
  assert.deepEqual(L.metodosDoAcerto({ methods: [], pixReady: true }), []);
  assert.deepEqual(L.metodosDoAcerto({}), []);
  assert.deepEqual(L.metodosDoAcerto({ methods: ['BOLETO'], pixReady: true }), []);
});

test('recorrência no cartão: ativa e confirmando bloqueiam o pagamento; recusada libera o pagamento avulso; nada oferece contratar', () => {
  const mensal = [cobranca({ kind: 'MONTHLY', gameId: null, billingMonth: '2026-12-01' })];
  const alvoMes = { groupId: GRUPO, gameId: null, mes: '2026-12' };
  const rec = (status, extra) => ({ recurrence: { status, amountCents: 9000, nextChargeDate: '2027-01-15', refusedChargeId: null, history: [], ...extra } });

  const ativa = L.recorrenciaDoAcerto(rec('ACTIVE'), mensal, alvoMes);
  assert.equal(ativa.tipo, 'ativa');
  assert.equal(ativa.bloqueia, true);
  assert.deepEqual(ativa.dados, [{ rotulo: 'Valor no cartão', valor: `R$${NBSP}90,00 por mês` }, { rotulo: 'Próxima cobrança', valor: '15/01' }]);
  assert.equal(L.recorrenciaDoAcerto(rec('AUTHORIZING'), mensal, alvoMes).bloqueia, true);

  const recusada = L.recorrenciaDoAcerto(rec('REFUSED', { refusedChargeId: C1 }), mensal, alvoMes);
  assert.equal(recusada.tipo, 'recusada');
  assert.equal(recusada.bloqueia, false);
  assert.doesNotMatch(JSON.stringify(recusada), /tenta de novo|automático tenta/i, 'a próxima data pode ser de outro mês: sem promessa de nova tentativa');
  assert.equal(recusada.dados.some((d) => d.rotulo === 'Próxima cobrança'), false);
  assert.equal(L.recorrenciaDoAcerto(rec('REFUSED', { refusedChargeId: C3 }), mensal, alvoMes), null, 'recusa de outra cobrança');

  assert.equal(L.recorrenciaDoAcerto(rec('NONE'), mensal, alvoMes), null);
  assert.equal(L.recorrenciaDoAcerto({ recurrence: null }, mensal, alvoMes), null);
  assert.equal(L.recorrenciaDoAcerto({}, mensal, alvoMes), null);
  // Diária de jogo não tem a ver com a mensalidade no cartão.
  assert.equal(L.recorrenciaDoAcerto(rec('ACTIVE'), [cobranca()], { groupId: GRUPO, gameId: JOGO, mes: null }), null);
  // Mensalidade futura sem cobrança em aberto: a recorrência aparece mesmo assim.
  assert.equal(L.recorrenciaDoAcerto(rec('ACTIVE'), [], alvoMes).bloqueia, true);
  const todos = JSON.stringify([ativa, recusada, L.recorrenciaDoAcerto(rec('AUTHORIZING'), mensal, alvoMes)]);
  assert.doesNotMatch(todos, /ativar|cadastrar|contratar|cancelar|aderir/i);
});

// ---------- Acerto: Pix, cartão e o envelope ----------
test('endereço do cartão: só https do Asaas (produção ou sandbox), sem usuário, porta, espaço ou outro domínio', () => {
  for (const ok of ['https://www.asaas.com/c/abc123', 'https://asaas.com/checkoutSession/show?id=x', 'https://sandbox.asaas.com/checkoutSession/show?id=x', 'https://www.sandbox.asaas.com/x']) {
    assert.equal(L.urlDoCartaoValida(ok), true, ok);
  }
  for (const ruim of [
    'http://www.asaas.com/c/x', 'https://asaas.com.evil.test/x', 'https://evil.test/https://asaas.com/', 'https://user:senha@asaas.com/x',
    'https://asaas.com:8443/x', 'javascript:alert(1)', 'data:text/html,x', '//asaas.com/x', 'https://asaas.com/x y', 'https://www.asaas.com.br/x',
    'https://notasaas.com/x', '', null, undefined, 42, 'https://' + 'a'.repeat(3000) + '.asaas.com/',
  ]) {
    assert.equal(L.urlDoCartaoValida(ruim), false, String(ruim));
  }
});

const PAYLOAD = '00020126580014br.gov.bcb.pix0136quadra@example.invalid5204000053039865406' + '50.00' + '5802BR5909SAQZ TESTE6009SAO PAULO62070503***6304ABCD';
const IMAGEM = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';
const codigoPix = (extra) => ({ codeId: C1, method: 'PIX', amountCents: 5000, chargeIds: [C2, C3], status: 'PENDING', pix: { payload: PAYLOAD, image: IMAGEM }, card: null, ...extra });
const esperadoPix = { metodo: 'PIX', chargeIds: [C3, C2] };

test('código Pix: copia e cola e QR da resposta; o que não bate com o pedido ou vem malformado é recusado', () => {
  const lido = L.lerCodigo(codigoPix(), esperadoPix);
  assert.deepEqual(lido, { id: C1, metodo: 'PIX', centavos: 5000, status: 'PENDING', pix: { payload: PAYLOAD, imagem: IMAGEM }, cartaoUrl: '', preparando: false });
  assert.equal(L.lerCodigo(codigoPix({ pix: { payload: PAYLOAD, image: 'não é base64!' } }), esperadoPix).pix.imagem, '', 'sem QR, o copia e cola ainda vale');
  assert.equal(L.lerCodigo(codigoPix({ pix: { payload: PAYLOAD } }), esperadoPix).pix.imagem, '');
  assert.equal(L.lerCodigo(codigoPix({ chargeIds: [C2] }), esperadoPix), null, 'outras cobranças');
  assert.equal(L.lerCodigo(codigoPix({ chargeIds: [C2, C1] }), esperadoPix), null);
  assert.equal(L.lerCodigo(codigoPix({ method: 'CARD' }), esperadoPix), null, 'outro meio');
  assert.equal(L.lerCodigo(codigoPix({ codeId: 'x' }), esperadoPix), null);
  assert.equal(L.lerCodigo(codigoPix({ amountCents: 0 }), esperadoPix), null);
  assert.equal(L.lerCodigo(codigoPix({ amountCents: 50.5 }), esperadoPix), null);
  assert.equal(L.lerCodigo(codigoPix({ status: 'OUTRO' }), esperadoPix), null);
  assert.equal(L.lerCodigo(codigoPix({ pix: { payload: 'curto', image: IMAGEM } }), esperadoPix), null);
  assert.equal(L.lerCodigo(codigoPix({ pix: { payload: PAYLOAD + '\n<script>', image: IMAGEM } }), esperadoPix), null);
  assert.equal(L.lerCodigo(null, esperadoPix), null);
});

test('código ainda sendo criado: PENDING sem Pix e sem cartão é "preparando", não erro; pago, vencido e cancelado não pedem Pix', () => {
  const preparando = L.lerCodigo(codigoPix({ pix: null }), esperadoPix);
  assert.equal(preparando.status, 'PENDING');
  assert.equal(preparando.preparando, true);
  assert.equal(preparando.pix, null);
  const cartao = { codeId: C1, method: 'CARD', amountCents: 5000, chargeIds: [C2, C3], status: 'PENDING', pix: null, card: null };
  assert.equal(L.lerCodigo(cartao, { metodo: 'CARD', chargeIds: [C2, C3] }).preparando, true);
  for (const status of ['PAID', 'EXPIRED', 'CANCELLED']) {
    const l = L.lerCodigo(codigoPix({ status, pix: null }), esperadoPix);
    assert.equal(l.status, status);
    assert.equal(l.preparando, false);
  }
});

test('código de cartão: a página só aceita o endereço do Asaas; qualquer outro link da resposta é recusado', () => {
  const base = { codeId: C1, method: 'CARD', amountCents: 5000, chargeIds: [C2, C3], status: 'PENDING', pix: null };
  const esperado = { metodo: 'CARD', chargeIds: [C2, C3] };
  const bom = L.lerCodigo({ ...base, card: { checkoutUrl: 'https://sandbox.asaas.com/checkoutSession/show?id=abc' } }, esperado);
  assert.equal(bom.cartaoUrl, 'https://sandbox.asaas.com/checkoutSession/show?id=abc');
  assert.equal(L.lerCodigo({ ...base, card: { checkoutUrl: 'https://evil.test/pague' } }, esperado), null);
  assert.equal(L.lerCodigo({ ...base, card: { checkoutUrl: 'saqz://pagar' } }, esperado), null);
  assert.equal(L.lerCodigo({ ...base, card: { checkoutUrl: 'http://www.asaas.com/x' } }, esperado), null);
});

test('envelope dos recebimentos: sucesso, resultado pendente (202) e cada erro em um tipo que a tela entende', () => {
  assert.deepEqual(L.resultadoDoEnvelope(200, { value: { a: 1 }, requestId: C1 }), { tipo: 'ok', valor: { a: 1 } });
  assert.deepEqual(L.resultadoDoEnvelope(202, { error: 'RESULT_PENDING', requestId: C1 }), { tipo: 'pendente' });
  assert.deepEqual(L.resultadoDoEnvelope(202, null), { tipo: 'pendente' });
  const erro = (status, corpo) => L.resultadoDoEnvelope(status, corpo).erro;
  assert.equal(erro(409, { error: 'DOCUMENT_REQUIRED' }), 'CPF');
  assert.equal(erro(409, { error: 'CHARGE_NOT_PAYABLE' }), 'COBRANCA_MUDOU');
  assert.equal(erro(409, { error: 'CONFLICT' }), 'CONFLITO');
  assert.equal(erro(503, { error: 'PIX_NOT_READY' }), 'PIX_NAO_PRONTO');
  assert.equal(erro(503, { error: 'PROVIDER_UNAVAILABLE' }), 'INDISPONIVEL');
  assert.equal(erro(503, { error: 'CONFIGURATION_UNAVAILABLE' }), 'INDISPONIVEL');
  assert.equal(erro(404, { error: 'NOT_FOUND' }), 'NAO_ACHOU');
  assert.equal(erro(404, { error: 'UNAUTHORIZED' }), 'NAO_ACHOU');
  assert.equal(erro(400, { error: 'INVALID_INPUT' }), 'INVALIDO');
  assert.equal(erro(403, { error: 'OPERATIONS_DISABLED' }), 'DESATIVADO');
  assert.equal(erro(403, { error: 'INELIGIBLE_PLAN' }), 'DESATIVADO');
  assert.equal(erro(401, { code: 'AUTHENTICATION_REQUIRED' }), 'SESSAO');
  assert.equal(erro(0, null), 'REDE');
  assert.equal(erro(500, {}), 'INDISPONIVEL');
  assert.equal(erro(200, { requestId: C1 }), 'OUTRO', '200 sem value');
});

test('textos do acerto: o link ou a conta errada oferecem trocar; nenhum manda ao app nem promete cobrança', () => {
  for (const erro of ['LINK_INVALIDO', 'NAO_ACHOU', 'INVALIDO', 'OUTRO', 'REDE', 'INDISPONIVEL', 'SUSPENSA', 'LIMITE']) {
    const m = L.mensagemDoAcerto(erro, { segundos: 60 });
    assert.ok(m.titulo && m.texto, erro);
    assert.doesNotMatch(m.titulo + m.texto, /\bapp\b|aplicativo|baixe|loja|nada é cobrado|nada foi cobrado/i, erro);
  }
  assert.equal(L.mensagemDoAcerto('LINK_INVALIDO').trocar, true);
  assert.equal(L.mensagemDoAcerto('NAO_ACHOU').trocar, true);
  assert.equal(L.mensagemDoAcerto('REDE').tentar, true);
});

// ---------- CPF ----------
test('CPF: 11 dígitos com os dois verificadores; máscara enquanto digita; repetidos não valem', () => {
  assert.equal(L.cpfValido('52998224725'), true);
  assert.equal(L.cpfValido('11144477735'), true);
  assert.equal(L.cpfValido('52998224724'), false);
  assert.equal(L.cpfValido('11111111111'), false);
  assert.equal(L.cpfValido('1234567890'), false);
  assert.equal(L.cpfValido('529.982.247-25'), false, 'a validação recebe só dígitos');
  assert.equal(L.cpfValido(''), false);
  assert.equal(L.cpfValido(null), false);
  assert.equal(L.digitosDoCpf('529.982.247-25 x'), '52998224725');
  assert.equal(L.digitosDoCpf('52998224725999'), '52998224725');
  assert.equal(L.formatarCpf('52998224725'), '529.982.247-25');
  assert.equal(L.formatarCpf('5299'), '529.9');
  assert.equal(L.formatarCpf('529982'), '529.982');
  assert.equal(L.formatarCpf(''), '');
});

test('os avisos do login são os mesmos do /criar/lista/', () => {
  assert.equal(L.erroDaEntrada('EMAIL_SENHA'), 'E-mail ou senha não conferem.');
  assert.match(L.erroDaEntrada('OUTRA_FORMA'), /outro caminho/);
  assert.equal(L.erroDaEntrada('desconhecido'), 'E-mail ou senha não conferem.');
});
