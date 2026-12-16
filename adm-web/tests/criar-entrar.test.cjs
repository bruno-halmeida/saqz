// Onboarding da web: quem volta à Lista no grupo (ou ao Pronto) sem sessão — saiu para copiar o link no WhatsApp, outro
// navegador, sessão vencida — entra de novo ali mesmo e cai no passo do grupo. A página de verdade (rascunho, medição,
// conta, lógica e lista.js) num vm com DOM de mentira e um Firebase falso que entra e sai.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const GRUPO = '0b5f8a52-6c1e-4f3a-9d7b-2e4c6a8f0d11';
const JOGO = '7c3e1d90-2b4a-4e6f-8a1c-5d9e7f3b2a60';
const LINK = 'https://chat.whatsapp.com/QAPEDIDO0001';
const SCRIPTS = ['criar/rascunho.js', 'criar/medicao.js', 'criar/conta.js', 'criar/lista/logica.js', 'criar/lista/lista.js'];
const esperar = async () => { for (let i = 0; i < 30; i++) await new Promise((r) => setImmediate(r)); };

function memoria(inicial = {}) {
  const dados = new Map(Object.entries(inicial));
  return { dados, getItem: (k) => (dados.has(k) ? dados.get(k) : null), setItem: (k, v) => dados.set(k, String(v)), removeItem: (k) => dados.delete(k) };
}
function elemento() {
  return {
    hidden: false, value: '', textContent: '', disabled: false, className: '', style: {}, filhos: [], ouvintes: {},
    classList: { lista: new Set(), add(c) { this.lista.add(c); }, remove(c) { this.lista.delete(c); }, toggle() {}, contains(c) { return this.lista.has(c); } },
    addEventListener(nome, f) { (this.ouvintes[nome] = this.ouvintes[nome] || []).push(f); },
    setAttribute(k, v) { this['@' + k] = String(v); },
    getAttribute(k) { return '@' + k in this ? this['@' + k] : null; },
    removeAttribute(k) { delete this['@' + k]; },
    append(texto) { this.textContent += texto; },
    appendChild(c) { this.filhos.push(c); return c; },
    removeChild(c) { this.filhos.splice(this.filhos.indexOf(c), 1); },
    get firstChild() { return this.filhos[0] || null; },
    focus() {}, scrollIntoView() {},
  };
}

/** Contas do Firebase falso: e-mail → { senha, uid }. O backend falso decide o grupo pelo uid do token. */
function firebaseFalso(contas, logado, janela) {
  const ouvintes = [];
  const usuario = (uid, email) => ({ uid, email, displayName: 'Ana Souza', getIdToken: async () => 'token-' + uid });
  const auth = {
    currentUser: logado ? usuario(logado, 'ana@exemplo.test') : null,
    saidas: 0,
    onAuthStateChanged(cb) { ouvintes.push(cb); setImmediate(() => cb(auth.currentUser)); },
    trocar(user) { auth.currentUser = user; ouvintes.forEach((cb) => setImmediate(() => cb(user))); },
    signInWithEmailAndPassword(email, senha) {
      const conta = contas[email];
      if (!conta || conta.senha !== senha) return Promise.reject({ code: 'auth/invalid-credential' });
      const user = usuario(conta.uid, email);
      auth.trocar(user);
      return Promise.resolve({ user, additionalUserInfo: { isNewUser: false } });
    },
    janelas: [],
    signInWithPopup(provedor) {
      auth.janelas.push(provedor.providerId);
      return janela ? janela(provedor) : Promise.reject({ code: 'auth/popup-closed-by-user' });
    },
    signOut() { auth.saidas += 1; auth.trocar(null); return Promise.resolve(); },
  };
  const firebase = { apps: [1], auth: () => auth };
  firebase.auth.GoogleAuthProvider = function () { this.providerId = 'google.com'; this.setCustomParameters = () => {}; };
  firebase.auth.OAuthProvider = function (id) { this.providerId = id; this.addScope = () => {}; this.setCustomParameters = () => {}; };
  return { firebase, auth };
}

/** O backend: o dono (uid "dono") lê o grupo e o vínculo; outra conta recebe 404; o atleta lê com o papel ATHLETE. */
function backend({ vinculo = null, papel = { dono: 'OWNER', atleta: 'ATHLETE' }, vencida = false } = {}) {
  const pedidos = [];
  const api = async (metodo, caminho, token) => {
    pedidos.push([metodo, caminho, token]);
    const uid = String(token || '').replace('Bearer token-', '');
    if (vencida) return [401, { code: 'UNAUTHORIZED' }];
    if (!papel[uid]) return [404, { code: 'GROUP_NOT_FOUND' }];
    if (metodo === 'GET' && caminho === `/api/groups/${GRUPO}`) return [200, { id: GRUPO, name: 'Vôlei de quinta', role: papel[uid], profile: { modality: 'COURT_VOLLEYBALL' } }];
    if (metodo === 'GET' && caminho === `/api/groups/${GRUPO}/games/${JOGO}`) {
      return [200, { id: JOGO, status: 'PUBLISHED', startsAt: new Date(Date.now() + 7 * 86400000).toISOString(), localDate: '2026-12-10', localTime: '20:00:00', capacity: 12, venue: { name: 'Arena' } }];
    }
    if (metodo === 'GET' && caminho.endsWith('/whatsapp-binding')) return vinculo ? [200, vinculo] : [200, { bound: false }];
    if (metodo === 'PUT' && caminho === '/api/session') return [200, { user: { id: uid, displayName: 'Ana Souza' } }];
    if (metodo === 'GET' && caminho.endsWith('/attendance/roster')) return [200, { confirmed: [], waitlisted: [], declined: [] }];
    return [500];
  };
  return { api, pedidos };
}

function abrir({ gestao = false, track = () => {}, guia = '', clipboard, local = memoria(), sessao = memoria(), hash = '', srv = backend(), contas = { 'ana@exemplo.test': { senha: 'certa-123', uid: 'dono' } }, logado = null, userAgent, janela }) {
  const els = new Map();
  const $ = (id) => { if (!els.has(id)) els.set(id, elemento()); return els.get(id); };
  const location = { pathname: '/criar/lista/', search: gestao ? '?gestao' : `?grupo=${GRUPO}&jogo=${JOGO}&guia=${guia}`, hash, href: '' };
  const fb = firebaseFalso(contas, logado, janela);
  const ctx = vm.createContext({
    URLSearchParams, JSON, Promise, Date, Math, Array, Object, String, Number, Boolean, RegExp, Error, Uint8Array, setTimeout, setImmediate,
    crypto: { randomUUID: () => '5d2f4c1a-9b8e-4c7d-a6f5-3e2d1c0b9a87' },
    navigator: { clipboard, userAgent: userAgent || 'Mozilla/5.0 (Linux; Android 14)' },
    history: { replaceState(_a, _b, url) { const i = url.indexOf('#'); location.hash = i >= 0 ? url.slice(i) : ''; } },
    document: {
      readyState: 'complete', title: '', visibilityState: 'visible',
      getElementById: $, querySelector: () => null, querySelectorAll: () => [],
      createElement: () => elemento(), createTextNode: (t) => ({ t }), addEventListener() {},
    },
    localStorage: local, sessionStorage: sessao, location,
    SAQZ_FIREBASE_CONFIG: { apiKey: 'k', apiBaseUrl: 'https://api.saqz.test' },
    firebase: fb.firebase,
    saqzTrack: track,
    addEventListener() {},
    scrollTo() {}, setInterval: () => 1, clearInterval() {}, matchMedia: () => ({ matches: false }), open: () => null,
    fetch: async (url, opcoes = {}) => {
      const [status, corpo] = await srv.api(opcoes.method || 'GET', url.replace('https://api.saqz.test', ''), opcoes.headers && opcoes.headers.Authorization);
      return { status, ok: status >= 200 && status < 300, text: async () => (corpo === undefined ? '' : JSON.stringify(corpo)) };
    },
  });
  ctx.window = ctx;
  for (const arquivo of SCRIPTS) vm.runInContext(fs.readFileSync(path.join(__dirname, '..', arquivo), 'utf8'), ctx, { filename: arquivo });
  const visivel = (id) => !$(id).hidden;
  return {
    $, local, srv, auth: fb.auth, location, visivel,
    telaAberta: () => ['carregando', 'entrar', 'grupos', 'lista', 'eu-mando', 'pronto'].filter((t) => visivel('tela-' + t)),
    entrarComEmail: async (email, senha) => {
      $('entrar-email').value = email;
      $('entrar-senha').value = senha;
      for (const f of $('entrar-form-email').ouvintes.submit || []) f({ preventDefault() {} });
      await esperar();
    },
    tocar: async (id) => { for (const f of $(id).ouvintes.click || []) f({ preventDefault() {} }); await esperar(); },
  };
}
const guardado = (extra = {}) => memoria({ 'saqz-criar-grupo': JSON.stringify(Object.assign({ v: 1, groupId: GRUPO, gameId: JOGO, nome: 'Vôlei de quinta' }, extra)) });

test('sem sessão: a tela de entrar (não "Criar um grupo" sozinho), com o grupo salvo pelo nome e nada pedido à API', async () => {
  const p = abrir({ local: guardado() });
  await esperar();
  assert.deepEqual(p.telaAberta(), ['entrar']);
  assert.equal(p.$('tela-entrar').getAttribute('data-estado'), 'entrar');
  assert.equal(p.$('entrar-sub').textContent, 'O grupo Vôlei de quinta está salvo. Entre com a mesma conta e siga de onde parou.');
  assert.equal(p.visivel('entrar-acoes'), true);
  assert.equal(p.$('entrar-form-email').hidden, true, 'o e-mail abre no toque; o Google é o principal');
  assert.deepEqual(p.srv.pedidos, []);
});

test('entrou com a conta do grupo: volta ao passo pendente (campo, espera da aprovação ou Pronto)', async () => {
  for (const [vinculo, tela, estado] of [
    [null, 'lista', 'campo'],
    [{ status: 'PENDING_APPROVAL', groupName: 'Vôlei QA', inviteLink: LINK }, 'lista', 'pendente'],
    [{ status: 'ACTIVE', groupName: 'Vôlei QA', bound: true }, 'pronto', null],
  ]) {
    const p = abrir({ local: guardado(), srv: backend({ vinculo }) });
    await esperar();
    await p.entrarComEmail('ana@exemplo.test', 'certa-123');
    assert.deepEqual(p.telaAberta(), [tela], JSON.stringify(vinculo));
    if (estado) assert.equal(p.$('tela-lista').getAttribute('data-estado'), estado);
    if (estado === 'pendente') assert.equal(p.$('link-grupo').value, LINK);
  }
});

test('voltar ao Eu mando sem sessão: depois de entrar, o mesmo passo da âncora', async () => {
  const srv = backend();
  const p = abrir({ local: guardado(), hash: '#eu-mando', srv });
  await esperar();
  assert.deepEqual(p.telaAberta(), ['entrar']);
  await p.entrarComEmail('ana@exemplo.test', 'certa-123');
  assert.deepEqual(p.telaAberta(), ['eu-mando']);
});

test('senha errada: o aviso no formulário e a tela continua; e-mail inválido nem chama o login', async () => {
  const p = abrir({ local: guardado() });
  await esperar();
  await p.entrarComEmail('ana@exemplo.test', 'errada');
  assert.deepEqual(p.telaAberta(), ['entrar']);
  assert.equal(p.$('erro-entrar-form').hidden, false);
  assert.equal(p.$('erro-entrar-form').textContent, 'E-mail ou senha não conferem.');
  assert.equal(p.$('entrar-form-email').hidden, false, 'o formulário fica aberto com o erro');
  await p.entrarComEmail('ana-sem-arroba', 'certa-123');
  assert.equal(p.$('erro-entrar-email').textContent, 'Confira o e-mail.');
  assert.deepEqual(p.srv.pedidos, []);
});

test('conta que não é dona do grupo guardado: avisa, oferece outra conta e criar um grupo, e não esquece o grupo', async () => {
  const contas = { 'outra@exemplo.test': { senha: 'certa-123', uid: 'outra' }, 'ana@exemplo.test': { senha: 'certa-123', uid: 'dono' } };
  const local = guardado();
  const p = abrir({ local, contas });
  await esperar();
  await p.entrarComEmail('outra@exemplo.test', 'certa-123');
  assert.deepEqual(p.telaAberta(), ['entrar']);
  assert.equal(p.$('tela-entrar').getAttribute('data-estado'), 'outra-conta');
  assert.equal(p.$('outra-conta-como').textContent, 'Você entrou como outra@exemplo.test.');
  assert.ok(local.getItem('saqz-criar-grupo'), 'o grupo guardado fica para a conta certa');
  // "Entrar com outra conta": sai e volta ao login; com a conta certa, o grupo abre.
  await p.tocar('outra-conta-sair');
  assert.equal(p.auth.saidas, 1);
  assert.equal(p.$('tela-entrar').getAttribute('data-estado'), 'entrar');
  await p.entrarComEmail('ana@exemplo.test', 'certa-123');
  assert.deepEqual(p.telaAberta(), ['lista']);
});

test('atleta do grupo não segue como dono: o mesmo aviso de conta que não é a do grupo', async () => {
  const contas = { 'bia@exemplo.test': { senha: 'certa-123', uid: 'atleta' } };
  const p = abrir({ local: guardado(), contas });
  await esperar();
  await p.entrarComEmail('bia@exemplo.test', 'certa-123');
  assert.equal(p.$('tela-entrar').getAttribute('data-estado'), 'outra-conta');
});

test('sessão vencida na API (401): sai da conta e mostra a tela de entrar, em vez de pedir para recarregar', async () => {
  const p = abrir({ local: guardado(), srv: backend({ vencida: true }), logado: 'dono' });
  await esperar();
  assert.equal(p.auth.saidas, 1);
  assert.deepEqual(p.telaAberta(), ['entrar']);
});

test('em navegadores internos (Instagram, Facebook, TikTok e WebView) o e-mail vira o principal, com o formulário aberto e o aviso do Google', async () => {
  for (const ua of [
    'Mozilla/5.0 (iPhone) Instagram 300.0',
    'Mozilla/5.0 (iPhone) musical_ly_34.1.0 BytedanceWebview/d8a21c6',
    'Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 Chrome/122.0 Mobile Safari/537.36',
  ]) {
    const p = abrir({ local: guardado(), userAgent: ua });
    await esperar();
    assert.deepEqual(p.telaAberta(), ['entrar'], ua);
    assert.equal(p.$('entrar-form-email').hidden, false, ua);
    assert.equal(p.$('entrar-abrir-email').className, 'btn primeiro', ua);
    assert.equal(p.$('entrar-google').className, 'btn btn-contorno segundo', ua);
    assert.equal(p.$('entrar-google-nota').textContent, 'Neste navegador o Google não deixa entrar. Use o e-mail.', ua);
  }
});

test('botão Mostrar/Ocultar senha na tela de entrar alterna o tipo do campo e os atributos de acessibilidade', async () => {
  const p = abrir({ local: guardado() });
  await esperar();
  await p.tocar('ver-entrar-senha');
  assert.equal(p.$('entrar-senha').type, 'text');
  assert.equal(p.$('ver-entrar-senha').getAttribute('aria-pressed'), 'true');
  assert.equal(p.$('ver-entrar-senha').getAttribute('aria-label'), 'Ocultar senha');
  assert.equal(p.$('ver-entrar-senha').textContent, 'Ocultar');
  await p.tocar('ver-entrar-senha');
  assert.equal(p.$('entrar-senha').type, 'password');
  assert.equal(p.$('ver-entrar-senha').getAttribute('aria-pressed'), 'false');
  assert.equal(p.$('ver-entrar-senha').getAttribute('aria-label'), 'Mostrar senha');
  assert.equal(p.$('ver-entrar-senha').textContent, 'Mostrar');
});

test('a página da Lista: a tela de entrar no HTML, o conta.js antes da lista e o logo que leva à landing', () => {
  const ler = (arquivo) => fs.readFileSync(path.join(__dirname, '..', arquivo), 'utf8');
  const lista = ler('criar/lista/index.html');
  const criar = ler('criar/index.html');
  assert.match(lista, /<section class="tela painel uma" id="tela-entrar" data-estado="entrar"/);
  for (const texto of ['Entre para continuar', 'Entrar com o Google', 'Entrar com e-mail', 'Esta conta não é a do grupo', 'Entrar com outra conta']) {
    assert.ok(lista.includes(texto), texto);
  }
  assert.match(lista, /id="entrar-senha" type="password" autocomplete="current-password"/);
  assert.match(lista, /<a class="btn btn-contorno" href="\.\.\/#jogo">Criar um grupo<\/a>/);
  assert.match(lista, /<script src="\.\.\/conta\.js\?v=5" defer><\/script>[\s\S]*<script src="lista\.js\?v=16" defer><\/script>/);
  // O logo leva à raiz do site: no saqz.app é a landing, que não carrega o login do Firebase (a sessão fica).
  for (const pagina of [lista, criar]) assert.match(pagina, /<a href="\/" aria-label="Saqz, página inicial">/);
  const landing = ler('../landing-page/index.html');
  assert.doesNotMatch(landing, /firebase-auth|signOut/);
});

test('Apple no "Entre para continuar": a janela da Apple e, com a conta do grupo, volta ao passo', async () => {
  let p;
  p = abrir({ local: guardado(), janela: (provedor) => {
    const user = { uid: 'dono', email: 'x7k2p9@privaterelay.appleid.com', displayName: 'Ana Souza', getIdToken: async () => 'token-dono' };
    p.auth.trocar(user);
    return Promise.resolve({ user, additionalUserInfo: { isNewUser: false } });
  } });
  await esperar();
  await p.tocar('entrar-apple');
  assert.deepEqual(p.auth.janelas, ['apple.com']);
  assert.deepEqual(p.telaAberta(), ['lista']);
});

test('Apple com e-mail que já tem conta por outro caminho: o aviso diz para entrar como da primeira vez', async () => {
  const p = abrir({ local: guardado(), janela: () => Promise.reject({ code: 'auth/account-exists-with-different-credential' }) });
  await esperar();
  await p.tocar('entrar-apple');
  assert.deepEqual(p.telaAberta(), ['entrar']);
  assert.equal(p.$('entrar-erro').hidden, false);
  assert.equal(p.$('entrar-erro-texto').textContent,
    'Este e-mail já tem conta no Saqz por outro caminho. Entre como entrou da primeira vez: com o Google, com a Apple ou com o e-mail e a senha.');
});

test('conta da Apple com e-mail oculto que não é a do grupo: aparece o nome, não o endereço do relay', async () => {
  const contas = { 'x7k2p9@privaterelay.appleid.com': { senha: 'certa-123', uid: 'outra' } };
  const p = abrir({ local: guardado(), contas });
  await esperar();
  await p.entrarComEmail('x7k2p9@privaterelay.appleid.com', 'certa-123');
  assert.equal(p.$('tela-entrar').getAttribute('data-estado'), 'outra-conta');
  assert.equal(p.$('outra-conta-como').textContent, 'Você entrou como Ana Souza.');
});

test('no iPhone a Apple vem primeiro e o Google fica em contorno; no Instagram o e-mail continua o principal', async () => {
  const iphone = abrir({ local: guardado(), userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 Safari/604.1' });
  await esperar();
  assert.ok(iphone.$('entrar-acoes').classList.contains('apple-primeiro'));
  assert.equal(iphone.$('entrar-google').className, 'btn btn-contorno primeiro');
  const insta = abrir({ local: guardado(), userAgent: 'Mozilla/5.0 (iPhone) Instagram 300.0' });
  await esperar();
  assert.ok(!insta.$('entrar-acoes').classList.contains('apple-primeiro'));
  assert.equal(insta.$('entrar-abrir-email').className, 'btn primeiro');
  const android = abrir({ local: guardado() });
  await esperar();
  assert.ok(!android.$('entrar-acoes').classList.contains('apple-primeiro'));
});

for (const guia of ['', 'visual']) {
  test('guia ' + (guia || 'padrão') + ' só lê no toque, preserva a confirmação e permite colagem manual', async () => {
    let leituras = 0;
    const clipboard = { async readText() {
      leituras++;
      if (leituras === 1) throw new Error('negado');
      return leituras === 2 ? 'texto particular' : 'Convite do grupo ' + LINK;
    } };
    const p = abrir({ logado: 'dono', guia, clipboard });
    await esperar();
    assert.equal(p.$('tela-lista').classList.contains('guia-visual'), guia === 'visual');
    assert.equal(leituras, 0);
    await p.tocar('colar');
    assert.ok(p.visivel('colar-apoio'));
    await p.tocar('colar');
    assert.equal(p.$('link-grupo').value, '');
    assert.ok(p.visivel('erro-link'));
    await p.tocar('colar');
    assert.equal(p.$('link-grupo').value, LINK);
    const enviou = () => p.srv.pedidos.some(([m, url]) => m === 'PUT' && url.endsWith('/whatsapp-binding'));
    assert.equal(enviou(), false);
    assert.deepEqual(p.telaAberta(), ['lista']);
    await p.tocar('colocar');
    assert.equal(enviou(), true);
  });
}

test('Gerenciar pelo navegador abre o mesmo grupo no aplicativo web', async () => {
  const p = abrir({ logado: 'dono', srv: backend({ vinculo: { status: 'ACTIVE', bound: true } }) });
  await esperar();
  assert.deepEqual(p.telaAberta(), ['pronto']);
  assert.equal(p.$('gerenciar-grupo').href, '/gestao/?grupo=' + GRUPO);
});

test('a escolha no Pronto mede o destino sem enviar identificadores', async () => {
  const eventos = [];
  const p = abrir({ logado: 'dono', srv: backend({ vinculo: { status: 'ACTIVE', bound: true } }),
    track: (nome, params) => { if (nome === 'group_access_click') eventos.push({ ...params }); } });
  await esperar();
  await p.tocar('gerenciar-grupo');
  await p.tocar('baixar-app');
  assert.deepEqual(eventos, [{ destination: 'web' }, { destination: 'app' }]);
});

// O lembrete de teste pode ser aberto em outro celular, sem o armazenamento do cadastro.
function meusGrupos(memberships, respostaJogos = [200, []]) {
  const pedidos = [];
  return { pedidos, api: async (metodo, caminho) => {
    pedidos.push([metodo, caminho]);
    if (metodo === 'PUT' && caminho === '/api/session') return [200, { memberships }];
    if (metodo === 'GET' && caminho === '/api/groups/' + GRUPO + '/games') return respostaJogos;
    return [500, {}];
  } };
}
const dono = { groupId: GRUPO, groupName: 'Vôlei da Ana', role: 'OWNER' };
const tocarGrupo = async (p) => { p.$('grupos-opcoes').filhos[0].ouvintes.click[0](); await esperar(); };

test('Abrir meus grupos sem dados neste aparelho pede login e abre o próximo jogo publicado do grupo escolhido', async () => {
  const futuro = (dias) => new Date(Date.now() + dias * 86400000).toISOString();
  const srv = meusGrupos([dono, { ...dono, groupId: JOGO, role: 'ADMIN', groupName: 'Areia' },
    { ...dono, role: 'ATHLETE' }, { ...dono, groupId: 'fora' }, { groupId: GRUPO }], [200, [
    { id: GRUPO, status: 'PUBLISHED', startsAt: futuro(15) },
    { id: GRUPO, status: 'CANCELLED', startsAt: futuro(1) },
    { id: GRUPO, status: 'PUBLISHED', startsAt: futuro(-1) },
    { id: JOGO, status: 'PUBLISHED', startsAt: futuro(2) },
  ]]);
  const p = abrir({ gestao: true, srv });
  await esperar();
  assert.deepEqual(p.telaAberta(), ['entrar']);
  assert.match(p.$('entrar-sub').textContent, /organizar os jogos/);
  assert.deepEqual(srv.pedidos, []);
  await p.entrarComEmail('ana@exemplo.test', 'certa-123');
  assert.deepEqual(p.telaAberta(), ['grupos']);
  assert.deepEqual(p.$('grupos-opcoes').filhos.map(b => b.textContent), ['Vôlei da Ana', 'Areia']);
  assert.equal(p.visivel('grupos-criar'), false);
  assert.deepEqual(srv.pedidos, [['PUT','/api/session']]);
  await tocarGrupo(p);
  assert.equal(p.location.href, '?grupo=' + GRUPO + '&jogo=' + JOGO);
  assert.deepEqual(srv.pedidos[1], ['GET','/api/groups/' + GRUPO + '/games']);
});

test('Abrir meus grupos ignora o grupo local de outra conta e permite trocar de conta', async () => {
  const srv = meusGrupos([{ ...dono, role: 'ATHLETE' }]);
  const p = abrir({ gestao: true, local: guardado(), logado: 'atleta', srv });
  await esperar();
  assert.deepEqual(p.telaAberta(), ['grupos']);
  assert.equal(p.$('grupos-opcoes').filhos.length, 0);
  assert.equal(p.visivel('grupos-criar'), true);
  assert.deepEqual(srv.pedidos, [['PUT','/api/session']]);
  await p.tocar('grupos-sair');
  assert.deepEqual(p.telaAberta(), ['entrar']);
});

test('Abrir meus grupos com jogo encerrado, erro ou sessão vencida não redireciona para o jogo salvo', async () => {
  for (const [resposta, aviso] of [[[200, []], /Nenhum jogo aberto/], [[503], /tentar de novo/], [[401], null]]) {
    const p = abrir({ gestao: true, local: guardado(), logado: 'dono', srv: meusGrupos([dono], resposta) });
    await esperar();
    await tocarGrupo(p);
    if (aviso) assert.match(p.$('grupos-aviso').textContent, aviso);
    else assert.deepEqual(p.telaAberta(), ['entrar']);
    assert.equal(p.location.href, '');
  }
});

test('Abrir meus grupos pede login de novo quando a sessão expirou e distingue falha de carga de conta sem grupos', async () => {
  const p = abrir({ gestao: true, logado: 'dono', srv: backend({ vencida: true }) });
  await esperar();
  assert.deepEqual(p.telaAberta(), ['entrar']);
  const q = abrir({ gestao: true, logado: 'dono', srv: meusGrupos(null) });
  await esperar();
  assert.deepEqual(q.telaAberta(), ['carregando']);
  assert.match(q.$('carregando-erro-texto').textContent, /buscar seus grupos/);
});
