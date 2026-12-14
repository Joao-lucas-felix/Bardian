# Services — identidade e acesso

**Estado:** fronteira e políticas indicadas abaixo aprovadas; detalhes de fluxo pendentes.

Volte à [visão do serviço](../identidade-e-acesso.md). Os dados são descritos
em [Models](models.md); métodos, caminhos e payloads pertencem a
[Contratos](contratos.md).

## Capacidades

| Capacidade | Regra de negócio conhecida | Pendente |
| --- | --- | --- |
| Cadastro | Cria conta com email único; `username` e `tag` podem se repetir. | Campos obrigatórios, validações e role inicial. |
| Login | Verifica email e senha e, em sucesso, fornece access e refresh tokens. | Política de tentativas, erros e condições de conta impedida. |
| Gestão da conta | O titular altera seus dados. Um `admin` poderá moderar `username`, `first_name` e `last_name` de outra conta. | Campos editáveis e efeito da troca de email. |
| Senha | A troca pelo titular exige a senha atual. Troca e recuperação impedem novas renovações com refresh tokens. | Alcance do encerramento das sessões e erros. |
| Recuperação | Usa link único enviado ao email da conta. | Prazo, consumo do link, entrega e efeitos após redefinição. |
| Roles | Uma conta `admin` poderá promover outra conta; a primeira será criada por script. | Regras completas de atribuição, remoção e auditoria. |
| Renovação | Cada refresh token aceito é substituído; a sessão conserva o limite total de 12 horas. | Tratamento da duplicação simultânea e mecanismo transacional. |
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
sucesso. A segunda falha sem emitir tokens. Reutilização suspeita de token já
consumido encerra a sessão afetada. O critério para distinguir duplicação
acidental de reutilização suspeita e o efeito da duplicação na sessão ainda
precisam ser definidos.

O [API Gateway](../api-gateway.md) pode encaminhar chamadas e aplicar políticas
transversais futuras, sem assumir a autenticação, a emissão de tokens ou as
regras de domínio.
