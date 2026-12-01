// Medição por passo do onboarding na web (fatia 6): onde o organizador desiste, do passo 1 do /criar/ ao Pronto.
// Cada passo vai ao GA4 e ao Clarity pelo saqzTrack da landing (assets/analytics.js), que só manda com a escolha no aviso
// de cookies. Um evento por passo, no máximo uma vez por rascunho (draftId) ou grupo neste navegador: voltar à tela,
// recarregar ou voltar do Google não conta de novo. Sem dado pessoal: o evento leva só o nome do passo; o id do rascunho
// ou do grupo fica no navegador, para não repetir.
// Sem DOM: o mesmo arquivo roda na página e nos testes (node --test adm-web/tests/criar-*.test.cjs). Ver deploy/medicao-web.md.
(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  else root.SaqzMedicao = api;
})(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  var CHAVE = "saqz-criar-medido";
  // Rascunhos e grupos lembrados; o mais antigo sai quando passa disso.
  var LIMITE = 20;

  var EVENTOS = {
    jogo: "onboarding_jogo",
    previa: "onboarding_previa",
    conta: "onboarding_conta",
    lista: "onboarding_lista",
    pendente: "onboarding_lista_pendente",
    ligada: "onboarding_lista_ligada",
    euMando: "onboarding_eu_mando",
    enviada: "onboarding_lista_enviada",
    pronto: "onboarding_pronto",
  };
  var NOMES = Object.keys(EVENTOS).map(function (k) { return EVENTOS[k]; });

  /** Tela do /criar/ (âncora) → evento. */
  function telaDoCriar(tela) {
    return { jogo: EVENTOS.jogo, previa: EVENTOS.previa, conta: EVENTOS.conta }[tela] || null;
  }
  /** Tela da Lista no grupo → evento. A espera da aprovação conta pelo vínculo (vinculoDaLista), não pela tela. */
  function telaDaLista(tela) {
    return { lista: EVENTOS.lista, "eu-mando": EVENTOS.euMando, pronto: EVENTOS.pronto }[tela] || null;
  }
  /**
   * Vínculo do grupo do WhatsApp → evento. Vale a resposta do PUT (200 "ativo", 202 "pendente") e o GET de quem volta: o
   * grupo que esperava aprovação e foi aprovado depois conta como ligado na volta.
   */
  function vinculoDaLista(estado) {
    return { ativo: EVENTOS.ligada, pendente: EVENTOS.pendente }[estado] || null;
  }

  function lerMarcados(armazenamento) {
    try {
      var cru = JSON.parse((armazenamento && armazenamento.getItem(CHAVE)) || "[]");
      if (!Array.isArray(cru)) return [];
      return cru.filter(function (item) {
        return item && typeof item.u === "string" && Array.isArray(item.e);
      }).map(function (item) {
        return { u: item.u, e: item.e.filter(function (nome) { return NOMES.indexOf(nome) >= 0; }) };
      });
    } catch (ignorado) {
      return [];
    }
  }

  /**
   * deps: track(nome, params) — o saqzTrack da página (pode faltar: a medição vira nada); armazenamento — localStorage
   * (pode faltar: lembra só enquanto a página está aberta).
   * passo(nome, unidade): manda o evento se ainda não foi mandado para aquele rascunho ou grupo. Devolve se mandou.
   */
  function criarMedidor(deps) {
    deps = deps || {};
    var armazenamento = deps.armazenamento || null;
    var naMemoria = [];

    function marcados() { return armazenamento ? lerMarcados(armazenamento) : naMemoria; }
    function guardar(lista) {
      while (lista.length > LIMITE) lista.shift();
      if (!armazenamento) { naMemoria = lista; return; }
      try { armazenamento.setItem(CHAVE, JSON.stringify(lista)); } catch (ignorado) { naMemoria = lista; armazenamento = null; }
    }

    function passo(nome, unidade) {
      if (NOMES.indexOf(nome) < 0) return false;
      var chave = String(unidade || "pagina");
      var lista = marcados();
      var item = null;
      for (var i = 0; i < lista.length; i++) if (lista[i].u === chave) item = lista[i];
      if (item && item.e.indexOf(nome) >= 0) return false;
      if (!item) { item = { u: chave, e: [] }; lista.push(item); }
      item.e.push(nome);
      guardar(lista);
      try { if (deps.track) deps.track(nome, {}); } catch (ignorado) {}
      return true;
    }

    return { passo: passo };
  }

  return {
    CHAVE: CHAVE,
    LIMITE: LIMITE,
    EVENTOS: EVENTOS,
    telaDoCriar: telaDoCriar,
    telaDaLista: telaDaLista,
    vinculoDaLista: vinculoDaLista,
    criarMedidor: criarMedidor,
  };
});
