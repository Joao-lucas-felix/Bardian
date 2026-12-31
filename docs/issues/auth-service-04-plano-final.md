# Plano proposto para concluir a issue #38

**Estado:** decisões e cenários aprovados, incluindo o provisionamento
do primeiro administrador.
Consulte a [issue](auth-service-04-servico.md),
as [regras internas](../../cofre/servicos/auth-service/services.md) e as
[decisões vigentes](../../cofre/servicos/auth-service/decisoes-e-stack.md).
O escopo são os casos de uso internos. Os endpoints e DTOs REST pertencem à #39.

## Propostas aprovadas

As regras vigentes estão nas notas do serviço. A #38 inclui o primeiro
administrador. Auditoria persistida e moderação de perfis ficam para outra
etapa. Veja a [decisão de provisionamento](../../cofre/servicos/auth-service/decisoes-e-stack.md#primeiro-administrador).

1. **Conta.** Consultar pelo identificador do titular autenticado. Retornar
   id, email, username, tag textual, nomes opcionais, roles atuais e data de
   criação. Editar username e nomes com as validações do cadastro. Campo
   omitido é preservado. Nulo ou vazio limpa nome opcional, e username nulo
   ou inválido é rejeitado. Edição sem mudança efetiva preserva a data de
   atualização e as sessões.
2. **Email.** Proposta para a #38: operação separada, com senha atual e troca
   imediata. Reaplicar validação e unicidade do cadastro. O novo endereço
   passa a valer para login e recuperação no commit, junto da revogação de
   todos os refresh da conta e da invalidação da prova pendente. Um endereço
   equivalente pela comparação do banco é tratado como operação sem mudança.
   Essa opção aceita o risco de erro de digitação e de recuperação em endereço
   sem titularidade verificada. As alternativas são confirmar a posse do novo
   endereço antes de efetivar a alteração, com prova própria, ou adiar a
   troca do endereço e entregar apenas a edição de perfil.
3. **Senha.** Exigir a credencial atual e reaplicar a política NFC e Argon2id
   do cadastro. Na troca ou redefinição, atualizar a credencial e revogar
   todos os refresh da conta na mesma transação. A troca invalida prova
   pendente. O titular volta pelo login regular.
4. **Roles.** Exigir access token validado com a role admin e confirmar a
   atribuição atual no banco. Permitir conceder e retirar admin de outra conta.
   Preservar common_user. Repetições são idempotentes e só a mudança efetiva
   revoga todos os refresh do alvo. Bloquear ator e alvo em ordem estável e
   conferir permissões dentro da transação, inclusive em despromoções
   simultâneas.
5. **Sessões.** Conservar a validação local dos access tokens nos serviços
   consumidores. Tokens já emitidos podem durar até o vencimento de até
   15 minutos. A confirmação da role vigente no serviço de identidade tem
   efeito imediato para as operações administrativas aqui planejadas.
6. **Recuperação.** Usar prova opaca aleatória de 32 bytes, guardar seu resumo
   SHA-256 e entregar o link somente ao endereço cadastrado. Usar base HTTPS
   configurada pelo ambiente. A prova dura 30 minutos. Nova solicitação
   elegível substitui a anterior. Proposta de intervalo inicial de 60 segundos
   entre emissões por conta, com o mesmo retorno durante o intervalo. A
   conclusão aplica a política de senha existente e consome prova, atualiza
   credencial e revoga sessões em uma única transação. Prova inválida,
   expirada, substituída ou consumida recebe a mesma rejeição. Senha inválida
   preserva a prova.
7. **Entrega.** Proposta de porta de envio com adaptador SMTP configurável e
   entrada assíncrona em memória para emails conhecidos e desconhecidos.
   Antes de emitir, o processamento confere o endereço sob bloqueio. Enviar
   após o commit. Devolver o mesmo aceite para emails conhecidos,
   desconhecidos e pedidos limitados, sem esperar o provedor. Em falha no
   envio, registrar o evento operacional sem endereço, senha, link ou prova.
   A prova permanece válida até expirar ou ser substituída, inclusive se o
   provedor tiver recebido o email antes da falha local. O usuário pode
   solicitar outra após o intervalo. Confirmar a URL do destino e a política
   de indisponibilidade da fila, que deve ser uniforme. Reinícios podem
   descartar pedidos pendentes. Uma fila durável elimina essa perda com custo
   adicional de persistência e operação. Envio síncrono reduz a configuração
   inicial, mas expõe a latência do provedor ao solicitante.

## Ordem, responsabilidades e verificação

| Etapa | Responsabilidade e arquivos previstos | Cenários a revisar antes do código |
| --- | --- | --- |
| Planejamento | Registrar decisões aprovadas em services.md e decisoes-e-stack.md. Revisar models.md, contratos.md e a visão do serviço quando uma regra ou referência mudar. | Conferir escopo, resultados internos, precedências e efeitos transacionais. |
| Base compartilhada | Reaproveitar validações de RegistrationService, o bloqueio de AccountRepository e a revogação de SessionPersistence. Ajustar LoginService para revalidar email e hash e ler roles sob o mesmo bloqueio da criação da sessão. | Concorrência com troca de email, senha e roles. Uma sessão criada antes da alteração é revogada. Um login posterior usa as informações vigentes. |
| Conta | Caso de uso em services e gravação em AccountPersistence. | Leitura com tag 0042 e nomes ausentes, ausência de segredos, edição parcial, limpeza, edição vazia, conflito de email sem distinção de caixa, autenticação incorreta e rollback. |
| Senha e roles | Casos de uso em services. Atualização de credencial e atribuições em AccountPersistence. Reusar SessionPersistence e invalidação em RecoveryProofPersistence. | Senha antiga rejeitada, normalização NFC, acesso comum negado, autorização desatualizada, autoalteração negada, despromoções concorrentes, repetição, duas sessões revogadas e outra conta intacta. |
| Recuperação | Caso de uso em services, RecoveryProofPersistence e adaptador de email com configuração própria. | Mesmo resultado para endereços distintos e falha de entrega, nenhum envio em rollback, reenvio, limite de 30 minutos, consumo concorrente único, rejeição uniforme da prova e restauração do estado após falha no banco. |

As frentes podem detalhar os testes em paralelo. A integração dos casos de
uso depende dos contratos e do bloqueio compartilhado. Para cada frente,
revisar cenários com o autor, executar primeiro os testes para observar a
falha esperada, implementar e reexecutar os testes. Usar a suíte Gradle e
PostgreSQL real para concorrência e rollback. Validar manualmente o login
com a credencial nova, a recusa de renovação das sessões antigas e a entrega
do link em ambiente de teste. Comparar o comportamento do pedido de
recuperação com provedor lento e indisponível, sem vincular o retorno ao SMTP.

Referência para resposta uniforme e prova temporária:
[OWASP Forgot Password Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html).

## Cenários para revisão antes dos testes

| Caso | Preparação e ação | Resultado esperado |
| --- | --- | --- |
| C1 · Consulta do titular | Autenticar a conta A, que tem tag 0042 e um nome ausente. Consultar a própria conta. | Retorna os dados de A, tag textual e roles atuais. A operação usa somente a identidade autenticada e a projeção exclui credencial, sessões e provas. |
| C2 · Edição parcial | Alterar username, limpar primeiro nome com nulo e omitir sobrenome. Repetir com nome vazio e enviar uma edição vazia. | Preserva o sobrenome, limpa o nome e atualiza a data somente quando houver mudança. As sessões continuam renováveis. |
| C3 · Edição inválida e concorrente | Combinar username inválido com nome válido. Depois, executar edições válidas simultâneas em campos diferentes. | A edição inválida é integralmente recusada. Ambas as mudanças válidas são preservadas. |
| C4 · Email rejeitado | Tentar com senha incorreta, email inválido e email já ocupado em caixa diferente. Concorrer pelo mesmo endereço com outra conta. | Os três primeiros pedidos preservam conta, prova e sessões. Apenas uma conta consegue gravar o endereço disputado. |
| C5 · Email equivalente e efetivo | Com a senha atual, solicitar primeiro endereço equivalente e depois um novo. Manter duas sessões e uma prova ativa antes da mudança. | Endereço equivalente preserva os dados. Depois da mudança, login e recuperação usam o endereço novo, ambos os refresh são recusados e a prova anterior fica inválida. |
| S1 · Validação da troca de senha | Enviar senha atual incorreta e nova senha fora dos limites. Depois trocar com senha atual Unicode equivalente após NFC. | As recusas preservam credencial, prova e sessões. A troca válida aceita a normalização, invalida a prova e os refresh existentes. Outra conta continua renovando. |
| S2 · Falha transacional | Forçar falha na revogação ou na invalidação durante uma alteração de email ou senha. | Gravações efetuadas na transação são revertidas. O fluxo respeita o estado anterior após a falha. |
| A1 · Matriz de autorização | Tentar conceder e retirar admin com access de usuário comum, access admin de ator despromovido e access comum de ator recém-promovido. Tentar alteração no próprio ator. | Todas as tentativas são recusadas. Roles e sessões permanecem válidas conforme o estado anterior. |
| A2 · Mudança efetiva e repetição | Com access admin e role vigente, promover e depois despromover outra conta. Em cada operação, repetir o pedido depois de o alvo abrir sessão nova. | Cada mudança efetiva revoga os refresh anteriores do alvo. Repetições preservam a sessão nova, common_user e as sessões de outras contas. |
| A3 · Despromoção cruzada e rollback | Dois admins tentam despromover um ao outro em paralelo. Em cenário separado, provocar falha na revogação do alvo. | Apenas um pode concluir a despromoção. A falha de revogação reverte a mudança de role. |
| T1 · Login em corrida | Usar barreiras para pausar o login após a leitura inicial. Confirmar uma alteração concorrente de email, senha ou role e liberar o login. Inverter a ordem em um segundo cenário. | Email e senha anteriores não abrem sessão. Login com credenciais válidas recebe as roles vigentes no momento da criação. Uma sessão criada antes da alteração tem seu refresh revogado depois do commit. |
| R1 · Aceite e entrega | Comparar pedido conhecido, desconhecido, limitado e processado com SMTP lento ou com falha. Simular também fila indisponível para conhecido e desconhecido. | O aceite independe de endereço, limitação e latência SMTP. A indisponibilidade da fila é uniforme. Só o pedido conhecido elegível emite prova e tenta entregar ao endereço cadastrado. |
| R2 · Reenvio e falha | Emitir prova, simular falha do SMTP e repetir aos 59 e aos 60 segundos com relógio controlado. Forçar rollback na emissão em cenário separado. | A falha de email preserva a prova até expiração ou substituição. Aos 59 segundos o pedido não gera outra prova. Aos 60, a nova invalida a anterior. Uma emissão revertida não produz envio. |
| R3 · Expiração e conclusão | Tentar prova malformada, substituída, já consumida e no instante exato de expiração. Usar prova válida com senha inválida e depois com senha válida. | As provas inelegíveis têm a mesma rejeição. Senha inválida preserva a prova. O sucesso troca a credencial, revoga todas as sessões e permite login com a senha nova. |
| R4 · Concorrência e atomicidade | Consumir a mesma prova em duas transações. Em cenário separado, falhar após o consumo durante a gravação ou revogação. Concorrer solicitação com alteração de email. | Só uma conclusão efetiva. A falha reverte consumo, credencial e sessões. Pedido para endereço substituído antes da emissão deixa de ser elegível. |

Usar relógio fixo ou controlado para os limites de tempo, adaptador de email
de teste para capturar entrega e PostgreSQL com transações independentes
para concorrência. Na validação manual, conferir o email em ambiente de
teste, repetir a conclusão com o mesmo link e tentar renovar sessões
anteriores à alteração.

## Primeiro administrador

O bean de configuração recebe usuário e senha do ambiente e executa a
inserção inicial durante a inicialização do serviço. As regras abaixo
foram aprovadas antes dos testes.

- Usar o usuário informado como email de login e receber o username público
  em variável própria. Gerar a tag como no cadastro e deixar nomes opcionais
  vazios. Adotar as validações do cadastro e gravar somente o hash Argon2id.
- Habilitar somente fora do perfil de bootstrap e mediante configuração
  explícita. Se habilitado, exigir todas as variáveis e falhar na
  inicialização diante de configuração inválida ou colisão com conta comum.
  Um email já cadastrado como conta comum não é promovido pelo bean.
- Executar depois das migrações. Serializar a verificação e a criação entre
  instâncias pelo banco. Caso já exista um administrador, encerrar sem
  regravar credenciais, atribuições ou sessões. Caso contrário, criar
  conta, hash e roles common_user e admin na mesma transação.

Arquivos previstos: configuração e propriedades do auth-service, serviço
transacional de provisionamento, AccountPersistence e testes de
inicialização e persistência. Validar manualmente com PostgreSQL, conferindo
o primeiro login administrativo e reiniciando o serviço para confirmar que
a conta e a credencial são preservadas.

| Caso | Preparação e ação | Resultado esperado |
| --- | --- | --- |
| P1 · Habilitação | Iniciar sem configuração explícita e depois com o bean habilitado e credenciais válidas. | A primeira inicialização não provisiona conta. A segunda cria uma conta com hash Argon2id e as duas roles, capaz de autenticar pelo login regular. |
| P2 · Configuração inválida | Habilitar com variável ausente, email inválido, username inválido ou senha fora da política. | A inicialização falha sem gravar conta nem expor a senha no erro. |
| P3 · Conta comum existente | Sem administrador prévio, configurar email de uma conta comum já cadastrada, inclusive com caixa diferente. | A inicialização recusa a colisão e preserva credencial, roles e sessões da conta comum. |
| P4 · Idempotência | Reiniciar após a criação com configuração válida e senha diferente. Repetir com outro email válido quando já há um administrador. | Nenhuma conta adicional é criada. Hash, roles e sessões existentes são preservados. |
| P5 · Concorrência e rollback | Iniciar duas instâncias sem administrador, com emails distintos. Em outro cenário, provocar falha na atribuição de admin. | Apenas uma conta é provisionada. Uma falha na atribuição reverte a criação de conta, credencial e roles. |

## Resultado da validação

- `BARDIAN_TEST_PERSISTENCE=true ./gradlew test` com configuração JDBC
  apontando para PostgreSQL 17.12 executou 71 testes, sem falhas ou skips.
  A suíte cobriu os efeitos sobre login e renovação, os casos concorrentes
  e a reversão transacional.
- O teste de renovação à espera do bloqueio atingiu o prazo com a chamada
  bloqueada no PostgreSQL. Antes da correção retornou `Renewed`. Depois,
  retornou `Expired` e preservou prazo, token ativo, consumo e revogação.
- A falta das classes de provisionamento foi observada na compilação dos
  testes em uma cópia isolada. As tentativas iniciais da fase vermelha de
  outras frentes encontraram problemas locais de Java, cache ou dependências
  em desenvolvimento. Em cópia isolada, desativar a invalidação de prova
  ou a revogação após mudança de role produziu as falhas esperadas.
- Uma inicialização com as variáveis do primeiro administrador criou a
  conta com as duas roles no esquema PostgreSQL de verificação. A suíte
  verificou também o comportamento em reinícios simulados.
- O adaptador SMTP entregou o link HTTPS a um servidor de captura local.
  O destino de recuperação e as credenciais SMTP dependem do ambiente.
