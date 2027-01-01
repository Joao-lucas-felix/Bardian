/** Projeções públicas sem dados de sessão ou persistência. */
package dev.bardian.auth.models.dtos.responses

import dev.bardian.auth.services.OwnAccount

/** Expõe apenas os campos do titular, mantendo os zeros da tag. */
class AccountResponseDTO(conta: OwnAccount) {
    val id = conta.id
    val email = conta.email
    val username = conta.username
    val tag = conta.tag
    val firstName = conta.firstName
    val lastName = conta.lastName
    val roles = conta.roles
    val createdAt = conta.createdAt
}

/** Validade restante do acesso em segundos. */
class TokenResponseDTO(val accessToken: String, val expiresIn: Long)
