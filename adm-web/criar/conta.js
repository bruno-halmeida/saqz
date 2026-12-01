// Conta e gravação do onboarding da web (saqz.app/criar/), sem DOM: a página liga os botões e mostra os avisos.
// Mesmo caminho do /comecar/ (Firebase Auth com Google ou e-mail e senha, depois PUT /api/session) e, em seguida,
// a gravação de uma vez: (cupom, se houver) POST /subscriptions/trial/coupon → POST /api/onboarding/group-and-game.
// Nada vai para o banco antes do login. A gravação repete o mesmo draftId: erro ou repetição nunca criam dois grupos.
(function (root, factory) {
  var api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  else root.SaqzConta = api;
})(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  /** Navegador de dentro do Instagram e do Facebook: o Google recusa o login ali (disallowed_useragent). */
  function navegadorInterno(userAgent) {
    return /Instagram|FBAN\/|FBAV\/|FB_IAB|FBIOS/.test(String(userAgent || ""));
  }

  // A janela do Google não abriu (bloqueada ou sem suporte): a página vai e volta pelo redirecionamento. O authDomain
  // é o próprio saqz.app (/__/auth/ pelo nginx), então a volta é first-party também no Safari do iPhone.
  var JANELA_FALHOU = ["auth/popup-blocked", "auth/operation-not-supported-in-this-environment"];
  var JANELA_FECHADA = ["auth/popup-closed-by-user", "auth/cancelled-popup-request", "auth/user-cancelled"];
  var MARCA_REDIRECT = "saqz-criar-google";

  function erroDeLogin(codigo) {
    if (codigo === "auth/email-already-in-use" || codigo === "auth/account-exists-with-different-credential") return "EMAIL_JA_EXISTE";
    if (codigo === "auth/invalid-email") return "EMAIL_INVALIDO";
    if (codigo === "auth/weak-password") return "SENHA_FRACA";
    if (codigo === "auth/too-many-requests") return "MUITAS_TENTATIVAS";
    if (codigo === "auth/network-request-failed") return "REDE";
    return "EMAIL_SENHA";
  }

  function falha(codigo, extra) {
    var erro = new Error(codigo);
    erro.codigo = codigo;
    if (extra) Object.keys(extra).forEach(function (chave) { erro[chave] = extra[chave]; });
    return erro;
  }

  /**
   * deps:
   *  auth                   instância do firebase.auth()
   *  provedorGoogle()       new firebase.auth.GoogleAuthProvider()
   *  apiBaseUrl, fetch
   *  pedido()               corpo de POST /api/onboarding/group-and-game (draftId fixo do rascunho)
   *  cupom()                código do cupom do rascunho ("" sem cupom)
   *  sessao                 sessionStorage (marca da ida ao Google por redirecionamento)
   *  aviso(evento)          { tipo: "entrando" | "salvando" | "salvo" | "erro" | "livre", ... }
   *  track(nome, params)    medição (no-op sem o carregador da landing)
   */
  function criarFluxo(deps) {
    var auth = deps.auth;
    var base = String(deps.apiBaseUrl || "").replace(/\/$/, "");
    var emAndamento = false;
    var tentativa = 0;
    // Conta que nasceu nesta página: a nova tentativa depois de um erro continua sendo "Conta criada".
    var contasNovas = {};

    function avisar(evento) { try { deps.aviso(evento); } catch (ignorado) {} }
    function medir(nome, params) { try { if (deps.track) deps.track(nome, params || {}); } catch (ignorado) {} }
    function marcar(valor) {
      try {
        if (!deps.sessao) return;
        if (valor) deps.sessao.setItem(MARCA_REDIRECT, valor); else deps.sessao.removeItem(MARCA_REDIRECT);
      } catch (ignorado) {}
    }
    function marcado() {
      try { return Boolean(deps.sessao && deps.sessao.getItem(MARCA_REDIRECT)); } catch (ignorado) { return false; }
    }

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
        if (resposta.ok) return;
        return corpo(resposta).then(function (problema) {
          if (resposta.status === 401) throw falha("SESSAO");
          if (problema.code === "ACCOUNT_SUSPENDED") throw falha("SUSPENSA");
          if (problema.code === "VALIDATION_FAILED" && problema.fieldErrors && problema.fieldErrors.displayName) throw falha("NOME_DA_CONTA");
          throw falha("FALHA");
        });
      });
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
    function gravar(user, opcoes) {
      var minha = ++tentativa;
      var conta = opcoes || {};
      if (conta.contaNova) contasNovas[user.uid] = true;
      function vigente() { return minha === tentativa && auth.currentUser === user; }
      avisar({ tipo: "salvando" });
      return prepararNome(user, conta.nome)
        .then(function () { return sessao(user); })
        .then(function () { return cupom(user); })
        .then(function () { return grupoEJogo(user); })
        .then(function (resultado) {
          if (!vigente()) return;
          medir("group_created", { method: conta.metodo || "sessao", replay: !resultado.criado });
          avisar({ tipo: "salvo", resultado: resultado, contaNova: Boolean(conta.contaNova || contasNovas[user.uid]) });
        })
        .catch(function (erro) {
          if (!vigente()) return;
          if (erro && erro.codigo === "SESSAO") Promise.resolve().then(function () { return auth.signOut(); }).catch(function () {});
          avisar({ tipo: "erro", codigo: (erro && erro.codigo) || "FALHA", campos: erro && erro.campos });
        });
    }

    // Uma coisa por vez. O trabalho começa na hora (sem esperar um tick): a janela do Google só abre se o
    // signInWithPopup sair no mesmo toque, senão o Safari bloqueia.
    function exclusivo(trabalho) {
      if (emAndamento) return Promise.resolve();
      emAndamento = true;
      var andamento;
      try { andamento = Promise.resolve(trabalho()); } catch (erro) { andamento = Promise.reject(erro); }
      return andamento.then(function () { emAndamento = false; }, function () { emAndamento = false; });
    }
    function tentar(chamada) {
      try { return Promise.resolve(chamada()); } catch (erro) { return Promise.reject(erro); }
    }

    function comGoogle() {
      return exclusivo(function () {
        var provedor = deps.provedorGoogle();
        avisar({ tipo: "entrando", metodo: "google" });
        medir("signup_start", { method: "google", mode: "criar" });
        return tentar(function () { return auth.signInWithPopup(provedor); }).then(function (credencial) {
          var nova = Boolean(credencial.additionalUserInfo && credencial.additionalUserInfo.isNewUser);
          medir(nova ? "sign_up" : "login", { method: "google" });
          return gravar(credencial.user, { contaNova: nova, metodo: "google" });
        }, function (erro) {
          var codigo = (erro && erro.code) || "unknown";
          if (JANELA_FECHADA.indexOf(codigo) >= 0) { avisar({ tipo: "livre" }); return; }
          if (JANELA_FALHOU.indexOf(codigo) >= 0 && typeof auth.signInWithRedirect === "function") {
            marcar("1");
            return tentar(function () { return auth.signInWithRedirect(provedor); }).catch(function (falhou) {
              marcar(null);
              medir("auth_error", { method: "google", code: (falhou && falhou.code) || "redirect" });
              avisar({ tipo: "erro", codigo: "GOOGLE" });
            });
          }
          medir("auth_error", { method: "google", code: codigo });
          avisar({ tipo: "erro", codigo: "GOOGLE" });
        });
      });
    }

    /** Volta do Google pelo redirecionamento: só grava se a ida saiu desta página (a marca da sessão). */
    function retomarGoogle() {
      if (!marcado() || typeof auth.getRedirectResult !== "function") return Promise.resolve(false);
      return exclusivo(function () {
        avisar({ tipo: "entrando", metodo: "google" });
        return tentar(function () { return auth.getRedirectResult(); }).then(function (credencial) {
          marcar(null);
          if (!credencial || !credencial.user) { avisar({ tipo: "livre" }); return; }
          var nova = Boolean(credencial.additionalUserInfo && credencial.additionalUserInfo.isNewUser);
          medir(nova ? "sign_up" : "login", { method: "google" });
          return gravar(credencial.user, { contaNova: nova, metodo: "google" });
        }, function (erro) {
          marcar(null);
          medir("auth_error", { method: "google", code: (erro && erro.code) || "redirect" });
          avisar({ tipo: "erro", codigo: "GOOGLE" });
        });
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

    /** modo "criar" (nome, e-mail e senha) ou "entrar" (e-mail e senha). A página valida os campos antes. */
    function comEmail(modo, nome, email, senha) {
      return exclusivo(function () {
        var criar = modo === "criar";
        avisar({ tipo: "entrando", metodo: "email" });
        medir("signup_start", { method: "email", mode: criar ? "signup" : "login" });
        var metodo = criar ? "createUserWithEmailAndPassword" : "signInWithEmailAndPassword";
        return tentar(function () { return auth[metodo](email, senha); }).then(function (credencial) {
          medir(criar ? "sign_up" : "login", { method: "email" });
          if (criar) pedirConfirmacao(credencial.user);
          return gravar(credencial.user, { nome: criar ? nome : null, contaNova: criar, metodo: "email" });
        }, function (erro) {
          avisar({ tipo: "erro", codigo: erroDeLogin(erro && erro.code), login: true });
        });
      });
    }

    /** Já entrou (voltou da assinatura, do Google ou de outra página do saqz.app): grava com esta conta. */
    function comContaAtual() {
      return exclusivo(function () {
        var user = auth.currentUser;
        if (!user) { avisar({ tipo: "livre" }); return; }
        return gravar(user, { metodo: "sessao" });
      });
    }

    function sair() {
      tentativa += 1;
      return Promise.resolve().then(function () { return auth.signOut(); });
    }

    return {
      comGoogle: comGoogle,
      retomarGoogle: retomarGoogle,
      comEmail: comEmail,
      comContaAtual: comContaAtual,
      sair: sair,
      ocupado: function () { return emAndamento; },
    };
  }

  return { criarFluxo: criarFluxo, navegadorInterno: navegadorInterno, erroDeLogin: erroDeLogin, MARCA_REDIRECT: MARCA_REDIRECT };
});
