# Medição do site e do funil web

Vale para `saqz.app` (landing), `saqz.app/criar/` (onboarding do organizador na web), `saqz.app/comecar/` (cadastro e
teste) e `saqz.app/assinar/` (assinatura).
Os IDs ficam em `landing-page/assets/analytics-config.js`; o carregador é `landing-page/assets/analytics.js`.
Campo vazio no config desliga aquele serviço.

| Serviço | ID | Onde fica a conta |
|---|---|---|
| Google Analytics 4 | `G-M3X6XDE0YS` | propriedade `saquz-app` (498923006), stream web do app "Saqz Web" no Firebase |
| Microsoft Clarity | `yx3xoevhh7` | clarity.microsoft.com, projeto do site saqz.app |
| Pixel da Meta | `1093367840008038` | conjunto de dados "Saqz", negócio Egysis IA |

Nada carrega antes da escolha no aviso de cookies (aparece na landing, em /criar/, em /comecar/ e em /assinar/):
"Aceitar todos" liga GA4, Clarity e o pixel da Meta; "Só estatísticas" liga GA4 e Clarity; "Recusar" não liga
nenhum (e `saqzTrack` vira no-op). A escolha fica em `localStorage` (`saqz_consent_ads` = `all`, `stats` ou
`none`; `yes`/`no` do formato antigo valem como `all`/`stats`) e vale para as três páginas, que estão no
mesmo domínio. O link "Cookies" no rodapé (`data-saqz-cookies`) reabre o aviso; reduzir a escolha limpa os
cookies de medição e recarrega a página. A política de privacidade descreve os três. Evento disparado antes da escolha
(o /criar/ abre no passo 1 com o aviso na tela) espera só na memória da página, até 30: sai se a pessoa aceitar e some se
recusar, fechar ou sair sem escolher. Nada é gravado nem enviado antes da escolha.

## Funil

Ordem de leitura no GA4 (Explorar → Exploração de funil). A coluna Meta mostra o evento padrão enviado
quando há consentimento; os demais vão como evento customizado.

| # | Evento | Página | Quando dispara | Meta |
|---|---|---|---|---|
| 1 | `page_view` | landing | visita | PageView |
| 2 | `cta_click` | landing | clique em botão para `/criar/`, `/baixar`, `/indicar` ou `/assinar/`; `cta_position`, `cta_label`, `cta_target` | |
| 3 | `signup_start` | comecar | tocou "Criar minha conta" ou "Continuar com o Google"; `method` | |
| 4 | `sign_up` ou `login` | comecar | o Firebase aceitou a conta; `method` | CompleteRegistration |
| 5 | `account_ready` | comecar | o backend criou a sessão; `phone_required` | |
| 6 | `profile_completed` | comecar | celular salvo | |
| 7 | `trial_options` | comecar | consulta do teste respondeu; `status`, `preauthorized` | |
| 8 | `trial_released` | comecar | teste liberado pelo backend; `via` = enrollment ou coupon | StartTrial |
| 9 | `store_click` / `app_link_ready` / `app_open` | comecar | selo da loja, link do app gerado, "Continuar no app" | |
| 10 | `checkout_view` | assinar | planos carregados; `mode` = new ou change | |
| 11 | `plan_selected` / `checkout_resumed` | assinar | escolheu um plano, ou retomou um pendente; `plan`, `cycle`, `value` | |
| 12 | `coupon_applied` | assinar | cupom aceito | |
| 13 | `begin_checkout` | assinar | tocou "Gerar Pix" ou "Pagar com cartão" | InitiateCheckout |
| 14 | `payment_pending` / `payment_refused` | assinar | Pix gerado ou cartão autorizado; cartão recusado | |
| 15 | `purchase` | assinar | `/subscriptions/me` confirmou; uma vez por checkout (`transaction_id` = requestId) | Purchase |
| 16 | `store_click` | assinar | no computador, selo da loja depois do pagamento ou em "já é assinante"; `store`, `origem` | |
| — | `plan_change_requested` / `plan_changed` | assinar | troca de plano de quem já assina | |
| — | `faq_open` | landing | abriu uma pergunta | |

Com o onboarding na web, os botões principais da landing vão ao `/criar/` (seção abaixo); os de baixar o app seguem
para a loja. Desde 02/11/2026 nenhum vai ao `/comecar/`: o cadastro acontece no app ou no `/criar/`, onde os eventos de
3 a 9 não disparam. Para contar quem foi à loja sem depender do aviso de cookies, use o log da landing no servidor:
`docker logs saqz-landing-page-1 2>&1 | grep -E '"GET /baixar'`. Cada linha traz `utm_content` e o navegador. `/indicar`
conta os toques em "Mande para quem organiza", e `utm_source=indicacao` marca quem chegou por essa mensagem. No Android,
a campanha segue ao Play no `referrer`, que o Firebase registra no `first_open`.

O passo seguinte do funil, criar o primeiro grupo, acontece no app: o Android já manda `group_created`
para a mesma propriedade do GA4. Por isso o `user_id` da web é o id interno da conta (o mesmo que o app
usa em `SaqzAnalytics.setUser`), não o uid do Firebase. O cadastro conhece esse id pela sessão; a
assinatura reaproveita o par guardado no navegador quando o login é o mesmo.

## Onboarding do organizador na web (/criar/)

Para saber onde o organizador desiste, da landing ao primeiro atleta confirmado. Os eventos do navegador vão ao GA4 e ao
Clarity pelo mesmo `saqzTrack` (só com a escolha no aviso de cookies) e levam só o nome do passo: nada de nome, e-mail,
telefone, nome do grupo ou link. Cada `onboarding_*` vai no máximo uma vez por rascunho (passos 2 a 4) ou por grupo
(passos 6 a 11) neste navegador: voltar à tela, recarregar ou voltar do Google não conta de novo, então a contagem de
eventos já é a de pessoas no funil. A regra está em `adm-web/criar/medicao.js`; os testes em
`adm-web/tests/criar-medicao.test.cjs`.

| # | Evento | Onde | Quando dispara |
|---|---|---|---|
| 1 | `page_view` | landing | visita (página `/`) |
| — | `cta_click` | landing | botão para `/criar/` ("Criar meu grupo grátis" ou "Criar meu grupo"); `cta_target` = `criar`, `cta_position` |
| 2 | `onboarding_jogo` | /criar/ | primeira exibição de qualquer pergunta do jogo (nome, vagas, modalidade, quando ou valor), uma vez por rascunho |
| 3 | `onboarding_previa` | /criar/#previa | prévia na tela |
| 4 | `onboarding_conta` | /criar/#conta | tela da conta |
| 5 | `sign_up` ou `login`, depois `group_created` | /criar/#conta | o Firebase aceitou a conta; o backend gravou o grupo e o jogo (`replay` = repetição do mesmo rascunho) |
| 6 | `onboarding_lista` | /criar/lista/ | tela "Coloque a lista no seu grupo" |
| 7 | `onboarding_lista_pendente` | /criar/lista/ | o grupo do WhatsApp pede aprovação (202, ou volta com o pedido pendente) |
| 8 | `onboarding_lista_ligada` | /criar/lista/ | grupo ligado (200, ou volta com o vínculo ativo, como quem foi aprovado depois) |
| 9 | `onboarding_eu_mando` | /criar/lista/#eu-mando | tela "Eu mando a lista" |
| 10 | `onboarding_lista_enviada` | /criar/lista/ | "Eu mando": o WhatsApp abriu com o texto (fechar a lista de apps do celular não conta) |
| 11 | `onboarding_pronto` | /criar/lista/#pronto | Pronto na tela |
| 12 | primeira confirmação | servidor | o primeiro atleta que não é o dono confirma: linha `FIRST_CONFIRMATION` em `group_messages` (ver abaixo) |

**Onde ver.** GA4, propriedade `saquz-app` (498923006), stream "Saqz Web":
- Relatórios → Engajamento → Eventos: cada nome da tabela com a contagem e o total de usuários; Tempo real mostra o evento em
  até um minuto depois de publicar.
- Explorar → Exploração de funil, passos por nome de evento: `onboarding_jogo` → `onboarding_previa` → `onboarding_conta`
  → `group_created` → `onboarding_lista` → `onboarding_lista_ligada` → `onboarding_pronto`. Para o caminho do "Eu mando",
  troque `onboarding_lista_ligada` por `onboarding_eu_mando` → `onboarding_lista_enviada`. A landing entra antes com
  `page_view` na página `/`.
- Clarity: os mesmos nomes viram eventos personalizados no filtro das gravações, para ver a sessão de quem parou num passo.

Só entra quem escolheu "Aceitar todos" ou "Só estatísticas": quem fecha o aviso sem escolher ou recusa não aparece. Os
números do GA4 servem para a proporção entre os passos, não para o total.

**Do grupo gravado em diante, sem depender do aviso**, o banco responde. O grupo da web se reconhece pelo primeiro jogo,
cujo id sai do id do grupo (`CreateGroupWithFirstGame.firstGameId`: `UUID.nameUUIDFromBytes`, MD5 com a versão 3). A
primeira confirmação é o aviso `FIRST_CONFIRMATION` que o backend já grava uma vez por grupo, na transação em que o
primeiro atleta que não é o dono responde Vou (app, web ou WhatsApp). "Esperando aprovação" só mostra quem espera agora: o
pedido some quando o vínculo se conclui. Rodar no psql do banco de produção (só leitura), trocando a data:

```sql
WITH web AS (
  SELECT g.id, g.created_at
  FROM access_groups g
  CROSS JOIN LATERAL (SELECT md5('web-onboarding:first-game:' || g.id::text) AS h) m
  WHERE g.created_at >= '2026-12-01'
    AND EXISTS (
      SELECT 1 FROM games j
      WHERE j.group_id = g.id
        AND j.id = (substr(m.h, 1, 12) || '3' || substr(m.h, 14, 3)
                    || substr('89ab', (('x' || substr(m.h, 17, 1))::bit(4)::int & 3) + 1, 1) || substr(m.h, 18))::uuid)
), primeira AS (
  SELECT group_id, min(created_at) AS em FROM group_messages WHERE channel = 'FIRST_CONFIRMATION' GROUP BY group_id
)
SELECT
  count(*) AS grupos_criados,
  count(b.group_id) AS lista_ligada,
  count(p.group_id) AS esperando_aprovacao_agora,
  count(c.group_id) AS primeira_confirmacao,
  round(extract(epoch FROM percentile_cont(0.5) WITHIN GROUP (ORDER BY c.em - w.created_at)) / 3600, 1) AS horas_ate_primeira_confirmacao
FROM web w
LEFT JOIN group_whatsapp_bindings b ON b.group_id = w.id
LEFT JOIN group_whatsapp_join_requests p ON p.group_id = w.id
LEFT JOIN primeira c ON c.group_id = w.id;
```

"Lista ligada" conta o grupo com vínculo, mesmo que o Saqz tenha saído do grupo depois; grupos apagados continuam contando
como criados.

## Contagem própria da landing

`landing-page/assets/conversao.js` soma cinco eventos sem cookie, sem identificador de pessoa e sem o `fbclid`: `10s` (10
segundos com a página visível), `metade` (chegou à metade da página), `video` (a pessoa abriu o vídeo do topo e a reprodução começou,
sem autoplay na visita), `video-fim` (o vídeo chegou ao fim pelo menos uma vez) e
`aviso` (escolheu no aviso de cookies). Cada carga manda cada evento no máximo uma vez para `/assets/m.json?e=<evento>&a=<utm_content>`. A soma sai
do log do servidor, que recriar o container apaga:

```bash
docker logs saqz-landing-page-1 2>&1 | grep -o 'm\.json?e=[^ ]*' | sort | uniq -c | sort -rn
```

## Conferir depois de publicar

1. Abrir `saqz.app` e o GA4 em Relatórios → Tempo real; os eventos aparecem em até um minuto.
2. No Clarity, as gravações aparecem em até duas horas.
3. No Gerenciador de Eventos da Meta, o conjunto "Saqz" só recebe algo depois do "Aceitar".
4. Marcar no GA4 (Administrador → Eventos principais) `sign_up`, `trial_released` e `purchase`.
