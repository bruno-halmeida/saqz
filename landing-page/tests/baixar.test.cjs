const test = require("node:test");
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { join } = require("node:path");

const root = join(__dirname, "..", "..");
const home = readFileSync(join(root, "landing-page", "index.html"), "utf8");
const nginx = readFileSync(join(root, "nginx-landing.conf"), "utf8");
const config = readFileSync(join(root, "landing-page", "assets", "firebase-config.js"), "utf8");
const analytics = readFileSync(join(root, "landing-page", "assets", "analytics.js"), "utf8");

test("criar o grupo leva ao onboarding na web (/criar/); baixar continua indo à loja", () => {
  assert.ok(!home.includes('href="/comecar/"'), "nenhum botão da home aponta para /comecar/");
  // Topo, cabeçalho e barra do celular: "Criar meu grupo" abre o passo 1 do onboarding na web (quadro Nova-landing).
  assert.ok(home.includes('<a class="primary" href="/criar/">Criar meu grupo grátis'));
  assert.ok(home.includes('<a class="nav-cta" href="/criar/">Criar meu grupo</a>'));
  assert.ok(home.includes('<div class="barra-cta"><a href="/criar/">Criar meu grupo grátis'));
  const pricing = home.slice(home.indexOf('id="precos"'), home.indexOf('id="faq"'));
  assert.equal(pricing.match(/href="\/criar\/"/g).length, 1, "teste único, sem selecionar plano no onboarding");
  const footer = home.slice(home.indexOf("<footer"), home.indexOf("</footer>"));
  assert.ok(footer.includes('href="/baixar">Baixar o app</a>'), "o app fica como alternativa no rodapé");
  const primary = [...home.matchAll(/<a class="primary" href="([^"]+)">([^<]+)<\/a>/g)];
  assert.ok(primary.length > 1);
  for (const [, href, label] of primary) {
    assert.equal(href, "/criar/", label);
    assert.equal(label, "Criar meu grupo grátis");
  }
  const hero = home.slice(home.indexOf('<section class="hero"'), home.indexOf("</section>"));
  assert.doesNotMatch(hero, /href="\/(baixar|assinar|indicar)/);
  assert.ok(home.includes('href="/assinar/?volta=gestao"'), "assinar pela web continua na tabela de planos");
});

test("/criar/ é servido do adm-web pela landing, como /comecar/ e /assinar/", () => {
  assert.match(nginx, /location = \/criar \{ return 301 \/criar\/\$is_args\$args; \}/);
  assert.match(nginx, /location \/criar\/ \{ alias \/usr\/share\/nginx\/web\/criar\/; \}/);
  const compose = readFileSync(join(root, "compose.server.yaml"), "utf8");
  assert.ok(compose.includes("./adm-web/criar:/usr/share/nginx/web/criar:ro"));
  assert.match(analytics, /a\[href="\/criar\/"\]/);
});

test("/baixar usa os mesmos links de loja do site", () => {
  const ios = config.match(/iosAppStoreUrl:\s*"([^"]+)"/)[1];
  const android = config.match(/androidPlayStoreUrl:\s*"([^"]+)"/)[1];
  assert.ok(nginx.includes(`"${ios}"`), "App Store igual à de firebase-config.js");
  assert.ok(nginx.includes(`"${android}&referrer=`), "Google Play igual ao de firebase-config.js");
  assert.match(nginx, /location = \/baixar \{\s*add_header Cache-Control "no-store" always;\s*return 302 \$saqz_store_url;/);
  assert.match(nginx, /default\s+"https:\/\/links\.saqz\.app\/";/);
});

test("campanha só entra na URL da loja com lista fechada de caracteres", () => {
  for (const field of ["source", "medium", "campaign", "content"]) {
    const rule = new RegExp(`map \\$arg_utm_${field}\\s+\\$saqz_ref_${field}\\s+\\{ "~\\^\\[A-Za-z0-9\\._-\\]\\{1,60\\}\\$" \\$arg_utm_${field};\\s+default [a-z]+; \\}`);
    assert.match(nginx, rule);
    assert.ok(nginx.includes(`utm_${field}%3D$saqz_ref_${field}`));
  }
});

test("/indicar abre o WhatsApp com o texto pronto e a home marca a origem", () => {
  const link = nginx.match(/location = \/indicar \{[^}]*return 302 "([^"]+)";/)[1];
  const text = new URL(link).searchParams.get("text");
  assert.equal(new URL(link).origin, "https://wa.me");
  assert.match(text, /https:\/\/saqz\.app\/\?utm_source=indicacao/);
  assert.ok(home.includes('<a class="share-link" href="/indicar">'));
});

test("a campanha vai ao /baixar sem levar o fbclid", () => {
  assert.ok(analytics.includes("['utm_source', 'utm_medium', 'utm_campaign', 'utm_content']"));
  assert.ok(!/campaign\.get\('fbclid'\)/.test(analytics));
});

test("Entrar fica sempre no cabeçalho e a criação de grupo continua no destaque no celular", () => {
  const menu = home.match(/<div class="nav-links" id="menu">([\s\S]*?)<\/div>/)[1];
  const acoes = home.match(/<div class="nav-actions">([\s\S]*?)<\/div>/)[1];
  assert.doesNotMatch(menu, /href="\/(?:criar|gestao)\/"/);
  assert.match(acoes, /^\s*<a class="nav-cta" href="\/criar\/">Criar meu grupo<\/a>\s*<a class="nav-login" href="\/gestao\/">/);
  assert.match(acoes, /<svg [^>]*aria-hidden="true"[\s\S]*?<\/svg>\s*Entrar\s*<\/a>/);
  const css = readFileSync(join(root, "landing-page", "assets", "landing.css"), "utf8");
  assert.doesNotMatch(css, /\.nav-login\s*\{[^}]*display:\s*none/);
  assert.match(css, /@media \(max-width: 540px\)\s*\{[^}]*\.nav-cta\s*\{\s*display:\s*none/);
});
