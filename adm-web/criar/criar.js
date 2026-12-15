// Onboarding do organizador na web (saqz.app/criar/): passo 1 (dia, horário e local), prévia com o Editar e conta.
// As telas são âncoras (#jogo, #previa, #conta): o voltar do navegador funciona e a volta do Google cai na mesma tela.
// O rascunho fica no localStorage (rascunho.js) até a conta existir; a gravação é do conta.js.
(function () {
  "use strict";

  var R = window.SaqzRascunho;
  var L = window.SaqzLugares;
  var C = window.SaqzConta;
  var M = window.SaqzMedicao;
  var TELAS = ["jogo", "previa", "conta"];
  var TITULOS = {
    jogo: "Monte seu grupo · Saqz",
    previa: "Seu jogo está pronto · Saqz",
    conta: "Falta só a sua conta · Saqz",
  };
  // A tela Lista no grupo (lista/) mostra o grupo e o jogo na hora com o que a gravação devolveu.
  var SALVO = "saqz-criar-salvo";
  // O grupo criado neste navegador (lista/logica.js guarda): quem volta sem rascunho vai à Lista no grupo / Pronto.
  var GRUPO_CRIADO = "saqz-criar-grupo";
  var UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

  function $(id) { return document.getElementById(id); }
  function todos(seletor, raiz) { return Array.prototype.slice.call((raiz || document).querySelectorAll(seletor)); }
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
  function medir(nome, params) { try { if (window.saqzTrack) window.saqzTrack(nome, params || {}); } catch (ignorado) {} }

  var local = armazenamento("localStorage");
  var sessao = armazenamento("sessionStorage");
  var rascunho = R.carregar(local) || R.novo();
  // Um evento por tela (passo 1, prévia, conta), uma vez por rascunho (medicao.js). A medição nunca atrapalha a tela.
  var medidor = M ? M.criarMedidor({ track: medir, armazenamento: local }) : null;
  function medirTela(destino) { try { if (medidor) medidor.passo(M.telaDoCriar(destino), rascunho.draftId); } catch (ignorado) {} }
  var tela = null;
  var errosPendentesDoJogo = null;
  var buscaDeLocais = null;
  var sugestoesLocais = [];
  var sugestaoAtiva = -1;
  // Conta: parado | entrando | salvando | erro.
  var estadoConta = "parado";
  var erroConta = null;
  var usuario = null;
  var fluxo = null;
  var emailAberto = false;
  var interno = C.navegadorInterno(navigator.userAgent);

  function guardar() { R.guardar(local, rascunho); }

  // ---------- Campos e erros ----------
  function radioMarcado(nome) { return document.querySelector('input[name="' + nome + '"]:checked'); }
  function primeiroRadio(nome) { return radioMarcado(nome) || document.querySelector('input[name="' + nome + '"]'); }
  var CAMPOS_JOGO = {
    name: { erro: "erro-name", caixa: "entrada-name", foco: function () { return $("nome-grupo"); } },
    modality: { erro: "erro-modality", caixa: "seg-modalidade", segmentado: true, foco: function () { return primeiroRadio("modalidade"); } },
    weekday: { erro: "erro-weekday", caixa: "seg-dia", segmentado: true, foco: function () { return primeiroRadio("dia"); } },
    startTime: { erro: "erro-startTime", caixa: "entrada-startTime", foco: function () { return $("horario"); } },
    venue: { erro: "erro-venue", caixa: "entrada-venue", foco: function () { return $("local"); } },
    capacity: { erro: "erro-capacity", foco: function () { return $("vagas"); } },
    gameFeeCents: { erro: "erro-gameFeeCents", caixa: "entrada-gameFeeCents", foco: function () { return $("valor-diaria"); } },
  };
  function mostrarErro(campo, mensagem) {
    var erro = $(campo.erro);
    if (!erro) return;
    erro.textContent = mensagem || "";
    erro.hidden = !mensagem;
    if (campo.caixa && $(campo.caixa)) $(campo.caixa).classList.toggle(campo.segmentado ? "invalido" : "invalida", Boolean(mensagem));
    var foco = campo.foco();
    if (foco && !campo.segmentado) {
      if (mensagem) foco.setAttribute("aria-invalid", "true"); else foco.removeAttribute("aria-invalid");
    }
  }
  /** Mostra os erros na ordem dos campos e devolve o primeiro campo com erro. */
  function mostrarErros(campos, erros) {
    var primeiro = null;
    Object.keys(campos).forEach(function (chave) {
      mostrarErro(campos[chave], erros[chave]);
      if (erros[chave] && !primeiro) primeiro = chave;
    });
    return primeiro;
  }
  function focar(elemento) {
    if (!elemento) return;
    try { elemento.focus({ preventScroll: false }); } catch (ignorado) { elemento.focus(); }
    if (elemento.scrollIntoView) elemento.scrollIntoView({ block: "center" });
  }

  // ---------- Resumo (cartão do jogo na prévia e na conta) ----------
  function pintarResumo() {
    var resumo = R.resumo(rascunho);
    todos("[data-resumo]").forEach(function (el) { el.textContent = resumo[el.getAttribute("data-resumo")] || ""; });
  }

  // ---------- Passo 1 ----------
  function centavosNoCampo(valor) { return valor ? R.reais(valor).replace("R$ ", "") : ""; }
  function vagasValidas(valor) { return Math.min(R.LIMITES.vagasMax, Math.max(R.LIMITES.vagasMin, valor)); }
  function pintarVagas() {
    if ($("vagas")) $("vagas").value = String(rascunho.capacity);
    if ($("vagas-menos")) $("vagas-menos").disabled = rascunho.capacity <= R.LIMITES.vagasMin;
    if ($("vagas-mais")) $("vagas-mais").disabled = rascunho.capacity >= R.LIMITES.vagasMax;
  }
  function errosDoFormulario() {
    return Object.assign({}, R.errosDoJogo(rascunho), R.errosDoAjuste(rascunho));
  }
  // Computador: a lista do WhatsApp ao lado do formulário acompanha o que a pessoa escolhe.
  function pintarAoVivo() {
    var exemplo = R.exemplo(rascunho, new Date());
    var local = (rascunho.venue || "").trim();
    var valores = {
      nome: R.nomeDoGrupo(rascunho),
      quando: exemplo ? exemplo.dataCurta + " às " + exemplo.hora : "escolha o dia e o horário",
      local: local || "onde é o jogo?",
      vagas: String(rascunho.capacity),
    };
    todos("[data-vivo]").forEach(function (el) { el.textContent = valores[el.getAttribute("data-vivo")]; });
  }
  function pintarEnderecoLocal() {
    var el = $("local-endereco");
    if (!el) return;
    var endereco = (rascunho.venueAddress || "").trim();
    el.textContent = endereco;
    el.hidden = !endereco;
  }
  function pintarSugestoesLocais(lista) {
    sugestoesLocais = Array.isArray(lista) ? lista : [];
    sugestaoAtiva = -1;
    var caixa = $("local-sugestoes");
    var campo = $("local");
    if (!caixa || !campo) return;
    caixa.textContent = "";
    campo.removeAttribute("aria-activedescendant");
    if (!sugestoesLocais.length) {
      caixa.hidden = true;
      campo.setAttribute("aria-expanded", "false");
      return;
    }
    sugestoesLocais.forEach(function (item, indice) {
      var botao = document.createElement("button");
      botao.type = "button";
      botao.className = "sugestao";
      botao.id = "local-sugestao-" + indice;
      botao.setAttribute("role", "option");
      botao.setAttribute("aria-selected", "false");
      var pino = document.createElementNS("http://www.w3.org/2000/svg", "svg");
      pino.setAttribute("width", "18");
      pino.setAttribute("height", "18");
      pino.setAttribute("viewBox", "0 0 24 24");
      pino.setAttribute("fill", "none");
      pino.setAttribute("stroke", "currentColor");
      pino.setAttribute("stroke-width", "2");
      pino.setAttribute("stroke-linecap", "round");
      pino.setAttribute("stroke-linejoin", "round");
      pino.setAttribute("aria-hidden", "true");
      var caminho = document.createElementNS("http://www.w3.org/2000/svg", "path");
      caminho.setAttribute("d", "M20 10c0 4.993-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 14.993 4 10a8 8 0 0 1 16 0");
      var circulo = document.createElementNS("http://www.w3.org/2000/svg", "circle");
      circulo.setAttribute("cx", "12");
      circulo.setAttribute("cy", "10");
      circulo.setAttribute("r", "3");
      pino.appendChild(caminho);
      pino.appendChild(circulo);
      botao.appendChild(pino);

      var texto = document.createElement("span");
      texto.className = "sugestao-texto";
      var nome = document.createElement("span");
      nome.className = "sugestao-nome";
      nome.textContent = item.name;
      texto.appendChild(nome);
      if (item.address) {
        var endereco = document.createElement("span");
        endereco.className = "sugestao-endereco";
        endereco.textContent = item.address;
        texto.appendChild(endereco);
      }
      botao.appendChild(texto);
      // mousedown evita perder o foco do campo antes de o clique escolher a quadra.
      botao.addEventListener("mousedown", function (evento) { evento.preventDefault(); });
      botao.addEventListener("click", function () { escolherLocal(item); });
      caixa.appendChild(botao);
    });
    // Termos do Google Places: a lista de sugestões leva a atribuição à Google.
    var google = document.createElement("span");
    google.className = "sugestoes-google";
    google.textContent = "Powered by Google";
    caixa.appendChild(google);
    caixa.hidden = false;
    campo.setAttribute("aria-expanded", "true");
  }
  function destacarSugestao(indice) {
    var caixa = $("local-sugestoes");
    var campo = $("local");
    if (!caixa || !campo || !sugestoesLocais.length) return;
    var botoes = todos(".sugestao", caixa);
    sugestaoAtiva = indice;
    botoes.forEach(function (botao, i) {
      var ativo = i === sugestaoAtiva;
      botao.classList.toggle("ativa", ativo);
      botao.setAttribute("aria-selected", String(ativo));
    });
    if (sugestaoAtiva >= 0 && botoes[sugestaoAtiva]) campo.setAttribute("aria-activedescendant", botoes[sugestaoAtiva].id);
    else campo.removeAttribute("aria-activedescendant");
  }
  function escolherLocal(sugestao) {
    if (!sugestao) return;
    rascunho.venue = (sugestao.name || "").slice(0, R.LIMITES.localMax);
    rascunho.venueAddress = (sugestao.address || "").slice(0, R.LIMITES.enderecoMax);
    $("local").value = rascunho.venue;
    guardar();
    pintarAoVivo();
    pintarEnderecoLocal();
    if (rascunho.venue.trim().length >= R.LIMITES.localMin) mostrarErro(CAMPOS_JOGO.venue, null);
    if (!buscaDeLocais) return;
    var pedidoAtual = rascunho.venue;
    buscaDeLocais.escolher(sugestao).then(function (detalhe) {
      if (!detalhe || rascunho.venue !== pedidoAtual) return;
      rascunho.venue = (detalhe.name || rascunho.venue).slice(0, R.LIMITES.localMax);
      rascunho.venueAddress = (detalhe.address || rascunho.venueAddress).slice(0, R.LIMITES.enderecoMax);
      if ($("local").value !== rascunho.venue) $("local").value = rascunho.venue;
      guardar();
      pintarAoVivo();
      pintarEnderecoLocal();
      if (rascunho.venue.trim().length >= R.LIMITES.localMin) mostrarErro(CAMPOS_JOGO.venue, null);
    });
  }
  function abrirSeletorDeHorario() {
    var campo = $("horario");
    if (!campo) return;
    if (typeof campo.showPicker === "function") {
      try { campo.showPicker(); } catch (ignorado) {}
    }
  }
  function pintarJogo() {
    pintarAoVivo();
    if ($("nome-grupo") && $("nome-grupo").value !== R.nomeDoGrupo(rascunho)) $("nome-grupo").value = R.nomeDoGrupo(rascunho);
    todos('input[name="modalidade"]').forEach(function (radio) { radio.checked = radio.value === rascunho.modality; });
    todos('input[name="dia"]').forEach(function (radio) { radio.checked = radio.value === rascunho.weekday; });
    if ($("horario").value !== rascunho.startTime) $("horario").value = rascunho.startTime || "";
    if ($("local").value !== rascunho.venue) $("local").value = rascunho.venue;
    pintarEnderecoLocal();
    pintarVagas();
    todos('input[name="diaria"]').forEach(function (radio) { radio.checked = radio.value === rascunho.feeMode; });
    if ($("entrada-gameFeeCents")) $("entrada-gameFeeCents").hidden = rascunho.feeMode !== "CHARGE";
    if ($("valor-diaria") && document.activeElement !== $("valor-diaria")) $("valor-diaria").value = centavosNoCampo(rascunho.gameFeeCents);
    if (errosPendentesDoJogo) {
      var primeiro = mostrarErros(CAMPOS_JOGO, errosPendentesDoJogo);
      errosPendentesDoJogo = null;
      if (primeiro) focar(CAMPOS_JOGO[primeiro].foco());
    }
  }
  function ligarJogo() {
    if ($("nome-grupo")) {
      $("nome-grupo").addEventListener("input", function () {
        rascunho = R.comNome(rascunho, $("nome-grupo").value);
        guardar();
        mostrarErro(CAMPOS_JOGO.name, null);
        pintarResumo();
        pintarAoVivo();
      });
      $("nome-grupo").addEventListener("blur", function () {
        if (!$("nome-grupo").value.trim()) $("nome-grupo").value = R.nomeDoGrupo(rascunho);
      });
    }
    todos('input[name="modalidade"]').forEach(function (radio) {
      radio.addEventListener("change", function () {
        rascunho.modality = radio.value;
        if (!rascunho.nameEdited && $("nome-grupo")) $("nome-grupo").value = R.nomePadrao(rascunho);
        guardar();
        mostrarErro(CAMPOS_JOGO.modality, null);
        pintarResumo();
        pintarAoVivo();
      });
    });
    todos('input[name="dia"]').forEach(function (radio) {
      radio.addEventListener("change", function () {
        rascunho.weekday = radio.value;
        if (!rascunho.nameEdited && $("nome-grupo")) $("nome-grupo").value = R.nomePadrao(rascunho);
        guardar();
        mostrarErro(CAMPOS_JOGO.weekday, null);
        pintarResumo();
        pintarAoVivo();
      });
    });
    function lerHorario() {
      var valor = String($("horario").value || "").slice(0, 5);
      rascunho.startTime = /^\d\d:\d\d$/.test(valor) ? valor : "";
      guardar();
      pintarAoVivo();
      if (rascunho.startTime) mostrarErro(CAMPOS_JOGO.startTime, null);
    }
    $("horario").addEventListener("input", lerHorario);
    $("horario").addEventListener("change", lerHorario);
    if ($("entrada-startTime")) {
      $("entrada-startTime").addEventListener("click", function (evento) {
        if (evento.target !== $("horario")) $("horario").focus();
        abrirSeletorDeHorario();
      });
    }
    if (L) {
      var config = window.SAQZ_FIREBASE_CONFIG || {};
      buscaDeLocais = L.criarBusca({
        apiBaseUrl: config.apiBaseUrl,
        fetch: function (url, opcoes) { return window.fetch(url, opcoes); },
        novoToken: function () { return R.uuid(); },
        aoMudar: function (estado) { pintarSugestoesLocais(estado.sugestoes); },
      });
      buscaDeLocais.conferir();
    }
    $("local").addEventListener("input", function () {
      rascunho.venue = $("local").value.slice(0, R.LIMITES.localMax);
      rascunho.venueAddress = "";
      guardar();
      pintarAoVivo();
      pintarEnderecoLocal();
      if (rascunho.venue.trim().length >= R.LIMITES.localMin) mostrarErro(CAMPOS_JOGO.venue, null);
      if (buscaDeLocais) buscaDeLocais.buscar(rascunho.venue);
    });
    $("local").addEventListener("keydown", function (evento) {
      if (!sugestoesLocais.length) return;
      if (evento.key === "ArrowDown") {
        evento.preventDefault();
        destacarSugestao((sugestaoAtiva + 1) % sugestoesLocais.length);
      } else if (evento.key === "ArrowUp") {
        evento.preventDefault();
        destacarSugestao(sugestaoAtiva <= 0 ? sugestoesLocais.length - 1 : sugestaoAtiva - 1);
      } else if (evento.key === "Enter" && sugestaoAtiva >= 0) {
        evento.preventDefault();
        escolherLocal(sugestoesLocais[sugestaoAtiva]);
      } else if (evento.key === "Escape") {
        evento.preventDefault();
        if (buscaDeLocais) buscaDeLocais.fechar();
      }
    });
    $("local").addEventListener("blur", function (evento) {
      var campo = $("campo-venue");
      if (campo && evento && evento.relatedTarget && typeof campo.contains === "function" && campo.contains(evento.relatedTarget)) return;
      if (buscaDeLocais) buscaDeLocais.fechar();
    });
    if ($("campo-venue")) {
      document.addEventListener("click", function (evento) {
        var campo = $("campo-venue");
        if (buscaDeLocais && campo && evento.target && typeof campo.contains === "function" && !campo.contains(evento.target)) {
          buscaDeLocais.fechar();
        }
      });
    }
    if ($("vagas-menos")) {
      $("vagas-menos").addEventListener("click", function () {
        rascunho.capacity = vagasValidas(rascunho.capacity - 1);
        guardar();
        pintarVagas();
        pintarResumo();
        pintarAoVivo();
        mostrarErro(CAMPOS_JOGO.capacity, null);
      });
    }
    if ($("vagas-mais")) {
      $("vagas-mais").addEventListener("click", function () {
        rascunho.capacity = vagasValidas(rascunho.capacity + 1);
        guardar();
        pintarVagas();
        pintarResumo();
        pintarAoVivo();
        mostrarErro(CAMPOS_JOGO.capacity, null);
      });
    }
    if ($("vagas")) {
      $("vagas").addEventListener("input", function () {
        var numero = parseInt($("vagas").value.replace(/\D/g, ""), 10);
        if (!isNaN(numero)) {
          rascunho.capacity = numero;
          guardar();
          pintarResumo();
          pintarAoVivo();
        }
        mostrarErro(CAMPOS_JOGO.capacity, null);
      });
      $("vagas").addEventListener("blur", function () {
        rascunho.capacity = vagasValidas(rascunho.capacity || R.LIMITES.vagasMin);
        guardar();
        pintarVagas();
        pintarResumo();
        pintarAoVivo();
      });
    }
    todos('input[name="diaria"]').forEach(function (radio) {
      radio.addEventListener("change", function () {
        rascunho.feeMode = radio.value;
        guardar();
        if ($("entrada-gameFeeCents")) $("entrada-gameFeeCents").hidden = rascunho.feeMode !== "CHARGE";
        mostrarErro(CAMPOS_JOGO.gameFeeCents, null);
        pintarResumo();
        if (rascunho.feeMode === "CHARGE" && $("valor-diaria") && !$("valor-diaria").value) $("valor-diaria").focus();
      });
    });
    if ($("valor-diaria")) {
      $("valor-diaria").addEventListener("input", function () {
        rascunho.gameFeeCents = R.centavos($("valor-diaria").value);
        guardar();
        mostrarErro(CAMPOS_JOGO.gameFeeCents, null);
        pintarResumo();
      });
      $("valor-diaria").addEventListener("blur", function () {
        if (rascunho.gameFeeCents) $("valor-diaria").value = centavosNoCampo(rascunho.gameFeeCents);
      });
    }
    todos("[data-editar]").forEach(function (botao) {
      botao.addEventListener("click", function () {
        if (!ocupado()) irPara("jogo");
      });
    });
    $("form-jogo").addEventListener("submit", function (evento) {
      evento.preventDefault();
      if (buscaDeLocais) buscaDeLocais.fechar();
      var primeiro = mostrarErros(CAMPOS_JOGO, errosDoFormulario());
      if (primeiro) { focar(CAMPOS_JOGO[primeiro].foco()); return; }
      irPara("previa");
    });
  }

  // ---------- Prévia: o celular de exemplo com o jogo da pessoa ----------
  function pintarDemo() {
    var exemplo = R.exemplo(rascunho, new Date());
    if (!exemplo) return;
    todos("[data-demo]").forEach(function (el) {
      var valor = exemplo[el.getAttribute("data-demo")];
      if (valor != null && valor !== "") el.textContent = String(valor);
    });
    // O passo 3 enche a lista até as vagas (no máximo as 12 pessoas do exemplo); acima disso a lista não fecha.
    var cheio = Math.min(exemplo.vagas, 12);
    todos("[data-demo-linha]").forEach(function (el) { el.hidden = Number(el.getAttribute("data-demo-linha")) > cheio; });
    var contador = $("demo-c3");
    if (contador) {
      var numeros = [];
      for (var n = 2; n <= cheio; n++) numeros.push('<span style="display: block; height: 24px;">' + n + "</span>");
      contador.innerHTML = numeros.join("");
      var passos = cheio - 2;
      contador.style.transform = "translateY(-" + passos * 24 + "px)";
      var quadros = ["0% { transform: translateY(0); }"];
      for (var k = 1; k <= passos; k++) {
        quadros.push((77.86 + (k - 1) * 1.4286).toFixed(2) + "% { transform: translateY(-" + k * 24 + "px); }");
      }
      quadros.push("100% { transform: translateY(-" + passos * 24 + "px); }");
      $("demo-estilo").textContent = "@keyframes pv-c3 { " + quadros.join(" ") + " }";
    }
    var fechada = $("demo-fechada");
    if (fechada) fechada.hidden = exemplo.vagas > 12;
  }

  // ---------- Conta ----------
  var ERROS = {
    FALHA: ["Não deu para salvar agora.", "Nada foi criado pela metade e o seu jogo continua aqui. É só tentar de novo."],
    GOOGLE: ["Não deu para entrar com o Google.", "Tente de novo ou continue com e-mail. O seu jogo continua aqui."],
    APPLE: ["Não deu para entrar com a Apple.", "Tente de novo ou continue com e-mail. O seu jogo continua aqui."],
    OUTRA_FORMA: ["Este e-mail já tem conta no Saqz por outro caminho.", "Entre como entrou da primeira vez: com o Google, com a Apple ou com o e-mail e a senha. O seu jogo continua aqui."],
    SESSAO: ["Sua sessão acabou.", "Entre de novo para salvar o jogo. Ele continua aqui."],
    SUSPENSA: ["Esta conta está suspensa.", "Fale com o suporte em contato@egysis.com ou entre com outra conta."],
    NOME_DA_CONTA: ["Falta um nome válido na conta.", "Continue com e-mail e informe um nome de 2 a 80 letras."],
    CUPOM_INVALIDO: ["O cupom não foi aceito.", "Confira o código ou apague para seguir sem ele. Seu jogo ainda não foi salvo e continua aqui."],
    CUPOM_NAO_VALE: ["Esta conta já usou o teste grátis.", "Por isso o cupom não vale aqui. Dá para salvar o jogo sem ele."],
    LIMITE: ["Esta conta não pode criar outro grupo no plano de agora.", "Escolha um plano e volte aqui para salvar: o seu jogo continua guardado."],
    PLANO_ACABA: ["O seu plano acaba antes desse jogo.", "Escolha um plano e volte aqui para salvar: o seu jogo continua guardado."],
    SEM_ACESSO: ["Não deu para carregar o acesso agora.", "Confira a internet e recarregue a página: o seu jogo continua aqui."],
  };
  var ERROS_DO_LOGIN = {
    EMAIL_JA_EXISTE: "Este e-mail já tem conta. Digite a senha para entrar.",
    EMAIL_SENHA: "E-mail ou senha não conferem.",
    MUITAS_TENTATIVAS: "Muitas tentativas seguidas. Espere um pouco e tente de novo.",
    REDE: "Sem conexão agora. Confira a internet e tente de novo.",
  };
  // Erros que um novo toque em "Tentar de novo" pode resolver (os outros pedem outra ação).
  var REPETIVEIS = ["FALHA", "CUPOM_INVALIDO", "SESSAO", "GOOGLE", "APPLE"];

  function entrouComGoogle(user) {
    return Boolean(user && user.providerData && user.providerData.some(function (p) { return p && p.providerId === "google.com"; }));
  }
  function ocupado() { return estadoConta === "entrando" || estadoConta === "salvando"; }

  function pintarErroDaConta() {
    var codigo = estadoConta === "erro" && erroConta ? erroConta.codigo : null;
    var texto = codigo && ERROS[codigo];
    $("conta-erro").hidden = !texto;
    $("conta-erro-planos").hidden = codigo !== "LIMITE" && codigo !== "PLANO_ACABA";
    $("conta-erro-sem-cupom").hidden = codigo !== "CUPOM_NAO_VALE";
    var paragrafo = $("conta-erro-texto");
    paragrafo.textContent = "";
    if (texto) {
      var forte = document.createElement("strong");
      forte.textContent = texto[0];
      paragrafo.appendChild(forte);
      paragrafo.appendChild(document.createTextNode(" " + texto[1]));
    }
  }

  function pintarConta() {
    var nomeGrupo = (R.nomeDoGrupo(rascunho) || "").trim();
    if ($("conta-titulo")) {
      $("conta-titulo").textContent = nomeGrupo ? "Falta só salvar o grupo " + nomeGrupo : "Falta só a sua conta";
    }
    var carregando = ocupado();
    $("conta-salvando").hidden = !carregando;
    $("conta-salvando-texto").textContent = estadoConta === "entrando" ? "Entrando…" : "Salvando o seu jogo…";
    var conectado = Boolean(usuario) && !carregando;
    $("conta-conectada").hidden = !conectado;
    $("acoes-entrar").hidden = carregando || conectado || !fluxo;
    $("form-email").hidden = !emailAberto;
    $("abrir-email").setAttribute("aria-expanded", String(emailAberto));
    if (conectado) {
      var codigo = estadoConta === "erro" && erroConta ? erroConta.codigo : null;
      var repetir = codigo && REPETIVEIS.indexOf(codigo) >= 0;
      $("salvar-conectado").hidden = Boolean(codigo) && !repetir;
      $("salvar-conectado").textContent = repetir
        ? (entrouComGoogle(usuario) ? "Tentar de novo com o Google" : "Tentar de novo")
        : "Salvar o jogo nesta conta";
      // Com o e-mail oculto da Apple, o endereço do relay não diz nada: aparece o nome.
      $("conectado-como").textContent = "Conectado como " + C.contaVisivel(usuario) + ".";
    }
    todos("[data-editar]").forEach(function (botao) { botao.disabled = carregando; });
    $("cupom-codigo").disabled = carregando;
    pintarErroDaConta();
  }

  function mostrarErroDoLogin(codigo) {
    emailAberto = true;
    ["erro-email", "erro-email-email", "erro-email-senha", "erro-email-nome"].forEach(function (id) { $(id).hidden = true; });
    if (codigo === "EMAIL_JA_EXISTE") {
      todos('input[name="modo-email"]').forEach(function (radio) { radio.checked = radio.value === "entrar"; });
      pintarModoEmail();
    }
    if (codigo === "EMAIL_INVALIDO") return mostrarErroDoCampo("email-email", "Confira o e-mail.");
    if (codigo === "SENHA_FRACA") { $("senha-apoio").hidden = true; return mostrarErroDoCampo("email-senha", "Use pelo menos 8 caracteres."); }
    $("erro-email").textContent = ERROS_DO_LOGIN[codigo] || ERROS_DO_LOGIN.EMAIL_SENHA;
    $("erro-email").hidden = false;
    if (codigo === "EMAIL_JA_EXISTE") $("email-senha").focus();
  }
  function mostrarErroDoCampo(id, mensagem) {
    $("erro-" + id).textContent = mensagem;
    $("erro-" + id).hidden = !mensagem;
    $("entrada-" + id).classList.toggle("invalida", Boolean(mensagem));
    if (mensagem) $(id).setAttribute("aria-invalid", "true"); else $(id).removeAttribute("aria-invalid");
    if (mensagem) focar($(id));
  }

  function aoAviso(evento) {
    if (evento.tipo === "entrando") { estadoConta = "entrando"; erroConta = null; }
    else if (evento.tipo === "salvando") { estadoConta = "salvando"; erroConta = null; }
    else if (evento.tipo === "livre") { estadoConta = "parado"; }
    else if (evento.tipo === "salvo") { concluir(evento); return; }
    else if (evento.tipo === "erro") {
      if (evento.login) {
        estadoConta = "parado";
        erroConta = null;
        pintarConta();
        mostrarErroDoLogin(evento.codigo);
        pintarConta();
        return;
      }
      if (evento.codigo === "CAMPOS") {
        // O backend recusou um campo: leva a pessoa até ele, com o rascunho e o mesmo draftId.
        estadoConta = "parado";
        erroConta = null;
        pintarConta();
        var recusa = R.errosDoBackend(evento.campos);
        if (recusa.primeiro) {
          errosPendentesDoJogo = recusa.erros;
          irPara("jogo");
        } else {
          estadoConta = "erro";
          erroConta = { codigo: "FALHA" };
          pintarConta();
        }
        return;
      }
      estadoConta = "erro";
      erroConta = evento;
      if (evento.codigo === "CUPOM_INVALIDO") {
        abrirCupom(true);
        mostrarErroDoCampo("cupom-codigo", "Cupom inválido, expirado ou sem usos.");
      }
      if (evento.codigo === "NOME_DA_CONTA") { emailAberto = true; }
    }
    pintarConta();
    if (estadoConta === "erro") { try { $("conta-erro").scrollIntoView({ block: "start" }); } catch (ignorado) {} }
  }

  function concluir(evento) {
    var grupo = evento.resultado.group;
    var jogo = evento.resultado.game;
    var perfil = grupo.profile || {};
    try {
      if (sessao) {
        sessao.setItem(SALVO, JSON.stringify({
          groupId: grupo.id,
          gameId: jogo.id,
          contaNova: Boolean(evento.contaNova),
          nome: grupo.name,
          modalidade: perfil.modality || null,
          data: jogo.localDate,
          hora: String(jogo.localTime || "").slice(0, 5),
          local: jogo.venue && jogo.venue.name,
          vagas: jogo.capacity,
          diaria: jogo.noGameFee ? null : jogo.gameFeeCents,
        }));
      }
    } catch (ignorado) {}
    // Gravado: o próximo /criar/ começa um grupo novo (outro draftId).
    R.apagar(local);
    window.location.replace("lista/?grupo=" + encodeURIComponent(grupo.id) + "&jogo=" + encodeURIComponent(jogo.id));
  }

  function modoEmail() { var marcado = radioMarcado("modo-email"); return marcado ? marcado.value : "criar"; }
  function pintarModoEmail() {
    var criar = modoEmail() === "criar";
    $("email-titulo").textContent = criar ? "Crie sua conta" : "Entre na sua conta";
    $("campo-email-nome").hidden = !criar;
    $("email-senha").setAttribute("autocomplete", criar ? "new-password" : "current-password");
    $("senha-apoio").hidden = !criar;
    $("email-enviar").textContent = criar ? "Criar conta e salvar o jogo" : "Entrar e salvar o jogo";
  }
  function enviarEmail(evento) {
    evento.preventDefault();
    if (!fluxo || ocupado()) return;
    var criar = modoEmail() === "criar";
    var nome = $("email-nome").value.replace(/\s+/g, " ").trim();
    var email = $("email-email").value.trim();
    var senha = $("email-senha").value;
    $("erro-email").hidden = true;
    var erros = {
      "email-nome": criar && (nome.length < 2 || nome.length > 80) ? "Diga seu nome (de 2 a 80 letras)." : null,
      "email-email": /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) ? null : "Confira o e-mail.",
      "email-senha": criar ? (senha.length < 8 ? "Use pelo menos 8 caracteres." : null) : (senha ? null : "Digite a senha."),
    };
    var primeiro = null;
    ["email-nome", "email-email", "email-senha"].forEach(function (id) {
      $("erro-" + id).textContent = erros[id] || "";
      $("erro-" + id).hidden = !erros[id];
      $("entrada-" + id).classList.toggle("invalida", Boolean(erros[id]));
      if (erros[id]) $(id).setAttribute("aria-invalid", "true"); else $(id).removeAttribute("aria-invalid");
      if (erros[id] && !primeiro) primeiro = id;
    });
    $("senha-apoio").hidden = !criar || Boolean(erros["email-senha"]);
    if (primeiro) { focar($(primeiro)); return; }
    fluxo.comEmail(criar ? "criar" : "entrar", nome, email, senha);
  }

  function abrirCupom(abrir) {
    $("cupom").hidden = !abrir;
    $("abrir-cupom").setAttribute("aria-expanded", String(abrir));
  }

  // Sem o Firebase (rede ou bloqueador): o passo 1 e a prévia funcionam; a conta pede para recarregar.
  function semAcesso() {
    estadoConta = "erro";
    erroConta = { codigo: "SEM_ACESSO" };
  }

  function iniciarConta() {
    if (interno) {
      // No Instagram e no Facebook o Google recusa o login: o e-mail vira o principal, com o formulário aberto.
      $("acoes-entrar").classList.add("interno");
      $("abrir-email").className = "btn primeiro";
      $("entrar-google").className = "btn btn-contorno segundo";
      $("google-nota").className = "nota segundo-nota";
      $("google-nota").textContent = "Neste navegador o Google não deixa entrar. Use o e-mail.";
      emailAberto = true;
    } else if (C.aparelhoApple(navigator)) {
      // No iPhone e no iPad a Apple vem primeiro: o ID Apple já está no aparelho (Face ID) e é como quem usa o app no
      // iPhone costuma ter criado a conta. O Google segue logo abaixo, em contorno.
      $("acoes-entrar").classList.add("apple-primeiro");
      $("entrar-google").className = "btn btn-contorno primeiro";
    }
    if (rascunho.coupon) { $("cupom-codigo").value = rascunho.coupon; abrirCupom(true); }
    $("abrir-cupom").addEventListener("click", function () {
      var abrir = $("cupom").hidden;
      abrirCupom(abrir);
      if (abrir) $("cupom-codigo").focus();
    });
    $("cupom-codigo").addEventListener("input", function () {
      rascunho.coupon = R.cupom($("cupom-codigo").value);
      guardar();
      mostrarErroDoCampo("cupom-codigo", null);
    });
    $("abrir-email").addEventListener("click", function () {
      emailAberto = !emailAberto || interno;
      pintarConta();
      if (emailAberto) focar(modoEmail() === "criar" ? $("email-nome") : $("email-email"));
    });
    if ($("ver-email-senha")) {
      $("ver-email-senha").addEventListener("click", function () {
        var campo = $("email-senha");
        var botao = $("ver-email-senha");
        var mostrarAgora = botao.getAttribute("aria-pressed") !== "true";
        campo.type = mostrarAgora ? "text" : "password";
        campo.setAttribute("type", mostrarAgora ? "text" : "password");
        botao.setAttribute("aria-pressed", String(mostrarAgora));
        botao.setAttribute("aria-label", mostrarAgora ? "Ocultar senha" : "Mostrar senha");
        botao.textContent = mostrarAgora ? "Ocultar" : "Mostrar";
      });
    }
    todos('input[name="modo-email"]').forEach(function (radio) { radio.addEventListener("change", pintarModoEmail); });
    $("form-email").addEventListener("submit", enviarEmail);
    pintarModoEmail();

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
      semAcesso();
      return;
    }
    fluxo = C.criarFluxo({
      auth: auth,
      provedorApple: function () { return C.criarProvedorApple(window.firebase); },
      provedorGoogle: function () {
        var provedor = new window.firebase.auth.GoogleAuthProvider();
        provedor.setCustomParameters({ prompt: "select_account" });
        return provedor;
      },
      apiBaseUrl: config.apiBaseUrl,
      fetch: function (url, opcoes) { return window.fetch(url, opcoes); },
      pedido: function () { return R.pedido(rascunho, R.fusoDoNavegador()); },
      cupom: function () { return rascunho.coupon; },
      sessao: sessao,
      aviso: aoAviso,
      track: medir,
    });
    $("entrar-google").addEventListener("click", function () { if (!ocupado()) fluxo.comGoogle(); });
    $("entrar-apple").addEventListener("click", function () { if (!ocupado()) fluxo.comApple(); });
    $("salvar-conectado").addEventListener("click", function () { if (!ocupado()) fluxo.comContaAtual(); });
    $("conta-erro-sem-cupom").addEventListener("click", function () {
      rascunho.coupon = "";
      guardar();
      $("cupom-codigo").value = "";
      fluxo.comContaAtual();
    });
    $("outra-conta").addEventListener("click", function () {
      if (ocupado()) return;
      estadoConta = "parado";
      erroConta = null;
      fluxo.sair().then(pintarConta, pintarConta);
    });
    auth.onAuthStateChanged(function (user) {
      usuario = user;
      pintarConta();
    });
    fluxo.retomarLogin();
  }

  // ---------- Telas ----------
  function telaDaUrl() {
    var ancora = String(window.location.hash || "").replace(/^#/, "");
    return TELAS.indexOf(ancora) >= 0 ? ancora : null;
  }
  // Quem fechou antes de entrar volta pela prévia; rascunho incompleto (ou nenhum) começa no passo 1.
  function telaInicial() { return R.jogoCompleto(rascunho) ? "previa" : "jogo"; }
  function trocarAncora(destino) {
    try { history.replaceState(null, "", window.location.pathname + window.location.search + "#" + destino); } catch (ignorado) {}
  }
  function irPara(destino) {
    if (telaDaUrl() === destino) mostrar(destino, true); else window.location.hash = destino;
  }
  function mostrar(destino, focarTitulo) {
    if (destino !== "jogo" && !R.jogoCompleto(rascunho)) { destino = "jogo"; trocarAncora("jogo"); }
    var mudou = tela !== destino;
    tela = destino;
    TELAS.forEach(function (nome) { $("tela-" + nome).hidden = nome !== destino; });
    document.title = TITULOS[destino];
    pintarResumo();
    if (destino === "jogo") pintarJogo();
    if (destino === "previa") pintarDemo();
    if (destino === "conta") pintarConta();
    if (mudou) {
      medirTela(destino);
      window.scrollTo(0, 0);
      if (focarTitulo && destino !== "jogo") {
        var titulo = $(destino + "-titulo");
        try { titulo.focus({ preventScroll: true }); } catch (ignorado) { titulo.focus(); }
      }
    }
  }

  /**
   * Quem já criou o grupo neste navegador e volta outro dia (saqz.app/criar/, sem âncora e sem rascunho começado) cai na
   * Lista no grupo, que abre o Pronto quando a lista já está no grupo. "Criar outro grupo" entra com #jogo e fica aqui.
   */
  function grupoJaCriado(params) {
    if (window.location.hash || params.get("cupom") || rascunho.weekday || rascunho.venue) return false;
    try { if (sessao && sessao.getItem(C.MARCA_REDIRECT)) return false; } catch (ignorado) {}
    try {
      var guardado = JSON.parse((local && local.getItem(GRUPO_CRIADO)) || "null");
      return Boolean(guardado && UUID.test(String(guardado.groupId)) && UUID.test(String(guardado.gameId)));
    } catch (ignorado) {
      return false;
    }
  }

  function iniciar() {
    var params = new URLSearchParams(window.location.search);
    if (grupoJaCriado(params)) { window.location.replace("lista/"); return; }
    guardar();
    // Link de campanha (?cupom=CODIGO): o cupom vai junto no rascunho e vale ao salvar.
    var cupomDaUrl = R.cupom(params.get("cupom"));
    if (cupomDaUrl) {
      rascunho.coupon = cupomDaUrl;
      guardar();
      try { history.replaceState(null, "", window.location.pathname + window.location.hash); } catch (ignorado) {}
    }
    ligarJogo();
    $("colocar-lista").addEventListener("click", function () { irPara("conta"); });
    iniciarConta();
    window.addEventListener("hashchange", function () {
      mostrar(telaDaUrl() || telaInicial(), true);
    });
    var inicial = telaDaUrl();
    // Volta do Google pelo redirecionamento: a mesma tela da conta, com o rascunho.
    try { if (sessao && sessao.getItem(C.MARCA_REDIRECT)) inicial = "conta"; } catch (ignorado) {}
    if (!inicial) inicial = telaInicial();
    trocarAncora(inicial);
    mostrar(inicial, false);
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", iniciar); else iniciar();
})();
