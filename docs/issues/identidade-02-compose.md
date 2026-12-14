# Identidade e acesso: subir Spring e PostgreSQL com Compose

**GitHub:** [#36](https://github.com/Joao-lucas-felix/Bardian/issues/36)
## Dependência

Bloqueada por [#35](https://github.com/Joao-lucas-felix/Bardian/issues/35).

## Objetivo

Fornecer um ambiente local reproduzível que inicie o microserviço Spring e o PostgreSQL por um único comando Compose, sem implementar ainda o domínio de identidade.

## Trabalho previsto

- [ ] Definir com o autor as versões das imagens, a estratégia de build da aplicação e a política de configuração local; registrar as escolhas necessárias em `cofre/servicos/identidade-e-acesso/decisoes-e-stack.md`.
- [ ] Criar Dockerfile para construir e executar a aplicação Spring e um `compose.yaml` com aplicação e PostgreSQL.
- [ ] Configurar a conexão JDBC por variáveis de ambiente, sem credenciais reais no Git; fornecer exemplo de configuração local e orientar o uso no README.
- [ ] Persistir os dados do PostgreSQL em volume nomeado e aguardar sua prontidão antes da inicialização da aplicação.
- [ ] Documentar comandos para subir, acompanhar logs, parar e reiniciar o ambiente, incluindo o efeito esperado sobre o volume.
- [ ] Revisar os cenários de verificação antes dos arquivos de infraestrutura e executar a validação manual depois.

## Critérios de aceitação

- [ ] Um comando Compose constrói e inicia a aplicação e o PostgreSQL.
- [ ] A aplicação estabelece conexão com o banco sem depender de endereço ou senha fixados no código.
- [ ] A inicialização é reproduzível após parar e iniciar novamente; os dados do volume são preservados.
- [ ] Falha de configuração ou indisponibilidade do banco é observável nos logs e não é apresentada como inicialização bem-sucedida.
- [ ] README e exemplo de variáveis permitem reproduzir o fluxo local sem publicar segredos.

## Limites

Esta issue prepara o ambiente de desenvolvimento. Ela não define deploy de produção, backup, esquema de contas, endpoints de negócio ou tecnologia de envio de email.

## Referências

[Visão do serviço](../../cofre/servicos/identidade-e-acesso.md) e [decisões e stack](../../cofre/servicos/identidade-e-acesso/decisoes-e-stack.md).
