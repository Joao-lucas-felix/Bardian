# Bootstrap de identidade e acesso — plano de implementação

> **Para agentes:** executar este plano na branch da issue #35, seguindo o ciclo de teste primeiro e verificando cada resultado antes de avançar.

**Objetivo:** criar a base executável do serviço de identidade e acesso, sem implementar regras de negócio ou contratos REST.

**Arquitetura:** projeto independente em `servicos/identidade-e-acesso`, gerado pelo Spring Initializr. O perfil `bootstrap` permite iniciar e testar o contexto antes de existir o banco da issue #36; o perfil padrão receberá a conexão por variáveis de ambiente.

**Stack:** Spring Boot 4.2.0, Kotlin 2.4.21, Java 25, Gradle 9.9.4, Spring Web, Security, Data JDBC, Flyway e PostgreSQL.

**Especificação:** [issue #35](../../issues/identidade-01-bootstrap.md).

## Restrições

- Não criar contas, login, endpoints de negócio, migrações ou infraestrutura da issue #36.
- Não versionar credenciais nem arquivos pessoais do editor.
- Documentar código e testes em português.

## Tarefa 1: base executável e teste de inicialização

**Arquivos:** `servicos/identidade-e-acesso/build.gradle.kts`, `settings.gradle.kts`, Wrapper, `src/main`, `src/test`, `.gitignore` e configuração.

- [x] Gerar a estrutura oficial com as opções e dependências aprovadas; alinhar Kotlin e Wrapper às versões confirmadas.
- [x] Criar teste que descreva o início do contexto no perfil `bootstrap`, sem banco, e confirmar a falha esperada antes de adicionar esse perfil.
- [x] Criar a configuração mínima do perfil `bootstrap` e variáveis de conexão para o perfil padrão.
- [x] Executar teste e build completos pelo Wrapper; iniciar a aplicação no perfil `bootstrap` e verificar a inicialização.

## Tarefa 2: referência e revisão

**Arquivos:** `cofre/servicos/identidade-e-acesso/decisoes-e-stack.md`, `README.md`, `docs/issues/identidade-01-bootstrap.md`.

- [x] Registrar versões, dependências e a limitação do perfil sem banco na nota do serviço.
- [x] Documentar comandos de build, teste e execução e revisar o checklist da issue conforme evidência.
- [x] Conferir diff, links e ausência de segredos; preparar commit limitado à issue.
