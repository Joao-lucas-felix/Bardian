# auth-service

**Estado:** fronteira inicial aprovada; bootstrap e ambiente local implementados;
camada de dados em revisão na [issue #37](../../docs/issues/auth-service-03-dados.md);
contratos de domínio pendentes.

Este microserviço reúne autenticação, contas, credenciais, roles gerais e o
ciclo de vida dos tokens. Ele identifica a pessoa e emite JWTs. Cada serviço
dono de um recurso decide se uma pessoa identificada pode operar sobre ele.

## Recursos e capacidades

- Contas, credenciais e roles gerais.
- Sessões, access tokens e refresh tokens.
- Cadastro, login, gestão da conta e da senha, recuperação de acesso,
  renovação e logout.

## Stack aprovada

Kotlin, Spring Boot com Spring Web e Spring Security, PostgreSQL com Spring
Data JDBC, Gradle com Kotlin DSL e Flyway com SQL versionado. Senhas usam
Argon2id; JWTs usam RS256 com chaves públicas publicadas por JWKS.

## Índice do serviço

- [Models — dados e regras dos modelos](auth-service/models.md)
- [Services — regras de negócio e capacidades](auth-service/services.md)
- [Contratos — exposição REST](auth-service/contratos.md)
- [Decisões e stack — escolhas vigentes e pendências](auth-service/decisoes-e-stack.md)

O [API Gateway](api-gateway.md) é uma proposta de entrada das chamadas
externas. Seus detalhes ainda não definem os contratos deste serviço.

A [rota de saudação](auth-service/contratos.md) verifica a execução local do
bootstrap. Ela não representa uma operação de identidade.
O [ambiente local](auth-service/decisoes-e-stack.md) executa o serviço e o banco
com dados persistentes para apoiar os próximos incrementos.

Volte ao [índice do cofre](../00-indice.md).
