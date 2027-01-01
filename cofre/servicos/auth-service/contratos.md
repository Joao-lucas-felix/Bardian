# Contratos — auth-service

**Estado:** rota de verificação local existente. Publicação de chaves
implementada na issue #38. Contratos de domínio aprovados na #39.

Volte à [visão do serviço](../auth-service.md). Esta nota é a fonte para
os contratos HTTP. As regras de negócio estão em [Services](services.md), e o
significado dos dados está em [Models](models.md).

## Verificação do bootstrap

`GET /api/v1/greeting` aceita o parâmetro opcional `name` e devolve
`{"message":"Hello, <name>!"}` com status 200. Sem `name`, usa `World`.
A rota é pública para permitir a verificação local sem credenciais; não fornece
dados de conta nem autenticação.

## Publicação de chaves

`GET /.well-known/jwks.json` é público. Com chave provisionada, devolve
status 200, JSON no formato `{"keys":[...]}` e
`Cache-Control: public, max-age=300`. Cada chave contém somente `kty` (`RSA`),
`kid`, `use` (`sig`), `alg` (`RS256`), `n` e `e`. A seleção das chaves
publicadas segue as [regras de provisionamento e rotação](decisoes-e-stack.md#provisionamento-e-rotação-rsa).

## DTOs para a [issue #39](https://github.com/Joao-lucas-felix/Bardian/issues/39)

A API separa entradas em `models/dtos/requests`
e saídas em `models/dtos/responses`. Os nomes abaixo são campos JSON.
Os registros de persistência permanecem internos. Consulte as [regras das operações](services.md#capacidades).

### Entradas

| DTO | Campos obrigatórios | Campos opcionais |
| --- | --- | --- |
| RegisterRequestDTO | email, username, password | firstName, lastName |
| LoginRequestDTO | email, password | — |
| UpdateAccountRequestDTO | — | username, firstName, lastName |
| ChangeEmailRequestDTO | currentPassword, newEmail | — |
| ChangePasswordRequestDTO | currentPassword, newPassword | — |
| ForgotPasswordRequestDTO | email | — |
| ResetPasswordRequestDTO | token, newPassword | — |

Os campos de entrada são textos. No cadastro, o serviço atribui a tag e a
role inicial. Na edição, campos omitidos preservam seu valor. Nulo ou vazio limpa nomes opcionais. Username nulo invalida a edição. A troca de email exige a senha atual em operação própria.

### Saídas

| DTO | Uso e campos |
| --- | --- |
| AccountResponseDTO | Consulta do titular autenticado. Inclui id (UUID), email, username, tag (texto de quatro dígitos), firstName e lastName (textos anuláveis), roles (lista de nomes) e createdAt (instante em UTC). |
| TokenResponseDTO | Login e renovação. Inclui somente accessToken (texto) e expiresIn (validade do access token em segundos). |
| Problem Details | Erros com type, title, status, detail e code. |

### Cenários para revisão antes dos testes

- Verificar que a resposta do titular preserva uma tag como `0042` e admite
  nomes ausentes. Excluir hashes, registros de sessão e provas de recuperação.
- Verificar que o cadastro não permite escolher a role ou a tag e que a
  atualização não permite modificar campos administrativos.
- Comparar solicitações de recuperação para emails cadastrados e desconhecidos.
  O status e o corpo devem ser iguais, sem revelar a existência da conta.

## Transporte de tokens no navegador

**Decisão aprovada para a #39, mesmo site.** Login e renovação
devolvem somente `accessToken` e `expiresIn` no JSON. O frontend mantém o
access token em memória e usa `Authorization: Bearer` nas rotas protegidas.

O servidor entrega o refresh token em `Set-Cookie` com `HttpOnly`, `Secure`
e sem atributo `Domain`. A renovação lê a credencial exclusivamente do cookie.
Após confirmar a rotação, envia o substituto com validade limitada ao tempo
restante da sessão original. O logout autentica o titular pelo access token
e, após confirmar a revogação, expira o cookie com o mesmo nome e caminho.

Para frontend e API no mesmo site, usar `SameSite=Strict`. A implantação
define se essa condição é atendida. Aplicar proteção CSRF do framework ao
login e à renovação.

### Cookie e a prova CSRF

O cookie `bardian_refresh` usa
`Path=/api/v1/auth`, comum à renovação e ao logout. O navegador também o
envia às outras rotas desse caminho. Somente a renovação lê seu valor.

Antes do login ou da renovação, o cliente chama `GET /api/v1/auth/csrf`
sem autenticação. A resposta 200 contém `{"token":"<prova>"}` e estabelece
um cookie CSRF separado, host-only, com `HttpOnly`, `Secure`,
`SameSite=Strict` e o mesmo caminho do refresh. A prova e as respostas
que entregam tokens usam `Cache-Control: no-store`.

O navegador envia os cookies e o cliente copia a prova do JSON para
`X-XSRF-TOKEN` no login e na renovação. Sem o cookie CSRF ou com prova
ausente ou inválida, ambas as rotas devolvem 403 antes de chamar o serviço.
Com prova válida e sem cookie de refresh, a renovação devolve 401.

### Cenários de transporte para revisão

- No login, verificar atributos de Set-Cookie e os dois campos do JSON.
- Renovar perto do limite de 12 horas. Conferir a troca do cookie e a
  expiração original da sessão. Token fornecido apenas no JSON deve falhar.
- Apresentar login ou renovação com prova CSRF ausente ou inválida. Esperar
  rejeição antes da criação da sessão ou da rotação do refresh token.
- Após logout confirmado, conferir a expiração do cookie e a recusa da
  renovação com a credencial anterior.

## Contratos HTTP

Todos os caminhos da tabela usam o prefixo `/api/v1`. Titular significa a conta identificada pelo access token.
A administração exige a role no token e a atribuição atual no banco,
conforme as [regras da #38](services.md). O JWKS já possui contrato próprio acima.

| Método e caminho | Entrada e acesso | Sucesso | Erros a verificar |
| --- | --- | --- | --- |
| POST `/auth/register` | RegisterRequestDTO, público | 204 vazio para criação ou email já cadastrado | 400 para campos inválidos |
| POST `/auth/login` | LoginRequestDTO, público | 200 com TokenResponseDTO e cookie de refresh | 401 idêntico para email desconhecido e senha incorreta |
| POST `/auth/refresh` | Cookie de refresh | 200 com TokenResponseDTO e cookie rotacionado | 401 para refresh recusado |
| POST `/auth/logout` | Titular | 204 com expiração do cookie, inclusive ao repetir | 401 |
| GET `/accounts/me` | Titular | 200 com AccountResponseDTO | 401 |
| PATCH `/accounts/me` | UpdateAccountRequestDTO, titular | 200 com perfil atualizado | 400 para edição inválida, 401 |
| PATCH `/accounts/me/email` | ChangeEmailRequestDTO, titular | 204 | 400 para email inválido, 401 para falha de autenticação, 409 para colisão |
| PATCH `/accounts/me/password` | ChangePasswordRequestDTO, titular | 204 | 400 para senha nova inválida, 401 para falha de autenticação |
| POST `/auth/password/forgot` | ForgotPasswordRequestDTO, público | 202 vazio inclusive para endereço desconhecido ou reenvio no intervalo | 400 para entrada inválida, 503 para fila indisponível |
| POST `/auth/password/reset` | ResetPasswordRequestDTO, prova temporária | 204 | 400 para prova recusada ou senha fora da política |
| PUT ou DELETE `/accounts/{id}/roles/admin` | Admin, UUID de outra conta | 204 ao atribuir ou remover, inclusive em repetição autorizada | 400 para alvo próprio, 401 para credencial inválida, 403 para falta de permissão, 404 para alvo ausente |

### Erros e respostas uniformes

A API usa Problem Details (RFC 9457) com `application/problem+json`.
Exemplo de login recusado após validação da prova CSRF

```json
{"type":"about:blank","title":"Unauthorized","status":401,"detail":"Email ou senha inválidos.","code":"invalid_credentials"}
```

Outros códigos estáveis são `invalid_request` (400), `unauthorized` (401),
`invalid_csrf` e `forbidden` (403), `not_found` (404), `email_conflict` (409)
e `unavailable` (503). Campos de entrada devem respeitar a lista e os tipos
do DTO. O cadastro uniforme evita confirmar contas existentes. Uma edição
vazia devolve o perfil atual sem alterar a data de atualização.

### Cenários integrados para revisão

1. Cadastrar o mesmo email duas vezes e comparar status e corpo. Autenticar e
   consultar o titular com o access token recebido.
2. Consultar a conta sem credencial e com refresh token. Esperar 401 em ambos.
   Tentar alterar uma role como usuário comum e esperar 403.
3. Enviar `{"firstName":null}` na edição. Esperar nome limpo, sobrenome
   preservado e tag textual intacta.
4. Fazer logout com duas sessões e verificar que ambas perdem a capacidade
   de renovar enquanto outra conta continua renovando.
5. Recuperar a senha, usar a prova e verificar que sua segunda utilização falha.
6. Validar um access token com as chaves públicas do JWKS e conferir os campos publicados.

## Exemplo de sessão

Com banco e [assinatura configurada](decisoes-e-stack.md#provisionamento-e-rotação-rsa),
use HTTPS no mesmo site. A recuperação requer também a configuração de
entrega e destino do link. O perfil bootstrap não expõe as operações de conta.

1. Envie `POST /api/v1/auth/register` com `Content-Type: application/json`
   e o corpo abaixo. A resposta é 204 sem corpo.

```json
{"email":"ana@example.org","username":"ana","password":"uma frase musical de exemplo"}
```

2. Obtenha [a prova CSRF](#cookie-e-a-prova-csrf). Envie
   `POST /api/v1/auth/login` com o cookie recebido, `X-XSRF-TOKEN: <prova>`
   e o corpo JSON abaixo.

```json
{"email":"ana@example.org","password":"uma frase musical de exemplo"}
```

3. O login devolve 200 com o cookie de renovação e, por exemplo,
   `{"accessToken":"<acesso>","expiresIn":900}`. Em caso de falha, consulte
   [erros e respostas uniformes](#erros-e-respostas-uniformes).
4. Envie `GET /api/v1/accounts/me` com `Authorization: Bearer <acesso>`.
   Para renovar, envie a prova e os cookies em `POST /api/v1/auth/refresh`.
   Use o novo acesso em `POST /api/v1/auth/logout`. A resposta 204 expira
   o cookie e as tentativas de renovação das sessões anteriores recebem 401
   quando acompanhadas de prova CSRF válida.
