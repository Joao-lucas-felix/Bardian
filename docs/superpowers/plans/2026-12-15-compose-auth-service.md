# Ambiente local do auth-service com Compose — plano de implementação

> **Para agentes:** usar `superpowers:executing-plans` para executar este plano tarefa por tarefa. As etapas usam caixas de seleção para acompanhamento.

**Objetivo:** iniciar o `auth-service` e o PostgreSQL localmente por um comando Compose, com configuração Spring e dados persistentes.

**Arquitetura:** Dockerfile em duas etapas para construir e executar o JAR. O perfil `compose` do Spring define conexão não sigilosa; um arquivo local montado como segredo fornece a senha ao Spring e ao PostgreSQL. Compose gerencia a prontidão do banco e o volume nomeado.

**Stack:** Eclipse Temurin 25, PostgreSQL 17.12, Docker Compose, Gradle Wrapper, Spring Boot 4.2.0.

**Especificação:** [desenho aprovado](../specs/2026-12-15-compose-auth-service-design.md) e [issue #36](../../issues/auth-service-02-compose.md).

## Restrições globais

- Não adicionar domínio de identidade, novos endpoints, migrações ou dependências de runtime.
- Documentação e comentários explicativos em português.
- Nenhum segredo real versionado; `servicos/auth-service/secrets/` deve permanecer ignorado pelo Git.
- O perfil `bootstrap` continua válido para a verificação sem banco.

## Foco da revisão

- Arquivo de senha ausente: `docker compose up` deve falhar antes de iniciar os contêineres.
- Banco ainda inicializando: a aplicação só inicia depois de `pg_isready` indicar prontidão.
- Banco indisponível antes da partida: a aplicação não deve aparecer como iniciada com sucesso; a falha deve ser visível no estado e nos logs do Compose.
- Reinício após `down`: um marcador persistido no banco deve continuar presente.
- `down -v`: o README deve deixar explícito que esse comando apaga os dados locais.

---

### Tarefa 1: Planejamento, cenários e configuração local

**Arquivos:**
- Modificar: `docs/issues/auth-service-02-compose.md`
- Modificar: `cofre/servicos/auth-service/decisoes-e-stack.md`
- Criar: `servicos/auth-service/src/main/resources/application-compose.properties`
- Modificar: `servicos/auth-service/.gitignore`
- Criar: `servicos/auth-service/scripts/verify-compose.sh`

**Interface:** o script recebe o diretório do serviço como contexto de execução e usa `docker compose` com `secrets/db_password` local; retorna zero somente quando os cenários de sucesso passam.

- [ ] Descrever na issue o propósito, cenário, resultado esperado e comando de cada verificação: segredo ausente, inicialização, HTTP, conexão, reinício e falha do banco.
- [ ] Registrar as imagens, o build em duas etapas, o perfil Spring e o segredo local na nota de decisões; ligar a issue e o desenho.
- [ ] Configurar `application-compose.properties` para importar a árvore de segredos e definir URL e usuário locais; ignorar `secrets/` no Git.
- [ ] Escrever o script de verificação para inicialização, saudação HTTP, consulta ao banco e persistência de marcador, sem apagar volumes automaticamente.
- [ ] Revisar manualmente os cenários e resultados; executar `docker compose config` e confirmar a falha pela ausência da infraestrutura.

### Tarefa 2: Infraestrutura mínima

**Arquivos:**
- Criar: `servicos/auth-service/Dockerfile`
- Criar: `servicos/auth-service/.dockerignore`
- Criar: `servicos/auth-service/compose.yaml`
- Usar: `servicos/auth-service/src/main/resources/application.properties`

**Interface:** `docker compose up --build -d` constrói e inicia `db` e `app`; `db` fornece PostgreSQL na rede interna, e `app` ativa o perfil Spring `compose`.

- [ ] Implementar Dockerfile com estágio de build baseado no Gradle Wrapper e estágio de execução com JRE 25.
- [ ] Implementar `.dockerignore` para excluir arquivos de ambiente, build local e metadados de editor.
- [ ] Implementar Compose com segredo de senha compartilhado, `pg_isready`, dependência `service_healthy`, volume nomeado e porta HTTP local.
- [ ] Executar `docker compose config`, o script da tarefa 1 e `./gradlew test`; corrigir apenas falhas dentro da issue.
- [ ] Confirmar nos logs que a aplicação iniciou com conexão real e que uma configuração inválida falha de modo visível.

### Tarefa 3: Orientação e revisão final

**Arquivos:**
- Modificar: `README.md`
- Modificar: `docs/issues/auth-service-02-compose.md`
- Revisar: `cofre/servicos/auth-service/decisoes-e-stack.md`

- [ ] Documentar criação de `secrets/db_password`, `up --build`, `ps`, `logs`, `down`, novo `up` e o efeito de `down -v`.
- [ ] Reexecutar a verificação manual de persistência e falha de conexão; registrar resultados e limites na issue local.
- [ ] Conferir `git diff --check`, `git status`, ausência de segredos e escopo do diff.
- [ ] Fazer commits restritos à issue, publicar a branch e abrir PR para `migration-micro-services` com `Refs #36`.
- [ ] Revisar o PR e corrigir problemas de escopo; aguardar aprovação do autor antes de integrar.
