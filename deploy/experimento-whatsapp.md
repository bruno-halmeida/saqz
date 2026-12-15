# Conectar o WhatsApp na criação do grupo

## Hipótese

Mostrar o caminho do convite com ícones e ampliar o botão de colar ajuda mais organizadores a concluir a conexão. Os dois caminhos usam o mesmo convite e a mesma confirmação explícita. O primeiro envio continua dependendo da aprovação do grupo quando exigida.

## Prévia local

- A é o fluxo padrão em /criar/lista/ após criar o grupo.
- B usa a mesma URL com guia=visual na query, mantendo grupo e jogo. Use uma conta de teste. A leitura ocorre apenas ao tocar no botão. Se for negada, o campo continua disponível.
- Em ambos, o teste deve incluir volta do WhatsApp, convite inválido, permissão negada, aprovação pendente e reconexão sem duplicar a primeira lista.

## Ativação planejada

1. Validar em homologação a autorização do administrador do WhatsApp antes de ampliar o tráfego. Link revogado exige novo convite. Testar troca de número sem duplicar mensagens.
2. Confirmar se a propriedade de Analytics ligada ao app web Firebase recebe os eventos do site, respeitando consentimento. Integrar o SDK web de Remote Config e buscar o parâmetro whatsapp_guia na etapa anterior. Manter o controle se faltar consentimento, conexão ou configuração, sem bloquear a lista.
3. No Firebase A/B Testing, configurar controle padrao e variante visual em partes iguais. Fixar a variante recebida antes de exibir o campo e mantê-la no retorno. Retirar a seleção por URL do tráfego medido. Validar em dispositivos de teste antes de publicar.
4. Usar onboarding_lista como exposição apenas na primeira tentativa de novos grupos sem vínculo. Excluir acessos que começaram já conectados ou pendentes. Medir onboarding_lista_ligada em até 24 horas por organizador exposto. Não enviar convite, conteúdo copiado, telefone ou nome para Analytics.
5. Conferir separadamente pendências, envio manual, primeira lista entregue e primeira confirmação de outro atleta. Vínculo ativo pode existir sem entrega. Acompanhar segundo jogo e assinatura após os 21 dias.
6. Dimensionar a amostra com a conversão atual e o ganho mínimo relevante antes da ativação. Cobrir pelo menos dois ciclos semanais completos e aguardar a janela de conversão. Reverter ao controle se houver envio indevido ou duplicado.

[Experimentos Firebase para web](https://firebase.google.com/docs/ab-testing/abtest-config) · [Remote Config web](https://firebase.google.com/docs/remote-config/web/get-started)
