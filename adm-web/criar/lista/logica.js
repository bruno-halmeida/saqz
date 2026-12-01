// Lista no grupo e Pronto do onboarding na web (saqz.app/criar/lista/, fatia 4): o que não depende da página.
// O grupo guardado no navegador (para quem volta outro dia cair no Pronto), o link do grupo do WhatsApp, as respostas do
// vínculo, o exemplo da lista, o texto do "Eu mando a lista" em partes, o compartilhar, o telefone e o placar do Pronto.
// Sem DOM: o mesmo arquivo roda na página e nos testes (node --test adm-web/tests/criar-*.test.cjs).
(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  else root.SaqzLista = api;
})(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  var CHAVE = "saqz-criar-grupo";
  var VERSAO = 1;
  var UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
  var SEMANA = ["domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"];
  var MODOS = ["saqz", "eu-mando"];

  // ---------- O grupo guardado no navegador ----------
  // { v, groupId, gameId, modo: null | "saqz" | "eu-mando", link: link do grupo que pediu aprovação, avisos: null | "pulou",
  //   nome: o nome do grupo, para a tela de entrar dizer qual grupo está salvo quando a sessão caiu }
  function normalizarGrupo(cru) {
    if (!cru || typeof cru !== "object" || !UUID.test(String(cru.groupId)) || !UUID.test(String(cru.gameId))) return null;
    var nome = typeof cru.nome === "string" ? cru.nome.trim() : "";
    return {
      v: VERSAO,
      groupId: String(cru.groupId),
      gameId: String(cru.gameId),
      modo: MODOS.indexOf(cru.modo) >= 0 ? cru.modo : null,
      link: typeof cru.link === "string" && linkDoGrupo(cru.link) ? cru.link : null,
      avisos: cru.avisos === "pulou" ? "pulou" : null,
      nome: nome && nome.length <= 80 ? nome : null,
    };
  }
  function lerGrupo(armazenamento) {
    try {
      return normalizarGrupo(JSON.parse(armazenamento.getItem(CHAVE) || "null"));
    } catch (ignorado) {
      return null;
    }
  }
  function guardarGrupo(armazenamento, registro) {
    var limpo = normalizarGrupo(registro);
    if (!limpo || !armazenamento) return limpo;
    try { armazenamento.setItem(CHAVE, JSON.stringify(limpo)); } catch (ignorado) {}
    return limpo;
  }
  /** Mesmo grupo: mantém o que já se sabia dele (modo, link, avisos); outro grupo começa do zero. */
  function grupoDaPagina(guardado, groupId, gameId) {
    if (guardado && guardado.groupId === groupId) {
      return normalizarGrupo({
        groupId: groupId, gameId: gameId || guardado.gameId, modo: guardado.modo, link: guardado.link, avisos: guardado.avisos,
        nome: guardado.nome,
      });
    }
    return normalizarGrupo({ groupId: groupId, gameId: gameId });
  }

  // ---------- Link do grupo do WhatsApp ----------
  // O backend aceita o link ou só o código (10 a 50 letras e números): aqui o mesmo, achando o link no meio de um texto
  // colado ("Abra este link para entrar no meu grupo do WhatsApp: https://chat.whatsapp.com/…").
  function linkDoGrupo(texto) {
    var t = String(texto || "").trim();
    var noTexto = /chat\.whatsapp\.com\/(?:invite\/)?([A-Za-z0-9]{10,50})(?![A-Za-z0-9])/i.exec(t);
    if (noTexto) return "https://chat.whatsapp.com/" + noTexto[1];
    if (/^[A-Za-z0-9]{10,50}$/.test(t)) return t;
    return null;
  }

  // ---------- Respostas do vínculo (PUT e GET de /api/groups/{id}/whatsapp-binding) ----------
  var ERROS = {
    vazio: "Cole o link do grupo do WhatsApp.",
    formato: "Esse não é o link de um grupo do WhatsApp. Ele começa com chat.whatsapp.com/.",
    invalido: "Esse link não abriu nenhum grupo. No WhatsApp, toque em Convidar via link e em Copiar link, e cole aqui de novo.",
    emUso: "Esse grupo do WhatsApp já está ligado a outro grupo do Saqz. Confira se colou o link do grupo certo.",
    desligado: "Colocar o Saqz no grupo ainda não está liberado na sua conta. Mande a lista você mesmo, pelo botão abaixo.",
    semPermissao: "Só quem organiza o grupo no Saqz pode colocar a lista no WhatsApp.",
    naoAchou: "Não achamos este grupo nesta conta.",
    foraDoAr: "O WhatsApp do Saqz não respondeu agora. Tente de novo em alguns minutos ou mande a lista você mesmo.",
    rede: "Não deu para falar com o Saqz agora. Confira a internet e tente de novo.",
  };
  /**
   * tipo: "ativo" (200: a lista vai para o grupo), "pendente" (202: falta um admin aprovar), "sessao" (401) ou "erro".
   * erro.campo: o erro é do link (fica embaixo do campo); erro.euMando: o caminho é mandar a lista você mesmo.
   */
  function resultadoDoVinculo(status, corpo) {
    corpo = corpo || {};
    if (status === 200) return { tipo: "ativo", grupoDoWhatsApp: corpo.groupName || "", listaSaiu: corpo.listSent === true };
    if (status === 202) return { tipo: "pendente", grupoDoWhatsApp: corpo.groupName || "" };
    if (status === 401) return { tipo: "sessao" };
    var erro;
    if (status === 422) erro = { texto: ERROS.invalido, campo: true };
    else if (status === 409) erro = { texto: ERROS.emUso, campo: true };
    else if (status === 403 && corpo.code === "FEATURE_DISABLED") erro = { texto: ERROS.desligado, euMando: true };
    else if (status === 403) erro = { texto: ERROS.semPermissao };
    else if (status === 404) erro = { texto: ERROS.naoAchou };
    else if (status === 502 || status === 503) erro = { texto: ERROS.foraDoAr, euMando: true };
    else erro = { texto: ERROS.rede };
    return { tipo: "erro", erro: erro };
  }
  /** GET do vínculo: "ativo", "pendente", "quebrado" (o Saqz saiu do grupo), "desligado" (no app) ou "nenhum". */
  function estadoDoVinculo(corpo) {
    var status = corpo && corpo.status;
    if (status === "ACTIVE") return "ativo";
    if (status === "PENDING_APPROVAL") return "pendente";
    if (status === "BROKEN") return "quebrado";
    if (status === "DISABLED") return "desligado";
    return "nenhum";
  }
  /** Qual tela abre: o vínculo do backend manda; sem vínculo, quem já mandou a lista por conta própria vai ao Pronto. */
  function telaInicial(vinculo, registro, ancora) {
    if (vinculo === "ativo") return "pronto";
    if (ancora === "eu-mando") return "eu-mando";
    if (vinculo === "pendente") return "pendente";
    if (registro && registro.modo === "eu-mando" && vinculo === "nenhum") return "pronto";
    return "lista";
  }

  // ---------- Entrar de novo (a sessão caiu: saiu para copiar o link no WhatsApp, outro navegador, sessão vencida) ----------
  /** Quem pode seguir com o grupo: dono ou admin. O atleta da conta que entrou não é "o dono do grupo guardado". */
  function donoDoGrupo(grupo) {
    var papel = grupo && grupo.role;
    return !papel || papel === "OWNER" || papel === "ADMIN";
  }
  /** Os mesmos avisos do login do /criar/, para quem já tem conta. */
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
  /** "O Vôlei de quinta está salvo." ou, sem o nome guardado, "O seu grupo está salvo." */
  function grupoSalvo(registro) {
    return (registro && registro.nome ? "O grupo " + registro.nome : "O seu grupo") + " está salvo. Entre com a mesma conta e siga de onde parou.";
  }

  // ---------- Datas ----------
  function dataLocal(iso) {
    var p = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(iso || ""));
    return p ? new Date(Number(p[1]), Number(p[2]) - 1, Number(p[3])) : null;
  }
  function dois(n) { return (n < 10 ? "0" : "") + n; }
  /** Como a lista do WhatsApp escreve: "quinta, 03/12 às 20:00". */
  function quandoNaLista(localDate, localTime) {
    var d = dataLocal(localDate);
    if (!d) return "";
    return SEMANA[d.getDay()] + ", " + dois(d.getDate()) + "/" + dois(d.getMonth() + 1) + " às " + String(localTime || "").slice(0, 5);
  }
  /** Como o Pronto escreve: "Quinta, 3/12 às 20:00". */
  function quandoNoPronto(localDate, localTime) {
    var d = dataLocal(localDate);
    if (!d) return "";
    var dia = SEMANA[d.getDay()];
    return dia.charAt(0).toUpperCase() + dia.slice(1) + ", " + d.getDate() + "/" + (d.getMonth() + 1) + " às " + String(localTime || "").slice(0, 5);
  }
  /** "quinta, 3/12": o dia do aviso "O jogo de quinta, 3/12 está salvo." */
  function diaCurto(localDate) {
    var d = dataLocal(localDate);
    return d ? SEMANA[d.getDay()] + ", " + d.getDate() + "/" + (d.getMonth() + 1) : "";
  }

  // ---------- Exemplo da lista que chega no grupo (quadro Nova-zap-lista) ----------
  /** dados: dono (nome de quem liga), modalidade, data (AAAA-MM-DD), hora, local, vagas. O dono já vem confirmado. */
  function exemploDaLista(dados) {
    var esporte = dados.modalidade === "FOOTVOLLEY" ? "futevôlei" : "vôlei";
    var dono = String(dados.dono || "").trim() || "Você";
    return {
      intro: dono + " colocou a lista do " + esporte + " aqui. Toque em Vou para confirmar.",
      linhas: [
        "Jogo: " + quandoNaLista(dados.data, dados.hora),
        "Local: " + (dados.local || ""),
        "Vagas: 1/" + (dados.vagas || 12),
      ],
      confirmados: [dono],
    };
  }

  // ---------- O texto do "Eu mando a lista", em partes para desenhar ----------
  // Cada linha vira uma lista de partes: texto, negrito (*assim*, como o WhatsApp) e link. Desenhado com textContent.
  function partesDoTexto(texto) {
    return String(texto || "").split("\n").map(function (linha) {
      var partes = [];
      var resto = linha;
      var padrao = /(\*[^*\n]+\*)|(https?:\/\/\S+)/;
      var m;
      while ((m = padrao.exec(resto))) {
        if (m.index > 0) partes.push({ tipo: "texto", valor: resto.slice(0, m.index) });
        if (m[1]) partes.push({ tipo: "negrito", valor: m[1].slice(1, -1) });
        else partes.push({ tipo: "link", valor: m[2] });
        resto = resto.slice(m.index + m[0].length);
      }
      if (resto) partes.push({ tipo: "texto", valor: resto });
      return partes;
    });
  }

  // ---------- Compartilhar ----------
  function urlDoWhatsApp(texto) { return "https://wa.me/?text=" + encodeURIComponent(String(texto || "")); }
  /** O compartilhar do celular abre a lista de apps (WhatsApp entre eles); no computador, o WhatsApp Web pelo wa.me. */
  function usaCompartilharDoCelular(nav, telaDeToque) {
    return Boolean(nav && typeof nav.share === "function" && telaDeToque);
  }
  /**
   * Abre o WhatsApp com o texto. ambiente: { navigator, telaDeToque, abrir(url) }. Devolve uma promessa com
   * "compartilhou" (o celular confirmou o envio), "cancelou" (fechou a lista de apps) ou "abriu" (o wa.me foi aberto).
   */
  function compartilhar(texto, ambiente) {
    var nav = ambiente.navigator;
    var porWaMe = function () { ambiente.abrir(urlDoWhatsApp(texto)); return "abriu"; };
    if (!usaCompartilharDoCelular(nav, ambiente.telaDeToque)) return Promise.resolve().then(porWaMe);
    var pedido;
    try {
      pedido = nav.share({ text: String(texto) });
    } catch (erro) {
      return Promise.resolve().then(porWaMe);
    }
    return Promise.resolve(pedido).then(function () { return "compartilhou"; }, function (erro) {
      if (erro && erro.name === "AbortError") return "cancelou";
      return porWaMe();
    });
  }

  // ---------- Telefone (mesma máscara do /comecar/ e da página de links: DDD + número, sem +55 no campo) ----------
  function digitosDoTelefone(texto) {
    var d = String(texto || "").replace(/\D/g, "");
    if (d.length > 11 && d.indexOf("55") === 0) d = d.slice(2);
    return d.slice(0, 11);
  }
  function formatarTelefone(digitos) {
    var d = digitosDoTelefone(digitos);
    if (!d) return "";
    if (d.length <= 2) return "(" + d;
    var ddd = "(" + d.slice(0, 2) + ") ";
    var resto = d.slice(2);
    var corte = d.length === 11 ? 5 : 4;
    return resto.length <= corte ? ddd + resto : ddd + resto.slice(0, corte) + "-" + resto.slice(corte);
  }
  function telefoneValido(digitos) { return /^\d{10,11}$/.test(String(digitos || "")); }
  /** O telefone da conta (+5511966665555) do jeito que a pessoa lê. */
  function telefoneDaConta(phone) { return phone ? formatarTelefone(phone) : ""; }

  // ---------- Pronto: placar e quem confirmou ----------
  function iniciais(nome) {
    var partes = String(nome || "").trim().split(/\s+/).filter(Boolean);
    if (!partes.length) return "";
    return (partes[0].charAt(0) + (partes.length > 1 ? partes[partes.length - 1].charAt(0) : "")).toUpperCase();
  }
  /** roster: o GET .../attendance/roster; capacidade: vagas do jogo; eu: id da conta (para o "Vai · você"). */
  function placar(roster, capacidade, eu) {
    roster = roster || {};
    var confirmados = (roster.confirmed || []).map(function (p) {
      var convidado = Number(p.guestSeq) > 0;
      var voce = !convidado && eu && p.memberId === eu;
      var detalhe = "Vai";
      if (voce) detalhe = "Vai · você";
      else if (convidado && p.hostDisplayName) detalhe = "Vai · convidado de " + p.hostDisplayName;
      return { nome: p.displayName || "", iniciais: iniciais(p.displayName), detalhe: detalhe };
    });
    return {
      vao: confirmados.length,
      capacidade: Number(capacidade) || 0,
      espera: (roster.waitlisted || []).length,
      naoVai: (roster.declined || []).length,
      confirmados: confirmados,
    };
  }

  /**
   * O jogo do Pronto: o guardado enquanto estiver aberto; depois dele, o próximo publicado da série (quem volta outro dia
   * vê o jogo da semana); sem nenhum aberto, o guardado mesmo (a lista final).
   */
  function jogoAtual(guardado, jogos, agora) {
    var aberto = function (j) { return j && j.status === "PUBLISHED" && Date.parse(j.startsAt) > agora; };
    if (aberto(guardado)) return guardado;
    var proximos = (jogos || []).filter(aberto).sort(function (a, b) { return Date.parse(a.startsAt) - Date.parse(b.startsAt); });
    return proximos[0] || guardado;
  }
  function jogoAberto(jogo, agora) { return Boolean(jogo && jogo.status === "PUBLISHED" && Date.parse(jogo.startsAt) > agora); }

  // ---------- App ----------
  /** iPhone e iPad vão à App Store; o resto (Android e computador) à Google Play, como na landing. */
  function lojaDoApp(userAgent, config) {
    config = config || {};
    var apple = /iPhone|iPad|iPod/i.test(String(userAgent || "")) && config.iosAppStoreUrl;
    return apple || config.androidPlayStoreUrl || config.iosAppStoreUrl || "/";
  }

  return {
    CHAVE: CHAVE,
    ERROS: ERROS,
    lerGrupo: lerGrupo,
    guardarGrupo: guardarGrupo,
    grupoDaPagina: grupoDaPagina,
    linkDoGrupo: linkDoGrupo,
    resultadoDoVinculo: resultadoDoVinculo,
    estadoDoVinculo: estadoDoVinculo,
    telaInicial: telaInicial,
    quandoNaLista: quandoNaLista,
    quandoNoPronto: quandoNoPronto,
    diaCurto: diaCurto,
    exemploDaLista: exemploDaLista,
    partesDoTexto: partesDoTexto,
    urlDoWhatsApp: urlDoWhatsApp,
    usaCompartilharDoCelular: usaCompartilharDoCelular,
    compartilhar: compartilhar,
    digitosDoTelefone: digitosDoTelefone,
    formatarTelefone: formatarTelefone,
    telefoneValido: telefoneValido,
    telefoneDaConta: telefoneDaConta,
    iniciais: iniciais,
    placar: placar,
    jogoAtual: jogoAtual,
    jogoAberto: jogoAberto,
    lojaDoApp: lojaDoApp,
    donoDoGrupo: donoDoGrupo,
    erroDaEntrada: erroDaEntrada,
    grupoSalvo: grupoSalvo,
  };
});
