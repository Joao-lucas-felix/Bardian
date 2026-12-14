# Bardian — nova etapa de arquitetura

Este repositório inicia uma nova etapa do Bardian como aplicação de portfólio
para criação e aprendizagem musical. A versão anterior, desenvolvida como uma
aplicação que integrava frontend e backend, permanece disponível na
[branch do protótipo](https://github.com/Joao-lucas-felix/Bardian/tree/main).

A migração planejada para uma arquitetura de microserviços será definida por
etapas. As responsabilidades dos serviços, os contratos, as tecnologias e a ordem de
implementação ainda serão estudados e documentados. A nova versão poderá
modificar e ampliar o comportamento do protótipo; não há compromisso de
transportá-lo integralmente de uma só vez.

O [escopo atual](cofre/escopo-do-produto.md) e o planejamento estão no
[índice do cofre de conhecimento](cofre/00-indice.md).
As [regras de desenvolvimento desta etapa](AGENTS.md) orientam a documentação
e as futuras implementações.

## auth-service

A base do serviço está em [servicos/auth-service](servicos/auth-service).
Requer Java 25. Na pasta do serviço, use o Gradle Wrapper:

```bash
cd servicos/auth-service
./gradlew clean build
./gradlew test
./gradlew bootRun --args='--spring.profiles.active=bootstrap'
```

O perfil `bootstrap` permite iniciar a aplicação sem banco enquanto a
infraestrutura local da issue #36 não está pronta. Ainda não existem rotas de
negócio. Para verificar a execução sem credenciais, acesse
`http://localhost:8080/api/v1/greeting?name=Joao`; a resposta esperada é
`{"message":"Hello, Joao!"}`. As demais rotas continuam protegidas.

Se a porta padrão estiver ocupada, acrescente
`--server.port=18082` aos argumentos do comando de execução. Para a
configuração padrão com banco, forneça as variáveis
`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e
`SPRING_DATASOURCE_PASSWORD` no ambiente; a conexão será validada junto com o
Compose na próxima issue. Não salve credenciais no repositório.

As versões e dependências aprovadas constam em
[decisões e stack](cofre/servicos/auth-service/decisoes-e-stack.md).
