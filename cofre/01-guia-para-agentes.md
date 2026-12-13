# Guia de navegação para agentes

Esta nota orienta agentes que consultam ou ampliam a base de conhecimento do
Bardian. Comece sempre pelo [índice](00-indice.md), que lista as notas existentes
e os temas ainda não estudados.

## Percurso de leitura

1. Leia o índice e identifique as notas ligadas à tarefa atual.
2. Siga os links dessas notas antes de propor mudanças. Confira também as
   notas que registram decisões, contratos e dependências relacionadas, quando
   existirem.
3. Distinga **fato verificado**, **decisão aprovada**, **proposta**, **hipótese**
   e **pendência**. Não apresente uma proposta como arquitetura já escolhida.
4. Consulte a branch `main` do protótipo apenas para entender a versão anterior;
   ela não determina o desenho nem o escopo da nova implementação.
5. Se uma informação faltar ou entrar em conflito com outra nota, registre a
   dúvida e discuta a decisão com o autor antes de implementá-la.

O [protótipo anterior](https://github.com/Joao-lucas-felix/Bardian/tree/main)
permanece acessível em sua própria branch. As regras gerais de colaboração e
documentação do projeto estão no `AGENTS.md` da raiz do repositório.

## Ao criar ou atualizar uma nota

- Dê à nota um título claro e uma responsabilidade delimitada.
- Indique o estado das afirmações relevantes: fato, decisão, proposta, hipótese
  ou pendência; cite a fonte ou a verificação quando houver.
- Explique por que uma decisão foi tomada, quais alternativas foram consideradas
  e quais consequências ou limitações permanecem.
- Use links Markdown relativos para conectar conceitos, decisões, contratos e
  testes relacionados. Atualize o [índice](00-indice.md) e as notas afetadas.
- Evite duplicar uma regra em várias notas. Quando necessário, faça referência
  à nota que é a fonte principal daquela regra.
- Escreva em português claro. Descreva exemplos de requisição, resposta e
  teste somente quando o contrato correspondente tiver sido discutido.

## Antes de escrever código

Verifique se a base já descreve o objetivo, a responsabilidade, os contratos e
as decisões necessários para o incremento. Revise com o autor o planejamento e
os cenários de teste; escreva os testes antes da implementação e confirme que
falham pelo comportamento ainda ausente. Depois de implementar, execute os
testes, valide o fluxo manualmente e atualize as notas relacionadas.

Se o tema depender de uma decisão estrutural ainda aberta, mantenha-o como
pendência. O cofre deve mostrar com clareza o que se sabe e o que ainda será
decidido, sem preencher lacunas com suposições.

Retorne ao [índice do cofre](00-indice.md) para continuar a navegação.
