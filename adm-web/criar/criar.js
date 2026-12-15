// Onboarding do organizador: quatro perguntas, prévia e conta. Cada pergunta tem sua própria âncora.
// A cobrança não é perguntada: o grupo nasce sem cobrança e o Pronto (lista/) sugere completá-la no app.
// O rascunho fica no localStorage (rascunho.js) até a conta existir; a gravação é do conta.js.
(function () {
  "use strict";

  var R = window.SaqzRascunho;
  var C = window.SaqzConta;
  var M = window.SaqzMedicao;
  var TELAS = ["jogo", "previa", "conta"];
  var PERGUNTAS = R.PERGUNTAS;
  var ROTAS = PERGUNTAS.concat(["previa", "conta"]);
  var pergunta = null;
  var TITULOS = {
    jogo: "Nome do grupo · Saqz",
    vagas: "Vagas por jogo · Saqz",
    modalidade: "Modalidade · Saqz",
    quando: "Dia, horário e local · Saqz",
    previa:"Seu jogo está pronto · Saqz",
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
  var edicao = null;
  var errosPendentesDoJogo = null;
  // Conta: parado | entrando | telefone | salvando | erro.
  var estadoConta = "parado";
  var erroConta = null;
  var usuario = null;
  var fluxo = null;
  var emailAberto = false;
  var ERRO_TELEFONE = "Digite o DDD e o celular no formato (11) 98765-4321.";
  var interno = C.navegadorInterno(navigator.userAgent);

  function guardar() { R.guardar(local, rascunho); }

  // ---------- Campos e erros ----------
  function radioMarcado(nome) { return document.querySelector('input[name="' + nome + '"]:checked'); }
  function primeiroRadio(nome) { return radioMarcado(nome) || document.querySelector('input[name="' + nome + '"]'); }
  var CAMPOS_JOGO = {
    weekday: { erro: "erro-weekday", caixa: "seg-dia", segmentado: true, foco: function () { return primeiroRadio("dia"); } },
    startTime: { erro: "erro-startTime", caixa: "horario", foco: function () { return $("horario"); } },
    venue: { erro: "erro-venue", caixa: "entrada-venue", foco: function () { return $("local"); } },
  };
  var CAMPOS_AJUSTE = {
    name: { erro: "erro-name", caixa: "entrada-name", foco: function () { return $("ajuste-nome"); } },
    capacity: { erro: "erro-capacity", foco: function () { return $("ajuste-vagas"); } },
    modality: { erro: "erro-modality", caixa: "seg-modalidade", segmentado: true, foco: function () { return primeiroRadio("modalidade"); } },
  };
  function mostrarErro(campo, mensagem) {
    var erro = $(campo.erro);
    erro.textContent = mensagem || "";
    erro.hidden = !mensagem;
    if (campo.caixa) $(campo.caixa).classList.toggle(campo.segmentado ? "invalido" : "invalida", Boolean(mensagem));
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

  // ---------- Resumo ----------
  function pintarResumo() {
    var resumo = R.resumo(rascunho);
    todos("[data-semanal]").forEach(function (el) { el.hidden = !rascunho.repeatWeekly; });
    todos("[data-resumo]").forEach(function (el) { el.textContent = resumo[el.getAttribute("data-resumo")] || ""; });
  }

  // ---------- Passo 1 ----------
  // O ingresso e os atalhos de horário refletem o mesmo rascunho.
  function pintarAoVivo() {
    var exemplo = R.exemplo(rascunho, new Date());
    var etapa = ROTAS.indexOf(rascunho.etapa);
    var descricao = etapa >= ROTAS.indexOf("modalidade") ? R.modalidade(rascunho.modality).nome : "Seu jogo";
    var valores = {
      descricao: descricao,
      nome: R.nomeDoGrupo(rascunho),
      quando: exemplo ? exemplo.dataCurta + " às " + exemplo.hora + (rascunho.repeatWeekly ? " · Semanal" : "") : (rascunho.weekday ? "Horário a definir" : "Dia a definir"),
      local: rascunho.venue.trim() || "Local a definir",
      vagas: R.errosDoAjuste(rascunho).capacity ? "–" : String(rascunho.capacity),
    };
    todos("[data-vivo]").forEach(function (el) { el.textContent = valores[el.getAttribute("data-vivo")]; });
    todos("[data-hora]").forEach(function (el) {
      el.setAttribute("aria-pressed", String(el.getAttribute("data-hora") === rascunho.startTime));
    });
  }
  function pintarJogo(destino) {
    pergunta = destino;
    var indice = PERGUNTAS.indexOf(pergunta);
    PERGUNTAS.forEach(function (nome) { $("passo-" + nome).hidden = nome !== pergunta; });
    $("form-jogo").setAttribute("data-passo", pergunta);
    $("tela-jogo").setAttribute("aria-labelledby", pergunta + "-titulo");
    $("anterior").hidden = indice === 0;
    if (indice) $("anterior").href = "#" + PERGUNTAS[indice - 1];
    $("avanco").value = indice + 1;
    $("numero-pergunta").textContent = (indice + 1) + " de " + PERGUNTAS.length;
    $("continuar").textContent = indice === PERGUNTAS.length - 1 ? "Ver como fica" : "Continuar";
    $("grupo-nome").value = rascunho.nameEdited ? rascunho.name : (rascunho.weekday ? R.nomePadrao(rascunho) : "");
    $("grupo-vagas").value = rascunho.capacity == null ? "" : String(rascunho.capacity);
    pintarControlesVagas();
    todos('input[name="esporte"]').forEach(function (radio) { radio.checked = radio.value === rascunho.modality; });
    ["nome", "vagas"].forEach(function (campo) { erroGrupo(campo, null); });
    pintarAoVivo();
    pintarAgenda();
    pintarLocal();
    mostrarErros(CAMPOS_JOGO, {});
  }
  function erroGrupo(campo, texto) {
    var erro = $("erro-grupo-" + campo);
    erro.hidden = !texto;
    erro.textContent = texto || "";
    $("grupo-" + campo).setAttribute("aria-invalid", String(Boolean(texto)));
    if (texto) focar($("grupo-" + campo));
  }
  function pintarControlesVagas() {
    $("diminuir-vagas").disabled = rascunho.capacity <= R.LIMITES.vagasMin;
    $("aumentar-vagas").disabled = rascunho.capacity >= R.LIMITES.vagasMax;
    todos(".atalhos-vagas button").forEach(function (botao) {
      botao.setAttribute("aria-pressed", String(Number(botao.value) === rascunho.capacity));
    });
  }
  function atualizarGrupo() {
    guardar();
    pintarAoVivo();
  }
  var buscaLocal = null;
  function pintarLocal() {
    if ($("local").value !== rascunho.venue) $("local").value = rascunho.venue;
    $("limpar-local").hidden = !rascunho.venue;
    $("local-endereco").textContent = rascunho.venueAddress;
    $("local-endereco").hidden = !rascunho.venueAddress;
  }
  function ligarLocal() {
    var campo = $("local");
    var caixa = $("campo-local");
    var painel = $("resultados-local");
    var lista = $("sugestoes-local");
    var config = window.SAQZ_FIREBASE_CONFIG || {};
    var indice = -1;
    var edicao = 0;
    var sugestoes = [];

    function definir(nome, endereco) {
      rascunho.venue = nome.slice(0, R.LIMITES.localMax);
      rascunho.venueAddress = endereco;
      if (rascunho.venue.trim().length >= R.LIMITES.localMin) mostrarErro(CAMPOS_JOGO.venue, null);
      pintarLocal();
      atualizarGrupo();
    }
    function escolher(item) {
      var versao = ++edicao;
      definir(item.name, item.address);
      campo.blur();
      buscaLocal.escolher(item).then(function (detalhes) {
        if (versao === edicao && tela === "jogo" && pergunta === "quando") definir(detalhes.name, detalhes.address);
      });
    }
    function pintarSugestoes(estado) {
      indice = -1;
      sugestoes = estado.sugestoes;
      campo.removeAttribute("aria-activedescendant");
      painel.hidden = estado.situacao === "fechada";
      campo.setAttribute("aria-expanded", String(!painel.hidden));
      lista.replaceChildren();
      if (painel.hidden) return;
      var status = $("situacao-local");
      status.hidden = Boolean(sugestoes.length);
      if (!status.hidden) {
        status.textContent = estado.situacao === "buscando" ? "Buscando quadras…" :
          estado.situacao === "falha" ? "Busca indisponível. Você pode digitar o nome da quadra." :
          "Nenhuma quadra encontrada. Inclua a cidade ou continue com o nome digitado.";
      }
      sugestoes.forEach(function (item, i) {
        var opcao = document.createElement("div");
        opcao.id = "local-" + i;
        opcao.setAttribute("role", "option");
        opcao.setAttribute("aria-selected", "false");
        var nome = document.createElement("strong");
        nome.textContent = item.name;
        var endereco = document.createElement("span");
        endereco.textContent = item.address;
        opcao.append(nome, endereco);
        opcao.addEventListener("click", function () { escolher(item); });
        lista.appendChild(opcao);
      });
      if (estado.situacao === "pronta" && document.activeElement === campo) {
        // Com o teclado aberto, manter o texto digitado e as primeiras opções juntos na tela.
        var janela = window.visualViewport;
        var altura = janela ? janela.height : window.innerHeight;
        var topo = janela ? janela.offsetTop : 0;
        var area = caixa.getBoundingClientRect();
        var deslocamento = Math.min(area.top - topo - 8, area.bottom - topo - altura + 8);
        if (deslocamento > 0) window.scrollBy(0, deslocamento);
      }
    }
    campo.addEventListener("input", function () {
      edicao++;
      definir(campo.value, "");
      if (buscaLocal) buscaLocal.buscar(campo.value);
    });
    $("limpar-local").addEventListener("click", function () {
      edicao++;
      definir("", "");
      if (buscaLocal) buscaLocal.fechar();
      campo.focus();
    });
    if (!window.SaqzLugares || !window.fetch) return;
    buscaLocal = window.SaqzLugares.criarBusca({
      apiBaseUrl: config.placesBaseUrl || config.apiBaseUrl,
      fetch: window.fetch.bind(window),
      novoToken: R.uuid,
      aoMudar: pintarSugestoes,
    });
    var consulta;
    function buscarAoFocar() {
      if (!rascunho.venueAddress && document.activeElement === campo) buscaLocal.buscar(campo.value);
    }
    campo.addEventListener("focus", function () {
      if (buscaLocal.estado().disponivel) buscarAoFocar();
      else if (!consulta) {
        consulta = buscaLocal.conferir().then(function (ativo) {
          consulta = null;
          if (ativo) buscarAoFocar();
        });
      }
    });
    // Mantém o foco do campo durante o clique para não fechar antes da escolha.
    painel.addEventListener("mousedown", function (evento) { evento.preventDefault(); });
    // Fechar no blur moveria o botão Continuar antes de o clique terminar.
    document.addEventListener("click", function (evento) {
      if (!painel.hidden && !caixa.contains(evento.target)) buscaLocal.fechar();
    });
    caixa.addEventListener("focusout", function (evento) {
      var proximo = evento.relatedTarget;
      if (proximo && !caixa.contains(proximo) && proximo.matches(":focus-visible")) buscaLocal.fechar();
    });
    caixa.addEventListener("keydown", function (evento) {
      if (painel.hidden) return;
      if (evento.key === "Escape") {
        evento.preventDefault();
        buscaLocal.fechar();
        return;
      }
      if (evento.target !== campo || !sugestoes.length) return;
      if (evento.key === "Enter" && indice >= 0) {
        evento.preventDefault();
        escolher(sugestoes[indice]);
        return;
      }
      if (evento.key !== "ArrowUp" && evento.key !== "ArrowDown") return;
      evento.preventDefault();
      if (indice >= 0) lista.children[indice].setAttribute("aria-selected", "false");
      if (evento.key === "ArrowDown") indice = (indice + 1) % sugestoes.length;
      else indice = indice <= 0 ? sugestoes.length - 1 : indice - 1;
      var opcao = lista.children[indice];
      campo.setAttribute("aria-activedescendant", opcao.id);
      opcao.setAttribute("aria-selected", "true");
      opcao.scrollIntoView({ block: "nearest" });
    });
  }

  var viradaDaData;
  function pintarAgenda() {
    todos('input[name="dia"]').forEach(function (radio) { radio.checked = radio.value === rascunho.weekday; });
    todos('input[name="semanal"]').forEach(function (radio) { radio.checked = radio.value === (rascunho.repeatWeekly ? "sim" : "nao"); });
    var agora = new Date();
    var data = R.proximoJogo(rascunho, agora);
    var hoje = data && data.toDateString() === agora.toDateString();
    $("data-jogo").textContent = data ? (hoje ? "Hoje, " : "") + R.diaMes(data) + "/" + data.getFullYear() : "";
    $("hora-jogo").textContent = rascunho.startTime;
    $("horario").setAttribute("aria-label", "Escolher horário, " + rascunho.startTime);
    // Se a página ficar aberta, atualizar quando o jogo começar ou mudar o dia.
    window.clearTimeout(viradaDaData);
    if (data) {
      var meiaNoite = new Date(agora.getFullYear(), agora.getMonth(), agora.getDate() + 1);
      viradaDaData = window.setTimeout(function () {
        pintarAgenda();
        if (tela === "jogo") pintarAoVivo();
        else pintarResumo();
        if (tela === "previa") pintarDemo();
        if ($("ajuste").open) $("ajuste-quando").textContent = R.resumo(edicao).quandoEOnde;
      }, Math.min(data, meiaNoite) - agora);
    }
  }
  function aplicarAgenda(jogo) {
    Object.assign(rascunho, jogo);
    pintarAgenda();
    var erros = R.errosDoJogo(rascunho);
    if (rascunho.weekday) mostrarErro(CAMPOS_JOGO.weekday, erros.weekday);
    mostrarErro(CAMPOS_JOGO.startTime, erros.startTime);
    atualizarGrupo();
  }
  function ligarJogo() {
    $("grupo-nome").addEventListener("input", function () {
      rascunho.name = this.value.trim();
      rascunho.nameEdited = true;
      erroGrupo("nome", null);
      atualizarGrupo();
    });
    var campoVagas = $("grupo-vagas");
    function lerVagas() {
      erroGrupo("vagas", null);
      rascunho.capacity = /^\d{1,3}$/.test(campoVagas.value) ? Number(campoVagas.value) : null;
      pintarControlesVagas();
      if (!R.errosDoAjuste(rascunho).capacity) guardar();
      pintarAoVivo();
    }
    function definirVagas(valor) {
      campoVagas.value = String(vagasValidas(valor));
      lerVagas();
    }
    campoVagas.addEventListener("input", lerVagas);
    $("diminuir-vagas").addEventListener("click", function () { definirVagas(rascunho.capacity - 1); });
    $("aumentar-vagas").addEventListener("click", function () { definirVagas(rascunho.capacity + 1); });
    todos(".atalhos-vagas button").forEach(function (botao) {
      botao.addEventListener("click", function () { definirVagas(Number(botao.value)); });
    });
    todos('input[name="esporte"]').forEach(function (radio) {
      radio.addEventListener("change", function () { rascunho.modality = radio.value; atualizarGrupo(); });
    });
    if (window.SaqzAgenda) {
      window.SaqzAgenda(function () { return rascunho.startTime; }, function (hora) {
        aplicarAgenda({ startTime: hora });
      });
    }
    todos('input[name="dia"]').forEach(function (radio) {
      radio.addEventListener("change", function () { aplicarAgenda({ weekday: radio.value }); });
    });
    todos('input[name="semanal"]').forEach(function (radio) {
      radio.addEventListener("change", function () { aplicarAgenda({ repeatWeekly: radio.value === "sim" }); });
    });
    todos("[data-hora]").forEach(function (botao) {
      botao.addEventListener("click", function () { aplicarAgenda({ startTime: botao.getAttribute("data-hora") }); });
    });
    ligarLocal();
    $("form-jogo").addEventListener("submit", function (evento) {
      evento.preventDefault();
      if (pergunta === "jogo") {
        rascunho.name = $("grupo-nome").value.trim().replace(/\s+/g, " ");
        rascunho.nameEdited = true;
        var erroNome = R.errosDoAjuste(rascunho).name;
        if (erroNome) return erroGrupo("nome", erroNome);
      } else if (pergunta === "vagas") {
        var erroVagas = R.errosDoAjuste(rascunho).capacity;
        if (erroVagas) return erroGrupo("vagas", erroVagas);
      } else if (pergunta === "quando") {
        var primeiro = mostrarErros(CAMPOS_JOGO, R.errosDoJogo(rascunho));
        if (primeiro) { focar(CAMPOS_JOGO[primeiro].foco()); return; }
      }
      var proxima = ROTAS[ROTAS.indexOf(pergunta) + 1];
      if (ROTAS.indexOf(proxima) > ROTAS.indexOf(rascunho.etapa)) rascunho.etapa = proxima;
      guardar();
      irPara(proxima);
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

  // ---------- Editar (folha "Ajuste seu jogo") ----------
  function vagasValidas(valor) { return Math.min(R.LIMITES.vagasMax, Math.max(R.LIMITES.vagasMin, valor)); }
  function pintarVagas() {
    $("ajuste-vagas").value = String(edicao.capacity);
    $("vagas-menos").disabled = edicao.capacity <= R.LIMITES.vagasMin;
    $("vagas-mais").disabled = edicao.capacity >= R.LIMITES.vagasMax;
  }
  function abrirAjuste(erros) {
    if (estadoConta === "entrando" || estadoConta === "salvando") return;
    edicao = Object.assign({}, rascunho);
    $("ajuste-nome").value = R.nomeDoGrupo(edicao);
    pintarVagas();
    todos('input[name="modalidade"]').forEach(function (radio) { radio.checked = radio.value === edicao.modality; });
    $("ajuste-quando").textContent = R.resumo(edicao).quandoEOnde;
    var primeiro = mostrarErros(CAMPOS_AJUSTE, erros || {});
    var folha = $("ajuste");
    if (typeof folha.showModal === "function") { if (!folha.open) folha.showModal(); } else folha.setAttribute("open", "");
    if (primeiro) focar(CAMPOS_AJUSTE[primeiro].foco());
  }
  function fecharAjuste(aplicar) {
    var folha = $("ajuste");
    if (!folha.open && !folha.hasAttribute("open")) return true;
    if (aplicar) {
      var primeiro = mostrarErros(CAMPOS_AJUSTE, R.errosDoAjuste(edicao));
      if (primeiro) { focar(CAMPOS_AJUSTE[primeiro].foco()); return false; }
      rascunho = edicao;
      guardar();
      pintarResumo();
      if (tela === "previa") pintarDemo();
    }
    if (typeof folha.close === "function") folha.close(); else folha.removeAttribute("open");
    return true;
  }
  function ligarAjuste() {
    todos("[data-editar]").forEach(function (botao) { botao.addEventListener("click", function () { abrirAjuste(); }); });
    $("ajuste-fechar").addEventListener("click", function () { fecharAjuste(false); });
    $("ajuste").addEventListener("cancel", function (evento) { evento.preventDefault(); fecharAjuste(false); });
    // Toque fora da folha fecha sem salvar.
    $("ajuste").addEventListener("click", function (evento) {
      if (evento.target !== $("ajuste")) return;
      var caixa = $("ajuste").getBoundingClientRect();
      var fora = evento.clientY < caixa.top || evento.clientY > caixa.bottom || evento.clientX < caixa.left || evento.clientX > caixa.right;
      if (fora) fecharAjuste(false);
    });
    $("ajuste-nome").addEventListener("input", function () {
      edicao = R.comNome(edicao, $("ajuste-nome").value);
      mostrarErro(CAMPOS_AJUSTE.name, null);
    });
    $("vagas-menos").addEventListener("click", function () { edicao.capacity = vagasValidas(edicao.capacity - 1); pintarVagas(); mostrarErro(CAMPOS_AJUSTE.capacity, null); });
    $("vagas-mais").addEventListener("click", function () { edicao.capacity = vagasValidas(edicao.capacity + 1); pintarVagas(); mostrarErro(CAMPOS_AJUSTE.capacity, null); });
    $("ajuste-vagas").addEventListener("input", function () {
      var numero = parseInt($("ajuste-vagas").value.replace(/\D/g, ""), 10);
      if (!isNaN(numero)) edicao.capacity = numero;
      mostrarErro(CAMPOS_AJUSTE.capacity, null);
    });
    $("ajuste-vagas").addEventListener("blur", function () { edicao.capacity = vagasValidas(edicao.capacity || R.LIMITES.vagasMin); pintarVagas(); });
    todos('input[name="modalidade"]').forEach(function (radio) {
      radio.addEventListener("change", function () {
        edicao.modality = radio.value;
        if (!edicao.nameEdited) $("ajuste-nome").value = R.nomePadrao(edicao);
        mostrarErro(CAMPOS_AJUSTE.modality, null);
      });
    });
    $("ajuste-mudar").addEventListener("click", function () {
      // O dia, o horário e o local mudam no passo 1; o que já estava certo aqui não se perde.
      if (Object.keys(R.errosDoAjuste(edicao)).length === 0) { rascunho = edicao; guardar(); }
      fecharAjuste(false);
      irPara("quando");
    });
    $("form-ajuste").addEventListener("submit", function (evento) {
      evento.preventDefault();
      fecharAjuste(true);
    });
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
    var faltaTelefone = estadoConta === "telefone";
    $("conta-titulo").textContent = faltaTelefone ? "Falta só o seu WhatsApp" :
      (nomeGrupo ? "Falta só salvar o grupo " + nomeGrupo : "Falta só a sua conta");
    $("conta-sub").hidden = faltaTelefone;
    $("telefone-perfil").hidden = !faltaTelefone;
    var destino = $(faltaTelefone ? "telefone-perfil" : "telefone-cadastro");
    if ($("campo-telefone").parentNode !== destino) destino.appendChild($("campo-telefone"));
    $("telefone").disabled = !faltaTelefone && modoEmail() !== "criar";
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
      $("salvar-conectado").textContent = faltaTelefone ? "Salvar e continuar" : repetir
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
    ["erro-email", "erro-email-email", "erro-email-senha", "erro-email-nome", "erro-telefone"].forEach(function (id) { $(id).hidden = true; });
    if (codigo === "TELEFONE_INVALIDO") return mostrarErroDoCampo("telefone", ERRO_TELEFONE);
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
    if (evento.tipo === "entrando") {
      estadoConta = "entrando";
      erroConta = null;
      if (evento.metodo !== "email") limparTelefone();
    }
    else if (evento.tipo === "salvando") { estadoConta = "salvando"; erroConta = null; }
    else if (evento.tipo === "telefone") {
      estadoConta = "telefone";
      erroConta = null;
      pintarConta();
      var aviso = evento.codigo === "TELEFONE_REDE" ? "Não foi possível salvar o número. Tente de novo." :
        (evento.codigo === "TELEFONE_INVALIDO" ? ERRO_TELEFONE : null);
      mostrarErroDoCampo("telefone", aviso);
      if (!aviso) focar($("telefone"));
      return;
    }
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
        if (recusa.primeiro && recusa.primeiro.tela === "jogo") {
          errosPendentesDoJogo = recusa.erros;
          irPara("quando");
        } else if (recusa.primeiro) {
          abrirAjuste(recusa.erros);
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
  function limparTelefone() {
    $("telefone").value = "";
    mostrarErroDoCampo("telefone", null);
  }
  function mascararTelefone() {
    var campo = $("telefone");
    var noFim = campo.selectionStart === null || campo.selectionStart === campo.value.length;
    if (noFim) campo.value = C.formatarTelefone(campo.value);
    mostrarErroDoCampo("telefone", null);
  }
  function salvarConectado(evento) {
    evento.preventDefault();
    if (ocupado() || !fluxo) return;
    var telefone = estadoConta === "telefone" ? $("telefone").value : null;
    if (telefone !== null && !C.telefoneValido(telefone)) return mostrarErroDoCampo("telefone", ERRO_TELEFONE);
    fluxo.comContaAtual(telefone);
  }
  function pintarModoEmail() {
    var criar = modoEmail() === "criar";
    $("email-titulo").textContent = criar ? "Crie sua conta" : "Entre na sua conta";
    $("campo-email-nome").hidden = !criar;
    $("telefone-cadastro").hidden = !criar;
    $("telefone").disabled = !criar;
    if (!criar) limparTelefone();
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
    var telefone = criar ? $("telefone").value : null;
    $("erro-email").hidden = true;
    var erros = {
      "email-nome": criar && (nome.length < 2 || nome.length > 80) ? "Diga seu nome (de 2 a 80 letras)." : null,
      "email-email": /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) ? null : "Confira o e-mail.",
      telefone: criar && !C.telefoneValido(telefone) ? ERRO_TELEFONE : null,
      "email-senha": criar ? (senha.length < 8 ? "Use pelo menos 8 caracteres." : null) : (senha ? null : "Digite a senha."),
    };
    var primeiro = null;
    ["email-nome", "email-email", "telefone", "email-senha"].forEach(function (id) {
      $("erro-" + id).textContent = erros[id] || "";
      $("erro-" + id).hidden = !erros[id];
      $("entrada-" + id).classList.toggle("invalida", Boolean(erros[id]));
      if (erros[id]) $(id).setAttribute("aria-invalid", "true"); else $(id).removeAttribute("aria-invalid");
      if (erros[id] && !primeiro) primeiro = id;
    });
    $("senha-apoio").hidden = !criar || Boolean(erros["email-senha"]);
    if (primeiro) { focar($(primeiro)); return; }
    fluxo.comEmail(criar ? "criar" : "entrar", nome, email, senha, telefone);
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
    $("telefone").addEventListener("input", mascararTelefone);
    $("conta-conectada").addEventListener("submit", salvarConectado);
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
    $("conta-erro-sem-cupom").addEventListener("click", function () {
      rascunho.coupon = "";
      guardar();
      $("cupom-codigo").value = "";
      fluxo.comContaAtual();
    });
    $("outra-conta").addEventListener("click", function () {
      if (ocupado()) return;
      limparTelefone();
      $("email-senha").value = "";
      estadoConta = "parado";
      erroConta = null;
      fluxo.sair().then(pintarConta, pintarConta);
    });
    auth.onAuthStateChanged(function (user) {
      if (usuario && (!user || usuario.uid !== user.uid)) {
        limparTelefone();
        $("email-senha").value = "";
        if (user || !erroConta || erroConta.codigo !== "SESSAO") {
          estadoConta = "parado";
          erroConta = null;
        }
      }
      usuario = user;
      pintarConta();
    });
    if (R.etapaLiberada(rascunho) === "previa") fluxo.retomarLogin();
  }

  // ---------- Telas ----------
  function telaDaUrl() {
    var ancora = String(window.location.hash || "").replace(/^#/, "");
    return ROTAS.indexOf(ancora) >= 0 ? ancora : null;
  }
  function trocarAncora(destino) {
    try { history.replaceState(null, "", window.location.pathname + window.location.search + "#" + destino); } catch (ignorado) {}
  }
  function irPara(destino) {
    if (telaDaUrl() === destino) mostrar(destino, true); else window.location.hash = destino;
  }
  function animarMudanca(atualizar) {
    if (document.startViewTransition && window.matchMedia("(prefers-reduced-motion: no-preference)").matches) {
      document.startViewTransition(atualizar);
    } else {
      atualizar();
    }
  }
  function mostrar(destino, focarTitulo) {
    var liberada = R.etapaLiberada(rascunho);
    if (!destino || (liberada !== "previa" && ROTAS.indexOf(destino) > ROTAS.indexOf(liberada))) {
      destino = liberada;
    }
    if (telaDaUrl() !== destino) trocarAncora(destino);
    var novaTela = PERGUNTAS.indexOf(destino) >= 0 ? "jogo" : destino;
    var mudou = tela !== novaTela || (novaTela === "jogo" && pergunta !== destino);
    tela = novaTela;
    TELAS.forEach(function (nome) { $("tela-" + nome).hidden = nome !== tela; });
    todos(".etapas li").forEach(function (item, i) {
      if (i === (tela === "conta" ? 1 : 0)) item.setAttribute("aria-current", "step");
      else item.removeAttribute("aria-current");
    });
    document.title = TITULOS[destino];
    if (tela === "jogo") pintarJogo(destino);
    else { pintarAgenda(); pintarResumo(); }
    if (tela === "previa") pintarDemo();
    if (tela === "conta") pintarConta();
    if (mudou) {
      medirTela(tela);
      window.scrollTo(0, 0);
      if (destino === "quando" && errosPendentesDoJogo) {
        var primeiro = mostrarErros(CAMPOS_JOGO, errosPendentesDoJogo);
        errosPendentesDoJogo = null;
        if (primeiro) focar(CAMPOS_JOGO[primeiro].foco());
      } else if (focarTitulo) {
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
    if (window.location.hash || params.get("cupom") || rascunho.name || rascunho.weekday || rascunho.venue) return false;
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
    todos(".cartao-jogo").forEach(function (cartao) {
      cartao.appendChild($("modelo-cartao-jogo").content.cloneNode(true));
    });
    ligarJogo();
    ligarAjuste();
    $("colocar-lista").addEventListener("click", function () { irPara("conta"); });
    iniciarConta();
    window.addEventListener("hashchange", function () {
      fecharAjuste(false);
      if ($("agenda").open) $("agenda").close();
      if (buscaLocal) buscaLocal.fechar();
      animarMudanca(function () { mostrar(telaDaUrl(), true); });
    });
    var inicial = telaDaUrl();
    // Volta do Google pelo redirecionamento: a mesma tela da conta, com o rascunho.
    try { if (sessao && sessao.getItem(C.MARCA_REDIRECT)) inicial = "conta"; } catch (ignorado) {}
    mostrar(inicial, false);
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", iniciar); else iniciar();
})();
