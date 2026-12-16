// Onboarding da web (/criar/): regras da página que vêm do canvas "5 · Nova ordem" e do pedido do PO.
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ler = (arquivo) => fs.readFileSync(path.join(__dirname, '..', arquivo), 'utf8');
const html = ler('criar/index.html').replace(/\r\n/g, '\n');
const css = ler('criar/criar.css');
const js = ler('criar/criar.js');
const lista = ler('criar/lista/index.html');
const listaJs = ler('criar/lista/lista.js');

function secao(id) {
  const inicio = html.indexOf('id="' + id + '"');
  assert.ok(inicio > 0, id);
  return html.slice(inicio, html.indexOf('</section>\n\n', inicio) > 0 ? html.indexOf('</section>\n\n', inicio) : undefined);
}

test('o jogo tem quatro perguntas, na ordem do formulário, com avanço e volta', () => {
  const jogo = secao('tela-jogo');
  assert.match(jogo, /Passo 1 de 3 · Seu jogo/);
  assert.deepEqual([...jogo.matchAll(/class="pergunta" id="passo-([a-z]+)"/g)].map(m => m[1]),
    ['jogo', 'vagas', 'modalidade', 'quando']);
  assert.match(jogo, /id="avanco" value="1" max="4"/);
  assert.match(jogo, /id="numero-pergunta" aria-hidden="true">1 de 4</);
  assert.match(jogo, /id="anterior"/);
  assert.match(jogo, /id="grupo-nome" maxlength="80"/);
  assert.match(jogo, /id="grupo-vagas" inputmode="numeric"/);
  assert.match(jogo, /<button type="button" value="18">18 vagas<\/button>/);
  assert.equal((jogo.match(/name="esporte"/g) || []).length, 3);
  assert.equal((jogo.match(/name="dia"/g) || []).length, 7);
  assert.match(jogo, /id="horario" type="button" [^>]*aria-controls="agenda"/);
  assert.match(jogo, /id="local"/);
  assert.match(jogo, /type="submit"><span id="continuar">Continuar/);
});

test('horário sem calendário, data calculada, recorrência opcional e busca de quadra antes da conta', () => {
  const jogo = secao('tela-jogo');
  assert.doesNotMatch(html, /id="abrir-data"|id="calendario"|type="date"/);
  assert.match(jogo, /id="data-jogo" role="status"/);
  assert.match(jogo, /Tem toda semana\?/);
  assert.match(jogo, /name="semanal" value="sim"/);
  assert.match(jogo, /name="semanal" value="nao" checked/);
  assert.match(html, /id="horas" inputmode="numeric"/);
  assert.match(html, /id="minutos" inputmode="numeric"/);
  assert.match(html, /<dialog[^>]*id="agenda"[^>]*aria-labelledby="agenda-titulo"/);
  assert.match(jogo, /id="local"[^>]*role="combobox"[^>]*aria-controls="sugestoes-local"/);
  assert.match(jogo, /id="sugestoes-local" role="listbox" aria-label="Quadras no Brasil"/);
  assert.doesNotMatch(jogo, /alternar-locais|Buscar outros locais/);
  assert.match(jogo, /translate="no">Google Maps/);
  assert.match(html, /src="agenda\.js[^"]*" defer[\s\S]*src="lugares\.js[^"]*" defer[\s\S]*src="criar\.js/);
});

test('a cobrança não é perguntada no onboarding: nem pergunta, nem editor; fica para depois da lista', () => {
  assert.doesNotMatch(html, /name="(cobranca|diaria)"|id="passo-valor"|id="(grupo|ajuste)-(mensal|valor|diaria|vencimento)"|data-vencimento/);
  assert.doesNotMatch(html, /Como a galera paga|Mensalidade|Diária/);
  assert.doesNotMatch(js, /ligarCobranca|pintarCobranca|"valor"/);
  assert.doesNotMatch(css, /#passo-valor|\.cobrancas|\.precos|\.vencimento/);
  assert.doesNotMatch(lista, /Complete o seu grupo no app/);
});

test('a marca usa os SVGs oficiais da landing, inclusive na prévia e na lista', () => {
  for (const arquivo of ['saqz-logo-negativo.svg', 'saqz-logo.svg']) {
    assert.equal(ler('criar/' + arquivo), ler('../landing-page/assets/' + arquivo));
  }
  assert.match(html, /class="logo"[^>]*src="saqz-logo-negativo\.svg" alt="Saqz"/);
  assert.match(lista, /class="logo"[^>]*src="\.\.\/saqz-logo-negativo\.svg" alt="Saqz"/);
  assert.match(secao('tela-previa'), /src="saqz-logo-negativo\.svg"/);
  assert.match(secao('tela-previa'), /src="saqz-logo\.svg"/);
});

test('prévia: título, cartão com Editar, celular de exemplo e o botão sempre visível no rodapé', () => {
  const previa = secao('tela-previa');
  assert.match(previa, /Seu jogo está pronto/);
  assert.match(previa, /class="cartao-jogo" role="group" aria-label="Resumo do jogo"/);
  assert.match(previa, /aria-label="Como funciona, com dados de exemplo"/);
  for (const passo of ['A lista chega no grupo.', 'Cada um confirma com um toque.', 'Você vê quem vai na tela do jogo.']) {
    assert.ok(previa.includes(passo), passo);
  }
  assert.match(previa, /Os nomes são só exemplo\./);
  assert.match(previa, /Carlos Mendes/);
  assert.doesNotMatch(previa, /Prioridade dos mensalistas/, 'grupo da web nasce sem prioridade de mensalista');
  assert.match(previa, /<div class="rodape">\s*<button class="btn" id="colocar-lista" type="button">Salvar meu grupo e continuar<\/button>/);
  // O que vem depois do toque: um cadastro rápido, antes de a lista ir ao grupo.
  assert.match(previa, /<p class="nota" id="previa-cadastro">Salve com Google, Apple ou e-mail\. \d+ dias grátis, sem cartão\.<\/p>/);
  assert.match(css, /\.rodape \{ position: sticky; bottom: 0;/);
});

test('prévia e conta compartilham o ingresso com vagas, horário, local, repetição e edição', () => {
  const modelo = html.match(/<template id="modelo-cartao-jogo">([\s\S]*?)<\/template>/)[1];
  assert.equal((html.match(/class="cartao-jogo"/g) || []).length, 2);
  for (const campo of ['titulo', 'modalidade', 'diaHora', 'onde', 'vagas']) {
    assert.ok(modelo.includes('data-resumo="' + campo + '"'), campo);
  }
  assert.match(modelo, /data-semanal hidden/);
  assert.match(modelo, /data-editar aria-label="Editar o jogo" aria-haspopup="dialog" aria-controls="ajuste"/);
  assert.match(js, /\$\("modelo-cartao-jogo"\)\.content\.cloneNode\(true\)/);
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

test('conta: Google principal, e-mail sempre visível, 21 dias sem cartão, cupom e celular no cadastro', () => {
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
  assert.match(conta, /21 dias grátis, sem cartão/);
  assert.match(conta, /Tenho um cupom/);
  assert.match(conta, /id="ver-email-senha"[^>]*aria-label="Mostrar senha"[^>]*aria-pressed="false"/);
  // Termos e Privacidade do saqz.app em aba nova: não tiram a pessoa do fluxo (e valem também fora do saqz.app).
  assert.match(conta, /<a href="https:\/\/saqz\.app\/termos\/" target="_blank" rel="noopener">Termos<\/a> e a <a href="https:\/\/saqz\.app\/privacidade\/" target="_blank" rel="noopener">Política de privacidade/);
  assert.doesNotMatch(html, /href="\/(termos|privacidade)\/"/);
  assert.equal((html.match(/type="tel"/g) || []).length, 1);
  assert.match(conta, /id="form-email"[\s\S]*id="telefone-cadastro"[\s\S]*<label for="telefone">Seu WhatsApp com DDD<\/label>/);
  assert.match(conta, /id="telefone" type="tel"[^>]*autocomplete="tel-national"[^>]*required/);
  assert.match(conta, /Para receber avisos sobre seu grupo e seus jogos\./);
  assert.match(conta, /id="conta-conectada"[\s\S]*id="telefone-perfil" hidden/);
  assert.match(conta, /Não deu para salvar|conta-erro/);
});

test('textos da conferência do PO: o cupom não diz que nada foi criado, e a pergunta do exemplo segue o dia do jogo', () => {
  // A conta já existe quando o cupom é recusado: só o jogo não foi salvo.
  assert.match(js, /CUPOM_INVALIDO: \["O cupom não foi aceito\.", "Confira o código ou apague para seguir sem ele\. Seu jogo ainda não foi salvo e continua aqui\."\]/);
  assert.doesNotMatch(js, /Nada foi criado e o seu jogo/);
  assert.match(html, /color: #111B21;" data-demo="pergunta">Quinta tem jogo\?<\/span>/);
});

test('Apple na conta e no "Entre para continuar": preta, com o logo, depois do Google; no iPhone vem primeiro', () => {
  const lista = ler('criar/lista/index.html');
  const botao = /<button class="btn btn-apple apple" id="entrar-apple" type="button"><svg[^>]*viewBox="0 0 24 24" fill="currentColor"[^>]*><path[^>]*\/><\/svg>Continuar com a Apple<\/button>/;
  assert.match(html, botao);
  assert.match(lista, botao);
  // A ordem: Google (e a nota dele), Apple, e-mail; no iPhone e no iPad a Apple sobe para o topo.
  assert.match(css, /\.acoes \.primeiro \{ order: 1; \}\s*\.acoes \.primeiro-nota \{ order: 2; \}\s*\.acoes \.apple \{ order: 3; \}\s*\.acoes \.segundo \{ order: 4; \}/);
  assert.match(css, /\.acoes\.apple-primeiro \.apple \{ order: 0; \}/);
  assert.match(css, /\.btn-apple \{ background: #000000; color: #FFFFFF; font-family: -apple-system,/);
  assert.match(js, /\} else if \(C\.aparelhoApple\(navigator\)\) \{\s*\/\/[^\n]*\n[^\n]*\n\s*\$\("acoes-entrar"\)\.classList\.add\("apple-primeiro"\);/);
  assert.match(js, /provedorApple: function \(\) \{ return C\.criarProvedorApple\(window\.firebase\); \}/);
  assert.match(js, /\$\("entrar-apple"\)\.addEventListener\("click", function \(\) \{ if \(!ocupado\(\)\) fluxo\.comApple\(\); \}\);/);
  // Avisos: a Apple que falhou e o e-mail que já tem conta por outro caminho; e o e-mail oculto não aparece.
  assert.match(js, /APPLE: \["Não deu para entrar com a Apple\.", "Tente de novo ou continue com e-mail\. O seu jogo continua aqui\."\]/);
  assert.match(js, /OUTRA_FORMA: \["Este e-mail já tem conta no Saqz por outro caminho\."/);
  assert.match(js, /"Conectado como " \+ C\.contaVisivel\(usuario\) \+ "\."/);
});

test('no Instagram e no Facebook o e-mail vira o principal, com o formulário logo abaixo', () => {
  assert.match(js, /\$\("abrir-email"\)\.className = "btn primeiro"/);
  assert.match(js, /\$\("entrar-google"\)\.className = "btn btn-contorno segundo"/);
  assert.match(css, /\.acoes\.interno \.formulario \{ order: 2; \}/);
});

test('telas são âncoras e a volta do provedor preserva a conta', () => {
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

function secaoDaLista(id) {
  const inicio = lista.indexOf('id="' + id + '"');
  assert.ok(inicio > 0, id);
  const fim = lista.indexOf('\n    </section>', inicio);
  return lista.slice(inicio, fim > 0 ? fim : undefined);
}

test('Lista no WhatsApp: campo com Colar e opções de envio automático ou manual', () => {
  const tela = secaoDaLista('tela-lista');
  assert.ok(tela.includes('Passo 3 de 3 · Lista no grupo'));
  assert.match(tela, /<h1 id="lista-titulo"[^>]*>Lista no WhatsApp<\/h1>/);
  assert.ok(tela.includes('O Saqz entra no grupo e envia a lista de cada jogo automaticamente.'));
  assert.doesNotMatch(tela, /lista-salvo|Conta criada/);
  assert.doesNotMatch(js + listaJs, /saqz-criar-salvo/);
  assert.ok(tela.includes('<label for="link-grupo">Link de convite do grupo</label>'));
  assert.match(tela, /<button class="colar" id="colar" type="button">[\s\S]*?Colar\s*<\/button>/);
  assert.ok(tela.includes('<span class="so-campo">Vincular e enviar lista</span>'));
  assert.ok(tela.includes('<a class="link" href="#eu-mando" id="ir-eu-mando"><span class="so-campo">Prefiro enviar manualmente</span>'));
  assert.match(css, /#ir-eu-mando \{ font-size: 14px;/);
  // O Colar usa a área de transferência quando o navegador deixa; senão, o campo comum com a dica.
  assert.match(listaJs, /navigator\.clipboard/);
  assert.match(listaJs, /typeof area\.readText !== "function"/);
  assert.ok(tela.includes('Toque e segure no campo e escolha Colar.'));
});

test('a ajuda começa fechada entre Colar e a confirmação, com os passos e a dica para quem não vê o convite', () => {
  const tela = secaoDaLista('tela-lista');
  const ajuda = tela.match(/<details class="ajuda-link so-campo">([\s\S]*?)<\/details>/);
  assert.ok(ajuda);
  assert.ok(tela.indexOf('id="colar"') < ajuda.index);
  assert.ok(ajuda.index < tela.indexOf('id="colocar"'));
  assert.match(ajuda[1], /<summary[^>]*>[\s\S]*?Não sei como fazer[\s\S]*?Ver passo a passo[\s\S]*?Fechar passo a passo[\s\S]*?<\/summary>/);
  assert.match(ajuda[1], /<ol class="guia-zap"/);
  const passos = ajuda[1].match(/<ol class="passos"[^>]*>([\s\S]*?)<\/ol>/);
  assert.ok(passos);
  assert.deepEqual([...passos[1].matchAll(/<li>([\s\S]*?)<\/li>/g)].map((m) =>
    m[1].replace(/<[^>]+>/g, '').trim().replace(/^\d+\s*/, '')), [
    'Abra o grupo do jogo no WhatsApp.',
    'Toque no nome do grupo, lá em cima.',
    'Toque em Convidar via link.',
    'Toque em Copiar link.',
    'Volte a esta tela do Saqz e toque em Colar.',
  ]);
  assert.ok(ajuda[1].includes('Não achou “Convidar via link”?'));
  assert.ok(ajuda[1].includes('Peça o link a quem administra o grupo.'));
});

test('espera da aprovação (Nova-lista-pendente): a mesma tela e o mesmo campo, conferir repete o PUT', () => {
  const tela = secaoDaLista('tela-lista');
  assert.ok(tela.includes('Quase lá'));
  assert.ok(tela.includes('Falta um admin aprovar o Saqz'));
  assert.ok(tela.includes('Já aprovaram, conferir'));
  assert.ok(tela.includes('<span class="so-pendente">Prefiro mandar eu</span>'));
  assert.match(css, /#tela-lista\[data-estado="campo"\] \.so-pendente,\s*#tela-lista\[data-estado="pendente"\] \.so-campo \{ display: none !important; \}/);
  // O mesmo PUT vincula e confere a aprovação. A volta à página lê o GET do vínculo.
  assert.equal((listaJs.match(/api\("PUT", rotaDoGrupo\(\) \+ "\/whatsapp-binding"/g) || []).length, 1);
  assert.match(listaJs, /api\("GET", g \+ "\/whatsapp-binding"\)/);
  // Na volta, o link vem do GET do vínculo (vale em outro navegador) ou do que ficou guardado neste.
  assert.match(listaJs, /linkDoPedido = \(r\[2\]\.ok && r\[2\]\.dados && L\.linkDoGrupo\(r\[2\]\.dados\.inviteLink\)\) \|\| "";/);
  assert.match(listaJs, /if \(pendente && !campo\.value\) campo\.value = linkDoPedido \|\| registro\.link \|\| "";/);
});

test('Eu mando a lista (Nova-lista-eu-mando): texto do backend, compartilhar do celular ou wa.me', () => {
  const tela = secaoDaLista('tela-eu-mando');
  assert.ok(tela.includes('Mande a lista você mesmo'));
  assert.ok(tela.includes('Abrimos o WhatsApp com a lista e o convite prontos. Você escolhe o grupo e envia.'));
  assert.ok(tela.includes('A mensagem que vai'));
  assert.ok(tela.includes('Neste modo, a cada jogo você manda a lista por este mesmo botão. Com o Saqz no grupo, ela sai sozinha.'));
  assert.match(tela, /<button class="btn" id="mandar" type="button" disabled>[\s\S]*?Abrir o WhatsApp e escolher o grupo/);
  assert.match(tela, /<button class="btn btn-contorno" id="copiar-mensagem" type="button" disabled>[\s\S]*?Copiar mensagem/);
  assert.match(tela, /id="ir-pronto-copiado" hidden>Já enviei no grupo · ver confirmados/);
  assert.ok(tela.includes('Colocar o Saqz no grupo'));
  assert.match(listaJs, /api\("POST", rotaDoJogo\(\) \+ "\/whatsapp-share", \{ requestId: pedidoDoJogo\(\) \}\)/);
  assert.match(listaJs, /L\.compartilhar\(mensagem\.texto, \{ navigator: navigator, telaDeToque: telaDeToque\(\), abrir: abrirNoWhatsApp \}\)/);
  // O texto do backend é desenhado com textContent, nunca como HTML.
  assert.doesNotMatch(listaJs, /innerHTML|insertAdjacentHTML|outerHTML/);
});

test('Pronto (Nova-pronto): placar, quem confirmou e o app, sem repetir o cadastro', () => {
  const tela = secaoDaLista('tela-pronto');
  assert.ok(tela.includes('Seu grupo está pronto!'));
  for (const rotulo of ['<dt>Vão</dt>', '<dt>Espera</dt>', '<dt>Não vai</dt>']) assert.ok(tela.includes(rotulo), rotulo);
  assert.doesNotMatch(tela, /form-avisos|Receber os avisos|id="telefone"|type="tel"|pular-avisos|avisos-ok/);
  assert.doesNotMatch(listaJs, /\/api\/session\/profile|salvarTelefone|pintarAvisos/);
  assert.ok(tela.includes('<h2>Quem confirmou</h2>'));
  assert.match(tela, /Seu vôlei na palma da mão[\s\S]*Baixar o app[\s\S]*Gerenciar pelo navegador/);
  // A sugestão de completar fica depois de quem confirmou, sem disputar com a lista.
  assert.ok(tela.indexOf('id="baixar-app"') > tela.indexOf('<h2>Quem confirmou</h2>'));
  assert.match(listaJs, /api\("GET", rotaDoJogo\(\) \+ "\/attendance\/roster"\)/);
  // Atualiza sozinho a cada 30 s com a aba à vista e ao voltar a ela, sem exagero.
  assert.match(listaJs, /var ATUALIZAR_MS = 30000;/);
  assert.match(listaJs, /document\.addEventListener\("visibilitychange", voltouParaAba\)/);
  assert.match(listaJs, /if \(Date\.now\(\) - ultimaLista > 5000\) \{\s*atualizarLista\(\);\s*conferirTeste\(\);/);
});

test('quem volta outro dia cai no Pronto: o grupo fica guardado e o /criar/ sem rascunho manda para lá', () => {
  assert.match(lista, /😍 Vou, me confirma!<\/span>\s*<span class="bolha-botao">😢 Não conseguirei ir!<\/span>\s*<span class="bolha-botao">👥 Chamar convidado<\/span>/);
  assert.match(lista, /<script src="\.\.\/conta\.js\?v=5" defer><\/script>\s*<script src="logica\.js\?v=6" defer><\/script>\s*<script src="lista\.js\?v=16" defer><\/script>/);
  assert.match(listaJs, /var guardado = L\.lerGrupo\(local\);/);
  assert.match(js, /var GRUPO_CRIADO = "saqz-criar-grupo";/);
  assert.match(js, /if \(grupoJaCriado\(params\)\) \{ window\.location\.replace\("lista\/"\); return; \}/);
  assert.match(js, /window\.location\.replace\("lista\/\?grupo=" \+ encodeURIComponent\(grupo\.id\) \+ "&jogo=" \+ encodeURIComponent\(jogo\.id\)\)/);
  assert.ok(lista.includes('<a class="link outro-grupo" href="../#jogo">Criar outro grupo</a>'));
});

test('computador: Lista e Eu mando com a mensagem ao lado; Pronto com quem confirmou ao lado do acesso ao app', () => {
  const ultimo = css.slice(css.indexOf('@media (min-width: 760px) {'));
  assert.match(ultimo, /#tela-eu-mando \.mensagem-aqui \{ display: none; \}/);
  assert.match(ultimo, /grid-template-columns: minmax\(0, 1\.1fr\) minmax\(0, 1fr\);/);
  assert.match(ultimo, /\.pronto-corpo > \.confirmados \{ grid-column: 1; grid-row: 1 \/ span 5; \}/);
  assert.match(ultimo, /\.pronto-corpo > :not\(\.confirmados\) \{ grid-column: 2; margin-bottom: 20px; \}/);
  assert.match(lista, /<section class="tela painel" id="tela-lista"[\s\S]*?<aside class="ao-vivo"[\s\S]*?Assim chega no seu grupo/);
  assert.match(lista, /<section class="tela painel" id="tela-eu-mando"[\s\S]*?<aside class="ao-vivo"[\s\S]*?data-mensagem/);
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
  assert.match(computador, /\.app \{[^}]*max-width: 1480px;/);
  assert.match(computador, /grid-template-columns: minmax\(0, 1fr\) var\(--lado\)/);
  assert.match(computador, /max-width: 1120px;/);
  assert.match(computador, /\.painel > \.ao-vivo,\s*\.painel > \.como-funciona,\s*\.painel > \.resumo \{ grid-column: 2;/);
  assert.match(computador, /#tela-conta > \.conteudo > \.cartao-jogo \{ display: none; \}/);
  assert.match(computador, /dialog\.folha \{ margin: auto; max-width: 480px;/);
  // Fora do computador a lista ao vivo e o resumo não aparecem: o celular segue o desenho.
  assert.match(css, /^\.ao-vivo, \.resumo \{ display: none; \}/m);
  assert.match(html, /<form class="tela painel" id="form-jogo"/);
  assert.match(html, /<section class="tela painel" id="tela-previa"/);
  assert.match(html, /<section class="tela painel" id="tela-conta"/);
  assert.match(html, /<aside class="ao-vivo"[\s\S]*data-vivo="nome"[\s\S]*data-vivo="quando"[\s\S]*data-vivo="local"[\s\S]*data-vivo="vagas"/);
  assert.match(html, /<aside class="resumo"[\s\S]*data-resumo="quando"[\s\S]*data-resumo="onde"[\s\S]*data-editar>Editar o jogo/);
});
