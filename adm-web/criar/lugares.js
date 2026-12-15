// Busca de quadras pelo Google Places (via backend /api/places/*) no passo 1 do /criar/.
// Sem DOM: o mesmo arquivo roda na página e nos testes (node --test adm-web/tests/criar-*.test.cjs).
// A chave do Google nunca chega ao navegador; sem disponibilidade ou em falha, o campo segue como texto livre.
(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  else root.SaqzLugares = api;
})(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  var MIN_BUSCA = 3;
  var ATRASO_MS = 350;
  var LOCAL_MAX = 120;
  var ENDERECO_MAX = 300;

  function limpar(texto, max) {
    return String(texto || "").replace(/[\u0000-\u001F\u007F]/g, "").trim().slice(0, max);
  }

  function lerJson(resposta) {
    return Promise.resolve().then(function () { return resposta.json(); }).catch(function () { return {}; });
  }

  /**
   * deps:
   *  apiBaseUrl            base da API (sem barra no fim)
   *  fetch(url, opcoes)
   *  novoToken()           UUID v4 para a sessão do Google Places
   *  agendar(fn, ms)       setTimeout
   *  cancelar(id)          clearTimeout
   *  aoMudar(estado)       { disponivel, sugestoes }
   */
  function criarBusca(deps) {
    var base = String((deps && deps.apiBaseUrl) || "").replace(/\/$/, "");
    var agendar = (deps && deps.agendar) || function (fn, ms) { return setTimeout(fn, ms); };
    var cancelar = (deps && deps.cancelar) || function (id) { clearTimeout(id); };
    var disponivel = false;
    var sugestoes = [];
    var sessao = null;
    var temporizador = null;
    var sequencia = 0;

    function avisar() {
      try {
        if (deps && deps.aoMudar) deps.aoMudar({ disponivel: disponivel, sugestoes: sugestoes.slice() });
      } catch (ignorado) {}
    }

    function limparSugestoes() {
      if (!sugestoes.length) return;
      sugestoes = [];
      avisar();
    }

    function conferir() {
      if (!base || !deps || typeof deps.fetch !== "function") return Promise.resolve(false);
      return Promise.resolve().then(function () {
        return deps.fetch(base + "/api/places/availability", { method: "GET" });
      }).then(function (resposta) {
        if (!resposta || !resposta.ok) return false;
        return lerJson(resposta).then(function (corpo) { return Boolean(corpo && corpo.enabled); });
      }).catch(function () {
        return false;
      }).then(function (ativo) {
        disponivel = Boolean(ativo);
        if (!disponivel) sugestoes = [];
        avisar();
        return disponivel;
      });
    }

    function buscar(texto) {
      if (temporizador != null) { cancelar(temporizador); temporizador = null; }
      var minha = ++sequencia;
      var consulta = String(texto || "").trim();
      if (!disponivel || !base || consulta.length < MIN_BUSCA) {
        limparSugestoes();
        return;
      }
      temporizador = agendar(function () {
        temporizador = null;
        if (minha !== sequencia) return;
        if (!sessao) sessao = deps.novoToken();
        var url = base + "/api/places/autocomplete?q=" + encodeURIComponent(consulta) + "&session=" + encodeURIComponent(sessao);
        Promise.resolve().then(function () {
          return deps.fetch(url, { method: "GET" });
        }).then(function (resposta) {
          if (minha !== sequencia) return;
          if (!resposta || !resposta.ok) { limparSugestoes(); return; }
          return lerJson(resposta).then(function (corpo) {
            if (minha !== sequencia) return;
            var lista = Array.isArray(corpo && corpo.suggestions) ? corpo.suggestions : [];
            sugestoes = lista.filter(function (item) {
              return item && typeof item.placeId === "string" && typeof item.name === "string" && item.name.trim();
            }).map(function (item) {
              return {
                placeId: item.placeId,
                name: limpar(item.name, LOCAL_MAX),
                address: limpar(item.address, ENDERECO_MAX),
                description: limpar(item.description, ENDERECO_MAX),
              };
            });
            avisar();
          });
        }).catch(function () {
          if (minha !== sequencia) return;
          limparSugestoes();
        });
      }, deps && typeof deps.atrasoMs === "number" ? deps.atrasoMs : ATRASO_MS);
    }

    function escolher(sugestao) {
      if (temporizador != null) { cancelar(temporizador); temporizador = null; }
      sequencia += 1;
      limparSugestoes();
      var padrao = {
        name: limpar(sugestao && sugestao.name, LOCAL_MAX),
        address: limpar(sugestao && sugestao.address, ENDERECO_MAX),
      };
      if (!base || !sugestao || !sugestao.placeId || !deps || typeof deps.fetch !== "function") {
        sessao = null;
        return Promise.resolve(padrao);
      }
      var token = sessao || deps.novoToken();
      sessao = null;
      var url = base + "/api/places/details?placeId=" + encodeURIComponent(sugestao.placeId) + "&session=" + encodeURIComponent(token);
      return Promise.resolve().then(function () {
        return deps.fetch(url, { method: "GET" });
      }).then(function (resposta) {
        if (!resposta || !resposta.ok) return padrao;
        return lerJson(resposta).then(function (corpo) {
          var nome = limpar(corpo && corpo.name, LOCAL_MAX) || padrao.name;
          var endereco = limpar(corpo && corpo.address, ENDERECO_MAX) || padrao.address;
          return { name: nome, address: endereco };
        });
      }).catch(function () {
        return padrao;
      });
    }

    function fechar() {
      if (temporizador != null) { cancelar(temporizador); temporizador = null; }
      sequencia += 1;
      limparSugestoes();
    }

    function estado() {
      return { disponivel: disponivel, sugestoes: sugestoes.slice() };
    }

    return {
      conferir: conferir,
      buscar: buscar,
      escolher: escolher,
      fechar: fechar,
      estado: estado,
    };
  }

  return {
    MIN_BUSCA: MIN_BUSCA,
    ATRASO_MS: ATRASO_MS,
    limpar: limpar,
    criarBusca: criarBusca,
  };
});
