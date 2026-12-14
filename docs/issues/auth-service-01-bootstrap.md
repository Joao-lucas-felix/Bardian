# auth-service: criar o projeto com Spring Initializr

**GitHub:** [#35](https://github.com/Joao-lucas-felix/Bardian/issues/35)

## Objetivo

Criar a base executável do auth-service, conforme a stack aprovada no cofre. Esta issue prepara o projeto para os incrementos seguintes; não implementa contas, autenticação nem endpoints de negócio.

## Dependências e escopo

- [x] Confirmar com o autor as versões de Kotlin, Java, Spring Boot e Gradle antes de gerar o projeto; registrar as versões escolhidas em `cofre/servicos/auth-service/decisoes-e-stack.md`.
- [x] Gerar o projeto pelo Spring Initializr com Kotlin, Gradle Kotlin DSL e Spring Boot com Spring Web.
- [x] Ajustar as dependências para a base aprovada: Spring Security, Spring Data JDBC, Flyway e driver PostgreSQL. Incluir suporte e dependências de teste necessários ao projeto, documentando a função de cada inclusão menos evidente.
- [x] Organizar pacote, configuração por ambiente, comando de build e `.gitignore`, sem versionar credenciais.
- [x] Criar um teste de inicialização da aplicação e revisar seu propósito e resultado esperado antes de executar o ciclo de implementação.
- [x] Disponibilizar uma saudação pública para verificar a execução HTTP local, preservando a proteção das demais rotas.
- [x] Atualizar o README com comandos de build, teste e execução local da aplicação.

## Critérios de aceitação

- [x] O projeto compila e os testes executam pelo Gradle Wrapper em ambiente limpo.
- [x] A aplicação inicia sem regras de negócio ou contratos REST de identidade inventados; a rota de saudação serve apenas à verificação local.
- [x] As dependências refletem a stack aprovada; versões e componentes adicionais têm justificativa registrada.
- [x] Nenhuma senha, chave privada ou configuração pessoal está no repositório.
- [x] A configuração necessária para conectar o PostgreSQL pode ser fornecida por variáveis de ambiente na próxima issue.

## Referências

[Visão do serviço](../../cofre/servicos/auth-service.md) e [decisões e stack](../../cofre/servicos/auth-service/decisoes-e-stack.md).
