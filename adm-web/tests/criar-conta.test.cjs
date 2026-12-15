// Onboarding da web (/criar/): login (Google ou e-mail) e gravação de uma vez, com o mesmo draftId nas repetições.
// Ordem combinada com a fatia 1: login → PUT /api/session → (cupom) POST /subscriptions/trial/coupon →
// POST /api/onboarding/group-and-game. Nada vai à API antes do login.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const C = require('../criar/conta.js');

const flush = () => new Promise(setImmediate);
const PEDIDO = { draftId: '2b0c7f2e-8a51-4c1e-9d3e-7f6a5b4c3d2e', timeZone: 'America/Sao_Paulo', group: { name: 'Vôlei de quinta' }, game: { weekday: 'THURSDAY' } };
const RESULTADO = { group: { id: 'g-1', name: 'Vôlei de quinta' }, game: { id: 'j-1', localDate: '2026-12-03' } };

function resposta(status, corpo) {
  return { ok: status >= 200 && status < 300, status, json: async () => (corpo === undefined ? {} : corpo) };
}

function montar(opcoes = {}) {
  const chamadas = [];
  const avisos = [];
  const medidas = [];
  const sessao = new Map();
  const respostas = Object.assign({
    'PUT /api/session': () => resposta(200, { user: { phone: '+5511999990000', phoneRequired: false } }),
    'POST /subscriptions/trial/coupon': () => resposta(200, {}),
    'POST /api/onboarding/group-and-game': () => resposta(201, RESULTADO),
    'POST /api/email-verification/request': () => resposta(202),
  }, opcoes.respostas || {});
  const user = {
    uid: 'u-1',
    displayName: opcoes.displayName === undefined ? 'Ana Souza' : opcoes.displayName,
    perfil: [],
    tokens: [],
    getIdToken(forcar) { this.tokens.push(Boolean(forcar)); return Promise.resolve('token-1'); },
    updateProfile(perfil) { this.perfil.push(perfil); this.displayName = perfil.displayName; return Promise.resolve(); },
  };
  const auth = {
    currentUser: opcoes.conectado ? user : null,
    popups: 0,
    redirects: 0,
    saidas: 0,
    provedores: [],
    signInWithPopup(provedor) {
      this.popups += 1;
      this.provedores.push(provedor.providerId);
      if (opcoes.popup) return opcoes.popup(provedor);
      auth.currentUser = user;
      return Promise.resolve({ user, additionalUserInfo: { isNewUser: Boolean(opcoes.novo) } });
    },
    signInWithRedirect() { this.redirects += 1; return new Promise(() => {}); },
    getRedirectResult() {
      if (opcoes.semRetornoDoGoogle) return Promise.resolve({ user: null });
      auth.currentUser = user;
      return Promise.resolve({ user, additionalUserInfo: { isNewUser: true } });
    },
    createUserWithEmailAndPassword(email, senha) {
      if (opcoes.erroDeLogin) return Promise.reject({ code: opcoes.erroDeLogin });
      auth.currentUser = user;
      user.displayName = null;
      return Promise.resolve({ user });
    },
    signInWithEmailAndPassword() {
      if (opcoes.erroDeLogin) return Promise.reject({ code: opcoes.erroDeLogin });
      auth.currentUser = user;
      return Promise.resolve({ user });
    },
    signOut() { this.saidas += 1; auth.currentUser = null; return Promise.resolve(); },
  };
  let cupom = opcoes.cupom || '';
  const fluxo = C.criarFluxo({
    auth,
    provedorGoogle: () => ({ providerId: 'google.com' }),
    provedorApple: () => ({ providerId: 'apple.com' }),
    apiBaseUrl: 'https://api.saqz.test/',
    fetch: (url, pedido) => {
      const caminho = url.replace('https://api.saqz.test', '');
      const chave = pedido.method + ' ' + caminho;
      chamadas.push({ chave, pedido, corpo: pedido.body ? JSON.parse(pedido.body) : undefined });
      const responder = respostas[chave];
      if (!responder) return Promise.reject(new Error('rota inesperada ' + chave));
      return Promise.resolve().then(responder);
    },
    pedido: () => PEDIDO,
    cupom: () => cupom,
    sessao: { getItem: (k) => (sessao.has(k) ? sessao.get(k) : null), setItem: (k, v) => sessao.set(k, v), removeItem: (k) => sessao.delete(k) },
    aviso: (evento) => avisos.push(evento),
    track: (nome, params) => medidas.push({ nome, params }),
  });
  return { fluxo, auth, user, chamadas, avisos, medidas, sessao, trocarCupom: (c) => { cupom = c; } };
}
const rotas = (chamadas) => chamadas.map((c) => c.chave);
const ultimo = (avisos) => avisos[avisos.length - 1];

test('Google: entra, cria a sessão e grava grupo e jogo de uma vez com o draftId do rascunho', async () => {
  const t = montar({ novo: true });
  t.fluxo.comGoogle();
  assert.equal(t.auth.popups, 1, 'a janela do Google abre no mesmo toque, sem esperar um tick');
  await flush(); await flush();
  assert.deepEqual(rotas(t.chamadas), ['PUT /api/session', 'POST /api/onboarding/group-and-game']);
  assert.deepEqual(t.chamadas[1].corpo, PEDIDO);
  assert.equal(t.chamadas[1].pedido.headers.Authorization, 'Bearer token-1');
  assert.equal(t.chamadas[1].pedido.headers['Content-Type'], 'application/json');
  assert.deepEqual(ultimo(t.avisos), { tipo: 'salvo', resultado: { group: RESULTADO.group, game: RESULTADO.game, criado: true }, contaNova: true });
  assert.ok(t.medidas.some((m) => m.nome === 'sign_up'));
});

test('nada vai à API antes do login: fechar a janela do Google volta à tela sem gravar', async () => {
  const t = montar({ popup: () => Promise.reject({ code: 'auth/popup-closed-by-user' }) });
  t.fluxo.comGoogle();
  await flush();
  assert.deepEqual(t.chamadas, []);
  assert.deepEqual(ultimo(t.avisos), { tipo: 'livre' });
});

test('dois toques seguidos abrem uma janela só', async () => {
  const t = montar({ popup: () => new Promise(() => {}) });
  t.fluxo.comGoogle();
  t.fluxo.comGoogle();
  assert.equal(t.auth.popups, 1);
  assert.equal(t.fluxo.ocupado(), true);
});

test('janela bloqueada: vai e volta pelo redirecionamento e grava ao voltar', async () => {
  const t = montar({ popup: () => Promise.reject({ code: 'auth/popup-blocked' }) });
  t.fluxo.comGoogle();
  await flush();
  assert.equal(t.auth.redirects, 1);
  assert.equal(t.sessao.get(C.MARCA_REDIRECT), 'google');
  assert.deepEqual(t.chamadas, []);
  // A página recarrega na volta: outro fluxo, mesma sessão do navegador.
  const volta = montar();
  volta.sessao.set(C.MARCA_REDIRECT, '1');
  const voltou = await volta.fluxo.retomarLogin();
  await flush(); await flush();
  assert.equal(voltou, true);
  assert.equal(volta.sessao.has(C.MARCA_REDIRECT), false);
  assert.deepEqual(rotas(volta.chamadas), ['PUT /api/session', 'POST /api/onboarding/group-and-game']);
  assert.equal(ultimo(volta.avisos).tipo, 'salvo');
});

test('sem a marca da ida ao Google, uma sessão antiga não grava sozinha', async () => {
  const t = montar({ conectado: true });
  assert.equal(await t.fluxo.retomarLogin(), false);
  assert.deepEqual(t.chamadas, []);
});

test('volta do Google sem conta (cancelou lá) não grava', async () => {
  const t = montar({ semRetornoDoGoogle: true });
  t.sessao.set(C.MARCA_REDIRECT, '1');
  await t.fluxo.retomarLogin();
  assert.deepEqual(t.chamadas, []);
  assert.deepEqual(ultimo(t.avisos), { tipo: 'livre' });
});

test('com cupom: o cupom vai antes do grupo', async () => {
  const t = montar({ cupom: 'ARENA10' });
  t.fluxo.comGoogle();
  await flush(); await flush(); await flush();
  assert.deepEqual(rotas(t.chamadas), ['PUT /api/session', 'POST /subscriptions/trial/coupon', 'POST /api/onboarding/group-and-game']);
  assert.deepEqual(t.chamadas[1].corpo, { code: 'ARENA10' });
});

test('cupom inválido (400) e conta sem teste grátis (409) param antes de existir grupo', async () => {
  for (const [status, codigo] of [[400, 'CUPOM_INVALIDO'], [409, 'CUPOM_NAO_VALE']]) {
    const t = montar({ cupom: 'X1', respostas: { 'POST /subscriptions/trial/coupon': () => resposta(status) } });
    t.fluxo.comGoogle();
    await flush(); await flush(); await flush();
    assert.deepEqual(rotas(t.chamadas), ['PUT /api/session', 'POST /subscriptions/trial/coupon']);
    assert.equal(ultimo(t.avisos).codigo, codigo);
  }
});

test('erro na gravação: avisa, e a nova tentativa manda o mesmo rascunho (mesmo draftId)', async () => {
  let vezes = 0;
  const t = montar({ respostas: { 'POST /api/onboarding/group-and-game': () => (++vezes === 1 ? resposta(503) : resposta(200, RESULTADO)) } });
  t.fluxo.comGoogle();
  await flush(); await flush(); await flush();
  assert.deepEqual(ultimo(t.avisos), { tipo: 'erro', codigo: 'FALHA', campos: undefined });
  t.fluxo.comContaAtual();
  await flush(); await flush(); await flush();
  const gravacoes = t.chamadas.filter((c) => c.chave === 'POST /api/onboarding/group-and-game');
  assert.equal(gravacoes.length, 2);
  assert.deepEqual(gravacoes[0].corpo, gravacoes[1].corpo);
  assert.equal(ultimo(t.avisos).tipo, 'salvo');
  assert.equal(ultimo(t.avisos).resultado.criado, false, '200 = repetição do mesmo rascunho');
});

test('rede caída na gravação vira o mesmo aviso de "tente de novo"', async () => {
  const t = montar({ respostas: { 'POST /api/onboarding/group-and-game': () => Promise.reject(new TypeError('Failed to fetch')) } });
  t.fluxo.comGoogle();
  await flush(); await flush(); await flush();
  assert.equal(ultimo(t.avisos).codigo, 'FALHA');
});

test('respostas da gravação: limite do plano, plano acaba antes, campos e sessão vencida', async () => {
  const casos = [
    [resposta(403, { code: 'GROUP_LIMIT_EXCEEDED' }), 'LIMITE'],
    [resposta(422, { code: 'GAME_AFTER_PLAN_END' }), 'PLANO_ACABA'],
    [resposta(403, { code: 'ACCOUNT_SUSPENDED' }), 'SUSPENSA'],
    [resposta(400, { code: 'VALIDATION_FAILED', fieldErrors: { 'game.venue.name': ['x'] } }), 'CAMPOS'],
    [resposta(401, { code: 'AUTHENTICATION_REQUIRED' }), 'SESSAO'],
  ];
  for (const [r, codigo] of casos) {
    const t = montar({ respostas: { 'POST /api/onboarding/group-and-game': () => r } });
    t.fluxo.comGoogle();
    await flush(); await flush(); await flush();
    const aviso = ultimo(t.avisos);
    assert.equal(aviso.codigo, codigo);
    if (codigo === 'CAMPOS') assert.deepEqual(aviso.campos, { 'game.venue.name': ['x'] });
    if (codigo === 'SESSAO') { await flush(); assert.equal(t.auth.saidas, 1); }
  }
});

test('sessão recusada não chega a gravar', async () => {
  const t = montar({ respostas: { 'PUT /api/session': () => resposta(403, { code: 'ACCOUNT_SUSPENDED' }) } });
  t.fluxo.comGoogle();
  await flush(); await flush();
  assert.deepEqual(rotas(t.chamadas), ['PUT /api/session']);
  assert.equal(ultimo(t.avisos).codigo, 'SUSPENSA');
});

const SEM_TELEFONE = { user: { phone: null, phoneRequired: true } };
const COM_TELEFONE = { user: { phone: '+5511987654321', phoneRequired: false } };

test('celular brasileiro aceita +55 e DDD, sem cortar números inválidos ou aceitar fixo', () => {
  for (const valor of ['11987654321', '(11) 98765-4321', '5511987654321', '+55 (11) 98765-4321']) {
    assert.equal(C.formatarTelefone(valor), '(11) 98765-4321');
    assert.equal(C.digitosDoTelefone(valor), '11987654321');
    assert.equal(C.telefoneValido(valor), true);
  }
  assert.equal(C.formatarTelefone('55998765432'), '(55) 99876-5432');
  for (const valor of ['', '119', '1133334444', '11887654321', '00987654321', '119876543210', '+11987654321', '+1 11987654321', '11+987654321', '559987654321']) {
    assert.equal(C.telefoneValido(C.formatarTelefone(valor)), false, valor);
  }
});

test('e-mail: valida o WhatsApp antes de abrir a conta', async () => {
  const t = montar();
  await t.fluxo.comEmail('criar', 'Ana Souza', 'ana@exemplo.com', 'segredo123', '1133334444');
  assert.equal(t.auth.currentUser, null);
  assert.equal(ultimo(t.avisos).codigo, 'TELEFONE_INVALIDO');
  assert.deepEqual(t.chamadas, []);
});

test('e-mail: cria a conta com nome e celular e salva o perfil antes do cupom e do jogo', async () => {
  const t = montar({ cupom: 'TESTE', respostas: {
    'PUT /api/session': () => resposta(200, SEM_TELEFONE),
    'PATCH /api/session/profile': () => resposta(200, COM_TELEFONE),
  } });
  await t.fluxo.comEmail('criar', 'Ana Souza', 'ana@exemplo.com', 'segredo123', '+55 (11) 98765-4321');
  assert.deepEqual(t.user.perfil, [{ displayName: 'Ana Souza' }]);
  assert.ok(t.user.tokens.includes(true), 'token novo leva o nome ao backend');
  assert.ok(rotas(t.chamadas).includes('POST /api/email-verification/request'));
  assert.deepEqual(rotas(t.chamadas).filter(r => !r.includes('verification')), [
    'PUT /api/session', 'PATCH /api/session/profile', 'POST /subscriptions/trial/coupon', 'POST /api/onboarding/group-and-game',
  ]);
  const perfil = t.chamadas.find(c => c.chave.startsWith('PATCH'));
  assert.deepEqual(perfil.corpo, { phone: '11987654321' });
  assert.equal(perfil.pedido.headers.Authorization, 'Bearer token-1');
  assert.deepEqual(ultimo(t.chamadas).corpo, PEDIDO);
  assert.doesNotMatch(JSON.stringify([t.medidas, t.avisos]), /98765/);
  assert.equal(ultimo(t.avisos).tipo, 'salvo');
  assert.equal(ultimo(t.avisos).contaNova, true);
});

for (const metodo of ['google', 'apple', 'email', 'sessao']) {
  test(metodo + ' sem celular: pede apenas o número, continua na mesma conta e ignora toque duplo', async () => {
    const t = montar({ conectado: metodo === 'sessao', novo: true, cupom: 'TESTE', respostas: {
      'PUT /api/session': () => resposta(200, SEM_TELEFONE),
      'PATCH /api/session/profile': () => resposta(200, COM_TELEFONE),
    } });
    if (metodo === 'google') await t.fluxo.comGoogle();
    if (metodo === 'apple') await t.fluxo.comApple();
    if (metodo === 'email') await t.fluxo.comEmail('entrar', '', 'ana@exemplo.test', 'segredo123', '11900000000');
    if (metodo === 'sessao') await t.fluxo.comContaAtual();
    assert.deepEqual(ultimo(t.avisos), { tipo: 'telefone' });
    assert.deepEqual(rotas(t.chamadas), ['PUT /api/session']);
    await Promise.all([t.fluxo.comContaAtual('11987654321'), t.fluxo.comContaAtual('11987654321')]);
    assert.deepEqual(rotas(t.chamadas).filter(r => !r.startsWith('PUT')), [
      'PATCH /api/session/profile', 'POST /subscriptions/trial/coupon', 'POST /api/onboarding/group-and-game',
    ]);
    assert.equal(t.auth.popups, ['google', 'apple'].includes(metodo) ? 1 : 0);
    assert.equal(ultimo(t.avisos).tipo, 'salvo');
    assert.equal(ultimo(t.avisos).contaNova, ['google', 'apple'].includes(metodo));
    assert.equal(t.medidas.find(m => m.nome === 'group_created').params.method, metodo);
  });
}

test('a volta pelo redirecionamento respeita o número preenchido em outro aparelho enquanto a tela estava aberta', async () => {
  let consultas = 0;
  const t = montar({ respostas: { 'PUT /api/session': () => resposta(200, ++consultas === 1 ? SEM_TELEFONE : COM_TELEFONE) } });
  t.sessao.set(C.MARCA_REDIRECT, 'apple');
  await t.fluxo.retomarLogin();
  assert.equal(ultimo(t.avisos).tipo, 'telefone');
  await t.fluxo.comContaAtual('11988887777');
  assert.equal(ultimo(t.avisos).tipo, 'salvo');
  assert.ok(!rotas(t.chamadas).some(r => r.startsWith('PATCH')));
});

test('celular recusado, perfil incompleto e rede instável não consomem cupom nem criam grupo', async () => {
  const respostas = [() => resposta(400), () => resposta(200, SEM_TELEFONE), () => Promise.reject(new Error('offline')), () => resposta(200, COM_TELEFONE)];
  const t = montar({ cupom: 'TESTE', respostas: {
    'PUT /api/session': () => resposta(200, SEM_TELEFONE),
    'PATCH /api/session/profile': () => respostas.shift()(),
  } });
  await t.fluxo.comEmail('criar', 'Ana', 'ana@exemplo.test', 'segredo123', '11911112222');
  assert.deepEqual(ultimo(t.avisos), { tipo: 'telefone', codigo: 'TELEFONE_INVALIDO' });
  for (let n = 0; n < 2; n++) {
    await t.fluxo.comContaAtual('11987654321');
    assert.deepEqual(ultimo(t.avisos), { tipo: 'telefone', codigo: 'TELEFONE_REDE' });
    assert.ok(!rotas(t.chamadas).some(r => r.includes('coupon') || r.includes('group-and-game')));
  }
  await t.fluxo.comContaAtual('11987654321');
  assert.equal(ultimo(t.avisos).tipo, 'salvo');
  assert.equal(t.medidas.filter(m => m.nome === 'sign_up').length, 1);
  assert.equal(ultimo(t.avisos).contaNova, true);
});

test('sair enquanto salva o perfil não cria jogo nem consome cupom na conta anterior', async () => {
  let terminar;
  const t = montar({ cupom: 'TESTE', respostas: {
    'PUT /api/session': () => resposta(200, SEM_TELEFONE),
    'PATCH /api/session/profile': () => new Promise(resolve => { terminar = resolve; }),
  } });
  await t.fluxo.comGoogle();
  const envio = t.fluxo.comContaAtual('11987654321');
  await flush();
  await t.fluxo.sair();
  terminar(resposta(200, COM_TELEFONE));
  await envio;
  assert.equal(ultimo(t.chamadas).chave, 'PATCH /api/session/profile');
  assert.ok(!t.avisos.some(a => a.tipo === 'salvo'));
});

test('e-mail: quem já tem conta entra sem mudar o nome e sem novo e-mail de confirmação', async () => {
  const t = montar();
  t.fluxo.comEmail('entrar', '', 'ana@exemplo.com', 'segredo123');
  await flush(); await flush(); await flush();
  assert.deepEqual(t.user.perfil, []);
  assert.deepEqual(rotas(t.chamadas), ['PUT /api/session', 'POST /api/onboarding/group-and-game']);
  assert.equal(ultimo(t.avisos).contaNova, false);
});

test('e-mail: erros do Firebase viram avisos do formulário, sem chamar a API', async () => {
  const casos = {
    'auth/email-already-in-use': 'EMAIL_JA_EXISTE',
    'auth/invalid-credential': 'EMAIL_SENHA',
    'auth/wrong-password': 'EMAIL_SENHA',
    'auth/weak-password': 'SENHA_FRACA',
    'auth/too-many-requests': 'MUITAS_TENTATIVAS',
    'auth/network-request-failed': 'REDE',
  };
  for (const [firebase, codigo] of Object.entries(casos)) {
    const t = montar({ erroDeLogin: firebase });
    t.fluxo.comEmail('criar', 'Ana', 'ana@exemplo.com', 'segredo123', '11987654321');
    await flush();
    assert.deepEqual(ultimo(t.avisos), { tipo: 'erro', codigo, login: true }, firebase);
    assert.deepEqual(t.chamadas, []);
  }
});

test('conta criada numa tentativa que falhou continua "nova" quando a repetição grava', async () => {
  let vezes = 0;
  const t = montar({ respostas: { 'POST /api/onboarding/group-and-game': () => (++vezes === 1 ? resposta(500) : resposta(201, RESULTADO)) } });
  t.fluxo.comEmail('criar', 'Ana Souza', 'ana@exemplo.com', 'segredo123', '11987654321');
  await flush(); await flush(); await flush(); await flush();
  assert.equal(ultimo(t.avisos).codigo, 'FALHA');
  t.fluxo.comContaAtual();
  await flush(); await flush(); await flush();
  assert.equal(ultimo(t.avisos).tipo, 'salvo');
  assert.equal(ultimo(t.avisos).contaNova, true);
});

test('conta já conectada (voltou da assinatura) grava com um toque', async () => {
  const t = montar({ conectado: true });
  t.fluxo.comContaAtual();
  await flush(); await flush(); await flush();
  assert.deepEqual(rotas(t.chamadas), ['PUT /api/session', 'POST /api/onboarding/group-and-game']);
  assert.equal(ultimo(t.avisos).tipo, 'salvo');
});

test('resposta de uma conta que já saiu não leva ninguém adiante', async () => {
  let liberar;
  const t = montar({ respostas: { 'POST /api/onboarding/group-and-game': () => new Promise((r) => { liberar = () => r(resposta(201, RESULTADO)); }) } });
  t.fluxo.comGoogle();
  await flush(); await flush();
  await t.fluxo.sair();
  liberar();
  await flush(); await flush();
  assert.notEqual(ultimo(t.avisos).tipo, 'salvo');
});

test('navegador interno (Instagram, Facebook, TikTok e WebView do Android) é reconhecido; Safari e Chrome não', () => {
  assert.equal(C.navegadorInterno('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 Instagram 300.0.0.0'), true);
  assert.equal(C.navegadorInterno('Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36 [FB_IAB/FB4A;FBAV/440.0.0.0;]'), true);
  assert.equal(C.navegadorInterno('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) [FBAN/FBIOS;FBAV/440.0]'), true);
  assert.equal(C.navegadorInterno('Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 musical_ly_34.1.0 JsSdk/2.0 BytedanceWebview/d8a21c6'), true);
  assert.equal(C.navegadorInterno('Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A; wv) AppleWebKit/537.36 Chrome/122.0.0.0 Mobile Safari/537.36 TikTok 33.8.4'), true);
  assert.equal(C.navegadorInterno('Mozilla/5.0 (Linux; Android 14; SM-S918B Build/UP1A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.6261.119 Mobile Safari/537.36'), true);
  assert.equal(C.navegadorInterno('Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) LinkedInApp'), true);
  assert.equal(C.navegadorInterno('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Version/17.0 Mobile/15E148 Safari/604.1'), false);
  assert.equal(C.navegadorInterno('Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36'), false);
});

// ---------- Entrar de novo (a sessão caiu na Lista no grupo ou no Pronto): só o login, sem gravar nada ----------
function montarEntrada(opcoes = {}) {
  const avisos = [];
  const medidas = [];
  const sessao = new Map();
  const user = { uid: 'u-2', email: 'ana@exemplo.test' };
  const auth = {
    popups: 0, redirects: 0, saidas: 0, emails: [],
    signInWithPopup() {
      this.popups += 1;
      if (opcoes.popup) return opcoes.popup();
      return Promise.resolve({ user, additionalUserInfo: { isNewUser: false } });
    },
    signInWithRedirect() { this.redirects += 1; return new Promise(() => {}); },
    getRedirectResult() { return Promise.resolve(opcoes.semRetornoDoGoogle ? { user: null } : { user, additionalUserInfo: { isNewUser: false } }); },
    signInWithEmailAndPassword(email, senha) {
      this.emails.push([email, senha]);
      if (opcoes.erroDeLogin) return Promise.reject({ code: opcoes.erroDeLogin });
      return Promise.resolve({ user });
    },
    createUserWithEmailAndPassword() { throw new Error('entrar de novo não cria conta'); },
    signOut() { this.saidas += 1; return Promise.resolve(); },
  };
  const entrada = C.criarEntrada({
    auth,
    provedorGoogle: () => ({ providerId: 'google.com' }),
    provedorApple: () => ({ providerId: 'apple.com' }),
    sessao: { getItem: (k) => (sessao.has(k) ? sessao.get(k) : null), setItem: (k, v) => sessao.set(k, v), removeItem: (k) => sessao.delete(k) },
    aviso: (evento) => avisos.push(evento),
    track: (nome, params) => medidas.push({ nome, params }),
  });
  return { entrada, auth, user, avisos, medidas, sessao };
}

test('entrar de novo com o Google: a janela no mesmo toque e "entrou" com a conta, sem gravar nada', async () => {
  const t = montarEntrada();
  t.entrada.comGoogle();
  assert.equal(t.auth.popups, 1, 'a janela abre no mesmo toque');
  assert.equal(t.entrada.ocupado(), true);
  await flush();
  assert.deepEqual(t.avisos.map((a) => a.tipo), ['entrando', 'entrou']);
  assert.equal(ultimo(t.avisos).user, t.user);
  assert.equal(ultimo(t.avisos).metodo, 'google');
  assert.deepEqual(t.medidas, [{ nome: 'login', params: { method: 'google' } }]);
  assert.equal(t.entrada.ocupado(), false);
});

test('entrar de novo: janela bloqueada vai pelo redirecionamento com a marca da Lista, não a do /criar/', async () => {
  const t = montarEntrada({ popup: () => Promise.reject({ code: 'auth/popup-blocked' }) });
  t.entrada.comGoogle();
  await flush();
  assert.equal(t.auth.redirects, 1);
  assert.equal(t.sessao.get(C.MARCA_ENTRADA), 'google');
  assert.equal(t.sessao.has(C.MARCA_REDIRECT), false, 'a volta não pode gravar um rascunho no /criar/');
  assert.notEqual(C.MARCA_ENTRADA, C.MARCA_REDIRECT);
  const volta = montarEntrada();
  assert.equal(await volta.entrada.retomarLogin(), false, 'sem a marca, nada a retomar');
  volta.sessao.set(C.MARCA_ENTRADA, '1');
  assert.equal(await volta.entrada.retomarLogin(), true);
  assert.equal(volta.sessao.has(C.MARCA_ENTRADA), false);
  assert.deepEqual(volta.avisos.map((a) => a.tipo), ['entrando', 'entrou']);
  const cancelou = montarEntrada({ semRetornoDoGoogle: true });
  cancelou.sessao.set(C.MARCA_ENTRADA, '1');
  await cancelou.entrada.retomarLogin();
  assert.deepEqual(cancelou.avisos.map((a) => a.tipo), ['entrando', 'livre']);
});

test('entrar de novo: fechar a janela volta à tela; outro erro do Google vira o aviso GOOGLE', async () => {
  const fechou = montarEntrada({ popup: () => Promise.reject({ code: 'auth/popup-closed-by-user' }) });
  fechou.entrada.comGoogle();
  await flush();
  assert.deepEqual(ultimo(fechou.avisos), { tipo: 'livre' });
  const falhou = montarEntrada({ popup: () => Promise.reject({ code: 'auth/internal-error' }) });
  falhou.entrada.comGoogle();
  await flush();
  assert.deepEqual(ultimo(falhou.avisos), { tipo: 'erro', codigo: 'GOOGLE' });
});

test('entrar de novo com e-mail e senha: entra com a conta que existe; senha errada vira aviso do formulário', async () => {
  const t = montarEntrada();
  t.entrada.comEmail('ana@exemplo.test', 'segredo-123');
  await flush();
  assert.deepEqual(t.auth.emails, [['ana@exemplo.test', 'segredo-123']]);
  assert.equal(ultimo(t.avisos).tipo, 'entrou');
  assert.equal(ultimo(t.avisos).metodo, 'email');
  const errada = montarEntrada({ erroDeLogin: 'auth/invalid-credential' });
  errada.entrada.comEmail('ana@exemplo.test', 'errada');
  await flush();
  assert.deepEqual(ultimo(errada.avisos), { tipo: 'erro', codigo: 'EMAIL_SENHA', login: true });
  const muitas = montarEntrada({ erroDeLogin: 'auth/too-many-requests' });
  muitas.entrada.comEmail('ana@exemplo.test', 'x');
  await flush();
  assert.equal(ultimo(muitas.avisos).codigo, 'MUITAS_TENTATIVAS');
  await t.entrada.sair();
  assert.equal(t.auth.saidas, 1);
});

// ---------- Apple (o mesmo projeto Firebase do app; na web, o fluxo do Firebase com o Services ID) ----------
test('Apple no /criar/: a janela no mesmo toque, e grava grupo e jogo como o Google, medindo o método apple', async () => {
  const t = montar({ novo: true });
  t.fluxo.comApple();
  assert.deepEqual(t.auth.provedores, ['apple.com'], 'a janela da Apple abre no mesmo toque');
  await flush(); await flush();
  assert.deepEqual(rotas(t.chamadas), ['PUT /api/session', 'POST /api/onboarding/group-and-game']);
  assert.equal(ultimo(t.avisos).tipo, 'salvo');
  assert.equal(ultimo(t.avisos).contaNova, true);
  assert.deepEqual(t.medidas.map((m) => [m.nome, m.params.method]), [['signup_start', 'apple'], ['sign_up', 'apple'], ['group_created', 'apple']]);
});

test('Apple com a janela bloqueada: redirecionamento marcado "apple", e a volta grava e mede apple', async () => {
  const t = montar({ popup: () => Promise.reject({ code: 'auth/popup-blocked' }) });
  t.fluxo.comApple();
  await flush();
  assert.equal(t.auth.redirects, 1);
  assert.equal(t.sessao.get(C.MARCA_REDIRECT), 'apple');
  const volta = montar();
  volta.sessao.set(C.MARCA_REDIRECT, 'apple');
  assert.equal(await volta.fluxo.retomarLogin(), true);
  await flush(); await flush();
  assert.equal(ultimo(volta.avisos).tipo, 'salvo');
  assert.ok(volta.medidas.some((m) => m.nome === 'sign_up' && m.params.method === 'apple'));
  // A volta com erro diz qual provedor falhou.
  const falhou = montar();
  falhou.auth.getRedirectResult = () => Promise.reject({ code: 'auth/internal-error' });
  falhou.sessao.set(C.MARCA_REDIRECT, 'apple');
  await falhou.fluxo.retomarLogin();
  assert.deepEqual(ultimo(falhou.avisos), { tipo: 'erro', codigo: 'APPLE' });
});

test('e-mail que já tem conta por outro caminho (Apple, Google ou senha): aviso OUTRA_FORMA, sem gravar', async () => {
  for (const entrar of ['comApple', 'comGoogle']) {
    const t = montar({ popup: () => Promise.reject({ code: 'auth/account-exists-with-different-credential', customData: { email: 'ana@exemplo.test' } }) });
    t.fluxo[entrar]();
    await flush();
    assert.deepEqual(ultimo(t.avisos), { tipo: 'erro', codigo: 'OUTRA_FORMA' }, entrar);
    assert.deepEqual(t.chamadas, []);
  }
  const outra = montar({ popup: () => Promise.reject({ code: 'auth/internal-error' }) });
  outra.fluxo.comApple();
  await flush();
  assert.deepEqual(ultimo(outra.avisos), { tipo: 'erro', codigo: 'APPLE' });
});

test('entrar de novo com a Apple (a Lista sem sessão): "entrou" com o método apple', async () => {
  const t = montarEntrada();
  t.entrada.comApple();
  assert.equal(t.auth.popups, 1);
  await flush();
  assert.deepEqual(t.avisos.map((a) => [a.tipo, a.metodo]), [['entrando', 'apple'], ['entrou', 'apple']]);
  const volta = montarEntrada();
  volta.sessao.set(C.MARCA_ENTRADA, 'apple');
  await volta.entrada.retomarLogin();
  assert.equal(ultimo(volta.avisos).metodo, 'apple');
});

test('o provedor da Apple: apple.com, com e-mail e nome, e a tela da Apple em português', () => {
  const criados = [];
  function OAuthProvider(id) { this.id = id; this.escopos = []; this.addScope = (e) => this.escopos.push(e); this.setCustomParameters = (p) => { this.params = p; }; criados.push(this); }
  const provedor = C.criarProvedorApple({ auth: { OAuthProvider } });
  assert.equal(provedor.id, 'apple.com');
  assert.deepEqual(provedor.escopos, ['email', 'name']);
  assert.deepEqual(provedor.params, { locale: 'pt_BR' });
});

test('e-mail oculto da Apple: a tela mostra o nome, não o endereço do relay', () => {
  assert.equal(C.emailOcultoDaApple('x7k2p9@privaterelay.appleid.com'), true);
  assert.equal(C.emailOcultoDaApple('ana@icloud.com'), false);
  assert.equal(C.contaVisivel({ email: 'x7k2p9@privaterelay.appleid.com', displayName: 'Ana Souza' }), 'Ana Souza');
  assert.equal(C.contaVisivel({ email: 'x7k2p9@privaterelay.appleid.com', displayName: null }), 'sua conta da Apple');
  assert.equal(C.contaVisivel({ email: 'ana@exemplo.test', displayName: 'Ana' }), 'ana@exemplo.test');
  assert.equal(C.contaVisivel({ email: null, displayName: 'Ana' }), 'Ana');
  assert.equal(C.contaVisivel(null), 'esta conta');
});

test('iPhone e iPad (o iPadOS se diz Mac, com toque) põem a Apple primeiro; Mac, Android e computador não', () => {
  assert.equal(C.aparelhoApple({ userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)' }), true);
  assert.equal(C.aparelhoApple({ userAgent: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)', maxTouchPoints: 5 }), true);
  assert.equal(C.aparelhoApple({ userAgent: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)', maxTouchPoints: 0 }), false);
  assert.equal(C.aparelhoApple({ userAgent: 'Mozilla/5.0 (Linux; Android 15)' }), false);
  assert.equal(C.aparelhoApple(null), false);
});
