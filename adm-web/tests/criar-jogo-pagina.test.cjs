// Página do jogo (/criar/jogo/): a página de verdade (index.html, conta.js, logica.js, fluxos.js e jogo.js) num vm com DOM de
// mentira montado a partir do próprio HTML, um Firebase falso e uma API falsa. Mais as regras de segurança e de acessibilidade
// lidas direto do código: sem token ou código do link em console, medição ou endereço de terceiros; sem HTML injetado;
// sem caminho para o app.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const ler = (arquivo) => fs.readFileSync(path.join(__dirname, '..', arquivo), 'utf8');
const html = ler('criar/jogo/index.html');
const css = ler('criar/jogo/jogo.css');
const FONTES = { 'criar/jogo/logica.js': ler('criar/jogo/logica.js'), 'criar/jogo/fluxos.js': ler('criar/jogo/fluxos.js'), 'criar/jogo/jogo.js': ler('criar/jogo/jogo.js') };
const SCRIPTS = ['criar/conta.js', 'criar/jogo/logica.js', 'criar/jogo/fluxos.js', 'criar/jogo/jogo.js'];

const GRUPO = '0b5f8a52-6c1e-4f3a-9d7b-2e4c6a8f0d11';
const JOGO = '7c3e1d90-2b4a-4e6f-8a1c-5d9e7f3b2a60';
const C2 = '22222222-2222-4222-8222-222222222222';
const C3 = '33333333-3333-4333-8333-333333333333';
const CODIGO_ID = '99999999-9999-4999-8999-999999999999';
const COD_CONVIDADO = 'AbCdEfGhIj-KlMnOpQrSt_UvWxYz0123456789AbCdE';
const COD_ACERTO = 'AbCdEfGh12345678';
const TOKEN = 'token-secreto-do-firebase';
const PAYLOAD = '00020126580014br.gov.bcb.pix0136quadra@example.invalid5204000053039865406' + '50.00' + '5802BR5909SAQZ TESTE6009SAO PAULO62070503***6304ABCD';
const IMAGEM = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';
const CARTAO_URL = 'https://sandbox.asaas.com/checkoutSession/show?id=teste';
const NBSP = ' ';
const esperar = async () => { for (let i = 0; i < 40; i++) await new Promise((r) => setImmediate(r)); };

// ---------- Regras lidas do código ----------
test('o HTML não deixa o código do link sair: sem referrer, sem indexação, sem medição e só os scripts esperados, na ordem', () => {
  assert.match(html, /<html lang="pt-BR">/);
  assert.match(html, /<meta name="referrer" content="no-referrer">/);
  assert.match(html, /<meta name="robots" content="noindex, nofollow">/);
  assert.match(html, /<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">/);
  const scripts = [...html.matchAll(/<script src="([^"]+)"/g)].map((m) => m[1].replace(/\?.*$/, ''));
  assert.deepEqual(scripts, [
    'https://www.gstatic.com/firebasejs/10.14.1/firebase-app-compat.js',
    'https://www.gstatic.com/firebasejs/10.14.1/firebase-auth-compat.js',
    '../../assets/firebase-config.js',
    '../conta.js',
    'logica.js',
    'fluxos.js',
    'jogo.js',
  ]);
  assert.doesNotMatch(html, /analytics|gtag|clarity|saqzTrack|googletagmanager|facebook|fbq/i);
  assert.doesNotMatch(html, /<script(?![^>]*\ssrc=)[^>]*>/, 'sem script embutido');
  assert.doesNotMatch(html, /\son[a-z]+="/i, 'sem manipulador embutido');
});

test('nenhum código da página escreve em console, medição, localStorage ou HTML; nada de eval; nada que leve ao app', () => {
  for (const [arquivo, fonte] of Object.entries(FONTES)) {
    assert.doesNotMatch(fonte, /\bconsole\s*\./, arquivo + ': console');
    assert.doesNotMatch(fonte, /saqzTrack|dataLayer|gtag\(|sendBeacon|navigator\.sendBeacon|XMLHttpRequest|new Image\(/, arquivo + ': medição');
    assert.doesNotMatch(fonte, /localStorage/, arquivo + ': localStorage');
    assert.doesNotMatch(fonte, /innerHTML|outerHTML|insertAdjacentHTML|document\.write|\beval\(|new Function|srcdoc/, arquivo + ': HTML injetado');
    assert.doesNotMatch(fonte, /apps\.apple\.com|play\.google\.com|itunes\.apple|saqz:\/\/|intent:\/\/|links\.saqz\.app|iosAppStoreUrl|androidPlayStoreUrl|market:\/\//i, arquivo + ': app');
    assert.ok((fonte.match(/location\.(href\s*=(?!=)|assign\(|replace\()/g) || []).length <= 1, arquivo + ': navegação por endereço só no fallback do WhatsApp');
  }
  assert.doesNotMatch(html, /apps\.apple\.com|play\.google\.com|saqz:\/\/|intent:\/\/|links\.saqz\.app|Baixar o app|Abrir o app|Abra o app/i);
  // O único endereço aberto por navegação é o do WhatsApp (toque da pessoa) e o do Asaas (https validado).
  const enderecos = new Set([...FONTES['criar/jogo/jogo.js'].matchAll(/https?:\/\/[^\s"')]+/g)].map((m) => m[0]));
  assert.deepEqual([...enderecos].filter((u) => !/^https:\/\/(www\.gstatic\.com|fonts\.)/.test(u)), []);
  assert.match(FONTES['criar/jogo/logica.js'], /https:\/\/wa\.me\/\?text=/);
});

test('só o link do cartão sai da página: https do Asaas, nova aba, sem opener e sem referrer', () => {
  const ancoras = [...html.matchAll(/<a\s[^>]*>/g)].map((m) => m[0]);
  const externas = ancoras.filter((a) => /target=/.test(a));
  assert.equal(externas.length, 1);
  assert.match(externas[0], /id="abrir-cartao"/);
  assert.match(externas[0], /target="_blank"/);
  assert.match(externas[0], /rel="noopener noreferrer"/);
  assert.match(externas[0], /referrerpolicy="no-referrer"/);
  for (const a of ancoras) assert.doesNotMatch(a, /href="https?:\/\/(?!(www\.)?saqz\.app)/, a);
  assert.match(FONTES['criar/jogo/jogo.js'], /urlDoCartaoValida\(codigo\.cartaoUrl\)/);
});

test('todo id lido pelo jogo.js existe no HTML, e todo input tem rótulo; mensagens de erro são lidas por leitor de tela', () => {
  const ids = new Set([...html.matchAll(/\sid="([^"]+)"/g)].map((m) => m[1]));
  const usados = [...FONTES['criar/jogo/jogo.js'].matchAll(/\$\("([^"]+)"\)/g)].map((m) => m[1]);
  assert.ok(usados.length > 80);
  for (const id of new Set(usados)) assert.ok(ids.has(id), 'id ausente no HTML: ' + id);
  assert.equal(ids.size, [...html.matchAll(/\sid="([^"]+)"/g)].length, 'ids repetidos');
  for (const campo of html.matchAll(/<(input|select|textarea)\s[^>]*id="([^"]+)"[^>]*>/g)) {
    if (/type="(radio|submit)"/.test(campo[0])) continue;
    assert.match(html, new RegExp('<label[^>]*for="' + campo[2] + '"'), 'sem rótulo: ' + campo[2]);
  }
  assert.match(html, /<h1 id="titulo" tabindex="-1">/);
  assert.match(html, /<main[^>]*id="principal"/);
  for (const erro of ['erro-nome', 'erro-posicao', 'erro-cpf', 'erro-entrar-form']) assert.match(html, new RegExp('id="' + erro + '"[^>]*role="alert"'));
  assert.match(html, /<fieldset class="campo" id="metodos-campo">\s*<legend>Como pagar<\/legend>/);
  assert.match(html, /id="convidado-form"[^>]*aria-labelledby="form-titulo"/);
  assert.match(html, /id="convite-ver"[^>]*aria-expanded="false" aria-controls="convite-caixa"/);
  assert.match(html, /inputmode="numeric"[^>]*autocomplete="off"/, 'CPF numérico, sem preenchimento automático');
});

test('o convidado tem uma só explicação do jogo e da espera; o rótulo "Nome do convidado" fica no campo', () => {
  assert.match(html, /<h2 id="form-titulo" tabindex="-1">Quem você quer chamar\?<\/h2>/);
  assert.match(html, /<label for="nome-convidado">Nome do convidado<\/label>/);
  assert.equal((html.match(/lista de espera/g) || []).length >= 1, true);
  assert.doesNotMatch(html, /Só este jogo\. Quem entra não precisa/);
  assert.match(html, /id="convidado-taxa"/);
  assert.match(html, /id="convidado-enviar"[^>]*><span id="convidado-enviar-texto">Adicionar à lista de espera<\/span>/);
});

test('o pagamento não repete o mês ou o valor na caixa; o CSS separa o botão do Pix com 12px ou mais', () => {
  assert.doesNotMatch(html, /resumo-assunto/);
  assert.match(html, /id="resumo-linhas"/);
  assert.match(html, /<p class="jg-total"><span>Total<\/span><strong id="resumo-total">/);
  assert.match(html, /id="resumo-destinatario"/);
  const gaps = [...css.matchAll(/\.jg-metodo > div:not\(\[hidden\]\)[^{]*\{[^}]*gap:\s*(\d+)px/g)].map((m) => Number(m[1]));
  assert.ok(gaps.length >= 1 && gaps.every((g) => g >= 12), 'espaço entre o texto e o botão do Pix: ' + gaps);
  assert.match(css, /prefers-reduced-motion: reduce/);
  assert.doesNotMatch(css, /\.titulo|#tela-|#form-jogo|\.painel|\.quadra/, 'nada que dependa dos seletores das outras páginas');
});

// ---------- A página de verdade num vm ----------
function parseAtributos(texto) {
  const attrs = {};
  for (const m of texto.matchAll(/([a-zA-Z:-]+)(?:="([^"]*)")?/g)) attrs[m[1]] = m[2] === undefined ? '' : m[2];
  return attrs;
}
function criarDom() {
  const porId = new Map();
  const radios = [];
  function elemento(tag, attrs = {}) {
    const el = {
      tag, id: attrs.id || '', hidden: 'hidden' in attrs, value: attrs.value || '', textContent: '', disabled: false, checked: false, className: attrs.class || '',
      attrs: { ...attrs }, filhos: [], ouvintes: {}, style: {}, aoFocar: 0,
      classList: {
        add(c) { const s = new Set(el.className.split(/\s+/).filter(Boolean)); s.add(c); el.className = [...s].join(' '); },
        remove(c) { el.className = el.className.split(/\s+/).filter((x) => x && x !== c).join(' '); },
        toggle(c, forca) { const tem = el.className.split(/\s+/).includes(c); const quer = forca === undefined ? !tem : Boolean(forca); if (quer) this.add(c); else this.remove(c); return quer; },
        contains(c) { return el.className.split(/\s+/).includes(c); },
      },
      addEventListener(nome, f) { (el.ouvintes[nome] = el.ouvintes[nome] || []).push(f); },
      disparar(nome, extra = {}) { const ev = { preventDefault() { ev.padrao = true; }, key: '', target: el, ...extra }; (el.ouvintes[nome] || []).forEach((f) => f(ev)); return ev; },
      setAttribute(k, v) { el.attrs[k] = String(v); if (k === 'class') el.className = String(v); },
      getAttribute(k) { return k in el.attrs ? el.attrs[k] : null; },
      removeAttribute(k) { delete el.attrs[k]; },
      appendChild(c) { el.filhos.push(c); return c; },
      removeChild(c) { el.filhos.splice(el.filhos.indexOf(c), 1); return c; },
      get firstChild() { return el.filhos[0] || null; },
      focus() { el.aoFocar += 1; dom.focado = el; },
      select() {},
      click() { return el.disparar('click'); },
    };
    return el;
  }
  const dom = { porId, radios, focado: null, elemento };
  for (const m of html.matchAll(/<([a-z][a-z0-9]*)\s([^>]*)>/gi)) {
    const attrs = parseAtributos(m[2]);
    if (m[1] === 'input' && attrs.name === 'metodo') { const r = elemento('input', attrs); r.value = attrs.value; radios.push(r); continue; }
    if (attrs.id) porId.set(attrs.id, elemento(m[1], attrs));
  }
  dom.document = {
    readyState: 'complete', visibilityState: 'visible', body: elemento('body'), documentElement: elemento('html'), title: '',
    getElementById(id) { if (!porId.has(id)) throw new Error('id ausente no HTML: ' + id); return porId.get(id); },
    getElementsByName(nome) { return nome === 'metodo' ? radios : []; },
    createElement(tag) { return elemento(tag); },
    createTextNode(texto) { return { nodeType: 3, textContent: String(texto) }; },
    addEventListener() {},
    execCommand: () => false,
    ouvintes: {},
  };
  dom.texto = function texto(el) { return (el.textContent || '') + el.filhos.map((f) => (f.nodeType === 3 ? f.textContent : texto(f))).join(''); };
  return dom;
}

/** Roda a página de verdade. api: (metodo, caminho, corpo) → [status, dados]. */
async function abrirPagina({ busca, logado = false, api, sessionStorage = null }) {
  const dom = criarDom();
  const chamadas = [];
  const abertos = [];
  const urls = [];
  const copiados = [];
  const avisos = [];
  const temporizadores = [];
  const sessao = sessionStorage || (() => { const d = new Map(); return { d, getItem: (k) => (d.has(k) ? d.get(k) : null), setItem: (k, v) => d.set(k, String(v)), removeItem: (k) => d.delete(k) }; })();
  const ouvintes = [];
  let usuario = null;
  const novoUsuario = (uid) => ({ uid, email: `${uid}@exemplo.test`, displayName: 'Ana Souza', getIdToken: async () => TOKEN });
  const auth = {
    get currentUser() { return usuario; },
    saidas: 0,
    onAuthStateChanged(cb) { ouvintes.push(cb); setImmediate(() => cb(usuario)); },
    useEmulator() {},
    async signOut() { auth.saidas += 1; usuario = null; ouvintes.forEach((cb) => cb(null)); },
    async signInWithEmailAndPassword(email) { usuario = novoUsuario(email.split('@')[0]); ouvintes.forEach((cb) => cb(usuario)); return { user: usuario, additionalUserInfo: { isNewUser: false } }; },
    signInWithPopup: () => Promise.reject({ code: 'auth/popup-closed-by-user' }),
  };
  if (logado) usuario = novoUsuario(typeof logado === 'string' ? logado : 'ana');
  const firebase = { apps: [], initializeApp() { this.apps.push(1); }, auth: () => auth };
  firebase.auth.GoogleAuthProvider = function () { this.setCustomParameters = () => {}; };
  firebase.auth.OAuthProvider = function () { this.addScope = () => {}; this.setCustomParameters = () => {}; };
  const contexto = {
    document: dom.document,
    navigator: { userAgent: 'Mozilla/5.0 (Linux; Android 14) Chrome/120', clipboard: { writeText: async (t) => { copiados.push(t); } } },
    SAQZ_FIREBASE_CONFIG: { apiKey: 'chave-falsa', authDomain: 'saqz.test', projectId: 'saqz-teste', apiBaseUrl: 'https://api.exemplo.test' },
    firebase, sessionStorage: sessao,
    URLSearchParams, URL, Promise, JSON, Date, Math, Object, Array, Number, String, Boolean, Uint8Array, RegExp, Error, TypeError, isFinite, parseInt,
    setTimeout: (fn, ms) => { temporizadores.push({ fn, ms }); return temporizadores.length; },
    clearTimeout() {},
    setInterval: () => 0, clearInterval() {},
    crypto: { randomUUID: (() => { let n = 0; return () => `00000000-0000-4000-8000-${String(++n).padStart(12, '0')}`; })() },
    AbortController: undefined,
    matchMedia: () => ({ matches: false }),
    scrollTo() {},
    addEventListener() {},
    open: (url, alvo, opcoes) => { abertos.push({ url, alvo, opcoes }); return { opener: null }; },
    fetch: async (url, opcoes) => {
      const alvo = new URL(url);
      const corpo = opcoes.body ? JSON.parse(opcoes.body) : undefined;
      chamadas.push({ metodo: opcoes.method, caminho: alvo.pathname, corpo, token: opcoes.headers.Authorization, origem: alvo.origin, referrerPolicy: opcoes.referrerPolicy });
      const [status, dados] = api(opcoes.method, alvo.pathname, corpo) || [404, { code: 'NOT_FOUND' }];
      return { status, ok: status >= 200 && status < 300, text: async () => JSON.stringify(dados) };
    },
    history: { replaceState(estado, titulo, url) { urls.push(url); } },
    location: { search: busca, pathname: '/criar/jogo/', hash: '', reload() { avisos.push('reload'); }, set href(v) { avisos.push('href:' + v); } },
  };
  contexto.window = contexto;
  contexto.self = contexto;
  const ctx = vm.createContext(contexto);
  for (const arquivo of SCRIPTS) vm.runInContext(ler(arquivo), ctx, { filename: arquivo });
  await esperar();
  return { dom, ctx, auth, chamadas, abertos, urls, copiados, avisos, temporizadores, sessao, entrar: async (uid = 'ana') => { usuario = novoUsuario(uid); ouvintes.forEach((cb) => cb(usuario)); await esperar(); } };
}
const visiveis = (dom) => ['t-carregando', 't-erro', 't-entrar', 't-convidado', 't-acerto'].filter((id) => !dom.porId.get(id).hidden);
const textoDaPagina = (dom) => [...dom.porId.values()].map((el) => dom.texto(el) + ' ' + Object.values(el.attrs).join(' ') + ' ' + el.value).join(' ');

const rotaJogo = `/api/groups/${GRUPO}/games/${JOGO}`;
function apiConvidado({ posicoes = null, extra = {} } = {}) {
  return (metodo, caminho, corpo) => {
    const chave = metodo + ' ' + caminho;
    if (extra[chave]) return extra[chave](corpo);
    if (chave === 'POST /api/attendance-links/resolve') return [200, { groupId: GRUPO, gameId: JOGO }];
    if (chave === 'GET ' + rotaJogo) return [200, { id: JOGO, status: 'PUBLISHED', startsAt: new Date(Date.now() + 5 * 86400000).toISOString(), localDate: '2026-12-19', localTime: '19:00:00', venue: { name: 'Arena Sol', court: 'Quadra 2' }, gameFeeCents: 2500, title: 'Jogo' }];
    if (chave === 'GET ' + rotaJogo + '/attendance') return [200, { ownAttendance: { status: 'CONFIRMED' }, positions: posicoes }];
    if (chave === 'GET /api/groups/' + GRUPO) return [200, { id: GRUPO, name: 'Vôlei do Parque' }];
    if (chave === 'POST ' + rotaJogo + '/attendance/guests') return [201, { memberId: C2, guestSeq: 1, displayName: corpo.displayName, status: 'WAITLISTED', waitlistPosition: 2, position: corpo.position || null }];
    return null;
  };
}

test('página: link sem código válido mostra o aviso, sem Firebase, sem chamada e sem login', async () => {
  for (const busca of ['', '?convidado=curto', '?acerto=' + COD_CONVIDADO, `?convidado=${COD_CONVIDADO}&acerto=${COD_ACERTO}`]) {
    const p = await abrirPagina({ busca, api: () => null });
    assert.deepEqual(visiveis(p.dom), ['t-erro'], busca);
    assert.equal(p.chamadas.length, 0);
    assert.equal(p.urls.length, 0);
    assert.match(p.dom.porId.get('erro-titulo').textContent, busca ? /Este link está incompleto/ : /Abra o link pelo botão do WhatsApp/);
    assert.equal(p.dom.porId.get('erro-tentar').hidden, true);
    assert.doesNotMatch(textoDaPagina(p.dom), /apps\.apple|play\.google|baixe o app/i);
  }
});

test('página: o código sai do endereço depois de guardado na sessão da aba; sem sessão, o endereço fica como está', async () => {
  const a = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, api: () => null });
  assert.deepEqual(a.urls, ['/criar/jogo/']);
  assert.ok([...a.sessao.d.values()].some((v) => v.includes(COD_CONVIDADO)));
  // Recarregou com o endereço limpo: continua no mesmo link.
  const b = await abrirPagina({ busca: '', sessionStorage: a.sessao, logado: true, api: apiConvidado() });
  assert.equal(b.chamadas[0].corpo.code, COD_CONVIDADO);
  const travada = { getItem() { throw new Error('x'); }, setItem() { throw new Error('x'); }, removeItem() { throw new Error('x'); } };
  const c = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, sessionStorage: travada, api: () => null });
  assert.deepEqual(c.urls, [], 'não limpa o endereço se não deu para guardar o link');
});

test('página: sem conta só aparece o login e nenhuma chamada sai; depois do login o convidado abre, mostra o jogo e a taxa', async () => {
  const p = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, api: apiConvidado() });
  assert.deepEqual(visiveis(p.dom), ['t-entrar']);
  assert.equal(p.chamadas.length, 0, 'nada vai ao servidor antes do login');
  assert.equal(p.dom.porId.get('titulo').textContent, 'Chamar convidado');
  assert.equal(p.dom.porId.get('conta').hidden, true);
  await p.entrar();
  assert.deepEqual(visiveis(p.dom), ['t-convidado']);
  assert.equal(p.dom.porId.get('convidado-form').hidden, false);
  assert.equal(p.dom.porId.get('hero-grupo').textContent, 'Vôlei do Parque');
  assert.equal(p.dom.porId.get('hero-quando').textContent, 'Sábado, 19/12 às 19:00');
  assert.equal(p.dom.porId.get('hero-local').textContent, 'Arena Sol · Quadra 2');
  assert.equal(p.dom.porId.get('convidado-taxa').textContent, `Se a pessoa conseguir uma vaga, a diária de R$${NBSP}25,00 fica por sua conta.`);
  assert.equal(p.dom.porId.get('conta').hidden, false);
  assert.equal(p.dom.porId.get('conta-texto').textContent, 'Você entrou como ana@exemplo.test');
  assert.equal(p.dom.porId.get('campo-posicao').hidden, true);
  assert.equal(p.dom.document.title, 'Chamar convidado · Saqz');
  assert.ok(p.chamadas.every((c) => c.origem === 'https://api.exemplo.test' && c.token === 'Bearer ' + TOKEN && c.referrerPolicy === 'no-referrer'));
  assert.equal(p.chamadas.filter((c) => c.metodo === 'POST' && c.caminho.endsWith('/guests')).length, 0);
});

test('página: adicionar convidado grava uma vez, mostra a mensagem e só abre o WhatsApp no toque da pessoa', async () => {
  const p = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, logado: true, api: apiConvidado() });
  const nome = p.dom.porId.get('nome-convidado');
  nome.value = '  Nina  ';
  const envio = p.dom.porId.get('convidado-form').disparar('submit');
  assert.equal(envio.padrao, true, 'o formulário não recarrega a página');
  p.dom.porId.get('convidado-form').disparar('submit');
  await esperar();
  const posts = p.chamadas.filter((c) => c.caminho.endsWith('/attendance/guests'));
  assert.equal(posts.length, 1, 'duplo envio, um pedido');
  assert.deepEqual(Object.keys(posts[0].corpo).sort(), ['displayName', 'requestId']);
  assert.equal(posts[0].corpo.displayName, 'Nina');
  assert.deepEqual(visiveis(p.dom), ['t-convidado']);
  assert.equal(p.dom.porId.get('convidado-sucesso').hidden, false);
  assert.equal(p.dom.porId.get('convidado-form').hidden, true);
  assert.equal(p.dom.porId.get('sucesso-titulo').textContent, 'Nina entrou na lista de espera');
  assert.equal(p.dom.porId.get('sucesso-detalhe').textContent, 'Vôlei do Parque · Sábado, 19/12 às 19:00');
  assert.match(p.dom.porId.get('sucesso-aviso').textContent, /A vaga ainda não está confirmada\. Se a pessoa conseguir uma vaga, a diária de R\$.25,00 fica por sua conta\./);
  const mensagem = p.dom.texto(p.dom.porId.get('convite-bolha'));
  assert.match(mensagem, /^Oi, Nina! 🏐 Coloquei seu nome na lista de espera do Vôlei do Parque/);
  // Nada foi aberto nem enviado sozinho.
  assert.equal(p.abertos.length, 0);
  assert.equal(p.dom.porId.get('convite-caixa').hidden, true, 'a mensagem fica recolhida até a pessoa pedir');
  p.dom.porId.get('convite-ver').click();
  assert.equal(p.dom.porId.get('convite-caixa').hidden, false);
  assert.equal(p.dom.porId.get('convite-ver').getAttribute('aria-expanded'), 'true');
  p.dom.porId.get('convite-whatsapp').click();
  await esperar();
  assert.equal(p.abertos.length, 1);
  assert.match(p.abertos[0].url, /^https:\/\/wa\.me\/\?text=Oi%2C%20Nina/);
  assert.equal(p.abertos[0].opcoes, 'noopener');
  p.dom.porId.get('convite-copiar').click();
  await esperar();
  assert.equal(p.copiados.length, 1);
  assert.match(p.copiados[0], /^Oi, Nina!/);
  assert.equal(p.dom.porId.get('convite-copiado').hidden, false);
  // Outro convidado: formulário limpo e pedido novo.
  p.dom.porId.get('convidado-outro').click();
  assert.equal(p.dom.porId.get('convidado-form').hidden, false);
  assert.equal(p.dom.porId.get('nome-convidado').value, '');
});

test('página: jogo por posição mostra as posições que o jogo tem e pede a escolha antes de gravar', async () => {
  const posicoes = [{ position: 'PONTA', slots: 2 }, { position: 'CENTRAL', slots: 2 }];
  const p = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, logado: true, api: apiConvidado({ posicoes }) });
  assert.equal(p.dom.porId.get('campo-posicao').hidden, false);
  const select = p.dom.porId.get('posicao-convidado');
  assert.deepEqual(select.filhos.map((o) => o.value), ['', 'PONTA', 'CENTRAL']);
  assert.deepEqual(select.filhos.map((o) => o.textContent), ['Escolha a posição', 'Ponteiro(a)', 'Central']);
  p.dom.porId.get('nome-convidado').value = 'Nina';
  p.dom.porId.get('convidado-form').disparar('submit');
  await esperar();
  assert.equal(p.chamadas.filter((c) => c.caminho.endsWith('/guests')).length, 0);
  assert.equal(p.dom.porId.get('erro-posicao').hidden, false);
  assert.equal(p.dom.porId.get('erro-posicao').textContent, 'Escolha a posição do convidado.');
  assert.equal(p.dom.porId.get('posicao-convidado').getAttribute('aria-invalid'), 'true');
  select.value = 'CENTRAL';
  p.dom.porId.get('convidado-form').disparar('submit');
  await esperar();
  assert.equal(p.chamadas.find((c) => c.caminho.endsWith('/guests')).corpo.position, 'CENTRAL');
  assert.equal(p.dom.porId.get('sucesso-titulo').textContent, 'Nina entrou na lista de espera');
});

test('página: anfitrião sem resposta vê a orientação; link inválido, só com trocar de conta; falha de rede, com tentar de novo', async () => {
  const sem = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, logado: true, api: apiConvidado({ extra: { ['GET ' + rotaJogo + '/attendance']: () => [200, { ownAttendance: null }] } }) });
  assert.equal(sem.dom.porId.get('convidado-sem-resposta').hidden, false);
  assert.equal(sem.dom.porId.get('convidado-form').hidden, true);
  assert.equal(sem.dom.porId.get('convidado-verificar').hidden, false);
  assert.equal(sem.chamadas.filter((c) => c.caminho.endsWith('/guests')).length, 0);

  const ruim = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, logado: true, api: apiConvidado({ extra: { 'POST /api/attendance-links/resolve': () => [404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED' }] } }) });
  assert.deepEqual(visiveis(ruim.dom), ['t-erro']);
  assert.equal(ruim.dom.porId.get('erro-titulo').textContent, 'Este link não abriu para esta conta');
  assert.equal(ruim.dom.porId.get('erro-trocar').hidden, false);
  assert.equal(ruim.dom.porId.get('erro-tentar').hidden, true);
  ruim.dom.porId.get('erro-trocar').click();
  await esperar();
  assert.equal(ruim.auth.saidas, 1);
  assert.deepEqual(visiveis(ruim.dom), ['t-entrar']);

  let vez = 0;
  const rede = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, logado: true, api: apiConvidado({ extra: { 'POST /api/attendance-links/resolve': () => (++vez === 1 ? [503, { code: 'ATTENDANCE_LINK_UNAVAILABLE' }] : [200, { groupId: GRUPO, gameId: JOGO }]) } }) });
  assert.deepEqual(visiveis(rede.dom), ['t-erro']);
  assert.equal(rede.dom.porId.get('erro-tentar').hidden, false, 'indisponibilidade é passageira');
  assert.equal(rede.dom.porId.get('erro-trocar').hidden, true);
  rede.dom.porId.get('erro-tentar').click();
  await esperar();
  assert.deepEqual(visiveis(rede.dom), ['t-convidado']);
  assert.equal(vez, 2);
});

test('página: trocar de conta sai, esquece os pedidos, mostra o login do mesmo link e a outra conta recomeça do zero', async () => {
  const p = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, logado: 'ana', api: apiConvidado({ extra: { ['POST ' + rotaJogo + '/attendance/guests']: () => [0, null] } }) });
  p.dom.porId.get('nome-convidado').value = 'Nina';
  p.dom.porId.get('convidado-form').disparar('submit');
  await esperar();
  assert.equal(p.dom.porId.get('convidado-aviso').hidden, false, 'falha de rede mantém o formulário com aviso');
  assert.match(p.dom.porId.get('convidado-aviso-texto').textContent, /Não deu para confirmar se o convidado entrou/);
  assert.equal(p.dom.porId.get('convidado-enviar').disabled, false);
  assert.ok(p.sessao.getItem('saqz-jogo-pedidos'));
  p.dom.porId.get('trocar-conta').click();
  await esperar();
  assert.equal(p.auth.saidas, 1);
  assert.deepEqual(visiveis(p.dom), ['t-entrar']);
  assert.equal(p.sessao.getItem('saqz-jogo-pedidos'), null, 'os pedidos da conta anterior somem');
  assert.ok([...p.sessao.d.values()].some((v) => v.includes(COD_CONVIDADO)), 'o link continua guardado para a outra conta');
  const antes = p.chamadas.length;
  await p.entrar('bia');
  assert.deepEqual(visiveis(p.dom), ['t-convidado']);
  assert.equal(p.dom.porId.get('conta-texto').textContent, 'Você entrou como bia@exemplo.test');
  assert.ok(p.chamadas.length > antes, 'a outra conta lê o link de novo');
});

test('página: nenhum token, código do link, CPF ou endereço de terceiro aparece no texto, nos atributos ou nos endereços da página', async () => {
  const p = await abrirPagina({ busca: `?convidado=${COD_CONVIDADO}`, logado: true, api: apiConvidado() });
  p.dom.porId.get('nome-convidado').value = 'Nina';
  p.dom.porId.get('convidado-form').disparar('submit');
  await esperar();
  const tudo = textoDaPagina(p.dom);
  assert.equal(tudo.includes(TOKEN), false);
  assert.equal(tudo.includes(COD_CONVIDADO), false);
  assert.equal(p.urls.every((u) => !String(u).includes(COD_CONVIDADO)), true);
  assert.equal(p.abertos.length, 0);
});

// ---------- Acerto ----------
const cobranca = (extra) => ({ chargeId: C2, kind: 'GAME', gameId: JOGO, billingMonth: null, guestName: null, dueDate: '2026-12-19', payableCents: 2500, overdue: false, ...extra });
function apiAcerto({ me = {}, destino = {}, extra = {} } = {}) {
  return (metodo, caminho, corpo) => {
    const chave = metodo + ' ' + caminho;
    if (extra[chave]) return extra[chave](corpo);
    if (chave === 'GET /api/receivables/settle-links/' + COD_ACERTO) return [200, { value: { groupId: GRUPO, gameId: JOGO, groupName: 'Vôlei do Parque', ...destino }, requestId: C2 }];
    if (chave === 'GET /api/receivables/groups/' + GRUPO + '/me') {
      return [200, { value: { active: true, payeeName: 'Léo Martins', methods: ['PIX', 'CARD'], pixReady: true, hasDocument: false, groupName: 'Vôlei do Parque', totalCents: 5000, recurrence: null,
        openCharges: [cobranca(), cobranca({ chargeId: C3, guestName: 'Rafa' })], ...me }, requestId: C2 }];
    }
    if (chave === 'POST /api/receivables/groups/' + GRUPO + '/payment-codes') {
      const base = { codeId: CODIGO_ID, amountCents: 5000, chargeIds: corpo.chargeIds, status: 'PENDING' };
      const valor = corpo.method === 'PIX' ? { ...base, method: 'PIX', pix: { payload: PAYLOAD, image: IMAGEM }, card: null } : { ...base, method: 'CARD', pix: null, card: { checkoutUrl: CARTAO_URL } };
      return [200, { value: valor, requestId: corpo.requestId }];
    }
    if (chave === 'PUT /api/receivables/me/document') return [200, { value: { hasDocument: true }, requestId: corpo.requestId }];
    if (chave === 'GET /api/receivables/payment-codes/' + CODIGO_ID) return [200, { value: { codeId: CODIGO_ID, method: 'PIX', amountCents: 5000, chargeIds: [C2, C3], status: 'PAID', pix: null, card: null }, requestId: C2 }];
    return null;
  };
}

test('página: pagamento abre sem criar código, mostra jogo, convidados, total e quem recebe, e só gera o Pix no toque', async () => {
  const p = await abrirPagina({ busca: `?acerto=${COD_ACERTO}`, logado: true, api: apiAcerto() });
  assert.deepEqual(visiveis(p.dom), ['t-acerto']);
  assert.equal(p.chamadas.filter((c) => c.metodo !== 'GET').length, 0, 'abrir o link não cria código nem cobra');
  assert.equal(p.temporizadores.length, 0);
  assert.equal(p.dom.porId.get('titulo').textContent, 'Pagar meu jogo');
  assert.equal(p.dom.porId.get('hero-quando').textContent, 'Jogo de sábado · 19/12');
  assert.equal(p.dom.porId.get('hero-grupo').textContent, 'Vôlei do Parque');
  assert.equal(p.dom.porId.get('acerto-resumo').hidden, false);
  assert.equal(p.dom.porId.get('resumo-linhas').hidden, false);
  assert.deepEqual(p.dom.porId.get('resumo-linhas').filhos.map((li) => li.filhos.map((f) => f.textContent)), [['Sua diária', `R$${NBSP}25,00`], ['Convidado: Rafa', `R$${NBSP}25,00`]]);
  assert.equal(p.dom.porId.get('resumo-total').textContent, `R$${NBSP}50,00`);
  assert.equal(p.dom.porId.get('resumo-destinatario').textContent, 'Quem recebe: Léo Martins, organizador');
  assert.equal(p.dom.porId.get('acerto-pagamento').hidden, false);
  assert.equal(p.dom.porId.get('metodos-campo').hidden, false);
  assert.equal(p.dom.radios.find((r) => r.value === 'PIX').checked, true);
  assert.equal(p.dom.porId.get('pix-antes').hidden, false);
  assert.equal(p.dom.porId.get('pix-depois').hidden, true);

  p.dom.porId.get('gerar-pix').click();
  await esperar();
  const post = p.chamadas.find((c) => c.metodo === 'POST');
  assert.equal(post.corpo.method, 'PIX');
  assert.deepEqual(post.corpo.chargeIds, [C2, C3]);
  assert.equal(p.dom.porId.get('pix-depois').hidden, false);
  assert.equal(p.dom.porId.get('pix-antes').hidden, true);
  assert.equal(p.dom.porId.get('pix-payload').value, PAYLOAD);
  assert.equal(p.dom.porId.get('pix-qr').getAttribute('src'), 'data:image/png;base64,' + IMAGEM);
  assert.equal(p.dom.porId.get('acerto-espera').hidden, false);
  assert.equal(p.dom.porId.get('espera-texto').textContent, 'Esperando o pagamento. Pague no app do seu banco; a baixa sai sozinha.');
  assert.equal(p.temporizadores.length, 1);
  assert.equal(p.temporizadores[0].ms, 4000);

  p.dom.porId.get('copiar-pix').click();
  await esperar();
  assert.deepEqual(p.copiados, [PAYLOAD]);
  assert.equal(p.dom.porId.get('pix-copiado').hidden, false);

  // O servidor confirma: a tela vira "Pagamento confirmado".
  p.dom.porId.get('conferir-agora').click();
  await esperar();
  assert.equal(p.dom.porId.get('acerto-pago').hidden, false);
  assert.equal(p.dom.porId.get('acerto-pagar').hidden, true);
  assert.equal(p.dom.porId.get('pago-texto').textContent, `R$${NBSP}50,00 · Jogo de sábado · 19/12. O organizador já vê no caixa do grupo.`);
  assert.equal(p.abertos.length, 0);
});

test('página: cartão pede o CPF só se falta, grava uma vez, abre o link do Asaas num toque da pessoa e o CPF não fica na tela', async () => {
  const p = await abrirPagina({ busca: `?acerto=${COD_ACERTO}`, logado: true, api: apiAcerto() });
  const cartao = p.dom.radios.find((r) => r.value === 'CARD');
  cartao.checked = true;
  cartao.disparar('change');
  await esperar();
  assert.equal(p.dom.porId.get('painel-cartao').hidden, false);
  assert.equal(p.dom.porId.get('painel-pix').hidden, true);
  assert.equal(p.dom.porId.get('campo-cpf').hidden, false);
  const cpf = p.dom.porId.get('cpf');
  cpf.value = '52998224725';
  cpf.disparar('input');
  assert.equal(cpf.value, '529.982.247-25', 'máscara enquanto digita');
  cpf.value = '529.982.247-24';
  p.dom.porId.get('continuar-cartao').click();
  await esperar();
  assert.equal(p.dom.porId.get('erro-cpf').textContent, 'Confira o CPF.');
  assert.equal(p.chamadas.filter((c) => c.metodo !== 'GET').length, 0);
  cpf.value = '529.982.247-25';
  p.dom.porId.get('continuar-cartao').click();
  await esperar();
  assert.deepEqual(p.chamadas.filter((c) => c.metodo !== 'GET').map((c) => c.metodo + ' ' + c.caminho), ['PUT /api/receivables/me/document', 'POST /api/receivables/groups/' + GRUPO + '/payment-codes']);
  assert.equal(p.dom.porId.get('cartao-depois').hidden, false);
  assert.equal(p.dom.porId.get('abrir-cartao').getAttribute('href'), CARTAO_URL);
  assert.equal(p.dom.porId.get('cartao-antes').hidden, true);
  assert.equal(p.dom.porId.get('campo-cpf').hidden, true);
  assert.equal(p.dom.porId.get('cpf').value, '', 'o CPF sai do campo depois de gravado');
  assert.equal(textoDaPagina(p.dom).includes('529.982'), false);
  assert.equal(textoDaPagina(p.dom).includes('52998224725'), false);
  assert.equal(p.abertos.length, 0, 'a página não abre o Asaas sozinha: é um link que a pessoa toca');
  assert.match(p.dom.porId.get('espera-texto').textContent, /Esperando a confirmação do cartão/);
  // "Escolher outra forma" volta à escolha, sem apagar o pedido.
  p.dom.porId.get('trocar-metodo').click();
  assert.equal(p.dom.porId.get('acerto-espera').hidden, true);
  assert.equal(p.dom.porId.get('painel-cartao').hidden, false);
});

test('página: mensalidade no débito automático mostra a recorrência, muda o título e não mostra nenhum botão de pagar', async () => {
  const p = await abrirPagina({
    busca: `?acerto=${COD_ACERTO}`, logado: true,
    api: apiAcerto({
      destino: { gameId: null, billingMonth: '2026-12-01' },
      me: { openCharges: [cobranca({ kind: 'MONTHLY', gameId: null, billingMonth: '2026-12-01', dueDate: '2026-12-15', payableCents: 9000 })], totalCents: 9000, recurrence: { status: 'ACTIVE', amountCents: 9000, nextChargeDate: '2027-01-15', refusedChargeId: null, history: [] } },
    }),
  });
  assert.equal(p.dom.porId.get('titulo').textContent, 'Mensalidade no cartão');
  assert.equal(p.dom.porId.get('hero-quando').textContent, 'Mensalidade de dezembro · vence em 15/12');
  assert.equal(p.dom.porId.get('acerto-recorrencia').hidden, false);
  assert.equal(p.dom.porId.get('recorrencia-titulo').textContent, 'Pagamento automático no cartão');
  assert.deepEqual(p.dom.porId.get('recorrencia-dados').filhos.map((f) => p.dom.texto(f)), ['Valor no cartão', `R$${NBSP}90,00 por mês`, 'Próxima cobrança', '15/01']);
  assert.equal(p.dom.porId.get('acerto-pagamento').hidden, true);
  assert.equal(p.dom.porId.get('resumo-linhas').hidden, true, 'uma cobrança só: sem linha repetida');
  assert.equal(p.dom.porId.get('resumo-total').textContent, `R$${NBSP}90,00`);
  assert.equal(p.chamadas.filter((c) => c.metodo !== 'GET').length, 0);
});

test('página: mensalidade futura já no débito automático (sem cobrança em aberto) mostra a recorrência fora do bloco de pagamento', async () => {
  const p = await abrirPagina({
    busca: `?acerto=${COD_ACERTO}`, logado: true,
    api: apiAcerto({ destino: { gameId: null, billingMonth: '2026-12-01' }, me: { openCharges: [], totalCents: 0, recurrence: { status: 'ACTIVE', amountCents: 9000, nextChargeDate: '2027-01-15', refusedChargeId: null, history: [] } } }),
  });
  assert.equal(p.dom.porId.get('acerto-vazio').hidden, false);
  assert.equal(p.dom.porId.get('acerto-recorrencia').hidden, false);
  assert.equal(p.dom.porId.get('acerto-pagar').hidden, true);
  assert.equal(p.dom.porId.get('acerto-pagamento').hidden, true);
  assert.equal(p.dom.porId.get('titulo').textContent, 'Mensalidade no cartão');
  assert.equal(p.dom.porId.get('hero-quando').textContent, 'Mensalidade de dezembro');
  // O cartão da recorrência é irmão do bloco de pagamento, não filho: senão ficaria escondido junto com ele.
  assert.ok(html.indexOf('id="acerto-recorrencia"') < html.indexOf('id="acerto-pagar"'));
  assert.ok(html.indexOf('id="acerto-recorrencia"') > html.indexOf('id="acerto-resumo"'));
});

test('página: sem dívida, grupo sem recebimento e link inválido de pagamento mostram o que fazer', async () => {
  const sem = await abrirPagina({ busca: `?acerto=${COD_ACERTO}`, logado: true, api: apiAcerto({ me: { openCharges: [], totalCents: 0 } }) });
  assert.equal(sem.dom.porId.get('acerto-vazio').hidden, false);
  assert.equal(sem.dom.porId.get('acerto-pagamento').hidden, true);
  assert.equal(sem.dom.porId.get('titulo').textContent, 'Meu jogo');

  const inativo = await abrirPagina({ busca: `?acerto=${COD_ACERTO}`, logado: true, api: apiAcerto({ me: { active: false, methods: [] } }) });
  assert.equal(inativo.dom.porId.get('acerto-inativo').hidden, false);
  assert.match(inativo.dom.porId.get('inativo-texto').textContent, /direto com o organizador/);
  assert.equal(inativo.dom.porId.get('acerto-pagamento').hidden, true);
  assert.equal(inativo.dom.porId.get('acerto-resumo').hidden, false);

  const ruim = await abrirPagina({ busca: `?acerto=${COD_ACERTO}`, logado: true, api: apiAcerto({ extra: { ['GET /api/receivables/settle-links/' + COD_ACERTO]: () => [404, { error: 'NOT_FOUND', requestId: C2 }] } }) });
  assert.deepEqual(visiveis(ruim.dom), ['t-erro']);
  assert.equal(ruim.dom.porId.get('erro-titulo').textContent, 'Não achamos este pagamento nesta conta');
  assert.equal(ruim.dom.porId.get('erro-trocar').hidden, false);
});

test('página: sessão que o servidor recusa mesmo depois de renovar sai da conta e pede o login com o aviso, sem perder o link', async () => {
  const p = await abrirPagina({ busca: `?acerto=${COD_ACERTO}`, logado: true, api: apiAcerto({ extra: { ['GET /api/receivables/settle-links/' + COD_ACERTO]: () => [401, { code: 'AUTHENTICATION_REQUIRED' }] } }) });
  await esperar();
  assert.equal(p.auth.saidas, 1);
  assert.deepEqual(visiveis(p.dom), ['t-entrar']);
  assert.equal(p.dom.porId.get('entrar-sessao').hidden, false);
  assert.ok([...p.sessao.d.values()].some((v) => v.includes(COD_ACERTO)));
});
