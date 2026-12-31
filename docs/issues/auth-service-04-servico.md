# auth-service: implementar regras e configuração do serviço

**GitHub:** [#38](https://github.com/Joao-lucas-felix/Bardian/issues/38)
## Dependência

Bloqueada por [#37](https://github.com/Joao-lucas-felix/Bardian/issues/37).

## Objetivo

Implementar os casos de uso de identidade e acesso sobre a persistência da issue anterior, antes de expor uma API REST. O serviço reúne autenticação,
contas, credenciais, roles e ciclo de vida dos tokens.

## Configuração e decisões aprovadas

- Kotlin, Spring Boot, Spring Security e Gradle com Kotlin DSL.
- PostgreSQL com Spring Data JDBC e Flyway SQL, fornecidos pela camada de dados.
- Login por email e senha, com endpoints próprios planejados; não usar Spring
  Authorization Server nesta etapa.
- Senhas derivadas com Argon2id via `PasswordEncoder` do Spring Security.
- Access e refresh tokens JWT assinados com RS256. Chave privada restrita ao
  emissor; chaves públicas disponíveis por JWKS.
- Serviços consumidores validam access tokens localmente. Refresh tokens são
  aceitos somente pelo serviço de identidade, que consulta o estado da sessão.
- Sessões duram no máximo 12 horas desde sua criação; renovação rotaciona o
  refresh token sem prorrogar esse limite. Logout impede renovação em todas as
  sessões da conta; access tokens já emitidos permanecem válidos até expirar.

## Trabalho previsto

- [ ] Fechar no cofre os comportamentos, contratos internos e cenários de
  sucesso/falha antes de escrever testes e código.
- [ ] Implementar cadastro, login, consulta/atualização dos dados da própria
  conta, troca de senha e administração de roles conforme regras aprovadas.
- [ ] Implementar emissão e validação dos dois tipos de JWT, com separação
  explícita de finalidade, e publicação do material público por JWKS.
- [ ] Implementar renovação transacional, rejeição do token consumido,
  detecção de reutilização suspeita e logout de todas as sessões.
- [ ] Implementar recuperação de senha por link único enviado por email, com
  prova de uso único e expiração; definir antes como lidar com falhas e reenvio.
- [ ] Escrever testes primeiro e revisar manualmente os cenários. Cobrir
  credenciais inválidas, autorização, rotação, concorrência, revogação,
  recuperação e falhas de banco/email.
- [ ] Documentar responsabilidades, parâmetros, erros e decisões em português.

## Critérios de aceitação

- [ ] Credenciais inválidas não emitem tokens; hash da senha não é exposto.
- [ ] Um refresh token aceito produz novo par de tokens e deixa de servir para
  nova renovação; duas chamadas simultâneas não emitem dois pares.
- [ ] Renovação preserva o término original da sessão de 12 horas.
- [ ] Logout impede novas renovações em todas as sessões da conta.
- [ ] Tokens têm assinatura verificável com as chaves públicas do JWKS, sem
  publicar a chave privada; refresh token não é tratado como access token.
- [ ] Recuperação usa prova temporária uma única vez e não revela a existência
  de uma conta para emails desconhecidos.
- [ ] Testes e validação manual cobrem os fluxos aprovados.

## Planejamento dos incrementos finais

As regras dos casos de uso e as escolhas técnicas estão no cofre. O
[plano de conclusão](auth-service-04-plano-final.md) reúne os cenários de
teste para revisão antes da implementação.

## Referências

[Services](../../cofre/servicos/auth-service/services.md),
[Models](../../cofre/servicos/auth-service/models.md) e
[decisões e stack](../../cofre/servicos/auth-service/decisoes-e-stack.md).
