// Lista no grupo e Pronto (saqz.app/criar/lista/?grupo=…&jogo=…), fatia 4 do onboarding na web. Canvas "5 · Nova ordem":
// Nova-lista e Nova-lista-pendente (a mesma tela, o mesmo campo), Nova-lista-eu-mando e Nova-pronto.
// - Lista no grupo: o link do grupo do WhatsApp vai no PUT do whatsapp-binding. 200 vai ao Pronto (a lista sai no grupo
//   pela fila); 202 espera a aprovação, e o "conferir" repete o mesmo PUT; o GET do vínculo diz em que pé está.
// - Eu mando a lista: o texto pronto vem de POST .../whatsapp-share e sai pelo compartilhar do celular ou pelo wa.me.
// - Pronto mostra o placar, as confirmações ao vivo e o acesso ao app.
//
// Sem sessão (saiu para copiar o link no WhatsApp, outro navegador, sessão vencida): a tela de entrar, com o mesmo login
// do /criar/ (conta.js); depois de entrar, a página volta ao passo do grupo. Conta que não é dona do grupo: avisa.
(function () {
  "use strict";

  // Prévia explícita para QA até a ativação do experimento no Remote Config.
  if (new URLSearchParams(window.location.search).get("guia") === "visual") {
    document.getElementById("tela-lista").classList.add("guia-visual");
    document.getElementById("colar").append(" link do grupo");
  }

  var L = window.SaqzLista;
  var M = window.SaqzMedicao;
  var C = window.SaqzConta;
  var SALVO = "saqz-criar-salvo";
  var PEDIDO = "saqz-criar-eu-mando";
  var UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
  var ATUALIZAR_MS = 30000;
  var CONFERIR_PENDENTE_MS = 15000;
  var TITULOS = {
    lista: "Coloque a lista no seu grupo · Saqz",
    pendente: "Quase lá · Saqz",
    entrar: "Entre para continuar · Saqz",
    grupos: "Meus grupos · Saqz",
    "eu-mando": "Mande a lista você mesmo · Saqz",
  };
  var TELAS = ["carregando", "entrar", "grupos", "lista", "eu-mando", "pronto"];

  function $(id) { return document.getElementById(id); }
  function todos(seletor) { return Array.prototype.slice.call(document.querySelectorAll(seletor)); }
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

  var local = armazenamento("localStorage");
  var sessao = armazenamento("sessionStorage");
  var params = new URLSearchParams(window.location.search);
  var config = window.SAQZ_FIREBASE_CONFIG || {};
  var base = String(config.apiBaseUrl || "").replace(/\/$/, "");

  // O botão do lembrete de teste também abre em outro aparelho, sem cadastro salvo no navegador.
  var meusGrupos = params.has("gestao");
  var registro = null;
  var auth = null;
  var usuario = null;
  // A conta cuja carga já começou: outra conta (entrou de novo com outra) carrega de novo.
  var contaCarregada = null;
  // Entrar de novo (conta.js): "parado" | "entrando"; interno = navegador do Instagram ou do Facebook.
  var entrada = null;
  var entrando = false;
  var emailAberto = false;
  var interno = Boolean(C && C.navegadorInterno(navigator.userAgent));
  var grupo = null;
  var jogo = null;
  var conta = null;
  var vinculo = "nenhum";
  var grupoDoWhatsApp = "";
  // Link do convite do pedido que espera aprovação, devolvido pelo GET do vínculo (vale em outro navegador).
  var linkDoPedido = "";
  var tela = null;
  var ocupado = false;
  var mensagem = null;
  var buscandoMensagem = false;
  var buscandoLista = false;
  var ultimaLista = 0;
  var ultimaConferencia = 0;
  var relogio = null;
  var relogioPendente = null;
  var relogioCopiado = null;

  // ---------- Medição ----------
  // Um evento por passo (Lista no grupo, ligada, esperando aprovação, Eu mando, enviada, Pronto), uma vez por grupo neste
  // navegador (medicao.js), pelo saqzTrack da landing. A medição nunca atrapalha a tela.
  var medidor = M ? M.criarMedidor({
    track: function (nome, params) { if (window.saqzTrack) window.saqzTrack(nome, params); },
    armazenamento: local,
  }) : null;
  function medir(nome) { try { if (medidor && nome && registro) medidor.passo(nome, registro.groupId); } catch (ignorado) {} }

  // ---------- API ----------
  function api(metodo, caminho, corpo) {
    return Promise.resolve().then(function () { return usuario.getIdToken(); }).then(function (token) {
      var opcoes = { method: metodo, headers: { Authorization: "Bearer " + token } };
      if (corpo !== undefined) {
        opcoes.headers["Content-Type"] = "application/json";
        opcoes.body = JSON.stringify(corpo);
      }
      return window.fetch(base + caminho, opcoes);
    }).then(function (resposta) {
      return resposta.text().then(function (texto) {
        var dados = null;
        try { dados = texto ? JSON.parse(texto) : null; } catch (ignorado) {}
        return { status: resposta.status, ok: resposta.ok, dados: dados };
      });
    }).catch(function () { return { status: 0, ok: false, dados: null }; });
  }
  function rotaDoGrupo() { return "/api/groups/" + encodeURIComponent(registro.groupId); }
  function rotaDoJogo() { return rotaDoGrupo() + "/games/" + encodeURIComponent(jogo.id); }

  function guardar() { registro = L.guardarGrupo(local, registro) || registro; }
  function atualizarUrl() {
    var busca = "?grupo=" + encodeURIComponent(registro.groupId) + "&jogo=" + encodeURIComponent(registro.gameId);
    try { history.replaceState(null, "", window.location.pathname + busca + window.location.hash); } catch (ignorado) {}
  }

  // ---------- Carga ----------
  function erroDeCarga(texto, comCriar) {
    mostrar("carregando");
    $("carregando").hidden = true;
    $("carregando-erro-texto").textContent = texto;
    $("carregando-erro-acao").hidden = !comCriar;
    $("carregando-erro").hidden = false;
  }
  /** 401 da API: sai da conta e a tela de entrar aparece (onAuthStateChanged); depois de entrar, volta ao mesmo passo. */
  function sessaoVencida() {
    pararAtualizacao();
    pararEsperaPendente();
    if (!auth) { erroDeCarga("Sua sessão terminou. Recarregue a página e entre de novo na sua conta.", false); return; }
    Promise.resolve().then(function () { return auth.signOut(); }).catch(function () {
      erroDeCarga("Sua sessão terminou. Recarregue a página e entre de novo na sua conta.", false);
    });
  }

  /** O que a gravação da conta deixou (fatia 2): o aviso "Conta criada. O jogo de quinta, 3/12 está salvo." */
  function lerSalvo() {
    try {
      var salvo = JSON.parse((sessao && sessao.getItem(SALVO)) || "null");
      return salvo && salvo.groupId === registro.groupId ? salvo : null;
    } catch (ignorado) {
      return null;
    }
  }

  function listarGrupos() {
    var quem = usuario;
    mostrar("carregando");
    $("carregando").hidden = false;
    $("carregando-erro").hidden = true;
    var opcoes = $("grupos-opcoes");
    while (opcoes.firstChild) opcoes.removeChild(opcoes.firstChild);
    $("grupos-aviso").textContent = "";
    api("PUT", "/api/session").then(function (resposta) {
      if (quem !== usuario) return;
      if (resposta.status === 401) { sessaoVencida(); return; }
      if (!resposta.ok || !resposta.dados || !Array.isArray(resposta.dados.memberships)) {
        erroDeCarga("Não deu para buscar seus grupos agora. Recarregue a página.", false);
        return;
      }
      var grupos = resposta.dados.memberships.filter(function (g) {
        return g && UUID.test(g.groupId) && (g.role === "OWNER" || g.role === "ADMIN");
      });
      $("grupos-sub").textContent = grupos.length
        ? "Escolha um grupo para conferir a lista do próximo jogo e a conexão com o WhatsApp."
        : "Não encontramos grupos que você organiza nesta conta.";
      $("grupos-criar").hidden = grupos.length > 0;
      var buscando = false;
      grupos.forEach(function (g) {
        var botao = document.createElement("button");
        botao.type = "button";
        botao.className = "btn";
        botao.style.whiteSpace = "normal";
        botao.style.overflowWrap = "anywhere";
        botao.textContent = g.groupName || "Abrir grupo";
        botao.addEventListener("click", function () {
          if (buscando || quem !== usuario) return;
          buscando = true;
          var aviso = $("grupos-aviso");
          aviso.textContent = "Buscando o próximo jogo…";
          api("GET", "/api/groups/" + g.groupId + "/games").then(function (lista) {
            if (quem !== usuario) return;
            buscando = false;
            if (lista.status === 401) { sessaoVencida(); return; }
            if (!lista.ok || !Array.isArray(lista.dados)) {
              aviso.textContent = "Não deu para buscar os jogos. Toque no grupo para tentar de novo.";
              return;
            }
            var proximo = L.jogoAtual(null, lista.dados, Date.now());
            if (!proximo || !UUID.test(proximo.id)) {
              aviso.textContent = "Nenhum jogo aberto neste grupo. Agende o próximo jogo no Saqz para enviar a lista.";
              return;
            }
            window.location.href = "?grupo=" + g.groupId + "&jogo=" + proximo.id;
          });
        });
        opcoes.appendChild(botao);
      });
      mostrar("grupos", true);
    });
  }

  function carregar() {
    var g = rotaDoGrupo();
    var quem = usuario;
    mostrar("carregando");
    $("carregando").hidden = false;
    $("carregando-erro").hidden = true;
    Promise.all([
      api("GET", g),
      api("GET", g + "/games/" + encodeURIComponent(registro.gameId)),
      api("GET", g + "/whatsapp-binding"),
      api("PUT", "/api/session"),
    ]).then(function (r) {
      if (usuario !== quem) return null;
      if (r[0].status === 401 || r[1].status === 401) { sessaoVencida(); return null; }
      // Grupo de outra conta (ou da qual é só atleta): o grupo guardado fica, para quem entrar com a conta certa.
      var deOutraConta = [403, 404].indexOf(r[0].status) >= 0 || [403, 404].indexOf(r[1].status) >= 0 ||
        (r[0].ok && !L.donoDoGrupo(r[0].dados));
      if (deOutraConta) { mostrarOutraConta(); return null; }
      if (!r[0].ok || !r[1].ok) { erroDeCarga("Não deu para carregar o seu jogo agora. Recarregue a página.", false); return null; }
      grupo = r[0].dados;
      if (grupo.name && registro.nome !== grupo.name) { registro.nome = grupo.name; guardar(); }
      jogo = r[1].dados;
      conta = r[3].ok ? r[3].dados : null;
      vinculo = r[2].ok ? L.estadoDoVinculo(r[2].dados) : "nenhum";
      grupoDoWhatsApp = (r[2].ok && r[2].dados && r[2].dados.groupName) || "";
      linkDoPedido = (r[2].ok && r[2].dados && L.linkDoGrupo(r[2].dados.inviteLink)) || "";
      if (L.jogoAberto(jogo, Date.now())) return true;
      // Outro dia: o jogo guardado já passou; o Pronto mostra o próximo da série.
      return api("GET", g + "/games").then(function (lista) {
        if (lista.ok && Array.isArray(lista.dados)) jogo = L.jogoAtual(jogo, lista.dados, Date.now());
        return true;
      });
    }).then(function (pronto) {
      if (!pronto || usuario !== quem) return;
      if (registro.gameId !== jogo.id) { registro.gameId = jogo.id; guardar(); atualizarUrl(); }
      pintarComum();
      // Quem volta com o grupo já ligado (ou aprovado depois da espera) conta aqui; a resposta do PUT conta em colocar().
      medir(M && M.vinculoDaLista(vinculo));
      mostrar(telaPelaAncora());
    });
  }

  // ---------- Telas ----------
  function ancora() { return String(window.location.hash || "").replace(/^#/, ""); }
  function telaPelaAncora() {
    var pedida = ancora();
    var calculada = L.telaInicial(vinculo, registro, null);
    if (pedida === "eu-mando") return "eu-mando";
    if (pedida === "lista" && vinculo !== "ativo") return vinculo === "pendente" ? "pendente" : "lista";
    if (pedida === "pronto" && (vinculo === "ativo" || registro.modo === "eu-mando")) return "pronto";
    return calculada;
  }
  function irPara(destino, trocar) {
    var alvo = destino === "pendente" ? "lista" : destino;
    if (trocar) {
      try { history.replaceState(null, "", window.location.pathname + window.location.search + "#" + alvo); } catch (ignorado) {}
      mostrar(destino, true);
    } else if (ancora() === alvo) {
      mostrar(destino, true);
    } else {
      window.location.hash = alvo;
    }
  }
  function mostrar(destino, focarTitulo) {
    var secao = destino === "pendente" ? "lista" : destino;
    var mudou = tela !== destino;
    tela = destino;
    TELAS.forEach(function (nome) { $("tela-" + nome).hidden = nome !== secao; });
    if (TITULOS[destino]) document.title = TITULOS[destino];
    if (secao === "lista") pintarLista(); else pararEsperaPendente();
    if (destino === "eu-mando") prepararMensagem();
    if (destino === "pronto") pintarPronto(); else pararAtualizacao();
    if (mudou && destino !== "carregando") {
      medir(M && M.telaDaLista(destino));
      window.scrollTo(0, 0);
      if (focarTitulo) {
        var titulo = {
          entrar: "entrar-titulo", grupos: "grupos-titulo", lista: "lista-titulo", pendente: "pendente-titulo", "eu-mando": "eu-mando-titulo", pronto: "pronto-titulo",
        }[destino];
        focar($(titulo));
      }
    }
  }

  function pintarComum() {
    var nome = (conta && conta.user && conta.user.displayName) || (usuario && usuario.displayName) || "";
    var avatar = L.iniciais(nome);
    $("lista-avatar").textContent = avatar;
    $("lista-avatar").hidden = !avatar;
    var exemplo = L.exemploDaLista({
      dono: nome,
      modalidade: grupo.profile && grupo.profile.modality,
      data: jogo.localDate,
      hora: jogo.localTime,
      local: jogo.venue && jogo.venue.name,
      quadra: jogo.venue && jogo.venue.court,
      endereco: jogo.venue && jogo.venue.address,
      vagas: jogo.capacity,
    });
    todos('[data-exemplo="intro"]').forEach(function (el) { el.textContent = exemplo.intro; });
    todos('[data-exemplo="jogo"]').forEach(function (el) { el.textContent = exemplo.jogo; });
    todos('[data-exemplo="local"]').forEach(function (el) { el.textContent = exemplo.local; });
    todos('[data-exemplo="vagas"]').forEach(function (el) { el.textContent = exemplo.vagas; });
    todos('[data-exemplo="endereco"]').forEach(function (el) { el.textContent = exemplo.endereco; });
    todos('[data-exemplo="confirmados"]').forEach(function (el) { el.textContent = exemplo.confirmados.join("\n"); });
  }

  // ---------- Lista no grupo e espera da aprovação ----------
  function pintarLista() {
    var pendente = vinculo === "pendente";
    $("tela-lista").setAttribute("data-estado", pendente ? "pendente" : "campo");
    document.title = TITULOS[pendente ? "pendente" : "lista"];
    var salvo = lerSalvo();
    if (salvo && !pendente) {
      var dia = L.diaCurto(salvo.data);
      $("lista-salvo-texto").textContent = (salvo.contaNova ? "Conta criada. " : "") + (dia ? "O jogo de " + dia + " está salvo." : "O jogo está salvo.");
      $("lista-salvo").hidden = false;
    } else {
      $("lista-salvo").hidden = true;
    }
    var nomeZap = grupoDoWhatsApp ? " " + grupoDoWhatsApp : "";
    var avisoVinculo = "";
    if (vinculo === "quebrado") avisoVinculo = "O Saqz saiu do grupo do WhatsApp" + nomeZap + ". Cole o link do grupo de novo para ele voltar.";
    if (vinculo === "desligado") avisoVinculo = "A lista no grupo do WhatsApp" + nomeZap + " está pausada. Cole o link para ligar de novo.";
    $("lista-vinculo-texto").textContent = avisoVinculo;
    $("lista-vinculo").hidden = !avisoVinculo;
    $("pendente-sub").textContent = "O Saqz pediu para entrar no " + (grupoDoWhatsApp || (grupo && grupo.name) || "grupo") + ".";
    var campo = $("link-grupo");
    if (pendente && !campo.value) campo.value = linkDoPedido || registro.link || "";
    if (pendente && tela === "pendente") iniciarEsperaPendente(); else pararEsperaPendente();
  }

  function erroDoLink(texto) {
    $("erro-link").textContent = texto;
    $("erro-link").hidden = !texto;
    $("entrada-link").classList.toggle("invalida", Boolean(texto));
    if (texto) $("link-grupo").setAttribute("aria-invalid", "true"); else $("link-grupo").removeAttribute("aria-invalid");
  }
  function erroDaLista(texto) {
    $("lista-erro-texto").textContent = texto || "";
    $("lista-erro").hidden = !texto;
  }
  function limparAvisosDaLista() {
    erroDoLink("");
    erroDaLista("");
    $("pendente-ainda").hidden = true;
    $("colar-apoio").hidden = true;
  }
  function trabalhando(sim, texto) {
    ocupado = sim;
    $("colocar").hidden = sim;
    $("colocando").hidden = !sim;
    if (texto) $("colocando-texto").textContent = texto;
  }

  function colar() {
    var area = navigator.clipboard;
    var semColar = function () { $("colar-apoio").hidden = false; focar($("link-grupo")); };
    if (!area || typeof area.readText !== "function") { semColar(); return; }
    // Chamado direto no toque: o Safari só deixa ler a área de transferência dentro do gesto.
    var leitura;
    try { leitura = area.readText(); } catch (ignorado) { semColar(); return; }
    Promise.resolve(leitura).then(function (texto) {
      limparAvisosDaLista();
      if (!String(texto || "").trim()) { semColar(); return; }
      var link = L.linkDoGrupo(texto);
      // Nunca exponha texto alheio ao convite que esteja na área de transferência.
      if (!link || !link.startsWith("https://chat.whatsapp.com/")) {
        erroDoLink("Copie o link de convite do grupo no WhatsApp ou cole manualmente no campo.");
        focar($("link-grupo"));
        return;
      }
      $("link-grupo").value = link;
      // Colar apenas preenche. O botão de confirmação autoriza entrar e publicar a lista.
    }, semColar);
  }

  function iniciarEsperaPendente() {
    if (relogioPendente) return;
    relogioPendente = window.setInterval(function () {
      if (tela === "pendente" && vinculo === "pendente" && document.visibilityState !== "hidden") {
        colocar({ silencioso: true });
      }
    }, CONFERIR_PENDENTE_MS);
  }
  function pararEsperaPendente() {
    if (relogioPendente) window.clearInterval(relogioPendente);
    relogioPendente = null;
  }

  function colocar(opcoes) {
    var silencioso = Boolean(opcoes && opcoes.silencioso);
    if (ocupado) return;
    var pendente = vinculo === "pendente";
    var digitado = $("link-grupo").value || (silencioso ? (linkDoPedido || (registro && registro.link) || "") : "");
    if (!silencioso) limparAvisosDaLista();
    if (!digitado.trim()) { if (!silencioso) { erroDoLink(L.ERROS.vazio); focar($("link-grupo")); } return; }
    var link = L.linkDoGrupo(digitado);
    if (!link) { if (!silencioso) { erroDoLink(L.ERROS.formato); focar($("link-grupo")); } return; }
    ultimaConferencia = Date.now();
    trabalhando(true, pendente ? "Conferindo no WhatsApp…" : "Colocando a lista no grupo…");
    api("PUT", rotaDoGrupo() + "/whatsapp-binding", { inviteLink: link }).then(function (r) {
      trabalhando(false);
      var res = L.resultadoDoVinculo(r.status, r.dados);
      medir(M && M.vinculoDaLista(res.tipo));
      if (res.tipo === "ativo") {
        pararEsperaPendente();
        vinculo = "ativo";
        grupoDoWhatsApp = res.grupoDoWhatsApp || grupoDoWhatsApp;
        registro.modo = "saqz";
        registro.link = null;
        guardar();
        irPara("pronto", true);
        return;
      }
      if (res.tipo === "pendente") {
        vinculo = "pendente";
        grupoDoWhatsApp = res.grupoDoWhatsApp || grupoDoWhatsApp;
        registro.link = link;
        guardar();
        tela = "pendente";
        pintarLista();
        if (pendente) {
          if (!silencioso) $("pendente-ainda").hidden = false;
          return;
        }
        window.scrollTo(0, 0);
        focar($("pendente-titulo"));
        return;
      }
      if (res.tipo === "sessao") { sessaoVencida(); return; }
      if (silencioso) return;
      if (res.erro.campo) { erroDoLink(res.erro.texto); focar($("link-grupo")); } else erroDaLista(res.erro.texto);
    });
  }

  // ---------- Eu mando a lista ----------
  /** Um pedido por jogo, guardado: tocar de novo (ou voltar outro dia) devolve o mesmo código do Vou. */
  function pedidoDoJogo() {
    var guardado = null;
    try { guardado = JSON.parse((local && local.getItem(PEDIDO)) || "null"); } catch (ignorado) {}
    if (guardado && guardado.gameId === jogo.id && UUID.test(String(guardado.requestId))) return guardado.requestId;
    var novo = window.SaqzRascunho.uuid();
    try { if (local) local.setItem(PEDIDO, JSON.stringify({ gameId: jogo.id, requestId: novo })); } catch (ignorado) {}
    return novo;
  }
  function desenharMensagem(alvo, texto) {
    while (alvo.firstChild) alvo.removeChild(alvo.firstChild);
    var corpo = document.createElement("span");
    corpo.className = "bolha-texto";
    L.partesDoTexto(texto).forEach(function (partes, i) {
      if (i > 0) corpo.appendChild(document.createElement("br"));
      partes.forEach(function (parte) {
        var el;
        if (parte.tipo === "negrito") { el = document.createElement("strong"); el.textContent = parte.valor; }
        else if (parte.tipo === "link") { el = document.createElement("span"); el.className = "bolha-link"; el.textContent = parte.valor; }
        else el = document.createTextNode(parte.valor);
        corpo.appendChild(el);
      });
    });
    var hora = document.createElement("span");
    hora.className = "bolha-hora";
    hora.textContent = "agora";
    alvo.appendChild(corpo);
    alvo.appendChild(hora);
  }
  function pintarMensagem() {
    todos("[data-mensagem]").forEach(function (alvo) { desenharMensagem(alvo, mensagem.texto); });
    $("mandar").disabled = false;
    if ($("copiar-mensagem")) $("copiar-mensagem").disabled = false;
  }
  function erroDaMensagem(texto) {
    $("eu-mando-erro-texto").textContent = texto || "";
    $("eu-mando-erro").hidden = !texto;
  }
  function prepararMensagem(depois) {
    if (mensagem && mensagem.jogo === jogo.id) { pintarMensagem(); if (depois) depois(); return; }
    if (buscandoMensagem) return;
    buscandoMensagem = true;
    $("mandar").disabled = true;
    if ($("copiar-mensagem")) $("copiar-mensagem").disabled = true;
    erroDaMensagem("");
    api("POST", rotaDoJogo() + "/whatsapp-share", { requestId: pedidoDoJogo() }).then(function (r) {
      buscandoMensagem = false;
      if (r.ok && r.dados && r.dados.text) {
        mensagem = { jogo: jogo.id, texto: r.dados.text };
        pintarMensagem();
        if (depois) depois();
        return;
      }
      if (r.status === 401) { sessaoVencida(); return; }
      erroDaMensagem(r.status === 422
        ? "Este jogo já começou ou foi cancelado. Recarregue a página para ver o próximo."
        : "Não deu para preparar a mensagem agora. Confira a internet e tente de novo.");
    });
  }
  function telaDeToque() {
    try { return window.matchMedia("(pointer: coarse)").matches; } catch (ignorado) { return false; }
  }
  function abrirNoWhatsApp(url) {
    var janela = null;
    try { janela = window.open(url, "_blank"); } catch (ignorado) {}
    if (janela) { try { janela.opener = null; } catch (ignorado) {} return; }
    window.location.href = url;
  }
  function copiarTextoParaArea(texto) {
    var area = navigator.clipboard;
    if (area && typeof area.writeText === "function") {
      try {
        return Promise.resolve(area.writeText(texto)).then(function () { return true; }, function () { return copiarPorCampo(texto); });
      } catch (ignorado) {}
    }
    return Promise.resolve(copiarPorCampo(texto));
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
    try {
      if (typeof temp.select === "function") temp.select();
      copiou = Boolean(document.execCommand("copy"));
    } catch (ignorado) {}
    document.body.removeChild(temp);
    return copiou;
  }
  function copiarMensagem() {
    var botao = $("copiar-mensagem");
    if (!mensagem || !botao || botao.disabled) return;
    erroDaMensagem("");
    copiarTextoParaArea(mensagem.texto).then(function (ok) {
      if (!ok) {
        erroDaMensagem("O navegador não deixou copiar sozinho. Selecione o texto da mensagem acima e copie.");
        return;
      }
      medir(M && M.EVENTOS.enviada);
      if (vinculo !== "ativo") { registro.modo = "eu-mando"; guardar(); }
      if ($("copiar-mensagem-texto")) $("copiar-mensagem-texto").textContent = "Mensagem copiada! Cole no grupo";
      if ($("ir-pronto-copiado")) $("ir-pronto-copiado").hidden = false;
      if (relogioCopiado && typeof window.clearTimeout === "function") window.clearTimeout(relogioCopiado);
      relogioCopiado = window.setTimeout(function () {
        if ($("copiar-mensagem-texto")) $("copiar-mensagem-texto").textContent = "Copiar mensagem";
      }, 3500);
      if (relogioCopiado && typeof relogioCopiado.unref === "function") relogioCopiado.unref();
    });
  }
  /** Abre o WhatsApp com o texto (precisa do toque da pessoa: o texto já está carregado quando o botão liga). */
  function mandar(botao) {
    if (!mensagem || botao.disabled) return;
    L.compartilhar(mensagem.texto, { navigator: navigator, telaDeToque: telaDeToque(), abrir: abrirNoWhatsApp }).then(function (resultado) {
      if (resultado === "cancelou") return;
      medir(M && M.EVENTOS.enviada);
      if (vinculo !== "ativo") { registro.modo = "eu-mando"; guardar(); }
      if (tela !== "pronto") irPara("pronto", true);
    });
  }

  // ---------- Pronto ----------
  function pintarPronto() {
    var emMaos = vinculo !== "ativo";
    $("pronto-titulo").textContent = "Seu grupo está pronto!";
    $("gerenciar-grupo").href = "/gestao/?grupo=" + encodeURIComponent(registro.groupId);
    document.title = $("pronto-titulo").textContent + " · Saqz";
    $("pronto-grupo").textContent = (grupo && grupo.name) || "Seu grupo";
    $("pronto-quando").textContent = L.quandoNoPronto(jogo.localDate, jogo.localTime);
    $("pronto-local").textContent = jogo.venue && jogo.venue.name ? " · " + jogo.venue.name : "";
    $("placar-vagas").textContent = "/" + jogo.capacity;
    $("pronto-eu-mando").hidden = !emMaos;
    $("mini-grupo").textContent = $("pronto-grupo").textContent;
    $("baixar-app").href = L.lojaDoApp(navigator.userAgent, config);
    atualizarLista();
    iniciarAtualizacao();
    conferirTeste();
    // Quem manda a lista por conta própria: o texto já vem, para o "Mandar" abrir o WhatsApp no mesmo toque.
    if (emMaos) prepararMensagem();
  }
  var buscandoTeste = false;
  function conferirTeste() {
    var modal = $("oferta-teste");
    if (buscandoTeste || modal.open || !usuario) return;
    var dono = usuario;
    buscandoTeste = true;
    api("GET", "/subscriptions/trial").then(async function (r) {
      if (dono !== usuario || tela !== "pronto") return;
      var t = r.dados;
      var aviso = $("resultado-teste");
      aviso.hidden = true;
      if (!r.ok || !t || !t.isOwner || t.status !== "ACTIVE" || !t.usage) return;
      var u = t.usage;
      var jogos = u.automaticGames || 0;
      var fim = t.daysLeft === 0 ? "Seu teste termina hoje" :
        "Seu teste termina em " + t.daysLeft + (t.daysLeft === 1 ? " dia" : " dias");
      var retaFinal = t.daysLeft != null && t.daysLeft <= 3;
      var agenda = t.scheduledCard;
      if (agenda || jogos === 1 || retaFinal) {
        aviso.hidden = false;
        $("resultado-titulo").textContent = agenda ? "Assinatura programada" :
          retaFinal ? fim : "Seu primeiro jogo com o Saqz";
        $("resultado-texto").textContent = agenda ? "Primeira cobrança em " + agenda.firstDue.split("-").reverse().join("/") + "." :
          jogos === 0 ? "Confira a conexão com o WhatsApp para enviar a primeira lista." :
          u.automaticGroup + " · " + u.automaticConfirmations + " presenças em " + jogos +
          (jogos === 1 ? " jogo com lista automática. Confira o próximo jogo." : " jogos com listas automáticas.");
        $("resultado-planos").hidden = !agenda && jogos < 2;
        $("resultado-planos").textContent = agenda ? "Gerenciar agendamento" : "Ver planos";
      }
      if (agenda || !t.offerAvailable || jogos < 2 || !modal.showModal || document.hidden) return;
      var claim = await api("POST", "/subscriptions/trial/offer");
      if (!claim.ok || dono !== usuario || tela !== "pronto") return;
      $("oferta-grupo").textContent = u.automaticGroup;
      $("oferta-jogos").textContent = $("oferta-listas").textContent = jogos;
      $("oferta-presencas").textContent = u.automaticConfirmations;
      var nomes = { TITULAR: "Titular", ORGANIZADOR: "Organizador", ILIMITADO: "Ilimitado" };
      $("oferta-valor").textContent = nomes[u.recommendedPlan] + " · " +
        (u.monthlyPriceCents / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" }) + "/mês";
      $("oferta-rateio").hidden = u.recommendedPlan !== "TITULAR";
      $("oferta-rateio").textContent = "Com 18 mensalistas, dá cerca de " +
        (u.monthlyPriceCents / 1800).toLocaleString("pt-BR", { style: "currency", currency: "BRL" }) + " por pessoa.";
      $("oferta-prazo").textContent = fim + ". Você só paga depois do teste se autorizar a assinatura.";
      $("oferta-continuar").href = "/assinar/?plano=" + encodeURIComponent(u.recommendedPlan) + "&volta=gestao";
      $("oferta-depois").onclick = function () { modal.close(); };
      var seguiu = false;
      $("oferta-continuar").onclick = function () {
        seguiu = true;
        modal.close();
        if (window.saqzTrack) window.saqzTrack("trial_offer_continue");
      };
      modal.onclose = function () { if (!seguiu && window.saqzTrack) window.saqzTrack("trial_offer_dismissed"); };
      modal.showModal();
      if (window.saqzTrack) window.saqzTrack("trial_offer_view");
    }).finally(function () { buscandoTeste = false; });
  }

  function pintarPlacar(p) {
    $("placar-vao").textContent = String(p.vao);
    $("placar-espera").textContent = String(p.espera);
    $("placar-nao-vai").textContent = String(p.naoVai);
    var lista = $("pessoas");
    var aberta = $("ver-lista").getAttribute("aria-expanded") === "true";
    while (lista.firstChild) lista.removeChild(lista.firstChild);
    p.confirmados.forEach(function (pessoa, i) {
      var item = document.createElement("li");
      if (i >= 6 && !aberta) item.hidden = true;
      var avatar = document.createElement("span");
      avatar.className = "pessoa-avatar";
      avatar.setAttribute("aria-hidden", "true");
      avatar.textContent = pessoa.iniciais;
      var texto = document.createElement("span");
      texto.className = "pessoa-texto";
      var nome = document.createElement("span");
      nome.className = "pessoa-nome";
      nome.textContent = pessoa.nome;
      var detalhe = document.createElement("span");
      detalhe.className = "pessoa-detalhe";
      detalhe.textContent = pessoa.detalhe;
      texto.appendChild(nome);
      texto.appendChild(detalhe);
      item.appendChild(avatar);
      item.appendChild(texto);
      lista.appendChild(item);
    });
    $("ver-lista").hidden = p.confirmados.length <= 6;
    $("confirmados-nota").hidden = p.confirmados.length > 1;
  }
  function atualizarLista() {
    if (buscandoLista || !jogo) return;
    buscandoLista = true;
    ultimaLista = Date.now();
    api("GET", rotaDoJogo() + "/attendance/roster").then(function (r) {
      buscandoLista = false;
      if (r.status === 401) { pararAtualizacao(); return; }
      if (!r.ok || !r.dados) return;
      pintarPlacar(L.placar(r.dados, jogo.capacity, conta && conta.user && conta.user.id));
    });
  }
  function iniciarAtualizacao() {
    if (relogio) return;
    relogio = window.setInterval(function () {
      if (tela === "pronto" && document.visibilityState !== "hidden") atualizarLista();
    }, ATUALIZAR_MS);
  }
  function pararAtualizacao() {
    if (relogio) window.clearInterval(relogio);
    relogio = null;
  }
  function voltouParaAba() {
    if (document.visibilityState === "hidden") return;
    if (tela === "pendente" && vinculo === "pendente") {
      if (Date.now() - ultimaConferencia > 4000) colocar({ silencioso: true });
      return;
    }
    if (tela !== "pronto") return;
    if (Date.now() - ultimaLista > 5000) {
      atualizarLista();
      conferirTeste();
    }
  }

  // ---------- Entrar de novo ----------
  function pintarEntrar() {
    var outra = $("tela-entrar").getAttribute("data-estado") === "outra-conta";
    $("entrar-sub").textContent = meusGrupos ? "Entre com a conta que você usa para organizar os jogos." : L.grupoSalvo(registro);
    $("entrar-entrando").hidden = !entrando;
    $("entrar-acoes").hidden = entrando || outra;
    $("entrar-form-email").hidden = !emailAberto;
    $("entrar-abrir-email").setAttribute("aria-expanded", String(emailAberto));
  }
  /** Sem sessão: a tela de entrar. Sem o conta.js (falhou ao carregar), o aviso de antes, com "Criar um grupo". */
  function mostrarEntrar() {
    if (!entrada) {
      erroDeCarga("Entre na sua conta para ver este grupo. Ele está salvo no Saqz, e o app também mostra.", true);
      return;
    }
    $("tela-entrar").setAttribute("data-estado", "entrar");
    document.title = TITULOS.entrar;
    pintarEntrar();
    mostrar("entrar", tela !== null && tela !== "carregando");
  }
  /** A conta que entrou não é dona do grupo guardado (ou é só atleta dele): avisa e oferece outra conta ou um grupo novo. */
  function mostrarOutraConta() {
    if (!entrada) { erroDeCarga("Não achamos este jogo nesta conta.", true); return; }
    $("tela-entrar").setAttribute("data-estado", "outra-conta");
    // Com o e-mail oculto da Apple, o endereço do relay não diz nada à pessoa: aparece o nome da conta.
    $("outra-conta-como").textContent = usuario ? "Você entrou como " + C.contaVisivel(usuario) + "." : "";
    $("entrar-erro").hidden = true;
    document.title = "Esta conta não é a do grupo · Saqz";
    pintarEntrar();
    mostrar("entrar");
    focar($("outra-conta-titulo"));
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
      track: function (nome, params) { try { if (window.saqzTrack) window.saqzTrack(nome, params); } catch (ignorado) {} },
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
      // No iPhone e no iPad a Apple vem primeiro, como no /criar/; o Google segue logo abaixo, em contorno.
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
    if ($("ver-entrar-senha")) {
      $("ver-entrar-senha").addEventListener("click", function () {
        var campo = $("entrar-senha");
        var botao = $("ver-entrar-senha");
        var mostrarAgora = botao.getAttribute("aria-pressed") !== "true";
        campo.type = mostrarAgora ? "text" : "password";
        campo.setAttribute("type", mostrarAgora ? "text" : "password");
        botao.setAttribute("aria-pressed", String(mostrarAgora));
        botao.setAttribute("aria-label", mostrarAgora ? "Ocultar senha" : "Mostrar senha");
        botao.textContent = mostrarAgora ? "Ocultar" : "Mostrar";
      });
    }
    $("entrar-form-email").addEventListener("submit", entrarComEmail);
    $("outra-conta-sair").addEventListener("click", function () { if (!entrada.ocupado()) entrada.sair(); });
    // Volta do Google ou da Apple pelo redirecionamento (a janela não abriu): a marca é desta página.
    entrada.retomarLogin();
  }

  // ---------- Início ----------
  function ligar() {
    ["baixar-app", "gerenciar-grupo"].forEach(function (id) {
      $(id).addEventListener("click", function () {
        try {
          if (window.saqzTrack) window.saqzTrack("group_access_click", { destination: id === "baixar-app" ? "app" : "web" });
        } catch (ignorado) {}
      });
    });
    $("colar").addEventListener("click", colar);
    $("colocar").addEventListener("click", function () { colocar(); });
    $("link-grupo").addEventListener("input", function () { if (!$("erro-link").hidden) erroDoLink(""); });
    $("link-grupo").addEventListener("keydown", function (e) { if (e.key === "Enter") { e.preventDefault(); colocar(); } });
    $("mandar").addEventListener("click", function () { mandar($("mandar")); });
    if ($("copiar-mensagem")) $("copiar-mensagem").addEventListener("click", copiarMensagem);
    $("eu-mando-de-novo").addEventListener("click", function () { prepararMensagem(); });
    $("mandar-de-novo").addEventListener("click", function () {
      var botao = $("mandar-de-novo");
      // Do Pronto: o texto atualizado (quem já confirmou) vem antes; o toque seguinte abre o WhatsApp.
      if (mensagem && mensagem.jogo === jogo.id) { mandar(botao); return; }
      prepararMensagem(function () { mandar(botao); });
    });
    $("ver-lista").addEventListener("click", function () {
      var abrir = $("ver-lista").getAttribute("aria-expanded") !== "true";
      $("ver-lista").setAttribute("aria-expanded", String(abrir));
      $("ver-lista").textContent = abrir ? "Ver menos" : "Ver lista";
      todos("#pessoas li").forEach(function (item, i) { item.hidden = !abrir && i >= 6; });
    });
    // Sem conta (tela de entrar), a âncora nova espera: depois de entrar, a carga abre o passo pedido.
    window.addEventListener("hashchange", function () { if (jogo && usuario && tela !== "entrar") mostrar(telaPelaAncora(), true); });
    document.addEventListener("visibilitychange", voltouParaAba);
    window.addEventListener("focus", voltouParaAba);
  }

  function prepararGrupo() {
    var guardado = L.lerGrupo(local);
    var grupoId = params.get("grupo") || (guardado ? guardado.groupId : "");
    var jogoId = params.get("jogo") || (guardado && guardado.groupId === grupoId ? guardado.gameId : "");
    if (!UUID.test(grupoId) || !UUID.test(jogoId)) {
      erroDeCarga("Não achamos este jogo. Crie o seu grupo pelo começo.", true);
      return;
    }
    registro = L.grupoDaPagina(guardado, grupoId, jogoId);
    guardar();
    if (!params.get("grupo")) atualizarUrl();
    return true;
  }

  function iniciar() {
    if (!meusGrupos && !prepararGrupo()) return;
    if (meusGrupos) $("grupos-sair").addEventListener("click", sessaoVencida);
    ligar();

    try {
      if (!window.firebase || !config.apiKey) throw new Error("sem firebase");
      if (!window.firebase.apps.length) {
        window.firebase.initializeApp({ apiKey: config.apiKey, authDomain: config.authDomain, projectId: config.projectId });
      }
      auth = window.firebase.auth();
      if (config.authEmulatorUrl) auth.useEmulator(config.authEmulatorUrl, { disableWarnings: true });
    } catch (ignorado) {
      erroDeCarga("Não deu para carregar agora. Confira a internet e recarregue a página.", false);
      return;
    }
    prepararEntrada();
    auth.onAuthStateChanged(function (user) {
      if (!user) {
        usuario = null;
        contaCarregada = null;
        pararAtualizacao();
        pararEsperaPendente();
        $("lista-avatar").hidden = true;
        mostrarEntrar();
        return;
      }
      usuario = user;
      if (contaCarregada === user.uid) return;
      contaCarregada = user.uid;
      if (meusGrupos) listarGrupos(); else carregar();
    });
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", iniciar); else iniciar();
})();
