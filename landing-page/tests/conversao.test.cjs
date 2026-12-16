const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const vm = require("node:vm");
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

test("o topo usa a marca, explica o teste e não depende de fontes externas", () => {
  const hero = home.slice(home.indexOf('<section class="hero"'), home.indexOf("</section>"));
  const css = read("assets/landing.css");
  assert.match(home, /<a class="logo" href="\/" aria-label="Saqz, página inicial">/);
  assert.match(css, /\.logo::before, \.logo::after\s*\{[^}]*url\("saqz-logo-negativo\.svg(?:\?v=\d+)?"\)/);
  assert.ok(fs.existsSync(path.join(root, "assets/saqz-logo-negativo.svg")));
  assert.match(hero, /WhatsApp/);
  const oferta = hero.match(/<p class="trial-offer">(.+?)<\/p>/)[1].replace(/<[^>]+>/g, "");
  assert.match(oferta, /toda semana.*3 jogos grátis.*21 dias/);
  for (const text of ["Sem cartão", "Sem baixar nada"]) assert.ok(hero.includes(text));
  assert.doesNotMatch(home, /14 dias/);
  assert.doesNotMatch(home, /fonts\.(googleapis|gstatic)\.com/);
  for (const name of ["anton", "inter"]) {
    const file = "fonts/" + name + "-latin.woff2";
    assert.ok(home.includes('href="assets/' + file + '" crossorigin'));
    assert.ok(css.includes("url(" + file + ")"));
    assert.ok(fs.existsSync(path.join(root, "assets", file)));
  }
  for (const script of home.matchAll(/<script\b[^>]*>/g)) assert.match(script[0], / defer/);
});

test("a ilustração tem versão leve para celular e prioridade no carregamento", () => {
  const size = (width) => fs.statSync(path.join(root, "assets/img/saque-" + width + ".webp")).size;
  assert.match(home, /<source media="\(max-width: 600px\)" srcset="assets\/img\/saque-640\.webp\?v=\d+"/);
  assert.match(home, /<img src="assets\/img\/saque-1024\.webp\?v=\d+"[^>]*fetchpriority="high"/);
  assert.ok(size(640) < size(1024));
  assert.ok(size(1024) < 160 * 1024);
});

test("o topo mostra a lista fechando de 11/12 para 12/12, sem animar para quem pede menos movimento", () => {
  const hero = home.slice(home.indexOf('<section class="hero"'), home.indexOf("</section>"));
  const placar = hero.slice(hero.indexOf('<div class="score">'));
  assert.match(hero, /<div class="court" aria-hidden="true">/);
  assert.match(hero, /assets\/img\/saque-1024\.webp/);
  assert.match(placar, /class="antes"><strong>Falta 1 vaga<\/strong>11 de 12 confirmados/);
  assert.match(placar, /class="depois"><strong>Lista fechada!<\/strong>12 de 12 confirmados/);
  assert.match(placar, /class="ultima"/);
  assert.ok(placar.indexOf('class="antes"') < placar.indexOf('class="depois"'));

  const css = read("assets/landing.css");
  // Sem animação, o estado visível é o final: o "antes" fica escondido.
  assert.match(css, /\.placar \.antes \{ visibility: hidden; \}/);
  const blocos = [...css.matchAll(/@media \(prefers-reduced-motion: no-preference\) \{([\s\S]*?)\n\}/g)].map(m => m[1]);
  const animados = blocos.join("\n");
  for (const sel of [".score .ultima", ".placar .antes", ".placar .depois", ".score .check", ".score .burst", ".vagas span"]) {
    assert.ok(animados.includes(sel + " { animation:"), sel + " só anima dentro de no-preference");
  }
  // Fora do bloco no-preference nenhuma regra liga animação, e ela roda uma vez (sem laço).
  let fora = css;
  for (const b of blocos) fora = fora.replace(b, "");
  assert.doesNotMatch(fora, /animation:/);
  assert.doesNotMatch(animados, /infinite/);
  for (const nome of ["chega", "sai", "entra", "confirma", "estoura", "enche"]) assert.match(css, new RegExp("@keyframes " + nome + " \\{"));
  assert.match(css, /0%, 42% \{ transform: scaleX\(\.9167\); \}/);
});

test("os planos começam pelo Titular em destaque, com rateio por 18 mensalistas e anual de 9 meses", () => {
  const precos = home.slice(home.indexOf('id="precos"'), home.indexOf('id="faq"'));
  const cartoes = [...precos.matchAll(/<article class="plan-card[^"]*"[^>]*>([\s\S]*?)<\/article>/g)];
  assert.deepEqual(cartoes.map(c => c[1].match(/<h3>(.*?)<\/h3>/)[1]), ["Titular", "Organizador", "Ilimitado"]);
  assert.match(cartoes[0][0], /class="plan-card featured"/);
  assert.equal(precos.match(/featured/g).length, 1);

  const reais = (texto) => Number(texto.replace(/\./g, "").replace(",", "."));
  const brl = (valor) => valor.toFixed(2).replace(".", ",");
  const esperado = [
    { mensal: "39,90", grupos: 1, texto: /1 grupo · 1 jogo por semana/ },
    { mensal: "59,90", grupos: 3, texto: /Até 3 grupos/ },
    { mensal: "99,90", grupos: 4, texto: /Grupos ilimitados/ },
  ];
  esperado.forEach(({ mensal, grupos, texto }, i) => {
    const cartao = cartoes[i][1];
    const [assinatura, rateio] = cartao.split('<div class="rateio">');
    const valores = assinatura.replace(/<[^>]+>/g, "").replace(/\s+/g, " ");
    assert.match(assinatura, texto);
    assert.ok(valores.includes("R$ " + mensal + " /mês"));
    assert.ok(valores.includes("ou R$ " + brl(reais(mensal) * 9) + " por ano"), "anual = 9 × mensal");
    const porGrupo = reais(mensal) / grupos;
    if (grupos > 1) {
      assert.ok(rateio.includes("Com " + grupos + " grupos"));
      assert.ok(rateio.includes("<strong>R$ " + brl(porGrupo) + "</strong> por grupo"));
    }
    assert.ok(rateio.includes("<strong>R$ " + brl(porGrupo / 18) + "</strong> por mensalista"));
  });
  assert.match(precos, /Atletas ilimitados/);
  assert.match(precos, /Só quem organiza assina/);
  assert.match(precos, /18 mensalistas por grupo/);
  assert.match(precos, /25% no anual/);
  assert.match(precos, /<h2>3 jogos sem copiar <em>e colar a lista\.<\/em><\/h2>/);
  assert.match(precos, /um jogo por semana, são cerca de 3 jogos grátis/);
  assert.match(precos, /21 dias, sem cartão/);
  assert.doesNotMatch(precos, /89,90|809,10|Até 25 atletas/);
});

test("a oferta de três jogos explica a frequência semanal e o prazo do teste", () => {
  for (const tag of ['name="description"', 'property="og:description"']) {
    const descricao = home.split(tag + ' content="')[1].split('"')[0];
    assert.match(descricao, /toda semana.*3 jogos.*21 dias grátis/);
  }
  const faq = home.slice(home.indexOf('id="faq"'), home.indexOf('id="comecar"'));
  assert.match(faq, /O teste acaba no terceiro jogo\?[\s\S]*?Não\. O teste dura 21 dias a partir da criação do primeiro grupo/);
  assert.match(faq, /Durante o teste, .*marcar mais de um jogo por semana/);
  assert.match(home.slice(home.indexOf('id="comecar"')), /toda semana.*3 jogos.*21 dias, sem cartão/);
});

test("a chamada destaca o Titular e os cards mostram os benefícios de cada plano", () => {
  const planos = home.slice(home.indexOf('id="precos"'), home.indexOf('id="faq"'));
  const incluidos = (id) => {
    const card = planos.split('id="plano-' + id + '"')[1].split("</article>")[0];
    return card.match(/<ul class="plan-includes"[^>]*>([\s\S]*?)<\/ul>/)[1];
  };
  assert.match(planos, /Experimente como <strong>Titular<\/strong> por 21 dias, sem cartão/);
  assert.match(incluidos("titular"), /Lista automática no WhatsApp[\s\S]*Fila de espera automática/);
  const organizador = incluidos("organizador");
  for (const item of ["Tudo do Titular", "Jogos sem limite semanal", "Divisão equilibrada dos times", "Convocação inteligente de avulsos", "Ranking dos atletas"]) {
    assert.ok(organizador.includes(item), item);
  }
  const ilimitado = incluidos("ilimitado");
  for (const item of ["Tudo do Organizador", "Painel com todos os grupos", "Convites entre turmas", "Permissões para auxiliares", "Relatórios por grupo", "Exportação para planilhas"]) {
    assert.ok(ilimitado.includes(item), item);
  }
  assert.doesNotMatch(planos, /Em planejamento|split payment|cobrança automática/i);
});

test("a navegação leva às seções e os três depoimentos são únicos", () => {
  for (const id of ["teste", "depoimentos", "precos", "faq"]) {
    assert.ok(home.includes('href="#' + id + '"'));
    assert.equal(home.split('id="' + id + '"').length - 1, 1);
  }
  assert.equal(home.match(/<blockquote>/g).length, 3);
  assert.match(home, /Alexandre<\/strong>MBJR/);
  assert.match(home, /Isabelle<\/strong>Vôlei de quinta/);
  assert.match(home, /Glaucia<\/strong>Vôlei da turma/);
  assert.ok(home.indexOf('id="depoimentos"') < home.indexOf('id="precos"'));
  const footer = home.slice(home.indexOf("<footer"), home.indexOf("</footer>"));
  assert.match(footer, /href="https:\/\/apps\.apple\.com\/br\/app\/id6812743525" aria-label="Baixar o Saqz na App Store"/);
  assert.match(footer, /href="https:\/\/play\.google\.com\/store\/apps\/details\?id=app\.saqz" aria-label="Baixar o Saqz no Google Play"/);
  assert.match(footer, /data-saqz-cookies/);
});

// Exercita o script publicado, sem rede nem bibliotecas de DOM.
function pagina(anuncio = "") {
  const eventos = [];
  const campos = new Map();
  function elemento(id) {
    if (!campos.has(id)) {
      const ouvintes = {};
      campos.set(id, {
        addEventListener: (nome, fn) => { ouvintes[nome] = fn; },
        emitir: (nome) => ouvintes[nome]({ preventDefault() {} }),
        setAttribute(chave, valor) { this[chave] = valor; },
        prepend(el) { this.primeiro = el; },
        querySelector: elemento,
        querySelectorAll: (seletor) => seletor === "button" ? [sim, nao] : titulo,
      });
    }
    return campos.get(id);
  }
  const titulo = [elemento("linha1"), elemento("linha2")];
  const sim = elemento("sim"), nao = elemento("nao");
  sim.value = "sim";
  nao.value = "nao";
  const video = elemento("video");
  video.play = () => { video.tocando = true; return Promise.resolve(); };
  video.pause = () => { video.tocando = false; };
  const modal = elemento("#video");
  modal.showModal = () => { modal.open = true; };
  const document = Object.assign(elemento("document"), { getElementById: (id) => elemento("#" + id) });
  const window = {
    location: { search: "?utm_content=" + encodeURIComponent(anuncio) },
    addEventListener() {}, setInterval() {},
    fetch(url) { eventos.push(url); return Promise.resolve(); },
  };
  vm.runInNewContext(counter, { window, document, URLSearchParams });
  return { titulo, elemento, eventos, modal, video, sim, nao };
}

test("cada anúncio muda a mensagem e mantém a criação do grupo no navegador", () => {
  for (const [anuncio, texto] of Object.entries({
    "f-lista-espera": /Fila de espera/, "v1-editor": /Marque o jogo/, "v1-designer": /Marque o jogo/,
    "a-cobrar": /Pare de cobrar/, "c-antes-depois": /Chega de copiar/, "b-quem-vai": /Quem vai jogar/,
  })) {
    const { titulo, elemento } = pagina(anuncio);
    assert.match(titulo.map(l => l.textContent).join(" "), texto);
    assert.ok(elemento(".lead").textContent);
    assert.equal(elemento(".primary").textContent, undefined);
    assert.equal(elemento(".nav-cta").textContent, undefined);
    if (anuncio === "a-cobrar") assert.equal(elemento(".stories").primeiro, elemento("#prova-isa"));
  }
  for (const ad of ["", "outra", "__proto__", "constructor"]) {
    assert.equal(pagina(ad).titulo[0].textContent, undefined);
  }
});

test("o vídeo só toca por escolha, pausa ao fechar e conta início e fim uma vez", () => {
  assert.match(home, /<video controls muted playsinline preload="none"/);
  assert.doesNotMatch(home, / autoplay/);
  for (const ext of ["webm", "mp4"]) {
    const file = "assets/video/lista-whatsapp." + ext;
    assert.ok(home.includes('src="' + file + '"'));
    assert.ok(fs.existsSync(path.join(root, file)));
  }
  const { elemento, eventos, modal, video } = pagina("v1-editor");
  assert.ok(!video.tocando);
  assert.deepEqual(eventos, []);
  elemento(".watch").emitir("click");
  assert.ok(modal.open && video.tocando);
  video.emitir("playing");
  modal.emitir("close");
  assert.equal(video.tocando, false);
  elemento(".watch").emitir("click");
  video.emitir("playing");
  video.emitir("ended");
  assert.deepEqual(eventos, ["/assets/m.json?e=video&a=v1-editor", "/assets/m.json?e=video-fim&a=v1-editor"]);
});

test("a demonstração fecha e reabre a última vaga sem dupla contagem nem envio", () => {
  const { sim, nao, elemento, eventos } = pagina();
  sim.emitir("click");
  sim.emitir("click");
  assert.equal(sim["aria-pressed"], "true");
  assert.equal(nao["aria-pressed"], "false");
  assert.equal(elemento("progress").value, 12);
  assert.equal(elemento("#demo-total").textContent, "12 de 12 confirmados");
  nao.emitir("click");
  assert.equal(sim["aria-pressed"], "false");
  assert.equal(nao["aria-pressed"], "true");
  assert.equal(elemento("progress").value, 11);
  assert.equal(elemento("#demo-total").textContent, "11 de 12 confirmados");
  assert.deepEqual(eventos, []);
});

test("cliques de criação distinguem origem no funil e respeitam a escolha de cookies", () => {
  function cliques(consentimento) {
    const ouvintes = [];
    const window = { SAQZ_ANALYTICS: { ga4MeasurementId: "G-TEST" } };
    const document = {
      readyState: "loading",
      addEventListener(nome, fn) { if (nome === "click") ouvintes.push(fn); },
      head: { appendChild() {} },
      createElement: () => ({}),
    };
    vm.runInNewContext(analytics, {
      window, document, location: { search: "" }, URLSearchParams,
      localStorage: { getItem: () => consentimento },
    });
    for (const origem of ["header", ".barra-cta", "dialog#video", "hero", "teste", "precos", "comecar"]) {
      const target = {
        closest(seletor) {
          if (seletor.includes('a[href="/criar/"]') || seletor === origem) return this;
          if (seletor === "section") return { id: origem, classList: { contains: nome => nome === origem } };
          return null;
        },
        getAttribute: () => "/criar/",
        textContent: "Criar meu grupo grátis",
      };
      for (const fn of ouvintes) fn({ target });
    }
    return Array.from(window.dataLayer || [])
      .filter(([, nome]) => nome === "cta_click")
      .map(([, , dados]) => [dados.cta_target, dados.cta_position]);
  }
  assert.deepEqual(cliques(null), []);
  assert.deepEqual(cliques("none"), []);
  assert.deepEqual(cliques("stats"), ["nav", "barra", "video", "hero", "teste", "precos", "comecar"]
    .map(posicao => ["criar", posicao]));
});
