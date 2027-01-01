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

- Definir a resposta dos serviços consumidores diante da indisponibilidade
  do JWKS e o procedimento operacional de invalidação dos caches.
- Configurar o destino de recuperação por ambiente. Planejar backup,
  observabilidade e deploy.
- Confirmar regras ainda abertas de [Models](models.md) e [Services](services.md)
  antes dos testes e do código.

## Primeiro administrador

**Implementado na issue #38.** Um bean de configuração executa a inserção
inicial do administrador no banco durante a inicialização. O usuário e a
senha vêm de variáveis de ambiente. A senha é persistida conforme a
[política de credenciais](#credencial-no-cadastro).
O usuário informado é o email de login. Uma variável própria informa o
username público. O cadastro gera a tag e deixa os nomes opcionais vazios.
O bean exige habilitação explícita e executa após as migrações, fora do
perfil de bootstrap. Configuração inválida impede a inicialização.

A transação serializa o provisionamento entre instâncias no banco. Com
um administrador existente, preserva contas, credenciais e sessões. Sem
administrador, cria conta, hash e roles common_user e admin em conjunto.
Uma colisão de email com conta comum cancela a inicialização.
A auditoria persistida e a moderação de perfis ficam para outra etapa.
O [plano de conclusão](../../../docs/issues/auth-service-04-plano-final.md#primeiro-administrador)
registra os cenários aprovados.

Para habilitar no ambiente do processo, use
`BARDIAN_AUTH_INITIAL_ADMIN_ENABLED=true` e defina
`BARDIAN_AUTH_INITIAL_ADMIN_EMAIL`, `BARDIAN_AUTH_INITIAL_ADMIN_USERNAME` e
`BARDIAN_AUTH_INITIAL_ADMIN_PASSWORD`.

## Entrega da recuperação na issue #38

**Implementado.** O serviço recebe os pedidos de
recuperação em uma fila assíncrona em memória e envia por uma porta com
adaptador SMTP configurável. A aceitação da fila independe da existência
da conta. Indisponibilidade da fila deve produzir o mesmo resultado para
endereços conhecidos e desconhecidos. Reinícios podem descartar pedidos
pendentes. A URL de destino usa base HTTPS configurada pelo ambiente.

A prova usa 32 bytes aleatórios de fonte criptográfica. O serviço persiste
apenas seu resumo SHA-256. As regras de [emissão, reenvio e
consumo](services.md#recuperação-na-issue-38) pertencem ao caso de uso.

Ative com `BARDIAN_AUTH_RECOVERY_ENABLED=true`, informe
`BARDIAN_AUTH_RECOVERY_FROM` e `BARDIAN_AUTH_RECOVERY_URL` e configure a
conexão SMTP pelas propriedades `spring.mail` do ambiente.

## Credencial no cadastro

Para o [cadastro da issue #38](services.md#cadastro-na-issue-38), o autor
aprovou os parâmetros padrão do codificador Argon2id do Spring Security.
O serviço entrega ao codificador a senha normalizada conforme o contrato
interno. O codificador usa Bouncy Castle em execução. A credencial persistida
contém somente o hash codificado. Na gravação concorrente, o serviço traduz
especificamente a violação do índice `accounts_email_unique` para o resultado
de email duplicado.

## Perfis JWT do login

**Aprovados pelo autor para a issue #38.** O [login interno](services.md#login-na-issue-38)
emite dois JWTs assinados com RS256. Ambos têm `kid` para identificar a
chave. O cabeçalho assinado `typ` vale `bardian-access+jwt` para acesso e
`bardian-refresh+jwt` para renovação.

A implementação usa Nimbus JOSE + JWT via dependência JOSE do Spring
Security. O emissor interno recebe o identificador da chave e o par RSA.
Os testes fornecem uma chave efêmera e um relógio fixo.

| Claim | Access token | Refresh token |
| --- | --- | --- |
| `iss` | Emissor configurado por ambiente. | Mesmo emissor. |
| `sub` | UUID da conta. | UUID da conta. |
| `aud` | Identificador da API de destino, inicialmente `bardian-auth-api`. | `bardian-auth-refresh`. |
| `iat` | Instante da emissão. | Instante da emissão ou da rotação. |
| `exp` | O menor valor entre 15 minutos após a emissão e o fim da sessão. | Fim original da sessão, no máximo 12 horas após sua criação. |
| `jti` | UUID próprio do access token. | UUID do refresh token, registrado como identificador ativo da sessão. A rotação atribui um novo UUID. |
| `sid` | UUID da sessão. | UUID da sessão. |
| `roles` | Lista das roles gerais da conta no momento da emissão. | Ausente. A renovação consulta as roles atuais antes de emitir outro access token. |

Cada validador exige a combinação de `typ` e `aud` do seu perfil e verifica
algoritmo, assinatura, emissor, expiração e claims obrigatórias. O serviço
de destino valida o access token localmente e só então usa as roles
assinadas. Uma mudança posterior de role pode levar até a expiração do
token para surtir efeito nesse serviço.

Na renovação, o serviço de identidade também verifica se a sessão pertence
à conta e aplica as [regras de rotação e revogação](services.md#operações-transacionais-da-issue-37).
O material de assinatura segue o [provisionamento aprovado](#provisionamento-e-rotação-rsa).

## Provisionamento e rotação RSA

**Decisão aprovada e implementada na issue #38.** Provisionar fora da aplicação um
par RSA de 3072 bits por chave. A chave privada ativa fica em PEM PKCS#8,
montada como segredo somente leitura no serviço. O arquivo público JWKS é
separado e pode conter a chave ativa, a próxima e as anteriores em validação.
Cada chave tem um `kid` distinto. O perfil de execução falha ao iniciar se
faltar configuração, se houver IDs duplicados ou se a privada não corresponder
à chave pública do `kid` ativo. O perfil de verificação local pode iniciar
sem material de assinatura.

Ao executar com assinatura, defina estas propriedades no ambiente da
aplicação. Os caminhos podem ser absolutos ou URIs `file:`.

| Propriedade | Valor |
| --- | --- |
| `bardian.auth.signing.enabled` | `true` para carregar as chaves e servir o JWKS. |
| `bardian.auth.signing.issuer` | Identificador do emissor no ambiente. |
| `bardian.auth.signing.active-kid` | Identificador da chave que assina novos tokens. |
| `bardian.auth.signing.private-key` | Caminho do PEM PKCS#8 montado como segredo somente leitura. |
| `bardian.auth.signing.public-jwks` | Caminho do JWKS público. Cada chave RSA declara `kid`, `use: sig` e `alg: RS256`. |

Os arquivos são lidos na inicialização. Aplique cada fase da rotação
com uma nova inicialização das instâncias usando os arquivos dessa fase.

A rotação é manual. Primeiro, publicar a próxima chave pública e aguardar
5 minutos após todas as instâncias servirem o conjunto atualizado. Em seguida,
ativar a nova chave privada e seu `kid` em todas as instâncias. Apenas a ativa
assina novos tokens. As públicas anteriores continuam disponíveis para
validação até 12 horas e 5 minutos após a última assinatura com a chave
antiga. Essa margem operacional não altera a expiração dos JWTs. A chave
privada anterior pode sair do ambiente ativo após a troca.

Em caso de comprometimento, retirar a chave pública imediatamente e
invalidar o cache dos validadores. O [contrato JWKS](contratos.md#publicação-de-chaves)
define o endereço e o cache HTTP.

## Persistência na issue #37

O pacote `models` reúne o modelo persistido e a interface de repositório
associada no mesmo arquivo, como `AccountRecord` e `AccountRepository`.
O pacote `repositories` reúne os repositórios com implementação explícita
para contas, sessões e provas de recuperação. O resultado da renovação
(`RefreshOutcome`) acompanha o repositório de sessões. Os resultados do
caso de uso estão no [contrato interno](services.md#renovação-e-logout-na-issue-38).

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
recuperação. Ela usa a configuração de [Argon2id aprovada](#credencial-no-cadastro)
e abrange emissão e validação dos JWTs, JWKS, entrega de email e regras de
autorização dos casos de uso.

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

## Transporte web na issue #39

A escolha do cookie HttpOnly restringe a leitura do refresh token pelo JavaScript. O [contrato de transporte](contratos.md#transporte-de-tokens-no-navegador) define a entrega, a rotação, o logout e a proteção CSRF.

Na #39, a API adota Problem Details com código estável para separar o
tratamento pelo cliente da mensagem de exibição. A rota dedicada entrega
a prova CSRF sem exigir leitura dos cookies pelo cliente. Os nomes, caminhos
e respostas ficam em [Contratos](contratos.md#cookie-e-a-prova-csrf).
