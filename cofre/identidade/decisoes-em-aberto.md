# Decisões de identidade e acesso

**Estado:** registro de planejamento. Somente o uso de JWT como formato de
token foi indicado pelo autor; os itens abaixo permanecem abertos. Esta nota
concentra as escolhas que afetam a [autenticação](../servicos/autenticacao-jwt.md),
os [fluxos](fluxos-de-autenticacao.md), [usuários e roles](usuarios-e-roles.md) e
o [API Gateway](../servicos/api-gateway.md).

| Decisão | Por que importa | Estado |
| --- | --- | --- |
| Reunir autenticação, contas e roles em um serviço ou separar capacidades | Define propriedade dos dados e integrações necessárias. | Em aberto; há proposta de começar reunindo identidade e acesso. |
| Método de autenticação e entrada | Determina credenciais, recuperação e cenários de falha. | Em aberto. |
| Escopo de cadastro, perfil e administração de contas | Evita confundir dados de acesso com dados de apresentação da pessoa. | Em aberto. |
| Significado, alcance e atribuição das roles | Define quem pode executar cada operação e quem pode alterar permissões. | Em aberto. |
| Autorização sobre recursos de domínio | Exige decidir que dados cada serviço usa para permitir ou negar uma ação. | Em aberto; proposta de manter a decisão junto ao dono do recurso. |
| Conteúdo, validade e ciclo de vida dos JWTs | Afeta segurança, renovação e encerramento de acesso. | Em aberto. |
| Local e regras de validação do JWT | Define a relação entre Gateway, autenticação e serviços de destino. | Em aberto. |
| Contratos de requisição, resposta e erro | Permite escrever testes de contrato e integrar os serviços. | Em aberto. |

JWT é um formato de afirmações, não uma arquitetura completa de autenticação;
a [RFC 7519](https://www.rfc-editor.org/rfc/rfc7519.html) define o formato, e a
[RFC 8725](https://www.rfc-editor.org/rfc/rfc8725.html) reúne práticas de
segurança para seu uso. Nenhuma tecnologia, biblioteca ou algoritmo foi
selecionado por esta nota.

## Ordem de resolução proposta

1. Definir os casos de uso e as roles realmente necessários à primeira etapa.
2. Decidir a fronteira entre autenticação, contas, Gateway e serviços de domínio.
3. Definir o contrato mínimo de identidade e as regras de aceitação de tokens.
4. Escrever os cenários de teste e validar manualmente o planejamento com o
   autor antes de implementar.

Quando uma escolha for aprovada, substituir **Em aberto** pela decisão, data,
justificativa, alternativas consideradas e links às notas afetadas. Volte ao
[índice do cofre](../00-indice.md).
