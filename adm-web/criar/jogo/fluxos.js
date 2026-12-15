// Página do jogo (saqz.app/criar/jogo/): os dois fluxos, sem DOM. Cada um guarda um `estado` simples e chama
// deps.pintar(estado) a cada mudança; a página só desenha o que o estado diz (jogo.js) e os testes leem o estado.
//
// Convidado (?convidado=): resolve o link, lê o jogo e a presença do anfitrião, e só grava quando a pessoa toca em
//   "Adicionar à lista de espera" (POST .../attendance/guests, com o mesmo requestId em toda repetição do mesmo pedido).
// Acerto (?acerto=): resolve o link, lê as cobranças em aberto do jogo ou do mês e só gera Pix ou cartão quando a pessoa
//   escolhe. Abrir o link nunca cria código nem cobra.
//
// deps comuns: api(metodo, caminho, corpo) → Promise<{ status, ok, dados }> (nunca rejeita), pedidos (criarPedidos),
//   agora() → ms, pintar(estado), sessaoExpirou() (401 que a renovação do token não resolveu).
(function (root, factory) {
  if (typeof module === "object" && module.exports) module.exports = factory(require("./logica.js"));
  else root.SaqzJogoFluxos = factory(root.SaqzJogo);
})(typeof self !== "undefined" ? self : this, function (L) {
  "use strict";

  var CONSULTA_MS = 4000;
  // 15 minutos de espera sozinha, como no app; "Já paguei, conferir" e voltar à aba conferem de novo.
  var CONSULTAS_MAXIMAS = 225;
  var PENDENTE_MS = 3000;
  var PENDENTE_MAXIMO = 4;
  // Código ainda sendo criado pelo servidor (PENDING sem Pix e sem link): consulta o mesmo código, poucas vezes.
  var PREPARO_MS = 2000;
  var PREPAROS_MAXIMOS = 15;

  function copia(origem) {
    var saida = {};
    Object.keys(origem).forEach(function (chave) { saida[chave] = origem[chave]; });
    return saida;
  }
  function agendarPadrao(funcao, ms) {
    var id = setTimeout(funcao, ms);
    return function () { clearTimeout(id); };
  }

  // =====================================================================================================================
  // Convidado
  // =====================================================================================================================
  /**
   * estado.tela: "carregando" | "erro" | "sem-resposta" | "formulario" | "sucesso".
   * deps: api, codigo (o do link), pedidos, agora, pintar, sessaoExpirou.
   */
  function criarConvidado(deps) {
    var geracao = 0;
    var enviando = false;
    var alvo = null;
    var estado = {
      tela: "carregando",
      erro: null,
      grupo: "", quando: "", local: "", taxa: null,
      posicoes: [],
      enviando: false,
      campos: { nome: "", posicao: "" },
      aviso: null,
      convidado: null,
      mensagem: "",
    };
    var jogoAtual = null;

    function mudar(parcial) {
      Object.keys(parcial).forEach(function (chave) { estado[chave] = parcial[chave]; });
      try { deps.pintar(estado); } catch (ignorado) {}
    }
    function erro(tipo, acao, extra) {
      var m = L.mensagemDoConvidado(tipo, extra);
      mudar({
        tela: "erro", enviando: false, aviso: null,
        erro: { tipo: tipo, titulo: m.titulo, texto: m.texto, tentar: m.tentar, trocar: m.trocar, acao: acao || "iniciar" },
      });
    }

    /** Link → jogo → presença do anfitrião. Os acessos por rede começam aqui, nunca antes do login. */
    function iniciar() {
      var minha = ++geracao;
      mudar({ tela: "carregando", erro: null, aviso: null });
      return deps.api("POST", "/api/attendance-links/resolve", { code: deps.codigo }).then(function (r) {
        if (minha !== geracao) return null;
        var res = L.resultadoDaResolucao(r.status, r.dados);
        if (res.tipo === "erro" && res.erro === "SESSAO") { deps.sessaoExpirou(); return null; }
        if (res.tipo !== "ok") { erro(res.erro, "iniciar", res); return null; }
        alvo = { groupId: res.groupId, gameId: res.gameId };
        return carregar(minha);
      });
    }
    /** "Já respondi, verificar de novo": relê o jogo e a presença, sem gastar outra tentativa do código. */
    function verificar() {
      if (!alvo) return iniciar();
      var minha = ++geracao;
      mudar({ tela: "carregando", erro: null, aviso: null });
      return carregar(minha);
    }
    function carregar(minha) {
      var rota = "/api/groups/" + alvo.groupId + "/games/" + alvo.gameId;
      return Promise.all([
        deps.api("GET", rota),
        deps.api("GET", rota + "/attendance"),
        deps.api("GET", "/api/groups/" + alvo.groupId),
      ]).then(function (r) {
        if (minha !== geracao) return;
        var jogoR = r[0];
        var presencaR = r[1];
        var grupoR = r[2];
        var falha = !jogoR.ok ? jogoR : !presencaR.ok ? presencaR : null;
        if (falha) {
          var c = L.classificar(falha.status, falha.dados);
          if (c.tipo === "SESSAO") { deps.sessaoExpirou(); return; }
          if (c.tipo === "NAO_ACHOU" || c.tipo === "PROIBIDO") { erro("FORA", "iniciar"); return; }
          erro(c.tipo, "verificar", c);
          return;
        }
        var jogo = jogoR.dados;
        var presenca = presencaR.dados;
        if (!jogo || typeof jogo !== "object" || !presenca || typeof presenca !== "object") { erro("OUTRO", "verificar"); return; }
        var fechado = L.motivoDoJogoFechado(jogo, deps.agora());
        if (fechado) { erro(fechado, "verificar"); return; }
        jogoAtual = jogo;
        var nomeDoGrupo = grupoR.ok && grupoR.dados && typeof grupoR.dados.name === "string" && grupoR.dados.name.trim()
          ? grupoR.dados.name.trim()
          : (typeof jogo.title === "string" ? jogo.title.trim() : "");
        mudar({
          tela: L.anfitriaoPodeChamar(presenca) ? "formulario" : "sem-resposta",
          erro: null, aviso: null, enviando: false, convidado: null, mensagem: "",
          grupo: nomeDoGrupo,
          quando: L.quando(jogo.localDate, jogo.localTime),
          local: L.nomeDoLocal(jogo),
          taxa: L.taxaDoConvidado(jogo),
          posicoes: L.posicoesDoJogo(presenca),
          campos: { nome: "", posicao: "" },
        });
      });
    }

    /** Um toque, um convidado: o requestId é o mesmo em toda repetição do mesmo nome e posição neste jogo. */
    function enviar(nomeBruto, posicaoEscolhida) {
      if (enviando || estado.tela !== "formulario" || !alvo) return Promise.resolve();
      var v = L.validarConvidado(nomeBruto, estado.posicoes, posicaoEscolhida);
      if (!v.ok) {
        var campos = { nome: "", posicao: "" };
        campos[v.campo] = v.texto;
        mudar({ campos: campos, aviso: null });
        return Promise.resolve();
      }
      var minha = geracao;
      var chave = L.chaveDoConvidado(alvo.gameId, v.nome, v.posicao);
      var requestId = deps.pedidos.obter(chave);
      var corpo = { requestId: requestId, displayName: v.nome };
      if (v.posicao) corpo.position = v.posicao;
      enviando = true;
      mudar({ enviando: true, aviso: null, campos: { nome: "", posicao: "" } });
      return deps.api("POST", "/api/groups/" + alvo.groupId + "/games/" + alvo.gameId + "/attendance/guests", corpo).then(function (r) {
        enviando = false;
        if (minha !== geracao) return;
        var res = L.resultadoDoConvidado(r.status, r.dados);
        if (res.tipo === "criado") {
          deps.pedidos.esquecer(chave);
          var nome = res.convidado.nome || v.nome;
          mudar({
            tela: "sucesso", enviando: false, aviso: null,
            convidado: { nome: nome, status: res.convidado.status, posicao: L.rotuloDaPosicao(res.convidado.posicao || v.posicao) },
            mensagem: L.mensagemDoConvite({ nome: nome, grupo: estado.grupo, quando: estado.quando, local: estado.local }),
          });
          return;
        }
        if (res.tipo === "anfitriao") { deps.pedidos.esquecer(chave); mudar({ tela: "sem-resposta", enviando: false }); return; }
        if (res.tipo === "fechada") { deps.pedidos.esquecer(chave); erro("FECHADA", "verificar"); return; }
        if (res.tipo === "fora") { erro("FORA", "iniciar"); return; }
        if (res.tipo === "nome" || res.tipo === "posicao") {
          deps.pedidos.esquecer(chave);
          var avisos = { nome: "", posicao: "" };
          if (res.tipo === "posicao") avisos.posicao = "Essa posição não está aberta neste jogo. Escolha outra.";
          else avisos.nome = "Esse nome não foi aceito. Escreva só o nome da pessoa.";
          mudar({ enviando: false, campos: avisos });
          return;
        }
        // Erro geral: sessão vencida sai; o que for passageiro mantém o formulário e o mesmo requestId.
        if (res.erro === "SESSAO") { deps.sessaoExpirou(); return; }
        if (res.erro === "REDE" || res.erro === "INDISPONIVEL" || res.erro === "OUTRO") {
          mudar({
            enviando: false,
            aviso: { tipo: "erro", texto: "Não deu para confirmar se o convidado entrou na lista. Toque em “Adicionar à lista de espera” para tentar de novo: o mesmo pedido é repetido e, se o primeiro chegou, o servidor não cria outro convidado." },
          });
          return;
        }
        erro(res.erro, "verificar", res);
      });
    }
    /** "Adicionar outro convidado": volta ao formulário vazio, com requestId novo por ser outro pedido. */
    function outro() {
      if (estado.tela !== "sucesso") return;
      mudar({ tela: "formulario", convidado: null, mensagem: "", aviso: null, campos: { nome: "", posicao: "" } });
    }
    function encerrar() {
      geracao += 1;
      enviando = false;
    }

    return {
      estado: function () { return copia(estado); },
      iniciar: iniciar,
      verificar: verificar,
      enviar: enviar,
      outro: outro,
      encerrar: encerrar,
      jogo: function () { return jogoAtual; },
    };
  }

  // =====================================================================================================================
  // Acerto
  // =====================================================================================================================
  /**
   * estado.tela: "carregando" | "erro" | "vazio" (nada em aberto) | "inativo" (o grupo não recebe pelo Saqz) | "pagar" | "pago".
   * estado.fase (tela "pagar"): "escolha" | "gerando" | "pendente" | "aguardando" | "expirado".
   * Em "aguardando", estado.codigo.preparando diz que o servidor ainda cria o Pix ou o link do cartão: a página só consulta
   * o mesmo código, nunca pede outro.
   * deps: api, codigo, pedidos, uuid(), agora, agendar(fn, ms) → cancelar, pintar, sessaoExpirou.
   */
  function criarAcerto(deps) {
    var agendar = deps.agendar || agendarPadrao;
    var geracao = 0;
    var ocupado = false;
    var consultando = false;
    var cancelarAgenda = null;
    var voltas = 0;
    var preparos = 0;
    var pendentes = 0;
    var alvo = null;
    var me = null;
    var cobrancas = [];
    var ids = [];
    var avisoDepois = null;
    var estado = {
      tela: "carregando",
      erro: null,
      grupo: "",
      cabecalho: { titulo: "Pagamento", assunto: "" },
      resumo: null,
      recorrencia: null,
      podePagar: false,
      metodos: [],
      metodo: "PIX",
      temCpf: true,
      cpfErro: "",
      fase: "escolha",
      codigo: null,
      pausado: false,
      aviso: null,
      inativo: "",
    };

    function mudar(parcial) {
      Object.keys(parcial).forEach(function (chave) { estado[chave] = parcial[chave]; });
      try { deps.pintar(estado); } catch (ignorado) {}
    }
    function parar() {
      if (cancelarAgenda) cancelarAgenda();
      cancelarAgenda = null;
    }
    function falhar(tipo, acao, extra) {
      parar();
      if (tipo === "SESSAO") { deps.sessaoExpirou(); return; }
      var m = L.mensagemDoAcerto(tipo, extra);
      mudar({
        tela: "erro", fase: "escolha", aviso: null,
        erro: { tipo: tipo, titulo: m.titulo, texto: m.texto, tentar: m.tentar, trocar: m.trocar, acao: acao || "iniciar" },
      });
    }

    function iniciar() {
      var minha = ++geracao;
      parar();
      ocupado = false;
      consultando = false;
      mudar({ tela: "carregando", erro: null, aviso: null, fase: "escolha", codigo: null, pausado: false, cpfErro: "" });
      return deps.api("GET", "/api/receivables/settle-links/" + encodeURIComponent(deps.codigo)).then(function (r) {
        if (minha !== geracao) return null;
        var env = L.resultadoDoEnvelope(r.status, r.dados);
        if (env.tipo === "erro") { falhar(env.erro === "NAO_ACHOU" ? "LINK_INVALIDO" : env.erro, "iniciar", env); return null; }
        if (env.tipo !== "ok") { falhar("INDISPONIVEL", "iniciar"); return null; }
        alvo = L.alvoDoAcerto(env.valor);
        if (!alvo) { falhar("LINK_INVALIDO", "iniciar"); return null; }
        return carregarCobrancas(minha);
      });
    }
    /** O topo da página: o que é (título) e o jogo ou o mês (assunto). Com débito automático ativo, o título muda e não se paga. */
    function cabecalhoDe(resumo, recorrencia) {
      var assunto = resumo ? resumo.assunto : (alvo.mes ? "Mensalidade de " + (L.nomeDoMes(alvo.mes) || "este mês") : "");
      if (recorrencia && recorrencia.bloqueia) return { titulo: "Mensalidade no cartão", assunto: assunto };
      if (resumo) return { titulo: resumo.titulo, assunto: assunto };
      return { titulo: alvo.mes ? "Minha mensalidade" : "Meu jogo", assunto: assunto };
    }
    /** As cobranças de quem está logado, no recorte do link. Também serve para atualizar depois de uma mudança. */
    function carregarCobrancas(minha) {
      return deps.api("GET", "/api/receivables/groups/" + alvo.groupId + "/me").then(function (r) {
        if (minha !== geracao) return;
        var env = L.resultadoDoEnvelope(r.status, r.dados);
        if (env.tipo === "erro") { falhar(env.erro === "NAO_ACHOU" ? "LINK_INVALIDO" : env.erro, "carregar", env); return; }
        if (env.tipo !== "ok" || !env.valor || typeof env.valor !== "object") { falhar("INDISPONIVEL", "carregar"); return; }
        me = env.valor;
        var doAlvo = L.cobrancasDoAlvo(me.openCharges, alvo);
        // Cobrança malformada no alvo: o valor não pode ser adivinhado, então a página não cobra nada.
        if (doAlvo === null) { falhar("OUTRO", "carregar"); return; }
        cobrancas = doAlvo;
        ids = cobrancas.map(function (c) { return c.chargeId; }).sort();
        var grupo = typeof me.groupName === "string" ? me.groupName.trim() : "";
        var recorrencia = L.recorrenciaDoAcerto(me, cobrancas, alvo);
        var aviso = avisoDepois;
        avisoDepois = null;
        if (!cobrancas.length) {
          // Mensalidade futura já no débito automático: a recorrência aparece e nada se oferece para pagar.
          parar();
          mudar({
            tela: "vazio", erro: null, aviso: null, resumo: null, grupo: grupo, cabecalho: cabecalhoDe(null, recorrencia), podePagar: false,
            recorrencia: recorrencia && recorrencia.bloqueia ? recorrencia : null, fase: "escolha", codigo: null,
          });
          return;
        }
        var resumo = L.resumoDoAcerto(me, alvo, cobrancas);
        if (me.active !== true) {
          mudar({
            tela: "inativo", erro: null, aviso: null, resumo: resumo, grupo: grupo, cabecalho: cabecalhoDe(resumo, null), podePagar: false, recorrencia: null,
            inativo: "Este grupo não está recebendo pelo Saqz agora. Combine o pagamento direto com o organizador.",
          });
          return;
        }
        var metodos = L.metodosDoAcerto(me);
        var bloqueada = Boolean(recorrencia && recorrencia.bloqueia);
        if (!bloqueada && !metodos.length) {
          mudar({
            tela: "inativo", erro: null, aviso: null, resumo: resumo, grupo: grupo, cabecalho: cabecalhoDe(resumo, null), podePagar: false, recorrencia: null,
            inativo: "Os meios de pagamento deste grupo ainda estão sendo preparados. Tente de novo mais tarde ou fale com o organizador.",
          });
          return;
        }
        mudar({
          tela: "pagar", erro: null, aviso: aviso, fase: "escolha", codigo: null, pausado: false, cpfErro: "",
          resumo: resumo, grupo: grupo, cabecalho: cabecalhoDe(resumo, recorrencia), recorrencia: recorrencia, podePagar: !bloqueada,
          metodos: metodos, metodo: metodos.indexOf(estado.metodo) >= 0 ? estado.metodo : (metodos[0] || "PIX"),
          temCpf: me.hasDocument === true,
        });
      });
    }
    /** "Gerar outro código", CHARGE_NOT_PAYABLE e valor divergente: relê as cobranças antes de oferecer o pagamento de novo. */
    function recarregar(avisoParaDepois) {
      if (!alvo) return iniciar();
      var minha = ++geracao;
      parar();
      ocupado = false;
      consultando = false;
      avisoDepois = avisoParaDepois || null;
      mudar({ tela: "carregando", erro: null, aviso: null, fase: "escolha", codigo: null, pausado: false });
      return carregarCobrancas(minha);
    }

    function escolher(metodo) {
      if (estado.tela !== "pagar" || estado.fase === "gerando" || estado.fase === "pendente" || estado.fase === "aguardando") return;
      if (estado.metodos.indexOf(metodo) < 0) return;
      mudar({ metodo: metodo, aviso: null, cpfErro: "", fase: "escolha", codigo: null });
    }
    /** Desiste de esperar este código e volta à escolha do meio. O mesmo pedido devolve o mesmo código depois. */
    function voltar() {
      if (estado.tela !== "pagar" || estado.fase !== "aguardando") return;
      parar();
      mudar({ fase: "escolha", codigo: null, aviso: null, pausado: false });
    }

    /** Pix: um toque. Cartão: um toque e, só se faltar, o CPF. O CPF nunca fica guardado, nem na tela depois de salvo. */
    function gerar(opcoes) {
      if (ocupado || estado.tela !== "pagar" || !estado.podePagar) return Promise.resolve();
      var minha = geracao;
      var metodo = estado.metodo;
      if (metodo !== "CARD" || estado.temCpf) return criarCodigo(minha, false);
      var digitos = L.digitosDoCpf(opcoes && opcoes.cpf);
      if (!L.cpfValido(digitos)) {
        mudar({ cpfErro: digitos ? "Confira o CPF." : "Digite o seu CPF.", aviso: null });
        return Promise.resolve();
      }
      ocupado = true;
      mudar({ fase: "gerando", aviso: null, cpfErro: "" });
      return deps.api("PUT", "/api/receivables/me/document", { requestId: deps.uuid(), cpf: digitos }).then(function (r) {
        ocupado = false;
        digitos = "";
        if (minha !== geracao) return null;
        var env = L.resultadoDoEnvelope(r.status, r.dados);
        if (env.tipo === "ok" && env.valor && env.valor.hasDocument === true) {
          me.hasDocument = true;
          mudar({ temCpf: true });
          return criarCodigo(minha, false);
        }
        if (env.tipo === "erro" && env.erro === "SESSAO") { deps.sessaoExpirou(); return null; }
        if (env.tipo === "erro" && env.erro === "INVALIDO") { mudar({ fase: "escolha", cpfErro: "Confira o CPF." }); return null; }
        mudar({ fase: "escolha", aviso: { tipo: "erro", texto: "Não deu para guardar o CPF agora. Tente de novo em instantes." } });
        return null;
      });
    }

    function criarCodigo(minha, jaTrocouId) {
      var metodo = estado.metodo;
      var chave = L.chaveDoPagamento(alvo.groupId, metodo, ids);
      var requestId = deps.pedidos.obter(chave);
      ocupado = true;
      mudar({ fase: "gerando", aviso: null });
      var corpo = { method: metodo, chargeIds: ids, requestId: requestId };
      return deps.api("POST", "/api/receivables/groups/" + alvo.groupId + "/payment-codes", corpo).then(function (r) {
        ocupado = false;
        if (minha !== geracao) return null;
        var env = L.resultadoDoEnvelope(r.status, r.dados);
        // A resposta de uma gravação só vale com o mesmo requestId que foi enviado.
        if (env.tipo === "ok" && String((r.dados && r.dados.requestId) || "").toLowerCase() !== requestId.toLowerCase()) env = { tipo: "erro", erro: "INDISPONIVEL" };
        if (env.tipo === "pendente") return aguardarResultado(minha);
        if (env.tipo === "erro") return tratarErro(minha, env.erro, chave, jaTrocouId);
        pendentes = 0;
        var codigo = L.lerCodigo(env.valor, { metodo: metodo, chargeIds: ids });
        if (!codigo) {
          mudar({ fase: "escolha", aviso: { tipo: "erro", texto: "Recebemos uma resposta inesperada do pagamento. Tente de novo em instantes." } });
          return null;
        }
        return codigoRecebido(minha, codigo, chave);
      });
    }
    /** Resultado incerto (202): repete o MESMO pedido algumas vezes; passado disso, a pessoa decide quando tentar de novo. */
    function aguardarResultado(minha) {
      pendentes += 1;
      if (pendentes > PENDENTE_MAXIMO) {
        pendentes = 0;
        mudar({ fase: "escolha", aviso: { tipo: "info", texto: "Ainda estamos confirmando o seu pedido com o banco. Toque de novo para conferir." } });
        return null;
      }
      mudar({ fase: "pendente", aviso: { tipo: "info", texto: "Estamos confirmando o seu pedido com o banco. Aguarde um instante." } });
      parar();
      cancelarAgenda = agendar(function () {
        cancelarAgenda = null;
        if (minha !== geracao || estado.fase !== "pendente") return;
        criarCodigo(minha, false);
      }, PENDENTE_MS);
      return null;
    }
    /** O código criado precisa cobrir exatamente o total que a tela mostra; se não, nada é oferecido e as cobranças são relidas. */
    function valorDiverge(codigo) {
      return !estado.resumo || codigo.centavos !== estado.resumo.totalCentavos;
    }
    function divergiu(chave) {
      deps.pedidos.esquecer(chave);
      return recarregar({ tipo: "erro", texto: "O valor do pagamento mudou. Atualizamos as cobranças: confira o total antes de pagar." });
    }
    function codigoRecebido(minha, codigo, chave) {
      if (codigo.status === "PAID") { confirmar(chave); return null; }
      if (codigo.status !== "PENDING") {
        deps.pedidos.esquecer(chave);
        mudar({ fase: "expirado", codigo: null, aviso: { tipo: "info", texto: "Este código não vale mais: a cobrança mudou ou ele venceu. Gere outro." } });
        return null;
      }
      if (valorDiverge(codigo)) return divergiu(chave);
      voltas = 0;
      preparos = 0;
      mudar({ fase: "aguardando", pausado: false, aviso: null, codigo: dadosDoCodigo(codigo, chave) });
      programarConsulta(minha);
      return null;
    }
    function dadosDoCodigo(codigo, chave) {
      return { id: codigo.id, metodo: codigo.metodo, centavos: codigo.centavos, pix: codigo.pix, cartaoUrl: codigo.cartaoUrl, preparando: codigo.preparando, chave: chave };
    }
    function tratarErro(minha, tipo, chave, jaTrocouId) {
      if (tipo === "SESSAO") { deps.sessaoExpirou(); return null; }
      if (tipo === "CPF") {
        mudar({ fase: "escolha", metodo: "CARD", temCpf: false, cpfErro: "", aviso: { tipo: "info", texto: "Para pagar no cartão, precisamos do seu CPF uma vez." } });
        return null;
      }
      if (tipo === "COBRANCA_MUDOU") {
        deps.pedidos.esquecer(chave);
        return recarregar({ tipo: "info", texto: "A cobrança mudou. Atualizamos o valor: confira o total antes de pagar." });
      }
      if (tipo === "CONFLITO") {
        // O servidor já viu este requestId com outro conteúdo: um id novo, uma vez; depois disso, a pessoa tenta de novo.
        deps.pedidos.esquecer(chave);
        if (!jaTrocouId) return criarCodigo(minha, true);
        mudar({ fase: "escolha", aviso: { tipo: "erro", texto: "Não deu para gerar o pagamento. Tente de novo em instantes." } });
        return null;
      }
      if (tipo === "PIX_NAO_PRONTO") {
        var restantes = estado.metodos.filter(function (m) { return m !== "PIX"; });
        if (restantes.length) {
          mudar({ metodos: restantes, metodo: restantes[0], fase: "escolha", aviso: { tipo: "info", texto: "O Pix deste grupo ainda está sendo preparado. Você pode pagar no cartão." } });
        } else {
          mudar({ tela: "inativo", inativo: "O Pix deste grupo ainda está sendo preparado. Tente de novo mais tarde ou fale com o organizador." });
        }
        return null;
      }
      if (tipo === "DESATIVADO") {
        mudar({ tela: "inativo", inativo: "Este grupo não está recebendo pelo Saqz agora. Combine o pagamento direto com o organizador." });
        return null;
      }
      if (tipo === "REDE" || tipo === "INDISPONIVEL" || tipo === "OUTRO") {
        // O pedido pode ter chegado ao servidor: o requestId fica, e repetir devolve o mesmo código.
        mudar({ fase: "escolha", aviso: { tipo: "erro", texto: "O pagamento não respondeu agora. Tente de novo em instantes." } });
        return null;
      }
      if (tipo === "INVALIDO") {
        mudar({ fase: "escolha", aviso: { tipo: "erro", texto: "Não deu para gerar o pagamento. Recarregue a página e tente de novo." } });
        return null;
      }
      falhar(tipo, "carregar");
      return null;
    }

    // ---------- Espera do pagamento ----------
    // Código ainda sendo criado (sem Pix e sem link): consulta o mesmo codeId, poucas vezes e mais depressa; depois pausa.
    // Código pronto: espera o pagamento por até 15 minutos. Nos dois casos, "conferir" e voltar à aba conferem de novo.
    function programarConsulta(minha) {
      parar();
      var preparando = Boolean(estado.codigo && estado.codigo.preparando);
      if (preparando ? preparos >= PREPAROS_MAXIMOS : voltas >= CONSULTAS_MAXIMAS) { mudar({ pausado: true }); return; }
      cancelarAgenda = agendar(function () {
        cancelarAgenda = null;
        if (minha === geracao) consultar();
      }, preparando ? PREPARO_MS : CONSULTA_MS);
    }
    function confirmar(chave) {
      parar();
      deps.pedidos.esquecer(chave);
      mudar({ tela: "pago", fase: "escolha", codigo: null, aviso: null, pausado: false });
    }
    function consultar() {
      if (estado.fase !== "aguardando" || !estado.codigo || consultando) return Promise.resolve();
      var minha = geracao;
      var atual = estado.codigo;
      consultando = true;
      parar();
      return deps.api("GET", "/api/receivables/payment-codes/" + encodeURIComponent(atual.id)).then(function (r) {
        consultando = false;
        if (minha !== geracao || estado.fase !== "aguardando") return;
        if (atual.preparando) preparos += 1; else voltas += 1;
        var env = L.resultadoDoEnvelope(r.status, r.dados);
        if (env.tipo === "erro" && env.erro === "SESSAO") { deps.sessaoExpirou(); return; }
        if (env.tipo === "erro" && env.erro === "NAO_ACHOU") {
          deps.pedidos.esquecer(atual.chave);
          mudar({ fase: "expirado", codigo: null, aviso: { tipo: "info", texto: "Este código não vale mais. Gere outro." } });
          return;
        }
        if (env.tipo === "ok") {
          var codigo = L.lerCodigo(env.valor, { metodo: atual.metodo, chargeIds: ids });
          if (codigo && codigo.status === "PAID") { confirmar(atual.chave); return; }
          if (codigo && (codigo.status === "EXPIRED" || codigo.status === "CANCELLED")) {
            deps.pedidos.esquecer(atual.chave);
            mudar({ fase: "expirado", codigo: null, aviso: { tipo: "info", texto: "Este código não vale mais: a cobrança mudou ou ele venceu. Gere outro." } });
            return;
          }
          if (codigo && codigo.status === "PENDING") {
            if (valorDiverge(codigo)) { divergiu(atual.chave); return; }
            // O Pix ou o link do cartão ficou pronto: aparece e a espera do pagamento começa.
            if (atual.preparando && !codigo.preparando) { voltas = 0; mudar({ codigo: dadosDoCodigo(codigo, atual.chave), pausado: false }); }
          }
        }
        // Ainda pendente, ou falha passageira de rede: segue esperando (os limites cuidam do fim).
        programarConsulta(minha);
      });
    }
    /** A pessoa voltou à aba ou tocou em "Já paguei, conferir": confere agora e retoma a espera sozinha. */
    function retomar() {
      if (estado.fase !== "aguardando") return Promise.resolve();
      voltas = 0;
      preparos = 0;
      mudar({ pausado: false });
      return consultar();
    }
    function encerrar() {
      geracao += 1;
      ocupado = false;
      consultando = false;
      pendentes = 0;
      parar();
    }

    return {
      estado: function () { return copia(estado); },
      iniciar: iniciar,
      recarregar: recarregar,
      escolher: escolher,
      voltar: voltar,
      gerar: gerar,
      consultar: consultar,
      retomar: retomar,
      encerrar: encerrar,
      alvo: function () { return alvo; },
    };
  }

  return {
    criarConvidado: criarConvidado, criarAcerto: criarAcerto,
    CONSULTA_MS: CONSULTA_MS, CONSULTAS_MAXIMAS: CONSULTAS_MAXIMAS, PREPARO_MS: PREPARO_MS, PREPAROS_MAXIMOS: PREPAROS_MAXIMOS,
  };
});
