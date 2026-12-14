# Models — identidade e acesso

**Estado:** dados propostos e algumas regras aprovadas; esquema de persistência pendente.

Volte à [visão do serviço](../identidade-e-acesso.md).

## Conta

| Dado                       | Significado e regra atual                                                          | Estado                                                     |
| -------------------------- | ---------------------------------------------------------------------------------- | ---------------------------------------------------------- |
| `id`                       | Identificador estável e único da conta.                                            | Aprovado como identificador inequívoco.                    |
| `email`                    | Endereço usado no login e na recuperação; não pode se repetir.                     | Aprovado; formato e confirmação de titularidade pendentes. |
| `username`                 | Nome público pesquisável; pode se repetir.                                         | Aprovado.                                                  |
| `tag`                      | Filtro textual adicional na busca; pode se repetir, inclusive junto do `username`. | Aprovado.                                                  |
| `first_name`, `last_name`  | Dados de exibição da conta.                                                        | Propostos; validações pendentes.                           |
| `created_at`, `updated_at` | Instantes de criação e atualização da conta.                                       | Propostos; formato e regras pendentes.                     |
| password                   | Segredo recebido na entrada, nunca devolvido ou armazenado em texto simples.       | Argon2id aprovado para o hash; parâmetros pendentes.       |
|                            |                                                                                    |                                                            |

`username#tag` pode corresponder a várias contas. A busca deve permitir
distingui-las pelo `id`; a composição textual não é chave de identidade. A
separação futura de dados de perfil não está definida.

## Roles

`admin` e `common_user` foram mencionadas para distinguir acesso
administrativo e comum. A grafia, a role concedida no cadastro, a remoção de
roles e sua representação persistida ainda precisam de confirmação. A
primeira conta `admin` será criada por um script de inicialização, conforme
orientação do autor; o mecanismo segue aberto.

## Sessão e tokens

Uma sessão tem limite total aprovado de **12 horas** desde sua criação.
Renová-la não reinicia esse prazo. A rotação de refresh token exige que o
serviço conheça a sessão, o token ativo da sequência e seu estado de revogação;
o formato desses registros ainda não foi definido. O refresh token foi
proposto como JWT. O access token também é JWT e contém identidade e role,
com claims exatas ainda pendentes. Seu prazo de **15 minutos** é proposta a
confirmar no contrato.

Veja [Services](services.md) para o ciclo de vida e [Contratos](contratos.md)
para futuras representações REST.
