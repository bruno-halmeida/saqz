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
  var VENCIMENTO_PADRAO = 10; // Mesmo padrão de GroupSetupDefaults no app.
  // A cobrança (mensalidade e diária) não é perguntada aqui: fica para depois da lista, no app. O grupo nasce sem cobrança.
  var PERGUNTAS = ["jogo", "vagas", "modalidade", "quando"];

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

  /** Sugestões iniciais; a pessoa confirma cada escolha antes da prévia. */
  function novo(cryptoObj) {
    return {
      v: VERSAO,
      draftId: uuid(cryptoObj),
      etapa: "jogo",
      weekday: null,
      repeatWeekly: false,
      startTime: "20:00",
      venue: "",
      venueAddress: "",
      name: "",
      nameEdited: false,
      capacity: VAGAS_PADRAO,
      modality: "COURT_VOLLEYBALL",
      feeMode: "NONE",
      gameFeeCents: null,
      monthlyFeeCents: null,
      monthlyDueDay: VENCIMENTO_PADRAO,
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
    // Rascunho de quando havia a pergunta da cobrança (#valor): quem já tinha chegado nela segue para a prévia.
    var etapa = bruto.etapa === "valor" ? "previa" : bruto.etapa;
    var r = {
      v: VERSAO,
      draftId: typeof bruto.draftId === "string" && UUID.test(bruto.draftId) ? bruto.draftId.toLowerCase() : base.draftId,
      etapa: PERGUNTAS.indexOf(etapa) >= 0 || etapa === "previa" ? etapa : "jogo",
      weekday: dia(bruto.weekday) ? bruto.weekday : null,
      repeatWeekly: bruto.repeatWeekly === true,
      startTime: typeof bruto.startTime === "string" && HORA.test(bruto.startTime) ? bruto.startTime : base.startTime,
      venue: texto(bruto.venue, LIMITES.localMax),
      venueAddress: texto(bruto.venueAddress, LIMITES.enderecoMax),
      name: texto(bruto.name, LIMITES.nomeMax),
      nameEdited: bruto.nameEdited === true,
      capacity: capacidade >= LIMITES.vagasMin && capacidade <= LIMITES.vagasMax ? capacidade : base.capacity,
      modality: modalidade(bruto.modality) ? bruto.modality : base.modality,
      // Cobrança de um rascunho antigo não vai: a pessoa não a vê mais no onboarding, e ela é ajustada depois no app.
      feeMode: "NONE",
      gameFeeCents: null,
      monthlyFeeCents: null,
      monthlyDueDay: VENCIMENTO_PADRAO,
      coupon: cupom(bruto.coupon),
    };
    // Antes das cinco perguntas, dia, horário e local já liberavam a prévia.
    if (bruto.etapa == null && jogoCompleto(r)) r.etapa = "previa";
    return r;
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
  function temDiaria(r) { return r.feeMode === "CHARGE" || r.feeMode === "BOTH"; }
  function temMensalidade(r) { return r.feeMode === "MONTHLY" || r.feeMode === "BOTH"; }
  function errosDoAjuste(r) {
    var erros = {};
    if (r.nameEdited) {
      var nome = (r.name || "").trim();
      if (nome.length < LIMITES.nomeMin || nome.length > LIMITES.nomeMax) erros.name = "Use um nome de 2 a 80 letras.";
    }
    if (!(r.capacity >= LIMITES.vagasMin && r.capacity <= LIMITES.vagasMax)) erros.capacity = "As vagas vão de 4 a 100.";
    if (temMensalidade(r)) {
      if (!(r.monthlyFeeCents >= 1 && r.monthlyFeeCents <= LIMITES.diariaMax)) erros.monthlyFeeCents = "Diga o valor da mensalidade.";
      if (!(Number.isInteger(r.monthlyDueDay) && r.monthlyDueDay >= 1 && r.monthlyDueDay <= 28)) erros.monthlyDueDay = "Escolha um dia de 1 a 28.";
    }
    if (temDiaria(r) && !(r.gameFeeCents >= 1 && r.gameFeeCents <= LIMITES.diariaMax)) {
      erros.gameFeeCents = "Diga o valor da diária.";
    }
    return erros;
  }
  function jogoCompleto(r) {
    return Boolean(r) && Object.keys(errosDoJogo(r)).length === 0;
  }

  // A etapa marca até onde a pessoa confirmou as sugestões, mesmo ao voltar pelo histórico.
  // Revalida respostas que ela possa ter apagado antes de usar Avançar no navegador.
  function etapaLiberada(r) {
    var erros = errosDoAjuste(r);
    if (r.etapa === "jogo" || erros.name || (!r.nameEdited && !r.weekday)) return "jogo";
    if (r.etapa === "vagas" || erros.capacity) return "vagas";
    if (r.etapa === "modalidade" || !modalidade(r.modality)) return "modalidade";
    if (r.etapa === "quando" || !jogoCompleto(r)) return "quando";
    return "previa";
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
  function valores(r) {
    var partes = [];
    if (temMensalidade(r)) partes.push(r.monthlyFeeCents ? reais(r.monthlyFeeCents) + "/mês" : "Mensalidade a definir");
    if (temDiaria(r)) partes.push(r.gameFeeCents ? reais(r.gameFeeCents) + "/jogo" : "Diária a definir");
    return partes.join(" · ").replace(/R\$ /g, "R$\u00a0") || "Sem cobrança";
  }

  /** O ingresso e o resumo ao lado da conta usam os mesmos dados do jogo. */
  function resumo(r, agora) {
    var inicio = proximoJogo(r, agora);
    var diaHora = inicio ? maiuscula(dia(r.weekday).nome) + ", " + diaMes(inicio) + " às " + r.startTime : r.startTime || "";
    var quando = diaHora + (inicio && r.repeatWeekly ? " · Toda semana" : "");
    var esporte = (modalidade(r.modality) || MODALIDADES[0]).nome;
    var local = (r.venue || "").trim();
    return {
      titulo: nomeDoGrupo(r),
      modalidade: esporte,
      vagas: r.capacity,
      diaHora: diaHora,
      quando: quando,
      onde: local,
      quandoEOnde: local ? quando + " · " + local : quando,
      detalhes: r.capacity + " vagas · " + esporte,
    };
  }

  function diaMes(data) {
    return String(data.getDate()).padStart(2, "0") + "/" + String(data.getMonth() + 1).padStart(2, "0");
  }
  // O servidor faz a mesma conta na gravação. A data nunca fica congelada no rascunho.
  function proximoJogo(r, agora) {
    var d = dia(r.weekday);
    if (!d || !HORA.test(r.startTime || "")) return null;
    agora = agora || new Date();
    var partes = r.startTime.split(":");
    var dias = (d.js - agora.getDay() + 7) % 7;
    var base = new Date(agora.getFullYear(), agora.getMonth(), agora.getDate() + dias, Number(partes[0]), Number(partes[1]));
    if (base <= agora) base.setDate(base.getDate() + 7);
    return base;
  }
  function dataCurta(data) {
    return DIAS[(data.getDay() + 6) % 7].nome + ", " + data.getDate() + "/" + (data.getMonth() + 1);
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

  /**
   * Corpo de POST /api/onboarding/group-and-game (contrato da fatia 1). O onboarding não pergunta a cobrança, então sai
   * sempre `game.noGameFee: true` e sem `group.monthlyFeeCents`; os campos de cobrança seguem aceitos pelo contrato.
   */
  function pedido(r, fuso) {
    var grupo = { name: nomeDoGrupo(r), modality: r.modality };
    if (temMensalidade(r)) {
      grupo.monthlyFeeCents = r.monthlyFeeCents;
      grupo.monthlyDueDay = r.monthlyDueDay;
    }
    var jogo = {
      weekday: r.weekday,
      repeatWeekly: r.repeatWeekly === true,
      startTime: r.startTime,
      venue: { name: (r.venue || "").trim() },
      capacity: r.capacity,
    };
    var endereco = texto(r.venueAddress, LIMITES.enderecoMax).trim();
    if (endereco.length >= LIMITES.enderecoMin) jogo.venue.address = endereco;
    if (temDiaria(r) && r.gameFeeCents) jogo.gameFeeCents = r.gameFeeCents;
    else jogo.noGameFee = true;
    return {
      draftId: r.draftId,
      timeZone: fuso || FUSO_PADRAO,
      group: grupo,
      game: jogo,
    };
  }

  /**
   * Para onde levar a pessoa quando o backend recusa um campo (fieldErrors com os nomes da web).
   * `tela`: "jogo" (passo 1) ou "ajuste" (o Editar da prévia); `campo`: o id do controle na página.
   */
  function destinoDoErro(campo) {
    if (campo === "game.weekday" || campo === "game.localDate") return { tela: "jogo", campo: "weekday" };
    if (campo === "game.startTime" || campo === "game.durationMinutes") return { tela: "jogo", campo: "startTime" };
    if (campo.indexOf("game.venue") === 0) return { tela: "jogo", campo: "venue" };
    if (campo === "group.name") return { tela: "ajuste", campo: "name" };
    if (campo === "game.capacity") return { tela: "ajuste", campo: "capacity" };
    if (campo === "group.modality") return { tela: "ajuste", campo: "modality" };
    // A cobrança não aparece no onboarding: um erro nela vira o aviso genérico ("Não deu para salvar agora").
    return null;
  }
  var MENSAGENS = {
    weekday: "Escolha o dia do jogo.",
    startTime: "Confira o horário do jogo.",
    venue: "Confira o local: de 2 a 120 letras.",
    name: "Use um nome de 2 a 80 letras.",
    capacity: "As vagas vão de 4 a 100.",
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
      if (campo === "game.localDate") mensagem = "Confira a data e o horário do primeiro jogo.";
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
    PERGUNTAS: PERGUNTAS,
    etapaLiberada: etapaLiberada,
    dia: dia,
    diaMes: diaMes,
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
    temDiaria: temDiaria,
    temMensalidade: temMensalidade,
    valores: valores,
    resumo: resumo,
    proximoJogo: proximoJogo,
    exemplo: exemplo,
    fusoDoNavegador: fusoDoNavegador,
    pedido: pedido,
    errosDoBackend: errosDoBackend,
  };
});
