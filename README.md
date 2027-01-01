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

O perfil `bootstrap` permite iniciar a aplicação sem banco. Consulte os
[contratos do serviço](cofre/servicos/auth-service/contratos.md) para os perfis com banco. Para verificar a execução sem credenciais, acesse
`http://localhost:8080/api/v1/greeting?name=Joao`; a resposta esperada é
`{"message":"Hello, Joao!"}`. No perfil bootstrap sem chaves, apenas a saudação é pública.

Se a porta padrão estiver ocupada, acrescente
`--server.port=18082` aos argumentos do comando de execução. Para a
configuração padrão com banco, forneça as variáveis
`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e
`SPRING_DATASOURCE_PASSWORD` no ambiente. Não salve credenciais no repositório.

### Ambiente local com Compose

O perfil `compose` usa [application-compose.properties](servicos/auth-service/src/main/resources/application-compose.properties)
para a URL JDBC e o usuário do banco local. A senha é lida do mesmo arquivo
local pelos dois contêineres. Crie-o antes do primeiro início, sem adicioná-lo
ao Git:

```bash
cd servicos/auth-service
mkdir -p secrets
openssl rand -hex 24 > secrets/db_password
chmod 600 secrets/db_password
docker compose up --build -d
```

O último comando constrói a aplicação, inicia o PostgreSQL e aguarda a
prontidão do banco antes de iniciar o serviço. Para acompanhar o ambiente:

```bash
docker compose ps
docker compose logs -f app db
curl 'http://localhost:8080/api/v1/greeting?name=Joao'
```

Para parar e depois retomar com os mesmos dados:

```bash
docker compose down
docker compose up -d
```

`docker compose down` preserva o volume nomeado do PostgreSQL. Já
`docker compose down -v` **apaga os dados locais** desse volume. A senha do
banco é definida na primeira criação do volume; se o arquivo de senha for
trocado depois, o banco existente não muda a senha automaticamente.

O script `bash scripts/verify-compose.sh` confere HTTP, consulta ao banco e
persistência após reiniciar os contêineres. Ele cria e remove uma tabela
técnica de verificação e não apaga o volume.

As versões e dependências aprovadas constam em
[decisões e stack](cofre/servicos/auth-service/decisoes-e-stack.md).
