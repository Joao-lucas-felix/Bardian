# Usuários e roles — escopo em estudo

**Estado:** proposta para discussão. O autor indicou interesse em desenvolver
autenticação, gerenciamento de usuários e suas roles antes de integrar as
demais partes da aplicação. Ainda não está decidido se essas capacidades
formarão um único serviço nem quais roles existirão.

## Conceitos que precisam permanecer distintos

- **Identidade:** referência à pessoa reconhecida após a autenticação. O
  identificador e os dados mínimos necessários ainda serão definidos.
- **Credencial ou fator:** aquilo que o método aprovado exigirá para verificar
  a identidade. A escolha e o armazenamento pertencem a uma decisão futura.
- **Role:** classificação de acesso atribuída a uma identidade. Seus nomes,
  significados e regras de atribuição ainda não foram definidos.
- **Permissão sobre um recurso:** decisão sobre uma operação concreta, como
  consultar ou alterar uma composição. Pode depender da identidade, de uma
  role e de fatos conhecidos pelo serviço que possui o recurso.

Autenticação e autorização são responsabilidades diferentes: a primeira
estabelece a identidade, e a segunda decide se uma ação é permitida no contexto
da operação. Consulte a
[orientação da OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html).

## Fronteira proposta

A capacidade de identidade e acesso poderia manter os dados necessários para
autenticar pessoas e registrar a atribuição das roles gerais que forem
aprovadas. O [serviço de autenticação](../servicos/autenticacao-jwt.md) emitiria
o JWT após autenticação bem-sucedida. Cada serviço de domínio continuaria
responsável por avaliar regras de acesso aos recursos que possui. Esta divisão
é uma proposta, não uma decisão de implementação.

Dados de perfil, cadastro, alteração de credenciais e administração das roles
precisam de escopo próprio antes de virarem operações ou endpoints. Também é
preciso decidir se uma role é global para toda a plataforma ou se haverá
permissões ligadas a uma composição, equipe ou outro contexto.

## Perguntas para o autor

1. Quais operações precisam de roles além da condição de estar autenticado?
2. Quem pode atribuir, alterar ou remover uma role?
3. As roles valem para toda a plataforma ou para recursos específicos?
4. Quais dados pertencem à conta de acesso e quais seriam apenas perfil?

As respostas devem ser registradas em [decisões de identidade e acesso](decisoes-em-aberto.md)
antes da definição dos contratos e dos testes. Volte ao
[índice do cofre](../00-indice.md).
