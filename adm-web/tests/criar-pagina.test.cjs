// Onboarding da web (/criar/): regras da página que vêm do canvas "5 · Nova ordem" e do pedido do PO.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ler = (arquivo) => fs.readFileSync(path.join(__dirname, '..', arquivo), 'utf8');
const html = ler('criar/index.html');
const css = ler('criar/criar.css');
const js = ler('criar/criar.js');
const lista = ler('criar/lista/index.html');
const listaJs = ler('criar/lista/lista.js');

function secao(id) {
  const inicio = html.indexOf('id="' + id + '"');
  assert.ok(inicio > 0, id);
  return html.slice(inicio, html.indexOf('</section>\n\n', inicio) > 0 ? html.indexOf('</section>\n\n', inicio) : undefined);
}

test('passo 1 mostra só dia, horário e local; o resto aparece como "Já vem pronto"', () => {
  const jogo = secao('tela-jogo');
  assert.match(jogo, /Passo 1 de 3 · Seu jogo/);
  assert.match(jogo, /Quando é o seu vôlei\?/);
  assert.equal((jogo.match(/name="dia"/g) || []).length, 7);
  assert.match(jogo, /id="horario" type="time"/);
  assert.match(jogo, /id="local"/);
  assert.equal((jogo.match(/<input /g) || []).length, 9, 'sete dias, horário e local');
  assert.match(jogo, /Já vem pronto/);
  assert.match(jogo, /Ver como fica/);
});

test('prévia: título, cartão com Editar, celular de exemplo e o botão sempre visível no rodapé', () => {
  const previa = secao('tela-previa');
  assert.match(previa, /Seu jogo está pronto/);
  assert.match(previa, /data-editar/);
  assert.match(previa, /aria-label="Como funciona, com dados de exemplo"/);
  for (const passo of ['A lista chega no grupo.', 'Cada um confirma com um toque.', 'Você vê quem vai na tela do jogo.']) {
    assert.ok(previa.includes(passo), passo);
  }
  assert.match(previa, /Os nomes são só exemplo\./);
  assert.match(previa, /Carlos Mendes/);
  assert.doesNotMatch(previa, /Prioridade dos mensalistas/, 'grupo da web nasce sem prioridade de mensalista');
  assert.match(previa, /<div class="rodape">\s*<button class="btn" id="colocar-lista" type="button">Colocar a lista no meu grupo<\/button>/);
  assert.match(css, /\.rodape \{ position: sticky; bottom: 0;/);
});

test('animação em CSS: 14 s em loop, só transform e opacity, e parada com movimento reduzido', () => {
  const quadros = [...css.matchAll(/@keyframes ([\w-]+) \{((?:[^{}]*\{[^{}]*\})*)[^{}]*\}/g)];
  assert.ok(quadros.length >= 20);
  for (const [, nome, corpo] of quadros) {
    const propriedades = [...corpo.matchAll(/([a-z-]+)\s*:/g)].map((m) => m[1]);
    assert.ok(propriedades.every((p) => p === 'transform' || p === 'opacity'), nome + ': ' + propriedades.join(','));
  }
  const animadas = [...css.matchAll(/\.pv-[\w-]+ \{ animation: (pv-[\w-]+) ([\d.]+s) infinite;/g)];
  assert.ok(animadas.length >= 20);
  assert.ok(animadas.every((a) => a[2] === '14s'));
  assert.match(css, /@media \(prefers-reduced-motion: reduce\) \{ \.pv-a \{ animation: none !important; \}/);
  assert.match(css, /\.pv-capstatic \{ display: flex; \}/);
  // O contador do passo 3 é refeito com as vagas da pessoa, também só com transform.
  assert.match(js, /@keyframes pv-c3 \{ /);
  assert.match(js, /transform: translateY\(-/);
});

test('conta: Google principal, e-mail sempre visível, 14 dias sem cartão, cupom e sem telefone', () => {
  const conta = secao('tela-conta');
  assert.match(conta, /Passo 2 de 3 · Sua conta/);
  assert.match(conta, /Falta só a sua conta/);
  const google = conta.indexOf('id="entrar-google"');
  const email = conta.indexOf('id="abrir-email"');
  assert.ok(google > 0 && google < email);
  assert.match(conta, /class="btn primeiro" id="entrar-google"/);
  assert.match(conta, /class="btn btn-contorno segundo" id="abrir-email"/);
  assert.doesNotMatch(conta.slice(email, conta.indexOf('>', email)), /hidden/);
  assert.match(conta, /Mais rápido · sem criar senha/);
  assert.match(conta, /14 dias grátis, sem cartão/);
  assert.match(conta, /Tenho um cupom/);
  assert.match(conta, /href="\/termos\/">Termos<\/a> e a <a href="\/privacidade\/">Política de privacidade/);
  assert.doesNotMatch(html, /<input[^>]*type="tel"|autocomplete="tel|<label[^>]*>\s*(Telefone|Celular|WhatsApp)/i, 'o telefone não é pedido aqui');
  assert.match(conta, /Não deu para salvar|conta-erro/);
});

test('no Instagram e no Facebook o e-mail vira o principal, com o formulário logo abaixo', () => {
  assert.match(js, /\$\("abrir-email"\)\.className = "btn primeiro"/);
  assert.match(js, /\$\("entrar-google"\)\.className = "btn btn-contorno segundo"/);
  assert.match(css, /\.acoes\.interno \.formulario \{ order: 2; \}/);
});

test('telas são âncoras; quem volta com rascunho completo cai na prévia', () => {
  assert.match(js, /return R\.jogoCompleto\(rascunho\) \? "previa" : "jogo";/);
  assert.match(js, /window\.addEventListener\("hashchange"/);
  assert.match(js, /if \(sessao && sessao\.getItem\(C\.MARCA_REDIRECT\)\) inicial = "conta";/);
});

test('sem framework: só os scripts do Firebase (CDN fixo) e os da própria página', () => {
  const scripts = [...html.matchAll(/<script src="([^"]+)"/g)].map((m) => m[1]);
  assert.deepEqual(scripts.filter((s) => /^https:/.test(s)), [
    'https://www.gstatic.com/firebasejs/10.14.1/firebase-app-compat.js',
    'https://www.gstatic.com/firebasejs/10.14.1/firebase-auth-compat.js',
  ]);
  assert.ok(scripts.includes('../assets/firebase-config.js?v=criar'), 'a config de produção vem da landing pelo nginx');
  assert.doesNotMatch(html, /react|vue|jquery|gsap|lottie/i);
});

test('Lista no grupo: rota com o grupo e o jogo carregados, sem o conteúdo da fatia 4', () => {
  assert.match(lista, /Passo 3 de 3 · Lista no grupo/);
  assert.match(lista, /Coloque a lista no seu grupo/);
  assert.match(lista, /<script src="lista\.js\?v=1" defer><\/script>/);
  assert.match(listaJs, /"\/api\/groups\/" \+ g, pedido/);
  assert.match(listaJs, /"\/api\/groups\/" \+ g \+ "\/games\/" \+ encodeURIComponent\(jogoId\)/);
  assert.match(listaJs, /saqz:lista-carregada/);
  assert.match(js, /window\.location\.replace\("lista\/\?grupo=" \+ encodeURIComponent\(grupo\.id\) \+ "&jogo=" \+ encodeURIComponent\(jogo\.id\)\)/);
});

test('o /assinar/ devolve quem veio do /criar/ para salvar o jogo', () => {
  const assinar = ler('assinar/assinar.js');
  const assinarHtml = ler('assinar/index.html');
  assert.match(assinar, /get\("volta"\) === "criar"/);
  assert.match(assinarHtml, /id="sucesso-criar" href="\.\.\/criar\/#conta" hidden>Voltar e salvar meu jogo/);
  assert.match(assinarHtml, /id="assinante-criar" href="\.\.\/criar\/#conta" hidden>Voltar e salvar meu jogo/);
  assert.match(html, /href="\/assinar\/\?volta=criar"/);
});

test('computador: as mesmas telas em duas colunas, sem a coluna de celular, e o celular igual', () => {
  const computador = css.slice(css.indexOf('@media (min-width: 760px) {'));
  assert.match(computador, /\.app \{ max-width: none;/);
  assert.match(computador, /grid-template-columns: minmax\(0, 1fr\) clamp\(360px, 38%, 440px\)/);
  assert.match(computador, /max-width: 1120px;/);
  assert.match(computador, /\.painel > \.ao-vivo,\s*\.painel > \.como-funciona,\s*\.painel > \.resumo \{ grid-column: 2;/);
  assert.match(computador, /#tela-conta > \.conteudo > \.cartao-jogo \{ display: none; \}/);
  assert.match(computador, /dialog\.folha \{ margin: auto; max-width: 480px;/);
  // Fora do computador a lista ao vivo e o resumo não aparecem: o celular segue o desenho.
  assert.match(css, /^\.ao-vivo, \.resumo \{ display: none; \}/m);
  assert.match(html, /<form class="tela painel" id="form-jogo"/);
  assert.match(html, /<section class="tela painel" id="tela-previa"/);
  assert.match(html, /<section class="tela painel" id="tela-conta"/);
  assert.match(html, /<aside class="ao-vivo"[\s\S]*data-vivo="quando"[\s\S]*data-vivo="local"[\s\S]*data-vivo="vagas"/);
  assert.match(html, /<aside class="resumo"[\s\S]*data-resumo="quando"[\s\S]*data-resumo="onde"[\s\S]*data-editar>Editar o jogo/);
});
