// Página de assinatura (VUL-209): login Firebase (mesma conta do app), planos,
// checkout Pix ou cartão (VUL-210) e poll de recibos. Config e API base vêm de
// /assets/firebase-config.js, como no painel; sem o gate de admin — qualquer usuário
// autenticado passa.
(function () {
  "use strict";

  var config = window.SAQZ_FIREBASE_CONFIG;
  firebase.initializeApp({
    apiKey: config.apiKey,
    authDomain: config.authDomain,
    projectId: config.projectId,
  });
  var auth = firebase.auth();
  if (config.authEmulatorUrl) {
    auth.useEmulator(config.authEmulatorUrl, { disableWarnings: true });
  }

  var loginPorLink = new URLSearchParams(window.location.search).get("t");
  var redimindoLink = Boolean(loginPorLink);
  // Veio do onboarding da web (/criar/): a assinatura termina com "Voltar e salvar meu jogo", sem mandar baixar o app.
  var voltaGestao = new URLSearchParams(window.location.search).get("volta") === "gestao";
  var voltaCriar = new URLSearchParams(window.location.search).get("volta") === "criar";
  // Link de campanha (?cupom=CODIGO): o cupom é preenchido e validado ao escolher o plano.
  var cupomDaUrl = (new URLSearchParams(window.location.search).get("cupom") || "")
    .trim().toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 32);

  function limparTokenDaUrl() {
    if (!loginPorLink) return;
    history.replaceState({}, "", window.location.pathname + window.location.hash);
    loginPorLink = null;
  }

  function entrarComLink(raw) {
    mostrar("carregando");
    fetch(config.apiBaseUrl + "/subscriptions/checkout-login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ token: raw }),
    })
      .then(function (response) {
        if (!response.ok) throw new Error("status " + response.status);
        return response.json();
      })
      .then(function (body) {
        if (!body || !body.customToken) throw new Error("sem sessao");
        limparTokenDaUrl();
        redimindoLink = false;
        return auth.signInWithCustomToken(body.customToken);
      })
      .catch(function () {
        redimindoLink = false;
        limparTokenDaUrl();
        mostrar("login");
        mostrarErro("login-erro", "Este link expirou. Entre com e-mail e senha.");
      });
  }
  var CHECKOUT_KEY = "saqz-assinar-checkout";
  var POLL_MS = 5000;

  var cartao = window.SaqzCartao;
  var planos = [];
  var cicloEscolhido = "MONTHLY";
  var metodoEscolhido = "PIX";
  var planoEscolhido = null;
  var cupomAplicado = null;
  var pollTimer = null;
  var checkoutAtual = null;
  var assinaturaAtual = null;
  var primeiroVencimento = null;
  var trocaAlvo = null;

  function $(id) { return document.getElementById(id); }
  // Funil de medição (deploy/medicao-web.md): sem o carregador da landing, vira no-op.
  function track(name, params) { try { if (window.saqzTrack) window.saqzTrack(name, params || {}); } catch (ignored) {} }

  // Computador: depois do pagamento, o mesmo "Baixe o app" do /comecar/ (selos da App Store e do Google Play) e
  // um QR de links.saqz.app para abrir no celular, que leva à loja ou ao app. No celular fica o "Volte ao app".
  var LINKS_URL = "https://links.saqz.app/";
  function isIPhone() {
    return typeof navigator !== "undefined" && (/iPhone|iPad|iPod/.test(navigator.userAgent) ||
      (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1));
  }
  function isAndroid() {
    return typeof navigator !== "undefined" && /Android/i.test(navigator.userAgent);
  }
  function storeUrl(value) {
    return typeof value === "string" && /^https:\/\//.test(value.trim()) ? value.trim() : "";
  }
  // Selo oficial só com link publicado: a Apple e o Google não permitem selo alterado nem "em breve".
  function ligarSelo(id, url) {
    var element = $(id);
    var href = storeUrl(url);
    element.hidden = !href;
    if (!href) return false;
    element.href = href;
    element.target = "_blank";
    element.rel = "noopener noreferrer";
    element.setAttribute("aria-label", element.getAttribute("data-label") || "");
    return true;
  }
  // O QR é desenhado aqui mesmo (qrcode.js): o link nunca sai do navegador. Sem a lib, só as lojas.
  function desenharQr(id, text) {
    var box = $(id);
    try {
      if (typeof qrcode !== "function") return false;
      var code = qrcode(0, "M");
      code.addData(text);
      code.make();
      box.innerHTML = code.createSvgTag({ cellSize: 4, margin: 4, scalable: true });
      box.setAttribute("data-link", text);
      box.hidden = false;
      return true;
    } catch (e) {
      box.hidden = true;
      return false;
    }
  }
  function mostrarBaixarApp(estado) {
    if (voltaGestao) {
      $(estado + "-gestao").hidden = false;
      var mensagem = $(estado + "-sub");
      if (estado === "assinante") mensagem.textContent = "Sua assinatura está ativa.";
      else mensagem.textContent = mensagem.textContent.replace(" Volte ao app Saqz e crie seu grupo.", "");
      return;
    }
    if (voltaCriar) {
      $(estado + "-criar").hidden = false;
      $(estado + "-sub").textContent = estado === "sucesso"
        ? "Pagamento confirmado. Volte e salve o seu jogo: ele continua guardado."
        : "Sua assinatura está ativa. Volte e salve o seu jogo: ele continua guardado.";
      return;
    }
    if (isIPhone() || isAndroid()) return;
    var ios = ligarSelo(estado + "-ios-store", config.iosAppStoreUrl);
    var android = ligarSelo(estado + "-android-store", config.androidPlayStoreUrl);
    var qr = desenharQr(estado + "-qr", LINKS_URL);
    $(estado + "-qr-legenda").hidden = !qr;
    if (!ios && !android && !qr) return;
    $(estado + "-baixar").hidden = false;
    var sub = $(estado + "-sub");
    sub.textContent = sub.textContent
      .replace("Volte ao app Saqz e crie seu grupo.", "Baixe o app no celular e crie seu grupo com esta mesma conta.")
      .replace("Volte ao app para continuar.", "Baixe o app no celular e entre com esta mesma conta.");
  }
  function identify(user) { try { if (user && window.saqzIdentifyFirebase) window.saqzIdentifyFirebase(user.uid); } catch (ignored) {} }
  var ultimoValorPendente = null;
  var compraRegistrada = null;
  // Dois ticks do poll podem voltar "entitled" juntos: a compra só é contada uma vez por checkout.
  function registrarCompra(me, upgrade) {
    var id = checkoutAtual ? checkoutAtual.requestId : (me.plan + ":" + me.cycle);
    if (compraRegistrada === id) return;
    compraRegistrada = id;
    track("purchase", { transaction_id: id, plan: me.plan, cycle: me.cycle, upgrade: upgrade, value: ultimoValorPendente, currency: "BRL", items: [{ item_id: me.plan, item_name: "Saqz " + me.plan, price: ultimoValorPendente, quantity: 1 }] });
  }

  function mostrar(estado) {
    ["carregando", "login", "agendado", "assinante", "planos", "dados", "pix", "cartao", "sucesso", "erro"].forEach(function (nome) {
      $("estado-" + nome).hidden = nome !== estado;
    });
    $("voltar-gestao").hidden = !voltaGestao || estado === "sucesso" || estado === "assinante";
    $("voltar-criar").hidden = !voltaCriar || estado === "sucesso" || estado === "assinante";
    if (estado === "sucesso" || estado === "assinante") mostrarBaixarApp(estado);
    var user = auth.currentUser;
    var rodape = $("rodape-sessao");
    if (user && estado !== "carregando") {
      rodape.hidden = false;
      rodape.innerHTML = "";
      rodape.append("Conectado como " + (user.email || "") + " · ");
      var sair = document.createElement("button");
      sair.type = "button";
      sair.textContent = "Sair";
      sair.addEventListener("click", function () { auth.signOut(); });
      rodape.append(sair);
    } else {
      rodape.hidden = true;
    }
  }

  function mostrarErro(id, mensagem) {
    var alvo = $(id);
    alvo.textContent = mensagem || "";
    alvo.classList.toggle("visivel", Boolean(mensagem));
  }

  function reais(cents) {
    return (cents / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
  }

  function dataPt(iso) {
    if (!iso) return "";
    var partes = String(iso).split("T")[0].split("-");
    if (partes.length !== 3) return "";
    return partes[2] + "/" + partes[1] + "/" + partes[0];
  }

  function modoTroca() {
    return Boolean(assinaturaAtual && assinaturaAtual.entitled && !assinaturaAtual.canceledAt);
  }

  function mostrarSucesso(titulo, sub) {
    $("sucesso-titulo").textContent = titulo;
    $("sucesso-sub").textContent = sub;
    mostrar("sucesso");
  }

  function api(path, options) {
    var user = auth.currentUser;
    if (!user) return Promise.reject(new Error("sem sessão"));
    return user.getIdToken().then(function (token) {
      var merged = Object.assign({}, options || {});
      merged.headers = Object.assign(
        { Authorization: "Bearer " + token },
        (options || {}).headers || {}
      );
      return fetch(config.apiBaseUrl + path, merged).then(function (response) {
        // 401 com token recém-renovado = sessão inválida de verdade: derruba pro login.
        // Mesma guarda do admin-session: resposta atrasada de sessão anterior não conta.
        if (response.status === 401 && auth.currentUser === user) auth.signOut();
        return response;
      });
    });
  }

  function apiJson(path, body) {
    return api(path, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
  }

  // ---- Checkout persistido: requestId reusado é o que impede cobrança dupla. ----
  function checkoutSalvo() {
    try {
      return JSON.parse(localStorage.getItem(CHECKOUT_KEY));
    } catch (ignored) {
      return null;
    }
  }

  function checkoutPara(planId, cycle) {
    var salvo = checkoutSalvo();
    if (salvo && salvo.requestId && salvo.planId === planId && salvo.cycle === cycle) return salvo;
    var novo = {
      requestId: crypto.randomUUID(),
      planId: planId,
      cycle: cycle,
      startedAt: new Date().toISOString(),
    };
    localStorage.setItem(CHECKOUT_KEY, JSON.stringify(novo));
    return novo;
  }

  // ---- Fluxo ----
  function mostrarAgenda(agenda) {
    limparFormCartao();
    $("estado-agendado").querySelector("h1").textContent = "Assinatura programada";
    $("nota-agenda").textContent = "Você pode cancelar antes da primeira cobrança nesta página. O teste continua até o fim.";
    localStorage.removeItem(CHECKOUT_KEY);
    $("agenda-erro").textContent = "";
    $("agenda-resumo").textContent = agenda.plan + " · " + reais(agenda.priceCents) +
      (agenda.cycle === "ANNUAL" ? " por ano" : " por mês") + " no cartão, a partir de " + dataPt(agenda.firstDue) + ".";
    mostrar("agendado");
  }

  $("cancelar-agenda").addEventListener("click", function () {
    if (!window.confirm("Cancelar a assinatura programada? Seu teste permanece disponível até o fim.")) return;
    var botao = $("cancelar-agenda");
    botao.disabled = true;
    apiJson("/subscriptions/schedule/cancel", {}).then(function (r) {
      if (!r.ok) throw new Error();
      track("trial_schedule_cancelled");
      mostrarSucesso("Agendamento cancelado", "Seu teste continua até o fim.");
    }).catch(function () {
      mostrarErro("agenda-erro", "Não foi possível confirmar o cancelamento. Atualize a página e confira a assinatura.");
    }).finally(function () { botao.disabled = false; });
  });

  function iniciar() {
    mostrar("carregando");
    assinaturaAtual = null;
    trocaAlvo = null;
    primeiroVencimento = null;
    var conta = auth.currentUser;
    api("/subscriptions/trial").then(function (r) {
      if (!r.ok) throw new Error("teste indisponível");
      return r.json();
    }).then(function (teste) {
      if (auth.currentUser !== conta) return;
      if (teste.scheduledCard) {
        if (teste.status === "ACTIVE") return mostrarAgenda(teste.scheduledCard);
        // Depois do teste, a consulta de /me também reconcilia uma confirmação atrasada do provedor.
        return api("/subscriptions/me").then(function (res) {
          if (auth.currentUser !== conta) return;
          if (!res.ok) throw new Error("consulta de assinatura indisponível");
          return res.json().then(function (me) {
            if (me.entitled) return mostrar("assinante");
            mostrarAgenda(teste.scheduledCard);
            $("estado-agendado").querySelector("h1").textContent = "Aguardando confirmação";
            $("nota-agenda").textContent = "Ainda não recebemos a confirmação do cartão. Confira o extrato antes de tentar novamente.";
          });
        });
      }
      if (teste.status === "ACTIVE") {
        if (!teste.firstDue) throw new Error("vencimento indisponível");
        primeiroVencimento = teste.firstDue;
      }
      return api("/subscriptions/me").then(function (response) {
        if (auth.currentUser !== conta) return;
        if (response.status === 404) return carregarPlanos();
        if (!response.ok) throw new Error("status " + response.status);
        return response.json().then(function (me) {
          if (me.status === "PAST_DUE" && !me.entitled) {
            primeiroVencimento = null;
            return retomarCheckout(me);
          }
          if (me.entitled && me.canceledAt) return mostrar("assinante");
          if (me.entitled) {
            assinaturaAtual = me;
            cicloEscolhido = me.cycle || "MONTHLY";
            return carregarPlanos();
          }
          return carregarPlanos();
        });
      });
    })
      .catch(function () {
        $("erro-detalhe").textContent = "Não deu para carregar seus dados agora.";
        mostrar("erro");
      });
  }

  function carregarPlanos() {
    return api("/plans")
      .then(function (response) {
        if (!response.ok) throw new Error("status " + response.status);
        return response.json();
      })
      .then(function (lista) {
        planos = lista;
        atualizarCabecalhoPlanos();
        renderizarPlanos();
        track("checkout_view", { mode: modoTroca() ? "change" : "new", cycle: cicloEscolhido });
        mostrar("planos");
        var indicado = new URLSearchParams(window.location.search).get("plano");
        var escolhido = lista.find(function (p) { return p.id === indicado; });
        if (primeiroVencimento && escolhido && !modoTroca()) {
          abrirDados(escolhido, "MONTHLY", "Programe sua assinatura");
        }
      });
  }

  function mostrarCatalogoAtualizado(aviso) {
    return carregarPlanos()
      .then(function () {
        if (!aviso) return;
        var el = $("planos-aviso");
        el.hidden = false;
        el.textContent = aviso;
      })
      .catch(function () {
        mostrarSucesso(
          "Plano atualizado.",
          "Pagamento confirmado. Recarregue a página para ver o plano novo."
        );
      });
  }

  function atualizarCabecalhoPlanos() {
    var troca = modoTroca();
    $("planos-titulo").textContent = troca ? "Trocar de plano" : "Escolha o plano";
    $("planos-sub").textContent = troca
      ? "O plano atual está marcado. A cobrança continua no mesmo ciclo."
      : "Jogo, presença e mensalidade num lugar só. Assine e crie seus grupos.";
    $("ciclo-cobranca").hidden = troca;
    var aviso = $("planos-aviso");
    if (troca && assinaturaAtual.pendingPlan) {
      aviso.hidden = false;
      aviso.textContent = "Troca para " + assinaturaAtual.pendingPlan +
        " já agendada para " + dataPt(assinaturaAtual.pendingPlanEffectiveAt) +
        ". Até lá você continua no plano atual.";
    } else {
      aviso.hidden = true;
      aviso.textContent = "";
    }
    if (troca) {
      document.querySelectorAll(".ciclo button").forEach(function (botao) {
        botao.setAttribute("aria-pressed", String(botao.dataset.ciclo === cicloEscolhido));
      });
    }
  }

  function renderizarPlanos() {
    var alvo = $("lista-planos");
    alvo.innerHTML = "";
    mostrarErro("planos-erro", "");
    planos.forEach(function (plano) {
      var atual = modoTroca() && plano.id === assinaturaAtual.plan;
      var agendado = modoTroca() && assinaturaAtual.pendingPlan && plano.id === assinaturaAtual.pendingPlan;
      var classes = ["card", "plano"];
      if (plano.id === "TITULAR") classes.push("plano--destaque");
      if (atual) classes.push("plano--atual");
      if (agendado) classes.push("plano--agendado");
      var card = document.createElement("div");
      card.className = classes.join(" ");
      var preco = cicloEscolhido === "ANNUAL"
        ? reais(plano.annualPriceCents) + "<small>/ano</small>"
        : reais(plano.monthlyPriceCents) + "<small>/mês</small>";
      var beneficios = [];
      beneficios.push(plano.maxGroups == null ? "Grupos ilimitados" : plano.maxGroups + (plano.maxGroups === 1 ? " grupo" : " grupos"));
      beneficios.push(plano.maxAthletes == null ? "Atletas ilimitados" : "Até " + plano.maxAthletes + " atletas por grupo");
      if (plano.maxGamesPerWeek != null) beneficios.push(plano.maxGamesPerWeek + (plano.maxGamesPerWeek === 1 ? " jogo" : " jogos") + " por semana");
      if (plano.reports) beneficios.push("Relatórios");
      var rotulo = atual
        ? "Plano atual"
        : (agendado
          ? ("A partir de " + dataPt(assinaturaAtual.pendingPlanEffectiveAt))
          : (modoTroca() ? "Trocar para este plano" : (plano.id === "ORGANIZADOR" ? "Continuar com o Organizador" : "Assinar este plano")));
      card.innerHTML =
        '<div class="topo"><h2></h2><span class="preco">' + preco + "</span></div>" +
        "<ul>" + beneficios.map(function (b) { return "<li>" + b + "</li>"; }).join("") + "</ul>" +
        '<button type="button" class="escolher"' + (atual || agendado ? " disabled" : "") + ">" + rotulo + "</button>";
      card.querySelector("h2").textContent = plano.name;
      if (!atual && !agendado) {
        card.querySelector(".escolher").addEventListener("click", function () {
          if (modoTroca()) trocarPlano(plano);
          else abrirDados(plano, cicloEscolhido, "Quase lá");
        });
      }
      alvo.appendChild(card);
    });
  }

  function mensagemTroca(problema) {
    if (!problema) return "Não deu para trocar o plano agora. Tente de novo.";
    if (problema.code === "DOWNGRADE_BLOCKED") {
      return "Este plano não comporta o uso atual da sua conta. Confira o número de grupos e os jogos por semana antes de trocar.";
    }
    if (problema.code === "SUBSCRIPTION_CONFLICT") {
      return "Há um upgrade em andamento. Conclua o pagamento ou volte mais tarde.";
    }
    if (problema.fieldErrors && problema.fieldErrors.targetPlanId) {
      return "Este já é o seu plano atual.";
    }
    return "Não deu para trocar o plano agora. Tente de novo.";
  }

  function trocarPlano(plano) {
    planoEscolhido = { plano: plano, ciclo: assinaturaAtual.cycle };
    trocaAlvo = plano.id;
    track("plan_change_requested", { plan: plano.id, from: assinaturaAtual.plan, cycle: assinaturaAtual.cycle });
    mostrarErro("planos-erro", "");
    mostrar("carregando");
    checkoutAtual = checkoutPara(plano.id, assinaturaAtual.cycle);
    apiJson("/subscriptions/me/change-plan", {
      requestId: checkoutAtual.requestId,
      targetPlanId: plano.id,
    })
      .then(function (response) {
        if (!response.ok) {
          return response.json().catch(function () { return {}; }).then(function (problema) {
            trocaAlvo = null;
            mostrar("planos");
            mostrarErro("planos-erro", mensagemTroca(problema));
          });
        }
        return response.json().then(function (resposta) {
          if (resposta.pendingUpgradePlanId) {
            trocaAlvo = resposta.pendingUpgradePlanId;
            mostrarPix(resposta, resposta.chargedCents);
            return;
          }
          trocaAlvo = null;
          localStorage.removeItem(CHECKOUT_KEY);
          track("plan_changed", { plan: resposta.planId, pending_plan: resposta.pendingPlanId || null });
          assinaturaAtual = Object.assign({}, assinaturaAtual, {
            plan: resposta.planId,
            pendingPlan: resposta.pendingPlanId || null,
            pendingPlanEffectiveAt: resposta.pendingPlanEffectiveAt || null,
          });
          return mostrarCatalogoAtualizado(
            resposta.pendingPlanId
              ? null
              : "Plano atualizado. Seu plano já está em vigor."
          );
        });
      })
      .catch(function () {
        trocaAlvo = null;
        mostrar("planos");
        mostrarErro("planos-erro", "Não deu para trocar o plano agora. Tente de novo.");
      });
  }

  function abrirDados(plano, ciclo, titulo) {
    planoEscolhido = { plano: plano, ciclo: ciclo };
    cupomAplicado = null;
    $("dados-cupom").value = "";
    $("cupom-ok").classList.remove("visivel");
    mostrarErro("cupom-erro", "");
    mostrarErro("dados-erro", "");
    // A programação usa cartão. Limpar os campos a cada entrada evita reaproveitar os dados.
    // trocar de plano não pode carregar dado de cartão da tentativa anterior.
    limparFormCartao();
    var programar = Boolean(primeiroVencimento);
    $("agenda").hidden = $("aceite-agenda").hidden = !programar;
    $("aviso-imediato").hidden = programar;
    document.querySelector('[data-metodo="PIX"]').hidden = programar;
    $("autorizar-agenda").checked = false;
    $("autorizar-agenda").required = programar;
    if (programar) {
      $("agenda-data").textContent = dataPt(primeiroVencimento);
    }
    selecionarMetodo(programar ? "CREDIT_CARD" : "PIX");
    track(titulo === "Retomar pagamento" ? "checkout_resumed" : "plan_selected", {
      plan: plano.id, cycle: ciclo, currency: "BRL",
      value: (ciclo === "ANNUAL" ? plano.annualPriceCents : plano.monthlyPriceCents) / 100,
    });
    $("dados-titulo").textContent = programar ? "Programe sua assinatura" : titulo;
    $("dados-resumo-plano").textContent =
      "Plano " + plano.name + " · " + (ciclo === "ANNUAL" ? "anual" : "mensal");
    atualizarTotal();
    mostrar("dados");
    if (cupomDaUrl) {
      $("dados-cupom").value = cupomDaUrl;
      validarCupom();
    }
  }

  function precoLista() {
    return planoEscolhido.ciclo === "ANNUAL"
      ? planoEscolhido.plano.annualPriceCents
      : planoEscolhido.plano.monthlyPriceCents;
  }

  function atualizarTotal() {
    var total = cupomAplicado ? cupomAplicado.finalPriceCents : precoLista();
    if (primeiroVencimento) {
      $("autorizar-agenda").checked = false;
      var periodo = planoEscolhido.ciclo === "ANNUAL" ? " por ano" : " por mês";
      var depois = cupomAplicado && cupomAplicado.durationCycles ?
        " Após " + cupomAplicado.durationCycles + " ciclo(s), " + reais(precoLista()) + periodo + "." : "";
      $("texto-agenda").textContent = "Autorizo a cobrança de " + reais(total) + periodo +
        " no cartão a partir de " + dataPt(primeiroVencimento) + ", até cancelar." + depois;
    }
    $("dados-total").textContent = reais(total) + (planoEscolhido.ciclo === "ANNUAL" ? "/ano" : "/mês");
  }

  // Retomada de checkout pendente: mesma tela de dados, plano travado no que está
  // pendente no backend (criar com o mesmo plano re-emite a cobrança, não duplica).
  function retomarCheckout(me) {
    return api("/plans")
      .then(function (response) { return response.ok ? response.json() : []; })
      .then(function (lista) {
        planos = lista;
        var plano = lista.find(function (p) { return p.id === me.plan; });
        if (!plano) return carregarPlanos();
        cicloEscolhido = me.cycle;
        abrirDados(plano, me.cycle, "Retomar pagamento");
      });
  }

  function validarCupom() {
    var codigo = $("dados-cupom").value.trim().toUpperCase();
    mostrarErro("cupom-erro", "");
    $("cupom-ok").classList.remove("visivel");
    cupomAplicado = null;
    atualizarTotal();
    if (!codigo) return;
    apiJson("/coupons/validate", {
      code: codigo,
      planId: planoEscolhido.plano.id,
      cycle: planoEscolhido.ciclo,
    })
      .then(function (response) {
        if (!response.ok) throw new Error("status " + response.status);
        return response.json();
      })
      .then(function (resultado) {
        if (resultado.status === "APPLIED") {
          cupomAplicado = { code: codigo, durationCycles: resultado.durationCycles, finalPriceCents: resultado.finalPriceCents };
          track("coupon_applied", { plan: planoEscolhido.plano.id, cycle: planoEscolhido.ciclo, discount_percent: resultado.discountPercent, value: resultado.finalPriceCents / 100, currency: "BRL" });
          var ok = $("cupom-ok");
          ok.textContent = "Cupom aplicado: -" + resultado.discountPercent + "%";
          ok.classList.add("visivel");
          atualizarTotal();
        } else if (resultado.status === "EXPIRED") {
          mostrarErro("cupom-erro", "Este cupom expirou.");
        } else if (resultado.status === "NOT_ELIGIBLE") {
          mostrarErro("cupom-erro", "Este cupom não vale para a sua conta.");
        } else if (resultado.status === "EXHAUSTED") {
          mostrarErro("cupom-erro", "Este cupom já atingiu o limite de usos.");
        } else if (resultado.status === "INVALID_PLAN" || resultado.status === "INVALID_CYCLE") {
          mostrarErro("cupom-erro", "Este cupom não vale para este plano. Troque o plano ou o ciclo.");
        } else {
          mostrarErro("cupom-erro", "Cupom não encontrado.");
        }
      })
      .catch(function () {
        mostrarErro("cupom-erro", "Não deu para validar o cupom agora.");
      });
  }

  // ---- Cartão (VUL-210) ----
  function lerFormCartao() {
    return {
      numero: $("cartao-numero").value,
      validade: $("cartao-validade").value,
      cvv: $("cartao-cvv").value,
      titular: $("cartao-titular").value,
      cep: $("cartao-cep").value,
      numeroEndereco: $("cartao-numero-endereco").value,
      telefone: $("cartao-telefone").value,
    };
  }

  // O cartão sai da memória assim que deixa de ser necessário. Ele nunca chegou a
  // localStorage nem à URL: só existiu nestes inputs e no corpo do POST.
  function limparFormCartao() {
    ["numero", "validade", "cvv", "titular", "cep", "numero-endereco", "telefone"]
      .forEach(function (campo) { $("cartao-" + campo).value = ""; });
  }

  function atualizarRotuloPagar() {
    $("botao-pagar").textContent = primeiroVencimento ? "Programar assinatura" :
      metodoEscolhido === "CREDIT_CARD" ? "Pagar com cartão" : "Gerar Pix";
  }

  function selecionarMetodo(metodo) {
    metodoEscolhido = metodo;
    document.querySelectorAll(".metodo").forEach(function (botao) {
      botao.setAttribute("aria-pressed", String(botao.dataset.metodo === metodo));
    });
    $("bloco-cartao").hidden = metodo !== "CREDIT_CARD";
    mostrarErro("dados-erro", "");
    atualizarRotuloPagar();
  }

  function pagar() {
    var cpf = $("dados-cpf").value.replace(/\D/g, "");
    if (cpf.length !== 11 && cpf.length !== 14) {
      mostrarErro("dados-erro", "Informe um CPF (11 dígitos) ou CNPJ (14 dígitos).");
      return;
    }
    var comCartao = metodoEscolhido === "CREDIT_CARD";
    var formCartao = comCartao ? lerFormCartao() : null;
    if (comCartao) {
      var invalido = cartao.validar(formCartao);
      if (invalido) {
        mostrarErro("dados-erro", invalido);
        return;
      }
    }
    mostrarErro("dados-erro", "");
    var botao = $("botao-pagar");
    botao.disabled = true;
    track("begin_checkout", {
      plan: planoEscolhido.plano.id, cycle: planoEscolhido.ciclo, payment_method: metodoEscolhido,
      coupon: Boolean(cupomAplicado), currency: "BRL",
      value: (cupomAplicado ? cupomAplicado.finalPriceCents : precoLista()) / 100,
    });
    // Antifraude é lento e o backend espera até 60s nesse caminho: rótulo honesto e
    // nenhum reenvio automático. Retry é sempre manual, com o mesmo requestId — o
    // backend compara o payload e rotaciona a chave de idempotência sozinho.
    if (comCartao) botao.textContent = "Autorizando…";
    var user = auth.currentUser;
    checkoutAtual = checkoutPara(planoEscolhido.plano.id, planoEscolhido.ciclo);
    var corpo = {
      requestId: checkoutAtual.requestId,
      planId: planoEscolhido.plano.id,
      cycle: planoEscolhido.ciclo,
      billingType: metodoEscolhido,
      name: user.displayName || user.email,
      email: user.email,
      cpfCnpj: cpf,
      couponCode: cupomAplicado ? cupomAplicado.code : null,
    };
    if (comCartao) {
      var blocos = cartao.blocosDoPagamento(formCartao, {
        name: corpo.name,
        email: corpo.email,
        cpfCnpj: cpf,
      });
      corpo.creditCard = blocos.creditCard;
      corpo.creditCardHolderInfo = blocos.creditCardHolderInfo;
    }
    if (primeiroVencimento) {
      if (!comCartao || !$("autorizar-agenda").checked) {
        botao.disabled = false;
        atualizarRotuloPagar();
        return mostrarErro("dados-erro", "Confirme a autorização para programar a assinatura.");
      }
      corpo.authorized = true;
      corpo.authorizedDue = primeiroVencimento;
      corpo.authorizedCents = cupomAplicado ? cupomAplicado.finalPriceCents : precoLista();
    }
    apiJson(primeiroVencimento ? "/subscriptions/schedule" : "/subscriptions", corpo)
      .then(function (response) {
        if (response.status === 201) {
          if (corpo.authorized) {
            track("trial_schedule_authorized", { plan: corpo.planId, cycle: corpo.cycle });
            return mostrarAgenda({plan: corpo.planId, cycle: corpo.cycle, priceCents: corpo.authorizedCents, firstDue: corpo.authorizedDue});
          }
          return response.json().then(comCartao ? mostrarCartao : mostrarPix);
        }
        // Recusa tem shape próprio pinado com o mobile ({error, reason, message}),
        // não o ApiProblem — por isso vem antes do tratamento genérico.
        if (response.status === 402) {
          return response.json().catch(function () { return {}; }).then(function (recusa) {
            track("payment_refused", { payment_method: "CREDIT_CARD", plan: planoEscolhido.plano.id });
            // A descrição da Asaas já vem em PT-BR e já diz que foi recusa: prefixar
            // "Cartão recusado:" só faria a frase gaguejar.
            mostrarErro("dados-erro", recusa.message ||
              "Cartão recusado. Confira os dados ou tente outro cartão.");
          });
        }
        return response.json().catch(function () { return {}; }).then(function (problema) {
          if (problema.code === "SUBSCRIPTION_CONFLICT") return iniciar();
          if (problema.code === "SUBSCRIPTION_PENDING_CHECKOUT_MISMATCH") {
            localStorage.removeItem(CHECKOUT_KEY);
            mostrarErro("dados-erro",
              "Você já tem um pagamento pendente de outro plano. Recarregando para retomá-lo…");
            setTimeout(iniciar, 2500);
            return;
          }
          if (problema.code === "DOWNGRADE_BLOCKED") {
            mostrarErro("dados-erro", "Este plano não comporta seus grupos ou jogos. Nenhuma cobrança foi gerada. Volte e escolha um plano compatível. Durante o teste ativo, você também pode ajustar os grupos e jogos no Saqz. Seus dados não serão excluídos automaticamente.");
            return;
          }
          if (problema.code === "COUPON_NOT_FOUND" || problema.code === "COUPON_EXPIRED" ||
              problema.code === "COUPON_ALREADY_REDEEMED" || problema.code === "COUPON_NOT_ELIGIBLE" ||
              problema.code === "COUPON_EXHAUSTED" || problema.code === "COUPON_NOT_VALID_FOR_PLAN") {
            mostrarErro("dados-erro", "O cupom não pôde ser aplicado. Remova ou troque o cupom.");
            return;
          }
          if (problema.code === "PAYMENT_METHOD_UNAVAILABLE") {
            mostrarErro("dados-erro", comCartao
              ? "Cartão indisponível no momento. Tente mais tarde."
              : "Pix indisponível no momento. Use o cartão.");
            return;
          }
          if (problema.fieldErrors) {
            mostrarErro("dados-erro", "Confira os dados informados e tente de novo.");
            return;
          }
          mostrarErro("dados-erro", "Não deu para gerar o pagamento agora. Tente de novo.");
        });
      })
      .catch(function () {
        mostrarErro("dados-erro", "Não deu para gerar o pagamento agora. Tente de novo.");
      })
      .finally(function () {
        botao.disabled = false;
        atualizarRotuloPagar();
      });
  }

  // Sem argumento de propósito: ao contrário do Pix, a resposta não traz nada para a
  // tela — o cartão já foi autorizado e o que falta é o recibo do webhook.
  function mostrarCartao() {
    var total = cupomAplicado ? cupomAplicado.finalPriceCents : precoLista();
    $("cartao-resumo").textContent =
      "Plano " + planoEscolhido.plano.name + " · " + reais(total) +
      (planoEscolhido.ciclo === "ANNUAL" ? "/ano" : "/mês");
    // Autorizado: os dados do cartão não servem mais para nada nesta aba.
    limparFormCartao();
    ultimoValorPendente = total / 100;
    track("payment_pending", { payment_method: "CREDIT_CARD", plan: planoEscolhido.plano.id, cycle: planoEscolhido.ciclo, value: ultimoValorPendente, currency: "BRL" });
    mostrar("cartao");
    iniciarPoll();
  }

  function mostrarPix(resposta, totalCents) {
    var total = totalCents != null
      ? totalCents
      : (cupomAplicado ? cupomAplicado.finalPriceCents : precoLista());
    $("pix-resumo").textContent =
      (totalCents != null ? "Diferença do upgrade · " : ("Plano " + planoEscolhido.plano.name + " · ")) +
      reais(total) +
      (totalCents != null ? "" : (planoEscolhido.ciclo === "ANNUAL" ? "/ano" : "/mês"));
    var qr = $("pix-qr");
    if (resposta.pixQrCodeBase64) {
      qr.src = "data:image/png;base64," + resposta.pixQrCodeBase64;
      qr.hidden = false;
    } else {
      qr.hidden = true;
    }
    // O backend devolve pixCopyPaste e invoiceUrl sempre; a UI segue o método escolhido.
    $("pix-codigo").textContent = resposta.pixCopyPaste || "Código indisponível — gere um novo.";
    mostrarErro("pix-erro", "");
    ultimoValorPendente = total / 100;
    track("payment_pending", { payment_method: "PIX", plan: trocaAlvo || planoEscolhido.plano.id, cycle: planoEscolhido.ciclo, upgrade: totalCents != null, value: ultimoValorPendente, currency: "BRL" });
    mostrar("pix");
    iniciarPoll();
  }

  function copiarPix() {
    var codigo = $("pix-codigo").textContent;
    navigator.clipboard.writeText(codigo).then(function () {
      var botao = $("botao-copiar");
      botao.textContent = "Copiado!";
      setTimeout(function () { botao.textContent = "Copiar código Pix"; }, 2000);
    });
  }

  // ---- Confirmação: /me.entitled é o mesmo predicado do app (webhook ou recuperação Asaas). ----
  function iniciarPoll() {
    pararPoll();
    pollTimer = setInterval(verificarRecibo, POLL_MS);
    verificarRecibo();
  }

  function pararPoll() {
    if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
  }

  // Confirmação: o /me pergunta a Asaas se o webhook se perdeu e devolve entitled —
  // o mesmo predicado do botão "Já assinei" no app. Recibo com confirmedDate só-data
  // ficava meia-noite UTC e nunca ganhava do startedAt da aba.
  function verificarRecibo() {
    api("/subscriptions/me")
      .then(function (response) {
        if (!response.ok) return;
        return response.json();
      })
      .then(function (me) {
        if (!me) return;
        if (trocaAlvo) {
          if (me.plan === trocaAlvo) {
            pararPoll();
            localStorage.removeItem(CHECKOUT_KEY);
            trocaAlvo = null;
            assinaturaAtual = me;
            registrarCompra(me, true);
            mostrarCatalogoAtualizado("Pagamento confirmado. Seu plano já está em vigor.");
          }
          return;
        }
        if (me.entitled) {
          pararPoll();
          localStorage.removeItem(CHECKOUT_KEY);
          registrarCompra(me, false);
          mostrarSucesso("Assinatura ativa.", "Pagamento confirmado. Volte ao app Saqz e crie seu grupo.");
        }
      })
      .catch(function () { /* rede oscilou: o próximo tick tenta de novo */ });
  }

  document.addEventListener("visibilitychange", function () {
    if (!$("estado-pix").hidden || !$("estado-cartao").hidden) {
      if (document.hidden) pararPoll();
      else iniciarPoll();
    }
  });

  // ---- Login ----
  $("form-login").addEventListener("submit", function (event) {
    event.preventDefault();
    mostrarErro("login-erro", "");
    var botao = event.target.querySelector(".btn");
    botao.disabled = true;
    auth.signInWithEmailAndPassword($("login-email").value.trim(), $("login-senha").value)
      .catch(function () { mostrarErro("login-erro", "E-mail ou senha incorretos."); })
      .finally(function () { botao.disabled = false; });
  });

  $("botao-google").addEventListener("click", function () {
    mostrarErro("login-erro", "");
    auth.signInWithPopup(new firebase.auth.GoogleAuthProvider()).catch(function (error) {
      if (error && error.code === "auth/popup-closed-by-user") return;
      var code = (error && error.code) || "unknown";
      if (window.console) console.warn("Login com Google falhou:", code, error && error.message);
      track("auth_error", { method: "google", code: code });
      mostrarErro("login-erro", "Não deu para entrar com o Google agora.");
    });
  });

  // ---- Demais botões ----
  document.querySelectorAll(".ciclo button").forEach(function (botao) {
    botao.addEventListener("click", function () {
      cicloEscolhido = botao.dataset.ciclo;
      document.querySelectorAll(".ciclo button").forEach(function (outro) {
        outro.setAttribute("aria-pressed", String(outro === botao));
      });
      renderizarPlanos();
    });
  });
  document.querySelectorAll(".metodo").forEach(function (botao) {
    botao.addEventListener("click", function () { selecionarMetodo(botao.dataset.metodo); });
  });
  [
    ["cartao-numero", cartao.mascaraNumero],
    ["cartao-validade", cartao.mascaraValidade],
    ["cartao-cvv", cartao.mascaraCvv],
    ["cartao-cep", cartao.mascaraCep],
    ["cartao-telefone", cartao.mascaraTelefone],
  ].forEach(function (par) {
    var campo = $(par[0]);
    campo.addEventListener("input", function () { campo.value = par[1](campo.value); });
  });
  $("botao-cupom").addEventListener("click", validarCupom);
  $("form-dados").addEventListener("submit", function (event) {
    event.preventDefault();
    pagar();
  });
  $("botao-voltar-planos").addEventListener("click", function () {
    iniciar();
  });
  $("botao-copiar").addEventListener("click", copiarPix);
  // Re-POST /subscriptions: se a cobrança sumiu na Asaas, o backend cancela a
  // assinatura velha e emite outra com o valor (e cupom) atuais.
  $("botao-regerar").addEventListener("click", function () {
    if (modoTroca() && planoEscolhido) {
      trocarPlano(planoEscolhido.plano);
      return;
    }
    mostrar("dados");
    pagar();
  });
  $("botao-tentar-novamente").addEventListener("click", iniciar);
  ["sucesso", "assinante"].forEach(function (estado) {
    ["ios-store", "android-store"].forEach(function (loja) {
      $(estado + "-" + loja).addEventListener("click", function () {
        track("store_click", { store: loja === "ios-store" ? "ios" : "android", origem: estado });
      });
    });
  });

  if (loginPorLink) entrarComLink(loginPorLink);

  auth.onAuthStateChanged(function (user) {
    pararPoll();
    identify(user);
    if (redimindoLink) return;
    if (user) iniciar();
    else mostrar("login");
  });
})();
