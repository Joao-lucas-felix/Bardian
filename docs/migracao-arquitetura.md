# Migração da arquitetura do Bardian

## Ponto de partida

A [branch `main` do protótipo](https://github.com/Joao-lucas-felix/Bardian/tree/main)
preserva a versão anterior do Bardian. Nela, uma aplicação Ruby on Rails reúne
rotas, controllers, views, persistência e regras do domínio musical. Código
JavaScript no navegador apoia a edição e a reprodução de áudio. Esse estado é
uma referência para estudar comportamentos, decisões e limitações existentes;
ele não define automaticamente a arquitetura da nova versão.

## Direção da migração

Esta branch inicia a passagem de uma aplicação integrada de frontend e backend
para uma arquitetura de microserviços. O desenho de destino ainda está em
aberto. Em particular, não foram definidos o número de serviços, suas
responsabilidades, a forma de comunicação, os contratos, as tecnologias nem a
infraestrutura de execução.

A migração será incremental. Cada etapa deverá declarar o comportamento que
pretende oferecer, as decisões que tomou e o modo de verificá-lo. A nova
arquitetura poderá alterar ou ampliar o protótipo antes de alcançar resultados
equivalentes. Não se deve considerar a reprodução integral da versão anterior
como requisito imediato.

## Base de conhecimento antes da implementação

O planejamento será mantido em documentos Markdown conectados por links, para
consulta e visualização como grafo no Obsidian. Antes de implementar cada parte,
essa base deverá registrar, conforme a necessidade da etapa:

- objetivos e limites da funcionalidade;
- decisões e alternativas consideradas;
- responsabilidades e fronteiras dos serviços envolvidos;
- tecnologias escolhidas e justificativas;
- integrações, requisições e respostas esperadas;
- contratos de dados, operações e endpoints;
- testes propostos e critérios de validação manual.

Os nomes dos serviços, a organização definitiva das notas e as escolhas
tecnológicas serão definidos no planejamento posterior. As regras para manter
essa documentação e conduzir o desenvolvimento estão em [AGENTS.md](../AGENTS.md).
