# Autenticação com JWT — responsabilidades

**Estado:** proposta inicial para revisão do autor. A escolha de usar JWT na
autenticação foi indicada para esta etapa; os fluxos, contratos e mecanismos de
segurança ainda serão definidos.

O serviço de autenticação estabelece a identidade de quem acessa o Bardian e
emite JWTs quando as condições de autenticação forem atendidas. JWT é um
formato de representação de afirmações sobre um sujeito; a escolha do formato
não define, por si só, o fluxo de login, a autorização nem o ciclo de vida dos
tokens. Consulte a [RFC 7519](https://www.rfc-editor.org/rfc/rfc7519.html).

## Responsabilidades propostas

- Verificar os fatores ou credenciais exigidos pelo fluxo de autenticação que
  será aprovado e identificar o sujeito autenticado.
- Manter sob sua responsabilidade as informações de identidade e credenciais
  necessárias para autenticar, com limites de armazenamento a definir.
- Emitir JWTs conforme uma política documentada de conteúdo, validade e uso,
  sem antecipar agora as afirmações, os prazos ou o mecanismo criptográfico.
- Definir e disponibilizar aos consumidores autorizados as regras necessárias
  para reconhecer tokens válidos; o local da verificação em cada chamada segue
  em aberto.
- Tratar falhas de autenticação de forma que os demais serviços recebam apenas
  um resultado de identidade confiável, conforme contratos ainda pendentes.

## Limites desta responsabilidade

O serviço não roteia chamadas para capacidades da plataforma, papel proposto
para o [API Gateway](api-gateway.md). Também não é responsável por composição,
regras musicais ou autorização sobre um recurso específico de outro serviço.
Autenticar uma identidade não implica conceder acesso a todas as operações.

## Decisões pendentes

As questões que precisam de decisão antes de definir contratos e testes estão
centralizadas em [decisões de identidade e acesso](../identidade/decisoes-em-aberto.md).
A implementação de JWT deverá considerar as práticas de segurança da
[RFC 8725](https://www.rfc-editor.org/rfc/rfc8725.html).

Para aprofundar o escopo, consulte os [fluxos de autenticação](../identidade/fluxos-de-autenticacao.md)
e a nota sobre [usuários e roles](../identidade/usuarios-e-roles.md). Esses
pontos serão estudados antes da escrita dos testes e da implementação.
Volte ao [índice do cofre](../00-indice.md).
