// Busca de quadras pelo Google Places (/api/places/*) no passo 1 do /criar/.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const L = require('../criar/lugares.js');

function relogioFalso() {
  let proximoId = 1;
  const tarefas = new Map();
  return {
    agendar: (fn) => {
      const id = proximoId++;
      tarefas.set(id, fn);
      return id;
    },
    cancelar: (id) => { tarefas.delete(id); },
    disparar: () => {
      const pendentes = [...tarefas.entries()];
      tarefas.clear();
      for (const [, fn] of pendentes) fn();
    },
    pendentes: () => tarefas.size,
  };
}

function resposta(status, corpo) {
  return { ok: status >= 200 && status < 300, status, json: async () => corpo };
}

test('busca só consulta o backend quando disponível e com pelo menos 3 caracteres, reutilizando o token da sessão', async () => {
  const chamadas = [];
  const relogio = relogioFalso();
  let tokens = 0;
  let ultimoEstado = null;

  const busca = L.criarBusca({
    apiBaseUrl: 'https://api.saqz.app/',
    novoToken: () => 'tok-' + (++tokens),
    agendar: relogio.agendar,
    cancelar: relogio.cancelar,
    aoMudar: (e) => { ultimoEstado = e; },
    fetch: async (url) => {
      chamadas.push(url);
      if (url.endsWith('/api/places/availability')) return resposta(200, { enabled: true });
      if (url.includes('/api/places/autocomplete')) {
        return resposta(200, {
          suggestions: [{ placeId: 'p1', name: 'Arena Columbia', address: 'Rua A, 100 - SP', description: 'Arena Columbia, Rua A, 100 - SP' }],
        });
      }
      if (url.includes('/api/places/details')) {
        return resposta(200, { placeId: 'p1', name: 'Arena Columbia', address: 'Rua A, 100 - São Paulo, SP' });
      }
      return resposta(404, {});
    },
  });

  assert.equal(await busca.conferir(), true);
  assert.equal(ultimoEstado.disponivel, true);

  busca.buscar('co');
  assert.equal(relogio.pendentes(), 0, 'menos de 3 letras não chama o backend');

  busca.buscar('col');
  busca.buscar('columbia');
  assert.equal(relogio.pendentes(), 1, 'debounce cancela a busca anterior');
  relogio.disparar();
  await new Promise((r) => setImmediate(r));

  assert.equal(chamadas[1], 'https://api.saqz.app/api/places/autocomplete?q=columbia%20quadra&session=tok-1&sportsOnly=true');
  assert.equal(ultimoEstado.sugestoes.length, 1);
  assert.equal(ultimoEstado.sugestoes[0].name, 'Arena Columbia');

  const escolhido = await busca.escolher(ultimoEstado.sugestoes[0]);
  assert.equal(chamadas[2], 'https://api.saqz.app/api/places/details?placeId=p1&session=tok-1', 'details fecha a mesma sessão');
  assert.deepEqual(escolhido, { name: 'Arena Columbia', address: 'Rua A, 100 - São Paulo, SP' });
  assert.deepEqual(ultimoEstado.sugestoes, []);

  // A nova sessão mantém o filtro sem repetir o termo esportivo da consulta.
  busca.buscar('Arena Sul');
  relogio.disparar();
  await new Promise((r) => setImmediate(r));
  assert.equal(chamadas[3], 'https://api.saqz.app/api/places/autocomplete?q=Arena%20Sul&session=tok-2&sportsOnly=true');
});

test('sugestões de quadra ignoram cidades, ruas e estabelecimentos sem relação com o jogo', async () => {
  const relogio = relogioFalso();
  let suggestions = [];
  const busca = L.criarBusca({
    apiBaseUrl: 'https://api.saqz.app',
    novoToken: () => 'tok-1',
    agendar: relogio.agendar,
    cancelar: relogio.cancelar,
    fetch: async (url) => resposta(200, url.endsWith('/availability') ? { enabled: true } : { suggestions }),
  });
  await busca.conferir();
  async function sugerir(itens) {
    suggestions = itens.map((item, i) => ({ placeId: 'p' + i, ...item }));
    busca.buscar('Columbia');
    relogio.disparar();
    await new Promise((r) => setImmediate(r));
    assert.equal(busca.estado().situacao, 'pronta');
    return busca.estado().sugestoes.map((s) => s.name);
  }
  assert.deepEqual(await sugerir([
    { name: 'Arena Sul', types: ['locality', 'political'] },
    { name: 'Quadra Central', types: ['route'] },
    { name: 'Arena Fitness', types: ['sports_complex'] },
    { name: 'Ginásio Poliesportivo', types: ['sports_activity_location'] },
    { name: 'Columbia', types: ['sports_complex', 'establishment'] },
  ]), ['Ginásio Poliesportivo', 'Columbia']);
  // Respostas sem a categoria do Google precisam de evidência no nome do local.
  assert.deepEqual(await sugerir([
    { name: 'Igreja do Evangelho Quadrangular' },
    { name: 'Espaço para Festas ARENA AQUARIUS BEACH' },
    { name: 'Arena Columbia' },
    { name: 'Quadras cobertas' },
    { name: 'Vôlei da Vila' },
  ]), ['Arena Columbia', 'Quadras cobertas', 'Vôlei da Vila']);
  assert.deepEqual(await sugerir([
    { name: 'Columbia', address: 'Rua da Quadra', description: 'Columbia, Arena Sul' },
    { name: 'Quadra', address: 'São Paulo' },
    { name: 'Rua das Quadras' },
    { name: 'Quadra 102 Sul' },
    { name: 'Bairro Arena' },
  ]), []);
  assert.deepEqual(await sugerir([
    { name: 'Quadra da Mangueira' },
    { name: 'Quadra Unidos de Vila Isabel', types: ['sports_club', 'event_venue'] },
    { name: 'Quadra Poker Club', types: ['sports_club'] },
    { name: 'Quadra do Chapadão/Baile do Egito', types: ['sports_activity_location'] },
    { name: 'Quadra da Escola de Samba Cidade Jardim' },
    { name: 'Quadra de Esportes da Tavares Bastos' },
    { name: 'Quadra de Areia' },
    { name: 'Quadra da Vila', types: ['sports_club'] },
  ]), ['Quadra de Esportes da Tavares Bastos', 'Quadra de Areia', 'Quadra da Vila']);
});

test('quando quadra só traz endereços sem categoria, refina a busca uma vez na mesma sessão e na cidade pedida', async () => {
  const relogio = relogioFalso();
  const chamadas = [];
  const busca = L.criarBusca({
    apiBaseUrl: 'https://api.saqz.app',
    novoToken: () => 'tok-1',
    agendar: relogio.agendar,
    cancelar: relogio.cancelar,
    fetch: async (url) => {
      if (url.endsWith('/availability')) return resposta(200, { enabled: true });
      const parametros = new URL(url).searchParams;
      chamadas.push(Object.fromEntries(parametros));
      return resposta(200, { suggestions: chamadas.length === 1
        ? [{ placeId: 'p1', name: 'Quadra 102 Sul', address: 'Brasília, DF' }]
        : [
          { placeId: 'p2', name: 'Quadra de Esportes 316 Norte', address: 'Asa Norte, Brasília, DF' },
          { placeId: 'p3', name: 'Quadra de Esportes', address: 'Foz do Iguaçu, PR' },
          { placeId: 'p4', name: 'Quadra 508 Conjunto 06', address: 'Brasília, DF' },
        ],
      });
    },
  });
  await busca.conferir();
  busca.buscar('brasilia');
  relogio.disparar();
  await new Promise((r) => setImmediate(r));
  assert.deepEqual(chamadas, [
    { q: 'brasilia quadra', session: 'tok-1', sportsOnly: 'true' },
    { q: 'brasilia quadra de esportes', session: 'tok-1', sportsOnly: 'true' },
  ]);
  assert.deepEqual(busca.estado().sugestoes.map(s => s.placeId), ['p2']);
});

test('se a categoria esportiva só trouxer locais sem quadra, tenta o nome com o mesmo filtro e a mesma sessão', async () => {
  const relogio = relogioFalso();
  const chamadas = [];
  const busca = L.criarBusca({
    apiBaseUrl: 'https://api.saqz.app',
    novoToken: () => 'tok-1',
    agendar: relogio.agendar,
    cancelar: relogio.cancelar,
    fetch: async (url) => {
      if (url.endsWith('/availability')) return resposta(200, { enabled: true });
      chamadas.push(Object.fromEntries(new URL(url).searchParams));
      return resposta(200, { suggestions: chamadas.length === 1
        ? [{ placeId: 'p1', name: 'Columbia Futebol e Cia', types: ['athletic_field', 'sports_activity_location'] }]
        : [
          { placeId: 'p2', name: 'Columbia Futebol de Salão', types: ['sports_club'] },
          { placeId: 'p3', name: 'Columbia', types: ['locality'] },
          { placeId: 'p4', name: 'Ginásio Municipal', address: 'Sorocaba, SP', types: ['sports_complex'] },
        ],
      });
    },
  });
  await busca.conferir();
  busca.buscar('Columbia');
  relogio.disparar();
  await new Promise((r) => setImmediate(r));
  assert.deepEqual(chamadas, [
    { q: 'Columbia quadra', session: 'tok-1', sportsOnly: 'true' },
    { q: 'Columbia', session: 'tok-1', sportsOnly: 'true' },
  ]);
  assert.deepEqual(busca.estado().sugestoes.map(s => s.placeId), ['p2']);
});

test('sem disponibilidade ou em falha do backend, o campo continua livre e escolher usa a sugestão', async () => {
  const relogio = relogioFalso();
  let chamadas = 0;
  const desligado = L.criarBusca({
    apiBaseUrl: 'https://api.saqz.app',
    novoToken: () => 'tok-1',
    agendar: relogio.agendar,
    cancelar: relogio.cancelar,
    fetch: async () => { chamadas += 1; return resposta(200, { enabled: false }); },
  });
  assert.equal(await desligado.conferir(), false);
  desligado.buscar('arena central');
  assert.equal(relogio.pendentes(), 0);
  assert.equal(chamadas, 1);

  const comFalhaNosDetalhes = L.criarBusca({
    apiBaseUrl: 'https://api.saqz.app',
    novoToken: () => 'tok-1',
    agendar: relogio.agendar,
    cancelar: relogio.cancelar,
    fetch: async () => resposta(502, {}),
  });
  const resultado = await comFalhaNosDetalhes.escolher({ placeId: 'p9', name: 'Quadra\nSul', address: 'Av. Brasil, 50' });
  assert.deepEqual(resultado, { name: 'QuadraSul', address: 'Av. Brasil, 50' });
});

test('resposta atrasada de uma busca antiga não sobrescreve a busca nova', async () => {
  const relogio = relogioFalso();
  const pendentes = [];
  let ultimo = null;
  const busca = L.criarBusca({
    apiBaseUrl: 'https://api.saqz.app',
    novoToken: () => 'tok-1',
    agendar: relogio.agendar,
    cancelar: relogio.cancelar,
    aoMudar: (e) => { ultimo = e; },
    fetch: (url) => {
      if (url.endsWith('/availability')) return Promise.resolve(resposta(200, { enabled: true }));
      return new Promise((resolve) => pendentes.push({ url, resolve }));
    },
  });
  await busca.conferir();
  busca.buscar('col');
  relogio.disparar();
  await new Promise((r) => setImmediate(r));
  busca.buscar('ceret');
  relogio.disparar();
  await new Promise((r) => setImmediate(r));
  assert.equal(pendentes.length, 2);

  pendentes[1].resolve(resposta(200, { suggestions: [{ placeId: 'p2', name: 'CERET', address: 'Tatuapé', types: ['sports_complex'] }] }));
  await new Promise((r) => setImmediate(r));
  assert.equal(ultimo.sugestoes[0].name, 'CERET');

  pendentes[0].resolve(resposta(200, { suggestions: [{ placeId: 'p1', name: 'Arena Columbia', address: 'Centro' }] }));
  await new Promise((r) => setImmediate(r));
  assert.equal(ultimo.sugestoes[0].name, 'CERET', 'resposta velha ignorada');
});

test('diferencia lista vazia, falha e cancelamento sem deixar uma sugestão antiga selecionável', async () => {
  const relogio = relogioFalso();
  const busca = L.criarBusca({
    apiBaseUrl: 'https://api.saqz.app',
    novoToken: () => 'sessao',
    agendar: relogio.agendar,
    cancelar: relogio.cancelar,
    fetch: async (url) => {
      if (url.endsWith('/availability')) return resposta(200, { enabled: true });
      if (url.includes('q=falha')) return resposta(429, {});
      return resposta(200, { suggestions: url.includes('q=vazia') ? [] : [{ name: 'Arena', placeId: '1' }] });
    },
  });
  await busca.conferir();
  for (const [texto, situacao, total] of [['arena', 'pronta', 1], ['vazia', 'pronta', 0], ['falha', 'falha', 0]]) {
    busca.buscar(texto);
    assert.equal(busca.estado().situacao, 'buscando');
    assert.deepEqual(busca.estado().sugestoes, []);
    relogio.disparar();
    await new Promise((r) => setImmediate(r));
    assert.equal(busca.estado().situacao, situacao);
    assert.equal(busca.estado().sugestoes.length, total);
  }
  busca.buscar('arena');
  busca.fechar();
  assert.equal(relogio.pendentes(), 0);
  assert.equal(busca.estado().situacao, 'fechada');
});
