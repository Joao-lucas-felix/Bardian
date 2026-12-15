# auth-service: subir Spring e PostgreSQL com Compose

**GitHub:** [#36](https://github.com/Joao-lucas-felix/Bardian/issues/36)

## Dependência

[#35](https://github.com/Joao-lucas-felix/Bardian/issues/35) foi concluída antes desta etapa.

## Objetivo

Fornecer um ambiente local reproduzível que inicie o microserviço Spring e o PostgreSQL por um único comando Compose, sem implementar ainda o domínio de identidade.

## Trabalho previsto

- [x] Definir com o autor as versões das imagens, a estratégia de build da aplicação e a política de configuração local; registrar as escolhas necessárias em `cofre/servicos/auth-service/decisoes-e-stack.md`.
- [x] Criar Dockerfile para construir e executar a aplicação Spring e um `compose.yaml` com aplicação e PostgreSQL.
- [x] Configurar a conexão JDBC no perfil `application-compose.properties` e ler a senha de um segredo local compartilhado com PostgreSQL; orientar o uso no README sem credenciais reais no Git.
- [x] Persistir os dados do PostgreSQL em volume nomeado e aguardar sua prontidão antes da inicialização da aplicação.
- [x] Documentar comandos para subir, acompanhar logs, parar e reiniciar o ambiente, incluindo o efeito esperado sobre o volume.
- [x] Revisar os cenários de verificação antes dos arquivos de infraestrutura e executar a validação manual depois.

## Critérios de aceitação

- [x] Um comando Compose constrói e inicia a aplicação e o PostgreSQL.
- [x] A aplicação estabelece conexão com o banco sem depender de endereço ou senha fixados no código.
- [x] A inicialização é reproduzível após parar e iniciar novamente; os dados do volume são preservados.
- [x] Falha de configuração ou indisponibilidade do banco é observável nos logs e não é apresentada como inicialização bem-sucedida.
- [x] README e arquivos de configuração Spring permitem reproduzir o fluxo local sem publicar segredos.

## Cenários de verificação antes da infraestrutura

Cada cenário abaixo descreve o propósito, a ação e o resultado esperado. O
script `servicos/auth-service/scripts/verify-compose.sh` automatiza o fluxo
positivo. Falhas deliberadas são conferidas separadamente para não alterar o
estado do volume durante a rotina normal.

| Cenário | Ação | Resultado esperado |
| --- | --- | --- |
| Segredo ausente | Executar `docker compose up -d` sem `secrets/db_password`. | Compose falha; nenhum serviço aparece como iniciado com sucesso. |
| Inicialização e prontidão | Executar `docker compose up --build -d` com o segredo local. | `db` fica saudável antes de `app`; ambos aparecem em `docker compose ps`. |
| HTTP | Solicitar `GET /api/v1/greeting?name=Joao`. | Status 200 e mensagem `Hello, Joao!`. |
| Conexão real | Executar `SELECT 1` pelo `psql` no contêiner do banco e conferir os logs de inicialização do Spring/Flyway. | Consulta retorna `1`; aplicação está ativa no perfil `compose` sem erro de conexão. |
| Persistência | Gravar marcador de teste no PostgreSQL, executar `docker compose down`, novo `up -d` e consultar o marcador. | Marcador permanece; o volume nomeado é reutilizado. |
| Banco indisponível | Parar `db` e tentar iniciar `app` novamente. | A aplicação não é apresentada como inicializada com sucesso; a falha fica visível no estado ou nos logs. |

O teste de persistência cria e remove somente uma tabela técnica de verificação,
sem definir modelos de identidade. `docker compose down -v` apaga o volume e
fica fora do script para evitar perda acidental de dados locais.

## Resultado da verificação local

Em 15/12/2026, `docker compose config --quiet` e `./gradlew test --no-daemon`
terminaram com código 0. O script `bash scripts/verify-compose.sh` retornou
`Compose: HTTP, PostgreSQL e persistência verificados.` depois de construir a
imagem e reiniciar os contêineres. Os logs mostraram conexão JDBC estabelecida
e o Flyway acessando o banco; não há migrações de domínio nesta etapa.

Com o banco parado e a aplicação reiniciada, ela encerrou com código 1 e
registrou falha de conexão. Sem `secrets/db_password`, `docker compose up -d`
retornou código 1 porque não conseguiu montar o segredo. Após restaurar o
arquivo, ambos os contêineres ficaram ativos, o banco saudável e a saudação
HTTP voltou a responder 200. O volume não foi removido.

## Limites

Esta issue prepara o ambiente de desenvolvimento. Ela não define deploy de produção, backup, esquema de contas, endpoints de negócio ou tecnologia de envio de email.

## Referências

[Visão do serviço](../../cofre/servicos/auth-service.md) e [decisões e stack](../../cofre/servicos/auth-service/decisoes-e-stack.md).
