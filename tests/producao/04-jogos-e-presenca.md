# Jogos e presença

Elenco e regras em [README.md](README.md). Os textos entre aspas são os da tela.

**Antes de testar presença:** aplique o contorno do PC-01 (PROD-GR03 desliga "Prioridade de
mensalista"). Com a prioridade no padrão (ligada), o "Vou" de avulso vai para a lista de espera até o
prazo de confirmação, mesmo com vaga; o prazo vencido e "Não vou" seguem a configuração do grupo
("Quem entra quando surge uma vaga?"): depois do prazo "Vou" vai sempre para a espera e "Não vou" libera a vaga.

Ordem dentro do bloco: JG01, JG07 (antes de alguém responder), JG02, JG03, JG04, JG05, JG06. O jogo de
JG11 é criado logo no começo da rodada.

## PROD-JG01 · Marcar um jogo e a galera ser avisada · P0

**Quem:** ORG; ATL e ATL2 conferem nos aparelhos. **Deixa pronto:** o jogo de amanhã.

1. No grupo, tocar "Marcar primeiro jogo" (ou "Marcar jogo").
2. Em "Data e horário", escolher amanhã às 20:00 e tocar "Salvar data e horário".
3. Conferir a quadra (vem a do grupo), "Duração" 2h, "Vagas neste jogo" 2 e "Confirmar presença até"
   6h antes.
4. Tocar "Marcar jogo".

**Conferir**
- O grupo mostra o jogo em "PRÓXIMO JOGO", e a Início de ATL e ATL2 também.
- Em uns 15 s, todos os membros (ORG inclusive) recebem o push "O jogo está liberado. Abra o app para
  confirmar sua presença." com os botões "Confirmar" e "Não vou".

## PROD-JG02 · Confirmar presença pela Início · P0

**Quem:** ATL (avulso).

1. Na Início, no cartão do jogo, tocar "Vou".

**Conferir**
- Com a prioridade desligada (contorno do PC-01): aparece "Presença confirmada. Bom jogo!", e o cartão
  mostra o botão "Você vai" para alterar a resposta. No grupo, ORG vê "Vão" com 1 e ATL em "Confirmados"
  na tela do jogo.
- Com a prioridade ligada (padrão), o esperado é a espera até o prazo: o toast diz "Você entrou na lista de
  espera.", o cartão mostra "Lista de espera" com "Os mensalistas entram primeiro." e ORG vê ATL em "Na espera".
  Registrar qual dos dois casos foi testado.
- Depois de um "Vou" (confirmado ou espera) pode aparecer o cartão "Sua resposta foi salva. Conheça o Saqz.",
  com "Indicar o Saqz a outro grupo" e "Agora não". Depois de "Não vou" ele nunca aparece.

## PROD-JG03 · Responder pelo botão da notificação · P0

**Quem:** ATL2, com o push de PROD-JG01 ainda na bandeja e logado no app.

1. No push, tocar "Não vou" sem abrir o app.

**Conferir**
- **Android:** o próprio push vira "Ausência registrada.".
- **iPhone:** chega uma notificação nova com o mesmo texto.
- Ao abrir o app, o jogo mostra ATL2 como "Não vai".

## PROD-JG04 · Mudar a resposta · P1

**Quem:** ATL.

1. No grupo, no cartão do jogo, tocar "Você vai" e depois "Não vou".
2. Tocar na resposta negativa e depois em "Vou".

**Conferir**
- Primeiro aparece "Sua vaga foi liberada."; depois, "Presença confirmada. Bom jogo!".
- Os números de "Vão" e "Não vão" acompanham as trocas.

## PROD-JG05 · Lista de espera e vaga liberada · P0

**Quem:** ORG, ATL e ATL2, no jogo de 2 vagas.

1. ORG toca "Vou" no grupo; ATL já está confirmado (PROD-JG04).
2. ATL2 toca "Alterar" → "Vou".
3. ATL toca "Alterar" → "Não vou".
4. ATL2 reabre o grupo.
5. ORG abre o jogo → "Ajustar vagas" → 3 → "Salvar vagas"; ATL volta a "Vou".

**Conferir**
- Com as 2 vagas ocupadas, ATL2 vê "As vagas acabaram. Você entrou na lista de espera.".
- Quando ATL desiste, ATL2 passa a confirmado e recebe o aviso "Sua vaga está confirmada…" (PRES-013, antes PC-02).
- Com 3 vagas, os três ficam confirmados e o jogo nunca passa da capacidade.

## PROD-JG06 · Levar um convidado · P1

**Quem:** ATL, confirmado.

1. Abrir o jogo ("Ver jogo") e tocar "Levar convidado".
2. Preencher "Nome do convidado" com `QA Convidado` e tocar "Adicionar à lista de espera".
3. Na linha do convidado, tocar "Tirar" e confirmar "Tirar".

**Conferir**
- Aparece "QA Convidado entrou na lista de espera." e a linha "Convidado seu".
- ORG vê "Convidado de …".
- Depois de tirar, aparece "QA Convidado saiu do jogo." e a linha some.

## PROD-JG07 · Avisar quem ainda não respondeu · P1

**Quem:** ORG, logo depois de PROD-JG01, antes de qualquer resposta.

1. No grupo, em "Para resolver", tocar "Avisar".

**Conferir**
- Ao lado do "Avisar" a linha diz, por exemplo, "2 pessoas sem resposta · e você" ("· e você" quando ORG
  também não respondeu); o número é o de quem recebe o lembrete, sem contar ORG. Sem grupo do WhatsApp vinculado,
  a linha some se só ORG falta; com o grupo ativo ela fica até o início do jogo ("Só falta você responder",
  "Todo mundo respondeu"), e o "Avisar" manda a lista para o grupo.
- Aparece "Lembrete enviado no Saqz para N pessoa(s).", com o mesmo N, e o botão vira "Avisar de novo"; tocar de
  novo manda outro aviso. Com todo mundo respondido e o grupo ativo, aparece "Lista enviada no grupo do WhatsApp.".
- ATL e ATL2 recebem o push "Confirme sua presença no próximo jogo. Abra o app para conferir." e o
  aviso na central; ORG não recebe cópia.

## PROD-JG08 · "Repetir toda semana" e a agenda da série · P1

**Quem:** ORG.

1. Tocar "Marcar jogo", escolher outro dia da semana, ligar "Repetir toda semana" e tocar "Marcar jogo".
2. Em "Próximos jogos", conferir a agenda.

**Conferir**
- O editor explica "Vira horário fixo do grupo: os próximos jogos entram na agenda sozinhos." e "cada um avisa
  o grupo 4 dias antes."
- O jogo marcado sai publicado e vira o primeiro jogo do horário fixo (o dia aparece em Gerenciar grupo → "Jogos e
  horários"). Os das semanas seguintes não aparecem para ninguém, nem para ORG, até o anterior começar:
  aí o seguinte sai publicado sozinho, sem aviso, e os avisos só saem a partir de 4 dias antes da data (DEB-163).

## PROD-JG09 · Editar um jogo · P1

**Quem:** ORG, num jogo futuro publicado.

1. Abrir o jogo → "Editar jogo".
2. Mudar o horário e "Vagas neste jogo" e tocar "Salvar alterações".

**Conferir**
- O jogo mostra os valores novos, e ATL vê o horário novo ao reabrir. Não há aviso de mudança.

## PROD-JG10 · Cancelar um jogo · P1

**Quem:** ORG, no jogo publicado em PROD-JG08, com ATL confirmado ou na espera nele.

1. Abrir o jogo → "Cancelar jogo".
2. Em "Cancelar o jogo?", tocar "Cancelar jogo".

**Conferir**
- O jogo some das agendas de ORG e ATL.
- Confirmados e lista de espera recebem o aviso "O jogo de <dia> dd/mm às HHhMM foi cancelado." na central e
  no push (e no grupo do WhatsApp vinculado, se houver).

## PROD-JG11 · O jogo encerra sozinho · P0

**Quem:** ORG e ATL. O jogo é criado logo no começo da rodada.

1. ORG marca um jogo para hoje, começando pelo menos 3h20 depois (o prazo mínimo é "3h antes"), com
   "Duração" 1h.
2. ATL toca "Vou" antes do prazo.
3. Esperar o fim do jogo e mais 5 minutos, e abrir o jogo.

**Conferir**
- A tela do jogo mostra "Encerrado", e ORG vê o botão de acerto.
- O jogo sai de "PRÓXIMO JOGO" e das listas.
- No Perfil de ATL, "Jogos" aumentou em 1 (só se ATL estava confirmado; espera e "Não vou" não contam). O cartão do grupo na Início mostra o mesmo número.

## PROD-JG12 · Acerto do jogo encerrado · P1

**Quem:** ORG, no jogo de PROD-JG11.

1. No jogo, tocar "Encerrar jogo e acertar".
2. Em "Acerto do jogo", conferir a tela. Com avulsos para acertar ela traz "Custo do jogo" e "Registrar
   aluguel da quadra". Sem avulsos esse botão não existe: ir a Gerenciar grupo → "Caixa do grupo" → "Registrar" e
   lançar a saída de R$ 120,00 (como em PROD-FI04, descrição "Aluguel da quadra", categoria Quadra).
3. Tocar "Encerrar acerto" (com avulsos, só depois de registrar o pagamento de todos).

**Conferir**
- A tela mostra "JOGO ENCERRADO" e os mensalistas como cobertos pela mensalidade ("Já estão cobertos pela
  mensalidade.").
- A despesa de R$ 120,00 aparece no extrato do grupo e no saldo.
- Com avulsos pendentes, ORG vê “Acertar o jogo” em “Para resolver” no grupo, inclusive no primeiro
  jogo encerrado. A ação abre o acerto da partida.

## PROD-JG13 · Link de presença traz quem não é do grupo · P0

**Quem:** pessoa fora do grupo QA no aparelho B, com o WhatsApp do Saqz ligado no servidor e o grupo
QA vinculado a um grupo de WhatsApp de teste (Editar grupo → "WhatsApp" → "Configurar"). Exige o app
0.0.5 (7) ou mais novo. Até o WhatsApp ser ligado, a jornada fica `BLOQUEADO`.

1. No grupo de WhatsApp de teste, na mensagem do Saqz sobre o jogo, tocar "Confirmar".
2. Repetir em três situações, com uma conta nova em cada:
   - **sem o app:** a página vai sozinha ao Google Play; conferir a versão em "Sobre este app",
     instalar, tocar "Abrir" e criar a conta;
   - **com o app fechado e deslogado:** o app abre direto; criar a conta;
   - **com o app fechado e logado:** o app abre direto.
3. Numa quarta vez, tocar "Não vou" em vez de "Confirmar", com o app fechado e logado.

**Conferir**
- Nas três situações a pessoa entra no grupo QA, passa por "Cadastro de atleta" e termina confirmada no
  jogo (ou na espera, se o PC-01 não foi contornado).
- Com o app fechado, o link não se perde. Até a 0.0.4 o app só passava a ouvir o link de presença
  depois da primeira tela, e o link que abria o app se perdia.
- "Não vou" nunca vira confirmação: o app abre o aviso "Confirme abaixo se você não vai." com a folha "Não
  conseguirá ir?", e só grava ao tocar "Sim, não vou" (depois: "Avisamos o grupo que você não vai. Sua vaga
  ficou livre para a fila de espera."). Fechar a folha ("Voltar") deixa a presença como estava.
- Grupo que exige aprovação de entrada: vira pedido ("Pedido enviado"), sem confirmação.

## PROD-JG14 · Valor por jogo obrigatório · P0

_Só depois da entrega da DEB-146 (backend e app novos)._

**Quem:** ORG; ATL como avulso.

1. ORG toca "Marcar jogo" e tenta salvar sem escolher "Cobrar diária" nem "Sem diária".
2. ORG escolhe "Cobrar diária", confere a sugestão no apoio, digita 20,00 e publica.
3. ATL abre o jogo pela Início, antes de responder.
4. ORG cria um grupo QA novo sem mexer em "Mais detalhes" e marca o primeiro jogo com "Sem diária".

**Conferir**
- No passo 1 o jogo não salva, com o aviso no topo e "Escolha o valor ou Sem diária." no campo.
- ATL vê "Diária de R$ 20, cobrada ao confirmar" antes do "Vou"; ao confirmar, a diária de R$ 20 aparece em Minhas cobranças.
- O grupo novo é criado sem escolher o valor e mostra a ORG o cartão azul; depois do primeiro jogo com "Sem diária", o
  cartão some e o próximo jogo já vem com "Sem diária".
- **Grupo QA antigo sem valor por jogo** (criado antes da entrega): ORG vê o cartão azul "Hoje o avulso joga sem diária.
  Sugestão: R$ 10, a mensalidade ÷ 4." até escolher; ATL não vê o cartão. O push e a central "<Grupo>: defina o valor por jogo"
  chegam uma vez, quando o aviso for ligado no servidor depois do app nas lojas.

## PROD-JG15 · Vaga do avulso só com pagamento antecipado · P0

_Só depois da entrega da DEB-150 (backend e app novos)._

**Quem:** ORG; ATL e ATL2 como avulsos; jogo QA com diária de R$ 20,00.

1. ORG abre Editar grupo → "Como preencher as vagas", escolhe "Escolha manual" e liga "Vaga só com pagamento antecipado".
2. ATL e ATL2 tocam "Vou" no jogo.
3. ORG abre o jogo → "Na espera", toca "Recebi" em ATL e depois "Colocar" em ATL.
4. ORG toca "Colocar" em ATL2 e escolhe "Colocar e cobrar depois".
5. Num segundo jogo, ATL dá "Vou", ORG marca Recebi e não coloca ninguém; depois do jogo, ORG abre o acerto.

**Conferir**
- No passo 2, ATL e ATL2 vão para a espera com "Pague R$ 20 para entrar" e Copiar o Pix do grupo, e a cobrança aparece em Minhas
  cobranças e na Início.
- Na espera do ORG, ATL passa de "Falta pagar R$ 20" para "Pagou R$ 20" depois do Recebi; colocado, não ganha outra diária.
- ATL2 entra confirmado com a diária ainda pendente.
- No passo 5, o acerto mostra ATL em "Não jogaram · você decide" com "Não liberado"; nada é desfeito sozinho.
- Voltar o grupo para "Ordem de chegada" desliga a opção, com o aviso.

