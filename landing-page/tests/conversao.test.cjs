const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const root = path.join(__dirname, "..");
const read = (file) => fs.readFileSync(path.join(root, file), "utf8");
const home = read("index.html");
const counter = read("assets/conversao.js");
const analytics = read("assets/analytics.js");
const policy = read("privacidade/index.html");

test("the page's own count carries no cookie, referrer or click id", () => {
  assert.match(counter, /referrerPolicy: 'no-referrer'/);
  assert.match(counter, /credentials: 'omit'/);
  const code = counter.replace(/^\s*\/\/.*$/gm, "");
  assert.doesNotMatch(code, /fbclid|localStorage|document\.cookie/);
  assert.match(code, /'\/assets\/m\.json\?e=' \+ evento \+ '&a=' \+ encodeURIComponent\(anuncio\)/);
  assert.ok(fs.existsSync(path.join(root, "assets/m.json")));
  assert.match(policy, /Contar o uso da página inicial/);
});

test("the consent notice waits for the first scroll and never records a choice by itself", () => {
  assert.match(home, /<html lang="pt-BR" data-aviso="rolagem">/);
  const waiting = analytics.slice(analytics.indexOf("function askIfNeeded"), analytics.indexOf("document.addEventListener('click'"));
  assert.match(waiting, /addEventListener\('scroll'/);
  assert.doesNotMatch(waiting, /writeConsent|saqzConsent/);
});

test("every ad keeps its own top and the top plays the silent video automatically", () => {
  for (const ad of ["f-lista-espera", "v1-editor", "v1-designer", "a-cobrar", "c-antes-depois", "b-quem-vai"]) {
    assert.ok(home.includes(`'${ad}':`), ad);
  }
  const start = home.indexOf('<figure class="hero-video">');
  assert.ok(start > 0);
  const figure = home.slice(start, home.indexOf("</figure>", start));
  for (const attr of [" muted", " autoplay", " loop", " playsinline", 'poster="assets/video/lista-whatsapp-capa.jpg"']) {
    assert.ok(figure.includes(attr), attr);
  }
  for (const file of ["assets/video/lista-whatsapp.mp4", "assets/video/lista-whatsapp.webm", "assets/video/lista-whatsapp-capa.jpg"]) {
    assert.ok(figure.includes(file), file);
    assert.ok(fs.existsSync(path.join(root, file)), file);
  }
  assert.doesNotMatch(home, /data-resposta|data-recebi|card-espera|card-caixa/);
  assert.match(counter, /conta\('video'\)/);
  assert.match(counter, /conta\('video-fim'\)/);
  assert.match(counter, /prefers-reduced-motion: reduce/);
});

test("the trial summary is concise, store links live as icons in the footer and real groups are named", () => {
  assert.ok(home.includes('<p class="hero-trial">14 dias de teste grátis · Sem cartão · Comece pelo navegador</p>'));
  assert.ok(home.includes('<h1>A lista do seu vôlei fecha sozinha no WhatsApp.</h1>'));
  assert.ok(home.includes('<a class="hero-how" href="#teste">Como funciona</a>'));
  assert.ok(!home.includes("Cada um instala uma vez."));
  assert.ok(!home.includes("Já usa o Saqz?"));
  assert.ok(!home.includes('class="ja-usa"'));
  const header = home.slice(home.indexOf("<header>"), home.indexOf("</header>"));
  assert.ok(!header.includes('class="nav-lojas"'));
  const lojas = home.slice(home.indexOf('<footer'), home.indexOf('</footer>'));
  assert.match(lojas, /<a class="nav-loja" href="https:\/\/apps\.apple\.com\/br\/app\/id6812743525" aria-label="Baixar o Saqz na App Store" title="App Store"><svg /);
  assert.match(lojas, /<a class="nav-loja" href="https:\/\/play\.google\.com\/store\/apps\/details\?id=app\.saqz" aria-label="Baixar o Saqz no Google Play" title="Google Play"><svg /);
  assert.ok(header.includes('<a class="nav-cta" href="/criar/">Criar meu grupo</a>'));
  assert.ok(home.includes('<a class="share-link" href="/indicar">Não organiza o grupo? Mande para quem organiza</a>'));
  assert.ok(home.includes("Isabelle, organiza o Vôlei de quinta"));
  assert.ok(home.includes("Alexandre, organiza o MBJR"));
});

test("mobile background matches its preload and video sources load on visibility", () => {
  assert.match(home, /<source media="\(max-width:900px\)" srcset="assets\/img\/hero-1200\.jpg"/);
  assert.match(home, /<img class="photo-img" src="assets\/img\/hero-2000\.jpg" alt="" fetchpriority="high" loading="eager"/);
  assert.match(home, /preload="none"/);
  assert.match(home, /<source data-src="assets\/video\/lista-whatsapp\.webm"/);
  assert.doesNotMatch(home, /<source src="assets\/video\/lista-whatsapp/);
  assert.match(counter, /observadorVideo\.observe\(video\)/);
  assert.match(counter, /if \(reduzirMovimento \|\| fontesCarregadas\) return/);
});
test("noncritical styles and scripts do not block parsing", () => {
  assert.match(home, /rel="preload" as="style" href="https:\/\/fonts\.googleapis\.com/);
  assert.match(home, /rel="preload" as="style" href="assets\/app-preview\.css/);
  assert.match(home, /<script src="assets\/phone-carousel\.js[^"]*" defer>/);
  assert.match(home, /document\.addEventListener\('DOMContentLoaded', function/);
});

test("static media cache excludes HTML and conversion counter", () => {
  const nginx = fs.readFileSync(path.join(root, "..", "nginx-landing.conf"), "utf8");
  assert.ok(nginx.includes('location ~* ^/assets/(img|video)/'));
  assert.ok(nginx.includes('public, max-age=2592000'));
  assert.ok(nginx.includes('add_header Cache-Control "no-cache"'));
  for (const name of ["alexandre", "glaucia", "isabelle"]) {
    const image = "assets/img/depoimento-" + name + "-small.jpg";
    assert.ok(home.includes(image));
    assert.ok(fs.statSync(path.join(root,image)).size < fs.statSync(path.join(root,image.replace("-small",""))).size);
  }
});
test("small phones get a lighter eagerly loaded hero without an entrance fade", () => {
  assert.match(home, /<source media="\(max-width:600px\)" srcset="assets\/img\/hero-800\.jpg"/);
  assert.match(home, /href="assets\/img\/hero-800\.jpg" media="\(max-width:600px\)" fetchpriority="high"/);
  assert.doesNotMatch(home, /animation:\s*sq-fade/);
  assert.ok(fs.statSync(path.join(root,"assets/img/hero-800.jpg")).size < fs.statSync(path.join(root,"assets/img/hero-1200.jpg")).size);
  const nginx = fs.readFileSync(path.join(root, "..", "nginx-landing.conf"), "utf8");
  assert.ok(nginx.includes('public, max-age=604800'));
});
test("testimonials scroll continuously without visible scrollbars", () => {
  const section = home.slice(home.indexOf('<section class="hero-relatos"'), home.indexOf('<section class="pricing"'));
  assert.doesNotMatch(home, /relatos-motion|\.relatos-track\s*\{\s*animation(?:-play-state)?:\s*(?:none|paused)/);
  assert.equal((section.match(/<figure class="depoimento/g) || []).length, 6);
  assert.equal((section.match(/id="prova-isa"/g) || []).length, 1);
  assert.match(home, /\.relatos-grid \{ overflow-x: auto; scrollbar-width: none/);
  assert.match(home, /\.relatos-grid::\-webkit-scrollbar \{ display: none/);
  assert.match(home, /animation: relatos-loop 42s linear infinite/);
  assert.match(section, /<div class="relatos-group" aria-hidden="true">/);
  assert.match(home, /\.relatos-track \{ animation: relatos-loop 42s linear infinite/);
  assert.ok(home.indexOf('id="painel"') < home.indexOf('id="depoimentos"'));
});

test("the visible demo plays automatically on mobile without a play button", () => {
  assert.doesNotMatch(home, /data-video-pausa|class="video-play-label"/);
  assert.doesNotMatch(counter, /max-width: 900px/);
  assert.match(counter, /carregarVideo\(\);\s*video\.play\(/);
  assert.match(counter, /\biniciarVideo\(\);/);
});
test("feature navigation reaches the actual illustrated product panels", () => {
  for (const id of ["recurso-presenca", "recurso-jogos", "recurso-financeiro"]) {
    assert.ok(home.includes('href="#' + id + '"'));
    assert.equal((home.match(new RegExp('id="' + id + '"', "g")) || []).length, 1);
  }
  assert.match(home, /class="copy"><div class="hero-message">/);
  assert.match(home, /return !mobilePreview\.matches && !reduceMotion\.matches/);
});
test("onboarding and proof precede the product details", () => {
  assert.ok(home.indexOf('class="early-proof shell"') < home.indexOf('id="teste"'));
  assert.ok(home.indexOf('id="teste"') < home.indexOf('id="rotina"'));
  assert.ok(home.indexOf('id="rotina"') < home.indexOf('id="painel"'));
  assert.ok(home.indexOf('id="painel"') < home.indexOf('id="depoimentos"'));
});