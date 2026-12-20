# Ambiente local do auth-service com Compose

## Intenção e escopo

Permitir que uma pessoa inicie o `auth-service` e o PostgreSQL para desenvolvimento
local com `docker compose up --build`, sem construir o projeto previamente no host.
O incremento atende à [issue #36](../../issues/auth-service-02-compose.md). Não
inclui modelos de identidade, rotas de negócio, backup ou implantação.

## Abordagens e decisão

- **Escolhida pelo autor em 15/12/2026:** Dockerfile em duas etapas. Uma imagem
  Eclipse Temurin 25 com JDK executa o Gradle Wrapper e produz o JAR; outra,
  com JRE, executa somente o artefato. A construção inicial custa mais tempo,
  mas o comando Compose funciona sem Java ou Gradle instalados no host.
- Compilar no host e copiar o JAR reduziria o tempo de construção da imagem,
  porém exigiria um passo prévio fora do Compose.

O autor substituiu o uso de `.env` pelos arquivos de configuração padrão do
Spring. A configuração não sigilosa ficará em `application-compose.properties`.
O PostgreSQL e o Spring lerão a mesma senha de um arquivo local ignorado pelo
Git, montado como segredo do Compose; o Spring importará o segredo como árvore
de configuração. Isso evita duplicar a senha em dois arquivos.

As imagens de referência são `eclipse-temurin:25-jdk-noble`,
`eclipse-temurin:25-jre-noble` e `postgres:17.12-trixie`. As tags do Temurin
acompanham correções da versão 25; por isso um rebuild posterior pode obter
uma revisão diferente. O PostgreSQL fica na versão 17.12 para evitar uma troca
silenciosa de versão do banco no volume local.

## Comportamento esperado

- `compose.yaml` inicia o PostgreSQL em volume nomeado e só inicia a aplicação
  após o teste de prontidão do banco.
- `application-compose.properties` define a URL JDBC e o usuário do ambiente
  local. A senha vem de `secrets/db_password`, criado localmente e ignorado
  pelo Git; o Compose monta esse arquivo nos dois contêineres. O perfil
  `compose` é ativado somente no contêiner da aplicação.
- A configuração padrão da aplicação continua sem valores de conexão fixados no
  código; o perfil `bootstrap` continua disponível para testes da base sem banco.
- A rota pública de saudação comprova que a aplicação atende HTTP após a
  conexão. Credenciais ausentes ou banco indisponível devem resultar em falha
  visível, nunca em sucesso aparente da aplicação.
- `docker compose down` preserva o volume; `docker compose down -v` o apaga.

## Riscos e verificação

O primeiro build baixa imagens e dependências e pode demorar. O arquivo de
segredo local precisa existir antes de subir o ambiente. A verificação abrange
configuração do Compose, build, inicialização, HTTP, conexão real com
PostgreSQL, reinício com persistência e falhas de segredo e conexão. Os
cenários e seus resultados serão descritos antes da infraestrutura e revisados
manualmente antes da implementação.
