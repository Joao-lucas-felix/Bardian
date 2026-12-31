/** Alterações da credencial local em operações transacionais de identidade. */
package dev.bardian.auth.repositories

import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/** Atualiza hashes de senha sem armazenar senhas em claro. */
@Repository
@Profile("!bootstrap")
class CredentialMutationPersistence(private val banco: JdbcClient) {
    /**
     * Substitui a credencial de [accountId] pelo [passwordHash] já derivado.
     * O chamador deve manter a conta bloqueada na transação em curso. Uma credencial
     * ausente indica estado inconsistente e a falha provoca a reversão da operação.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun updatePasswordHash(accountId: UUID, passwordHash: String) {
        val alteradas = banco.sql("update password_credentials set password_hash = :hash where account_id = :conta")
            .param("conta", accountId).param("hash", passwordHash).update()
        check(alteradas == 1) { "Credencial local ausente na atualização de senha." }
    }
}
