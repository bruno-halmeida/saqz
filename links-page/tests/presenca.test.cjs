// O "Vou" do atleta na web (assets/presenca.js): entra, informa o WhatsApp, entra no grupo pelo código do lembrete e a
// resposta é gravada sozinha. As telas vêm do index.html (ids e o `hidden` inicial); Firebase e API são falsos.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(path.resolve(__dirname, '../assets/presenca.js'), 'utf8');
const html = fs.readFileSync(path.resolve(__dirname, '../index.html'), 'utf8');
const flowHtml = html.slice(html.indexOf('<div id="flow"'), html.indexOf('<script'));
const code = 'Abc_DEF-ghi123'.padEnd(42, 'x') + 'A';
const API = 'https://api.test';
const GROUP = '11111111-1111-4111-8111-111111111111';
const GAME = '22222222-2222-4222-8222-222222222222';
const ME = '33333333-3333-4333-8333-333333333333';
const android = 'Mozilla/5.0 (Linux; Android 14; Pixel 8) Chrome/130';
const iphone = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1';
const instagram = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 Instagram 350.0';
const settle = async () => { for (let i = 0; i < 30; i++) await new Promise(resolve => setImmediate(resolve)); };

// ---- DOM: um objeto por id do index.html, com o `hidden` de lá ----
function element(id, tag, hidden) {
  return {
    id, tagName: tag, hidden, textContent: '', value: '', className: '', disabled: false, href: undefined,
    dataset: {}, attributes: {}, children: [], listeners: {},
    setAttribute(name, value) { this.attributes[name] = String(value); },
    getAttribute(name) { return this.attributes[name]; },
    addEventListener(event, callback) { (this.listeners[event] ||= []).push(callback); },
    appendChild(child) { this.children.push(child); return child; },
    removeChild(child) { this.children = this.children.filter(node => node !== child); },
    get firstChild() { return this.children[0] || null; },
    focus() {},
    fire(event, extra = {}) { for (const callback of this.listeners[event] || []) callback({ preventDefault() {}, ...extra }); },
  };
}
function dom() {
  const elements = {};
  for (const match of flowHtml.matchAll(/<(\w+)([^>]*?)\sid="([^"]+)"([^>]*)>/g)) {
    elements[match[3]] = element(match[3], match[1], /\shidden(\s|$|>)/.test(match[2] + ' ' + match[4] + ' '));
  }
  return {
    elements,
    document: {
      getElementById(id) {
        if (!elements[id]) throw new Error('id fora do index.html: ' + id);
        return elements[id];
      },
      createElement: tag => element(null, tag, false),
      activeElement: null,
    },
  };
}
const visible = page => ['screen-loading', 'screen-auth', 'screen-phone', 'screen-result', 'screen-message']
  .filter(id => !page.el(id).hidden);

// ---- Firebase falso ----
function fakeUser({ uid = 'uid-1', displayName = 'Bruna Lima' } = {}) {
  return {
    uid, displayName, refreshed: 0,
    getIdToken(force) { if (force) this.refreshed += 1; return Promise.resolve('token-' + uid); },
    updateProfile(profile) { this.displayName = profile.displayName; return Promise.resolve(); },
  };
}
function fakeFirebase({ user = null, popup, redirect } = {}) {
  const observers = [];
  const auth = {
    currentUser: user, calls: [],
    onAuthStateChanged(callback) { observers.push(callback); Promise.resolve().then(() => callback(auth.currentUser)); },
    getRedirectResult: () => (redirect ? redirect() : Promise.resolve({ user: null })),
    signInWithPopup(provider) {
      auth.calls.push(['popup', provider.params]);
      auth.providers.push(provider);
      return popup ? popup(provider) : Promise.reject({ code: 'auth/popup-closed-by-user' });
    },
    providers: [],
    signInWithRedirect() { auth.calls.push(['redirect']); return new Promise(() => {}); },
    createUserWithEmailAndPassword(email, password) {
      auth.calls.push(['create', email, password]);
      if (email === 'ja@saqz.test') return Promise.reject({ code: 'auth/email-already-in-use' });
      return signIn(fakeUser({ uid: 'uid-new', displayName: null }));
    },
    signInWithEmailAndPassword(email, password) { auth.calls.push(['login', email, password]); return signIn(fakeUser()); },
    signOut() { auth.calls.push(['signOut']); set(null); return Promise.resolve(); },
    useEmulator() {},
  };
  function set(next) { auth.currentUser = next; observers.forEach(callback => callback(next)); }
  function signIn(next) { set(next); return Promise.resolve({ user: next }); }
  function GoogleAuthProvider() { this.providerId = 'google.com'; this.setCustomParameters = params => { this.params = params; }; }
  function OAuthProvider(id) {
    this.providerId = id;
    this.scopes = [];
    this.addScope = scope => { this.scopes.push(scope); };
    this.setCustomParameters = params => { this.params = params; };
  }
  const firebase = { initializeApp(options) { firebase.options = options; }, auth: Object.assign(() => auth, { GoogleAuthProvider, OAuthProvider }) };
  return { firebase, auth, signIn };
}

// ---- API falsa: `routes(method, path, body)` devolve [status, corpo] ----
function session(phoneRequired, extra = {}) {
  return { user: { id: ME, displayName: 'Bruna Lima', phoneRequired, ...extra }, memberships: [], planOwner: false };
}
const preview = {
  groupName: 'Vôlei de quinta', city: 'São Paulo', memberCount: 12, regularSlots: [], inviterName: 'Ana Souza',
  entryRequiresApproval: false, expiresAt: null, nextGame: { startsAt: '2026-12-03T12:00:00Z', venueName: 'Arena Central', court: null },
};
const game = {
  id: GAME, groupId: GROUP, title: 'Vôlei', venue: { name: 'Arena Central', court: 'Quadra 2' },
  localDate: '2026-12-03', localTime: '20:00:00', zoneId: 'America/Sao_Paulo', capacity: 12,
};
const detail = (confirmedCount, extra = {}) => ({ confirmedCount, capacity: 12, waitlistCount: 0, declinedCount: 1, availableSpots: 12 - confirmedCount, ...extra });
const mutation = (status, extra = {}) => [200, {
  attendance: { memberId: ME, status, waitlistPosition: null, version: 2, ...extra }, audit: null, promotedCount: 0,
  detail: detail(status === 'CONFIRMED' ? 5 : 4),
}];
const roster = [200, { confirmed: [
  { memberId: 'a', displayName: 'Carlos Mendes', guestSeq: 0 },
  { memberId: 'b', displayName: 'Diego Rocha', guestSeq: 0 },
  { memberId: 'c', displayName: 'Fernanda Alves', guestSeq: 0 },
  { memberId: 'd', displayName: 'Amigo do Diego', guestSeq: 1, hostDisplayName: 'Diego Rocha' },
  { memberId: ME, displayName: 'Bruna Lima', guestSeq: 0 },
], waitlisted: [] }];

function standard(overrides = {}) {
  let member = overrides.member ?? false;
  return (method, url, body) => {
    const key = method + ' ' + url;
    if (overrides[key]) return typeof overrides[key] === 'function' ? overrides[key](body) : overrides[key];
    if (key === 'POST /api/invites/preview') return [200, preview];
    if (key === 'PUT /api/session') return [200, session(true)];
    if (key === 'PATCH /api/session/profile') return [200, session(false, { phone: body.phone })];
    if (key === 'POST /api/attendance-links/resolve') {
      return member ? [200, { groupId: GROUP, gameId: GAME }] : [404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED' }];
    }
    if (key === 'POST /api/invites/redeem') { member = true; return [200, { status: 'JOINED', groupId: GROUP, role: 'ATHLETE' }]; }
    if (key === `PUT /api/groups/${GROUP}/games/${GAME}/attendance`) return mutation(body.intent === 'DECLINE' ? 'DECLINED' : 'CONFIRMED');
    if (key === `GET /api/groups/${GROUP}/games/${GAME}`) return [200, game];
    if (key === `GET /api/groups/${GROUP}/games/${GAME}/attendance/roster`) return roster;
    if (key === `POST /api/email-verification/request`) return [202, null];
    throw new Error('rota inesperada: ' + key);
  };
}

function open({ decline = false, user = null, popup, redirect, routes = standard(), userAgent = android, hash = '', storage = {}, session: sessionStore = {}, firebase: withFirebase = true, emulator } = {}) {
  const { elements, document } = dom();
  const fake = fakeFirebase({ user, popup, redirect });
  const requests = [];
  const location = { pathname: '/attendance/' + code, search: decline ? '?saqz_intent=decline' : '', hash };
  const history = { replaceState(state, title, url) { location.hash = url.includes('#') ? url.slice(url.indexOf('#')) : ''; this.url = url; } };
  let fellBack = 0;
  let ids = 0;
  const context = {
    document, location, history, navigator: { userAgent }, console: { warn() {} },
    crypto: { randomUUID: () => `00000000-0000-4000-8000-${String(++ids).padStart(12, '0')}` },
    localStorage: {
      getItem: key => (key in storage ? storage[key] : null),
      setItem: (key, value) => { storage[key] = String(value); },
      removeItem: key => { delete storage[key]; },
    },
    sessionStorage: {
      getItem: key => (key in sessionStore ? sessionStore[key] : null),
      setItem: (key, value) => { sessionStore[key] = String(value); },
      removeItem: key => { delete sessionStore[key]; },
    },
    scrollTo() {},
    fetch(url, options) {
      assert.ok(url.startsWith(API + '/'), url);
      const pathname = url.slice(API.length);
      const body = options.body === undefined ? undefined : JSON.parse(options.body);
      requests.push({ method: options.method, path: pathname, body, auth: options.headers.Authorization });
      const [status, data] = routes(options.method, pathname, body);
      return Promise.resolve({ ok: status >= 200 && status < 300, status, json: () => (data == null ? Promise.reject(new Error('vazio')) : Promise.resolve(data)) });
    },
    SAQZ_LINKS_CONFIG: { apiKey: 'k', authDomain: 'saqz.app', projectId: 'saquz-app', appId: 'app', apiBaseUrl: API + '/', authEmulatorUrl: emulator },
    SAQZ_ATTENDANCE: { code, decline, openApp: 'saqz:///attendance/' + code, fallback: () => { fellBack += 1; } },
  };
  if (withFirebase) context.firebase = fake.firebase;
  context.window = context;
  vm.runInNewContext(source, context);
  const page = {
    elements, requests, location, history, storage, sessionStore, auth: fake.auth, signIn: fake.signIn, context,
    el: id => elements[id],
    text: id => elements[id].textContent,
    fellBack: () => fellBack,
    paths: () => requests.map(request => request.method + ' ' + request.path),
    async phone(value) {
      elements.phone.value = value;
      elements['phone-form'].fire('submit');
      await settle();
    },
  };
  return page;
}

test('quem chega pelo Vou sem conta entra com o Google, informa o WhatsApp e cai confirmado sem tocar de novo', async () => {
  const page = open({ popup: () => page.signIn(fakeUser()) });
  await settle();
  assert.deepEqual(visible(page), ['screen-auth']);
  assert.equal(page.text('hero-kicker'), 'Convite para o grupo');
  assert.equal(page.text('hero-group'), 'Vôlei de quinta');
  assert.equal(page.text('hero-inviter'), 'Ana Souza convidou você.');
  assert.equal(page.text('hero-chip-text'), 'Você tocou em Vou');
  assert.match(page.text('hero-when-text'), /^Quinta, 3\/12 às \d\d:00$/);
  assert.equal(page.text('hero-where-text'), 'Arena Central · São Paulo');
  assert.equal(page.text('auth-title'), 'Entre para garantir sua vaga');
  assert.equal(page.text('auth-lead'), 'Só na primeira vez e sem baixar nada. Depois, um toque no WhatsApp responde cada lista, ' +
    'e seus jogos ficam no seu histórico.');
  // O cadastro continua obrigatório, com as três portas: Google, Apple e e-mail.
  for (const id of ['google', 'apple', 'email-open']) assert.equal(page.el(id).hidden, false, id);
  assert.equal(page.el('open-app').href, 'saqz:///attendance/' + code);
  assert.equal(page.requests[0].auth, undefined, 'a prévia do convite sai sem token');
  assert.deepEqual(JSON.parse(page.storage.saqz_presenca).code, code);

  page.el('google').fire('click');
  await settle();
  assert.equal(JSON.stringify(page.auth.calls[0]), JSON.stringify(['popup', { prompt: 'select_account' }]));
  assert.deepEqual(visible(page), ['screen-phone']);
  assert.match(page.text('phone-note-text'), /^Sua vaga no jogo de quinta, 3\/12 fica confirmada assim que você continuar\.$/);
  assert.equal(page.text('phone-submit'), 'Confirmar minha vaga');
  assert.equal(page.el('phone-name-field').hidden, true);

  await page.phone('(11) 98765-4321');
  assert.deepEqual(page.paths(), [
    'POST /api/invites/preview',
    'PUT /api/session',
    'PATCH /api/session/profile',
    'POST /api/attendance-links/resolve',
    'POST /api/invites/redeem',
    'POST /api/attendance-links/resolve',
    `PUT /api/groups/${GROUP}/games/${GAME}/attendance`,
    `GET /api/groups/${GROUP}/games/${GAME}`,
    `GET /api/groups/${GROUP}/games/${GAME}/attendance/roster`,
  ]);
  assert.deepEqual(page.requests[2].body, { phone: '11987654321' });
  assert.deepEqual(page.requests[4].body, { code });
  assert.equal(page.requests[6].body.intent, 'CONFIRM');
  assert.match(page.requests[6].body.requestId, /^[0-9a-f-]{36}$/);
  assert.ok(page.requests.slice(1).every(request => request.auth === 'Bearer token-uid-1'));

  assert.deepEqual(visible(page), ['screen-result']);
  assert.equal(page.el('result-icon').className, 'status-icon ok');
  assert.equal(page.text('result-title'), 'Sua vaga está confirmada');
  assert.equal(page.text('result-text'), 'Seu nome já está na lista do Vôlei de quinta.');
  assert.equal(page.text('game-badge'), 'Você vai');
  assert.equal(page.text('game-date'), 'Quinta, 3/12');
  assert.equal(page.text('game-time-text'), '20:00');
  assert.equal(page.text('game-venue-text'), 'Arena Central · Quadra 2');
  assert.equal(page.el('game-counts').hidden, false);
  assert.equal(page.text('count-going'), '5');
  assert.equal(page.text('count-capacity'), '/12');
  assert.equal(page.text('count-out'), '1');
  assert.equal(page.text('result-action'), 'Não vou mais');
  assert.equal(page.el('result-note').hidden, false);
  // Vaga confirmada: o convite para criar o próprio grupo aparece no pé, como link (sem botão).
  assert.equal(page.el('own-group').hidden, false);
  assert.match(flowHtml, /<p id="own-group" class="own-group" hidden>[^<]*<a href="https:\/\/saqz\.app\/criar\/\?utm_source=links[^"]*"[^>]*>Crie o seu grupo<\/a><\/p>/);
  // Lista: 4 primeiros, o convidado com quem trouxe, e "Ver os 5 que vão" abre o resto com o "Você".
  assert.equal(page.el('roster').hidden, false);
  assert.equal(page.el('roster-list').children.length, 4);
  assert.equal(page.el('roster-list').children[0].children[0].textContent, 'CM');
  assert.equal(page.el('roster-list').children[3].children[1].children[0].textContent, 'Convidado de Diego Rocha');
  assert.equal(page.text('roster-more'), 'Ver os 5 que vão');
  page.el('roster-more').fire('click');
  const mine = page.el('roster-list').children[4];
  assert.equal(mine.children[2].textContent, 'Você');
  assert.equal(page.text('roster-more'), 'Mostrar menos');
  // Recarregar não grava de novo; o código guardado sai do navegador.
  assert.equal(page.location.hash, '#respondido');
  assert.equal(page.storage.saqz_presenca, undefined);
});

test('quem já tem conta e telefone pula direto para a gravação', async () => {
  const page = open({ user: fakeUser(), routes: standard({ member: true, 'PUT /api/session': [200, session(false)] }) });
  await settle();
  assert.deepEqual(page.paths().filter(item => !item.startsWith('GET ')), [
    'POST /api/invites/preview',
    'PUT /api/session',
    'POST /api/attendance-links/resolve',
    `PUT /api/groups/${GROUP}/games/${GAME}/attendance`,
  ]);
  assert.deepEqual(visible(page), ['screen-result']);
  assert.equal(page.text('result-title'), 'Sua vaga está confirmada');
  assert.equal(page.el('phone-name-field').hidden, true);
});

test('quem já organiza (dono de plano ou admin de grupo) não recebe a sugestão de criar grupo', async () => {
  for (const extra of [{ planOwner: true }, { memberships: [{ groupId: 'outro', groupName: 'Meu vôlei', role: 'ADMIN' }] }]) {
    const page = open({ user: fakeUser(), routes: standard({ member: true, 'PUT /api/session': [200, { ...session(false), ...extra }] }) });
    await settle();
    assert.equal(page.text('result-title'), 'Sua vaga está confirmada');
    assert.equal(page.el('own-group').hidden, true, JSON.stringify(extra));
  }
  const athlete = open({ user: fakeUser(), routes: standard({ member: true,
    'PUT /api/session': [200, { ...session(false), memberships: [{ groupId: GROUP, groupName: 'Vôlei de quinta', role: 'ATHLETE' }] }] }) });
  await settle();
  assert.equal(athlete.el('own-group').hidden, false);
});

test('primeiro acesso sem nome na conta: a mesma tela pede só nome e WhatsApp, e nada além disso', async () => {
  const page = open({ popup: () => page.signIn(fakeUser({ displayName: null })),
    routes: standard({ 'PUT /api/session': [200, session(true, { displayName: null })],
      'PATCH /api/session/profile': body => [200, session(false, { displayName: body.displayName, phone: body.phone })] }) });
  await settle();
  page.el('google').fire('click');
  await settle();
  assert.deepEqual(visible(page), ['screen-phone']);
  assert.equal(page.el('phone-name-field').hidden, false);
  const phoneScreen = flowHtml.slice(flowHtml.indexOf('<section id="screen-phone"'), flowHtml.indexOf('<section id="screen-result"'));
  assert.deepEqual([...phoneScreen.matchAll(/<input id="([^"]+)"/g)].map(match => match[1]), ['phone-name', 'phone']);
  assert.doesNotMatch(phoneScreen, /Passo \d/, 'sem barra de passos');
  page.el('phone-name').value = 'Bruna';
  await page.phone('(11) 98765-4321');
  assert.deepEqual(page.requests.find(request => request.path === '/api/session/profile').body, { phone: '11987654321', displayName: 'Bruna' });
  assert.deepEqual(visible(page), ['screen-result']);
  assert.equal(page.text('result-title'), 'Sua vaga está confirmada');
});

test('o Não vou grava a recusa, e "Mudei de ideia, vou" confirma com outro requestId', async () => {
  const page = open({ decline: true, user: fakeUser(), routes: standard({ member: true }) });
  await settle();
  assert.deepEqual(visible(page), ['screen-phone']);
  assert.match(page.text('phone-note-text'), /^Avisamos que você não vai ao jogo de quinta, 3\/12 assim que você continuar\.$/);
  assert.equal(page.text('phone-submit'), 'Continuar');
  await page.phone('11 3333-4444');
  assert.deepEqual(page.requests.find(request => request.path === '/api/session/profile').body, { phone: '1133334444' });
  const declined = page.requests.find(request => request.method === 'PUT' && request.path.endsWith('/attendance'));
  assert.equal(declined.body.intent, 'DECLINE');
  assert.equal(page.el('result-icon').className, 'status-icon out');
  assert.equal(page.text('result-title'), 'Resposta registrada');
  assert.equal(page.text('result-text'), 'Você avisou que não vai a este jogo do Vôlei de quinta.');
  assert.equal(page.text('game-badge'), 'Você não vai');
  assert.equal(page.text('result-action'), 'Mudei de ideia, vou');
  assert.equal(page.el('own-group').hidden, true, 'quem avisou que não vai não recebe a sugestão');

  page.el('result-action').fire('click');
  await settle();
  const answers = page.requests.filter(request => request.method === 'PUT' && request.path.endsWith('/attendance'));
  assert.equal(answers.length, 2);
  assert.equal(answers[1].body.intent, 'CONFIRM');
  assert.notEqual(answers[1].body.requestId, answers[0].body.requestId);
  assert.equal(page.text('result-title'), 'Sua vaga está confirmada');
  assert.equal(page.text('result-action'), 'Não vou mais');
  assert.equal(page.el('own-group').hidden, false);
});

test('o telefone promete a vaga como no canvas; o resultado diz confirmada no CONFIRMED e espera só no WAITLISTED', async () => {
  const answer = `PUT /api/groups/${GROUP}/games/${GAME}/attendance`;
  const note = /^Sua vaga no jogo de quinta, 3\/12 fica confirmada assim que você continuar\.$/;
  // Grupo do onboarding da web (prioridade dos mensalistas desligada): o Vou do avulso confirma direto.
  const confirmed = open({ user: fakeUser(), routes: standard({ member: true }) });
  await settle();
  assert.match(confirmed.text('phone-note-text'), note);
  await confirmed.phone('(11) 98765-4321');
  assert.equal(confirmed.el('result-icon').className, 'status-icon ok');
  assert.equal(confirmed.text('result-title'), 'Sua vaga está confirmada');
  assert.equal(confirmed.text('result-text'), 'Seu nome já está na lista do Vôlei de quinta.');
  assert.equal(confirmed.text('game-badge'), 'Você vai');

  // Grupo do app com a prioridade ligada: o backend devolve espera e a tela diz a espera, não "confirmada".
  const priority = [200, { ...mutation('WAITLISTED', { waitlistPosition: 2 })[1], detail: detail(3, { waitlistCount: 2 }) }];
  const waiting = open({ user: fakeUser(), routes: standard({ member: true, [answer]: priority }) });
  await settle();
  assert.match(waiting.text('phone-note-text'), note);
  await waiting.phone('(11) 98765-4321');
  assert.equal(waiting.el('result-icon').className, 'status-icon wait');
  assert.equal(waiting.text('result-title'), 'Você está na lista de espera');
  assert.equal(waiting.text('result-text'), 'Você é o 2º da espera do Vôlei de quinta. Se ganhar uma vaga, seu nome entra na lista.');
  assert.equal(waiting.text('game-badge'), 'Na espera');
  assert.equal(waiting.el('own-group').hidden, true, 'na espera a sugestão não aparece');
  assert.doesNotMatch(waiting.text('result-title') + waiting.text('result-text'), /confirmad/);
});

test('espera: jogo lotado diz que as vagas acabaram; com vaga sobrando (prioridade de mensalista) não', async () => {
  const answer = `PUT /api/groups/${GROUP}/games/${GAME}/attendance`;
  const full = [200, { ...mutation('WAITLISTED', { waitlistPosition: 3 })[1], detail: detail(12, { waitlistCount: 3 }) }];
  const page = open({ user: fakeUser(), routes: standard({ member: true, 'PUT /api/session': [200, session(false)], [answer]: full }) });
  await settle();
  assert.equal(page.el('result-icon').className, 'status-icon wait');
  assert.equal(page.text('result-title'), 'Você está na lista de espera');
  assert.equal(page.text('result-text'), 'As vagas acabaram. Você é o 3º da espera do Vôlei de quinta.');
  assert.equal(page.text('game-badge'), 'Na espera');
  assert.equal(page.text('result-action'), 'Sair da espera');

  const priority = [200, { ...mutation('WAITLISTED', { waitlistPosition: 1 })[1], detail: detail(0, { waitlistCount: 1 }) }];
  const early = open({ user: fakeUser(), routes: standard({ member: true, 'PUT /api/session': [200, session(false)], [answer]: priority }) });
  await settle();
  assert.equal(early.text('result-text'), 'Você é o 1º da espera do Vôlei de quinta. Se ganhar uma vaga, seu nome entra na lista.');
});

test('grupo que aprova entradas: a pessoa vira pedido, sem erro, e "Já fui aprovado" confirma depois', async () => {
  let approved = false;
  const routes = standard({
    'PUT /api/session': [200, session(false)],
    'POST /api/invites/redeem': [200, { status: 'PENDING', groupId: GROUP, role: null }],
    'POST /api/invites/preview': [200, { ...preview, entryRequiresApproval: true, nextGame: { ...preview.nextGame, venueName: 'Local após a aprovação' } }],
    'POST /api/attendance-links/resolve': () => (approved ? [200, { groupId: GROUP, gameId: GAME }] : [404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED' }]),
    [`GET /api/groups/${GROUP}/games/${GAME}/attendance`]: [200, { ...detail(4), ownAttendance: null }],
  });
  const page = open({ user: fakeUser(), routes });
  await settle();
  assert.deepEqual(visible(page), ['screen-result']);
  assert.equal(page.el('result-icon').className, 'status-icon pending');
  assert.equal(page.text('result-title'), 'Pedido enviado');
  assert.equal(page.text('result-text'),
    'Quem organiza o Vôlei de quinta precisa aprovar sua entrada. Assim que aprovarem, toque em Já fui aprovado para confirmar sua vaga.');
  assert.equal(page.text('game-badge'), 'Aguardando aprovação');
  assert.equal(page.text('game-venue-text'), 'Local após a aprovação');
  assert.equal(page.el('game-counts').hidden, true);
  assert.equal(page.el('roster').hidden, true);
  assert.equal(page.el('result-note').hidden, true);
  assert.equal(page.el('own-group').hidden, true);
  assert.equal(page.text('result-action'), 'Já fui aprovado');
  assert.ok(!page.paths().some(item => item.endsWith('/attendance')), 'nada é gravado antes da aprovação');
  assert.equal(page.location.hash, '#pedido', 'recarregar não refaz o pedido');

  page.el('result-action').fire('click');
  await settle();
  assert.equal(page.text('result-title'), 'Pedido ainda em análise');
  assert.equal(page.paths().filter(item => item === 'POST /api/invites/redeem').length, 1);

  approved = true;
  page.el('result-action').fire('click');
  await settle();
  assert.ok(page.paths().includes(`GET /api/groups/${GROUP}/games/${GAME}/attendance`));
  assert.equal(page.requests.filter(request => request.method === 'PUT' && request.path.endsWith('/attendance'))[0].body.intent, 'CONFIRM');
  assert.equal(page.text('result-title'), 'Sua vaga está confirmada');
});

test('página recarregada depois da resposta mostra a resposta sem gravar de novo', async () => {
  const routes = standard({ member: true, 'PUT /api/session': [200, session(false)],
    [`GET /api/groups/${GROUP}/games/${GAME}/attendance`]: [200, { ...detail(4), ownAttendance: { memberId: ME, status: 'DECLINED', version: 3 } }] });
  const page = open({ user: fakeUser(), routes, hash: '#respondido' });
  await settle();
  assert.ok(!page.requests.some(request => request.method === 'PUT' && request.path.endsWith('/attendance')));
  assert.equal(page.text('result-title'), 'Resposta registrada');
  assert.equal(page.text('count-going'), '4');
});

test('recarregar mostra o pedido sem pedir de novo; outra conta fora do grupo entra pelo código', async () => {
  const stranger = [404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED' }];
  const requested = open({ user: fakeUser(), hash: '#pedido', routes: standard({ 'PUT /api/session': [200, session(false)], 'POST /api/attendance-links/resolve': stranger }) });
  await settle();
  assert.equal(requested.text('result-title'), 'Pedido ainda em análise');
  assert.ok(!requested.paths().includes('POST /api/invites/redeem'));

  const other = open({ user: fakeUser({ uid: 'uid-2' }), hash: '#respondido', routes: standard({ 'PUT /api/session': [200, session(false)] }) });
  await settle();
  assert.ok(other.paths().includes('POST /api/invites/redeem'));
  assert.equal(other.text('result-title'), 'Sua vaga está confirmada');
});

test('jogo cancelado, começado ou link morto mostram o motivo, sem entrar no grupo', async () => {
  for (const [reason, title] of [['GAME_CANCELLED', 'Este jogo foi cancelado'], ['GAME_STARTED', 'Este jogo já começou'], [undefined, 'Este link não vale mais']]) {
    const routes = standard({
      'PUT /api/session': [200, session(false)],
      'POST /api/attendance-links/resolve': [404, { code: 'ATTENDANCE_LINK_INVALID_OR_EXPIRED', reason }],
      'POST /api/invites/redeem': [404, { code: 'INVITE_INVALID_OR_EXPIRED' }],
    });
    const page = open({ user: fakeUser(), routes });
    await settle();
    assert.deepEqual(visible(page), ['screen-message'], String(reason));
    assert.equal(page.text('message-title'), title);
    assert.equal(page.paths().includes('POST /api/invites/redeem'), reason === undefined);
    assert.equal(page.el('message-retry').hidden, true);
    assert.equal(page.el('message-logout').hidden, false);
  }
});

test('lista pausada, fechada ou rede fora: avisos claros, e "Tentar de novo" repete o mesmo requestId', async () => {
  const answer = `PUT /api/groups/${GROUP}/games/${GAME}/attendance`;
  const paused = open({ user: fakeUser(), routes: standard({ member: true, 'PUT /api/session': [200, session(false)], [answer]: [403, { code: 'SUBSCRIPTION_REQUIRED' }] }) });
  await settle();
  assert.equal(paused.text('message-title'), 'A lista deste grupo está pausada');
  const frozen = open({ user: fakeUser(), routes: standard({ member: true, 'PUT /api/session': [200, session(false)], [answer]: [409, { code: 'ATTENDANCE_FROZEN' }] }) });
  await settle();
  assert.equal(frozen.text('message-title'), 'A lista deste jogo fechou');

  let fail = true;
  const flaky = open({ user: fakeUser(), routes: standard({ member: true, 'PUT /api/session': [200, session(false)],
    [answer]: body => (fail ? [503, null] : mutation(body.intent === 'DECLINE' ? 'DECLINED' : 'CONFIRMED')) }) });
  await settle();
  assert.equal(flaky.text('message-title'), 'Não deu para responder agora');
  assert.equal(flaky.el('message-retry').hidden, false);
  fail = false;
  flaky.el('message-retry').fire('click');
  await settle();
  const answers = flaky.requests.filter(request => request.method === 'PUT' && request.path.endsWith('/attendance'));
  assert.equal(answers.length, 2);
  assert.equal(answers[1].body.requestId, answers[0].body.requestId);
  assert.equal(flaky.text('result-title'), 'Sua vaga está confirmada');
});

test('no navegador do Instagram o e-mail vira o botão principal, e a conta por e-mail leva o nome e a confirmação', async () => {
  const page = open({ userAgent: instagram, routes: standard({ member: true }) });
  await settle();
  assert.equal(page.el('auth-actions').className, 'actions in-app');
  assert.equal(page.el('email-open').className, 'btn btn-primary');
  assert.equal(page.el('google').className, 'btn btn-outline btn-google');
  assert.match(page.text('google-hint'), /Google pode não abrir/);

  page.el('email-open').fire('click');
  assert.equal(page.el('email-form').hidden, false);
  assert.equal(page.el('email-open').hidden, true);
  page.el('name').value = 'Bruna Lima';
  page.el('email').value = 'bruna@saqz.test';
  page.el('password').value = '1234567';
  page.el('email-form').fire('submit');
  assert.equal(page.text('auth-error'), 'A senha precisa de pelo menos 8 caracteres.');
  assert.equal(page.auth.calls.length, 0);
  page.el('password').value = '12345678';
  page.el('email-form').fire('submit');
  await settle();
  assert.deepEqual(page.auth.calls[0], ['create', 'bruna@saqz.test', '12345678']);
  const user = page.auth.currentUser;
  assert.equal(user.displayName, 'Bruna Lima');
  assert.equal(user.refreshed, 1, 'o token com o nome sai antes da sessão');
  assert.deepEqual(page.paths().slice(1, 3), ['PUT /api/session', 'POST /api/email-verification/request']);
  assert.deepEqual(visible(page), ['screen-phone']);
});

test('e-mail que já tem conta troca para "Já tenho conta"', async () => {
  const page = open();
  await settle();
  page.el('email-open').fire('click');
  page.el('name').value = 'Bruna';
  page.el('email').value = 'ja@saqz.test';
  page.el('password').value = '12345678';
  page.el('email-form').fire('submit');
  await settle();
  assert.equal(page.text('auth-error'), 'Este e-mail já tem conta no Saqz. Entre com a sua senha.');
  assert.equal(page.el('login-tab').attributes['aria-pressed'], 'true');
  assert.equal(page.el('name-field').hidden, true);
  assert.equal(page.text('email-submit'), 'Entrar e continuar');
  assert.equal(page.el('auth-error').hidden, false);
});

test('janela do Google bloqueada: o redirecionamento leva o código guardado no navegador', async () => {
  const page = open({ decline: true, popup: () => Promise.reject({ code: 'auth/popup-blocked' }) });
  await settle();
  delete page.storage.saqz_presenca;
  page.el('google').fire('click');
  await settle();
  assert.deepEqual(page.auth.calls.map(call => call[0]), ['popup', 'redirect']);
  assert.deepEqual(JSON.parse(page.storage.saqz_presenca), { code, decline: true, at: JSON.parse(page.storage.saqz_presenca).at });
  assert.equal(page.el('google').disabled, true, 'os botões esperam a volta do Google');

  const closed = open({ popup: () => Promise.reject({ code: 'auth/popup-closed-by-user' }) });
  await settle();
  closed.el('google').fire('click');
  await settle();
  assert.equal(closed.el('auth-error').hidden, true);
  assert.equal(closed.el('google').disabled, false);
});

test('sessão vencida volta para a entrada com aviso', async () => {
  const page = open({ user: fakeUser(), routes: standard({ 'PUT /api/session': [401, { code: 'AUTHENTICATION_REQUIRED' }] }) });
  await settle();
  assert.deepEqual(page.auth.calls.map(call => call[0]), ['signOut']);
  assert.deepEqual(visible(page), ['screen-auth']);
  assert.equal(page.text('auth-error'), 'Sua sessão expirou. Entre de novo para continuar.');
});

test('telefone inválido fica na tela com o motivo', async () => {
  const page = open({ user: fakeUser(), routes: standard({ 'PATCH /api/session/profile': [400, { code: 'VALIDATION_FAILED' }] }) });
  await settle();
  await page.phone('1199');
  assert.equal(page.text('phone-error'), 'Informe o WhatsApp com DDD, só os números.');
  assert.ok(!page.paths().includes('PATCH /api/session/profile'));
  await page.phone('(11) 98765-4321');
  assert.equal(page.text('phone-error'), 'Confira o número: DDD e os 8 ou 9 dígitos, sem o +55.');
  assert.deepEqual(visible(page), ['screen-phone']);
});

test('máscara do WhatsApp: só DDD e número, sem o +55', async () => {
  const page = open({ user: fakeUser() });
  await settle();
  for (const [typed, shown] of [['11987654321', '(11) 98765-4321'], ['+55 11 98765-4321', '(11) 98765-4321'], ['1133334444', '(11) 3333-4444'], ['11', '(11']]) {
    page.el('phone').value = typed;
    page.el('phone').fire('input', { inputType: 'insertText' });
    assert.equal(page.el('phone').value, shown, typed);
  }
});

test('sem o Firebase ou com código inválido, a página volta ao caminho da loja', () => {
  assert.equal(open({ firebase: false }).fellBack(), 1);
  const { document } = dom();
  let fellBack = 0;
  vm.runInNewContext(source, {
    document, firebase: fakeFirebase().firebase, fetch() {}, location: { hash: '' },
    SAQZ_ATTENDANCE: { code: 'curto', fallback: () => { fellBack += 1; } },
    get window() { return this; },
  });
  assert.equal(fellBack, 1);
});

test('todo id que o fluxo usa existe no index.html e as telas começam carregando', () => {
  const used = new Set([...source.matchAll(/\$\("([a-z-]+)"\)/g)].map(match => match[1]));
  const { elements } = dom();
  for (const id of used) assert.ok(elements[id], id);
  assert.equal(elements['screen-loading'].hidden, false);
  for (const id of ['screen-auth', 'screen-phone', 'screen-result', 'screen-message']) assert.equal(elements[id].hidden, true, id);
});

// Celular x computador (canvas "Convite no computador"): as mesmas telas; o CSS lê a tela atual em data-screen.
test('a tela atual vai em data-screen e o hero do convite fica disponível para o CSS', async () => {
  const page = open({ user: fakeUser(), routes: standard({ member: true }) });
  assert.equal(page.el('hero').hidden, false);
  assert.equal(page.el('flow').attributes['data-screen'], undefined);
  await settle();
  assert.equal(page.el('flow').attributes['data-screen'], 'phone');
  await page.phone('(11) 98765-4321');
  assert.equal(page.el('flow').attributes['data-screen'], 'result');
  const guest = open();
  await settle();
  assert.equal(guest.el('flow').attributes['data-screen'], 'auth');
});

test('o celular não muda: as colunas do computador só entram por min-width', () => {
  const css = fs.readFileSync(path.resolve(__dirname, '../assets/presenca.css'), 'utf8').replace(/\/\*[\s\S]*?\*\//g, '');
  assert.doesNotMatch(css, /@media[^{]*max-width/, 'sem max-width: o celular é a base');
  const blocks = [];
  let outside = css;
  for (const match of css.matchAll(/@media\s*\(min-width:(\d+)px\)\s*\{/g)) {
    let depth = 1;
    let index = match.index + match[0].length;
    while (depth && index < css.length) { depth += css[index] === '{' ? 1 : css[index] === '}' ? -1 : 0; index += 1; }
    blocks.push({ width: Number(match[1]), body: css.slice(match.index, index) });
    outside = outside.replace(css.slice(match.index, index), '');
  }
  assert.deepEqual(blocks.map(block => block.width), [600, 880]);
  assert.doesNotMatch(outside, /\.flow-main\s*\{[^}]*display:grid/, 'duas colunas fora do computador');
  assert.match(blocks[1].body, /\.flow-main\s*\{[^}]*display:grid; grid-template-columns:repeat\(2/);
  assert.match(outside, /\.flow:not\(\[data-screen="auth"\]\) #hero \{ display:none; \}/, 'no celular o hero só abre a entrada');
  assert.match(outside, /\.flow \{[^}]*width:min\(480px,100%\)/, 'a coluna do celular continua com 480 px no máximo');
});


test('quem criou a conta com a Apple (no app) entra com a Apple: apple.com com e-mail e nome, e segue igual ao Google', async () => {
  const page = open({ popup: () => page.signIn(fakeUser({ displayName: 'Bruno Almeida' })) });
  await settle();
  // O botão segue a marca da Apple: preto (btn-apple), com o logo e "Continuar com a Apple", logo depois do Google.
  assert.match(flowHtml, /<p id="google-hint" class="hint">[^<]*<\/p>\s*<!--[^>]*-->\s*<button id="apple" class="btn btn-apple" type="button"><svg[^>]*viewBox="0 0 24 24"[^>]*><path[^>]*\/><\/svg>Continuar com a Apple<\/button>/);
  page.el('apple').fire('click');
  await settle();
  const provider = page.auth.providers[0];
  assert.equal(provider.providerId, 'apple.com');
  assert.equal(JSON.stringify(provider.scopes), '["email","name"]');
  assert.equal(JSON.stringify(provider.params), '{"locale":"pt_BR"}');
  assert.ok(page.paths().includes('PUT /api/session'), 'a conta segue para a sessão como no Google');
});

test('no iPhone a Apple vem primeiro e o Google fica em contorno; no Instagram o e-mail continua o principal', async () => {
  const iPhone = open({ userAgent: iphone });
  await settle();
  assert.equal(iPhone.el('auth-actions').className, 'actions apple-first');
  assert.equal(iPhone.el('google').className, 'btn btn-outline btn-google');
  const insta = open({ userAgent: instagram });
  await settle();
  assert.equal(insta.el('auth-actions').className, 'actions in-app');
  assert.equal(insta.el('email-open').className, 'btn btn-primary');
  const pixel = open();
  await settle();
  assert.notEqual(pixel.el('auth-actions').className, 'actions apple-first', 'no Android o Google segue o principal');
  assert.notEqual(pixel.el('google').className, 'btn btn-outline btn-google');
});

test('e-mail que já tem conta por outro caminho: o aviso diz para entrar como da primeira vez', async () => {
  for (const button of ['apple', 'google']) {
    const page = open({ popup: () => Promise.reject({ code: 'auth/account-exists-with-different-credential' }) });
    await settle();
    page.el(button).fire('click');
    await settle();
    assert.equal(page.text('auth-error'), 'Este e-mail já tem conta no Saqz por outro caminho. Entre como entrou da primeira vez: com o Google, com a Apple ou com o e-mail e a senha.', button);
    assert.equal(page.el(button).disabled, false);
  }
  const other = open({ popup: () => Promise.reject({ code: 'auth/internal-error' }) });
  await settle();
  other.el('apple').fire('click');
  await settle();
  assert.equal(other.text('auth-error'), 'Não deu para entrar com a Apple. Tente de novo ou use o e-mail.');
});

test('Apple com a janela bloqueada: redirecionamento com o código guardado, e o erro da volta fala da Apple', async () => {
  const page = open({ popup: () => Promise.reject({ code: 'auth/popup-blocked' }) });
  await settle();
  page.el('apple').fire('click');
  await settle();
  assert.deepEqual(page.auth.calls.map(call => call[0]), ['popup', 'redirect']);
  assert.equal(page.sessionStore.saqz_presenca_login, 'apple');
  assert.equal(JSON.parse(page.storage.saqz_presenca).code, code);
  const back = open({ session: { saqz_presenca_login: 'apple' }, redirect: () => Promise.reject({ code: 'auth/internal-error' }) });
  await settle();
  assert.equal(back.text('auth-error'), 'Não deu para entrar com a Apple. Tente de novo ou use o e-mail.');
  assert.equal(back.sessionStore.saqz_presenca_login, undefined);
});
