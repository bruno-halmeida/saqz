// O "Vou" do atleta na web (onboarding web, fatia 5). O botão da lista no grupo do WhatsApp abre
// links.saqz.app/attendance/<código> (com ?saqz_intent=decline no "Não vou"); no celular e no computador o
// index.html carrega este arquivo e a pessoa termina aqui, sem o app (as mesmas telas, responsivas):
//   1. entra ou cria a conta (Google, Apple ou e-mail e senha, o mesmo Firebase do /comecar/ e do app);
//   2. informa o WhatsApp, se a conta ainda não tem (o Saqz manda o link de confirmação, que não bloqueia nada);
//   3. entra no grupo pelo próprio código do lembrete, que vale como convite;
//   4. a resposta que o link trouxe é gravada sozinha, sem tocar de novo, e a página mostra o jogo.
// Quem já tem conta e telefone pula direto para o passo 3. Grupo com aprovação vira pedido. O cadastro de atleta
// (foto, posição) fica para depois e não aparece aqui; em jogo com posições o backend escolhe a posição.
(function () {
  "use strict";

  var config = window.SAQZ_LINKS_CONFIG || {};
  var link = window.SAQZ_ATTENDANCE || {};
  var CODE = /^[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]$/;
  var STORAGE_KEY = "saqz_presenca";
  var PROVIDER_KEY = "saqz_presenca_login";
  // Depois da resposta gravada a URL ganha esta marca: recarregar a página mostra a resposta, não grava de novo
  // (um "Não vou mais" não vira confirmação no F5). Um toque novo no WhatsApp abre o link sem ela e responde.
  var ANSWERED = "#respondido";
  // Pedido de entrada feito (grupo com aprovação): recarregar mostra o pedido, sem pedir de novo.
  var REQUESTED = "#pedido";
  var WEEKDAYS = ["Domingo", "Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado"];
  var SCREENS = ["screen-loading", "screen-auth", "screen-phone", "screen-result", "screen-message"];
  // Navegadores embutidos (Instagram, Facebook, TikTok e WebViews do Android): o Google recusa o login neles.
  // iPhone e iPad (o iPadOS se diz Mac, mas tem toque): ali a Apple vem primeiro.
  function appleDevice() {
    var ua = (navigator && navigator.userAgent) || "";
    return /iPhone|iPad|iPod/.test(ua) || (/Macintosh/.test(ua) && Number(navigator.maxTouchPoints) > 1);
  }
  var IN_APP = /FBAN|FBAV|FB_IAB|FB4A|FBIOS|Instagram|Line\/|musical_ly|BytedanceWebview|TikTok|Snapchat|LinkedInApp|; wv\)/i;

  var auth = null;
  var mode = "signup";
  var busy = false;
  var run = 0;
  var activeUid = null;
  var session = null;
  var preview = null;
  var target = null;
  var own = null;
  var detail = null;
  var game = null;
  var going = null;
  var waitingApproval = false;
  var pendingAgain = false;
  var rosterOpen = false;
  var changing = false;
  var verifyEmail = false;
  var requestIds = {};
  var retryStep = null;

  function $(id) { return document.getElementById(id); }
  function intent() { return link.decline ? "DECLINE" : "CONFIRM"; }
  // A tela atual vai em data-screen: o CSS decide onde o hero do convite aparece (no celular só na entrada; no
  // computador, ao lado da entrada, do telefone e dos avisos) e monta as duas colunas do computador.
  function screen(id) {
    SCREENS.forEach(function (name) { $(name).hidden = name !== id; });
    $("flow").setAttribute("data-screen", id.replace("screen-", ""));
    try { window.scrollTo(0, 0); } catch (ignored) {}
  }
  function loading(text) {
    $("loading-text").textContent = text;
    screen("screen-loading");
  }
  function notice(id, text) {
    $(id).textContent = text || "";
    $(id).hidden = !text;
  }
  function line(id, text) {
    $(id + "-text").textContent = text || "";
    $(id).hidden = !text;
  }

  // ---- Guardado no navegador: o código e o Vou/Não vou sobrevivem à ida e volta do Google ----
  function remember() {
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify({ code: link.code, decline: Boolean(link.decline), at: Date.now() })); } catch (ignored) {}
  }
  function forget() {
    try { localStorage.removeItem(STORAGE_KEY); } catch (ignored) {}
  }
  function mark(hash) {
    try {
      if (location.hash !== hash) history.replaceState(null, "", location.pathname + location.search + hash);
    } catch (ignored) {}
  }

  // ---- API ----
  // Toda resposta vira { ok, status, code, data }; rede fora e token que não sai viram status 0.
  function call(method, path, body, user) {
    var headers = {};
    if (body !== undefined) headers["Content-Type"] = "application/json";
    return Promise.resolve(user ? user.getIdToken() : null).then(function (token) {
      if (token) headers.Authorization = "Bearer " + token;
      return fetch(String(config.apiBaseUrl || "").replace(/\/$/, "") + path, {
        method: method,
        headers: headers,
        body: body === undefined ? undefined : JSON.stringify(body),
      });
    }).then(function (response) {
      return response.json().catch(function () { return null; }).then(function (data) {
        return { ok: response.ok, status: response.status, code: (data && data.code) || null, data: data };
      });
    }, function () {
      return { ok: false, status: 0, code: null, data: null };
    });
  }
  function gamePath(found) {
    return "/api/groups/" + encodeURIComponent(found.groupId) + "/games/" + encodeURIComponent(found.gameId);
  }
  // Um requestId por resposta: "Tentar de novo" repete o mesmo, e o backend não grava duas vezes.
  function requestId(choice) {
    if (!requestIds[choice]) requestIds[choice] = uuid();
    return requestIds[choice];
  }
  function uuid() {
    var crypto = window.crypto;
    if (crypto && typeof crypto.randomUUID === "function") return crypto.randomUUID();
    var bytes = [];
    for (var i = 0; i < 16; i++) bytes.push(Math.floor(Math.random() * 256));
    if (crypto && crypto.getRandomValues) bytes = Array.prototype.slice.call(crypto.getRandomValues(new Uint8Array(16)));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    var hex = bytes.map(function (value) { return (value + 0x100).toString(16).slice(1); }).join("");
    return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join("-");
  }

  // ---- Datas: "Quinta, 3/12" e "20:00", como no cartão do app ----
  function dayLabel(date) { return WEEKDAYS[date.getDay()] + ", " + date.getDate() + "/" + (date.getMonth() + 1); }
  function two(value) { return (value < 10 ? "0" : "") + value; }
  function gameView() {
    if (game) {
      var parts = /^(\d{4})-(\d{2})-(\d{2})$/.exec(game.localDate || "");
      var time = /^(\d{2}):(\d{2})/.exec(game.localTime || "");
      var venue = game.venue || {};
      return {
        day: parts ? dayLabel(new Date(Number(parts[1]), Number(parts[2]) - 1, Number(parts[3]))) : "",
        time: time ? time[1] + ":" + time[2] : "",
        venue: [venue.name, venue.court].filter(Boolean).join(" · "),
      };
    }
    var next = preview && preview.nextGame;
    var date = next && new Date(next.startsAt);
    if (!date || isNaN(date.getTime())) return null;
    return {
      day: dayLabel(date),
      time: two(date.getHours()) + ":" + two(date.getMinutes()),
      venue: [next.venueName, next.court].filter(Boolean).join(" · "),
    };
  }
  function groupName() {
    if (preview && preview.groupName) return preview.groupName;
    var memberships = (session && session.memberships) || [];
    for (var i = 0; i < memberships.length; i++) {
      if (target && memberships[i].groupId === target.groupId) return memberships[i].groupName;
    }
    return "";
  }

  // ---- Telas ----
  function renderHero() {
    var view = gameView();
    $("hero-kicker").textContent = preview ? "Convite para o grupo" : "Lista do jogo";
    $("hero-group").textContent = preview ? preview.groupName : "Responda no Saqz";
    $("hero-inviter").textContent = preview && preview.inviterName ? preview.inviterName + " convidou você." : "";
    $("hero-inviter").hidden = !(preview && preview.inviterName);
    $("hero-chip-text").textContent = link.decline ? "Você tocou em Não vou" : "Você tocou em Vou";
    line("hero-when", view && view.day ? view.day + (view.time ? " às " + view.time : "") : "");
    line("hero-where", view && view.venue ? view.venue + (preview && preview.city ? " · " + preview.city : "") : "");
  }
  function prepareAuth() {
    $("auth-title").textContent = link.decline ? "Entre para avisar que não vai" : "Entre para garantir sua vaga";
    // Uma frase só: o cadastro é obrigatório só agora, e o que ele traz (resposta em um toque e o histórico).
    $("auth-lead").textContent = "Só na primeira vez e sem baixar nada. Depois, um toque no WhatsApp responde cada lista, " +
      "e seus jogos ficam no seu histórico.";
    if (IN_APP.test((navigator && navigator.userAgent) || "")) {
      // Aqui o Google recusa o login: o e-mail vira o botão principal e o Google fica de reserva.
      $("auth-actions").className = "actions in-app";
      $("email-open").className = "btn btn-primary";
      $("google").className = "btn btn-outline btn-google";
      $("google-hint").textContent = "Neste navegador o Google pode não abrir. Se não abrir, use o e-mail.";
    } else if (appleDevice()) {
      // No iPhone e no iPad a Apple vem primeiro: o ID Apple já está no aparelho (Face ID). O Google segue em contorno.
      $("auth-actions").className = "actions apple-first";
      $("google").className = "btn btn-outline btn-google";
    }
    if (link.openApp) {
      $("open-app").href = link.openApp;
      $("open-app").hidden = false;
      $("message-app").href = link.openApp;
    }
    setMode("signup");
    renderHero();
  }
  function showAuth(message) {
    busy = false;
    enableAuth(true);
    renderHero();
    notice("auth-error", message || "");
    screen("screen-auth");
  }
  // Texto do canvas: a nota aparece antes de saber o resultado. O grupo do onboarding da web nasce sem a prioridade dos
  // mensalistas (o Vou do avulso confirma direto); onde ela está ligada, a tela do resultado diz a verdade (espera).
  function phoneNote() {
    var view = gameView();
    var when = view && view.day ? " de " + view.day.charAt(0).toLowerCase() + view.day.slice(1) : "";
    return link.decline
      ? "Avisamos que você não vai ao jogo" + when + " assim que você continuar."
      : "Sua vaga no jogo" + when + " fica confirmada assim que você continuar.";
  }
  function showPhone() {
    $("phone-name-field").hidden = Boolean(session.user.displayName);
    $("phone-note-text").textContent = phoneNote();
    $("phone-submit").textContent = link.decline ? "Continuar" : "Confirmar minha vaga";
    $("phone-submit").disabled = false;
    notice("phone-error", "");
    screen("screen-phone");
  }
  function message(title, text, retry) {
    $("message-title").textContent = title;
    $("message-text").textContent = text;
    retryStep = retry || null;
    $("message-retry").hidden = !retry;
    $("message-app").hidden = !link.openApp;
    $("message-logout").hidden = !(auth && auth.currentUser);
    screen("screen-message");
  }

  function showResult() {
    var group = groupName();
    var where = group ? "do " + group : "do jogo";
    var status = own && own.status;
    var kind = waitingApproval ? "pending" : status === "DECLINED" ? "out" : status === "WAITLISTED" ? "wait" : "ok";
    var texts = {
      ok: ["Sua vaga está confirmada", "Seu nome já está na lista " + where + ".", "Você vai", "Não vou mais"],
      wait: ["Você está na lista de espera", waitText(where), "Na espera", "Sair da espera"],
      out: ["Resposta registrada", "Você avisou que não vai a este jogo " + where + ".", "Você não vai", "Mudei de ideia, vou"],
      pending: [pendingAgain ? "Pedido ainda em análise" : "Pedido enviado", "Quem organiza o " + (group || "grupo") + " precisa aprovar sua entrada. Assim que aprovarem, toque em " +
        "Já fui aprovado para " + (link.decline ? "avisar que não vai." : "confirmar sua vaga."), "Aguardando aprovação", "Já fui aprovado"],
    }[kind];
    $("result-icon").className = "status-icon " + kind;
    $("result-title").textContent = texts[0];
    $("result-text").textContent = texts[1];
    $("game-badge").textContent = texts[2];
    $("game-badge").className = kind === "out" || kind === "pending" ? "badge off" : "badge";
    $("result-action").textContent = texts[3];
    $("result-action").className = kind === "pending" || kind === "out" ? "btn btn-primary" : "btn btn-outline";
    $("result-action").disabled = changing;
    $("result-note").hidden = kind === "pending";
    // Criar o próprio grupo: só depois da vaga confirmada e para quem ainda não organiza; link no pé, sem botão.
    $("own-group").hidden = kind !== "ok" || organizer();

    var view = gameView();
    $("game-card").hidden = !view;
    $("game-date").textContent = view ? view.day : "";
    line("game-time", view && view.time);
    line("game-venue", view && view.venue);
    var counts = !waitingApproval && detail && typeof detail.capacity === "number";
    $("game-counts").hidden = !counts;
    if (counts) {
      $("count-going").textContent = String(detail.confirmedCount || 0);
      $("count-capacity").textContent = "/" + detail.capacity;
      $("count-waiting").textContent = String(detail.waitlistCount || 0);
      $("count-out").textContent = String(detail.declinedCount || 0);
    }
    renderRoster();
    screen("screen-result");
  }
  function organizer() {
    if (!session) return false;
    if (session.planOwner) return true;
    return (session.memberships || []).some(function (membership) { return membership.role && membership.role !== "ATHLETE"; });
  }
  // Espera nem sempre é jogo cheio: com a prioridade de mensalista, o avulso espera mesmo com vaga sobrando (como no app).
  function waitText(where) {
    var place = own && own.waitlistPosition ? "Você é o " + own.waitlistPosition + "º da espera " + where + "."
      : "Você está na espera " + where + ".";
    var full = detail && typeof detail.capacity === "number" && detail.confirmedCount >= detail.capacity;
    return full ? "As vagas acabaram. " + place : place + " Se ganhar uma vaga, seu nome entra na lista.";
  }
  function renderRoster() {
    var list = $("roster-list");
    var people = (!waitingApproval && going) || [];
    $("roster").hidden = !people.length;
    while (list.firstChild) list.removeChild(list.firstChild);
    var me = own && own.memberId;
    people.slice(0, rosterOpen ? people.length : 4).forEach(function (person) {
      var item = document.createElement("li");
      var avatar = document.createElement("span");
      var name = document.createElement("span");
      avatar.className = "avatar";
      avatar.setAttribute("aria-hidden", "true");
      avatar.textContent = initials(person.displayName);
      name.className = "who";
      name.textContent = person.displayName || "Atleta";
      item.appendChild(avatar);
      item.appendChild(name);
      if (person.guestSeq > 0 && person.hostDisplayName) {
        var host = document.createElement("small");
        host.textContent = "Convidado de " + person.hostDisplayName;
        name.appendChild(host);
      }
      if (me && person.memberId === me && !(person.guestSeq > 0)) {
        var tag = document.createElement("span");
        tag.className = "tag";
        tag.textContent = "Você";
        item.appendChild(tag);
      }
      list.appendChild(item);
    });
    $("roster-more").hidden = people.length <= 4;
    $("roster-more").textContent = rosterOpen ? "Mostrar menos" : "Ver os " + people.length + " que vão";
  }
  function initials(name) {
    var words = String(name || "").trim().split(/\s+/).filter(Boolean);
    var letters = words.length > 1 ? words[0].charAt(0) + words[words.length - 1].charAt(0) : (words[0] || "?").slice(0, 2);
    return letters.toUpperCase();
  }

  // ---- Conta ----
  function continueWith(user, name) {
    var current = ++run;
    activeUid = user.uid;
    loading("Preparando sua conta…");
    var ready = name && user.displayName !== name
      ? Promise.resolve().then(function () { return user.updateProfile({ displayName: name }); }).then(function () { return user.getIdToken(true); })
      : Promise.resolve();
    ready.then(function () { return call("PUT", "/api/session", {}, user); }, function () { return { ok: false, status: 0 }; })
      .then(function (result) {
        if (current !== run) return;
        if (!result.ok || !result.data || !result.data.user) return accountFailed(result, user, name);
        session = result.data;
        if (verifyEmail) requestEmailVerification(user);
        if (session.user.phoneRequired !== false) return showPhone();
        answer(current);
      });
  }
  function accountFailed(result, user, name) {
    if (result.status === 401) return expired();
    if (result.code === "ACCOUNT_SUSPENDED") return message("Esta conta está suspensa", "Fale com o suporte do Saqz para entender o motivo.");
    message("Não deu para preparar sua conta", "Confira a internet e tente de novo.", function () { continueWith(user, name); });
  }
  // Conta criada por e-mail recebe o "Confirme seu e-mail no Saqz", como no app e no /comecar/. Melhor esforço.
  function requestEmailVerification(user) {
    verifyEmail = false;
    call("POST", "/api/email-verification/request", undefined, user);
  }
  function expired() {
    activeUid = null;
    run += 1;
    var done = function () { showAuth("Sua sessão expirou. Entre de novo para continuar."); };
    Promise.resolve().then(function () { return auth.signOut(); }).then(done, done);
  }
  function enableAuth(enabled) {
    ["google", "apple", "email-open", "email-submit", "signup-tab", "login-tab"].forEach(function (id) { $(id).disabled = !enabled; });
  }
  function setMode(next) {
    mode = next;
    $("signup-tab").setAttribute("aria-pressed", String(mode === "signup"));
    $("login-tab").setAttribute("aria-pressed", String(mode === "login"));
    $("name-field").hidden = mode !== "signup";
    $("password-hint").hidden = mode !== "signup";
    $("password").setAttribute("autocomplete", mode === "signup" ? "new-password" : "current-password");
    $("email-submit").textContent = mode === "signup" ? "Criar conta e continuar" : "Entrar e continuar";
    notice("auth-error", "");
  }
  function openEmail() {
    $("email-form").hidden = false;
    $("email-open").hidden = true;
    try { $(mode === "signup" ? "name" : "email").focus(); } catch (ignored) {}
  }
  function emailError(error) {
    var code = error && error.code;
    if (code === "auth/email-already-in-use") return "Este e-mail já tem conta no Saqz. Entre com a sua senha.";
    if (code === "auth/invalid-email") return "Confira o e-mail.";
    if (code === "auth/weak-password") return "Use uma senha com pelo menos 8 caracteres.";
    if (code === "auth/too-many-requests") return "Muitas tentativas. Espere um pouco e tente de novo.";
    if (code === "auth/network-request-failed") return "Sem conexão. Confira a internet e tente de novo.";
    if (/auth\/(wrong-password|user-not-found|invalid-credential|invalid-login-credentials)/.test(code || "")) {
      return "E-mail ou senha não conferem.";
    }
    return "Não deu para entrar agora. Tente de novo.";
  }
  function submitEmail(event) {
    event.preventDefault();
    if (busy) return;
    var name = $("name").value.trim();
    var email = $("email").value.trim();
    var password = $("password").value;
    if (mode === "signup" && name.length < 2) return notice("auth-error", "Informe seu nome.");
    if (!/^[^\s@]+@[^\s@]+$/.test(email)) return notice("auth-error", "Confira o e-mail.");
    if (mode === "signup" && password.length < 8) return notice("auth-error", "A senha precisa de pelo menos 8 caracteres.");
    if (!password) return notice("auth-error", "Informe sua senha.");
    var signup = mode === "signup";
    busy = true;
    enableAuth(false);
    notice("auth-error", "");
    var attempt = signup ? auth.createUserWithEmailAndPassword(email, password) : auth.signInWithEmailAndPassword(email, password);
    attempt.then(function (credential) {
      busy = false;
      enableAuth(true);
      verifyEmail = signup;
      continueWith(credential.user, signup ? name : null);
    }, function (error) {
      busy = false;
      enableAuth(true);
      if (error && error.code === "auth/email-already-in-use") setMode("login");
      notice("auth-error", emailError(error));
    });
  }
  // O provedor do login: o Google ou a Apple (o mesmo projeto Firebase do app; com o Services ID da web no Team do app,
  // quem criou a conta no iPhone com a Apple cai na mesma conta aqui).
  function providerFor(kind) {
    if (kind === "apple") {
      var apple = new firebase.auth.OAuthProvider("apple.com");
      apple.addScope("email");
      apple.addScope("name");
      apple.setCustomParameters({ locale: "pt_BR" });
      return apple;
    }
    var google = new firebase.auth.GoogleAuthProvider();
    google.setCustomParameters({ prompt: "select_account" });
    return google;
  }
  // Qual provedor foi pelo redirecionamento, para o erro da volta falar do provedor certo.
  function rememberProvider(kind) {
    try { if (kind) sessionStorage.setItem(PROVIDER_KEY, kind); else sessionStorage.removeItem(PROVIDER_KEY); } catch (ignored) {}
  }
  function rememberedProvider() {
    try { return sessionStorage.getItem(PROVIDER_KEY) === "apple" ? "apple" : "google"; } catch (ignored) { return "google"; }
  }
  function signInWithGoogle() { signInWith("google"); }
  function signInWithApple() { signInWith("apple"); }
  function signInWith(kind) {
    if (busy) return;
    busy = true;
    enableAuth(false);
    notice("auth-error", "");
    var provider = providerFor(kind);
    // A janela primeiro (vale no Safari do iPhone, onde o redirecionamento do Firebase falha quando o domínio do login
    // não é o da página). Sem janela (bloqueada ou não suportada), o redirecionamento: o código já está guardado.
    auth.signInWithPopup(provider).then(function (credential) {
      busy = false;
      enableAuth(true);
      continueWith(credential.user, null);
    }, function (error) {
      var code = error && error.code;
      if (code === "auth/popup-blocked" || code === "auth/operation-not-supported-in-this-environment") {
        remember();
        rememberProvider(kind);
        return Promise.resolve().then(function () { return auth.signInWithRedirect(provider); }).catch(function (failure) {
          busy = false;
          enableAuth(true);
          rememberProvider(null);
          providerFailed(kind, failure);
        });
      }
      busy = false;
      enableAuth(true);
      if (code === "auth/popup-closed-by-user" || code === "auth/cancelled-popup-request") return;
      providerFailed(kind, error);
    });
  }
  function providerFailed(kind, error) {
    var code = error && error.code;
    if (!code) return;
    var name = kind === "apple" ? "a Apple" : "o Google";
    try { console.warn("Login com " + (kind === "apple" ? "Apple" : "Google") + " falhou:", code); } catch (ignored) {}
    // Uma conta por e-mail no Firebase: o e-mail já entra por outro caminho (outro provedor ou senha).
    if (code === "auth/account-exists-with-different-credential" || code === "auth/credential-already-in-use") {
      return notice("auth-error", "Este e-mail já tem conta no Saqz por outro caminho. Entre como entrou da primeira vez: " +
        "com o Google, com a Apple ou com o e-mail e a senha.");
    }
    notice("auth-error", kind === "google" && IN_APP.test((navigator && navigator.userAgent) || "")
      ? "O Google não abre neste navegador. Use Continuar com e-mail."
      : "Não deu para entrar com " + name + ". Tente de novo ou use o e-mail.");
  }
  function redirectFailed(error) {
    var kind = rememberedProvider();
    rememberProvider(null);
    providerFailed(kind, error);
  }

  // ---- Telefone (mesma máscara do /comecar/: só DDD + número, até 11 dígitos; o +55 só no envio) ----
  function phoneDigits(value) {
    var digits = String(value || "").replace(/\D/g, "");
    if (digits.length > 11 && digits.indexOf("55") === 0) digits = digits.slice(2);
    return digits.slice(0, 11);
  }
  function formatPhone(digits) {
    if (!digits) return "";
    if (digits.length <= 2) return "(" + digits;
    var rest = digits.slice(2);
    var split = digits.length === 11 ? 5 : 4;
    var head = "(" + digits.slice(0, 2) + ") ";
    return rest.length <= split ? head + rest : head + rest.slice(0, split) + "-" + rest.slice(split);
  }
  function caretAfterDigits(formatted, count) {
    if (count <= 0) return formatted ? 1 : 0;
    var seen = 0;
    for (var i = 0; i < formatted.length; i++) {
      if (/\d/.test(formatted.charAt(i)) && ++seen === count) return i + 1;
    }
    return formatted.length;
  }
  function maskPhone(input, event) {
    var raw = input.value;
    var caret = typeof input.selectionStart === "number" ? input.selectionStart : raw.length;
    var allDigits = raw.replace(/\D/g, "");
    var before = raw.slice(0, caret).replace(/\D/g, "").length;
    if (allDigits.length > 11 && allDigits.indexOf("55") === 0) before = Math.max(0, before - 2);
    var digits = phoneDigits(raw);
    if (event && event.inputType === "deleteContentBackward" && digits === input.dataset.phoneDigits && before > 0) {
      digits = digits.slice(0, before - 1) + digits.slice(before);
      before -= 1;
    }
    var formatted = formatPhone(digits);
    input.dataset.phoneDigits = digits;
    if (formatted === raw) return;
    input.value = formatted;
    if (document.activeElement === input && input.setSelectionRange) {
      var position = caretAfterDigits(formatted, Math.min(before, digits.length));
      input.setSelectionRange(position, position);
    }
  }
  function savePhone(event) {
    event.preventDefault();
    var user = auth.currentUser;
    if (!user || !session || $("phone-submit").disabled) return;
    var phone = phoneDigits($("phone").value);
    if (phone.length < 10) return notice("phone-error", "Informe o WhatsApp com DDD, só os números.");
    var body = { phone: phone };
    if (!$("phone-name-field").hidden) {
      var name = $("phone-name").value.trim();
      if (name.length < 2) return notice("phone-error", "Informe seu nome.");
      body.displayName = name;
    }
    var current = run;
    $("phone-submit").disabled = true;
    notice("phone-error", "");
    call("PATCH", "/api/session/profile", body, user).then(function (result) {
      $("phone-submit").disabled = false;
      if (current !== run) return;
      if (result.ok && result.data && result.data.user && result.data.user.phoneRequired === false) {
        session = result.data;
        return answer(current);
      }
      if (result.status === 401) return expired();
      notice("phone-error", result.status === 400
        ? "Confira o número: DDD e os 8 ou 9 dígitos, sem o +55."
        : "Não deu para salvar agora. Confira a internet e tente de novo.");
    });
  }

  // ---- Grupo e resposta ----
  function answer(current) {
    if (location.hash === ANSWERED || location.hash === REQUESTED) return review(current);
    loading(link.decline ? "Avisando que você não vai…" : "Confirmando sua vaga…");
    resolve(current, function (found) { respond(current, found); }, function () { join(current); });
  }
  // Quem já é membro recebe o grupo e o jogo; quem não é cai em `stranger` (o código também vale como convite).
  function resolve(current, member, stranger) {
    call("POST", "/api/attendance-links/resolve", { code: link.code }, auth.currentUser).then(function (result) {
      if (current !== run) return;
      if (result.ok && result.data && result.data.groupId && result.data.gameId) {
        return member({ groupId: result.data.groupId, gameId: result.data.gameId });
      }
      if (result.code === "ATTENDANCE_LINK_INVALID_OR_EXPIRED") {
        return result.data && result.data.reason ? closed(result.data.reason) : stranger();
      }
      failed(result);
    });
  }
  function join(current) {
    call("POST", "/api/invites/redeem", { code: link.code }, auth.currentUser).then(function (result) {
      if (current !== run) return;
      var status = result.ok && result.data && result.data.status;
      if (status === "JOINED") return resolve(current, function (found) { respond(current, found); }, invalid);
      if (status === "PENDING") return pending(result.data.groupId, false);
      if (result.code === "INVITE_INVALID_OR_EXPIRED" || result.code === "INVITE_GROUP_DELETED") return invalid();
      if (result.code === "ATHLETE_LIMIT_EXCEEDED") {
        return message("O grupo não está recebendo atletas agora", "O grupo chegou ao limite de atletas. Fale com quem organiza.");
      }
      failed(result);
    });
  }
  function respond(current, found) {
    var choice = intent();
    target = found;
    call("PUT", gamePath(found) + "/attendance", { requestId: requestId(choice), intent: choice }, auth.currentUser).then(function (result) {
      if (current !== run) return;
      if (result.ok && result.data && result.data.attendance) {
        requestIds[choice] = null;
        answered(current, result.data.attendance, result.data.detail);
        return;
      }
      attendanceFailed(result);
    });
  }
  function answered(current, attendance, summary) {
    own = attendance;
    detail = summary || detail;
    waitingApproval = false;
    mark(ANSWERED);
    forget();
    showResult();
    loadGame(current);
    loadRoster(current);
  }
  // Página recarregada depois da resposta ou do pedido, ou "Já fui aprovado": mostra a resposta sem gravar de novo. Quem
  // entrou no grupo e ainda não respondeu (o pedido acabou de ser aprovado) recebe agora a resposta que o link trouxe.
  // Quem não é do grupo segue com o pedido feito nesta página ou, se não houve pedido (outra conta), entra pelo código.
  function review(current) {
    loading("Abrindo sua resposta…");
    resolve(current, function (found) {
      target = found;
      call("GET", gamePath(found) + "/attendance", undefined, auth.currentUser).then(function (result) {
        if (current !== run) return;
        if (!result.ok || !result.data) return failed(result);
        if (!result.data.ownAttendance) return respond(current, found);
        answered(current, result.data.ownAttendance, result.data);
      });
    }, function () {
      if (location.hash === REQUESTED) return pending(target && target.groupId, true);
      join(current);
    });
  }
  function pending(groupId, again) {
    own = null;
    detail = null;
    going = null;
    waitingApproval = true;
    pendingAgain = Boolean(again);
    target = groupId ? { groupId: groupId } : null;
    mark(REQUESTED);
    forget();
    showResult();
  }
  function change() {
    if (waitingApproval) return review(++run);
    if (!target || !target.gameId || !own || changing) return;
    var choice = own.status === "DECLINED" ? "CONFIRM" : "DECLINE";
    var current = run;
    changing = true;
    $("result-action").disabled = true;
    notice("result-error", "");
    call("PUT", gamePath(target) + "/attendance", { requestId: requestId(choice), intent: choice }, auth.currentUser).then(function (result) {
      changing = false;
      $("result-action").disabled = false;
      if (current !== run) return;
      if (result.ok && result.data && result.data.attendance) {
        requestIds[choice] = null;
        own = result.data.attendance;
        detail = result.data.detail || detail;
        showResult();
        loadRoster(current);
        return;
      }
      if (result.status === 401) return expired();
      notice("result-error", attendanceProblem(result) || "Não deu para mudar sua resposta agora. Tente de novo.");
    });
  }
  function loadGame(current) {
    if (!target || !target.gameId) return;
    call("GET", gamePath(target), undefined, auth.currentUser).then(function (result) {
      if (current !== run || !result.ok || !result.data) return;
      game = result.data;
      if (!$("screen-result").hidden) showResult();
    });
  }
  function loadRoster(current) {
    if (!target || !target.gameId) return;
    call("GET", gamePath(target) + "/attendance/roster", undefined, auth.currentUser).then(function (result) {
      if (current !== run || !result.ok || !result.data) return;
      going = result.data.confirmed || [];
      if (!$("screen-result").hidden) renderRoster();
    });
  }
  function loadPreview() {
    call("POST", "/api/invites/preview", { code: link.code }, null).then(function (result) {
      if (!result.ok || !result.data || !result.data.groupName) return;
      preview = result.data;
      renderHero();
      if (!$("screen-phone").hidden) $("phone-note-text").textContent = phoneNote();
      if (!$("screen-result").hidden) showResult();
    });
  }

  // ---- Avisos ----
  function closed(reason) {
    var texts = {
      GAME_STARTED: ["Este jogo já começou", "A lista fechou quando o jogo começou. O próximo lembrete chega no grupo."],
      GAME_CANCELLED: ["Este jogo foi cancelado", "Quem organiza cancelou o jogo. O próximo lembrete chega no grupo."],
      GAME_UNPUBLISHED: ["Este jogo saiu da lista", "Quem organiza tirou o jogo da lista por enquanto."],
    }[reason];
    if (!texts) return invalid();
    forget();
    message(texts[0], texts[1]);
  }
  function invalid() {
    forget();
    message("Este link não vale mais", "Toque em Vou no lembrete mais recente do grupo ou peça um link novo a quem organiza.");
  }
  function attendanceProblem(result) {
    if (result.code === "SUBSCRIPTION_REQUIRED") return "A lista deste grupo está pausada. Quem organiza precisa reativar o plano do Saqz.";
    if (result.code === "ATTENDANCE_DEADLINE_PASSED" || result.code === "ATTENDANCE_FROZEN") return "A lista deste jogo fechou. Fale com quem organiza.";
    return null;
  }
  function attendanceFailed(result) {
    if (result.status === 401) return expired();
    if (result.code === "SUBSCRIPTION_REQUIRED") {
      return message("A lista deste grupo está pausada", "Quem organiza precisa reativar o plano do Saqz para a lista aceitar confirmações.");
    }
    if (result.code === "ATTENDANCE_DEADLINE_PASSED" || result.code === "ATTENDANCE_FROZEN") {
      return message("A lista deste jogo fechou", "Não dá mais para responder por aqui. Fale com quem organiza.");
    }
    if (result.status === 404) return invalid();
    failed(result);
  }
  function failed(result) {
    if (result.status === 401) return expired();
    if (result.status === 429) {
      var seconds = (result.data && result.data.retryAfterSeconds) || 600;
      return message("Muitas tentativas", "Espere " + Math.max(1, Math.ceil(seconds / 60)) + " min e tente de novo.", again);
    }
    message("Não deu para responder agora", "Confira a internet e tente de novo.", again);
  }
  function again() {
    var user = auth.currentUser;
    if (!user) return showAuth();
    if (!session) return continueWith(user, null);
    answer(++run);
  }

  function bind() {
    $("google").addEventListener("click", signInWithGoogle);
    $("apple").addEventListener("click", signInWithApple);
    $("email-open").addEventListener("click", openEmail);
    $("signup-tab").addEventListener("click", function () { setMode("signup"); });
    $("login-tab").addEventListener("click", function () { setMode("login"); });
    $("email-form").addEventListener("submit", submitEmail);
    $("phone-form").addEventListener("submit", savePhone);
    $("phone").addEventListener("input", function (event) { maskPhone($("phone"), event); });
    $("result-action").addEventListener("click", change);
    $("roster-more").addEventListener("click", function () { rosterOpen = !rosterOpen; renderRoster(); });
    $("message-retry").addEventListener("click", function () { if (retryStep) retryStep(); });
    ["logout", "message-logout"].forEach(function (id) {
      $(id).addEventListener("click", function () {
        activeUid = null;
        run += 1;
        Promise.resolve().then(function () { return auth.signOut(); }).catch(function () {});
      });
    });
  }

  function start() {
    link.started = true;
    if (!CODE.test(link.code || "") || typeof firebase === "undefined" || typeof fetch !== "function") {
      if (typeof link.fallback === "function") link.fallback();
      return;
    }
    remember();
    try {
      firebase.initializeApp({ apiKey: config.apiKey, authDomain: config.authDomain, projectId: config.projectId, appId: config.appId });
      auth = firebase.auth();
      auth.languageCode = "pt-BR";
      if (config.authEmulatorUrl) auth.useEmulator(config.authEmulatorUrl, { disableWarnings: true });
    } catch (error) {
      if (typeof link.fallback === "function") link.fallback();
      return;
    }
    bind();
    $("hero").hidden = false;
    prepareAuth();
    loadPreview();
    // Volta do redirecionamento do Google ou da Apple (só quando a janela não abriu): a sessão chega pelo
    // onAuthStateChanged.
    Promise.resolve().then(function () { return auth.getRedirectResult(); }).then(function () { rememberProvider(null); }, redirectFailed);
    auth.onAuthStateChanged(function (user) {
      if (busy) return;
      if (!user) {
        activeUid = null;
        session = null;
        run += 1;
        return showAuth();
      }
      if (user.uid !== activeUid) continueWith(user, null);
    });
  }

  start();
})();
