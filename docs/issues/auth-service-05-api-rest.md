# auth-service: expor o serviço por API REST

**GitHub:** [#39](https://github.com/Joao-lucas-felix/Bardian/issues/39)
## Dependência

Bloqueada por [#38](https://github.com/Joao-lucas-felix/Bardian/issues/38).

## Objetivo

Expor os casos de uso do auth-service por uma API REST
em Spring Boot com Spring Web (MVC), com contratos documentados e verificáveis.

## Escopo

- [x] Definir no cofre os métodos, caminhos, payloads, respostas, erros e regras
  de autorização antes da implementação. As rotas aprovadas estão na nota de contratos.
- [x] Expor cadastro e login por email/senha; retorno de access e refresh token
  no login bem-sucedido, conforme contrato final.
- [x] Expor consulta e atualização dos dados da própria conta, alteração de
  senha e operações administrativas de role/moderação aprovadas.
- [x] Expor renovação de tokens e logout que encerra a possibilidade de renovar
  todas as sessões da conta.
- [x] Expor solicitação e conclusão da recuperação por link único enviado ao
  email, sem revelar se o endereço pertence a uma conta.
- [x] Publicar o JWKS para validação local dos access tokens pelos demais
  serviços, sem expor material privado.
- [x] Configurar o Spring Security para rotas públicas e protegidas, distinguindo
  falha de autenticação, falta de permissão, conflito e entrada inválida.
- [x] Escrever testes de contrato/integração antes dos controladores, revisar
  cenários manualmente e validar os fluxos REST após a implementação.
- [x] Documentar exemplos de requisição, resposta e erro em português, com
  links para as decisões do cofre.

## Critérios de aceitação

- [x] Contratos aprovados descrevem todas as operações, seus dados e erros.
- [x] Cadastro, login, conta, senha, recuperação, renovação, logout e JWKS
  funcionam conforme os casos de uso da issue anterior.
- [x] Rotas protegidas rejeitam requisições sem credencial válida e respeitam
  as roles aprovadas; refresh token não autoriza operações de acesso.
- [x] O JWKS publica apenas chaves públicas e permite validar um access token
  assinado; a chave privada nunca aparece nas respostas ou logs.
- [x] Testes cobrem sucesso, erros esperados, acesso indevido e formato das
  respostas; fluxo principal validado manualmente.

## Decisões aprovadas

O [transporte web foi aprovado](../../cofre/servicos/auth-service/contratos.md#transporte-de-tokens-no-navegador). Os contratos HTTP, Problem Details e a rota de prova CSRF foram aprovados na mesma nota.

## Referências

[Contratos](../../cofre/servicos/auth-service/contratos.md),
[Services](../../cofre/servicos/auth-service/services.md) e
[visão do serviço](../../cofre/servicos/auth-service.md).
