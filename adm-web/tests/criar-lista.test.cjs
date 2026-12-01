// Onboarding da web, fatia 4 (/criar/lista/): Lista no grupo, espera da aprovação, Eu mando a lista e Pronto.
// O que não depende da página: o grupo guardado, o link do WhatsApp, as respostas do vínculo, o compartilhar e o Pronto.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const L = require('../criar/lista/logica.js');

const GRUPO = '0b5f8a52-6c1e-4f3a-9d7b-2e4c6a8f0d11';
const JOGO = '7c3e1d90-2b4a-4e6f-8a1c-5d9e7f3b2a60';
const OUTRO = 'a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d';

function memoria() {
  const dados = new Map();
  return {
    dados,
    getItem: (k) => (dados.has(k) ? dados.get(k) : null),
    setItem: (k, v) => dados.set(k, String(v)),
    removeItem: (k) => dados.delete(k),
  };
}

test('o grupo fica guardado no navegador e volta igual; lixo e ids inválidos não entram', () => {
  const m = memoria();
  L.guardarGrupo(m, { groupId: GRUPO, gameId: JOGO, modo: 'eu-mando', link: 'https://chat.whatsapp.com/AbCdEf123456', avisos: 'pulou', nome: ' Vôlei de quinta ' });
  assert.deepEqual(L.lerGrupo(m), {
    v: 1, groupId: GRUPO, gameId: JOGO, modo: 'eu-mando', link: 'https://chat.whatsapp.com/AbCdEf123456', avisos: 'pulou', nome: 'Vôlei de quinta',
  });
  m.setItem(L.CHAVE, '{nada');
  assert.equal(L.lerGrupo(m), null);
  m.setItem(L.CHAVE, JSON.stringify({ groupId: 'x', gameId: JOGO }));
  assert.equal(L.lerGrupo(m), null);
  L.guardarGrupo(m, { groupId: GRUPO, gameId: JOGO, modo: 'qualquer', link: 'não é link', avisos: 'sim', nome: 'x'.repeat(81) });
  assert.deepEqual(L.lerGrupo(m), { v: 1, groupId: GRUPO, gameId: JOGO, modo: null, link: null, avisos: null, nome: null });
  // Armazenamento bloqueado (aba anônima do Safari antigo) não derruba a página.
  const travado = { getItem() { throw new Error('bloqueado'); }, setItem() { throw new Error('bloqueado'); } };
  assert.equal(L.lerGrupo(travado), null);
  assert.ok(L.guardarGrupo(travado, { groupId: GRUPO, gameId: JOGO }));
});

test('o mesmo grupo mantém o que já se sabia dele; outro grupo começa do zero', () => {
  const guardado = { groupId: GRUPO, gameId: JOGO, modo: 'eu-mando', link: null, avisos: 'pulou', nome: 'Vôlei de quinta' };
  assert.equal(L.grupoDaPagina(guardado, GRUPO, OUTRO).modo, 'eu-mando');
  assert.equal(L.grupoDaPagina(guardado, GRUPO, OUTRO).gameId, OUTRO);
  assert.equal(L.grupoDaPagina(guardado, GRUPO, OUTRO).avisos, 'pulou');
  assert.equal(L.grupoDaPagina(guardado, GRUPO, OUTRO).nome, 'Vôlei de quinta');
  assert.deepEqual(L.grupoDaPagina(guardado, OUTRO, JOGO), { v: 1, groupId: OUTRO, gameId: JOGO, modo: null, link: null, avisos: null, nome: null });
});

test('link do grupo: o link, o código sozinho ou o convite inteiro colado do WhatsApp', () => {
  assert.equal(L.linkDoGrupo('https://chat.whatsapp.com/AbCdEf123456'), 'https://chat.whatsapp.com/AbCdEf123456');
  assert.equal(L.linkDoGrupo('  chat.whatsapp.com/AbCdEf123456  '), 'https://chat.whatsapp.com/AbCdEf123456');
  assert.equal(L.linkDoGrupo('Abra este link para entrar no meu grupo do WhatsApp: https://chat.whatsapp.com/Hk3xYz9876543'),
    'https://chat.whatsapp.com/Hk3xYz9876543');
  assert.equal(L.linkDoGrupo('https://chat.whatsapp.com/invite/AbCdEf123456'), 'https://chat.whatsapp.com/AbCdEf123456');
  assert.equal(L.linkDoGrupo('AbCdEf123456'), 'AbCdEf123456');
  for (const ruim of ['', '   ', 'https://wa.me/5511999999999', 'https://chat.whatsapp.com/curto', 'Vôlei de quinta', 'https://exemplo.com/AbCdEf123456']) {
    assert.equal(L.linkDoGrupo(ruim), null, ruim);
  }
});

test('respostas do vínculo: 200 vai ao Pronto, 202 espera, e cada erro diz o que fazer', () => {
  assert.deepEqual(L.resultadoDoVinculo(200, { status: 'ACTIVE', groupName: 'Vôlei QA', listSent: true }),
    { tipo: 'ativo', grupoDoWhatsApp: 'Vôlei QA', listaSaiu: true });
  assert.deepEqual(L.resultadoDoVinculo(202, { status: 'PENDING_APPROVAL', groupName: 'Vôlei QA' }),
    { tipo: 'pendente', grupoDoWhatsApp: 'Vôlei QA' });
  assert.deepEqual(L.resultadoDoVinculo(401, null), { tipo: 'sessao' });
  const erro = (status, corpo) => L.resultadoDoVinculo(status, corpo).erro;
  assert.deepEqual(erro(422, { fieldErrors: { inviteLink: ['is invalid'] } }), { texto: L.ERROS.invalido, campo: true });
  assert.deepEqual(erro(409, {}), { texto: L.ERROS.emUso, campo: true });
  assert.match(L.ERROS.emUso, /já está ligado a outro grupo do Saqz/);
  assert.deepEqual(erro(403, { code: 'FEATURE_DISABLED' }), { texto: L.ERROS.desligado, euMando: true });
  assert.deepEqual(erro(403, { code: 'FORBIDDEN' }), { texto: L.ERROS.semPermissao });
  assert.deepEqual(erro(404, {}), { texto: L.ERROS.naoAchou });
  assert.deepEqual(erro(502, {}), { texto: L.ERROS.foraDoAr, euMando: true });
  assert.deepEqual(erro(0, null), { texto: L.ERROS.rede });
  assert.deepEqual(erro(500, {}), { texto: L.ERROS.rede });
});

test('a tela que abre: vínculo ativo é Pronto, pedido pendente é a espera (não o campo vazio)', () => {
  assert.equal(L.estadoDoVinculo({ bound: true, status: 'ACTIVE' }), 'ativo');
  assert.equal(L.estadoDoVinculo({ bound: false, status: 'PENDING_APPROVAL', groupName: 'Vôlei QA' }), 'pendente');
  assert.equal(L.estadoDoVinculo({ bound: true, status: 'BROKEN' }), 'quebrado');
  assert.equal(L.estadoDoVinculo({ bound: true, status: 'DISABLED' }), 'desligado');
  assert.equal(L.estadoDoVinculo({ bound: false }), 'nenhum');
  assert.equal(L.estadoDoVinculo(null), 'nenhum');

  const novo = { modo: null };
  const mandaEle = { modo: 'eu-mando' };
  assert.equal(L.telaInicial('ativo', novo, null), 'pronto');
  assert.equal(L.telaInicial('ativo', novo, 'eu-mando'), 'pronto');
  assert.equal(L.telaInicial('pendente', novo, null), 'pendente');
  assert.equal(L.telaInicial('pendente', novo, 'eu-mando'), 'eu-mando');
  assert.equal(L.telaInicial('nenhum', novo, null), 'lista');
  assert.equal(L.telaInicial('nenhum', mandaEle, null), 'pronto', 'quem já mandou a lista por conta própria volta ao Pronto');
  assert.equal(L.telaInicial('quebrado', mandaEle, null), 'lista');
  assert.equal(L.telaInicial('nenhum', novo, 'eu-mando'), 'eu-mando');
});

test('datas como a lista do WhatsApp e o Pronto escrevem', () => {
  assert.equal(L.quandoNaLista('2026-12-03', '20:00:00'), 'quinta, 03/12 às 20:00');
  assert.equal(L.quandoNoPronto('2026-12-03', '20:00'), 'Quinta, 3/12 às 20:00');
  assert.equal(L.diaCurto('2026-12-03'), 'quinta, 3/12');
  assert.equal(L.quandoNaLista('', '20:00'), '');
});

test('exemplo da lista que chega no grupo (Nova-zap-lista): linha de cima, jogo e o dono confirmado', () => {
  const ex = L.exemploDaLista({ dono: 'Ana Souza', modalidade: 'COURT_VOLLEYBALL', data: '2026-12-03', hora: '20:00:00', local: 'Arena Central', vagas: 12 });
  assert.equal(ex.intro, 'Ana Souza colocou a lista do vôlei aqui. Toque em Vou para confirmar.');
  assert.deepEqual(ex.linhas, ['Jogo: quinta, 03/12 às 20:00', 'Local: Arena Central', 'Vagas: 1/12']);
  assert.deepEqual(ex.confirmados, ['Ana Souza']);
  assert.match(L.exemploDaLista({ dono: '', modalidade: 'FOOTVOLLEY', data: '2026-12-03', hora: '20:00' }).intro,
    /^Você colocou a lista do futevôlei aqui\./);
});

test('texto do "Eu mando": negrito do WhatsApp e links viram partes, o resto é texto puro', () => {
  const texto = '*Lista do Vôlei de quinta*\nJogo: quinta, 03/12 às 20:00\n\n😍 Vou, me confirma!\nhttps://links.saqz.app/attendance/abc?saqz_intent=decline <b>';
  assert.deepEqual(L.partesDoTexto(texto), [
    [{ tipo: 'negrito', valor: 'Lista do Vôlei de quinta' }],
    [{ tipo: 'texto', valor: 'Jogo: quinta, 03/12 às 20:00' }],
    [],
    [{ tipo: 'texto', valor: '😍 Vou, me confirma!' }],
    [{ tipo: 'link', valor: 'https://links.saqz.app/attendance/abc?saqz_intent=decline' }, { tipo: 'texto', valor: ' <b>' }],
  ]);
});

test('compartilhar: no celular com navigator.share abre a lista de apps; sem ele, o wa.me com o texto', async () => {
  const abertos = [];
  const abrir = (url) => abertos.push(url);
  const compartilhados = [];
  const celular = { share: (dados) => { compartilhados.push(dados); return Promise.resolve(); } };

  assert.equal(await L.compartilhar('Lista & Vou', { navigator: celular, telaDeToque: true, abrir }), 'compartilhou');
  assert.deepEqual(compartilhados, [{ text: 'Lista & Vou' }]);
  assert.deepEqual(abertos, []);

  // Sem navigator.share (Firefox, navegadores de dentro de apps) ou no computador: wa.me com o texto inteiro.
  assert.equal(await L.compartilhar('Lista & Vou', { navigator: {}, telaDeToque: true, abrir }), 'abriu');
  assert.equal(await L.compartilhar('Lista & Vou', { navigator: celular, telaDeToque: false, abrir }), 'abriu');
  assert.deepEqual(abertos, ['https://wa.me/?text=Lista%20%26%20Vou', 'https://wa.me/?text=Lista%20%26%20Vou']);
  assert.equal(compartilhados.length, 1);
});

test('compartilhar: fechar a lista de apps fica na tela; erro do navegador cai no wa.me', async () => {
  const abertos = [];
  const abrir = (url) => abertos.push(url);
  const cancelou = { share: () => Promise.reject(Object.assign(new Error('cancel'), { name: 'AbortError' })) };
  assert.equal(await L.compartilhar('x', { navigator: cancelou, telaDeToque: true, abrir }), 'cancelou');
  assert.deepEqual(abertos, []);
  const negou = { share: () => Promise.reject(Object.assign(new Error('gesto'), { name: 'NotAllowedError' })) };
  assert.equal(await L.compartilhar('x', { navigator: negou, telaDeToque: true, abrir }), 'abriu');
  const quebrou = { share: () => { throw new TypeError('sem suporte'); } };
  assert.equal(await L.compartilhar('x', { navigator: quebrou, telaDeToque: true, abrir }), 'abriu');
  assert.deepEqual(abertos, ['https://wa.me/?text=x', 'https://wa.me/?text=x']);
});

test('telefone do dono: só DDD e número no campo, sem +55; o da conta aparece formatado', () => {
  assert.equal(L.digitosDoTelefone('(11) 98765-4321'), '11987654321');
  assert.equal(L.digitosDoTelefone('+55 11 98765-4321'), '11987654321');
  assert.equal(L.digitosDoTelefone('119876543210000'), '11987654321');
  assert.equal(L.formatarTelefone('11987654321'), '(11) 98765-4321');
  assert.equal(L.formatarTelefone('1133334444'), '(11) 3333-4444');
  assert.equal(L.formatarTelefone('119'), '(11) 9');
  assert.equal(L.formatarTelefone('1'), '(1');
  assert.equal(L.formatarTelefone(''), '');
  assert.ok(L.telefoneValido('11987654321'));
  assert.ok(L.telefoneValido('1133334444'));
  assert.ok(!L.telefoneValido('119876543'));
  assert.equal(L.telefoneDaConta('+5511966665555'), '(11) 96666-5555');
  assert.equal(L.telefoneDaConta(null), '');
});

test('placar do Pronto: vão, espera e não vai; o dono aparece como você e o convidado com quem trouxe', () => {
  const eu = 'f0e1d2c3-b4a5-4697-8879-6a5b4c3d2e1f';
  const roster = {
    confirmed: [
      { memberId: eu, displayName: 'Ana Souza', guestSeq: 0 },
      { memberId: 'b', displayName: 'Bia Lima', guestSeq: 0 },
      { memberId: 'b', displayName: 'Caio', guestSeq: 1, hostDisplayName: 'Bia Lima' },
    ],
    waitlisted: [{ memberId: 'c', displayName: 'Davi', guestSeq: 0 }],
    declined: [{ memberId: 'd', displayName: 'Edu', guestSeq: 0 }, { memberId: 'e', displayName: 'Fê', guestSeq: 0 }],
  };
  const p = L.placar(roster, 12, eu);
  assert.equal(p.vao, 3);
  assert.equal(p.capacidade, 12);
  assert.equal(p.espera, 1);
  assert.equal(p.naoVai, 2);
  assert.deepEqual(p.confirmados.map((c) => [c.iniciais, c.nome, c.detalhe]), [
    ['AS', 'Ana Souza', 'Vai · você'],
    ['BL', 'Bia Lima', 'Vai'],
    ['C', 'Caio', 'Vai · convidado de Bia Lima'],
  ]);
  assert.deepEqual(L.placar(null, 12, null), { vao: 0, capacidade: 12, espera: 0, naoVai: 0, confirmados: [] });
});

test('outro dia: o Pronto mostra o próximo jogo da série quando o guardado já passou', () => {
  const agora = Date.parse('2026-12-04T12:00:00Z');
  const passado = { id: 'j1', status: 'PUBLISHED', startsAt: '2026-12-03T23:00:00Z' };
  const proximo = { id: 'j2', status: 'PUBLISHED', startsAt: '2026-12-10T23:00:00Z' };
  const depois = { id: 'j3', status: 'PUBLISHED', startsAt: '2026-12-17T23:00:00Z' };
  const cancelado = { id: 'j4', status: 'CANCELLED', startsAt: '2026-12-05T23:00:00Z' };
  assert.equal(L.jogoAtual(passado, [depois, cancelado, passado, proximo], agora), proximo);
  assert.equal(L.jogoAtual(proximo, [depois], agora), proximo, 'o guardado ainda aberto fica');
  assert.equal(L.jogoAtual(passado, [cancelado], agora), passado, 'sem nenhum aberto, a lista final do guardado');
  assert.equal(L.jogoAtual(passado, null, agora), passado);
  assert.ok(L.jogoAberto(proximo, agora));
  assert.ok(!L.jogoAberto(passado, agora));
  assert.ok(!L.jogoAberto(cancelado, agora));
});

test('app como opção: iPhone vai à App Store, o resto à Google Play', () => {
  const config = { iosAppStoreUrl: 'https://apps.apple.com/br/app/id6812743525', androidPlayStoreUrl: 'https://play.google.com/store/apps/details?id=app.saqz' };
  assert.equal(L.lojaDoApp('Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)', config), config.iosAppStoreUrl);
  assert.equal(L.lojaDoApp('Mozilla/5.0 (Linux; Android 15)', config), config.androidPlayStoreUrl);
  assert.equal(L.lojaDoApp('Mozilla/5.0 (Macintosh; Intel Mac OS X 15_0)', config), config.androidPlayStoreUrl);
  assert.equal(L.lojaDoApp('iPhone', {}), '/');
});

test('entrar de novo: o grupo salvo pelo nome, os avisos do login e quem pode seguir com o grupo', () => {
  assert.equal(L.grupoSalvo({ nome: 'Vôlei de quinta' }), 'O grupo Vôlei de quinta está salvo. Entre com a mesma conta e siga de onde parou.');
  assert.equal(L.grupoSalvo({ nome: null }), 'O seu grupo está salvo. Entre com a mesma conta e siga de onde parou.');
  assert.equal(L.grupoSalvo(null), 'O seu grupo está salvo. Entre com a mesma conta e siga de onde parou.');
  assert.equal(L.erroDaEntrada('EMAIL_SENHA'), 'E-mail ou senha não conferem.');
  assert.equal(L.erroDaEntrada('GOOGLE'), 'Não deu para entrar com o Google. Tente de novo ou entre com o e-mail.');
  assert.equal(L.erroDaEntrada('REDE'), 'Sem conexão agora. Confira a internet e tente de novo.');
  assert.equal(L.erroDaEntrada('QUALQUER'), 'E-mail ou senha não conferem.');
  assert.ok(L.donoDoGrupo({ role: 'OWNER' }));
  assert.ok(L.donoDoGrupo({ role: 'ADMIN' }));
  assert.ok(!L.donoDoGrupo({ role: 'ATHLETE' }), 'atleta do grupo não segue como dono');
  assert.ok(L.donoDoGrupo({}), 'sem o papel na resposta, quem decide é o 403/404 do backend');
});
