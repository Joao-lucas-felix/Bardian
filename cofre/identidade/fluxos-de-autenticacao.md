# Fluxos de autenticação — recorte inicial

**Estado:** proposta de casos de uso para discussão. Esta nota descreve
comportamentos observáveis, sem estabelecer endpoints, campos de requisição,
métodos de autenticação ou respostas técnicas.

A [autenticação com JWT](../servicos/autenticacao-jwt.md) é uma capacidade em
estudo para a nova versão. Os fluxos abaixo ajudam a identificar contratos e
testes futuros. A sequência concreta entre cliente, [API Gateway](../servicos/api-gateway.md)
e serviço de identidade ainda será decidida.

## Autenticar uma pessoa

**Entrada conceitual:** a pessoa apresenta os fatores de autenticação exigidos
pelo método que vier a ser aprovado.

**Resultado esperado:** se a verificação for bem-sucedida, o sistema reconhece
uma identidade e fornece um meio de apresentá-la nas próximas operações. O
formato JWT foi indicado para esse meio. Se a verificação falhar, nenhuma
identidade autenticada é estabelecida nem um token de acesso é emitido.

**Em aberto:** método de entrada, criação de conta, recuperação de acesso,
política de erros e quais dados acompanham o token.

## Acessar uma operação protegida

**Entrada conceitual:** uma chamada apresenta o JWT exigido pela política da
operação.

**Resultado esperado:** um token aceito permite reconhecer o sujeito para que
o serviço responsável avalie a operação. Token ausente, inválido ou inadequado
não deve conceder acesso. Reconhecer o sujeito não implica autorização sobre
qualquer recurso específico, como uma composição de outra pessoa. A distinção
entre autenticação e autorização é descrita pela
[OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html).

**Em aberto:** onde ocorre a verificação do JWT, quais regras tornam um token
aceitável e como a identidade chega com segurança ao serviço de destino.

## Encerrar ou recuperar o acesso

Encerramento de sessão, renovação de token e recuperação de acesso são temas
relevantes, mas seus fluxos ainda não foram escolhidos. Não se deve inferir que
apagar um token no cliente invalida automaticamente todas as suas cópias.
Requisitos e cenários de teste dependem da política de ciclo de vida que será
registrada em [decisões de identidade e acesso](decisoes-em-aberto.md).

## Como usar esta nota

Cada fluxo aprovado deverá originar cenários de sucesso, falha e acesso
indevido antes da implementação. Depois da decisão sobre os contratos, esta
nota poderá apontar para exemplos de requisição e resposta sem duplicá-los.
Volte ao [índice do cofre](../00-indice.md).
