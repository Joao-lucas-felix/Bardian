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
- Definir parâmetros de Argon2id, gestão e rotação de chaves, cache do JWKS e
  comportamento diante de indisponibilidade.
- Escolher tecnologia de envio de email e definir reenvio da prova de
  recuperação. Planejar backup, observabilidade e deploy.
- Confirmar regras ainda abertas de [Models](models.md) e [Services](services.md)
  antes dos testes e do código.

## Persistência na issue #37

O pacote `models` reúne o modelo persistido e a interface de repositório
associada no mesmo arquivo, como `AccountRecord` e `AccountRepository`.
O pacote `repositories` reúne os repositórios com implementação explícita
para contas, sessões e provas de recuperação. O resultado da renovação
(`RefreshOutcome`) acompanha o repositório de sessões.

O autor confirmou que uma conta pode acumular roles e que a issue cobre
credenciais locais. O esquema está em [Models](models.md#esquema-de-persistência-da-issue-37)
e [Services](services.md#operações-transacionais-da-issue-37).

- Foram aprovados UUIDs para conta e sessão, comparação de email sem distinção
  entre maiúsculas e minúsculas, e `common_user` como role inicial no cadastro.
- A migração usa instantes em `timestamptz`. As operações bloqueiam a
  linha da conta em transações concorrentes. O bloqueio por conta simplifica
  a ordenação entre criação, rotação e logout, com contenção entre sessões
  da mesma conta durante essas operações.
- Revogar a sessão afetada ao reapresentar um token consumido, inclusive em
  duplicação simultânea. Um retry legítimo também pode encerrar a sessão. O
  resultado de reutilização deve permitir confirmar a revogação no banco.
- `username` e `tag` são obrigatórios; nomes de exibição são opcionais. A tag
  inicial é gerada aleatoriamente pelo serviço e armazenada como quatro
  dígitos, preservando zeros à esquerda, como em `0042`.
- A camada de dados guarda as atribuições vigentes de roles. A autorização
  para alterar atribuições pertence à issue #38.
- A prova de recuperação expira em 30 minutos e cada conta pode ter uma única
  prova ativa. Manter provas até a expiração e sessões e identificadores de
  tokens consumidos até o prazo absoluto da sessão. A rotina periódica de
  limpeza e a política de backup pertencem à etapa operacional.

A [issue #38](../../../docs/issues/auth-service-04-servico.md) usa a camada de
dados para cadastro, login, gestão de conta e roles, renovação, logout e
recuperação. Ela define os parâmetros de Argon2id, emissão e validação dos
JWTs, JWKS, entrega de email e regras de autorização dos casos de uso.

### Cenários para revisão antes dos testes

| Cenário em PostgreSQL | Resultado esperado |
| --- | --- |
| Executar as migrações em banco vazio e iniciar novamente | O esquema é criado e o histórico do Flyway permanece consistente. |
| Inserir duas contas com username e tag iguais, depois repetir o email | A primeira combinação é aceita e o email duplicado é recusado. |
| Inserir uma tag com zero à esquerda e tentar gravar tags com tamanho ou caracteres inválidos | A tag válida conserva os quatro dígitos e as inválidas são recusadas. |
| Associar duas roles e repetir uma associação | A conta acumula as duas roles e o par repetido é recusado. |
| Persistir e consultar a credencial local | A persistência recebe o hash e a leitura da conta fica livre do segredo. |
| Rotacionar o mesmo token em duas transações independentes | No máximo uma rotação é aceita. A reapresentação do token consumido confirma a revogação da sessão afetada. |
| Renovar perto da expiração e após o prazo | A primeira rotação conserva a expiração original e a segunda é recusada. |
| Fazer logout com duas sessões e tentar renovar ambas | As duas renovações são recusadas após a confirmação do logout. |
| Consumir a mesma prova em duas transações ou tentar consumir uma prova expirada | Uma prova válida pode ser consumida uma vez e uma prova expirada é recusada. |
| Substituir a prova de recuperação de uma conta | A prova anterior deixa de ser utilizável imediatamente e só a nova pode ser consumida. |

Execute `./gradlew test` na raiz do serviço. Para incluir os cenários de
persistência, use um PostgreSQL de testes com esquema vazio e informe
`BARDIAN_TEST_PERSISTENCE=true`, `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME` e, quando exigida pelo banco,
`SPRING_DATASOURCE_PASSWORD`. O contexto aplica as migrações ao iniciar.
As verificações de bootstrap continuam disponíveis sem banco.
