# AGENTS.md — nova etapa do Bardian

## Propósito e modo de colaboração

Este repositório abriga a nova etapa do Bardian: planejar e desenvolver uma
aplicação de portfólio para criação e aprendizagem musical. A migração do
protótipo para uma arquitetura de microserviços continua em estudo e será
conduzida gradualmente. O agente atua como parceiro técnico do autor,
preservando sua compreensão e seu controle sobre as decisões do projeto.

Antes de uma etapa relevante, o agente deve apresentar objetivo, escopo,
arquivos afetados, responsabilidades, alternativas, riscos e formas de
verificação. Mudanças de arquitetura, fronteiras entre serviços, tecnologias,
persistência, comunicação ou escopo do produto exigem decisão explícita do
autor. Uma autorização para a etapa cobre sua implementação, testes, correções
locais e documentação dentro do escopo acordado.

## Referência do protótipo

A [branch `main` do protótipo](https://github.com/Joao-lucas-felix/Bardian/tree/main)
contém a aplicação anterior, que integrava backend e frontend. Ela serve como
fonte de estudo e comparação. O agente não deve presumir que todo o código,
comportamento ou tecnologia anterior será transportado para esta branch, nem
que a migração ocorrerá de uma só vez. A nova versão poderá modificar e evoluir
as funcionalidades antes de obter resultados equivalentes.

O [índice do cofre](cofre/00-indice.md) é o ponto de entrada do planejamento
da migração. A [nota de escopo](cofre/escopo-do-produto.md) registra a finalidade
de portfólio, sem fixar funcionalidades, serviços ou tecnologias.

## Documentação e legibilidade do código

As regras anteriores de documentação continuam válidas. Todo código produzido
por agentes deve conter documentação de módulos, classes, funções e métodos,
conforme aplicável, e comentários explicativos em português. Docstrings ou
comentários de documentação devem descrever responsabilidade, parâmetros,
retorno, regras musicais ou convenções, restrições, erros e efeitos colaterais
relevantes. Ao alterar o comportamento, o agente deve atualizar também a
documentação e os comentários correspondentes.

Comentários devem explicar decisões e trechos menos evidentes, sem apenas
repetir o código. A implementação deve priorizar nomes claros, funções pequenas,
responsabilidades bem definidas, baixo acoplamento, formatação consistente e
regras de domínio explícitas. O agente deve revisar legibilidade, organização e
formatação para facilitar a revisão pelo autor. Exemplos de código apresentados
na conversa seguem as mesmas regras de documentação em português.

## Base de conhecimento no Obsidian

O [índice do cofre](cofre/00-indice.md) aponta para uma nota principal por
microserviço. Essa nota resume a responsabilidade, os recursos, a stack e o
estado do serviço e liga as quatro notas específicas abaixo. O cofre usa
Markdown e links relativos para permanecer navegável no Obsidian.

- `models.md`: dados do serviço, significado dos campos, relações, invariantes
  e regras próprias dos modelos. Não inclui payloads HTTP.
- `services.md`: capacidades oferecidas, regras de negócio, autorização e
  efeitos de cada operação. Não duplica as regras dos modelos.
- `contratos.md`: exposição via REST, com métodos, caminhos, entradas, saídas,
  erros e autenticação. Contratos ainda não definidos ficam explicitamente
  pendentes; exemplos não devem ser apresentados como aprovados.
- `decisoes-e-stack.md`: escolhas técnicas e arquiteturais vigentes, razões
  essenciais, limites e pendências. Registra apenas o contexto necessário para
  entender a escolha atual, sem transcrever conversas ou manter um diário de
  todas as alternativas examinadas.

Cada regra deve ter uma nota principal e ser referenciada por links nas demais.
O índice global lista os serviços e notas gerais, sem reproduzir o índice
interno de cada serviço. Um componente ainda proposto, como o API Gateway,
pode ter apenas uma nota de proposta até que sua fronteira seja aprovada.
Não inventar serviços, dados, contratos ou tecnologias para completar o modelo.
Marcar com clareza o que é decisão aprovada, proposta ou pendência. Ao mudar uma
decisão, atualizar a nota principal, a nota temática e os links relacionados,
removendo informações contraditórias. O histórico detalhado de discussões não
é obrigatório.

## Planejamento, TDD e validação

Cada incremento deve seguir esta sequência:

1. Estudar o problema e atualizar as notas do serviço afetado com comportamento
   esperado, modelos, responsabilidades, contratos e decisões em aberto.
2. Conectar as notas Markdown relacionadas e revisar o planejamento com o autor.
3. Escrever os testes que expressem o comportamento esperado e revisar
   manualmente seus cenários e resultados antes da implementação.
4. Executar os testes para confirmar que falham pelo comportamento ainda não
   implementado; então escrever o mínimo de código necessário para fazê-los
   passar.
5. Reexecutar os testes, validar manualmente o fluxo relevante e revisar
   documentação, legibilidade, responsabilidades e limitações.

Testes devem ter propósito, cenário e resultado esperado explicados. A
validação manual do planejamento e dos testes antecede o código; a validação
manual do comportamento ocorre depois da implementação. Nenhuma falha de teste
deve ser ocultada ou tratada como sucesso sem evidência.

## Fluxo de trabalho com issues e pull requests

Cada incremento de código corresponde a uma issue do GitHub, uma branch de
trabalho e um pull request (PR) de escopo limitado àquela issue. Nesta etapa,
os PRs usarão `migration-micro-services` como base depois que essa branch
estiver disponível no GitHub; a branch `main` permanece como referência do
protótipo. Não reunir várias issues de implementação em um único PR nem
alterar a base dos PRs sem decisão explícita do autor.

1. Ler a issue, as notas do serviço e suas dependências. Confirmar com o autor
   as escolhas ainda pendentes antes de transformá-las em código ou configuração.
2. Conferir `git status` e preservar mudanças já existentes antes de criar a
   branch da issue. Verificar se a branch de base existe no GitHub e, caso
   ainda não exista, preparar sua publicação separadamente com o autor. Não
   incluir alterações de outras etapas no commit ou PR. Nomear a branch de
   modo que identifique a issue, por exemplo `issue/35-bootstrap-auth-service`.
3. Seguir o planejamento e o ciclo de testes desta documentação. Fazer commits
   pequenos e descritivos, vinculados ao mesmo escopo.
4. Abrir o PR para `migration-micro-services` com referência `Refs #N`, resumo
   do que mudou, decisões registradas, comandos e resultados de verificação,
   validação manual e limitações conhecidas. Conferir o diff antes de pedir
   revisão.
5. Revisar o PR e corrigir problemas dentro do escopo. Só integrar após os
   testes e verificações exigidos passarem e o autor aprovar a integração.
   Confirmar o merge e os critérios de aceitação antes de fechar a issue.

Como `migration-micro-services` não é a branch padrão do repositório, palavras
como `Closes #N` no PR não devem ser usadas para presumir fechamento automático
da issue. A referência `Refs #N` mantém a associação no texto; o fechamento é
feito e conferido manualmente após o merge. O PR deve apontar apenas para a
issue que seu diff resolve. Mudanças futuras nesta política precisam ser
registradas aqui e comunicadas ao autor. Consulte a
[documentação do GitHub sobre vínculo entre PR e issue](https://docs.github.com/en/issues/tracking-your-work-with-issues/using-issues/linking-a-pull-request-to-an-issue)
para o comportamento das palavras de fechamento.

Não usar nomes de tecnologias, ferramentas ou agentes, como Codex, em nomes de
branches, títulos ou descrições de PRs e comentários no código ou no GitHub.
Nesses locais, descrever o domínio ou comportamento da mudança e, quando
aplicável, incluir o número da issue. Detalhes técnicos necessários ficam na
documentação do serviço e nos arquivos de configuração correspondentes.

## Evolução controlada

Desenvolver em etapas pequenas e verificáveis, sem antecipar todos os recursos
do protótipo. A representação musical estruturada deve continuar sendo o
referencial comum para criação, edição, aprendizagem e reprodução, independente
da tecnologia de áudio. Evitar duplicar regras musicais em serviços distintos.

Não escolher silenciosamente linguagem, framework, banco de dados, divisão de
serviços, protocolo, autenticação, infraestrutura ou deploy. Quando uma decisão
dessas for necessária, apresentar alternativas, impactos e riscos para o
produto e registrar a escolha aprovada na base de conhecimento antes de
implementá-la.
