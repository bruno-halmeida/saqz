# Gestão do Saqz no navegador

A rota `/gestao/` carrega o mesmo módulo Compose usado por Android e iOS. O botão **Entrar** da landing abre essa rota. Depois do cadastro, **Gerenciar pelo navegador** inclui `?grupo=<id>` para abrir o grupo após a autenticação. As permissões da conta definem os menus disponíveis.

## Validação local

Com JDK 21 e Node instalados, execute dentro de `mobile/`:

```sh
./gradlew :web-app:hostScriptsTest :web-app:wasmJsNodeTest
./gradlew :web-app:wasmJsBrowserDistribution
```

A distribuição local usa a configuração de desenvolvimento. O servidor de desenvolvimento encaminha `/api`, `/public` e `/subscriptions` para uma API remota. Use contas de teste. O checkout em `/assinar/` e o retorno de autenticação em `/__/auth/` dependem da landing.

### Conferência das telas

| Largura da janela | Navegação e conteúdo |
| --- | --- |
| Até 759 px | Barra inferior nas abas principais e uma coluna |
| De 760 a 959 px | Menu lateral compacto e uma coluna |
| De 960 a 1159 px | Menu lateral compacto e duas colunas |
| A partir de 1160 px | Menu lateral expandido e duas colunas |

Os formulários usam uma largura de leitura limitada. Em janelas maiores, a entrada divide a tela entre ilustração e formulário. A página de um grupo prioriza a conexão pendente do WhatsApp para administradores. Com o vínculo ativo, o alerta desaparece.

Confira no navegador com uma conta de teste de organizador e outra de atleta.

- Abra a gestão pela landing e pelo botão do cadastro. O segundo caminho deve abrir o grupo criado após o login.
- Troque de aba, redimensione a janela e confira se a aba ativa permanece selecionada. Abra um grupo e navegue de volta pelo menu.
- No celular, abra o teclado na entrada e gire a tela. Confira se todos os campos e ações continuam alcançáveis.
- Verifique se o atleta acessa apenas as opções permitidas. No grupo do organizador confira o alerta com e sem o vínculo do WhatsApp.
- Abra a assinatura pela gestão. O retorno de `/assinar/?volta=gestao` deve permitir continuar pelo navegador antes e após o pagamento.

## Publicação

1. Atualize o backend e aplique a migração V211, que permite registrar dispositivos WEB.
2. Publique a gestão com `mobile/web-app/deploy/deploy-web.sh` na raiz do repositório. O script substitui a configuração de desenvolvimento na cópia enviada ao servidor. A chave VAPID pública de `saquz-app` fica em `deploy/saqz-config.prod.js`. A privada fica no Firebase.
3. Confira `/gestao/` e o acesso direto a um grupo com uma conta de teste antes de publicar os links da landing. Verifique também o retorno do login social e a abertura do checkout.
4. Teste a gestão com a permissão de notificações recusada. Com a permissão concedida, verifique a entrega em um dispositivo de teste autorizado, a abertura do grupo e a remoção do registro ao sair.
