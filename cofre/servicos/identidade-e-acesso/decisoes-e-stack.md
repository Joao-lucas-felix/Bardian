# Decisões e stack — identidade e acesso

**Estado:** escolhas abaixo aprovadas pelo autor; os itens finais seguem pendentes.

Volte à [visão do serviço](../identidade-e-acesso.md). Esta nota registra a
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
