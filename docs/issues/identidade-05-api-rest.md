# Identidade e acesso: expor o serviço por API REST

**GitHub:** [#39](https://github.com/Joao-lucas-felix/Bardian/issues/39)
## Dependência

Bloqueada por [#38](https://github.com/Joao-lucas-felix/Bardian/issues/38).

## Objetivo

Expor os casos de uso do serviço único de identidade e acesso por uma API REST
em Spring Boot com Spring Web (MVC), com contratos documentados e verificáveis.

## Escopo

- [ ] Definir no cofre os métodos, caminhos, payloads, respostas, erros e regras
  de autorização antes da implementação. Os nomes abaixo são capacidades,
  não URLs já aprovadas.
- [ ] Expor cadastro e login por email/senha; retorno de access e refresh token
  no login bem-sucedido, conforme contrato final.
- [ ] Expor consulta e atualização dos dados da própria conta, alteração de
  senha e operações administrativas de role/moderação aprovadas.
- [ ] Expor renovação de tokens e logout que encerra a possibilidade de renovar
  todas as sessões da conta.
- [ ] Expor solicitação e conclusão da recuperação por link único enviado ao
  email, sem revelar se o endereço pertence a uma conta.
- [ ] Publicar o JWKS para validação local dos access tokens pelos demais
  serviços, sem expor material privado.
- [ ] Configurar o Spring Security para rotas públicas e protegidas, distinguindo
  falha de autenticação, falta de permissão, conflito e entrada inválida.
- [ ] Escrever testes de contrato/integração antes dos controladores, revisar
  cenários manualmente e validar os fluxos REST após a implementação.
- [ ] Documentar exemplos de requisição, resposta e erro em português, com
  links para as decisões do cofre.

## Critérios de aceitação

- [ ] Contratos aprovados descrevem todas as operações, seus dados e erros.
- [ ] Cadastro, login, conta, senha, recuperação, renovação, logout e JWKS
  funcionam conforme os casos de uso da issue anterior.
- [ ] Rotas protegidas rejeitam requisições sem credencial válida e respeitam
  as roles aprovadas; refresh token não autoriza operações de acesso.
- [ ] O JWKS publica apenas chaves públicas e permite validar um access token
  assinado; a chave privada nunca aparece nas respostas ou logs.
- [ ] Testes cobrem sucesso, erros esperados, acesso indevido e formato das
  respostas; fluxo principal validado manualmente.

## Decisões a fechar antes da implementação

URLs e métodos HTTP, formato de erros, claims e destinatários dos JWTs,
tratamento de cookies/cabeçalhos para refresh token, regra exata de autorização
administrativa e integração futura com o API Gateway. O Gateway não substitui
a validação local do token nos serviços de destino.

## Referências

[Contratos](../../cofre/servicos/identidade-e-acesso/contratos.md),
[Services](../../cofre/servicos/identidade-e-acesso/services.md) e
[visão do serviço](../../cofre/servicos/identidade-e-acesso.md).
