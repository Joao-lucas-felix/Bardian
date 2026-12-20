# Decisões e stack — auth-service

**Estado:** escolhas abaixo aprovadas pelo autor; os itens finais seguem pendentes.

Volte à [visão do serviço](../auth-service.md). Esta nota registra a
configuração vigente necessária para planejar e implementar o serviço.

## Fronteira e integração

- Um serviço inicial reúne autenticação, contas e roles gerais. A autorização
  sobre um recurso de domínio pertence ao serviço que o mantém.
- Os serviços de destino validam localmente access tokens JWT com chave
  pública, sem consultar identidade a cada chamada. Access tokens emitidos
  podem durar até expirar após um evento de revogação.
- O serviço de identidade faz a rotação do refresh token a cada renovação.
  Reutilização suspeita encerra a sessão afetada; logout encerra a capacidade
  de renovar em todas as sessões da conta. O prazo total é 12 horas.

## Stack aprovada

| Área | Escolha vigente |
| --- | --- |
| Linguagem e API | Kotlin; Spring Boot com Spring Web (MVC) e Spring Security. |
| Autenticação | Endpoints próprios de login e emissão de JWT. |
| Persistência | PostgreSQL com Spring Data JDBC. |
| Build e migrações | Gradle com Kotlin DSL; Flyway com SQL versionado. |
| Senhas | Argon2id pelo `PasswordEncoder` do Spring Security. |
| JWT e chaves | Assinatura assimétrica RS256; publicação de chaves públicas por JWKS. |

Para o bootstrap da [issue #35](../../../docs/issues/auth-service-01-bootstrap.md),
o autor confirmou em 14/12/2026: Spring Boot **4.2.0**, Kotlin **2.4.21**,
Java **25** e Gradle **9.9.4**. O projeto foi gerado pelo Spring Initializr.
O perfil `bootstrap` inicia o contexto sem conexão com o banco apenas nesta
etapa; a configuração de conexão real será exercitada na issue #36.
O gerador incluiu Spring Web, Security, Data JDBC e Flyway, além do driver
PostgreSQL. O módulo `flyway-database-postgresql` habilita as migrações nesse
banco; `kotlin-reflect` e `jackson-module-kotlin` apoiam, respectivamente, a
integração das classes Kotlin com o framework e a serialização JSON. Os
starters de teste correspondentes e `kotlin-test-junit5` sustentam os testes
de contexto e os futuros testes de cada camada. O perfil padrão recebe URL,
usuário e senha pelas variáveis de ambiente reconhecidas pelo framework.

Na [issue #36](../../../docs/issues/auth-service-02-compose.md), o autor aprovou
um Dockerfile em duas etapas, com `eclipse-temurin:25-jdk-noble` para construir
e `eclipse-temurin:25-jre-noble` para executar o serviço. O PostgreSQL local
usa `postgres:17.12-trixie` e volume nomeado. O perfil
`application-compose.properties` concentra URL JDBC e usuário do ambiente
local. A senha fica em `servicos/auth-service/secrets/db_password`, ignorada
pelo Git, montada nos dois contêineres como segredo do Compose. O Spring
importa esse arquivo por `configtree`; o PostgreSQL usa `POSTGRES_PASSWORD_FILE`.
As tags do Temurin recebem correções da versão 25 quando a imagem é reconstruída.

O serviço próprio foi escolhido para manter as capacidades de identidade sob
controle do projeto. A validação local evita dependência síncrona do emissor em
cada requisição protegida. PostgreSQL permite estudar a consistência da
rotação concorrente; o mecanismo concreto ainda requer desenho e teste.

## Pendências para implementação

- Fechar os [contratos REST](contratos.md), as claims, o prazo do access token e
  a distinção verificável entre tipos de JWT.
- Definir transação de renovação concorrente, critério de reutilização
  suspeita e representação da revogação.
- Definir parâmetros de Argon2id, gestão e rotação de chaves, cache do JWKS e
  comportamento diante de indisponibilidade.
- Escolher tecnologia de envio de email e definir validade e uso do link de
  recuperação; planejar backup, observabilidade e deploy.
- Confirmar regras ainda abertas de [Models](models.md) e [Services](services.md)
  antes dos testes e do código.
