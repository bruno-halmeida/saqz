// Onboarding da web, fatia 6: um evento por passo, do passo 1 do /criar/ ao Pronto, para saber onde o organizador desiste.
// O módulo (medicao.js) e os disparos nas páginas de verdade (criar.js e lista/lista.js num vm com DOM de mentira).
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const M = require('../criar/medicao.js');
const R = require('../criar/rascunho.js');

const GRUPO = '0b5f8a52-6c1e-4f3a-9d7b-2e4c6a8f0d11';
const JOGO = '7c3e1d90-2b4a-4e6f-8a1c-5d9e7f3b2a60';
const OUTRO = 'a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d';
const RASCUNHO = 'd4c3b2a1-f6e5-4b7a-9c8d-5c4b3a2f1e0d';
const LINK = 'https://chat.whatsapp.com/AbCdEfGhIjKlMnOp';

function memoria() {
  const dados = new Map();
  return {
    dados,
    getItem: (k) => (dados.has(k) ? dados.get(k) : null),
    setItem: (k, v) => dados.set(k, String(v)),
    removeItem: (k) => dados.delete(k),
  };
}

// ---------- O módulo ----------

test('cada passo vai uma vez por rascunho ou grupo; outro rascunho conta de novo', () => {
  const enviados = [];
  const local = memoria();
  const medidor = M.criarMedidor({ track: (nome, params) => enviados.push([nome, params]), armazenamento: local });
  assert.equal(medidor.passo('onboarding_jogo', RASCUNHO), true);
  assert.equal(medidor.passo('onboarding_jogo', RASCUNHO), false, 'voltar ao passo 1 não conta de novo');
  assert.equal(medidor.passo('onboarding_previa', RASCUNHO), true);
  assert.equal(medidor.passo('onboarding_jogo', OUTRO), true, 'outro rascunho é outra pessoa no funil');
  assert.deepEqual(enviados.map((e) => e[0]), ['onboarding_jogo', 'onboarding_previa', 'onboarding_jogo']);
});

test('sem dado pessoal: o evento leva só o nome do passo; o id fica no navegador', () => {
  const enviados = [];
  const local = memoria();
  M.criarMedidor({ track: (nome, params) => enviados.push([nome, params]), armazenamento: local }).passo('onboarding_lista', GRUPO);
  assert.deepEqual(enviados, [['onboarding_lista', {}]]);
  assert.deepEqual(JSON.parse(local.dados.get(M.CHAVE)), [{ u: GRUPO, e: ['onboarding_lista'] }]);
});

test('recarregar a página (outro medidor, mesmo navegador) não conta de novo', () => {
  const enviados = [];
  const local = memoria();
  const track = (nome) => enviados.push(nome);
  M.criarMedidor({ track, armazenamento: local }).passo('onboarding_conta', RASCUNHO);
  M.criarMedidor({ track, armazenamento: local }).passo('onboarding_conta', RASCUNHO);
  assert.deepEqual(enviados, ['onboarding_conta']);
});

test('só os passos conhecidos; nome vazio, lixo no armazenamento ou erro no envio não quebram nada', () => {
  const enviados = [];
  const local = memoria();
  local.setItem(M.CHAVE, '{"quebrado"');
  const medidor = M.criarMedidor({ track: (nome) => enviados.push(nome), armazenamento: local });
  assert.equal(medidor.passo(null, GRUPO), false);
  assert.equal(medidor.passo('email_do_dono', GRUPO), false);
  assert.equal(medidor.passo('onboarding_pronto', GRUPO), true);
  assert.deepEqual(enviados, ['onboarding_pronto']);

  local.setItem(M.CHAVE, JSON.stringify([{ u: GRUPO, e: ['onboarding_pronto', 'outra_coisa'] }, 'x', { u: 1 }]));
  assert.equal(M.criarMedidor({ track: () => {}, armazenamento: local }).passo('onboarding_pronto', GRUPO), false);

  const comErro = M.criarMedidor({ track: () => { throw new Error('gtag'); }, armazenamento: memoria() });
  assert.equal(comErro.passo('onboarding_jogo', RASCUNHO), true);
  assert.equal(M.criarMedidor({}).passo('onboarding_jogo', RASCUNHO), true, 'sem o carregador da landing');
});

test('sem localStorage (ou cheio) lembra enquanto a página está aberta', () => {
  const enviados = [];
  const semEspaco = { getItem: () => null, setItem: () => { throw new Error('QuotaExceededError'); }, removeItem() {} };
  for (const armazenamento of [null, semEspaco]) {
    enviados.length = 0;
    const medidor = M.criarMedidor({ track: (nome) => enviados.push(nome), armazenamento });
    medidor.passo('onboarding_previa', RASCUNHO);
    medidor.passo('onboarding_previa', RASCUNHO);
    assert.deepEqual(enviados, ['onboarding_previa']);
  }
});

test('lembra os últimos 20 rascunhos ou grupos, não cresce sem fim', () => {
  const local = memoria();
  const medidor = M.criarMedidor({ track: () => {}, armazenamento: local });
  for (let i = 0; i < 25; i++) medidor.passo('onboarding_jogo', 'r' + i);
  const guardado = JSON.parse(local.dados.get(M.CHAVE));
  assert.equal(guardado.length, M.LIMITE);
  assert.equal(guardado[0].u, 'r5');
});

test('telas e vínculo viram os eventos certos', () => {
  assert.equal(M.telaDoCriar('jogo'), 'onboarding_jogo');
  assert.equal(M.telaDoCriar('previa'), 'onboarding_previa');
  assert.equal(M.telaDoCriar('conta'), 'onboarding_conta');
  assert.equal(M.telaDoCriar('outra'), null);
  assert.equal(M.telaDaLista('lista'), 'onboarding_lista');
  assert.equal(M.telaDaLista('eu-mando'), 'onboarding_eu_mando');
  assert.equal(M.telaDaLista('pronto'), 'onboarding_pronto');
  assert.equal(M.telaDaLista('pendente'), null, 'a espera conta pelo vínculo');
  assert.equal(M.telaDaLista('carregando'), null);
  assert.equal(M.vinculoDaLista('ativo'), 'onboarding_lista_ligada');
  assert.equal(M.vinculoDaLista('pendente'), 'onboarding_lista_pendente');
  for (const outro of ['nenhum', 'quebrado', 'desligado', 'erro', 'sessao']) assert.equal(M.vinculoDaLista(outro), null, outro);
  assert.ok(Object.values(M.EVENTOS).every((nome) => /^onboarding_[a-z_]+$/.test(nome) && nome.length <= 40), 'nome de evento do GA4');
});

// ---------- As páginas ----------

function elemento() {
  return {
    hidden: false, value: '', textContent: '', disabled: false, checked: false, innerHTML: '', className: '', open: false,
    style: {}, filhos: [], ouvintes: {},
    classList: { add() {}, remove() {}, toggle() {}, contains() { return false; } },
    addEventListener(nome, f) { (this.ouvintes[nome] = this.ouvintes[nome] || []).push(f); },
    setAttribute(k, v) { this['@' + k] = String(v); },
    getAttribute(k) { return '@' + k in this ? this['@' + k] : null; },
    hasAttribute(k) { return '@' + k in this; },
    removeAttribute(k) { delete this['@' + k]; },
    appendChild(c) { this.filhos.push(c); return c; },
    removeChild(c) { this.filhos.splice(this.filhos.indexOf(c), 1); },
    get firstChild() { return this.filhos[0] || null; },
    focus() {}, scrollIntoView() {}, querySelector() { return null; }, querySelectorAll() { return []; },
  };
}
const esperar = async () => { for (let i = 0; i < 20; i++) await new Promise((r) => setImmediate(r)); };

/** Roda os scripts da página num vm com DOM de mentira; `api(metodo, caminho, corpo)` responde o fetch. */
function pagina({ scripts, pathname, search = '', hash = '', local, sessao = memoria(), api, firebase, navegador, toque = false, seletores = {} }) {
  const els = new Map();
  const $ = (id) => { if (!els.has(id)) els.set(id, elemento()); return els.get(id); };
  const ouvintes = {};
  const docOuvintes = {};
  const eventos = [];
  const location = { pathname, search, hash, href: '', replace(url) { location.substituida = url; } };
  const ctx = vm.createContext({
    URLSearchParams, JSON, Promise, Date, Math, Array, Object, String, Number, Boolean, RegExp, Error, Uint8Array,
    setTimeout: (...args) => setTimeout(...args).unref(), clearTimeout,
    crypto: { randomUUID: () => OUTRO },
    navigator: navegador || { userAgent: 'Mozilla/5.0 (Linux; Android 14)' },
    history: { replaceState(_a, _b, url) { const i = url.indexOf('#'); location.hash = i >= 0 ? url.slice(i) : ''; } },
    document: {
      readyState: 'complete', title: '', visibilityState: 'visible',
      getElementById: $, querySelector: () => null, querySelectorAll: (seletor) => seletores[seletor] || [],
      createElement: () => elemento(), createTextNode: (t) => ({ t }),
      addEventListener(nome, f) { (docOuvintes[nome] = docOuvintes[nome] || []).push(f); },
    },
    localStorage: local, sessionStorage: sessao, location,
    SAQZ_FIREBASE_CONFIG: { apiKey: 'k', apiBaseUrl: 'https://api.saqz.test' },
    firebase,
    saqzTrack: (nome, params) => eventos.push([nome, params]),
    addEventListener(nome, f) { (ouvintes[nome] = ouvintes[nome] || []).push(f); },
    scrollTo() {}, setInterval: () => 1, clearInterval() {}, matchMedia: () => ({ matches: toque }), open: () => null,
    fetch: async (url, opcoes = {}) => {
      const [status, corpo] = await api(opcoes.method || 'GET', url.replace('https://api.saqz.test', ''), opcoes.body && JSON.parse(opcoes.body));
      return { status, ok: status >= 200 && status < 300, json: async () => corpo, text: async () => (corpo === undefined ? '' : JSON.stringify(corpo)) };
    },
  });
  ctx.window = ctx;
  for (const arquivo of scripts) vm.runInContext(fs.readFileSync(path.join(__dirname, '..', arquivo), 'utf8'), ctx, { filename: arquivo });
  return {
    eventos, $, location,
    passos: () => eventos.map((e) => e[0]).filter((n) => n.startsWith('onboarding_')),
    disparar(id, tipo) { for (const f of $(id).ouvintes[tipo] || []) f.call($(id), { preventDefault() {} }); },
    tocar: async (id) => { for (const f of $(id).ouvintes.click || []) f({ preventDefault() {} }); await esperar(); },
    navegar: async (ancora) => { location.hash = '#' + ancora; for (const f of ouvintes.hashchange || []) f(); await esperar(); },
    voltarParaAba: async () => { for (const f of docOuvintes.visibilitychange || []) f(); await esperar(); },
  };
}

const PAGINA_CRIAR = ['criar/rascunho.js', 'criar/medicao.js', 'criar/conta.js', 'criar/criar.js'];
const PAGINA_LISTA = ['criar/rascunho.js', 'criar/medicao.js', 'criar/lista/logica.js', 'criar/lista/lista.js'];

function rascunhoCompleto(local) {
  const r = Object.assign(R.novo({ randomUUID: () => RASCUNHO }), { etapa: 'previa', weekday: 'THURSDAY', startTime: '20:00', venue: 'Arena Praia' });
  R.guardar(local, r);
}

test('/criar/: uma pergunta por vez, com validação, volta e retomada do mesmo rascunho', async () => {
  const local = memoria();
  const abrir = (hash = '') => pagina({ scripts: PAGINA_CRIAR, pathname: '/criar/', hash, local });
  const p = abrir('#conta');
  function campo(id, valor) {
    p.$(id).value = valor;
    p.disparar(id, 'input');
  }
  function conferir(destino) {
    assert.equal(p.location.hash, '#' + destino);
    assert.deepEqual(R.PERGUNTAS.filter(pergunta => !p.$('passo-' + pergunta).hidden), [destino]);
    assert.equal(p.$('avanco').value, R.PERGUNTAS.indexOf(destino) + 1);
  }
  async function avancar(destino) {
    p.disparar('form-jogo', 'submit');
    assert.equal(p.location.hash, destino);
    await p.navegar(destino);
    conferir(destino);
  }
  conferir('jogo');
  p.disparar('form-jogo', 'submit');
  assert.equal(p.$('erro-grupo-nome').hidden, false);
  campo('grupo-nome', '  Vôlei   do bairro ');
  await avancar('vagas');
  campo('grupo-vagas', '101');
  p.disparar('form-jogo', 'submit');
  assert.equal(p.$('erro-grupo-vagas').hidden, false);
  campo('grupo-vagas', '18');
  await avancar('modalidade');
  assert.equal(abrir().location.hash, '#modalidade');
  assert.equal(p.$('anterior').href, '#vagas');
  await p.navegar('vagas');
  assert.equal(p.$('grupo-vagas').value, '18');
  await avancar('modalidade');
  await avancar('quando');
  p.disparar('form-jogo', 'submit');
  assert.equal(p.$('erro-weekday').hidden, false);
  assert.equal(p.$('erro-venue').hidden, false);
  await p.navegar('previa');
  conferir('quando');
  const r = R.carregar(local);
  assert.equal(r.name, 'Vôlei do bairro');
  assert.equal(r.draftId, OUTRO);
  assert.deepEqual(p.passos(), ['onboarding_jogo']);
});

test('/criar/: o atalho de 18 vagas sincroniza o contador e o rascunho sem avançar', async () => {
  const local = memoria();
  R.guardar(local, { ...R.novo(), name: 'Turma da praia', nameEdited: true, etapa: 'vagas' });
  const atalhos = ['12', '18', '24'].map(value => Object.assign(elemento(), { value }));
  const p = pagina({ scripts: PAGINA_CRIAR, pathname: '/criar/', local, seletores: { '.atalhos-vagas button': atalhos } });
  const marcados = () => atalhos.filter(b => b.getAttribute('aria-pressed') === 'true').map(b => b.value);
  assert.deepEqual(marcados(), ['12']);
  atalhos[1].ouvintes.click[0]();
  assert.deepEqual(marcados(), ['18']);
  assert.equal(p.$('grupo-vagas').value, '18');
  assert.equal(R.carregar(local).capacity, 18);
  assert.equal(p.location.hash, '#vagas');
  await p.tocar('aumentar-vagas');
  assert.equal(p.$('grupo-vagas').value, '19');
  assert.deepEqual(marcados(), []);
  p.$('grupo-vagas').value = '24';
  p.disparar('grupo-vagas', 'input');
  assert.deepEqual(marcados(), ['24']);
});

test('/criar/: um grupo anterior só redireciona se não houver um novo rascunho iniciado', () => {
  const local = memoria();
  local.setItem('saqz-criar-grupo', JSON.stringify({ groupId: GRUPO, gameId: JOGO }));
  const abrir = () => pagina({ scripts: PAGINA_CRIAR, pathname: '/criar/', local });
  assert.equal(abrir().location.substituida, 'lista/');
  R.guardar(local, { ...R.novo(), name: 'Turma da praia', nameEdited: true, etapa: 'vagas' });
  const p = abrir();
  assert.equal(p.location.substituida, undefined);
  assert.equal(p.location.hash, '#vagas');
});

test('/criar/: a última pergunta é o "quando" e leva direto à prévia, sem pergunta de cobrança', async () => {
  const local = memoria();
  rascunhoCompleto(local);
  R.guardar(local, { ...R.carregar(local), etapa: 'quando' });
  const p = pagina({ scripts: PAGINA_CRIAR, pathname: '/criar/', hash: '#conta', local });
  assert.equal(p.location.hash, '#quando');
  assert.equal(p.$('continuar').textContent, 'Ver como fica');
  assert.equal(p.$('numero-pergunta').textContent, '4 de 4');
  p.disparar('form-jogo', 'submit');
  assert.equal(p.location.hash, 'previa');
  await p.navegar('previa');
  assert.equal(p.$('tela-previa').hidden, false);
  const pedido = R.pedido(R.carregar(local));
  assert.equal(pedido.game.noGameFee, true, 'o grupo nasce sem cobrança');
  assert.equal('monthlyFeeCents' in pedido.group, false);
  assert.deepEqual(p.passos(), ['onboarding_jogo', 'onboarding_previa']);
});

test('/criar/: rascunho antigo parado na pergunta de cobrança (#valor) vai à prévia e salva sem cobrança', () => {
  const local = memoria();
  rascunhoCompleto(local);
  const antigo = JSON.parse(local.getItem(R.CHAVE));
  local.setItem(R.CHAVE, JSON.stringify({ ...antigo, etapa: 'valor', feeMode: 'CHARGE', gameFeeCents: 1500 }));
  for (const hash of ['#valor', '#conta', '']) {
    const p = pagina({ scripts: PAGINA_CRIAR, pathname: '/criar/', hash, local, api: async () => [500] });
    assert.equal(p.location.hash, hash === '#conta' ? '#conta' : '#previa', hash);
  }
  assert.equal(R.pedido(R.carregar(local)).game.noGameFee, true);
});

test('/criar/: passo 1, prévia e conta, uma vez cada por rascunho, e quem volta não conta de novo', async () => {
  const local = memoria();
  rascunhoCompleto(local);
  const abrir = (hash) => pagina({ scripts: PAGINA_CRIAR, pathname: '/criar/', hash, local, api: async () => [500] });

  const p = abrir('#jogo');
  assert.deepEqual(p.passos(), ['onboarding_jogo']);
  await p.navegar('previa');
  await p.tocar('colocar-lista');
  assert.equal(p.location.hash, 'conta', '"Salvar meu grupo e continuar" leva à conta');
  await p.navegar('conta');
  await p.navegar('previa');
  await p.navegar('jogo');
  assert.deepEqual(p.passos(), ['onboarding_jogo', 'onboarding_previa', 'onboarding_conta']);
  assert.ok(p.eventos.every(([, params]) => JSON.stringify(params) === '{}'), 'sem dado do rascunho no evento');

  // Outro dia (ou a volta do Google): o mesmo rascunho cai na prévia e não conta de novo.
  const volta = abrir('');
  assert.equal(volta.location.hash, '#previa');
  assert.deepEqual(volta.passos(), []);
});

test('/criar/: sem o medicao.js (falhou ao carregar) a página segue igual', () => {
  const local = memoria();
  const p = pagina({ scripts: PAGINA_CRIAR.filter((s) => !s.includes('medicao')), pathname: '/criar/', hash: '#jogo', local, api: async () => [500] });
  assert.deepEqual(p.passos(), []);
  assert.equal(p.$('tela-jogo').hidden, false);
});

function proximaQuinta() {
  const d = new Date(Date.now() + 7 * 86400000);
  return d.toISOString().slice(0, 10);
}
function servidor({ vinculo = null, vincular = [] } = {}) {
  const pedidos = [];
  const respostas = vincular.slice();
  const api = async (metodo, caminho, corpo) => {
    pedidos.push([metodo, caminho, corpo]);
    if (metodo === 'GET' && caminho === `/api/groups/${GRUPO}`) return [200, { id: GRUPO, name: 'Vôlei de quinta', profile: { modality: 'VOLLEYBALL' } }];
    if (metodo === 'GET' && caminho === `/api/groups/${GRUPO}/games/${JOGO}`) {
      return [200, { id: JOGO, status: 'PUBLISHED', startsAt: new Date(Date.now() + 7 * 86400000).toISOString(), localDate: proximaQuinta(), localTime: '20:00:00', capacity: 12, venue: { name: 'Arena' } }];
    }
    if (metodo === 'GET' && caminho.endsWith('/whatsapp-binding')) return vinculo ? [200, vinculo] : [404];
    if (metodo === 'PUT' && caminho === '/api/session') return [200, { user: { id: 'dono', displayName: 'Ana Souza' } }];
    if (metodo === 'PUT' && caminho.endsWith('/whatsapp-binding')) return respostas.shift();
    if (metodo === 'POST' && caminho.endsWith('/whatsapp-share')) return [200, { text: 'Lista do *vôlei*\nVou: https://links.saqz.app/v/abc' }];
    return [500];
  };
  return { api, pedidos };
}
const firebase = {
  apps: [1],
  auth: () => ({ onAuthStateChanged: (cb) => cb({ uid: 'fb', displayName: 'Ana', getIdToken: async () => 'token' }) }),
};
function abrirLista({ local, hash = '', srv, navegador, toque }) {
  return pagina({ scripts: PAGINA_LISTA, pathname: '/criar/lista/', search: `?grupo=${GRUPO}&jogo=${JOGO}`, hash, local, api: srv.api, firebase, navegador, toque });
}

test('Lista no grupo: tela vista, esperando aprovação (202) e grupo ligado (200) com o Pronto', async () => {
  const local = memoria();
  const srv = servidor({ vincular: [[202, { groupName: 'Vôlei' }], [202, { groupName: 'Vôlei' }], [200, { groupName: 'Vôlei', listSent: true }]] });
  const p = abrirLista({ local, srv });
  await esperar();
  assert.deepEqual(p.passos(), ['onboarding_lista']);

  p.$('link-grupo').value = LINK;
  await p.tocar('colocar');
  assert.deepEqual(p.passos(), ['onboarding_lista', 'onboarding_lista_pendente']);
  await p.tocar('colocar'); // "Já aprovei, conferir": segue esperando, não conta de novo
  assert.deepEqual(p.passos(), ['onboarding_lista', 'onboarding_lista_pendente']);
  await p.tocar('colocar');
  assert.deepEqual(p.passos(), ['onboarding_lista', 'onboarding_lista_pendente', 'onboarding_lista_ligada', 'onboarding_pronto']);
  assert.ok(p.eventos.every(([, params]) => JSON.stringify(params) === '{}'), 'nem o nome do grupo nem o link vão no evento');

  // Outro dia: cai no Pronto e nada conta de novo.
  const volta = abrirLista({ local, srv: servidor({ vinculo: { status: 'ACTIVE', groupName: 'Vôlei' } }) });
  await esperar();
  assert.equal(volta.$('tela-pronto').hidden, false);
  assert.deepEqual(volta.passos(), []);
});

test('quem esperou a aprovação e volta com o grupo aprovado conta como ligado', async () => {
  const local = memoria();
  const espera = abrirLista({ local, srv: servidor({ vinculo: { status: 'PENDING_APPROVAL', groupName: 'Vôlei', inviteLink: LINK } }) });
  await esperar();
  assert.deepEqual(espera.passos(), ['onboarding_lista_pendente']);
  const aprovado = abrirLista({ local, srv: servidor({ vinculo: { status: 'ACTIVE', groupName: 'Vôlei' } }) });
  await esperar();
  assert.deepEqual(aprovado.passos(), ['onboarding_lista_ligada', 'onboarding_pronto']);
});

test('Eu mando a lista: a tela, o WhatsApp aberto com o texto e o Pronto; erro do vínculo não conta', async () => {
  const local = memoria();
  const srv = servidor({ vincular: [[403, { code: 'FEATURE_DISABLED' }]] });
  const p = abrirLista({ local, srv });
  await esperar();
  p.$('link-grupo').value = LINK;
  await p.tocar('colocar');
  assert.deepEqual(p.passos(), ['onboarding_lista'], '403 não é ligado nem esperando');

  await p.navegar('eu-mando');
  assert.deepEqual(p.passos(), ['onboarding_lista', 'onboarding_eu_mando']);
  assert.equal(p.$('mandar').disabled, false, 'o texto do backend chegou');
  await p.tocar('mandar');
  assert.match(p.location.href, /^https:\/\/wa\.me\/\?text=/);
  assert.deepEqual(p.passos(), ['onboarding_lista', 'onboarding_eu_mando', 'onboarding_lista_enviada', 'onboarding_pronto']);
});

test('Eu mando a lista: fechar a lista de apps do celular não conta como enviada; compartilhar conta', async () => {
  let resposta = () => Promise.reject(Object.assign(new Error('fechou'), { name: 'AbortError' }));
  const navegador = { userAgent: 'Mozilla/5.0 (iPhone)', share: () => resposta() };
  const p = abrirLista({ local: memoria(), hash: '#eu-mando', srv: servidor(), navegador, toque: true });
  await esperar();
  await p.tocar('mandar');
  assert.deepEqual(p.passos(), ['onboarding_eu_mando']);
  assert.equal(p.$('tela-eu-mando').hidden, false, 'fica na tela');
  resposta = () => Promise.resolve();
  await p.tocar('mandar');
  assert.deepEqual(p.passos(), ['onboarding_eu_mando', 'onboarding_lista_enviada', 'onboarding_pronto']);
});

test('as duas páginas carregam o medicao.js antes do próprio script, com a versão nova', () => {
  const criar = fs.readFileSync(path.join(__dirname, '..', 'criar/index.html'), 'utf8');
  const lista = fs.readFileSync(path.join(__dirname, '..', 'criar/lista/index.html'), 'utf8');
  assert.match(criar, /analytics\.js" defer><\/script>[\s\S]*medicao\.js\?v=1" defer><\/script>[\s\S]*criar\.js\?v=16"/);
  assert.match(lista, /analytics\.js" defer><\/script>[\s\S]*\.\.\/medicao\.js\?v=1" defer><\/script>[\s\S]*lista\.js\?v=13"/);
});

test('/criar/: título da conta personalizado com o nome do grupo e botão Mostrar/Ocultar senha', async () => {
  const local = memoria();
  const r = R.comNome(Object.assign(R.novo({ randomUUID: () => RASCUNHO }), { etapa: 'previa', weekday: 'WEDNESDAY', startTime: '20:00', venue: 'Arena Praia' }), 'Galera da Areia');
  R.guardar(local, r);
  const p = pagina({ scripts: PAGINA_CRIAR, pathname: '/criar/', hash: '#conta', local, api: async () => [500] });
  assert.equal(p.$('conta-titulo').textContent, 'Falta só salvar o grupo Galera da Areia');
  await p.tocar('ver-email-senha');
  assert.equal(p.$('email-senha').type, 'text');
  assert.equal(p.$('ver-email-senha').textContent, 'Ocultar');
  await p.tocar('ver-email-senha');
  assert.equal(p.$('email-senha').type, 'password');
  assert.equal(p.$('ver-email-senha').textContent, 'Mostrar');
});

test('/criar/: completa o WhatsApp na conta sem repetir o passo ou guardar o telefone no navegador e na medição', async () => {
  const local = memoria(), sessao = memoria();
  rascunhoCompleto(local);
  const user = { uid: 'fb', displayName: 'Ana', getIdToken: async () => 'token' };
  const auth = { currentUser: user, onAuthStateChanged: cb => cb(user) };
  const gravacoes = [];
  const api = async (metodo, caminho, corpo) => {
    if (caminho === '/api/session') return [200, { user: { phone: null, phoneRequired: true } }];
    gravacoes.push([metodo, caminho, corpo]);
    if (caminho === '/api/session/profile') return [200, { user: { phone: '+55' + corpo.phone, phoneRequired: false } }];
    if (caminho === '/api/onboarding/group-and-game') return [201, { group: { id: GRUPO }, game: { id: JOGO } }];
    return [404];
  };
  const p = pagina({ scripts: PAGINA_CRIAR, pathname: '/criar/', hash: '#conta', local, sessao, api, firebase: { apps: [1], auth: () => auth } });
  p.disparar('conta-conectada', 'submit');
  await esperar();
  assert.equal(p.$('telefone-perfil').hidden, false);
  assert.equal(p.$('acoes-entrar').hidden, true);
  assert.equal(p.$('salvar-conectado').textContent, 'Salvar e continuar');
  p.disparar('conta-conectada', 'submit');
  assert.equal(p.$('erro-telefone').hidden, false);
  assert.deepEqual(gravacoes, []);
  p.$('telefone').value = '11987654321';
  p.disparar('telefone', 'input');
  assert.equal(p.$('erro-telefone').hidden, true);
  p.disparar('conta-conectada', 'submit');
  await esperar();
  assert.deepEqual(gravacoes[0], ['PATCH', '/api/session/profile', { phone: '11987654321' }]);
  assert.equal(gravacoes[1][1], '/api/onboarding/group-and-game');
  assert.equal(p.location.substituida, 'lista/?grupo=' + GRUPO + '&jogo=' + JOGO);
  assert.deepEqual(p.passos(), ['onboarding_conta']);
  assert.doesNotMatch(JSON.stringify([p.eventos, [...local.dados], [...sessao.dados], gravacoes[1]]), /98765/);
});

test('espera da aprovação: voltar do WhatsApp confere sozinho sem mostrar erro se ainda 202 e avança ao Pronto quando 200', async () => {
  const local = memoria();
  const srv = servidor({
    vinculo: { status: 'PENDING_APPROVAL', groupName: 'Vôlei', inviteLink: LINK },
    vincular: [[202, { groupName: 'Vôlei' }], [200, { groupName: 'Vôlei', listSent: true }]],
  });
  const p = abrirLista({ local, srv });
  await esperar();
  assert.equal(p.$('tela-lista').getAttribute('data-estado'), 'pendente');
  p.$('pendente-ainda').hidden = true;

  // 1ª volta do WhatsApp: ainda 202, mas checagem silenciosa não acende o aviso "Ainda não aprovaram".
  await p.voltarParaAba();
  assert.equal(p.$('pendente-ainda').hidden, true);
  assert.equal(p.$('tela-pronto').hidden, true);

  // Simula passagem do intervalo mínimo (> 4 s) e 2ª volta após o admin aprovar no WhatsApp.
  const agoraOriginal = Date.now;
  Date.now = () => agoraOriginal() + 10000;
  try {
    await p.voltarParaAba();
  } finally {
    Date.now = agoraOriginal;
  }
  assert.equal(p.$('tela-pronto').hidden, false);
  assert.deepEqual(p.passos(), ['onboarding_lista_pendente', 'onboarding_lista_ligada', 'onboarding_pronto']);
});

test('Eu mando a lista: Copiar mensagem grava na área de transferência, marca como enviada e libera ida ao Pronto', async () => {
  const copiados = [];
  const navegador = {
    userAgent: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0)',
    clipboard: { writeText: async (texto) => { copiados.push(texto); } },
  };
  const local = memoria();
  const p = abrirLista({ local, hash: '#eu-mando', srv: servidor(), navegador });
  await esperar();
  assert.equal(p.$('copiar-mensagem').disabled, false);
  p.$('ir-pronto-copiado').hidden = true;
  await p.tocar('copiar-mensagem');
  assert.equal(copiados.length, 1);
  assert.match(copiados[0], /Lista do \*vôlei\*/);
  assert.equal(p.$('copiar-mensagem-texto').textContent, 'Mensagem copiada! Cole no grupo');
  assert.equal(p.$('ir-pronto-copiado').hidden, false);
  assert.deepEqual(p.passos(), ['onboarding_eu_mando', 'onboarding_lista_enviada']);
});
