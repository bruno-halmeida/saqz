import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { runInNewContext } from "node:vm";
import { webcrypto } from "node:crypto";

const source = path => readFileSync(new URL(path, import.meta.url), "utf8");

function productionConfig() {
  const window = { location: { origin: "https://saqz.app" } };
  runInNewContext(source("../../../deploy/saqz-config.prod.js"), { window });
  return window.SAQZ_WEB_CONFIG;
}

test("gestão usa a sessão do cadastro e uma chave VAPID pública P-256", async () => {
  const config = productionConfig();
  assert.equal(config.firebase.projectId, "saquz-app");
  assert.equal(config.firebase.authDomain, "saqz.app");
  assert.equal(config.apiBaseUrl, "https://saqz.app/gestao/api");
  assert.equal(config.firebase.messagingSenderId, config.firebase.appId.split(":")[1]);
  const key = await webcrypto.subtle.importKey("raw", Buffer.from(config.vapidKey, "base64url"),
    { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
  assert.equal(key.type, "public");
});

async function fixture() {
  const registration = { scope: "https://saqz.app/gestao/" };
  const auth = { currentUser: { uid: "conta-1" } };
  const tokens = [];
  const deleted = [];
  const storage = new Map();
  const Notification = { permission: "default", requestPermission: async () => Notification.permission = "granted" };
  const config = productionConfig();
  const modules = {
    "firebase-app.js": { initializeApp: options => options },
    "firebase-auth.js": { getAuth: () => auth, getRedirectResult: async () => null },
    "firebase-messaging.js": {
      getMessaging: app => app,
      getToken: async (_, options) => { tokens.push(options); return "token"; },
      deleteToken: async client => deleted.push(client.projectId),
    },
  };
  const bridge = await new Promise(resolve => {
    const window = { SAQZ_WEB_CONFIG: config, Notification, isSecureContext: true, PushManager: {}, __saqzResolveBridge: resolve };
    runInNewContext(source("../../wasmJsMain/resources/saqz-bridge.js").replaceAll("import(FIREBASE_BASE + ", "load("), {
      window, Notification, crypto: webcrypto, console, sessionStorage: {},
      navigator: { serviceWorker: { ready: Promise.resolve(registration) } },
      localStorage: { getItem: key => storage.get(key), setItem: (k, v) => storage.set(k, v), removeItem: key => storage.delete(key) },
      load: async name => modules[name],
    });
  });
  const device = () => new Promise(resolve => bridge.pushDevice((id, token) => resolve({ id, token })));
  return { bridge, auth, config, device, registration, tokens, deleted };
}

test("o registro espera permissão, usa o worker da gestão e revoga o token ao sair", async () => {
  const { bridge, auth, config, device, registration, tokens, deleted } = await fixture();
  assert.equal((await device()).token, "");
  assert.equal(tokens.length, 0);
  await new Promise(resolve => bridge.requestPush(resolve));
  const first = await device();
  assert.equal(first.token, "token");
  assert.equal(tokens[0].vapidKey, config.vapidKey);
  assert.equal(tokens[0].serviceWorkerRegistration, registration);
  assert.equal((await device()).id, first.id);
  await new Promise(resolve => bridge.clearPush(resolve));
  assert.equal(deleted.length, 0);
  auth.currentUser = null;
  await new Promise(resolve => bridge.clearPush(resolve));
  assert.deepEqual(deleted, ["saquz-app"]);
  assert.equal((await device()).token, "");
});
