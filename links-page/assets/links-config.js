// Produção (links.saqz.app): o "Vou" do atleta entra e responde no navegador (assets/presenca.js).
// App web "Saqz Web" do projeto Firebase saquz-app, o mesmo do /comecar/ da landing; a chave web é pública por
// natureza (vai para todo navegador) e o acesso real depende do token da conta.
// authDomain é saqz.app, como no /comecar/: o nginx da landing leva /__/auth/ ao Firebase (nginx-landing.conf), e
// links.saqz.app é o mesmo site (saqz.app), então a janela do Google devolve a sessão também no Safari do iPhone.
// Para testar fora de produção, sirva outro arquivo neste caminho (links-page/README.md, seção "Vou na web").
window.SAQZ_LINKS_CONFIG = {
  apiKey: "AIzaSyC1wV54ox6S6Mp81STbUMLXBxtH0GCYH-A",
  authDomain: "saqz.app",
  projectId: "saquz-app",
  appId: "1:641280788616:web:6da100b9e2a884304bb73d",
  apiBaseUrl: "https://api.saqz.app",
};
