# Contratos — auth-service

**Estado:** rota de verificação local existente. Publicação de chaves
implementada na issue #38. Contratos de domínio pendentes.

Volte à [visão do serviço](../auth-service.md). Esta nota é a fonte para
os contratos HTTP. As regras de negócio estão em [Services](services.md), e o
significado dos dados está em [Models](models.md).

## Verificação do bootstrap

`GET /api/v1/greeting` aceita o parâmetro opcional `name` e devolve
`{"message":"Hello, <name>!"}` com status 200. Sem `name`, usa `World`.
A rota é pública para permitir a verificação local sem credenciais; não fornece
dados de conta nem autenticação.

## Publicação de chaves

`GET /.well-known/jwks.json` é público. Com chave provisionada, devolve
status 200, JSON no formato `{"keys":[...]}` e
`Cache-Control: public, max-age=300`. Cada chave contém somente `kty` (`RSA`),
`kid`, `use` (`sig`), `alg` (`RS256`), `n` e `e`. A seleção das chaves
publicadas segue as [regras de provisionamento e rotação](decisoes-e-stack.md#provisionamento-e-rotação-rsa).

## Operações a especificar

| Operação | Acesso indicado | Contrato pendente |
| --- | --- | --- |
| Cadastro | Público | Método, caminho, entrada, saída e erros. |
| Login por email e senha | Público | Método, caminho, par de tokens, falhas e política de erros. |
| Consulta e edição da própria conta | Autenticado | Métodos, caminhos, campos, resposta e erros. |
| Alteração de senha | Titular autenticado | Entrada com senha atual, resposta e erros. |
| Solicitação e conclusão da recuperação | Público, mediante prova do link | Caminhos, prazo, uso único, resposta sem revelar existência da conta. |
| Renovação e logout | Mediante credencial adequada | Entradas, saídas e erros HTTP. Ver [contrato interno](services.md#renovação-e-logout-na-issue-38). |
| Promoção e moderação | `admin` | Caminhos, operações, campos, resposta e erros. |

O caminho `/pomote/{userID}` apareceu como rascunho e **não é contrato**;
a grafia e o desenho da operação precisam ser revistos. Os
[perfis JWT aprovados](decisoes-e-stack.md#perfis-jwt-do-login) definem
as claims, as finalidades e os prazos do par de tokens.

Ao definir cada operação, registrar método e caminho REST, autenticação,
parâmetros, corpo, resposta de sucesso, erros e exemplos verificáveis. Depois,
revisar os cenários com o autor antes de transformá-los em testes.
