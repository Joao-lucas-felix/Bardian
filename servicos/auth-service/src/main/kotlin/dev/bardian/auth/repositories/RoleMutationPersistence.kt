/** Alterações administrativas na atribuição de roles. */
package dev.bardian.auth.repositories

import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/** Aplica mudanças somente na atribuição de `admin`. */
@Repository
@Profile("!bootstrap")
class RoleMutationPersistence(private val banco: JdbcClient) {
    /**
     * Atribui ou retira `admin` de [accountId] conforme [enabled] e indica se houve mudança.
     * O chamador mantém o bloqueio da conta e controla a autorização e a revogação.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun setAdmin(accountId: UUID, enabled: Boolean): Boolean {
        val sql = if (enabled) {
            """
            insert into account_roles (account_id, role_name) values (:id, 'admin')
            on conflict (account_id, role_name) do nothing
            """.trimIndent()
        } else {
            "delete from account_roles where account_id = :id and role_name = 'admin'"
        }
        return banco.sql(sql).param("id", accountId).update() == 1
    }
}
