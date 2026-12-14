# Guia para agentes

Comece pelo [índice](00-indice.md) e abra a nota principal do serviço da tarefa.
Ela resume responsabilidade, recursos, stack e aponta para quatro notas:

1. **Models:** dados, significado, relações e invariantes.
2. **Services:** capacidades e regras de negócio.
3. **Contratos:** exposição REST, com métodos, caminhos, entradas, saídas e erros.
4. **Decisões e stack:** escolhas vigentes e pendências técnicas.

Cada regra tem uma nota principal; as demais apontam para ela por links
relativos. Indique se uma afirmação é **aprovada**, **proposta** ou **pendente**.
Não transforme um rascunho de endpoint em contrato nem invente informações
para preencher uma seção. Atualize a nota principal e links relacionados
quando uma escolha mudar. Registre apenas a razão essencial da decisão atual,
sem transcrever conversas ou manter cronologia extensa.

Antes de implementar, revise com o autor comportamento, responsabilidades,
contratos e cenários de teste. Escreva os testes antes do código e confirme a
falha esperada; depois valide o fluxo e atualize a documentação. Para cada
incremento, use uma issue, uma branch e um PR com base em
`migration-micro-services`; confira o estado do Git antes de criar a branch e
registre no PR as verificações executadas. O fluxo completo, incluindo revisão
e fechamento manual da issue, está no [AGENTS.md](../AGENTS.md). A convenção de
nomes evita tecnologias, ferramentas e agentes em branches, PRs e comentários;
use o domínio ou comportamento e o número da issue, como em
`issue/35-bootstrap-auth-service`. A [branch `main` do protótipo](https://github.com/Joao-lucas-felix/Bardian/tree/main)
serve apenas como referência.
