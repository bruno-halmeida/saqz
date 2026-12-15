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

  assert.equal(chamadas[1], 'https://api.saqz.app/api/places/autocomplete?q=columbia&session=tok-1');
  assert.equal(ultimoEstado.sugestoes.length, 1);
  assert.equal(ultimoEstado.sugestoes[0].name, 'Arena Columbia');

  const escolhido = await busca.escolher(ultimoEstado.sugestoes[0]);
  assert.equal(chamadas[2], 'https://api.saqz.app/api/places/details?placeId=p1&session=tok-1', 'details fecha a mesma sessão');
  assert.deepEqual(escolhido, { name: 'Arena Columbia', address: 'Rua A, 100 - São Paulo, SP' });
  assert.deepEqual(ultimoEstado.sugestoes, []);

  // Próxima busca abre uma sessão nova.
  busca.buscar('ceret');
  relogio.disparar();
  await new Promise((r) => setImmediate(r));
  assert.equal(chamadas[3], 'https://api.saqz.app/api/places/autocomplete?q=ceret&session=tok-2');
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

  pendentes[1].resolve(resposta(200, { suggestions: [{ placeId: 'p2', name: 'CERET', address: 'Tatuapé' }] }));
  await new Promise((r) => setImmediate(r));
  assert.equal(ultimo.sugestoes[0].name, 'CERET');

  pendentes[0].resolve(resposta(200, { suggestions: [{ placeId: 'p1', name: 'Columbia', address: 'Centro' }] }));
  await new Promise((r) => setImmediate(r));
  assert.equal(ultimo.sugestoes[0].name, 'CERET', 'resposta velha ignorada');
});
