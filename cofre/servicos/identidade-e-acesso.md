# Serviço de identidade e acesso

**Estado:** fronteira inicial aprovada; contratos REST e implementação pendentes.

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

- [Models — dados e regras dos modelos](identidade-e-acesso/models.md)
- [Services — regras de negócio e capacidades](identidade-e-acesso/services.md)
- [Contratos — exposição REST](identidade-e-acesso/contratos.md)
- [Decisões e stack — escolhas vigentes e pendências](identidade-e-acesso/decisoes-e-stack.md)

O [API Gateway](api-gateway.md) é uma proposta de entrada das chamadas
externas. Seus detalhes ainda não definem os contratos deste serviço.

Volte ao [índice do cofre](../00-indice.md).
