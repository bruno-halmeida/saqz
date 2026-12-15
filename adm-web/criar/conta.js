// Conta e gravação do onboarding da web (saqz.app/criar/), sem DOM: a página liga os botões e mostra os avisos.
// Depois do login, PUT /api/session informa se falta o celular. Só nesse caso usamos PATCH /api/session/profile.
// Em seguida aplicamos o cupom, se houver, e gravamos grupo e jogo juntos em POST /api/onboarding/group-and-game.
// Nada vai para o banco antes do login. A gravação repete o mesmo draftId: erro ou repetição nunca criam dois grupos.
// O login é com o Google, a Apple (o mesmo projeto Firebase do app) ou e-mail e senha.
// criarEntrada é o mesmo login sem a gravação: quem volta sem sessão à Lista no grupo e ao Pronto (/criar/lista/).
(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  else root.SaqzConta = api;
})(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  /** Navegadores embutidos (Instagram, Facebook, TikTok e WebViews do Android): o Google recusa o login ali (disallowed_useragent). */
  function navegadorInterno(userAgent) {
    return /FBAN|FBAV|FB_IAB|FB4A|FBIOS|Instagram|Line\/|musical_ly|BytedanceWebview|TikTok|Snapchat|LinkedInApp|; wv\)/i.test(String(userAgent || ""));
  }

  // A janela do Google não abriu (bloqueada ou sem suporte): a página vai e volta pelo redirecionamento. O authDomain
  // é o próprio saqz.app (/__/auth/ pelo nginx), então a volta é first-party também no Safari do iPhone.
  var JANELA_FALHOU = ["auth/popup-blocked", "auth/operation-not-supported-in-this-environment"];
  var JANELA_FECHADA = ["auth/popup-closed-by-user", "auth/cancelled-popup-request", "auth/user-cancelled"];
  var MARCA_REDIRECT = "saqz-criar-google";
  // A ida ao Google que sai da Lista no grupo (entrar de novo) tem marca própria: a volta não grava nada no /criar/.
  var MARCA_ENTRADA = "saqz-lista-google";

  function erroDeLogin(codigo) {
    if (codigo === "auth/email-already-in-use" || codigo === "auth/account-exists-with-different-credential") return "EMAIL_JA_EXISTE";
    if (codigo === "auth/invalid-email") return "EMAIL_INVALIDO";
    if (codigo === "auth/weak-password") return "SENHA_FRACA";
    if (codigo === "auth/too-many-requests") return "MUITAS_TENTATIVAS";
    if (codigo === "auth/network-request-failed") return "REDE";
    return "EMAIL_SENHA";
  }

  function tentar(chamada) {
    try { return Promise.resolve(chamada()); } catch (erro) { return Promise.reject(erro); }
  }

  // Uma coisa por vez. O trabalho começa na hora (sem esperar um tick): a janela do Google só abre se o
  // signInWithPopup sair no mesmo toque, senão o Safari bloqueia.
  function umPorVez() {
    var emAndamento = false;
    function exclusivo(trabalho) {
      if (emAndamento) return Promise.resolve();
      emAndamento = true;
      var andamento;
      try { andamento = Promise.resolve(trabalho()); } catch (erro) { andamento = Promise.reject(erro); }
      return andamento.then(function () { emAndamento = false; }, function () { emAndamento = false; });
    }
    exclusivo.ocupado = function () { return emAndamento; };
    return exclusivo;
  }

  /**
   * Marca da ida ao Google ou à Apple por redirecionamento, no sessionStorage, com o provedor ("google" ou "apple"): só a
   * página que marcou retoma a volta, e o erro da volta diz qual provedor falhou.
   */
  function marcador(sessao, marca) {
    return {
      marcar: function (valor) {
        try {
          if (!sessao) return;
          if (valor) sessao.setItem(marca, valor); else sessao.removeItem(marca);
        } catch (ignorado) {}
      },
      /** O provedor da ida ("google" ou "apple"); "" sem ida marcada. A marca antiga ("1") era só do Google. */
      marcado: function () {
        var valor = null;
        try { valor = sessao && sessao.getItem(marca); } catch (ignorado) {}
        if (!valor) return "";
        return METODOS.indexOf(valor) >= 0 ? valor : "google";
      },
    };
  }
  var METODOS = ["google", "apple"];
  var ERRO_DO_METODO = { google: "GOOGLE", apple: "APPLE" };

  /**
   * O erro de um login por provedor (Google ou Apple). O e-mail já tem conta no Saqz por outro caminho (Firebase com uma
   * conta por e-mail): OUTRA_FORMA, para dizer à pessoa que entre como entrou da primeira vez.
   */
  function erroDoProvedor(metodo, codigo) {
    if (codigo === "auth/account-exists-with-different-credential" || codigo === "auth/credential-already-in-use") return "OUTRA_FORMA";
    return ERRO_DO_METODO[metodo] || "GOOGLE";
  }

  /**
   * Google ou Apple no mesmo toque: a janela e, se ela não abre, o redirecionamento (marcado com o provedor para a volta).
   * `depois(credencial)` segue com a conta; a janela fechada pela pessoa avisa "livre"; o resto vira o erro do provedor.
   */
  function provedorNoToque(c) {
    var provedor = c.provedor;
    return tentar(function () { return c.auth.signInWithPopup(provedor); }).then(c.depois, function (erro) {
      var codigo = (erro && erro.code) || "unknown";
      if (JANELA_FECHADA.indexOf(codigo) >= 0) { c.avisar({ tipo: "livre" }); return; }
      if (JANELA_FALHOU.indexOf(codigo) >= 0 && typeof c.auth.signInWithRedirect === "function") {
        c.marca.marcar(c.metodo);
        return tentar(function () { return c.auth.signInWithRedirect(provedor); }).catch(function (falhou) {
          c.marca.marcar(null);
          c.medir("auth_error", { method: c.metodo, code: (falhou && falhou.code) || "redirect" });
          c.avisar({ tipo: "erro", codigo: erroDoProvedor(c.metodo, falhou && falhou.code) });
        });
      }
      c.medir("auth_error", { method: c.metodo, code: codigo });
      c.avisar({ tipo: "erro", codigo: erroDoProvedor(c.metodo, codigo) });
    });
  }

  /** Volta do redirecionamento: a credencial vai para `depois(credencial, metodo)`; sem conta (cancelou lá) avisa "livre". */
  function voltaDoProvedor(c) {
    var metodo = c.marca.marcado() || "google";
    c.avisar({ tipo: "entrando", metodo: metodo });
    return tentar(function () { return c.auth.getRedirectResult(); }).then(function (credencial) {
      c.marca.marcar(null);
      if (!credencial || !credencial.user) { c.avisar({ tipo: "livre" }); return; }
      return c.depois(credencial, metodo);
    }, function (erro) {
      c.marca.marcar(null);
      c.medir("auth_error", { method: metodo, code: (erro && erro.code) || "redirect" });
      c.avisar({ tipo: "erro", codigo: erroDoProvedor(metodo, erro && erro.code) });
    });
  }

  /** Conta da Apple com "Ocultar meu e-mail": o endereço do relay não diz nada à pessoa; mostra o nome. */
  function emailOcultoDaApple(email) { return /@privaterelay\.appleid\.com$/i.test(String(email || "")); }
  /** Como a conta aparece na tela ("Conectado como …"): o e-mail, ou o nome quando o e-mail é o oculto da Apple. */
  function contaVisivel(user) {
    if (!user) return "esta conta";
    if (user.email && !emailOcultoDaApple(user.email)) return user.email;
    return user.displayName || (user.email ? "sua conta da Apple" : "esta conta");
  }
  /** iPhone e iPad (o iPadOS se diz Mac, mas tem toque): ali a Apple vem primeiro. */
  function aparelhoApple(nav) {
    var ua = String((nav && nav.userAgent) || "");
    return /iPhone|iPad|iPod/.test(ua) || (/Macintosh/.test(ua) && Number(nav && nav.maxTouchPoints) > 1);
  }

  function falha(codigo, extra) {
    var erro = new Error(codigo);
    erro.codigo = codigo;
    if (extra) Object.keys(extra).forEach(function (chave) { erro[chave] = extra[chave]; });
    return erro;
  }

  // Mesmo contrato de PhoneNumber.from no servidor. Não corte dígitos de números inválidos.
  function digitosDoTelefone(texto) {
    var bruto = String(texto || "").trim();
    var d = bruto.replace(/\D/g, "");
    if ((bruto.startsWith("+") || d.length === 13) && d.startsWith("55")) return d.slice(2);
    return d;
  }
  function telefoneValido(texto) {
    var bruto = String(texto || "").trim();
    if (!/^(?:\+55)?[\d\s().-]+$/.test(bruto)) return false;
    return /^(?:1[1-9]|[2-9]\d)9\d{8}$/.test(digitosDoTelefone(bruto));
  }
  function formatarTelefone(texto) {
    var bruto = String(texto || "");
    var d = digitosDoTelefone(bruto);
    if (d.length > 11 || (/[^\d\s().-]/.test(bruto) && !telefoneValido(bruto))) return bruto;
    if (!d) return "";
    if (d.length <= 2) return "(" + d;
    return "(" + d.slice(0, 2) + ") " + d.slice(2, 7) + (d.length > 7 ? "-" + d.slice(7) : "");
  }

  /**
   * deps:
   *  auth                   instância do firebase.auth()
   *  provedorGoogle()       new firebase.auth.GoogleAuthProvider()
   *  provedorApple()        new firebase.auth.OAuthProvider("apple.com"), escopos email e name (criarProvedorApple)
   *  apiBaseUrl, fetch
   *  pedido()               corpo de POST /api/onboarding/group-and-game (draftId fixo do rascunho)
   *  cupom()                código do cupom do rascunho ("" sem cupom)
   *  sessao                 sessionStorage (marca da ida ao Google por redirecionamento)
   *  aviso(evento)          { tipo: "entrando" | "telefone" | "salvando" | "salvo" | "erro" | "livre", ... }
   *  track(nome, params)    medição (no-op sem o carregador da landing)
   */
  function criarFluxo(deps) {
    var auth = deps.auth;
    var base = String(deps.apiBaseUrl || "").replace(/\/$/, "");
    var exclusivo = umPorVez();
    var marca = marcador(deps.sessao, MARCA_REDIRECT);
    var tentativa = 0;
    var pendente = null;
    // Conta que nasceu nesta página: a nova tentativa depois de um erro continua sendo "Conta criada".
    var contasNovas = {};

    function avisar(evento) { try { deps.aviso(evento); } catch (ignorado) {} }
    function medir(nome, params) { try { if (deps.track) deps.track(nome, params || {}); } catch (ignorado) {} }

    function chamar(user, caminho, metodo, corpo) {
      return Promise.resolve(user.getIdToken()).then(function (token) {
        var pedido = { method: metodo, headers: { Authorization: "Bearer " + token } };
        if (corpo !== undefined) {
          pedido.headers["Content-Type"] = "application/json";
          pedido.body = JSON.stringify(corpo);
        }
        return deps.fetch(base + caminho, pedido);
      });
    }
    function corpo(resposta) {
      return Promise.resolve().then(function () { return resposta.json(); }).catch(function () { return {}; });
    }

    // Nome digitado no cadastro por e-mail: vai para o perfil do Firebase e o token novo leva o nome ao backend.
    function prepararNome(user, nome) {
      if (!nome || user.displayName === nome) return Promise.resolve();
      return Promise.resolve(user.updateProfile({ displayName: nome })).then(function () { return user.getIdToken(true); });
    }

    function sessao(user) {
      return chamar(user, "/api/session", "PUT", {}).then(function (resposta) {
        if (resposta.ok) return corpo(resposta).then(function (dados) {
          if (!dados || !dados.user) throw falha("FALHA");
          return dados.user;
        });
        return corpo(resposta).then(function (problema) {
          if (resposta.status === 401) throw falha("SESSAO");
          if (problema.code === "ACCOUNT_SUSPENDED") throw falha("SUSPENSA");
          if (problema.code === "VALIDATION_FAILED" && problema.fieldErrors && problema.fieldErrors.displayName) throw falha("NOME_DA_CONTA");
          throw falha("FALHA");
        });
      });
    }

    function precisaTelefone(perfil) {
      return perfil.phoneRequired !== false && !String(perfil.phone || "").trim();
    }

    async function salvarTelefone(user, telefone) {
      var resposta;
      try {
        resposta = await chamar(user, "/api/session/profile", "PATCH", { phone: digitosDoTelefone(telefone) });
      } catch (erro) {
        throw falha("TELEFONE_REDE");
      }
      if (resposta.status === 401) throw falha("SESSAO");
      if (resposta.status === 400 || resposta.status === 422) throw falha("TELEFONE_INVALIDO");
      if (resposta.status === 403) throw falha("SUSPENSA");
      var dados = await corpo(resposta);
      if (!resposta.ok || !dados || !dados.user || precisaTelefone(dados.user)) throw falha("TELEFONE_REDE");
    }

    // Cupom antes do grupo: o CreateGroup aplica ao começar o teste grátis. 400 e 409 chegam antes de existir grupo.
    function cupom(user) {
      var codigo = deps.cupom ? deps.cupom() : "";
      if (!codigo) return Promise.resolve();
      return chamar(user, "/subscriptions/trial/coupon", "POST", { code: codigo }).then(function (resposta) {
        if (resposta.ok) return;
        if (resposta.status === 400) throw falha("CUPOM_INVALIDO");
        if (resposta.status === 409) throw falha("CUPOM_NAO_VALE");
        if (resposta.status === 401) throw falha("SESSAO");
        throw falha("FALHA");
      });
    }

    function grupoEJogo(user) {
      return chamar(user, "/api/onboarding/group-and-game", "POST", deps.pedido()).then(function (resposta) {
        if (resposta.status === 200 || resposta.status === 201) {
          return corpo(resposta).then(function (resultado) {
            if (!resultado || !resultado.group || !resultado.game) throw falha("FALHA");
            return { group: resultado.group, game: resultado.game, criado: resposta.status === 201 };
          });
        }
        return corpo(resposta).then(function (problema) {
          if (resposta.status === 401) throw falha("SESSAO");
          if (problema.code === "GROUP_LIMIT_EXCEEDED" || problema.code === "SUBSCRIPTION_REQUIRED") throw falha("LIMITE");
          if (problema.code === "GAME_AFTER_PLAN_END") throw falha("PLANO_ACABA");
          if (problema.code === "ACCOUNT_SUSPENDED") throw falha("SUSPENSA");
          if (resposta.status === 400 && problema.fieldErrors) throw falha("CAMPOS", { campos: problema.fieldErrors });
          throw falha("FALHA");
        });
      });
    }

    /** Grava com a conta que já entrou. Repetível: o draftId do rascunho não muda entre tentativas. */
    async function gravar(user, opcoes) {
      var minha = ++tentativa;
      var conta = opcoes || {};
      if (conta.contaNova) contasNovas[user.uid] = true;
      function vigente() { return minha === tentativa && auth.currentUser === user; }
      avisar({ tipo: "salvando" });
      try {
        await prepararNome(user, conta.nome);
        if (!vigente()) return;
        var perfil = await sessao(user);
        if (!vigente()) return;
        if (precisaTelefone(perfil)) {
          // A conta já existe. A continuação não pode repetir o login nem consumir o cupom antes do perfil.
          pendente = { user: user, metodo: conta.metodo };
          if (!conta.telefone) { avisar({ tipo: "telefone" }); return; }
          if (!telefoneValido(conta.telefone)) throw falha("TELEFONE_INVALIDO");
          await salvarTelefone(user, conta.telefone);
          if (!vigente()) return;
        }
        pendente = null;
        await cupom(user);
        if (!vigente()) return;
        var resultado = await grupoEJogo(user);
        if (!vigente()) return;
        medir("group_created", { method: conta.metodo || "sessao", replay: !resultado.criado });
        avisar({ tipo: "salvo", resultado: resultado, contaNova: Boolean(conta.contaNova || contasNovas[user.uid]) });
      } catch (erro) {
        if (!vigente()) return;
        var codigo = (erro && erro.codigo) || "FALHA";
        if (codigo === "TELEFONE_INVALIDO" || codigo === "TELEFONE_REDE") {
          avisar({ tipo: "telefone", codigo: codigo });
          return;
        }
        if (codigo === "SESSAO") Promise.resolve().then(function () { return auth.signOut(); }).catch(function () {});
        avisar({ tipo: "erro", codigo: codigo, campos: erro && erro.campos });
      }
    }

    function gravarComProvedor(credencial, metodo) {
      var nova = Boolean(credencial.additionalUserInfo && credencial.additionalUserInfo.isNewUser);
      medir(nova ? "sign_up" : "login", { method: metodo });
      return gravar(credencial.user, { contaNova: nova, metodo: metodo });
    }
    function comProvedor(metodo, criarProvedor) {
      return exclusivo(function () {
        var provedor = criarProvedor();
        avisar({ tipo: "entrando", metodo: metodo });
        medir("signup_start", { method: metodo, mode: "criar" });
        return provedorNoToque({
          auth: auth, provedor: provedor, metodo: metodo, marca: marca, avisar: avisar, medir: medir,
          depois: function (credencial) { return gravarComProvedor(credencial, metodo); },
        });
      });
    }
    function comGoogle() { return comProvedor("google", deps.provedorGoogle); }
    function comApple() { return comProvedor("apple", deps.provedorApple); }

    /** Volta do Google ou da Apple pelo redirecionamento: só grava se a ida saiu desta página (a marca da sessão). */
    function retomarLogin() {
      if (!marca.marcado() || typeof auth.getRedirectResult !== "function") return Promise.resolve(false);
      return exclusivo(function () {
        return voltaDoProvedor({ auth: auth, marca: marca, avisar: avisar, medir: medir, depois: gravarComProvedor });
      }).then(function () { return true; });
    }

    // "Confirme seu e-mail no Saqz", como no app e no /comecar/. Melhor esforço: falha aqui não trava a gravação.
    function pedirConfirmacao(user) {
      try {
        Promise.resolve(user.getIdToken()).then(function (token) {
          return deps.fetch(base + "/api/email-verification/request", { method: "POST", headers: { Authorization: "Bearer " + token } });
        }).catch(function () {});
      } catch (ignorado) {}
    }

    /** Ao entrar, apenas a resposta da sessão decide se é preciso pedir o WhatsApp. */
    function comEmail(modo, nome, email, senha, telefone) {
      return exclusivo(function () {
        var criar = modo === "criar";
        if (criar && !telefoneValido(telefone)) {
          avisar({ tipo: "erro", codigo: "TELEFONE_INVALIDO", login: true });
          return;
        }
        avisar({ tipo: "entrando", metodo: "email" });
        medir("signup_start", { method: "email", mode: criar ? "signup" : "login" });
        var metodo = criar ? "createUserWithEmailAndPassword" : "signInWithEmailAndPassword";
        return tentar(function () { return auth[metodo](email, senha); }).then(function (credencial) {
          medir(criar ? "sign_up" : "login", { method: "email" });
          if (criar) pedirConfirmacao(credencial.user);
          return gravar(credencial.user, { nome: criar ? nome : null, telefone: criar ? telefone : null, contaNova: criar, metodo: "email" });
        }, function (erro) {
          avisar({ tipo: "erro", codigo: erroDeLogin(erro && erro.code), login: true });
        });
      });
    }

    /** Já entrou (voltou da assinatura, do Google ou de outra página do saqz.app): grava com esta conta. */
    function comContaAtual(telefone) {
      return exclusivo(function () {
        var user = auth.currentUser;
        if (!user) { avisar({ tipo: "livre" }); return; }
        var continuar = pendente && pendente.user === user;
        return gravar(user, { metodo: continuar ? pendente.metodo : "sessao", telefone: continuar ? telefone : null });
      });
    }

    function sair() {
      tentativa += 1;
      pendente = null;
      return Promise.resolve().then(function () { return auth.signOut(); });
    }

    return {
      comGoogle: comGoogle,
      comApple: comApple,
      retomarLogin: retomarLogin,
      comEmail: comEmail,
      comContaAtual: comContaAtual,
      sair: sair,
      ocupado: exclusivo.ocupado,
    };
  }

  /**
   * Só entrar, sem gravar nada: a volta à Lista no grupo, à espera e ao Pronto sem sessão (/criar/lista/). O mesmo login
   * do criarFluxo: o Google e a Apple no mesmo toque (a janela e, se ela não abre, o redirecionamento, com a marca própria
   * desta página) e o e-mail e senha de quem já tem conta. Quem segue com a conta é a página, pelo evento "entrou".
   *
   * deps: auth, provedorGoogle(), provedorApple(), sessao (sessionStorage), track(nome, params) e
   *  aviso(evento)  { tipo: "entrando" | "livre" | "entrou" (user, metodo) | "erro" (codigo; login: erro do e-mail e senha) }
   */
  function criarEntrada(deps) {
    var auth = deps.auth;
    var exclusivo = umPorVez();
    var marca = marcador(deps.sessao, MARCA_ENTRADA);

    function avisar(evento) { try { deps.aviso(evento); } catch (ignorado) {} }
    function medir(nome, params) { try { if (deps.track) deps.track(nome, params || {}); } catch (ignorado) {} }
    function entrou(metodo) {
      return function (credencial) {
        var nova = Boolean(credencial.additionalUserInfo && credencial.additionalUserInfo.isNewUser);
        medir(nova ? "sign_up" : "login", { method: metodo });
        avisar({ tipo: "entrou", user: credencial.user, metodo: metodo });
      };
    }

    function comProvedor(metodo, criarProvedor) {
      return exclusivo(function () {
        var provedor = criarProvedor();
        avisar({ tipo: "entrando", metodo: metodo });
        return provedorNoToque({ auth: auth, provedor: provedor, metodo: metodo, marca: marca, avisar: avisar, medir: medir, depois: entrou(metodo) });
      });
    }
    function comGoogle() { return comProvedor("google", deps.provedorGoogle); }
    function comApple() { return comProvedor("apple", deps.provedorApple); }

    function retomarLogin() {
      if (!marca.marcado() || typeof auth.getRedirectResult !== "function") return Promise.resolve(false);
      return exclusivo(function () {
        return voltaDoProvedor({
          auth: auth, marca: marca, avisar: avisar, medir: medir,
          depois: function (credencial, metodo) { return entrou(metodo)(credencial); },
        });
      }).then(function () { return true; });
    }

    function comEmail(email, senha) {
      return exclusivo(function () {
        avisar({ tipo: "entrando", metodo: "email" });
        return tentar(function () { return auth.signInWithEmailAndPassword(email, senha); }).then(entrou("email"), function (erro) {
          avisar({ tipo: "erro", codigo: erroDeLogin(erro && erro.code), login: true });
        });
      });
    }

    return {
      comGoogle: comGoogle,
      comApple: comApple,
      retomarLogin: retomarLogin,
      comEmail: comEmail,
      sair: function () { return tentar(function () { return auth.signOut(); }); },
      ocupado: exclusivo.ocupado,
    };
  }

  /**
   * O provedor da Apple no Firebase (o mesmo projeto do app, saquz-app): com e-mail e nome, e a tela da Apple em português.
   * No app o login é nativo e a credencial vai ao Firebase; aqui é o fluxo web do Firebase, que cai na mesma conta (o
   * mesmo "sub" da Apple no Team) quando o Services ID da web está no Team do app.
   */
  function criarProvedorApple(firebase) {
    var provedor = new firebase.auth.OAuthProvider("apple.com");
    provedor.addScope("email");
    provedor.addScope("name");
    provedor.setCustomParameters({ locale: "pt_BR" });
    return provedor;
  }

  return {
    criarFluxo: criarFluxo,
    criarEntrada: criarEntrada,
    criarProvedorApple: criarProvedorApple,
    digitosDoTelefone: digitosDoTelefone,
    telefoneValido: telefoneValido,
    formatarTelefone: formatarTelefone,
    contaVisivel: contaVisivel,
    emailOcultoDaApple: emailOcultoDaApple,
    aparelhoApple: aparelhoApple,
    erroDoProvedor: erroDoProvedor,
    navegadorInterno: navegadorInterno,
    erroDeLogin: erroDeLogin,
    MARCA_REDIRECT: MARCA_REDIRECT,
    MARCA_ENTRADA: MARCA_ENTRADA,
  };
});
