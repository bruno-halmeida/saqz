# Oferta do Saqz após o segundo jogo

## Publicação

Aplicar V210 com o backend antes de disponibilizar o novo checkout e os clientes. A versão nova da web interrompe a compra durante o teste se o servidor não informar o primeiro vencimento.

No painel web do grupo e na Home do app, a consulta autenticada de /subscriptions/trial retorna os jogos concluídos do grupo com mais jogos automáticos. A fila precisa ter aceitado um lembrete agendado, uma atualização automática ou a lista da conexão inicial. A aceitação não comprova leitura. Cada jogo conta uma vez e as presenças são somadas por jogo. A primeira tela que obtiver 204 em POST /subscriptions/trial/offer mostra a oferta. Uma reserva já feita devolve 409.

O checkout web oferece cartão para novos agendamentos durante o teste. O vencimento é o dia seguinte ao término no horário de São Paulo. O período pago é contado a partir dessa data. Até a confirmação do primeiro pagamento, o agendamento sozinho não libera o plano pago. Entre a expiração e essa confirmação pode haver um intervalo de leitura. A programação não cria um Pix recorrente. As lojas continuam com seus próprios preços e datas.

## Android e iOS

O teste começa no servidor quando o dono cria o primeiro grupo. A App Store e o Google Play fornecem os preços locais. Durante o teste, “Ver planos” abre uma comparação sem botões de compra ou resgate de cupom. A restauração de compras continua disponível. Quando o teste termina, a compra exige confirmação na loja. Se houver uma cobrança já programada na web, os apps mostram o valor e a data em Meu plano e mantêm a compra bloqueada enquanto o agendamento estiver pendente.

O passo de convite do primeiro grupo abre a conexão quando o servidor disponibiliza o WhatsApp e informa o estado do vínculo. Se o gestor tocar em “Colar link do WhatsApp”, o app extrai apenas o convite. O envio depende de “Vincular grupo”. Em grupos com aprovação, o gestor pode conferir o mesmo pedido em outro aparelho. Só mostrar a confirmação de envio quando a API devolver `listSent = true`.

## Homologação

- Usar uma conta com teste ativo e dois jogos concluídos no mesmo grupo. Conferir o cartão do primeiro jogo, o segundo jogo, a dispensa e o acesso em outro aparelho.
- Iniciar um vínculo na web com um grupo que exige aprovação. Conferir o pedido no Android e no iOS antes e depois de aprovar o Saqz. Repetir com permissão de colagem negada e entrada manual.
- Validar os produtos mensais e anuais de cada loja em ambiente de testes. Conferir o preço local, o limite semanal do Titular, o bloqueio durante o teste e a compra após o fim. Confirmar que um agendamento web em aberto continua protegido, inclusive após o fim do teste.
- Validar em sandbox do Asaas o cartão aprovado e recusado, os dois ciclos, cupom com duração, repetição do envio, perda da resposta e cancelamento antes da primeira cobrança. Confirmar no provedor a existência de uma única assinatura e a ausência de débito antecipado.
- Verificar que o webhook de confirmação e a reconciliação pelo GET /subscriptions/me ativam o plano uma única vez. Verificar a recusa da primeira cobrança sem liberar o plano.
- Na web, acompanhar trial_offer_view, trial_offer_dismissed, trial_offer_continue, trial_schedule_authorized e trial_schedule_cancelled com consentimento. Medir pagamento confirmado por first_confirmed_at no backend. Não interpretar autorização como receita.
