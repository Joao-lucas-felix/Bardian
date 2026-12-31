# Services — auth-service

**Estado:** fronteira e políticas indicadas abaixo aprovadas; detalhes de fluxo pendentes.

Volte à [visão do serviço](../auth-service.md). Os dados são descritos
em [Models](models.md); métodos, caminhos e payloads pertencem a
[Contratos](contratos.md).

## Capacidades

| Capacidade | Regra de negócio conhecida | Pendente |
| --- | --- | --- |
| Cadastro | Aplica o [contrato interno de cadastro](#cadastro-na-issue-38). | Exposição REST na issue #39. |
| Login | Aplica o [contrato interno de login](#login-na-issue-38). | Política de tentativas e condições de conta impedida. |
| Gestão da conta | [Consulta, edição e troca de email](#conta-na-issue-38). | Moderação de perfis em outra etapa. |
| Senha | [Troca autenticada e revogação](#senha-e-roles-na-issue-38). | Exposição REST na issue #39. |
| Recuperação | [Solicitação e redefinição por prova temporária](#recuperação-na-issue-38). | Configuração da URL no ambiente de entrega. |
| Roles | [Atribuição e remoção de admin](#senha-e-roles-na-issue-38) e [provisionamento inicial](decisoes-e-stack.md#primeiro-administrador). | Auditoria em outra etapa. |
| Renovação | Cada refresh token aceito é substituído e a sessão conserva o limite total de 12 horas. A reapresentação de token consumido revoga a sessão afetada. | Exposição REST na issue #39. Ver [contrato interno](#renovação-e-logout-na-issue-38). |
| Logout | Impede novas renovações em todas as sessões da conta. | Exposição REST na issue #39. Ver [contrato interno](#renovação-e-logout-na-issue-38). |

## Autorização e tokens

Cadastro e login foram indicados como públicos. Alterações de dados exigem
autenticação. Promoção e moderação de dados de exibição exigem `admin`. Cada
serviço de destino valida localmente o access token com chave pública e depois
aplica suas próprias regras sobre os recursos que possui. O serviço de
identidade valida o refresh token e consulta o estado da sessão ao renovar.

Access tokens já emitidos podem continuar aceitos até expirar após logout,
troca de email, troca ou recuperação de senha e mudança de role. Esses eventos
impedem novas renovações em todas as sessões da conta afetada. Operações
administrativas também exigem a role atual no banco.

## Conta na issue #38

**Contrato interno implementado.** A consulta usa a identidade autenticada
do titular e retorna identificador, email, username, tag textual, nomes
opcionais, roles atuais e data de criação. Identificadores de terceiros,
credenciais, sessões e provas ficam fora do contrato da consulta do titular.

A edição aplica as regras de [cadastro](#cadastro-na-issue-38) a username e
nomes. Omissão preserva o campo. Nulo ou vazio após aparar espaços limpa um
nome opcional. Username nulo ou inválido rejeita a edição inteira. Edição
sem mudança conserva o instante de atualização. Edição de perfil conserva
as sessões.

A troca de email é uma operação própria do titular e exige a senha atual.
Aplica validação e unicidade do cadastro. Um endereço equivalente pela
comparação do banco conserva endereço, sessões e provas. Em uma mudança
efetiva, o commit muda o endereço de login e recuperação, invalida a prova
pendente e revoga as sessões da conta. A troca é imediata após o commit.

## Senha e roles na issue #38

**Contrato interno implementado.** A troca de senha exige a senha
atual e aplica à nova senha a política do [cadastro](#cadastro-na-issue-38).
A atualização da credencial, a invalidação da prova pendente e a revogação
das sessões da conta são atômicas. Após a troca, o titular pode entrar pelo
login regular.

Atribuir ou retirar `admin` exige um access token validado com essa role e
a atribuição atual do ator no banco. O alvo é outra conta e a operação
preserva `common_user`. A mudança efetiva e a revogação de todas as sessões
do alvo são atômicas. Repetições conservam as sessões.

As mutações usam o bloqueio da conta. A administração de roles bloqueia
ator e alvo em ordem estável antes de verificar a autorização. O login
revalida email e hash e lê as roles sob o bloqueio usado para criar a sessão.

## Recuperação na issue #38

**Contrato interno implementado.** A solicitação usa a mesma comparação
de email do login. Emails conhecidos, desconhecidos e pedidos dentro do
intervalo de reenvio recebem o mesmo aceite, sem esperar o provedor de email.
O processamento confere sob bloqueio se o endereço continua associado à
conta. Cada emissão elegível substitui a prova anterior. O intervalo mínimo
entre emissões é de 60 segundos e cada prova vale 30 minutos.

O serviço envia o link ao endereço cadastrado após confirmar a emissão. Uma
falha de envio é registrada sem endereço, senha, link ou prova. A prova
permanece válida até expirar ou ser substituída. Consulte a
[configuração da entrega](decisoes-e-stack.md#entrega-da-recuperação-na-issue-38).

Na conclusão, prova inválida, expirada, substituída ou consumida produz a
mesma rejeição. Senha fora da política do cadastro preserva a prova.
Consumir a prova, gravar a nova credencial e revogar todas as sessões da
conta são uma única transação. O titular pode entrar pelo login regular.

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

## Cadastro na issue #38

**Contrato interno aprovado e implementado.** O cadastro é o primeiro
incremento da issue. As regras abaixo são aplicadas antes da gravação.

| Campo | Validação e transformação |
| --- | --- |
| `email` | Obrigatório, até 254 caracteres após remover espaços das extremidades. Aceita endereços ASCII com parte local de até 64 caracteres, segmentos separados por pontos e domínio com rótulos DNS. Preserva a grafia para armazenamento. A unicidade ignora diferenças de caixa. |
| `username` | Obrigatório, de 3 a 32 caracteres após remover espaços das extremidades. Aceita letras Unicode, números, sublinhado e hífen. Pode se repetir. |
| `password` | Obrigatória, de 15 a 128 pontos de código após normalização Unicode NFC. Aceita espaços e frases-senha sem exigir classes de caracteres. Os espaços são preservados e a futura verificação aplica a mesma normalização. |
| `firstName`, `lastName` | Opcionais, de 1 a 80 caracteres cada quando preenchidos. Aceitam espaços internos, acentos, hífens e apóstrofos. Após remover espaços das extremidades, valores vazios são tratados como ausentes. |

O serviço gera uma tag aleatória de quatro dígitos, incluindo zeros à
esquerda. A conta, a credencial derivada com [Argon2id](decisoes-e-stack.md#credencial-no-cadastro)
e a role inicial `common_user` são gravadas em uma única transação. O sucesso
devolve somente o UUID após a confirmação da gravação. A criação de sessão e
a emissão de tokens pertencem ao login.

Campos inválidos produzem um resultado com os nomes dos campos e os motivos,
sem ecoar os valores recebidos. Email duplicado tem resultado interno próprio,
inclusive quando dois cadastros concorrem entre si. Outra falha de
persistência cancela a transação e é propagada ao chamador. A
[exposição HTTP](contratos.md) da issue #39 deve definir a resposta pública
sem revelar a existência da conta.

## Login na issue #38

**Contrato interno aprovado e implementado.** O login interno localiza a conta
por email e verifica a senha com o codificador aprovado, aplicando a mesma
normalização NFC do cadastro. O sucesso persiste uma nova sessão de até
12 horas e devolve o par de tokens após a gravação. Email desconhecido e
senha incorreta produzem o mesmo resultado de credenciais inválidas, sem
criar sessão ou emitir tokens. Uma falha ao gravar a sessão impede a entrega
do par. Os [perfis JWT](decisoes-e-stack.md#perfis-jwt-do-login) definem as
claims e a validação de cada token. O caso de uso recebe o emissor e o relógio
da [configuração de assinatura](decisoes-e-stack.md#provisionamento-e-rotação-rsa)
quando ela é habilitada no ambiente de execução.

### Cenários para revisão antes dos testes

| Cenário | Resultado esperado |
| --- | --- |
| Autenticar com email em caixa diferente e senha Unicode equivalente após NFC | Login aceito, sessão persistida e par de tokens associado à conta e à sessão. |
| Autenticar com senha incorreta ou email desconhecido | Mesmo resultado de credenciais inválidas, sem sessão nem tokens. |
| Falhar ao gravar a sessão | O chamador recebe a falha e nenhum token é entregue. |
| Inspecionar o par emitido com relógio controlado | Os tokens têm identificadores distintos, os prazos aprovados e as claims exigidas por cada perfil. O identificador do refresh coincide com o identificador ativo na sessão. |
| Apresentar cada tipo de token ao validador do outro | Ambos são recusados, mesmo com assinatura válida. |
| Alterar `roles` de `common_user` para `admin` mantendo a assinatura original | O validador recusa o JWT adulterado antes de usar as roles. |

## Renovação e logout na issue #38

**Contrato interno aprovado e implementado.** A renovação recebe um refresh token e aplica
a seguinte precedência, de acordo com os [perfis JWT](decisoes-e-stack.md#perfis-jwt-do-login)
e as [operações transacionais](#operações-transacionais-da-issue-37).

| Ordem | Condição | Resultado e efeito |
| --- | --- | --- |
| 1 | Token malformado, adulterado, de outro perfil ou com claims inválidas | `Invalid`, mesmo que declare uma expiração passada. |
| 2 | Refresh autêntico ou sessão correspondente atingiu seu prazo | `Expired`, inclusive se a sessão também estiver revogada. |
| 3 | Vínculo incompatível entre conta, sessão e identificador do token | `Invalid`. |
| 4 | Sessão revogada | `SessionRevoked`, inclusive para token já consumido. |
| 5 | Token consumido de sessão ativa | `Reused`. Revoga somente essa sessão na mesma transação. |
| 6 | Token ativo aceito | `Renewed`. Após confirmar a rotação, entrega o novo par. A sessão conserva a expiração original de 12 horas. |

As recusas não entregam tokens. Apenas `Reused` altera a sessão. Falhas de
persistência são propagadas ao chamador.

Ao obter o bloqueio da conta, a renovação consulta o relógio novamente. Se o
JWT ou a sessão atingiu o prazo durante a espera, retorna `Expired` e
preserva o token ativo, o histórico de consumo e o estado de revogação.

O logout recebe o UUID da conta autenticada e retorna `Unit` após confirmar
a revogação de todas as sessões da conta. Repetições e chamadas sem sessões
ativas também retornam `Unit`. Falhas de persistência são propagadas ao
chamador. Access tokens emitidos podem continuar aceitos até expirar.
A exposição HTTP fica em [Contratos](contratos.md).

### Cenários para revisão antes dos testes

| Cenário | Resultado esperado |
| --- | --- |
| Renovar com o refresh ativo | `Renewed`, novo par da mesma sessão, identificador anterior consumido, novo identificador ativo e expiração absoluta preservada. |
| Apresentar token malformado, de outro perfil ou adulterado com expiração passada | `Invalid`, sem alterar sessões. |
| Apresentar token autêntico dentro do prazo com vínculo incompatível de conta, sessão ou identificador | `Invalid`, sem alterar sessões. |
| Atingir o prazo do JWT ou o limite absoluto da sessão | `Expired` no próprio instante do limite, inclusive se a sessão estiver revogada. |
| Apresentar token dentro do prazo de sessão revogada | `SessionRevoked`, inclusive se já consumido. |
| Reapresentar token consumido de sessão ativa | `Reused`. O refresh substituto é recusado e outra sessão da mesma conta pode renovar. |
| Renovar duas vezes em paralelo com o mesmo refresh | Um `Renewed` e um `Reused`. A sessão termina revogada e o refresh recém-emitido é recusado. |
| Fazer logout de uma conta com duas sessões e repetir | Ambas as chamadas retornam `Unit`. As duas sessões ficam revogadas. Uma sessão de outra conta e uma criada em login posterior podem renovar. |
| Fazer logout sem sessões ativas | `Unit`. |
| Provocar falha de persistência durante a renovação ou o logout | A falha é propagada e a operação não deixa alterações parciais nem entrega tokens. |
