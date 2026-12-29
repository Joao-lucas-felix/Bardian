# Models — auth-service

**Estado:** esquema inicial implementado na issue #37; contratos de domínio pendentes.

Volte à [visão do serviço](../auth-service.md).

## Conta

| Dado                       | Significado e regra atual                                                          | Estado                                                     |
| -------------------------- | ---------------------------------------------------------------------------------- | ---------------------------------------------------------- |
| `id`                       | Identificador estável e único da conta.                                            | Aprovado como identificador inequívoco.                    |
| `email`                    | Endereço usado no login e na recuperação; não pode se repetir.                     | Aprovado; formato e confirmação de titularidade pendentes. |
| `username`                 | Nome público obrigatório e pesquisável; pode se repetir.                           | Aprovado.                                                  |
| `tag`                      | Código obrigatório de quatro dígitos decimais; pode se repetir.                    | Aprovado.                                                  |
| `first_name`, `last_name`  | Dados opcionais de exibição da conta.                                              | Validações de conteúdo pendentes.                          |
| `created_at`, `updated_at` | Instantes de criação e atualização da conta.                                       | Propostos; formato e regras pendentes.                     |
| password                   | Segredo recebido na entrada, nunca devolvido ou armazenado em texto simples.       | Argon2id aprovado para o hash; parâmetros pendentes.       |
|                            |                                                                                    |                                                            |

`username#tag` pode corresponder a várias contas. A busca deve permitir
distingui-las pelo `id`; a composição textual não é chave de identidade. A
separação futura de dados de perfil não está definida.

## Roles

Uma conta pode acumular roles. A proposta de persistência usa um catálogo e
uma associação muitos-para-muitos, com unicidade por par conta–role.

`admin` e `common_user` distinguem acesso administrativo e comum. O cadastro
atribui `common_user`. As regras de remoção de roles aguardam definição. A
primeira conta `admin` será criada por um script de inicialização, conforme
orientação do autor; o mecanismo segue aberto.

## Sessão e tokens

Uma sessão tem limite total aprovado de **12 horas** desde sua criação.
Renová-la não reinicia esse prazo. A rotação de refresh token exige que o
serviço conheça a sessão, o token ativo da sequência e seu estado de revogação;
o esquema registra identificadores UUID dos refresh tokens. O refresh token
será JWT. O access token também será JWT e conterá identidade e roles,
com claims exatas ainda pendentes. Seu prazo de **15 minutos** é proposta a
confirmar no contrato.

Veja [Services](services.md) para o ciclo de vida e [Contratos](contratos.md)
para futuras representações REST.

## Esquema de persistência da issue #37

| Registro | Campos e restrições propostos |
| --- | --- |
| Conta | UUID, email, username, tag, nomes de exibição e instantes em `timestamptz`. Aplicar unicidade no banco ao email sem distinguir maiúsculas de minúsculas. A combinação de username e tag admite duplicatas. |
| Credencial local | Uma por conta, com referência à conta e hash Argon2id. A credencial fica em registro próprio. A senha em claro existe apenas na entrada do fluxo que produz o hash. |
| Sessão | UUID, referência à conta, instantes de criação, expiração absoluta e revogação, e identificador do refresh token ativo. A rotação conserva a expiração original. |
| Refresh token consumido | Identificador único do token e referência à sessão. Guardar até a expiração absoluta. Se o refresh token for JWT, usar seu `jti` após validação. |
| Prova de recuperação | Referência à conta, hash único de uma prova aleatória, expiração e instante de consumo. A validade é de 30 minutos. Só uma prova pode estar ativa por conta. O consumo precisa ser atômico. |

O modelo da #37 contempla credenciais locais. Veja as [decisões de persistência](decisoes-e-stack.md#persistência-na-issue-37) para as escolhas em revisão e as [operações transacionais](services.md#operações-transacionais-da-issue-37) para o ciclo de vida.
