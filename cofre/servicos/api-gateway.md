# API Gateway — responsabilidades

**Estado:** proposta inicial para revisão do autor. Esta nota define um recorte
conceitual; não especifica tecnologia, protocolo interno nem endpoints.

O API Gateway é a entrada das chamadas externas destinadas aos serviços da
nova versão do Bardian. Sua responsabilidade é encaminhar cada chamada ao
serviço que possui a capacidade solicitada e aplicar, de maneira consistente,
as regras transversais de entrada que forem aprovadas para a plataforma.

## Responsabilidades propostas

- Receber chamadas dos clientes e direcioná-las ao serviço responsável, de
  acordo com o contrato público que será definido posteriormente.
- Distinguir operações públicas e operações protegidas segundo uma política
  documentada, impedindo o encaminhamento quando a condição de acesso não for
  atendida. A forma de validar o JWT ainda não foi escolhida.
- Encaminhar ao serviço de destino somente o contexto de identidade necessário
  para a operação, conforme o contrato e a política de confiança que serão
  definidos.
- Apresentar ao cliente resultados e falhas de entrada de modo coerente com os
  contratos futuros, sem transformar o Gateway em dono das regras de domínio.

## Limites desta responsabilidade

O Gateway não é a fonte das credenciais nem o emissor dos JWTs; isso pertence à
[autenticação](autenticacao-jwt.md). Ele não decide se uma pessoa pode alterar
uma composição específica nem executa regras musicais. A autorização sobre
recursos de domínio deve permanecer com o serviço que conhece esses recursos,
a menos que uma futura decisão justificada estabeleça outra fronteira.

## Decisões pendentes

- Onde e como o JWT será validado nas chamadas protegidas: no Gateway, nos
  serviços de destino ou em uma combinação documentada.
- Quais operações serão públicas ou protegidas e qual contexto de identidade
  cada serviço precisará receber.
- Formato dos contratos externos e internos, incluindo respostas de erro.
- Necessidade de outras políticas transversais, como limites de chamadas,
  observabilidade e tratamento de origens dos clientes.

Esses pontos não devem ser convertidos em implementação sem discussão e
registro da decisão. Volte ao [índice do cofre](../00-indice.md).
