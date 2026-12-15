// Página do jogo (saqz.app/criar/jogo/): o que não depende da tela. Dois links abertos pelos botões do WhatsApp:
//   ?convidado=<código de 43 caracteres>  anfitrião chama um convidado (lista de espera, taxa por conta do anfitrião);
//   ?acerto=<código de 16 caracteres>     atleta paga a própria cobrança do jogo ou do mês (Pix ou cartão).
// Sem DOM: o mesmo arquivo roda na página e nos testes (node --test adm-web/tests/criar-jogo-*.test.cjs).
// Os códigos dos links e os tokens de acesso nunca são escritos em console, medição ou endereço de terceiros.
(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  else root.SaqzJogo = api;
})(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  var CODIGO_CONVIDADO = /^[A-Za-z0-9_-]{43}$/;
  var CODIGO_ACERTO = /^[A-Za-z0-9_-]{16}$/;
  var UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
  var CHAVE_LINK = "saqz-jogo-link";
  var CHAVE_PEDIDOS = "saqz-jogo-pedidos";
  var VALIDADE_MS = 24 * 60 * 60 * 1000;
  var NBSP = " ";

  function ehUuid(valor) { return typeof valor === "string" && UUID.test(valor); }

  function uuid(cripto) {
    var c = cripto || (typeof crypto !== "undefined" ? crypto : null);
    if (c && typeof c.randomUUID === "function") return c.randomUUID();
    var bytes = new Uint8Array(16);
    if (c && typeof c.getRandomValues === "function") c.getRandomValues(bytes);
    else for (var i = 0; i < 16; i++) bytes[i] = Math.floor(Math.random() * 256);
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    var hex = Array.prototype.map.call(bytes, function (b) { return (b + 0x100).toString(16).slice(1); }).join("");
    return hex.slice(0, 8) + "-" + hex.slice(8, 12) + "-" + hex.slice(12, 16) + "-" + hex.slice(16, 20) + "-" + hex.slice(20);
  }

  // ---------- O link ----------
  // O código chega no endereço; guardado na sessão da aba (sessionStorage), o endereço pode ser limpo sem perder o link
  // (recarregar, voltar do login do Google por redirecionamento, trocar de conta).
  function codigoValido(tipo, codigo) {
    if (tipo === "convidado") return CODIGO_CONVIDADO.test(String(codigo));
    if (tipo === "acerto") return CODIGO_ACERTO.test(String(codigo));
    return false;
  }
  function lerGuardado(sessao, agora) {
    try {
      var g = JSON.parse((sessao && sessao.getItem(CHAVE_LINK)) || "null");
      if (!g || !codigoValido(g.tipo, g.codigo)) return null;
      if (typeof agora === "function" && !(agora() - Number(g.em) < VALIDADE_MS)) return null;
      return { tipo: g.tipo, codigo: g.codigo };
    } catch (ignorado) {
      return null;
    }
  }
  /** { tipo, codigo, daUrl } do endereço (ou, sem código nele, da sessão da aba) ou { erro: "invalido" | "sem-link" }. */
  function lerLink(busca, sessao, agora) {
    var params = new URLSearchParams(String(busca || ""));
    var convidado = params.get("convidado");
    var acerto = params.get("acerto");
    if (convidado !== null || acerto !== null) {
      // Dois códigos no mesmo endereço não é um link do Saqz: recusa em vez de adivinhar qual vale.
      if (convidado !== null && acerto !== null) return { erro: "invalido" };
      if (convidado !== null) return CODIGO_CONVIDADO.test(convidado) ? { tipo: "convidado", codigo: convidado, daUrl: true } : { erro: "invalido" };
      return CODIGO_ACERTO.test(acerto) ? { tipo: "acerto", codigo: acerto, daUrl: true } : { erro: "invalido" };
    }
    var guardado = lerGuardado(sessao, agora);
    return guardado ? { tipo: guardado.tipo, codigo: guardado.codigo, daUrl: false } : { erro: "sem-link" };
  }
  /** Verdadeiro só se a sessão da aba aceitou e devolveu o link: só então a página limpa o endereço. */
  function guardarLink(sessao, link, agora) {
    if (!sessao || !link || !codigoValido(link.tipo, link.codigo)) return false;
    try {
      sessao.setItem(CHAVE_LINK, JSON.stringify({ tipo: link.tipo, codigo: link.codigo, em: typeof agora === "function" ? agora() : Date.now() }));
      var volta = lerGuardado(sessao, null);
      return Boolean(volta && volta.tipo === link.tipo && volta.codigo === link.codigo);
    } catch (ignorado) {
      return false;
    }
  }

  // ---------- Pedidos repetíveis ----------
  // Cada tentativa de gravar (convidado, código Pix ou de cartão) leva um requestId. Repetir depois de uma falha usa o
  // MESMO: o servidor devolve o que já fez e nada se duplica. Só um resultado definitivo (ou uma ação nova da pessoa)
  // troca o id. Fica na memória da página e, se a sessão da aba deixar, sobrevive a recarregar.
  function criarPedidos(sessao, agora, novoId) {
    var gera = novoId || uuid;
    var relogio = agora || function () { return Date.now(); };
    var memoria = {};
    function vigentes(todos) {
      var limpo = {};
      var agoraMs = relogio();
      Object.keys(todos || {}).forEach(function (chave) {
        var item = todos[chave];
        if (item && ehUuid(item.id) && agoraMs - Number(item.em) < VALIDADE_MS) limpo[chave] = { id: item.id, em: Number(item.em) };
      });
      return limpo;
    }
    try { memoria = vigentes(JSON.parse((sessao && sessao.getItem(CHAVE_PEDIDOS)) || "{}")); } catch (ignorado) { memoria = {}; }
    function persistir() {
      try { if (sessao) sessao.setItem(CHAVE_PEDIDOS, JSON.stringify(memoria)); } catch (ignorado) {}
    }
    return {
      /** O requestId da chave: o que já existe ou um novo, guardado antes de qualquer envio. */
      obter: function (chave) {
        memoria = vigentes(memoria);
        if (!memoria[chave]) {
          var chaves = Object.keys(memoria);
          if (chaves.length >= 20) delete memoria[chaves[0]];
          memoria[chave] = { id: gera(), em: relogio() };
          persistir();
        }
        return memoria[chave].id;
      },
      esquecer: function (chave) {
        if (memoria[chave]) { delete memoria[chave]; persistir(); }
      },
      limpar: function () {
        memoria = {};
        try { if (sessao) sessao.removeItem(CHAVE_PEDIDOS); } catch (ignorado) {}
      },
    };
  }
  function normalizarNome(texto) { return String(texto == null ? "" : texto).replace(/\s+/g, " ").trim(); }
  function chaveDoConvidado(jogoId, nome, posicao) {
    return "convidado|" + jogoId + "|" + normalizarNome(nome).toLowerCase() + "|" + (posicao || "");
  }
  function chaveDoPagamento(grupoId, metodo, chargeIds) {
    return "pagamento|" + grupoId + "|" + metodo + "|" + chargeIds.slice().sort().join(",");
  }

  // ---------- Datas e valores ----------
  var SEMANA = ["domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"];
  var MESES = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"];
  function dois(n) { return (n < 10 ? "0" : "") + n; }
  function dataLocal(iso) {
    var p = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(iso || ""));
    if (!p) return null;
    var d = new Date(Number(p[1]), Number(p[2]) - 1, Number(p[3]));
    return d.getMonth() === Number(p[2]) - 1 ? d : null;
  }
  function horaCurta(hora) {
    var p = /^(\d{2}):(\d{2})/.exec(String(hora || ""));
    return p ? p[1] + ":" + p[2] : "";
  }
  /** "Sábado, 19/12 às 19:00": o dia e a hora do jogo no fuso dele, como o servidor mandou (não o fuso do aparelho). */
  function quando(dataIso, hora) {
    var d = dataLocal(dataIso);
    var h = horaCurta(hora);
    if (!d) return "";
    var dia = SEMANA[d.getDay()];
    return dia.charAt(0).toUpperCase() + dia.slice(1) + ", " + dois(d.getDate()) + "/" + dois(d.getMonth() + 1) + (h ? " às " + h : "");
  }
  function diaMes(dataIso) {
    var p = /^\d{4}-(\d{2})-(\d{2})/.exec(String(dataIso || ""));
    return p ? p[2] + "/" + p[1] : "";
  }
  function diaDaSemana(dataIso) {
    var d = dataLocal(dataIso);
    return d ? SEMANA[d.getDay()] : "";
  }
  /** "2026-12-01" ou "2026-12" → "dezembro". */
  function nomeDoMes(mes) {
    var p = /^\d{4}-(\d{2})/.exec(String(mes || ""));
    return p ? MESES[Number(p[1]) - 1] || "" : "";
  }
  /** R$ 1.234,50 sem depender do Intl do aparelho (espaço sem quebra entre "R$" e o número). */
  function brl(centavos) {
    var n = Math.round(Number(centavos));
    if (!isFinite(n)) return "";
    var negativo = n < 0;
    n = Math.abs(n);
    var reais = String(Math.floor(n / 100)).replace(/\B(?=(\d{3})+(?!\d))/g, ".");
    var cent = n % 100;
    return (negativo ? "-" : "") + "R$" + NBSP + reais + "," + (cent < 10 ? "0" : "") + cent;
  }

  // ---------- Erros da API ----------
  // Dois formatos: ApiProblem { status, code, fieldErrors, retryAfterSeconds, reason } e, nos recebimentos,
  // { error, requestId } (e { value, requestId } no sucesso).
  function codigoDoCorpo(corpo) {
    if (!corpo || typeof corpo !== "object") return "";
    return String(corpo.code || corpo.error || "");
  }
  /**
   * O que um status e um corpo de erro querem dizer, sem a regra de cada tela:
   * REDE, SESSAO, SUSPENSA, EMAIL, PAUSADA, PROIBIDO, LIMITE (segundos), NAO_ACHOU (reason), VALIDACAO (campos),
   * CONFLITO, INDISPONIVEL e OUTRO. `codigoApi` guarda o código original.
   */
  function classificar(status, corpo) {
    var codigo = codigoDoCorpo(corpo);
    var base = { codigoApi: codigo };
    function com(tipo, extra) {
      var r = { tipo: tipo, codigoApi: codigo };
      Object.keys(extra || {}).forEach(function (k) { r[k] = extra[k]; });
      return r;
    }
    if (!status) return com("REDE");
    if (status === 401) return com("SESSAO");
    if (status === 403) {
      if (codigo === "ACCOUNT_SUSPENDED") return com("SUSPENSA");
      if (codigo === "EMAIL_NOT_VERIFIED") return com("EMAIL");
      if (codigo === "SUBSCRIPTION_REQUIRED") return com("PAUSADA");
      return com("PROIBIDO");
    }
    if (status === 429) return com("LIMITE", { segundos: Number(corpo && corpo.retryAfterSeconds) > 0 ? Number(corpo.retryAfterSeconds) : 60 });
    if (status === 404) return com("NAO_ACHOU", { reason: corpo && typeof corpo.reason === "string" ? corpo.reason : "" });
    if (status === 400 || status === 422) return com("VALIDACAO", { campos: corpo && corpo.fieldErrors && typeof corpo.fieldErrors === "object" ? corpo.fieldErrors : {} });
    if (status === 409) return com("CONFLITO");
    if (status >= 500) return com("INDISPONIVEL");
    void base;
    return com("OUTRO");
  }
  /** O nome da conta (Firebase) foi recusado pelo servidor, não o nome do convidado: só este texto o distingue. */
  function erroDeNomeDaConta(campos) {
    var textos = (campos && campos.displayName) || [];
    return Array.isArray(textos) && textos.length > 0 && textos.indexOf("is required or invalid") < 0;
  }
  function minutos(segundos) { return Math.max(1, Math.ceil(Number(segundos) / 60)); }

  /** Os mesmos avisos do login do /criar/ e do /criar/lista/, para quem já tem conta. */
  var ERROS_DA_ENTRADA = {
    EMAIL_SENHA: "E-mail ou senha não conferem.",
    EMAIL_INVALIDO: "Confira o e-mail.",
    MUITAS_TENTATIVAS: "Muitas tentativas seguidas. Espere um pouco e tente de novo.",
    REDE: "Sem conexão agora. Confira a internet e tente de novo.",
    GOOGLE: "Não deu para entrar com o Google. Tente de novo ou entre com o e-mail.",
    APPLE: "Não deu para entrar com a Apple. Tente de novo ou entre com o e-mail.",
    OUTRA_FORMA: "Este e-mail já tem conta no Saqz por outro caminho. Entre como entrou da primeira vez: com o Google, com a Apple ou com o e-mail e a senha.",
  };
  function erroDaEntrada(codigo) { return ERROS_DA_ENTRADA[codigo] || ERROS_DA_ENTRADA.EMAIL_SENHA; }

  /** Mensagens que valem para qualquer tela: { titulo, texto, tentar, trocar }. */
  function mensagemGeral(tipo, extra) {
    extra = extra || {};
    switch (tipo) {
      case "REDE":
        return { titulo: "Sem conexão com o Saqz", texto: "Confira a internet e tente de novo.", tentar: true, trocar: false };
      case "INDISPONIVEL":
        return { titulo: "O Saqz não respondeu agora", texto: "Tente de novo em instantes.", tentar: true, trocar: false };
      case "SUSPENSA":
        return { titulo: "Esta conta está suspensa", texto: "Entre com outra conta ou fale com o suporte do Saqz.", tentar: false, trocar: true };
      case "EMAIL":
        return { titulo: "Confirme o e-mail desta conta", texto: "Abra a mensagem de confirmação que o Saqz mandou para o seu e-mail e tente de novo.", tentar: true, trocar: true };
      case "PAUSADA":
        return { titulo: "A lista deste grupo está pausada", texto: "O organizador precisa renovar o plano do grupo no Saqz. Fale com ele.", tentar: false, trocar: false };
      case "LIMITE":
        return {
          titulo: "Muitas tentativas seguidas",
          texto: "Espere " + minutos(extra.segundos) + (minutos(extra.segundos) === 1 ? " minuto" : " minutos") + " e abra o link de novo.",
          tentar: false, trocar: false,
        };
      case "NOME_DA_CONTA":
        return { titulo: "O nome desta conta não foi aceito", texto: "Entre com outra conta ou corrija o nome no seu perfil do Saqz e tente de novo.", tentar: false, trocar: true };
      default:
        return { titulo: "Não deu para continuar", texto: "Tente de novo em instantes.", tentar: true, trocar: false };
    }
  }

  // ---------- API ----------
  /**
   * Chamadas autenticadas. op: { base, fetch, token(forcar) → Promise<string>, tempoMs }. Devolve sempre
   * { status, ok, dados } e nunca rejeita (status 0 = sem rede ou tempo esgotado). 401: renova o token uma vez e repete
   * (a repetição só acontece quando o servidor nem chegou a processar). O token não sai daqui: nem em erro.
   */
  function criarApi(op) {
    var base = String(op.base || "").replace(/\/$/, "");
    var tempoMs = op.tempoMs || 20000;
    function uma(metodo, caminho, corpo, renovar) {
      return Promise.resolve().then(function () { return op.token(renovar); }).then(function (token) {
        var cabecalhos = { Authorization: "Bearer " + token };
        var pedido = { method: metodo, headers: cabecalhos, referrerPolicy: "no-referrer" };
        if (corpo !== undefined) {
          cabecalhos["Content-Type"] = "application/json";
          pedido.body = JSON.stringify(corpo);
        }
        var controle = typeof AbortController === "function" ? new AbortController() : null;
        var relogio = null;
        if (controle) {
          pedido.signal = controle.signal;
          relogio = setTimeout(function () { controle.abort(); }, tempoMs);
        }
        function fim() { if (relogio) clearTimeout(relogio); }
        return Promise.resolve(op.fetch(base + caminho, pedido)).then(function (resposta) {
          return Promise.resolve(resposta.text()).then(function (texto) {
            fim();
            var dados = null;
            try { dados = texto ? JSON.parse(texto) : null; } catch (ignorado) {}
            return { status: resposta.status, ok: resposta.ok, dados: dados };
          });
        }, function () { fim(); return { status: 0, ok: false, dados: null }; });
      }, function (erro) {
        // Sem token: erro de rede do Firebase é falta de conexão; o resto (conta apagada ou desativada) é sessão vencida.
        var codigo = erro && erro.code ? String(erro.code) : "";
        return { status: codigo.indexOf("network") >= 0 || !codigo ? 0 : 401, ok: false, dados: null };
      });
    }
    return function api(metodo, caminho, corpo) {
      return uma(metodo, caminho, corpo, false).then(function (r) {
        return r.status === 401 ? uma(metodo, caminho, corpo, true) : r;
      });
    };
  }

  // ---------- Convidado ----------
  var POSICOES = [
    { valor: "LEVANTADOR", rotulo: "Levantador(a)" },
    { valor: "PONTA", rotulo: "Ponteiro(a)" },
    { valor: "CENTRAL", rotulo: "Central" },
    { valor: "OPOSTO", rotulo: "Oposto(a)" },
    { valor: "LIBERO", rotulo: "Líbero" },
  ];
  function rotuloDaPosicao(valor) {
    for (var i = 0; i < POSICOES.length; i++) if (POSICOES[i].valor === valor) return POSICOES[i].rotulo;
    return "";
  }
  /** As posições do jogo, na ordem do app; vazio em jogo sem posições (o convidado não escolhe nada). */
  function posicoesDoJogo(presenca) {
    var lista = presenca && Array.isArray(presenca.positions) ? presenca.positions : [];
    var existentes = {};
    lista.forEach(function (p) { if (p && typeof p.position === "string") existentes[p.position] = true; });
    return POSICOES.filter(function (p) { return existentes[p.valor]; });
  }
  /** O anfitrião só chama convidado se está confirmado ou na espera. */
  function anfitriaoPodeChamar(presenca) {
    var propria = presenca && presenca.ownAttendance;
    return Boolean(propria && (propria.status === "CONFIRMED" || propria.status === "WAITLISTED"));
  }
  /** null se o jogo aceita convidado; senão o motivo (o servidor recusa do mesmo jeito: publicado e ainda não começou). */
  function motivoDoJogoFechado(jogo, agora) {
    if (!jogo) return "JOGO_COMECOU";
    if (jogo.status === "CANCELLED") return "JOGO_CANCELADO";
    if (jogo.status === "DRAFT") return "JOGO_NAO_PUBLICADO";
    if (jogo.status !== "PUBLISHED" || !(Date.parse(jogo.startsAt) > agora)) return "JOGO_COMECOU";
    return null;
  }
  /**
   * Se o convidado ganhar a vaga, a diária dele é do anfitrião. Só "sem diária" (noGameFee) tira essa responsabilidade;
   * valor positivo entra no texto; valor não definido (nulo, ausente ou zero sem a marca) mantém a responsabilidade, sem valor.
   */
  function taxaDoConvidado(jogo) {
    if (jogo && jogo.noGameFee === true) return { tipo: "semDiaria", centavos: 0, texto: "Este jogo não tem diária." };
    var centavos = jogo && jogo.gameFeeCents !== null && jogo.gameFeeCents !== undefined ? Number(jogo.gameFeeCents) : 0;
    if (centavos > 0) {
      return { tipo: "valor", centavos: centavos, texto: "Se a pessoa conseguir uma vaga, a diária de " + brl(centavos) + " fica por sua conta." };
    }
    return { tipo: "semValor", centavos: 0, texto: "Se a pessoa conseguir uma vaga, a diária do jogo fica por sua conta." };
  }
  function nomeDoLocal(jogo) {
    var local = jogo && jogo.venue ? jogo.venue : {};
    var nome = String(local.name || "").trim();
    var quadra = String(local.court || "").trim();
    return nome && quadra ? nome + " · " + quadra : nome || quadra;
  }
  /** Nome 2 a 80 (contando letras, não bytes), sem caracteres de controle; posição só se o jogo tem posições. */
  function validarConvidado(nomeBruto, posicoes, posicao) {
    var nome = normalizarNome(nomeBruto);
    var tamanho = Array.from(nome).length;
    if (!nome) return { ok: false, campo: "nome", texto: "Digite o nome do convidado." };
    if (tamanho < 2) return { ok: false, campo: "nome", texto: "Use pelo menos duas letras no nome." };
    if (tamanho > 80) return { ok: false, campo: "nome", texto: "O nome pode ter até 80 letras." };
    if (/[\u0000-\u001F\u007F-\u009F]/.test(nome)) return { ok: false, campo: "nome", texto: "O nome tem um caractere que não podemos usar." };
    var escolhida = "";
    if (posicoes && posicoes.length) {
      var valida = posicoes.some(function (p) { return p.valor === posicao; });
      if (!valida) return { ok: false, campo: "posicao", texto: "Escolha a posição do convidado." };
      escolhida = posicao;
    }
    return { ok: true, nome: nome, posicao: escolhida };
  }
  /** O que o POST .../attendance/guests respondeu: criado, anfitriao, fechada, nome, posicao ou o erro geral. */
  function resultadoDoConvidado(status, corpo) {
    if (status === 201 && corpo && typeof corpo.displayName === "string" && corpo.guestSeq > 0) {
      return {
        tipo: "criado",
        convidado: { nome: corpo.displayName, status: corpo.status === "CONFIRMED" ? "CONFIRMED" : "WAITLISTED", posicao: typeof corpo.position === "string" ? corpo.position : "" },
      };
    }
    var c = classificar(status, corpo);
    if (c.tipo === "CONFLITO" && c.codigoApi === "ATTENDANCE_HOST_NOT_GOING") return { tipo: "anfitriao" };
    if (c.tipo === "CONFLITO" && c.codigoApi === "ATTENDANCE_FROZEN") return { tipo: "fechada" };
    if (c.tipo === "CONFLITO" && c.codigoApi === "ATTENDANCE_DEADLINE_PASSED") return { tipo: "fechada" };
    if (c.tipo === "VALIDACAO") {
      if (erroDeNomeDaConta(c.campos)) return { tipo: "erro", erro: "NOME_DA_CONTA" };
      if (c.campos.position) return { tipo: "posicao" };
      return { tipo: "nome" };
    }
    if (c.tipo === "NAO_ACHOU" || c.tipo === "PROIBIDO") return { tipo: "fora" };
    return { tipo: "erro", erro: c.tipo, segundos: c.segundos };
  }
  /** O que POST /api/attendance-links/resolve respondeu. */
  function resultadoDaResolucao(status, corpo) {
    if (status === 200 && corpo && ehUuid(corpo.groupId) && ehUuid(corpo.gameId)) return { tipo: "ok", groupId: corpo.groupId, gameId: corpo.gameId };
    var c = classificar(status, corpo);
    if (c.tipo === "NAO_ACHOU") {
      var motivos = { GAME_STARTED: "JOGO_COMECOU", GAME_CANCELLED: "JOGO_CANCELADO", GAME_UNPUBLISHED: "JOGO_NAO_PUBLICADO" };
      return { tipo: "erro", erro: motivos[c.reason] || "LINK_INVALIDO" };
    }
    if (c.tipo === "VALIDACAO" && erroDeNomeDaConta(c.campos)) return { tipo: "erro", erro: "NOME_DA_CONTA" };
    if (c.tipo === "VALIDACAO") return { tipo: "erro", erro: "LINK_INVALIDO" };
    return { tipo: "erro", erro: c.tipo, segundos: c.segundos };
  }
  /** Textos de cada erro do convidado, na ordem do que a pessoa pode fazer. */
  function mensagemDoConvidado(erro, extra) {
    switch (erro) {
      case "LINK_INVALIDO":
        return {
          titulo: "Este link não abriu para esta conta",
          texto: "O link pode estar incompleto ou ser de um grupo em que esta conta não está. Confira se entrou com a mesma conta que usa no grupo. Se for, volte ao WhatsApp e toque no botão de novo.",
          tentar: false, trocar: true,
        };
      case "JOGO_COMECOU":
        return { titulo: "Este jogo já começou", texto: "Não dá mais para chamar convidados para ele. Quando a lista do próximo jogo chegar no grupo, toque no botão de novo.", tentar: false, trocar: false };
      case "JOGO_CANCELADO":
        return { titulo: "Este jogo foi cancelado", texto: "Não há mais lista para ele. Quando houver outro jogo, a lista chega no grupo.", tentar: false, trocar: false };
      case "JOGO_NAO_PUBLICADO":
        return { titulo: "A lista deste jogo ainda não abriu", texto: "O organizador ainda não publicou o jogo. Tente de novo quando a lista chegar no grupo.", tentar: true, trocar: false };
      case "FECHADA":
        return { titulo: "A lista deste jogo está fechada", texto: "O organizador fechou a lista, então não dá mais para chamar convidados agora.", tentar: false, trocar: false };
      case "FORA":
        return { titulo: "Esta conta não está neste jogo", texto: "Entre com a conta que você usa no grupo do WhatsApp.", tentar: false, trocar: true };
      default:
        return mensagemGeral(erro, extra);
    }
  }
  /** O convite para a pessoa (sem link, sem código, sem dado de quem convida): ela não precisa entrar no grupo. */
  function mensagemDoConvite(dados) {
    var nome = normalizarNome(dados.nome);
    var grupo = normalizarNome(dados.grupo);
    var onde = normalizarNome(dados.local);
    var dia = String(dados.quando || "").trim();
    var jogo = grupo ? "do " + grupo : "do jogo";
    var texto = "Oi, " + nome + "! 🏐 Coloquei seu nome na lista de espera " + jogo;
    if (dia) texto += ": " + dia.charAt(0).toLowerCase() + dia.slice(1);
    if (onde) texto += ", em " + onde;
    return texto + ". Te aviso se a vaga sair!";
  }
  function urlDoWhatsApp(texto) { return "https://wa.me/?text=" + encodeURIComponent(String(texto || "")); }
  /**
   * Abre o WhatsApp com o texto, só dentro do toque da pessoa. ambiente: { navigator, telaDeToque, abrir(url) }.
   * Devolve "compartilhou", "cancelou" (fechou a lista de apps) ou "abriu" (wa.me).
   */
  function compartilhar(texto, ambiente) {
    var nav = ambiente.navigator;
    var porWaMe = function () { ambiente.abrir(urlDoWhatsApp(texto)); return "abriu"; };
    if (!(nav && typeof nav.share === "function" && ambiente.telaDeToque)) return Promise.resolve().then(porWaMe);
    var pedido;
    try { pedido = nav.share({ text: String(texto) }); } catch (erro) { return Promise.resolve().then(porWaMe); }
    return Promise.resolve(pedido).then(function () { return "compartilhou"; }, function (erro) {
      if (erro && erro.name === "AbortError") return "cancelou";
      return porWaMe();
    });
  }

  // ---------- Acerto ----------
  /** O destino do link do acerto: um jogo ou um mês do grupo, nunca os dois nem nenhum. */
  function alvoDoAcerto(destino) {
    if (!destino || typeof destino !== "object" || !ehUuid(destino.groupId)) return null;
    var temJogo = destino.gameId !== undefined && destino.gameId !== null && destino.gameId !== "";
    var temMes = destino.billingMonth !== undefined && destino.billingMonth !== null && destino.billingMonth !== "";
    if (temJogo === temMes) return null;
    if (temJogo) return ehUuid(destino.gameId) ? { groupId: destino.groupId, gameId: destino.gameId, mes: null } : null;
    var mes = /^(\d{4})-(0[1-9]|1[0-2])(?:-01)?$/.exec(String(destino.billingMonth));
    return mes ? { groupId: destino.groupId, gameId: null, mes: mes[1] + "-" + mes[2] } : null;
  }
  function cobrancaValida(c) {
    return Boolean(c && ehUuid(c.chargeId) && Number.isInteger(c.payableCents) && c.payableCents > 0 &&
      (c.kind === "MONTHLY" || c.kind === "GAME" || c.kind === "OTHER"));
  }
  /**
   * Só o que o link diz: as cobranças em aberto DESTE jogo (a do atleta e as dos convidados dele) ou da mensalidade DESTE
   * mês. O /me já traz só as cobranças de quem está logado; aqui se descarta o resto do que ele deve. Devolve null se
   * alguma cobrança do alvo veio malformada (o valor não pode ser adivinhado).
   */
  function cobrancasDoAlvo(abertas, alvo) {
    if (!Array.isArray(abertas) || !alvo) return null;
    var vistas = {};
    var doAlvo = [];
    for (var i = 0; i < abertas.length; i++) {
      var c = abertas[i];
      var pertence = alvo.gameId
        ? Boolean(c) && c.kind === "GAME" && c.gameId === alvo.gameId
        : Boolean(c) && c.kind === "MONTHLY" && String(c.billingMonth || "").slice(0, 7) === alvo.mes;
      if (!pertence) continue;
      if (!cobrancaValida(c) || vistas[c.chargeId]) return null;
      vistas[c.chargeId] = true;
      doAlvo.push(c);
    }
    return doAlvo;
  }
  function rotuloDaCobranca(c, propriaUnica) {
    if (c.kind === "MONTHLY") return "Mensalidade de " + (nomeDoMes(c.billingMonth) || diaMes(c.dueDate));
    if (c.guestName) return "Convidado: " + c.guestName;
    if (propriaUnica) return "Sua diária";
    var dia = diaDaSemana(c.dueDate);
    return dia ? "Jogo de " + dia : "Jogo";
  }
  /** O recorte da tela de pagamento: título, assunto, linhas, total e para quem vai. */
  function resumoDoAcerto(me, alvo, cobrancas) {
    var mensal = Boolean(alvo.mes);
    var proprias = cobrancas.filter(function (c) { return !c.guestName; }).length;
    var linhas = cobrancas.map(function (c) { return { rotulo: rotuloDaCobranca(c, cobrancas.length === 1 || proprias === 1), valor: brl(c.payableCents) }; });
    var total = cobrancas.reduce(function (soma, c) { return soma + c.payableCents; }, 0);
    var primeira = cobrancas[0];
    var assunto;
    if (mensal) {
      assunto = "Mensalidade de " + (nomeDoMes(alvo.mes) || diaMes(primeira.dueDate));
      assunto += (primeira.overdue ? " · venceu em " : " · vence em ") + diaMes(primeira.dueDate);
    } else {
      var dia = diaDaSemana(primeira.dueDate);
      assunto = (dia ? "Jogo de " + dia + " · " : "Jogo · ") + diaMes(primeira.dueDate);
    }
    var nome = typeof me.payeeName === "string" ? me.payeeName.trim() : "";
    return {
      grupo: typeof me.groupName === "string" && me.groupName.trim() ? me.groupName.trim() : "",
      titulo: mensal ? "Pagar mensalidade" : "Pagar meu jogo",
      assunto: assunto,
      linhas: linhas,
      total: brl(total),
      totalCentavos: total,
      destinatario: nome ? "Quem recebe: " + nome + ", organizador" : "Quem recebe: o organizador do grupo",
      atrasada: cobrancas.some(function (c) { return c.overdue; }),
      mensal: mensal,
      // Uma cobrança só: o jogo ou o mês já estão no topo e o valor é o total. Com várias (a diária e a dos convidados), uma linha cada.
      exibirLinhas: cobrancas.length > 1,
    };
  }
  /** Meios que a pessoa pode usar agora, só os que o servidor disse que valem. */
  function metodosDoAcerto(me) {
    var lista = Array.isArray(me.methods) ? me.methods : [];
    var metodos = [];
    if (lista.indexOf("PIX") >= 0 && me.pixReady === true) metodos.push("PIX");
    if (lista.indexOf("CARD") >= 0) metodos.push("CARD");
    return metodos;
  }
  /**
   * A mensalidade no cartão (recorrência) quando o alvo é a mensalidade. A página nunca oferece contratar nem cancelar.
   * ACTIVE e AUTHORIZING: o débito automático cuida da cobrança, então a tela mostra os dados dele e NÃO oferece pagar de novo
   * (bloqueia: true), mesmo sem cobrança em aberto no mês do link (mensalidade futura). REFUSED (cartão recusado): o mês em
   * aberto pode ser pago avulso, no Pix ou no cartão (bloqueia: false).
   */
  function recorrenciaDoAcerto(me, cobrancas, alvo) {
    var r = me && me.recurrence;
    var mensal = cobrancas.some(function (c) { return c.kind === "MONTHLY"; }) || Boolean(alvo && alvo.mes);
    if (!r || typeof r !== "object" || !mensal) return null;
    var proxima = /^\d{4}-\d{2}-\d{2}/.test(String(r.nextChargeDate || "")) ? diaMes(r.nextChargeDate) : "";
    var valor = Number.isInteger(r.amountCents) && r.amountCents > 0 ? brl(r.amountCents) : "";
    var dados = [];
    if (valor) dados.push({ rotulo: "Valor no cartão", valor: valor + " por mês" });
    if (r.status === "REFUSED" && cobrancas.some(function (c) { return c.chargeId === r.refusedChargeId; })) {
      return {
        tipo: "recusada", bloqueia: false, titulo: "O cartão do pagamento automático não passou", dados: dados,
        texto: "Esta mensalidade continua em aberto. Você pode pagar agora no Pix ou no cartão.",
      };
    }
    if (proxima) dados.push({ rotulo: "Próxima cobrança", valor: proxima });
    if (r.status === "AUTHORIZING") {
      return {
        tipo: "confirmando", bloqueia: true, titulo: "Confirmando o cartão do pagamento automático", dados: dados,
        texto: "Assim que o cartão for confirmado, a mensalidade é cobrada por ele. Não precisa pagar de novo por aqui.",
      };
    }
    if (r.status === "ACTIVE") {
      return {
        tipo: "ativa", bloqueia: true, titulo: "Pagamento automático no cartão", dados: dados,
        texto: "A mensalidade é cobrada no cartão cadastrado. Não precisa pagar por aqui.",
      };
    }
    return null;
  }
  function ehBase64(texto) { return /^[A-Za-z0-9+/]+={0,2}$/.test(texto) && texto.length % 4 === 0; }
  /** Só o endereço de cartão do Asaas (https): nada de link arbitrário vindo da resposta. */
  function urlDoCartaoValida(url) {
    if (typeof url !== "string" || url.length > 2048 || /[\s\u0000-\u001F]/.test(url)) return false;
    var u;
    try { u = new URL(url); } catch (ignorado) { return false; }
    if (u.protocol !== "https:" || u.username || u.password || u.port) return false;
    return ["asaas.com", "www.asaas.com", "sandbox.asaas.com", "www.sandbox.asaas.com"].indexOf(u.hostname) >= 0;
  }
  /**
   * O código de pagamento da resposta, ou null se não bate com o que foi pedido (meio e cobranças) ou veio malformado.
   * PENDING sem pix e sem cartão é válido: o servidor ainda está criando o código (preparando: true) e a página só consulta
   * o mesmo codeId, sem pedir outro.
   */
  function lerCodigo(valor, esperado) {
    if (!valor || typeof valor !== "object" || !ehUuid(valor.codeId)) return null;
    if (valor.method !== esperado.metodo || !Array.isArray(valor.chargeIds)) return null;
    var pedidos = esperado.chargeIds.slice().sort();
    var recebidos = valor.chargeIds.slice().sort();
    if (pedidos.length !== recebidos.length || pedidos.some(function (id, i) { return id !== recebidos[i]; })) return null;
    if (["PENDING", "PAID", "EXPIRED", "CANCELLED"].indexOf(valor.status) < 0 || !Number.isInteger(valor.amountCents) || valor.amountCents <= 0) return null;
    var codigo = { id: valor.codeId, metodo: valor.method, centavos: valor.amountCents, status: valor.status, pix: null, cartaoUrl: "", preparando: false };
    if (valor.status !== "PENDING") return codigo;
    if (valor.method === "PIX") {
      if (valor.pix === null || valor.pix === undefined) { codigo.preparando = true; return codigo; }
      var payload = valor.pix.payload;
      if (typeof payload !== "string" || !/^[\x20-\x7E]{20,1500}$/.test(payload)) return null;
      var imagem = valor.pix.image;
      var temImagem = typeof imagem === "string" && imagem.length > 0 && imagem.length <= 2000000 && ehBase64(imagem);
      codigo.pix = { payload: payload, imagem: temImagem ? imagem : "" };
      return codigo;
    }
    if (valor.card === null || valor.card === undefined) { codigo.preparando = true; return codigo; }
    if (!urlDoCartaoValida(valor.card.checkoutUrl)) return null;
    codigo.cartaoUrl = valor.card.checkoutUrl;
    return codigo;
  }
  /** O que um endpoint do envelope respondeu: ok (valor), pendente (resultado ainda incerto) ou o erro. */
  function resultadoDoEnvelope(status, corpo) {
    if (status === 200 && corpo && typeof corpo === "object" && corpo.value !== undefined && corpo.value !== null) return { tipo: "ok", valor: corpo.value };
    var codigo = codigoDoCorpo(corpo);
    if (status === 202 || codigo === "RESULT_PENDING") return { tipo: "pendente" };
    var c = classificar(status, corpo);
    if (c.tipo === "SESSAO" || c.tipo === "REDE" || c.tipo === "SUSPENSA" || c.tipo === "EMAIL" || c.tipo === "LIMITE") return { tipo: "erro", erro: c.tipo };
    if (codigo === "NOT_FOUND" || codigo === "UNAUTHORIZED" || c.tipo === "NAO_ACHOU") return { tipo: "erro", erro: "NAO_ACHOU" };
    if (codigo === "DOCUMENT_REQUIRED") return { tipo: "erro", erro: "CPF" };
    if (codigo === "CHARGE_NOT_PAYABLE") return { tipo: "erro", erro: "COBRANCA_MUDOU" };
    if (codigo === "PIX_NOT_READY") return { tipo: "erro", erro: "PIX_NAO_PRONTO" };
    if (codigo === "CONFLICT") return { tipo: "erro", erro: "CONFLITO" };
    if (codigo === "INVALID_INPUT" || c.tipo === "VALIDACAO") return { tipo: "erro", erro: "INVALIDO" };
    if (codigo === "PROVIDER_UNAVAILABLE" || codigo === "CONFIGURATION_UNAVAILABLE" || c.tipo === "INDISPONIVEL") return { tipo: "erro", erro: "INDISPONIVEL" };
    if (status === 403 || c.tipo === "PROIBIDO") return { tipo: "erro", erro: "DESATIVADO" };
    return { tipo: "erro", erro: "OUTRO" };
  }
  /** Textos de cada erro do acerto. */
  function mensagemDoAcerto(erro, extra) {
    switch (erro) {
      case "LINK_INVALIDO":
        return {
          titulo: "Não achamos este pagamento nesta conta",
          texto: "O link pode estar incompleto ou ser de um grupo em que esta conta não está. Entre com a mesma conta que você usa no grupo. Se for, volte ao WhatsApp e toque no botão de novo.",
          tentar: false, trocar: true,
        };
      case "NAO_ACHOU":
        return { titulo: "Não achamos esta cobrança nesta conta", texto: "Confira se entrou com a mesma conta que você usa no grupo.", tentar: false, trocar: true };
      case "INVALIDO":
        return { titulo: "Não deu para gerar o pagamento", texto: "Recarregue a página e tente de novo.", tentar: true, trocar: false };
      case "OUTRO":
        return { titulo: "Não deu para continuar", texto: "Recarregue a página e tente de novo.", tentar: true, trocar: false };
      default:
        return mensagemGeral(erro, extra);
    }
  }

  // ---------- CPF ----------
  function digitosDoCpf(texto) { return String(texto == null ? "" : texto).replace(/\D/g, "").slice(0, 11); }
  function cpfValido(texto) {
    var d = String(texto || "");
    if (!/^\d{11}$/.test(d) || /^(\d)\1{10}$/.test(d)) return false;
    function verificador(tamanho) {
      var soma = 0;
      for (var i = 0; i < tamanho; i++) soma += Number(d.charAt(i)) * (tamanho + 1 - i);
      var resto = (soma * 10) % 11;
      return resto === 10 ? 0 : resto;
    }
    return verificador(9) === Number(d.charAt(9)) && verificador(10) === Number(d.charAt(10));
  }
  function formatarCpf(texto) {
    var d = digitosDoCpf(texto);
    var saida = d.slice(0, 3);
    if (d.length > 3) saida += "." + d.slice(3, 6);
    if (d.length > 6) saida += "." + d.slice(6, 9);
    if (d.length > 9) saida += "-" + d.slice(9, 11);
    return saida;
  }

  return {
    CODIGO_CONVIDADO: CODIGO_CONVIDADO,
    CODIGO_ACERTO: CODIGO_ACERTO,
    CHAVE_LINK: CHAVE_LINK,
    CHAVE_PEDIDOS: CHAVE_PEDIDOS,
    POSICOES: POSICOES,
    uuid: uuid,
    ehUuid: ehUuid,
    lerLink: lerLink,
    guardarLink: guardarLink,
    criarPedidos: criarPedidos,
    chaveDoConvidado: chaveDoConvidado,
    chaveDoPagamento: chaveDoPagamento,
    normalizarNome: normalizarNome,
    quando: quando,
    diaMes: diaMes,
    nomeDoMes: nomeDoMes,
    brl: brl,
    classificar: classificar,
    mensagemGeral: mensagemGeral,
    erroDaEntrada: erroDaEntrada,
    criarApi: criarApi,
    rotuloDaPosicao: rotuloDaPosicao,
    posicoesDoJogo: posicoesDoJogo,
    anfitriaoPodeChamar: anfitriaoPodeChamar,
    motivoDoJogoFechado: motivoDoJogoFechado,
    taxaDoConvidado: taxaDoConvidado,
    nomeDoLocal: nomeDoLocal,
    validarConvidado: validarConvidado,
    resultadoDoConvidado: resultadoDoConvidado,
    resultadoDaResolucao: resultadoDaResolucao,
    mensagemDoConvidado: mensagemDoConvidado,
    mensagemDoConvite: mensagemDoConvite,
    urlDoWhatsApp: urlDoWhatsApp,
    compartilhar: compartilhar,
    alvoDoAcerto: alvoDoAcerto,
    cobrancasDoAlvo: cobrancasDoAlvo,
    resumoDoAcerto: resumoDoAcerto,
    metodosDoAcerto: metodosDoAcerto,
    recorrenciaDoAcerto: recorrenciaDoAcerto,
    urlDoCartaoValida: urlDoCartaoValida,
    lerCodigo: lerCodigo,
    resultadoDoEnvelope: resultadoDoEnvelope,
    mensagemDoAcerto: mensagemDoAcerto,
    digitosDoCpf: digitosDoCpf,
    cpfValido: cpfValido,
    formatarCpf: formatarCpf,
  };
});
