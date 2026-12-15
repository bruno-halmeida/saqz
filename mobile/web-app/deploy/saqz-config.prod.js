// Produção: substitui o saqz-config.js de dev no build publicado (deploy-web.sh).
// Firebase saquz-app, app web "Saqz Web" (o mesmo de saqz.app/comecar); a chave web é pública por
// natureza e o acesso real depende do token da conta. A API passa pelo proxy do próprio /gestao/.
window.SAQZ_WEB_CONFIG = {
  environment: "prod",
  apiBaseUrl: window.location.origin + "/gestao/api",
  linksHost: "links.saqz.app",
  appVersion: "web",
  checkoutUrl: "/assinar/?volta=gestao",
  vapidKey: "BPrCPHDK41hJKiduZQvnOg08vPDrzHTMeNbBXJksmuH84lRhFmwzVCwUzzuWY6PK0X2H66DE_IYTyivmSHudFt8", // Chave pública Web Push de saquz-app.
  firebase: {
    messagingSenderId: "641280788616",
    apiKey: "AIzaSyC1wV54ox6S6Mp81STbUMLXBxtH0GCYH-A",
    // O próprio saqz.app (o nginx da landing repassa /__/auth/ para saquz-app.firebaseapp.com): a volta do
    // login com Google fica first-party. Exige https://saqz.app/__/auth/handler entre os URIs de
    // redirecionamento do cliente OAuth web no Google Cloud.
    authDomain: "saqz.app",
    projectId: "saquz-app",
    appId: "1:641280788616:web:6da100b9e2a884304bb73d",
  },
};
