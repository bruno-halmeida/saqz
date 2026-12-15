// Contagem própria sem cookie, vídeo do topo e barra do botão no celular.
(function () {
  'use strict';

  // Soma por anúncio, lida no log do servidor: sem cookie, sem identificador de pessoa e sem o fbclid.
  var anuncio = new URLSearchParams(window.location.search).get('utm_content');
  if (!anuncio || !/^[A-Za-z0-9._-]{1,60}$/.test(anuncio)) anuncio = 'direto';
  var contados = {};
  function conta(evento) {
    if (contados[evento]) return;
    contados[evento] = true;
    if (!window.fetch) return;
    window.fetch('/assets/m.json?e=' + evento + '&a=' + encodeURIComponent(anuncio), {
      keepalive: true,
      referrerPolicy: 'no-referrer',
      credentials: 'omit',
      cache: 'no-store',
    }).catch(function () {});
  }

  var segundos = 0;
  var relogio = window.setInterval(function () {
    if (document.visibilityState !== 'visible') return;
    segundos += 1;
    if (segundos < 10) return;
    window.clearInterval(relogio);
    conta('10s');
  }, 1000);

  function olhaRolagem() {
    if (window.scrollY + window.innerHeight < document.documentElement.scrollHeight / 2) return;
    window.removeEventListener('scroll', olhaRolagem);
    conta('metade');
  }
  window.addEventListener('scroll', olhaRolagem, { passive: true });

  document.addEventListener('click', function (evento) {
    var alvo = evento.target;
    if (alvo.closest && alvo.closest('[data-saqz-choice]')) conta('aviso');
  });

  // A promessa acompanha o anúncio. O destino e o texto de criação do grupo são sempre os mesmos.
  var campanhaVideo = {
    titulo: ['Marque o jogo.', 'Veja quem vai.'],
    texto: 'A galera responde no WhatsApp. O Saqz organiza a fila de espera e você marca quem pagou.',
  };
  var campanhas = {
    'f-lista-espera': {
      titulo: ['Jogo cheio?', 'Fila de espera.'],
      texto: 'O Saqz mostra quem vai jogar e quem está na espera. Se alguém sair, a vaga passa para o próximo da fila.',
    },
    'v1-editor': campanhaVideo,
    'v1-designer': campanhaVideo,
    'a-cobrar': {
      titulo: ['Pare de cobrar', 'um por um.'],
      texto: 'Registre mensalidades e diárias do seu vôlei. O caixa do Saqz mostra quem pagou e quem ainda precisa acertar.',
    },
    'c-antes-depois': {
      titulo: ['Chega de copiar', 'lista de vôlei.'],
      texto: 'Cada um confirma pelo link no WhatsApp e você vê na hora quem vai e quem está na espera.',
    },
    'b-quem-vai': {
      titulo: ['Quem vai jogar?', 'Veja na lista.'],
      texto: 'O Saqz manda a lista no WhatsApp do grupo, organiza as confirmações e cuida da fila de espera.',
    },
  };
  if (Object.prototype.hasOwnProperty.call(campanhas, anuncio)) {
    var campanha = campanhas[anuncio];
    document.querySelectorAll('h1 span').forEach(function (linha, i) {
      linha.textContent = campanha.titulo[i];
    });
    document.querySelector('.lead').textContent = campanha.texto;
    if (anuncio === 'a-cobrar') document.querySelector('.stories').prepend(document.getElementById('prova-isa'));
  }

  var menu = document.getElementById('menu');
  var alternar = document.querySelector('.menu-toggle');
  function abrirMenu(aberto) {
    menu.classList.toggle('open', aberto);
    alternar.setAttribute('aria-expanded', String(aberto));
  }
  alternar.hidden = false;
  alternar.addEventListener('click', function () { abrirMenu(!menu.classList.contains('open')); });
  document.addEventListener('click', function (evento) {
    if (menu.classList.contains('open') && !alternar.contains(evento.target)) abrirMenu(false);
  });
  document.addEventListener('keydown', function (evento) {
    if (evento.key === 'Escape' && menu.classList.contains('open')) {
      abrirMenu(false);
      alternar.focus();
    }
  });

  // O link abre o MP4 diretamente se o navegador não suporta o diálogo.
  var janela = document.getElementById('video');
  var video = janela.querySelector('video');
  if (janela.showModal) {
    var assistir = document.querySelector('.watch');
    assistir.setAttribute('aria-haspopup', 'dialog');
    assistir.addEventListener('click', function (evento) {
      if (evento.metaKey || evento.ctrlKey || evento.shiftKey || evento.altKey) return;
      evento.preventDefault();
      janela.showModal();
      video.play().catch(function () { /* Os controles nativos continuam disponíveis. */ });
    });
    janela.addEventListener('close', function () { video.pause(); });
    janela.addEventListener('click', function (evento) {
      if (evento.target === janela) janela.close();
    });
    video.addEventListener('playing', function () { conta('video'); });
    video.addEventListener('ended', function () { conta('video-fim'); });
  }

  // Exemplo local: escolher uma resposta nunca registra presença em um jogo real.
  var demo = document.getElementById('painel');
  var status = demo.querySelector('[role="status"]');
  demo.querySelector('.responses').hidden = false;
  status.textContent = 'Toque em “Vou” para testar a lista';
  var respostas = demo.querySelectorAll('button');
  respostas.forEach(function (botao) {
    botao.addEventListener('click', function () {
      respostas.forEach(function (opcao) {
        opcao.setAttribute('aria-pressed', String(opcao === botao));
      });
      var vai = botao.value === 'sim';
      demo.querySelector('progress').value = vai ? 12 : 11;
      demo.querySelector('.faces span').textContent = vai ? '+9' : '+8';
      document.getElementById('demo-total').textContent = (vai ? 12 : 11) + ' de 12 confirmados';
      status.textContent = vai ? 'Lista fechada! Você pegou a última vaga.' : 'Você não vai. Ainda resta uma vaga.';
    });
  });

  // Barra do botão: só aparece quando nenhum botão grande está na tela.
  var barra = document.querySelector('.barra-cta');
  if (barra && 'IntersectionObserver' in window) {
    var naTela = [];
    var observador = new IntersectionObserver(function (itens) {
      itens.forEach(function (item) {
        var posicao = naTela.indexOf(item.target);
        if (item.isIntersecting && posicao < 0) naTela.push(item.target);
        if (!item.isIntersecting && posicao >= 0) naTela.splice(posicao, 1);
      });
      barra.classList.toggle('is-on', naTela.length === 0);
    });
    document.querySelectorAll('main a.primary').forEach(function (botao) { observador.observe(botao); });
  }
})();
