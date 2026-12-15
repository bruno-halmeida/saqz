// Testes do saqz-sw.js (service worker). Rodar: node --test src/wasmJsTest/node
import { test } from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const sw = require("../../wasmJsMain/resources/saqz-sw.js");

const SCOPE = "https://saqz.app/gestao/";
const get = (path, method = "GET") => ({ url: "https://saqz.app" + path, method });

test("o que entra no cache e o que passa direto", () => {
  assert.equal(sw.strategyFor(get("/gestao/0123456789abcdef0123.wasm"), SCOPE), "immutable");
  assert.equal(sw.strategyFor(get("/gestao/saqz-web.js?v=abc123"), SCOPE), "immutable");
  assert.equal(sw.strategyFor(get("/gestao/saqz-bridge.js?v=abc123"), SCOPE), "immutable");
  assert.equal(
    sw.strategyFor(get("/gestao/composeResources/br.com.saqz.designsystem.resources/font/inter_bold.ttf"), SCOPE),
    "revalidate",
  );
  assert.equal(sw.strategyFor(get("/gestao/composeResources/x/drawable/a.png"), SCOPE), "revalidate");
  // sempre rede
  assert.equal(sw.strategyFor(get("/gestao/"), SCOPE), null);
  assert.equal(sw.strategyFor(get("/gestao/index.html"), SCOPE), null);
  assert.equal(sw.strategyFor(get("/gestao/saqz-config.js"), SCOPE), null);
  assert.equal(sw.strategyFor(get("/gestao/saqz-web.js"), SCOPE), null);
  assert.equal(sw.strategyFor(get("/gestao/saqz-sw.js"), SCOPE), null);
  assert.equal(sw.strategyFor(get("/gestao/api/api/session"), SCOPE), null);
  assert.equal(sw.strategyFor(get("/__/auth/handler"), SCOPE), null);
  assert.equal(sw.strategyFor(get("/gestao/0123456789abcdef0123.wasm", "POST"), SCOPE), null);
  assert.equal(
    sw.strategyFor({ url: "https://outro.com/gestao/0123456789abcdef0123.wasm", method: "GET" }, SCOPE),
    null,
  );
});

function fakeCaches() {
  const stores = new Map();
  const open = async (name) => {
    if (!stores.has(name)) stores.set(name, new Map());
    const map = stores.get(name);
    return {
      match: async (req) => map.get(req.url)?.clone(),
      put: async (req, res) => { map.set(req.url, res); },
      keys: async () => [...map.keys()].map((url) => ({ url })),
      delete: async (req) => map.delete(req.url),
    };
  };
  return { stores, open, keys: async () => [...stores.keys()], delete: async (n) => stores.delete(n) };
}

test("imutável: busca uma vez e depois serve do cache sem rede", async () => {
  const caches = fakeCaches();
  let network = 0;
  const fetcher = async () => { network++; return new Response("corpo"); };
  const request = get("/gestao/0123456789abcdef0123.wasm");
  const first = await sw.respond("immutable", request, caches, fetcher);
  assert.equal(await (await first.response).text(), "corpo");
  const second = await sw.respond("immutable", request, caches, fetcher);
  assert.equal(await second.response.text(), "corpo");
  assert.equal(network, 1);
});

test("revalida: serve o cache e atualiza em segundo plano", async () => {
  const caches = fakeCaches();
  const request = get("/gestao/composeResources/a/font/x.ttf");
  await (await sw.respond("revalidate", request, caches, async () => new Response("v1"))).response;
  const second = await sw.respond("revalidate", request, caches, async () => new Response("v2"));
  assert.equal(await second.response.text(), "v1");
  await second.background;
  const third = await sw.respond("revalidate", request, caches, async () => new Response("v3"));
  assert.equal(await third.response.text(), "v2");
});

test("resposta com erro não é guardada", async () => {
  const caches = fakeCaches();
  const request = get("/gestao/0123456789abcdef0123.wasm");
  await (await sw.respond("immutable", request, caches, async () => new Response("x", { status: 404 }))).response;
  const after = await sw.respond("immutable", request, caches, async () => new Response("ok"));
  assert.equal(await (await after.response).text(), "ok");
});

test("só os dois .wasm mais recentes ficam guardados", async () => {
  const caches = fakeCaches();
  for (const hash of ["a".repeat(20), "b".repeat(20), "c".repeat(20)]) {
    const r = await sw.respond("immutable", get(`/gestao/${hash}.wasm`), caches, async () => new Response(hash));
    await r.response;
  }
  const keys = [...caches.stores.get(sw.CACHE_NAME).keys()];
  assert.equal(keys.length, 2);
  assert.ok(!keys.some((k) => k.includes("a".repeat(20))));
});

test("a versão nova apaga os caches antigos do Saqz e só eles", async () => {
  const caches = fakeCaches();
  await caches.open("saqz-app-v0");
  await caches.open(sw.CACHE_NAME);
  await caches.open("outro-app");
  await sw.purgeOldCaches(caches);
  assert.deepEqual((await caches.keys()).sort(), ["outro-app", sw.CACHE_NAME].sort());
});

test("push abre só o grupo do Saqz e ignora janelas vencidas", () => {
  const groupId = "0b5f8a52-6c1e-4f3a-9d7b-2e4c6a8f0d11";
  const data = { groupId, notificationId: "17", recipient: "member", windowEndsAt: "2000", body: "Pix privado" };
  assert.equal(sw.pushNotice(data, SCOPE, 2000), null);
  const notice = sw.pushNotice(data, SCOPE, 1000);
  assert.equal(notice.data.url, SCOPE + "?grupo=" + groupId);
  assert.equal(sw.pushNotice({ ...data, groupId: "https://example.org" }, SCOPE, 1000).data.url, SCOPE);
  assert.doesNotMatch(JSON.stringify(notice), /Pix privado|member/);
});
