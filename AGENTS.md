# AGENTS.md — nova etapa do Bardian

## Propósito e modo de colaboração

Este repositório abriga a nova etapa do TCC Bardian: planejar e desenvolver
gradualmente uma arquitetura de microserviços para uma plataforma de criação e
aprendizagem musical. O agente atua como parceiro técnico do autor, preservando
sua compreensão e seu controle sobre as decisões do projeto.

Antes de uma etapa relevante, o agente deve apresentar objetivo, escopo,
arquivos afetados, responsabilidades, alternativas, riscos e formas de
verificação. Mudanças de arquitetura, fronteiras entre serviços, tecnologias,
persistência, comunicação ou escopo acadêmico exigem decisão explícita do
autor. Uma autorização para a etapa cobre sua implementação, testes, correções
locais e documentação dentro do escopo acordado.

## Referência do protótipo

A [branch `main` do protótipo](https://github.com/Joao-lucas-felix/Bardian/tree/main)
contém a aplicação anterior, que integrava backend e frontend. Ela serve como
fonte de estudo e comparação. O agente não deve presumir que todo o código,
comportamento ou tecnologia anterior será transportado para esta branch, nem
que a migração ocorrerá de uma só vez. A nova versão poderá modificar e evoluir
as funcionalidades antes de obter resultados equivalentes.

O [registro inicial da migração](docs/migracao-arquitetura.md) indica a direção
do trabalho sem fixar serviços ou tecnologias.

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

Antes da implementação do novo sistema, o projeto construirá uma base de
conhecimento em Markdown, navegável no Obsidian como grafo. As notas devem se
conectar por links relativos e registrar a origem das decisões, suas
alternativas e as pendências. A organização definitiva da base será decidida
durante o planejamento; o agente não deve inventar uma estrutura de serviços
ou tomar decisões técnicas apenas para preencher o grafo.

Conforme cada tema for estudado, documentar objetivos, conceitos musicais,
responsabilidades de cada serviço, fronteiras, integrações, tecnologias,
contratos de dados, requisições, respostas, endpoints e seus comportamentos.
Separar claramente fatos do protótipo, propostas, decisões aprovadas,
hipóteses experimentais e resultados verificados. Atualizar os links e as
notas relacionadas quando uma decisão mudar, evitando informações conflitantes.

## Planejamento, TDD e validação

Cada incremento deve seguir esta sequência:

1. Estudar o problema e registrar na base de conhecimento o comportamento
   esperado, as responsabilidades, os contratos e as decisões em aberto.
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

## Evolução controlada

Desenvolver em etapas pequenas e verificáveis, sem antecipar todos os recursos
do protótipo. A representação musical estruturada deve continuar sendo o
referencial comum para criação, edição, aprendizagem e reprodução, independente
da tecnologia de áudio. Evitar duplicar regras musicais em serviços distintos.

Não escolher silenciosamente linguagem, framework, banco de dados, divisão de
serviços, protocolo, autenticação, infraestrutura ou deploy. Quando uma decisão
dessas for necessária, apresentar alternativas, impactos e riscos para o TCC e
registrar a escolha aprovada na base de conhecimento antes de implementá-la.
