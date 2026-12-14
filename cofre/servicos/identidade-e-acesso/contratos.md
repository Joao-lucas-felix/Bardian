# Contratos — identidade e acesso

**Estado:** exposição REST prevista; nenhum método, caminho, payload ou código
de resposta está aprovado.

Volte à [visão do serviço](../identidade-e-acesso.md). Esta nota é a fonte para
os contratos HTTP. As regras de negócio estão em [Services](services.md), e o
significado dos dados está em [Models](models.md).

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
