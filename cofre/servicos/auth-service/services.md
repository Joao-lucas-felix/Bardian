# Services — auth-service

**Estado:** fronteira e políticas indicadas abaixo aprovadas; detalhes de fluxo pendentes.

Volte à [visão do serviço](../auth-service.md). Os dados são descritos
em [Models](models.md); métodos, caminhos e payloads pertencem a
[Contratos](contratos.md).

## Capacidades

| Capacidade | Regra de negócio conhecida | Pendente |
| --- | --- | --- |
| Cadastro | Cria conta com email único e role inicial `common_user`. O serviço gera inicialmente uma tag aleatória de quatro dígitos. `username` e `tag` podem se repetir. | Validações dos campos e implementação da geração na issue #38. |
| Login | Verifica email e senha e, em sucesso, fornece access e refresh tokens. | Política de tentativas, erros e condições de conta impedida. |
| Gestão da conta | O titular altera seus dados. Um `admin` poderá moderar `username`, `first_name` e `last_name` de outra conta. | Campos editáveis e efeito da troca de email. |
| Senha | A troca pelo titular exige a senha atual. Troca e recuperação impedem novas renovações com refresh tokens. | Alcance do encerramento das sessões e erros. |
| Recuperação | Usa link de uso único enviado ao email da conta, com validade de 30 minutos. | Entrega, reenvio e efeitos após redefinição. |
| Roles | Uma conta `admin` poderá promover outra conta; a primeira será criada por script. | Regras completas de atribuição, remoção e auditoria. |
| Renovação | Cada refresh token aceito é substituído e a sessão conserva o limite total de 12 horas. A reapresentação de token consumido revoga a sessão afetada. | Emissão e validação de tokens na issue #38. |
| Logout | Impede novas renovações em todas as sessões da conta. | Detalhes do fluxo e da resposta. |

## Autorização e tokens

Cadastro e login foram indicados como públicos. Alterações de dados exigem
autenticação. Promoção e moderação de dados de exibição exigem `admin`. Cada
serviço de destino valida localmente o access token com chave pública e depois
aplica suas próprias regras sobre os recursos que possui. O serviço de
identidade valida o refresh token e consulta o estado da sessão ao renovar.

Access tokens já emitidos podem continuar aceitos até expirar após logout,
troca de senha ou mudança de role. Logout, troca ou recuperação de senha e
mudança de role devem impedir novas renovações; o alcance por sessão dos três
últimos eventos ainda está aberto.

Somente uma de duas renovações simultâneas com o mesmo refresh token pode ter
sucesso. A segunda falha sem emitir tokens e revoga a sessão afetada caso o
token já tenha sido consumido. A regra também se aplica a uma repetição
acidental.

## Operações transacionais da issue #37

O bloqueio da linha da conta serializa a criação de sessões, a rotação e o
logout. A transação de renovação verifica expiração, revogação e
identificador ativo. Ao aceitar o token, registra seu identificador como
consumido e grava o próximo identificador na mesma transação. A decisão sobre
o efeito de uma duplicação simultânea consta nas [decisões de persistência](decisoes-e-stack.md#persistência-na-issue-37).

O logout revoga as sessões existentes da conta em uma transação. Uma sessão
criada por autenticação posterior inicia um novo ciclo. O consumo da prova de
recuperação deve verificar validade e uso anterior atomicamente. O fluxo que
aplicar a nova senha deve confirmar a atualização da credencial e o consumo
da prova juntos. Emitir uma nova prova invalida a anterior na mesma
transação. Os registros estão descritos em [Models](models.md#esquema-de-persistência-da-issue-37).

O [API Gateway](../api-gateway.md) pode encaminhar chamadas e aplicar políticas
transversais futuras, sem assumir a autenticação, a emissão de tokens ou as
regras de domínio.
