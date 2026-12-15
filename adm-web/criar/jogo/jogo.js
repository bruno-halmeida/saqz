// Página do jogo (saqz.app/criar/jogo/): a tela dos dois links do WhatsApp.
//   ?convidado=<código>  Chamar convidado (lista de espera, taxa por conta de quem chama).
//   ?acerto=<código>     Pagar o próprio jogo ou a mensalidade (Pix copia e cola e QR, ou cartão na página do Asaas).
// Login, sessão e troca de conta pelo conta.js (o mesmo do /criar/ e do /criar/lista/). As regras estão em logica.js e
// fluxos.js; aqui só se desenha o estado deles. Tudo entra na página por textContent e atributos fixos, nunca por HTML.
// Nada daqui escreve em console, medição ou endereço de terceiros: o código do link e o token ficam entre o navegador e o Saqz.
(function () {
  "use strict";

  var L = window.SaqzJogo;
  var F = window.SaqzJogoFluxos;
  var C = window.SaqzConta;
  var config = window.SAQZ_FIREBASE_CONFIG || {};

  var TELAS = ["carregando", "erro", "entrar", "convidado", "acerto"];

  function $(id) { return document.getElementById(id); }
  function armazenamento(nome) {
    try {
      var s = window[nome];
      s.setItem("saqz-teste", "1");
      s.removeItem("saqz-teste");
      return s;
    } catch (ignorado) {
      return null;
    }
  }
  function focar(el) { if (!el) return; try { el.focus({ preventScroll: true }); } catch (ignorado) { el.focus(); } }
  function agora() { return Date.now(); }

  var sessao = armazenamento("sessionStorage");
  var link = null;
  var auth = null;
  var usuario = null;
  var contaCarregada = null;
  var fluxo = null;
  var pedidos = null;
  var entrada = null;
  var entrando = false;
  var emailAberto = false;
  var avisoDeSessao = false;
  var interno = Boolean(C && C.navegadorInterno(navigator.userAgent));
  var tela = null;
  var ultimoPasso = "";

  // ---------- Telas e cabeçalho ----------
  function mostrarTela(nome) {
    TELAS.forEach(function (t) { $("t-" + t).hidden = t !== nome; });
    if (tela !== nome) window.scrollTo(0, 0);
    tela = nome;
  }
  function cabecalho(dados) {
    $("hero-grupo").textContent = dados.grupo || "Saqz";
    $("titulo").textContent = dados.titulo;
    $("hero-quando").textContent = dados.quando || "";
    $("hero-local").textContent = dados.local || "";
    $("hero-sub").hidden = !(dados.quando || dados.local);
    document.title = dados.titulo + " · Saqz";
  }
  function tituloDoLink() {
    return link && link.tipo === "acerto" ? "Pagamento" : "Chamar convidado";
  }
  function cabecalhoPadrao() { cabecalho({ grupo: "Saqz", titulo: tituloDoLink() }); }
  function aoMudarDePasso(passo, idDoTitulo) {
    if (ultimoPasso === passo) return;
    ultimoPasso = passo;
    window.scrollTo(0, 0);
    focar($(idDoTitulo));
  }

  // ---------- Erros e carregando ----------
  function pintarCarregando(texto) {
    mostrarTela("carregando");
    $("carregando-texto").textContent = texto;
  }
  /** erro: { titulo, texto, tentar, trocar, acao } (fluxos.js) ou o mesmo montado aqui, para o que acontece antes dos fluxos. */
  function pintarErro(erro) {
    mostrarTela("erro");
    $("erro-titulo").textContent = erro.titulo;
    $("erro-texto").textContent = erro.texto;
    $("erro-tentar").hidden = !erro.tentar;
    $("erro-trocar").hidden = !(erro.trocar && usuario);
    $("erro-tentar").setAttribute("data-acao", erro.acao || "iniciar");
    aoMudarDePasso("erro:" + erro.titulo, "erro-titulo");
  }
  function erroDeInicio(titulo, texto, tentar) {
    cabecalhoPadrao();
    $("conta").hidden = !usuario;
    pintarErro({ titulo: titulo, texto: texto, tentar: Boolean(tentar), trocar: false, acao: "recarregar" });
  }
  function repetir() {
    var acao = $("erro-tentar").getAttribute("data-acao");
    if (acao === "recarregar" || !fluxo) { window.location.reload(); return; }
    if (acao === "verificar") { if (fluxo.verificar) fluxo.verificar(); else fluxo.recarregar(); return; }
    if (acao === "carregar") { if (fluxo.recarregar) fluxo.recarregar(); else fluxo.verificar(); return; }
    fluxo.iniciar();
  }

  // ---------- Entrar ----------
  function pintarEntrar() {
    $("entrar-entrando").hidden = !entrando;
    $("entrar-acoes").hidden = entrando;
    $("entrar-form-email").hidden = !emailAberto;
    $("entrar-abrir-email").setAttribute("aria-expanded", String(emailAberto));
    $("entrar-sessao").hidden = !avisoDeSessao;
  }
  function mostrarEntrar() {
    cabecalhoPadrao();
    $("conta").hidden = true;
    if (!entrada) {
      erroDeInicio("Entre na sua conta para continuar", "Não deu para carregar o login agora. Recarregue a página.", true);
      return;
    }
    $("entrar-sub").textContent = link && link.tipo === "acerto"
      ? "Use a mesma conta do Saqz que você usa no grupo. Só você vê a sua cobrança."
      : "Use a mesma conta do Saqz que você usa no grupo.";
    mostrarTela("entrar");
    pintarEntrar();
    aoMudarDePasso("entrar", "entrar-titulo");
  }
  function erroDaEntrada(texto) {
    $("entrar-erro-texto").textContent = texto || "";
    $("entrar-erro").hidden = !texto;
  }
  function erroDoCampoDeEntrada(id, texto) {
    $("erro-" + id).textContent = texto || "";
    $("erro-" + id).hidden = !texto;
    $("entrada-" + id).classList.toggle("invalida", Boolean(texto));
    if (texto) $(id).setAttribute("aria-invalid", "true"); else $(id).removeAttribute("aria-invalid");
  }
  function aoAvisoDaEntrada(evento) {
    if (evento.tipo === "entrando") { entrando = true; erroDaEntrada(""); $("erro-entrar-form").hidden = true; }
    else if (evento.tipo === "livre") { entrando = false; }
    else if (evento.tipo === "entrou") { entrando = false; return; } // onAuthStateChanged segue com a conta
    else if (evento.tipo === "erro") {
      entrando = false;
      if (evento.login) {
        emailAberto = true;
        $("erro-entrar-form").textContent = L.erroDaEntrada(evento.codigo);
        $("erro-entrar-form").hidden = false;
      } else {
        erroDaEntrada(L.erroDaEntrada(evento.codigo));
      }
    }
    if (tela === "entrar") pintarEntrar();
  }
  function entrarComEmail(evento) {
    evento.preventDefault();
    if (!entrada || entrada.ocupado()) return;
    var email = $("entrar-email").value.trim();
    var senha = $("entrar-senha").value;
    erroDoCampoDeEntrada("entrar-email", /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) ? "" : "Confira o e-mail.");
    erroDoCampoDeEntrada("entrar-senha", senha ? "" : "Digite a sua senha.");
    $("erro-entrar-form").hidden = true;
    if (!$("erro-entrar-email").hidden) { focar($("entrar-email")); return; }
    if (!$("erro-entrar-senha").hidden) { focar($("entrar-senha")); return; }
    entrada.comEmail(email, senha);
  }
  function prepararEntrada() {
    if (!C || !auth) return;
    entrada = C.criarEntrada({
      auth: auth,
      provedorApple: function () { return C.criarProvedorApple(window.firebase); },
      provedorGoogle: function () {
        var provedor = new window.firebase.auth.GoogleAuthProvider();
        provedor.setCustomParameters({ prompt: "select_account" });
        return provedor;
      },
      sessao: sessao,
      aviso: aoAvisoDaEntrada,
    });
    if (interno) {
      // No Instagram e no Facebook o Google recusa o login: o e-mail vira o principal, com o formulário aberto.
      $("entrar-acoes").classList.add("interno");
      $("entrar-abrir-email").className = "btn primeiro";
      $("entrar-google").className = "btn btn-contorno segundo";
      $("entrar-google-nota").className = "nota segundo-nota";
      $("entrar-google-nota").textContent = "Neste navegador o Google não deixa entrar. Use o e-mail.";
      $("entrar-google-nota").hidden = false;
      emailAberto = true;
    } else if (C.aparelhoApple(navigator)) {
      // No iPhone e no iPad a Apple vem primeiro, como no /criar/.
      $("entrar-acoes").classList.add("apple-primeiro");
      $("entrar-google").className = "btn btn-contorno primeiro";
    }
    $("entrar-google").addEventListener("click", function () { if (!entrada.ocupado()) entrada.comGoogle(); });
    $("entrar-apple").addEventListener("click", function () { if (!entrada.ocupado()) entrada.comApple(); });
    $("entrar-abrir-email").addEventListener("click", function () {
      emailAberto = !emailAberto || interno;
      pintarEntrar();
      if (emailAberto) focar($("entrar-email"));
    });
    $("ver-entrar-senha").addEventListener("click", function () {
      var campo = $("entrar-senha");
      var botao = $("ver-entrar-senha");
      var mostrarAgora = botao.getAttribute("aria-pressed") !== "true";
      campo.setAttribute("type", mostrarAgora ? "text" : "password");
      botao.setAttribute("aria-pressed", String(mostrarAgora));
      botao.setAttribute("aria-label", mostrarAgora ? "Ocultar senha" : "Mostrar senha");
      botao.textContent = mostrarAgora ? "Ocultar" : "Mostrar";
    });
    $("entrar-form-email").addEventListener("submit", entrarComEmail);
    // Volta do Google ou da Apple pelo redirecionamento (a janela não abriu): a marca é desta página.
    entrada.retomarLogin();
  }

  // ---------- Conta, sessão e troca de conta ----------
  function pintarConta(user) {
    $("conta-texto").textContent = "Você entrou como " + C.contaVisivel(user);
    $("conta").hidden = false;
  }
  function encerrarFluxo() {
    if (fluxo) fluxo.encerrar();
    fluxo = null;
    ultimoPasso = "";
    ultimoConvidado = "";
    ultimoAcerto = "";
  }
  /** Troca de conta: sai, esquece os pedidos desta conta e volta ao login do mesmo link. */
  function trocarConta() {
    if (!auth || (entrada && entrada.ocupado())) return;
    encerrarFluxo();
    if (pedidos) pedidos.limpar();
    avisoDeSessao = false;
    Promise.resolve().then(function () { return auth.signOut(); }).catch(function () {
      erroDeInicio("Não deu para sair agora", "Recarregue a página e tente de novo.", true);
    });
  }
  /** O servidor recusou o token mesmo depois de renovado: sai e pede o login de novo (sem perder o link). */
  function sessaoExpirou() {
    encerrarFluxo();
    avisoDeSessao = true;
    Promise.resolve().then(function () { return auth.signOut(); }).catch(function () {
      erroDeInicio("Sua sessão terminou", "Recarregue a página e entre de novo.", true);
    });
  }

  // ---------- Compartilhar e copiar ----------
  function telaDeToque() {
    try { return window.matchMedia("(pointer: coarse)").matches; } catch (ignorado) { return false; }
  }
  function abrirNoWhatsApp(url) {
    var janela = null;
    try { janela = window.open(url, "_blank", "noopener"); } catch (ignorado) {}
    if (janela) return;
    window.location.href = url;
  }
  function copiarPorCampo(texto) {
    if (!document.body || typeof document.execCommand !== "function") return false;
    var temp = document.createElement("textarea");
    temp.value = texto;
    temp.setAttribute("readonly", "");
    temp.style.position = "fixed";
    temp.style.opacity = "0";
    document.body.appendChild(temp);
    var copiou = false;
    try { temp.select(); copiou = Boolean(document.execCommand("copy")); } catch (ignorado) {}
    document.body.removeChild(temp);
    return copiou;
  }
  function copiarTexto(texto) {
    var area = navigator.clipboard;
    if (area && typeof area.writeText === "function") {
      try {
        return Promise.resolve(area.writeText(texto)).then(function () { return true; }, function () { return copiarPorCampo(texto); });
      } catch (ignorado) {}
    }
    return Promise.resolve(copiarPorCampo(texto));
  }
  function desenharMensagem(alvo, texto) {
    while (alvo.firstChild) alvo.removeChild(alvo.firstChild);
    var corpo = document.createElement("span");
    corpo.className = "bolha-texto";
    String(texto || "").split("\n").forEach(function (linha, i) {
      if (i > 0) corpo.appendChild(document.createElement("br"));
      corpo.appendChild(document.createTextNode(linha));
    });
    var hora = document.createElement("span");
    hora.className = "bolha-hora";
    hora.textContent = "agora";
    alvo.appendChild(corpo);
    alvo.appendChild(hora);
  }

  // ---------- Convidado ----------
  var ultimoConvidado = "";
  var ultimasPosicoes = "";
  var ultimaMensagem = "";
  function erroDoCampo(nome, texto) {
    $("erro-" + nome).textContent = texto || "";
    $("erro-" + nome).hidden = !texto;
    $("entrada-" + nome).classList.toggle("invalida", Boolean(texto));
    var campo = $(nome === "nome" ? "nome-convidado" : "posicao-convidado");
    if (texto) campo.setAttribute("aria-invalid", "true"); else campo.removeAttribute("aria-invalid");
  }
  function montarPosicoes(posicoes) {
    var chave = posicoes.map(function (p) { return p.valor; }).join(",");
    $("campo-posicao").hidden = posicoes.length === 0;
    if (chave === ultimasPosicoes) return;
    ultimasPosicoes = chave;
    var select = $("posicao-convidado");
    while (select.firstChild) select.removeChild(select.firstChild);
    var vazio = document.createElement("option");
    vazio.value = "";
    vazio.textContent = "Escolha a posição";
    select.appendChild(vazio);
    posicoes.forEach(function (p) {
      var opcao = document.createElement("option");
      opcao.value = p.valor;
      opcao.textContent = p.rotulo;
      select.appendChild(opcao);
    });
  }
  function pintarFormulario(e) {
    $("convidado-taxa").textContent = e.taxa ? e.taxa.texto : "";
    montarPosicoes(e.posicoes);
    erroDoCampo("nome", e.campos.nome);
    erroDoCampo("posicao", e.campos.posicao);
    $("convidado-aviso").hidden = !e.aviso;
    $("convidado-aviso-texto").textContent = e.aviso ? e.aviso.texto : "";
    $("convidado-enviar").disabled = e.enviando;
    $("convidado-enviar").setAttribute("aria-busy", String(e.enviando));
    $("convidado-enviar-texto").textContent = e.enviando ? "Adicionando…" : "Adicionar à lista de espera";
    $("nome-convidado").disabled = e.enviando;
    $("posicao-convidado").disabled = e.enviando;
    if (!e.enviando) {
      if (e.campos.nome) focar($("nome-convidado"));
      else if (e.campos.posicao) focar($("posicao-convidado"));
    }
  }
  function pintarSucesso(e) {
    var c = e.convidado;
    $("sucesso-titulo").textContent = c.nome + (c.status === "CONFIRMED" ? " está confirmado" : " entrou na lista de espera");
    $("sucesso-detalhe").textContent = [e.grupo, e.quando, c.posicao].filter(Boolean).join(" · ");
    $("sucesso-aviso").textContent = c.status === "CONFIRMED"
      ? "Você pode avisar a pessoa agora."
      : "A vaga ainda não está confirmada. " + (e.taxa ? e.taxa.texto + " " : "") + "Você pode avisar a pessoa agora.";
    if (ultimaMensagem !== e.mensagem) {
      ultimaMensagem = e.mensagem;
      desenharMensagem($("convite-bolha"), e.mensagem);
      $("convite-caixa").hidden = true;
      $("convite-ver").setAttribute("aria-expanded", "false");
      $("convite-ver").textContent = "Ver a mensagem";
      $("convite-copiado").hidden = true;
      $("convite-nao-copiou").hidden = true;
    }
  }
  function pintarConvidado(e) {
    if (e.tela === "carregando") { pintarCarregando("Abrindo o seu convite…"); return; }
    if (e.tela === "erro") { cabecalhoPadrao(); pintarErro(e.erro); return; }
    cabecalho({ grupo: e.grupo, titulo: "Chamar convidado", quando: e.quando, local: e.local });
    mostrarTela("convidado");
    $("convidado-sem-resposta").hidden = e.tela !== "sem-resposta";
    $("convidado-form").hidden = e.tela !== "formulario";
    $("convidado-sucesso").hidden = e.tela !== "sucesso";
    if (e.tela === "formulario") pintarFormulario(e);
    if (e.tela === "sucesso") pintarSucesso(e);
    if (ultimoConvidado !== e.tela) {
      ultimoConvidado = e.tela;
      focar($({ "sem-resposta": "sem-resposta-titulo", formulario: "form-titulo", sucesso: "sucesso-titulo" }[e.tela]));
      window.scrollTo(0, 0);
    }
  }
  function ligarConvidado() {
    $("convidado-form").addEventListener("submit", function (evento) {
      evento.preventDefault();
      if (fluxo && fluxo.enviar) fluxo.enviar($("nome-convidado").value, $("posicao-convidado").value);
    });
    $("nome-convidado").addEventListener("input", function () { erroDoCampo("nome", ""); });
    $("posicao-convidado").addEventListener("change", function () { erroDoCampo("posicao", ""); });
    $("convidado-verificar").addEventListener("click", function () { if (fluxo && fluxo.verificar) fluxo.verificar(); });
    $("convite-whatsapp").addEventListener("click", function () {
      if (!fluxo || !fluxo.estado) return;
      var mensagem = fluxo.estado().mensagem;
      if (!mensagem) return;
      // Só no toque da pessoa: o WhatsApp abre para ela escolher o contato e enviar. Nada sai daqui sozinho.
      L.compartilhar(mensagem, { navigator: navigator, telaDeToque: telaDeToque(), abrir: abrirNoWhatsApp });
    });
    $("convite-ver").addEventListener("click", function () {
      var abrir = $("convite-caixa").hidden;
      $("convite-caixa").hidden = !abrir;
      $("convite-ver").setAttribute("aria-expanded", String(abrir));
      $("convite-ver").textContent = abrir ? "Ocultar a mensagem" : "Ver a mensagem";
    });
    $("convite-copiar").addEventListener("click", function () {
      if (!fluxo || !fluxo.estado) return;
      copiarTexto(fluxo.estado().mensagem).then(function (ok) {
        $("convite-copiado").hidden = !ok;
        $("convite-nao-copiou").hidden = ok;
      });
    });
    $("convidado-outro").addEventListener("click", function () {
      $("nome-convidado").value = "";
      $("posicao-convidado").value = "";
      if (fluxo && fluxo.outro) fluxo.outro();
      focar($("nome-convidado"));
    });
  }

  // ---------- Acerto ----------
  var ultimoAcerto = "";
  function limpar(elemento) { while (elemento.firstChild) elemento.removeChild(elemento.firstChild); }
  function pintarResumo(resumo) {
    var lista = $("resumo-linhas");
    limpar(lista);
    lista.hidden = !resumo.exibirLinhas;
    (resumo.exibirLinhas ? resumo.linhas : []).forEach(function (linha) {
      var item = document.createElement("li");
      var rotulo = document.createElement("span");
      rotulo.textContent = linha.rotulo;
      var valor = document.createElement("strong");
      valor.textContent = linha.valor;
      item.appendChild(rotulo);
      item.appendChild(valor);
      lista.appendChild(item);
    });
    $("resumo-total").textContent = resumo.total;
    $("resumo-destinatario").textContent = resumo.destinatario;
  }
  function pintarRecorrencia(recorrencia) {
    $("acerto-recorrencia").hidden = !recorrencia;
    if (!recorrencia) return;
    $("recorrencia-titulo").textContent = recorrencia.titulo;
    $("recorrencia-texto").textContent = recorrencia.texto;
    var dados = $("recorrencia-dados");
    limpar(dados);
    recorrencia.dados.forEach(function (d) {
      var termo = document.createElement("dt");
      termo.textContent = d.rotulo;
      var valor = document.createElement("dd");
      valor.textContent = d.valor;
      dados.appendChild(termo);
      dados.appendChild(valor);
    });
  }
  function textoDaEspera(e) {
    var c = e.codigo;
    if (c.preparando) {
      if (e.pausado) return "O pagamento ainda está sendo preparado. Toque em “Conferir de novo” para ver se já ficou pronto.";
      return c.metodo === "PIX" ? "Gerando o código Pix…" : "Preparando a página segura do cartão…";
    }
    if (e.pausado) return "Paramos de conferir sozinhos. Se você já pagou, toque em “Já paguei, conferir”.";
    return c.metodo === "PIX"
      ? "Esperando o pagamento. Pague no app do seu banco; a baixa sai sozinha."
      : "Esperando a confirmação do cartão. Se fechou a página, toque de novo em “Abrir a página segura do cartão”.";
  }
  function pintarPagamento(e) {
    var pix = e.metodo === "PIX";
    var fase = e.fase;
    var codigo = e.codigo;
    var ocupadoAgora = fase === "gerando" || fase === "pendente";
    $("acerto-pagamento").hidden = !e.podePagar;
    if (!e.podePagar) return;

    // Meio de pagar: os que o servidor liberou. Com um só, não há o que escolher.
    var dois = e.metodos.length > 1;
    $("metodos-campo").hidden = !dois;
    $("metodo-pix").hidden = e.metodos.indexOf("PIX") < 0;
    $("metodo-cartao").hidden = e.metodos.indexOf("CARD") < 0;
    Array.prototype.forEach.call(document.getElementsByName("metodo"), function (radio) {
      radio.checked = radio.value === e.metodo;
      radio.disabled = fase === "gerando" || fase === "pendente" || fase === "aguardando";
    });
    $("painel-pix").hidden = !pix;
    $("painel-cartao").hidden = pix;

    // Aviso do passo (erro, informação).
    var aviso = $("acerto-aviso");
    aviso.hidden = !e.aviso;
    if (e.aviso) {
      aviso.className = "aviso " + (e.aviso.tipo === "erro" ? "erro" : "info");
      $("acerto-aviso-texto").textContent = e.aviso.texto;
    }

    // Pix: o código só aparece depois do toque; o QR e o copia e cola vêm da resposta, validados em logica.js.
    var comPix = Boolean(codigo && codigo.pix);
    $("pix-antes").hidden = comPix || fase === "aguardando";
    $("pix-depois").hidden = !comPix;
    $("gerar-pix").disabled = ocupadoAgora;
    if (comPix) {
      $("pix-payload").value = codigo.pix.payload;
      $("pix-qr-caixa").hidden = !codigo.pix.imagem;
      if (codigo.pix.imagem) $("pix-qr").setAttribute("src", "data:image/png;base64," + codigo.pix.imagem);
    } else {
      $("pix-payload").value = "";
      $("pix-qr").removeAttribute("src");
      $("pix-copiado").hidden = true;
      $("pix-nao-copiou").hidden = true;
    }

    // Cartão: CPF só se o servidor ainda não tem; o link do Asaas só se for https do Asaas.
    var comCartao = Boolean(codigo && codigo.cartaoUrl && L.urlDoCartaoValida(codigo.cartaoUrl));
    $("cartao-antes").hidden = comCartao || fase === "aguardando";
    $("cartao-depois").hidden = !comCartao;
    $("campo-cpf").hidden = e.temCpf;
    if (e.temCpf) $("cpf").value = "";
    erroDoCpf(e.cpfErro);
    $("continuar-cartao").disabled = ocupadoAgora;
    if (comCartao) $("abrir-cartao").setAttribute("href", codigo.cartaoUrl);
    else $("abrir-cartao").setAttribute("href", "#");

    $("acerto-gerando").hidden = !ocupadoAgora;
    $("gerando-texto").textContent = fase === "pendente" ? "Confirmando o seu pedido…" : "Gerando o pagamento…";
    $("acerto-espera").hidden = fase !== "aguardando";
    if (fase === "aguardando") {
      $("espera-texto").textContent = textoDaEspera(e);
      $("conferir-agora").textContent = codigo.preparando ? "Conferir de novo" : "Já paguei, conferir";
    }
    $("acerto-expirado").hidden = fase !== "expirado";
  }
  function erroDoCpf(texto) {
    $("erro-cpf").textContent = texto || "";
    $("erro-cpf").hidden = !texto;
    $("entrada-cpf").classList.toggle("invalida", Boolean(texto));
    if (texto) $("cpf").setAttribute("aria-invalid", "true"); else $("cpf").removeAttribute("aria-invalid");
  }
  function pintarAcerto(e) {
    if (e.tela === "carregando") { pintarCarregando("Abrindo o seu pagamento…"); return; }
    if (e.tela === "erro") { cabecalhoPadrao(); pintarErro(e.erro); return; }
    cabecalho({ grupo: e.grupo, titulo: e.cabecalho.titulo, quando: e.cabecalho.assunto });
    mostrarTela("acerto");
    var comResumo = Boolean(e.resumo) && (e.tela === "pagar" || e.tela === "inativo");
    $("acerto-resumo").hidden = !comResumo;
    if (comResumo) pintarResumo(e.resumo);
    $("acerto-vazio").hidden = e.tela !== "vazio";
    $("acerto-inativo").hidden = e.tela !== "inativo";
    $("acerto-pago").hidden = e.tela !== "pago";
    $("acerto-pagar").hidden = e.tela !== "pagar";
    // A recorrência aparece com a mensalidade em aberto e também quando o mês do link ainda não tem cobrança.
    pintarRecorrencia(e.tela === "vazio" || e.tela === "pagar" ? e.recorrencia : null);
    if (e.tela === "inativo") $("inativo-texto").textContent = e.inativo;
    if (e.tela === "pago") {
      $("pago-texto").textContent = (e.resumo ? e.resumo.total + " · " + e.resumo.assunto + ". " : "") + "O organizador já vê no caixa do grupo.";
    }
    if (e.tela === "pagar") pintarPagamento(e);
    var passo = e.tela;
    if (ultimoAcerto !== passo) {
      ultimoAcerto = passo;
      focar($({ vazio: "vazio-titulo", inativo: "inativo-titulo", pago: "pago-titulo", pagar: "titulo" }[e.tela]));
      window.scrollTo(0, 0);
    }
  }
  function ligarAcerto() {
    Array.prototype.forEach.call(document.getElementsByName("metodo"), function (radio) {
      radio.addEventListener("change", function () { if (radio.checked && fluxo && fluxo.escolher) fluxo.escolher(radio.value); });
    });
    $("gerar-pix").addEventListener("click", function () { if (fluxo && fluxo.gerar) fluxo.gerar(); });
    $("continuar-cartao").addEventListener("click", function () { if (fluxo && fluxo.gerar) fluxo.gerar({ cpf: $("cpf").value }); });
    $("cpf").addEventListener("input", function () {
      $("cpf").value = L.formatarCpf($("cpf").value);
      erroDoCpf("");
    });
    $("cpf").addEventListener("keydown", function (evento) {
      if (evento.key === "Enter") { evento.preventDefault(); if (fluxo && fluxo.gerar) fluxo.gerar({ cpf: $("cpf").value }); }
    });
    $("copiar-pix").addEventListener("click", function () {
      var texto = $("pix-payload").value;
      if (!texto) return;
      copiarTexto(texto).then(function (ok) {
        $("pix-copiado").hidden = !ok;
        $("pix-nao-copiou").hidden = ok;
        if (!ok) { $("pix-payload").focus(); $("pix-payload").select(); }
      });
    });
    $("conferir-agora").addEventListener("click", function () { if (fluxo && fluxo.retomar) fluxo.retomar(); });
    $("trocar-metodo").addEventListener("click", function () { if (fluxo && fluxo.voltar) fluxo.voltar(); });
    $("novo-codigo").addEventListener("click", function () { if (fluxo && fluxo.recarregar) fluxo.recarregar(); });
  }

  // ---------- Início ----------
  /** Com a conta, abre o fluxo do link. A API é chamada só daqui para a frente, nunca antes do login. */
  function comecar(user) {
    var quem = user;
    var api = L.criarApi({
      base: config.apiBaseUrl,
      fetch: function (url, opcoes) { return window.fetch(url, opcoes); },
      token: function (renovar) { return quem.getIdToken(Boolean(renovar)); },
    });
    pedidos = L.criarPedidos(sessao, agora);
    var comuns = { api: api, codigo: link.codigo, pedidos: pedidos, agora: agora, sessaoExpirou: sessaoExpirou };
    if (link.tipo === "convidado") {
      comuns.pintar = pintarConvidado;
      fluxo = F.criarConvidado(comuns);
    } else {
      comuns.pintar = pintarAcerto;
      comuns.uuid = function () { return L.uuid(); };
      fluxo = F.criarAcerto(comuns);
    }
    pintarCarregando(link.tipo === "convidado" ? "Abrindo o seu convite…" : "Abrindo o seu pagamento…");
    fluxo.iniciar();
  }
  function voltouParaAba() {
    if (document.visibilityState === "hidden" || !fluxo || !fluxo.retomar) return;
    fluxo.retomar();
  }
  function ligar() {
    $("trocar-conta").addEventListener("click", trocarConta);
    $("erro-tentar").addEventListener("click", repetir);
    $("erro-trocar").addEventListener("click", trocarConta);
    ligarConvidado();
    ligarAcerto();
    document.addEventListener("visibilitychange", voltouParaAba);
    window.addEventListener("focus", voltouParaAba);
  }

  function iniciar() {
    link = L.lerLink(window.location.search, sessao, agora);
    ligar();
    if (link.erro) {
      erroDeInicio(
        link.erro === "invalido" ? "Este link está incompleto" : "Abra o link pelo botão do WhatsApp",
        "Volte ao WhatsApp e toque no botão de novo. Se continuar assim, peça ao organizador para mandar o aviso outra vez.",
        false,
      );
      return;
    }
    cabecalhoPadrao();
    // O código sai do endereço (histórico, captura de tela, compartilhamento da página) assim que a aba o guarda.
    if (link.daUrl && L.guardarLink(sessao, link, agora)) {
      try { window.history.replaceState(null, "", window.location.pathname); } catch (ignorado) {}
    }
    try {
      if (!window.firebase || !config.apiKey || !F || !L) throw new Error("sem firebase");
      if (!window.firebase.apps.length) {
        window.firebase.initializeApp({ apiKey: config.apiKey, authDomain: config.authDomain, projectId: config.projectId });
      }
      auth = window.firebase.auth();
      if (config.authEmulatorUrl) auth.useEmulator(config.authEmulatorUrl, { disableWarnings: true });
    } catch (ignorado) {
      erroDeInicio("Não deu para carregar agora", "Confira a internet e recarregue a página.", true);
      return;
    }
    prepararEntrada();
    pintarCarregando("Abrindo o seu link…");
    auth.onAuthStateChanged(function (user) {
      if (!user) {
        encerrarFluxo();
        usuario = null;
        contaCarregada = null;
        mostrarEntrar();
        return;
      }
      usuario = user;
      if (contaCarregada === user.uid) return;
      contaCarregada = user.uid;
      avisoDeSessao = false;
      entrando = false;
      encerrarFluxo();
      pintarConta(user);
      comecar(user);
    });
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", iniciar); else iniciar();
})();
