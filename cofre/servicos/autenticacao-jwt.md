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

- Se cadastro, recuperação de acesso e dados de perfil pertencem a este serviço
  ou a capacidades separadas.
- Quais tipos de token existirão e como ocorrerão renovação, encerramento de
  sessão e eventual revogação.
- Quais afirmações serão incluídas nos JWTs, seus prazos de validade, público
  destinatário e regras de verificação.
- Onde os tokens serão verificados durante as chamadas protegidas e como o
  Gateway e os demais serviços compartilharão o contexto de identidade.
- Contratos de requisição, resposta e erro, assim como tecnologias, chaves e
  algoritmos. A implementação de JWT deverá considerar as práticas de segurança
  da [RFC 8725](https://www.rfc-editor.org/rfc/rfc8725.html).

Esses pontos serão estudados antes da escrita dos testes e da implementação.
Volte ao [índice do cofre](../00-indice.md).
