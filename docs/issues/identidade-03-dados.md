# Identidade e acesso: implementar a camada de dados

**GitHub:** [#37](https://github.com/Joao-lucas-felix/Bardian/issues/37)
## Dependência

Bloqueada por [#36](https://github.com/Joao-lucas-felix/Bardian/issues/36).

## Objetivo

Preparar a persistência do serviço único de identidade e acesso para contas,
credenciais, roles, sessões e recuperação de senha. Esta etapa começa após o bootstrap e a validação do ambiente local.

## Decisões aprovadas

- PostgreSQL com Spring Data JDBC; migrações Flyway em SQL versionado.
- Conta identificada por `id`; `email` único. `username` e `tag` podem se
  repetir, inclusive na combinação `username#tag`. A combinação é filtro de
  busca, não identificador.
- Campos propostos da conta: `id`, `username`, `tag`, `first_name`, `last_name`,
  `email`, credencial derivada da senha, `created_at` e `updated_at`. Nunca
  persistir senha em texto puro.
- Argon2id é o algoritmo aprovado para derivação da credencial; os parâmetros
  ainda precisam ser definidos e testados.
- Sessão com limite absoluto de 12 horas. Cada renovação substitui o refresh
  token anterior; logout impede novas renovações em todas as sessões da conta.

## Trabalho previsto

- [ ] Revisar no cofre o modelo de dados, as restrições, os índices e o ciclo de
  vida dos registros antes do código.
- [ ] Definir o armazenamento de contas e roles gerais (`admin` e
  `common_user` propostas), confirmando atribuição e regras administrativas.
- [ ] Definir e migrar o estado necessário para sessões, rotação, revogação e
  detecção de reutilização de refresh token.
- [ ] Definir a persistência da prova de recuperação por link de uso único,
  após fechar validade, consumo e retenção.
- [ ] Criar migrações Flyway e repositórios Spring Data JDBC; manter operações
  de renovação e revogação transacionais.
- [ ] Escrever e revisar manualmente os cenários de teste antes da
  implementação. Verificar em PostgreSQL as migrações, a unicidade de email,
  nomes repetidos, revogação e concorrência.
- [ ] Documentar em português as decisões de persistência e os trechos de
  código menos evidentes.

## Critérios de aceitação

- [ ] Migrações reproduzem o esquema em banco vazio sem depender de criação
  automática paralela de tabelas.
- [ ] Contas com o mesmo `username`, a mesma `tag` ou ambos são possíveis;
  `email` duplicado é recusado.
- [ ] Nenhuma senha em claro é gravada ou retornada.
- [ ] Duas renovações concorrentes com o mesmo refresh token produzem no máximo
  uma atualização válida da sessão.
- [ ] O estado persistido permite impedir renovações após logout em todas as
  sessões da conta e não estende o limite original de 12 horas.
- [ ] Testes de integração com PostgreSQL e documentação estão atualizados.

## Decisões a fechar antes da implementação

Formato dos identificadores de conta/sessão, estado exato para detectar
reutilização suspeita, efeito da renovação simultânea sobre a sessão, prazo e
armazenamento da prova de recuperação, retenção/limpeza e backup. A estrutura
física do banco deve seguir esses contratos.

## Referências

[Models](../../cofre/servicos/identidade-e-acesso/models.md),
[Services](../../cofre/servicos/identidade-e-acesso/services.md) e
[decisões e stack](../../cofre/servicos/identidade-e-acesso/decisoes-e-stack.md).
