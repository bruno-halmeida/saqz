# adm-web — Painel administrativo do Saqz

Painel estático conectado à API administrativa. Autenticação de administrador da plataforma é verificada em `/admin/me`; ser administrador de um grupo não concede acesso ao painel.

## Rodar localmente

```sh
cd adm-web
python3 -m http.server 8123 --bind 127.0.0.1
```

Abra http://127.0.0.1:8123. Configure `assets/firebase-config.js` para o ambiente de teste, incluindo a base da API, e libere essa origem no backend. Não use contas ou pagamentos de produção para homologação.

HTML + React UMD + `dc-runtime.js` + `saqz-design-system.js`; não há etapa de build.

## Fluxos conectados

- Visão geral: métricas e período consultados na API.
- Usuários: busca/filtros, detalhe, suspensão e reativação.
- Grupos: busca/filtros e detalhe.
- Mensagens: conversas do número do Saqz lidas ao vivo da Uazapi (grupos e privadas, até 7 dias, nada copiado para o banco). Grupo é somente leitura; privada aceita resposta, com rascunho por conversa e reenvio conferido pelo `track_id` antes de sair. Atualização só pelo botão; abrir ou responder não marca nada como lido. Foto e figurinha aparecem sozinhas (três downloads por vez) e a foto amplia no toque; áudio e vídeo baixam só no toque. O arquivo vem de `GET /admin/whatsapp/media`, nunca do link da Uazapi (abre sem token), e vive só em memória (`blob:`) até trocar de conversa ou sair. Acima de 14 MiB, aviso de "grande demais"; arquivo que o WhatsApp apagou, aviso sem retry. Reações aparecem sob a mensagem (vale a última de cada pessoa; o toque mostra quem); reação a mensagem fora da tela vira linha solta (DEB-166). Só existe em produção (`SAQZ_ADMIN_INBOX_ENABLED=true` no overlay): dev usa a mesma instância da Uazapi, então nunca ligar lá.
- Assinaturas: lista, detalhe e cancelamento.
- Cupons: consulta, criação e desativação.
- Usuários, grupos e assinaturas: páginas de 25, Anterior/Próxima, atualização e retentativa; controles bloqueados durante carga. Filtros são preservados na navegação, e o índice volta a 1 quando mudam. Se o total encolher, consulta a última página válida.
- Usuários, grupos e assinaturas: clicar no título da coluna ordena no servidor (`sort` e `dir`, antes da paginação): ascendente, descendente e de volta à ordem padrão. Volta à página 1, mantém busca e filtros, vale para Anterior/Próxima, fica bloqueada durante a carga e some no logout.
- Usuários: busca também por telefone e filtros **Em teste** e **Teste acabou sem assinar** (`trial=active|ended`). A fila traz telefone, fim do teste, grupo, uso, situação do contato e WhatsApp; quem assinou e cancelou depois não entra.
- Ficha do usuário: cadastro, teste e origem, aparelhos, perfil de atleta em cada grupo e contato. **Abrir no WhatsApp** usa `wa.me` no aparelho de quem está no painel: nada sai pelo número do Saqz. Cada contato registrado fica em `admin_user_contacts`; o resultado mais recente decide o bloqueio, e **Não quer contato** tira a mensagem e o botão de WhatsApp até haver novo registro. As anotações saem com a exclusão da conta.
- Ficha do grupo: cadastro, jogos, dinheiro, WhatsApp e membros com contato (`/admin/groups/{id}/members`). Quem abre uma ficha fica no log (`admin_user`, `admin_group`), sem dado dela. Senha, tokens, código de convite, CPF e dados bancários não vêm nessas respostas.
- Ao abrir, o painel fica em carregando até o Firebase dizer se há sessão e o `/admin/me` validar o papel; o login só aparece sem sessão, em recusa ou depois de 15 s sem resposta.
- Expiração/logout limpa dados administrativos e impede que respostas da sessão antiga repovoem a tela.
- Celular e tablet em pé (até 820 px, bloco de CSS no fim do `<helmet>`): barra inferior com quatro telas e o painel Mais; linha de tabela vira cartão (`adm-lin`, com o nome da coluna em `data-l`) e a ordenação vira faixa de botões (`adm-cab-sort`); a tela inteira rola, com o cabeçalho junto. Em Mensagens, lista e conversa são duas telas e a barra some dentro da conversa. Coluna nova em tabela precisa de `data-l`, senão o dado aparece sem rótulo no celular. Seletor por `style` inline só com o nome da propriedade: o navegador reescreve `padding:0` como `padding: 0px`.

**Suporte e moderação continuam demonstrativos e sem persistência.** A definição de origem das denúncias, privacidade e efeitos da resolução está pendente no VUL-171. Não tratar as ações dessa seção como atendimento real.

Não inferir recursos de cobrança, reembolso ou percentuais a partir do desenho original: somente ações ligadas aos endpoints atuais são funcionais.

## Onboarding do organizador na web (`/criar/`)

O nginx da landing serve `saqz.app/criar/` a partir de `adm-web/criar`. Em produção, a configuração do Firebase e os scripts de medição do site vêm de `/assets/` da landing.

- **Jogo** · A pessoa confirma uma pergunta por vez. As âncoras são `#jogo` (nome do grupo), `#vagas`, `#modalidade`, `#quando` (data, horário e local). O fluxo sugere 12 vagas, vôlei de quadra e 20h.
- **Primeiro jogo** · O seletor muda somente as horas e os minutos. O dia da semana e o horário determinam a próxima ocorrência futura no fuso do grupo, calculada novamente pelo servidor ao salvar. Em “Tem toda semana?”, a página sugere “Não” e envia `game.repeatWeekly`. Com “Sim”, o grupo recebe um horário regular e os jogos seguintes ficam em rascunho. Sem esse campo, o servidor preserva a repetição semanal dos clientes antigos.
- **Quadra** · Ao focar o local, a página verifica `GET /api/places/availability`. A partir de três caracteres, `lugares.js` consulta `/api/places/autocomplete` com `sportsOnly=true`. A busca é restrita ao Brasil. O servidor pede locais esportivos ao Google e valida os tipos recebidos. A página também filtra pelo nome do estabelecimento para descartar endereços e locais de outros ramos. Se todas as sugestões forem descartadas, a página pode tentar uma vez pelo nome do estabelecimento ou, sem categorias, com “quadra de esportes”. A segunda consulta mantém a sessão, o filtro esportivo e a correspondência com o texto digitado. A seleção usa `/api/places/details` com a mesma sessão e preenche nome e endereço. Editar o nome limpa o endereço. Sem `SAQZ_PLACES_GOOGLE_API_KEY` no servidor ou em caso de indisponibilidade, a digitação manual continua funcionando.
- **Sem cobrança no onboarding** · Nem as perguntas nem o editor da prévia falam de mensalidade ou diária. O grupo nasce sem cobrança: o pedido leva `game.noGameFee: true` e nenhum `group.monthlyFeeCents`. O contrato da API segue aceitando os campos de cobrança (`R.pedido` os monta se o rascunho tiver `feeMode`). Erro de cobrança vindo do backend vira o aviso genérico.
- **Prévia e conta** · Em `#previa` dá para editar o jogo e conferir a demonstração da lista. Ela fica estática com `prefers-reduced-motion`. O botão é "Salvar meu grupo e continuar", com a nota de que antes vem um cadastro rápido (Google, Apple ou e-mail). Em `#conta` a pessoa pode usar Google, Apple ou e-mail e informar um cupom.
- **Rascunho** · `rascunho.js` guarda as respostas e o `draftId` no `localStorage` (`saqz-criar-rascunho`). Sem âncora, a página retoma a próxima pergunta pendente ou abre a prévia quando todas foram confirmadas. Rascunhos antigos completos mantêm a prévia; os que pararam em `#valor` vão à prévia e perdem a cobrança. Nada vai para o banco antes do login.
- **WhatsApp** · O cadastro por e-mail pede o celular com DDD junto com o nome, e-mail e senha. Após login com Google, Apple ou e-mail, a página pede o número somente se estiver faltando no perfil. O número fica no perfil da conta, fora do rascunho e da medição. A tela final mostra as confirmações sem pedir o número novamente.
- **Gravação** (`conta.js`, sem DOM): login → `PUT /api/session` → (se faltar celular) `PATCH /api/session/profile` → (cupom) `POST /subscriptions/trial/coupon` → `POST /api/onboarding/group-and-game`. A repetição manda o mesmo `draftId` (200 devolve o mesmo grupo). 400 com `fieldErrors` leva ao campo; 403 de limite e 422 de fim de plano mandam para `/assinar/?volta=criar`, que termina em "Voltar e salvar meu jogo"; cupom 400/409 para antes de existir grupo.
- **Google**: janela (`signInWithPopup`), como no `/comecar/`; se a janela não abre, vai e volta pelo redirecionamento. O `authDomain` é o próprio `saqz.app` (`/__/auth/` pelo nginx), então a volta é first-party também no Safari do iPhone. No navegador do Instagram e do Facebook o e-mail vira o botão principal.
- **Computador** · A partir de 760 px, o ingresso ao lado das perguntas reflete as respostas em tempo real. No celular, o resumo aparece na prévia.
- **`/criar/lista/`** · Com o grupo e o jogo salvos, o caminho principal é conectar o Saqz ao grupo do WhatsApp pelo link de convite: a tela ensina a copiar o link uma vez só (quem não é admin pede o link a um admin) e permite colar com um toque ou manualmente. O organizador confirma em “Colocar a lista no grupo”. Mandar a lista à mão a cada jogo (`#eu-mando`) fica como link secundário. No Pronto, depois de quem confirmou, o convite para baixar o app aparece junto de “Gerenciar pelo navegador”.
- **`/gestao/`** · “Entrar” abre o app compartilhado com Android e iOS (`mobile/web-app`). A sessão Firebase usa o mesmo domínio do cadastro. “Gerenciar pelo navegador” leva o identificador do grupo em `?grupo=<uuid>`.

## Testes

```sh
node --test adm-web/tests/pagination.test.cjs
node --test adm-web/tests/criar-*.test.cjs   # onboarding /criar/: rascunho, conta e página
```

A suíte executa a lógica de produção extraída do HTML com API controlada. Cobre três listas, filtros, limites, redução do total, erros, respostas fora de ordem, logout e retorno de detalhe. Não é E2E contra backend.

Roteiros manuais e insumos de automação: [tests/acceptance](../tests/acceptance/README.md). Resultados executados e limites: [evidencias.md](../tests/acceptance/evidencias.md). Não existe runner dos arquivos Gherkin instalado.

## Publicação

O target `adm-web` de Firebase Hosting está configurado no `firebase.json` da raiz. A publicação exige configuração Firebase/API do ambiente, origem autorizada no backend e autorização operacional. Nenhum deploy é feito pelos testes acima.

O hosting serve arquivos públicos; dados e operações administrativas dependem da autorização do backend.

## Recebimentos

Em **Recebimentos → Disponibilidade de Recebimentos**, a toggle **Ativo/Inativo** controla a liberação da funcionalidade. Escolha o público, informe o motivo e clique em **Salvar alterações**. O estado confirmado aparece abaixo da toggle. Ativar grava o mesmo público nos controles de backend e mobile; desativar grava `OFF` nos dois, bloqueando novos cadastros e operações mesmo para usuários com exceção `ALLOW`.

A seção usa o contrato `docs/receivables/rollout-contract.md`, com exceções por usuário, estado efetivo, controle operacional da conta existente e histórico de 25 itens por página. Para selecionar uma pessoa, abra **Usuários → detalhe → Controles de recebimentos**. A liberação não substitui aprovação, plano ou ativação do grupo e não cria conta automaticamente. Contas existentes continuam acessíveis para manutenção e ordens já emitidas podem ser pagas.

**Condições comerciais:** somente a comissão do Saqz é configurável. As tarifas de pagamento são consultadas no Asaas pelo backend. A simulação administrativa usa a conta Saqz; a emissão usa a conta recebedora. Sem uma resposta válida do Asaas, a simulação fica indisponível. Veja [origem das tarifas](provider-fees.md).

Cada escrita exige motivo e versão lida; conflito bloqueia nova escrita até **Recarregar** e revisar. Timeout, falha de rede ou HTTP 5xx preservam o corpo e o requestId em memória: **Reenviar mesma tentativa** repete exatamente a operação, com os campos bloqueados até confirmação. Logout elimina também esse estado; não há armazenamento local de payloads administrativos.

Gate: `node --test adm-web/tests/*.test.cjs`. A suíte de recebimentos executa a lógica embarcada de produção. A homologação visual desta entrega usa API e sessão explicitamente simuladas, sem credenciais ou backend real; veja `tests/receivables-evidence.md`.
