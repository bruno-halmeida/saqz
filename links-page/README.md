# Links de produção

Identidade: `app.saqz` nas duas plataformas; Apple Team ID `8JG4JP8VMT`;
domínio `https://links.saqz.app`. iOS Debug e Release usam a associação pública.
Os certificados Android do Play foram configurados em 28/09/2026: chave atual
clássica (`hybrid_classical_cert.der`), pós-quântica (`hybrid_pqc_cert.der`) e
certificado anterior (`deployment_cert.der`). Os dois fingerprints atuais foram
confirmados pelo titular no Play Console. O certificado de debug foi removido.
Ainda é necessário publicar o arquivo e homologar a associação no app instalado
pelo Play.

## Obter e aplicar o certificado do Play

1. Abra o [Google Play Console](https://play.google.com/console/) e selecione Saqz.
2. No menu atual, abra **Protegido com o Google Play → Distribuição na Google
   Play Store → Acessar a Assinatura de Apps do Google Play**. A navegação antiga
   pode mostrar **Testar e lançar → Configuração → Integridade do app →
   Assinatura do app**.
3. Na seção **Chave de assinatura do app** (ou **Certificado da chave de assinatura
   do app**), copie a impressão digital **SHA-256**. Se o console mostrar várias
   chaves que assinam as versões distribuídas, copie o SHA-256 de cada uma.
   Não copie o certificado da chave de upload.
4. Se a assinatura ainda não foi configurada, conclua Play App Signing ao preparar
   o primeiro app bundle na faixa interna. Não substitua por uma chave inventada
   nem pelo `debug.keystore`. O fingerprint é público; nenhuma chave privada é necessária.
5. Na raiz do repositório, execute:

```sh
node links-page/scripts/configure-app-links.cjs --sha256 'COLE_AQUI_O_SHA256_DO_PLAY'
node links-page/scripts/configure-app-links.cjs --check
node --test links-page/tests/*.test.cjs mobile/ios-app/tests/signing-config.test.cjs
```

O script aceita 64 caracteres hexadecimais ou 32 pares separados por `:`.
Para rotação de chave no Play, repita `--sha256` para os certificados que assinam
versões distribuídas. A validação verifica formato, identidade e rejeita o debug
conhecido; a procedência do certificado precisa ser conferida no console.
O script altera somente o arquivo local e não faz deploy.

Cadastre também os fingerprints **SHA-1 e SHA-256 da assinatura do Play** no app
Android `app.saqz` do projeto Firebase de produção. Habilite Google Login e baixe
novamente `google-services.json` para `mobile/android-app/src/prod/`.

Fontes: [assinatura de apps](https://support.google.com/googleplay/android-developer/answer/9842756?hl=pt-BR),
[certificado para App Links](https://developer.android.com/training/app-links/faq),
[Google Sign-in e certificados](https://developers.google.com/android/guides/client-auth).
Navegação atual conferida na ajuda oficial em 27/09/2026.

## Publicação e homologação

O host é servido pelo serviço `links-page` em `compose.server.yaml`, com
`nginx-links.conf`. A landing principal usa outro serviço/workflow. Antes do deploy,
o comando `--check` acima deve terminar com código zero. Copie os arquivos com a
pasta oculta `.well-known`. `scripts` e `tests` são ferramentas locais de validação.

Confirme resposta HTTPS 200, `Content-Type: application/json` e ausência de
redirecionamento em `/.well-known/assetlinks.json` e
`/.well-known/apple-app-site-association`. A associação iOS já contém o ID de
produção; confirme que o prefixo do perfil de distribuição coincide com o Team ID.

Com o app instalado **pela faixa interna do Play**, execute:

```sh
adb shell pm verify-app-links --re-verify app.saqz
adb shell pm get-app-links app.saqz
```

Espere a verificação e confirme `links.saqz.app: verified`. Teste convite,
onboarding e presença a partir de um link real recebido fora do navegador desse
domínio. Repita no iOS pelo TestFlight, com Associated Domains e Sign in with Apple
habilitados no App ID e no perfil. O fallback Android oferece um intent explícito
para `app.saqz`; não substitui a verificação do domínio.

## Sem o app instalado

No celular a página redireciona sozinha, sem clique; os botões ficam de reserva. A exceção é o
link de presença (`/attendance/<código>`), que no celular e no computador responde na própria página (seção
"Vou na web", abaixo) e só cai no caminho antigo (loja ou QR) se o Firebase ou o script não carregarem.

- **Android:** tenta abrir o app pelo `intent://` com o mesmo link. Sem o app, o Chrome
  segue para o Google Play; se o navegador recusar o intent sem toque, a página vai
  para a loja depois de 1,5 s.
- **iPhone:** vai direto para a App Store (o link de presença fica na web). Nenhum link tenta
  o esquema `saqz://` sozinho: com o app, o link universal já abriu direto; quem chega à
  página costuma não ter o app, e o Safari responderia com o alerta de endereço inválido.
  O esquema fica no botão "Já instalei, abrir o app".
- **Código do convite:** `?saqz_invite=` aceita o código curto do grupo (8 caracteres de
  `23456789ABCDEFGHJKMNPQRSTUVWXYZ`, mostrado como `44DF-8SA8`) e o token longo dos links já
  enviados. A página aceita minúsculas e hífen e segue adiante sempre com o código em maiúscula e
  sem hífen (`?saqz_invite=44DF8SA8`); o que não for um dos dois formatos não é convite.
- **Computador:** nenhum link vai ao web app, nem sozinho nem por link na página (DEB-118): convite, presença, onboarding e link sem código. A página mostra um QR code com o link canônico (`https://links.saqz.app/?saqz_invite=<código normalizado>` ou `/attendance/<token>`, com `?saqz_intent=decline` no "não vou"; no link sem código, `https://links.saqz.app/`) e os botões das duas lojas. O web app (`saqz.app/app/`) saiu do ar em 21/10/2026; os links antigos dele redirecionam para a forma canônica desta página (`nginx-landing.conf`).
- **QR code:** `assets/qrcode.js` é o `qrcode-generator` 1.4.4 (Kazuhiko Arase, MIT, pacote npm), sem CDN.
- **iPhone:** vai sempre à App Store (id6812743525); o web app não entra no caminho.

- **Google Play**, no ar desde 07/10/2026. Convite, onboarding e presença seguem no
  `referrer` do Play (`saqz_invite=…`, `saqz_onboarding=…`, `saqz_attendance=…`, com
  `&saqz_intent=decline` no "não vou") e o app os retoma na primeira abertura: convite
  desde a 0.0.4 (6), presença desde a 0.0.5 (7). Quem não é do grupo e chega pela presença
  entra no grupo e já responde. A página ainda pede para tocar no link de novo, para
  quem instalar por fora do Play.
- **App Store**: `appStore` em `index.html` já aponta para
  `https://apps.apple.com/br/app/id6812743525`. O iPhone sem o app vai à App Store; com o app,
  o link universal abre o app. No computador, a página mostra o QR e as duas lojas.

## Vou na web (onboarding web, fatia 5)

Os botões da lista no grupo do WhatsApp ("😍 Vou, me confirma!" e "😢 Não conseguirei ir!") abrem
`https://links.saqz.app/attendance/<código>` (com `?saqz_intent=decline` no "não vou"). No celular e no
computador, em vez de mandar à loja ou mostrar o QR, o `index.html` carrega `assets/presenca.css`, o Firebase (compat 10.14.1, o mesmo do
`/comecar/`), `assets/links-config.js` e `assets/presenca.js`, e a pessoa termina ali, sem o app. Quadros do
canvas: Nova-atleta-convite, Nova-atleta-telefone e Nova-atleta-confirmado.

1. **Convite:** a prévia (`POST /api/invites/preview`, sem token) mostra grupo, quem mandou a lista, data e
   local do próximo jogo e "Você tocou em Vou/Não vou". Entra com o Google (janela; se a janela for bloqueada,
   o redirecionamento) ou com e-mail e senha (criar conta pede nome e senha de 8+; conta nova recebe o
   "Confirme seu e-mail"). No navegador do Instagram, Facebook, TikTok e nas WebViews do Android o e-mail vira
   o botão principal, porque o Google recusa o login ali.
2. **WhatsApp:** `PUT /api/session`; se a conta não tem telefone, a tela pede (só DDD + número, sem o +55) e
   salva com `PATCH /api/session/profile`, que dispara o link de confirmação pelo WhatsApp (não bloqueia nada).
3. **Grupo e resposta, sem tocar de novo:** `POST /api/attendance-links/resolve`; quem não é do grupo entra pelo
   próprio código (`POST /api/invites/redeem`, o código do lembrete vale como convite) e resolve de novo; a
   resposta do link vai em `PUT /api/groups/{g}/games/{j}/attendance`. A tela final lê o jogo e a lista
   (`GET .../games/{j}` e `.../attendance/roster`) e oferece "Não vou mais" / "Mudei de ideia, vou".
   Quem já tem conta e telefone pula direto para este passo.

- **Grupo com aprovação:** o resgate vira pedido; a página mostra "Pedido enviado" com o jogo (local escondido)
  e "Já fui aprovado", que confere de novo e grava a resposta quando a pessoa já é membro. Nada é gravado antes.
- **Jogo começado, cancelado ou fora da lista, link morto, lista pausada (plano do organizador) ou fechada:**
  aviso com o motivo, sem erro genérico. Espera com vaga sobrando (prioridade de mensalista) não diz "lotou".
- **Posição e cadastro de atleta ficam para depois:** o fluxo não pergunta; em jogo com posições o backend
  escolhe a posição pelo perfil ou pela que tem mais vaga (como nos apps 1.0.6 a 1.0.9). O cadastro rápido
  (conta + WhatsApp, e o nome só se a conta não tiver) é obrigatório só no primeiro acesso; a entrada explica em
  uma frase que depois um toque no WhatsApp responde e os jogos ficam no histórico. Sem barra de passos.
- **Criar o próprio grupo:** só com a vaga confirmada (não na espera, no "não vou" nem no pedido) e só para quem
  não é dono de plano nem admin/dono de grupo, um link pequeno no pé da resposta leva a
  `saqz.app/criar/?utm_source=links&utm_medium=presenca&utm_campaign=criar_grupo`, em outra aba.
- **Ida e volta do Google:** o código e o Vou/Não vou ficam em `localStorage` (`saqz_presenca`) até a resposta
  ser gravada; se a volta cair em `https://links.saqz.app/` sem o código (até 30 min), o celular retoma o link.
- **Recarregar não grava de novo:** depois da resposta a URL ganha `#respondido` (no pedido de entrada, `#pedido`),
  e a página só mostra o estado: um "Não vou mais" não vira confirmação no F5, e o pedido não é refeito. Um toque
  novo no WhatsApp abre o link sem a marca e responde.
- **Computador e tablet:** o mesmo fluxo, sem QR (canvas "Convite no computador"). O `presenca.css` é do celular
  para cima: abaixo de 600 px é o desenho do celular; de 600 px, um cartão de uma coluna mais largo, com o hero do
  convite em cima também no telefone e nos avisos; de 880 px, um cartão de duas colunas (até 1040 px): hero ou
  cartão do jogo à esquerda, a tela à direita. O "Já tem o app?" só aparece no celular. Se o fluxo não carregar,
  o computador volta ao QR e às lojas.
- **App instalado:** o link universal / App Link continua abrindo o app direto; a página oferece "Já tem o app?
  Abrir no app" (`intent://` no Android, `saqz:///` no iPhone).

`assets/links-config.js` é a config de produção: projeto Firebase `saquz-app`, API `https://api.saqz.app` e
`authDomain: "saqz.app"`, o mesmo do `/comecar/`. O `/__/auth/` de `saqz.app` já chega ao Firebase pelo
`nginx-landing.conf`, e `links.saqz.app` é o mesmo site que `saqz.app`, então a janela do Google devolve a
sessão também no Safari do iPhone (que bloqueia o armazenamento de outro site). Não há proxy `/__/` aqui de
propósito: o App Link do Android declara todo o host `links.saqz.app` e poderia capturar a volta do OAuth.

### Configuração fora do repositório (antes de publicar)

Nada disso foi feito; é console ou deploy, com o OK do Bruno:

1. **Firebase Console → saquz-app → Authentication → Settings → Authorized domains:** adicionar
   `links.saqz.app` (sem ele a janela do Google responde `auth/unauthorized-domain`).
2. **Google Cloud Console → saquz-app → APIs e serviços → Credenciais → chave de API do navegador
   (`AIzaSyC1wV…`):** se tiver restrição de referenciador HTTP, incluir `https://links.saqz.app/*`.
3. **Cliente OAuth Web:** nada a mudar se `https://saqz.app/__/auth/handler` já está nos URIs de
   redirecionamento (é o que o `/comecar/` usa); só conferir.
4. **Backend de produção:** `SAQZ_LINKS_ORIGINS=https://links.saqz.app` já está no
   `deploy/k8s/overlays/prod/kustomization.yaml`; vale no próximo deploy de produção do backend. A página só
   pode ir ao ar depois dele, senão o navegador recusa as chamadas (CORS) e a pessoa vê "Não deu para
   responder agora".
5. **Publicar a página:** como o resto da links-page (push e `git pull` no servidor).

### Testar local

Com o Auth Emulator e o backend local (por exemplo o `tests/multi-aparelhos/stack.sh`, acrescentando
`SAQZ_LINKS_ORIGINS=http://127.0.0.1:<porta da página>` ao backend), sirva a pasta com o `try_files` do
`nginx-links.conf` e troque `assets/links-config.js` por uma config local:

```js
window.SAQZ_LINKS_CONFIG = {
  apiKey: "fake-saqz-local-api-key", authDomain: "127.0.0.1", projectId: "saqz-local",
  authEmulatorUrl: "http://127.0.0.1:9099", apiBaseUrl: "http://127.0.0.1:18080",
};
```

O código de um lembrete sai do banco (`notification_attendance_links`, como em
`tests/atores/cenarios/link-presenca.mjs`). Abra `/attendance/<código>` com o navegador em modo celular
(abaixo de 600 px; acima, o layout do computador). Os testes de unidade: `node --test links-page/tests/*.test.cjs`.

