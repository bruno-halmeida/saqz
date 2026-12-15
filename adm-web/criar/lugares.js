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

  var QUADRA = /\bquadras?\b/;
  var ESPACO_ESPORTIVO = /\b(arenas?|ginasios?|poli[ -]?esportiv[ao]s?|volei(?:bol)?|futevolei|volleyball|futebol de salao|beach (?:tennis|tenis|sports?|volley)|(?:centro|complexo) (?:esportivo|de esportes))\b/;
  var USO_ESPORTIVO = /\b(esportes?|esportivas?|cobertas?|areia|futsal|futebol|society|basquete|handebol|tenis|tennis|padel)\b/;
  var ENDERECO = /^(rua|r|avenida|av|estrada|rodovia|travessa|tv|alameda|bairro|loteamento|setor|residencial|praca)\b/;
  var OUTRO_USO = /\b(academia|fitness|crossfit|festas?|eventos?|shows?|samba|gres|bailes?|poker|poquer|cassino|shopping|loja|hotel|restaurante|bar|igreja|estacionamento)\b/;

  function normalizarNome(nome) {
    return nome.trim().toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
  }
  function sugerirQuadra(item) {
    if (!item || typeof item.placeId !== "string" || !item.placeId.trim() || typeof item.name !== "string") return false;
    // Só o nome pode indicar a quadra. Qualquer endereço pode citar a arena do bairro.
    var nome = normalizarNome(item.name);
    if (!nome || ENDERECO.test(nome) || OUTRO_USO.test(nome)) return false;
    if (Array.isArray(item.types)) {
      // Clubes de eventos também aparecem como "sports_club" no Maps.
      if (item.types.includes("event_venue") && !ESPACO_ESPORTIVO.test(nome) && !USO_ESPORTIVO.test(nome)) return false;
      if (item.types.includes("tennis_court") || item.types.includes("sports_complex")) return true;
      if (!item.types.some(function (tipo) {
        return tipo === "sports_activity_location" || tipo === "sports_club" || tipo === "arena";
      })) return false;
      return QUADRA.test(nome) || ESPACO_ESPORTIVO.test(nome);
    }
    // Sem a categoria do Maps, "quadra" também pode ser um endereço ou uma escola de samba.
    return ESPACO_ESPORTIVO.test(nome) || (QUADRA.test(nome) && USO_ESPORTIVO.test(nome));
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
   *  aoMudar(estado)       { disponivel, situacao, sugestoes }
   */
  function criarBusca(deps) {
    var base = String((deps && deps.apiBaseUrl) || "").replace(/\/$/, "");
    var agendar = (deps && deps.agendar) || function (fn, ms) { return setTimeout(fn, ms); };
    var cancelar = (deps && deps.cancelar) || function (id) { clearTimeout(id); };
    var disponivel = false;
    var situacao = "fechada";
    var sugestoes = [];
    var sessao = null;
    var temporizador = null;
    var sequencia = 0;

    function avisar() {
      if (deps && deps.aoMudar) deps.aoMudar(estado());
    }

    function limparSugestoes(novaSituacao) {
      situacao = novaSituacao || "fechada";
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

    async function consultar(termo, token) {
      var url = base + "/api/places/autocomplete?q=" + encodeURIComponent(termo) + "&session=" + encodeURIComponent(token) + "&sportsOnly=true";
      var resposta = await deps.fetch(url, { method: "GET" });
      if (!resposta || !resposta.ok) return null;
      var corpo = await lerJson(resposta);
      return Array.isArray(corpo && corpo.suggestions) ? corpo.suggestions : null;
    }

    function buscar(texto) {
      if (temporizador != null) { cancelar(temporizador); temporizador = null; }
      var minha = ++sequencia;
      var consulta = String(texto || "").trim();
      if (!disponivel || !base || consulta.length < MIN_BUSCA) {
        limparSugestoes();
        return;
      }
      limparSugestoes("buscando");
      temporizador = agendar(async function () {
        temporizador = null;
        if (minha !== sequencia) return;
        if (!sessao) sessao = deps.novoToken();
        var textoBusca = normalizarNome(consulta);
        var detalhar = !QUADRA.test(textoBusca) && !ESPACO_ESPORTIVO.test(textoBusca);
        try {
          var locais = await consultar(detalhar ? consulta + " quadra" : consulta, sessao);
          if (minha !== sequencia) return;
          if (!locais) { limparSugestoes("falha"); return; }
          var quadras = locais.filter(sugerirQuadra);
          // A categoria esportiva permite uma segunda tentativa pelo nome exato do estabelecimento.
          // Sem categorias, "quadra" pode ser só endereço. Nesse caso, explicite o uso esportivo.
          if (detalhar && !quadras.length && locais.length) {
            var classificados = locais.some(function (item) { return item && Array.isArray(item.types); });
            var ambiguos = locais.some(function (item) {
              return item && typeof item.name === "string" && QUADRA.test(normalizarNome(item.name));
            });
            if (classificados || ambiguos) {
              locais = await consultar(classificados ? consulta : consulta + " quadra de esportes", sessao);
              if (minha !== sequencia) return;
              if (!locais) { limparSugestoes("falha"); return; }
              quadras = locais.filter(sugerirQuadra).filter(function (item) {
                return normalizarNome(item.name + " " + (item.address || "")).includes(textoBusca);
              });
            }
          }
          sugestoes = quadras.map(function (item) {
            return {
              placeId: item.placeId,
              name: limpar(item.name, LOCAL_MAX),
              address: limpar(item.address, ENDERECO_MAX),
              description: limpar(item.description, ENDERECO_MAX),
            };
          });
          situacao = "pronta";
          avisar();
        } catch (erro) {
          if (minha === sequencia) limparSugestoes("falha");
        }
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
      return { disponivel: disponivel, situacao: situacao, sugestoes: sugestoes.slice() };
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
