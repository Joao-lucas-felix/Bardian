package dev.bardian.auth.repositories

import dev.bardian.auth.models.AccountRecord
import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.data.jdbc.core.JdbcAggregateTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/** Persiste a conta, a credencial derivada e as atribuições atuais de roles. */
@Repository
@Profile("!bootstrap")
class AccountPersistence(
    private val agregados: JdbcAggregateTemplate,
    private val banco: JdbcClient,
) {
    /** Cria conta, hash Argon2id e role inicial comum na mesma transação. */
    @Transactional
    fun create(account: AccountRecord, passwordHash: String) {
        // O UUID é atribuído pelo chamador. A inserção explícita preserva a semântica de criação.
        agregados.insert(account)
        banco.sql("insert into password_credentials (account_id, password_hash) values (:id, :hash)")
            .param("id", account.id).param("hash", passwordHash).update()
        addRole(account.id, "common_user")
    }

    /** Retorna o hash armazenado para verificação interna da credencial da conta. */
    fun findPasswordHash(accountId: UUID): String? = banco.sql(
        "select password_hash from password_credentials where account_id = :id",
    ).param("id", accountId).query(String::class.java).optional().orElse(null)

    /** Retorna os nomes das roles atualmente associadas à conta. */
    fun findRoles(accountId: UUID): Set<String> = banco.sql(
        "select role_name from account_roles where account_id = :id",
    ).param("id", accountId).query { linha, _ -> requireNotNull(linha.getString("role_name")) }.list().toSet()

    /** Registra a atribuição de uma role existente à conta. */
    fun addRole(accountId: UUID, role: String) {
        banco.sql("insert into account_roles (account_id, role_name) values (:id, :role)")
            .param("id", accountId).param("role", role).update()
    }
}
