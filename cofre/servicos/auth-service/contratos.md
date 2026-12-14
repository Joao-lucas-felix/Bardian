# Contratos — auth-service

**Estado:** rota de verificação local existente; contratos de domínio pendentes.

Volte à [visão do serviço](../auth-service.md). Esta nota é a fonte para
os contratos HTTP. As regras de negócio estão em [Services](services.md), e o
significado dos dados está em [Models](models.md).

## Verificação do bootstrap

`GET /api/v1/greeting` aceita o parâmetro opcional `name` e devolve
`{"message":"Hello, <name>!"}` com status 200. Sem `name`, usa `World`.
A rota é pública para permitir a verificação local sem credenciais; não fornece
dados de conta nem autenticação. As demais rotas continuam protegidas enquanto
os contratos de domínio são definidos.

## Operações a especificar

| Operação | Acesso indicado | Contrato pendente |
| --- | --- | --- |
| Cadastro | Público | Método, caminho, entrada, saída e erros. |
| Login por email e senha | Público | Método, caminho, par de tokens, falhas e política de erros. |
| Consulta e edição da própria conta | Autenticado | Métodos, caminhos, campos, resposta e erros. |
| Alteração de senha | Titular autenticado | Entrada com senha atual, resposta e erros. |
| Solicitação e conclusão da recuperação | Público, mediante prova do link | Caminhos, prazo, uso único, resposta sem revelar existência da conta. |
| Renovação e logout | Mediante credencial adequada | Entradas, saídas, erros e semântica de sessão. |
| Promoção e moderação | `admin` | Caminhos, operações, campos, resposta e erros. |
| Publicação de chaves | A definir | URL do JWKS, disponibilidade, cache e rotação. |

O caminho `/pomote/{userID}` apareceu como rascunho e **não é contrato**;
a grafia e o desenho da operação precisam ser revistos. Também estão pendentes
as claims obrigatórias dos JWTs (`sub`, `iat` e `exp` são possibilidades),
emissor, destinatário, distinção entre access e refresh token e confirmação do
prazo de 15 minutos para o access token. O limite total de 12 horas da sessão
já está aprovado.

Ao definir cada operação, registrar método e caminho REST, autenticação,
parâmetros, corpo, resposta de sucesso, erros e exemplos verificáveis. Depois,
revisar os cenários com o autor antes de transformá-los em testes.
