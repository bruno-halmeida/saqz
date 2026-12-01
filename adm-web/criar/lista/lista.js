// "Lista no grupo" (saqz.app/criar/lista/?grupo=…&jogo=…), canvas Nova-lista. Esqueleto da fatia 2: confirma que o
// jogo está salvo e carrega o grupo e o jogo da API (GET /api/groups/{id} e /api/groups/{id}/games/{id}). Colocar a
// lista no grupo do WhatsApp é a fatia 4, que recebe os dois em window.SaqzListaNoGrupo e no evento
// "saqz:lista-carregada".
(function () {
  "use strict";

  var R = window.SaqzRascunho;
  var SALVO = "saqz-criar-salvo";
  var UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

  function $(id) { return document.getElementById(id); }

  var params = new URLSearchParams(window.location.search);
  var grupoId = params.get("grupo") || "";
  var jogoId = params.get("jogo") || "";

  function lerSalvo() {
    try {
      var salvo = JSON.parse(window.sessionStorage.getItem(SALVO) || "null");
      return salvo && salvo.groupId === grupoId && salvo.gameId === jogoId ? salvo : null;
    } catch (ignorado) {
      return null;
    }
  }

  function dataLocal(iso) {
    var partes = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(iso || ""));
    return partes ? new Date(Number(partes[1]), Number(partes[2]) - 1, Number(partes[3])) : null;
  }
  function diaDa(data) {
    return R.DIAS.filter(function (d) { return d.js === data.getDay(); })[0];
  }

  /** dados: nome, modalidade, data (AAAA-MM-DD), hora, local, vagas, diaria (centavos ou null), contaNova. */
  function pintar(dados) {
    var data = dataLocal(dados.data);
    if (data) {
      var dia = diaDa(data);
      $("lista-salvo-texto").textContent = (dados.contaNova ? "Conta criada. " : "") +
        "O jogo de " + dia.nome + ", " + data.getDate() + "/" + (data.getMonth() + 1) + " está salvo.";
      $("lista-salvo").hidden = false;
      $("lista-quando").textContent = dia.plural + ", " + dados.hora + (dados.local ? " · " + dados.local : "");
    }
    var modalidade = R.modalidade(dados.modalidade) || R.MODALIDADES[0];
    $("lista-nome").textContent = dados.nome || "";
    $("lista-detalhes").textContent = dados.vagas + " vagas · " + modalidade.nome + " · " +
      (dados.diaria ? "Diária " + R.reais(dados.diaria) : "Sem diária");
    $("lista-cartao").hidden = false;
    $("lista-carregando").hidden = true;
  }

  function erro(texto, comVolta) {
    $("lista-erro-texto").textContent = texto;
    $("lista-erro-acao").hidden = !comVolta;
    $("lista-erro").hidden = false;
    $("lista-carregando").hidden = true;
  }

  function dadosDaApi(grupo, jogo, contaNova) {
    return {
      nome: grupo.name,
      modalidade: grupo.profile && grupo.profile.modality,
      data: jogo.localDate,
      hora: String(jogo.localTime || "").slice(0, 5),
      local: jogo.venue && jogo.venue.name,
      vagas: jogo.capacity,
      diaria: jogo.noGameFee ? null : jogo.gameFeeCents,
      contaNova: contaNova,
    };
  }

  function iniciais(nome) {
    var partes = String(nome || "").trim().split(/\s+/).filter(Boolean);
    if (!partes.length) return "";
    return (partes[0].charAt(0) + (partes.length > 1 ? partes[partes.length - 1].charAt(0) : "")).toUpperCase();
  }

  function iniciar() {
    if (!UUID.test(grupoId) || !UUID.test(jogoId)) {
      erro("Não achamos este jogo. Comece de novo pela página inicial.", true);
      return;
    }
    var salvo = lerSalvo();
    if (salvo) pintar(salvo);

    var config = window.SAQZ_FIREBASE_CONFIG || {};
    var auth;
    try {
      if (!window.firebase || !config.apiKey) throw new Error("sem firebase");
      if (!window.firebase.apps.length) {
        window.firebase.initializeApp({ apiKey: config.apiKey, authDomain: config.authDomain, projectId: config.projectId });
      }
      auth = window.firebase.auth();
      if (config.authEmulatorUrl) auth.useEmulator(config.authEmulatorUrl, { disableWarnings: true });
    } catch (ignorado) {
      if (!salvo) erro("Não deu para carregar agora. Confira a internet e recarregue a página.", false);
      return;
    }
    var base = String(config.apiBaseUrl || "").replace(/\/$/, "");
    var carregado = false;
    auth.onAuthStateChanged(function (user) {
      if (!user) {
        if (!salvo) erro("Entre na sua conta para ver este grupo.", true);
        return;
      }
      if (carregado) return;
      carregado = true;
      var avatar = iniciais(user.displayName);
      $("lista-avatar").textContent = avatar;
      $("lista-avatar").hidden = !avatar;
      Promise.resolve(user.getIdToken()).then(function (token) {
        var pedido = { method: "GET", headers: { Authorization: "Bearer " + token } };
        var g = encodeURIComponent(grupoId);
        return Promise.all([
          window.fetch(base + "/api/groups/" + g, pedido),
          window.fetch(base + "/api/groups/" + g + "/games/" + encodeURIComponent(jogoId), pedido),
        ]);
      }).then(function (respostas) {
        var naoAchou = respostas.some(function (r) { return r.status === 404 || r.status === 403; });
        if (naoAchou) { erro("Não achamos este jogo nesta conta.", true); return null; }
        if (!respostas[0].ok || !respostas[1].ok) throw new Error("status");
        return Promise.all([respostas[0].json(), respostas[1].json()]);
      }).then(function (corpos) {
        if (!corpos) return;
        var grupo = corpos[0];
        var jogo = corpos[1];
        pintar(dadosDaApi(grupo, jogo, Boolean(salvo && salvo.contaNova)));
        window.SaqzListaNoGrupo = { grupo: grupo, jogo: jogo, auth: auth, apiBaseUrl: base };
        try { document.dispatchEvent(new CustomEvent("saqz:lista-carregada", { detail: window.SaqzListaNoGrupo })); } catch (ignorado) {}
      }).catch(function () {
        if (!salvo) erro("Não deu para carregar o seu jogo agora. Recarregue a página.", false);
      });
    });
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", iniciar); else iniciar();
})();
