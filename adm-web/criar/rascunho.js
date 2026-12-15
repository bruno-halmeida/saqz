// Rascunho do grupo e do primeiro jogo no onboarding da web (saqz.app/criar/).
// Nada aqui fala com o backend: o rascunho vive só no navegador (localStorage) até a conta existir,
// e o draftId gerado aqui vai junto na gravação para a repetição devolver o mesmo grupo e jogo.
// Sem DOM: o mesmo arquivo roda na página e nos testes (node --test adm-web/tests/criar-*.test.cjs).
(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  else root.SaqzRascunho = api;
})(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  var CHAVE = "saqz-criar-rascunho";
  var VERSAO = 1;
  var FUSO_PADRAO = "America/Sao_Paulo";

  // Ordem da semana como a pessoa lê (segunda primeiro); `js` é o getDay() do Date.
  var DIAS = [
    { id: "MONDAY", js: 1, curto: "seg", nome: "segunda", plural: "Segundas" },
    { id: "TUESDAY", js: 2, curto: "ter", nome: "terça", plural: "Terças" },
    { id: "WEDNESDAY", js: 3, curto: "qua", nome: "quarta", plural: "Quartas" },
    { id: "THURSDAY", js: 4, curto: "qui", nome: "quinta", plural: "Quintas" },
    { id: "FRIDAY", js: 5, curto: "sex", nome: "sexta", plural: "Sextas" },
    { id: "SATURDAY", js: 6, curto: "sáb", nome: "sábado", plural: "Sábados" },
    { id: "SUNDAY", js: 0, curto: "dom", nome: "domingo", plural: "Domingos" },
  ];
  var MODALIDADES = [
    { id: "COURT_VOLLEYBALL", nome: "Quadra" },
    { id: "BEACH_VOLLEYBALL", nome: "Praia" },
    { id: "FOOTVOLLEY", nome: "Futevôlei" },
  ];
  // Os mesmos limites do backend (GroupProfileDefaultsValidator e GameCapacity).
  var LIMITES = { nomeMin: 2, nomeMax: 80, localMin: 2, localMax: 120, enderecoMin: 5, enderecoMax: 300, vagasMin: 4, vagasMax: 100, diariaMax: 99999999 };
  var VAGAS_PADRAO = 12;

  function dia(id) {
    for (var i = 0; i < DIAS.length; i++) if (DIAS[i].id === id) return DIAS[i];
    return null;
  }
  function modalidade(id) {
    for (var i = 0; i < MODALIDADES.length; i++) if (MODALIDADES[i].id === id) return MODALIDADES[i];
    return null;
  }

  function uuid(cryptoObj) {
    var c = cryptoObj || (typeof crypto !== "undefined" ? crypto : null);
    if (c && typeof c.randomUUID === "function") return c.randomUUID();
    var bytes = new Uint8Array(16);
    if (c && typeof c.getRandomValues === "function") c.getRandomValues(bytes);
    else for (var i = 0; i < 16; i++) bytes[i] = Math.floor(Math.random() * 256);
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    var hex = Array.prototype.map.call(bytes, function (b) { return (b + 0x100).toString(16).slice(1); }).join("");
    return hex.slice(0, 8) + "-" + hex.slice(8, 12) + "-" + hex.slice(12, 16) + "-" + hex.slice(16, 20) + "-" + hex.slice(20);
  }
  var UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
  var HORA = /^([01]\d|2[0-3]):[0-5]\d$/;

  /** Rascunho novo: só dia, horário e local ficam para a pessoa; o resto já vem pronto e muda na prévia. */
  function novo(cryptoObj) {
    return {
      v: VERSAO,
      draftId: uuid(cryptoObj),
      weekday: null,
      startTime: "20:00",
      venue: "",
      venueAddress: "",
      name: "",
      nameEdited: false,
      capacity: VAGAS_PADRAO,
      modality: "COURT_VOLLEYBALL",
      feeMode: "NONE",
      gameFeeCents: null,
      coupon: "",
    };
  }

  function texto(valor, max) {
    return typeof valor === "string" ? valor.slice(0, max) : "";
  }
  function cupom(valor) {
    return String(valor || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 32);
  }

  /** Lê o que veio do armazenamento sem confiar nele: campo estranho volta ao padrão, draftId inválido vira outro. */
  function normalizar(bruto, cryptoObj) {
    if (!bruto || typeof bruto !== "object" || bruto.v !== VERSAO) return null;
    var base = novo(cryptoObj);
    var capacidade = Math.round(Number(bruto.capacity));
    var diaria = Math.round(Number(bruto.gameFeeCents));
    return {
      v: VERSAO,
      draftId: typeof bruto.draftId === "string" && UUID.test(bruto.draftId) ? bruto.draftId.toLowerCase() : base.draftId,
      weekday: dia(bruto.weekday) ? bruto.weekday : null,
      startTime: typeof bruto.startTime === "string" && HORA.test(bruto.startTime) ? bruto.startTime : base.startTime,
      venue: texto(bruto.venue, LIMITES.localMax),
      venueAddress: texto(bruto.venueAddress, LIMITES.enderecoMax),
      name: texto(bruto.name, LIMITES.nomeMax),
      nameEdited: bruto.nameEdited === true,
      capacity: capacidade >= LIMITES.vagasMin && capacidade <= LIMITES.vagasMax ? capacidade : base.capacity,
      modality: modalidade(bruto.modality) ? bruto.modality : base.modality,
      feeMode: bruto.feeMode === "CHARGE" ? "CHARGE" : "NONE",
      gameFeeCents: diaria >= 1 && diaria <= LIMITES.diariaMax ? diaria : null,
      coupon: cupom(bruto.coupon),
    };
  }

  function carregar(storage, cryptoObj) {
    try {
      var salvo = storage && storage.getItem(CHAVE);
      if (!salvo) return null;
      return normalizar(JSON.parse(salvo), cryptoObj);
    } catch (ignorado) {
      return null;
    }
  }
  function guardar(storage, rascunho) {
    try {
      if (storage) storage.setItem(CHAVE, JSON.stringify(rascunho));
      return true;
    } catch (ignorado) {
      return false;
    }
  }
  function apagar(storage) {
    try { if (storage) storage.removeItem(CHAVE); } catch (ignorado) {}
  }

  function nomePadrao(r) {
    var esporte = r.modality === "FOOTVOLLEY" ? "Futevôlei" : "Vôlei";
    var d = dia(r.weekday);
    return d ? esporte + " de " + d.nome : esporte;
  }
  /** O nome que vai para o grupo: o que a pessoa digitou na prévia ou "Vôlei de <dia>". */
  function nomeDoGrupo(r) {
    var digitado = (r.name || "").trim();
    return r.nameEdited && digitado ? digitado : nomePadrao(r);
  }

  /** Muda o nome pela prévia: igual ao padrão (ou vazio) volta a acompanhar o dia e a modalidade. */
  function comNome(r, nome) {
    var limpo = String(nome || "").replace(/\s+/g, " ").trim().slice(0, LIMITES.nomeMax);
    var copia = Object.assign({}, r);
    copia.name = limpo;
    copia.nameEdited = Boolean(limpo) && limpo !== nomePadrao(r);
    return copia;
  }

  function errosDoJogo(r) {
    var erros = {};
    if (!dia(r.weekday)) erros.weekday = "Escolha o dia do jogo.";
    if (!HORA.test(r.startTime || "")) erros.startTime = "Escolha o horário do jogo.";
    var local = (r.venue || "").trim();
    if (local.length < LIMITES.localMin) erros.venue = "Diga onde é o jogo (pelo menos 2 letras).";
    return erros;
  }
  function errosDoAjuste(r) {
    var erros = {};
    if (r.nameEdited) {
      var nome = (r.name || "").trim();
      if (nome.length < LIMITES.nomeMin || nome.length > LIMITES.nomeMax) erros.name = "Use um nome de 2 a 80 letras.";
    }
    if (!(r.capacity >= LIMITES.vagasMin && r.capacity <= LIMITES.vagasMax)) erros.capacity = "As vagas vão de 4 a 100.";
    if (r.feeMode === "CHARGE" && !(r.gameFeeCents >= 1 && r.gameFeeCents <= LIMITES.diariaMax)) {
      erros.gameFeeCents = "Diga o valor da diária.";
    }
    return erros;
  }
  function jogoCompleto(r) {
    return Boolean(r) && Object.keys(errosDoJogo(r)).length === 0 && Object.keys(errosDoAjuste(r)).length === 0;
  }

  /** "15", "15,5", "R$ 15,50" ou "1.250,00" em centavos; null se não der para ler. */
  function centavos(valor) {
    var limpo = String(valor == null ? "" : valor).replace(/[R$\s]/g, "");
    if (!limpo) return null;
    if (/,/.test(limpo)) limpo = limpo.replace(/\./g, "").replace(",", ".");
    if (!/^\d{1,7}(\.\d{0,2})?$/.test(limpo)) return null;
    var resultado = Math.round(parseFloat(limpo) * 100);
    return resultado >= 1 && resultado <= LIMITES.diariaMax ? resultado : null;
  }
  function reais(c) {
    var inteiro = Math.floor(c / 100);
    var resto = String(c % 100);
    var milhar = String(inteiro).replace(/\B(?=(\d{3})+(?!\d))/g, ".");
    return "R$ " + milhar + "," + (resto.length < 2 ? "0" + resto : resto);
  }
  function valorDaDiaria(r) {
    return r.feeMode === "CHARGE" && r.gameFeeCents ? "Diária " + reais(r.gameFeeCents) : "Sem diária";
  }

  /** O cartão do jogo: título, "Quintas, 20:00 · Arena Central" e "12 vagas · Quadra · Sem diária". */
  function resumo(r) {
    var d = dia(r.weekday);
    var quando = (d ? d.plural + ", " : "") + (r.startTime || "");
    var local = (r.venue || "").trim();
    return {
      titulo: nomeDoGrupo(r),
      quando: quando,
      onde: local,
      quandoEOnde: local ? quando + " · " + local : quando,
      detalhes: r.capacity + " vagas · " + (modalidade(r.modality) || MODALIDADES[0]).nome + " · " + valorDaDiaria(r),
    };
  }

  /**
   * Próximo dia/hora do jogo a partir de `agora`, no relógio do navegador (a mesma conta do backend, que usa o fuso
   * do grupo; para a prévia basta o do aparelho). Só para o exemplo: a data de verdade vem da resposta da gravação.
   */
  function proximoJogo(r, agora) {
    var d = dia(r.weekday);
    if (!d || !HORA.test(r.startTime || "")) return null;
    var partes = r.startTime.split(":");
    var base = new Date(agora.getTime());
    base.setHours(Number(partes[0]), Number(partes[1]), 0, 0);
    var dias = (d.js - base.getDay() + 7) % 7;
    base.setDate(base.getDate() + dias);
    if (base.getTime() <= agora.getTime()) base.setDate(base.getDate() + 7);
    return base;
  }
  function dataCurta(data) {
    return DIAS.filter(function (d) { return d.js === data.getDay(); })[0].nome + ", " + data.getDate() + "/" + (data.getMonth() + 1);
  }
  function maiuscula(texto) {
    return texto ? texto.charAt(0).toUpperCase() + texto.slice(1) : texto;
  }

  /**
   * Textos do celular de exemplo da prévia, com o jogo da pessoa. Sem a linha "Prioridade dos mensalistas até":
   * o grupo da web nasce sem a prioridade (fatia 1), e a mensagem real não a mostra.
   */
  function exemplo(r, agora) {
    var inicio = proximoJogo(r, agora || new Date());
    var local = (r.venue || "").trim();
    if (!inicio) return null;
    var diaDoJogo = dia(r.weekday);
    return {
      nome: nomeDoGrupo(r),
      // A pergunta da conversa de exemplo: "Sábado tem jogo?" com o dia do jogo.
      pergunta: diaDoJogo ? maiuscula(diaDoJogo.nome) + " tem jogo?" : "Tem jogo?",
      dataCurta: dataCurta(inicio),
      dataTitulo: maiuscula(dataCurta(inicio)),
      hora: r.startTime,
      local: local,
      vagas: r.capacity,
    };
  }

  function fusoDoNavegador(intl) {
    try {
      var fuso = (intl || Intl).DateTimeFormat().resolvedOptions().timeZone;
      return typeof fuso === "string" && fuso ? fuso : FUSO_PADRAO;
    } catch (ignorado) {
      return FUSO_PADRAO;
    }
  }

  /** Corpo de POST /api/onboarding/group-and-game (contrato da fatia 1). */
  function pedido(r, fuso) {
    var cobra = r.feeMode === "CHARGE" && r.gameFeeCents;
    var local = { name: (r.venue || "").trim() };
    var endereco = (r.venueAddress || "").trim();
    if (endereco.length >= LIMITES.enderecoMin) local.address = endereco.slice(0, LIMITES.enderecoMax);
    var jogo = {
      weekday: r.weekday,
      startTime: r.startTime,
      venue: local,
      capacity: r.capacity,
    };
    if (cobra) jogo.gameFeeCents = r.gameFeeCents;
    else jogo.noGameFee = true;
    return {
      draftId: r.draftId,
      timeZone: fuso || FUSO_PADRAO,
      group: { name: nomeDoGrupo(r), modality: r.modality },
      game: jogo,
    };
  }

  /**
   * Para onde levar a pessoa quando o backend recusa um campo (fieldErrors com os nomes da web).
   * Todos os campos ficam no passo 1 ("jogo"); `campo`: a chave do controle na página.
   */
  function destinoDoErro(campo) {
    if (campo === "group.name") return { tela: "jogo", campo: "name" };
    if (campo === "group.modality") return { tela: "jogo", campo: "modality" };
    if (campo === "game.weekday") return { tela: "jogo", campo: "weekday" };
    if (campo === "game.startTime" || campo === "game.durationMinutes") return { tela: "jogo", campo: "startTime" };
    if (campo.indexOf("game.venue") === 0) return { tela: "jogo", campo: "venue" };
    if (campo === "game.capacity") return { tela: "jogo", campo: "capacity" };
    if (campo === "game.gameFeeCents" || campo === "game.noGameFee") return { tela: "jogo", campo: "gameFeeCents" };
    return null;
  }
  var MENSAGENS = {
    weekday: "Escolha o dia do jogo.",
    startTime: "Confira o horário do jogo.",
    venue: "Confira o local: de 2 a 120 letras.",
    name: "Use um nome de 2 a 80 letras.",
    capacity: "As vagas vão de 4 a 100.",
    gameFeeCents: "Confira o valor da diária.",
    modality: "Escolha a modalidade.",
  };
  /** Erros 400 do backend agrupados pela tela onde a pessoa corrige; o primeiro decide para onde ela vai. */
  function errosDoBackend(fieldErrors) {
    var porCampo = {};
    var primeiro = null;
    Object.keys(fieldErrors || {}).forEach(function (campo) {
      var destino = destinoDoErro(campo);
      if (!destino) return;
      var mensagens = fieldErrors[campo] || [];
      var mensagem = mensagens.indexOf("objectionable") >= 0 ? "Escolha outro nome para o grupo." : MENSAGENS[destino.campo];
      if (!porCampo[destino.campo]) porCampo[destino.campo] = mensagem;
      if (!primeiro || (primeiro.tela === "ajuste" && destino.tela === "jogo")) primeiro = destino;
    });
    return { erros: porCampo, primeiro: primeiro };
  }

  return {
    CHAVE: CHAVE,
    DIAS: DIAS,
    MODALIDADES: MODALIDADES,
    LIMITES: LIMITES,
    dia: dia,
    modalidade: modalidade,
    uuid: uuid,
    novo: novo,
    normalizar: normalizar,
    carregar: carregar,
    guardar: guardar,
    apagar: apagar,
    cupom: cupom,
    nomePadrao: nomePadrao,
    nomeDoGrupo: nomeDoGrupo,
    comNome: comNome,
    errosDoJogo: errosDoJogo,
    errosDoAjuste: errosDoAjuste,
    jogoCompleto: jogoCompleto,
    centavos: centavos,
    reais: reais,
    valorDaDiaria: valorDaDiaria,
    resumo: resumo,
    proximoJogo: proximoJogo,
    exemplo: exemplo,
    fusoDoNavegador: fusoDoNavegador,
    pedido: pedido,
    errosDoBackend: errosDoBackend,
  };
});
