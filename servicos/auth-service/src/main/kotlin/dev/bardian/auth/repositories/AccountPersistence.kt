/** Operações de persistência das contas e suas credenciais e roles. */
package dev.bardian.auth.repositories

import dev.bardian.auth.models.AccountRecord
import dev.bardian.auth.models.AccountRepository
import java.sql.Types
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import org.postgresql.util.PSQLException
import org.springframework.context.annotation.Profile
import org.springframework.dao.DuplicateKeyException
import org.springframework.data.jdbc.core.JdbcAggregateTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/** Identifica violação do índice de email, preservando outras falhas de unicidade como erros. */
internal fun DuplicateKeyException.isAccountEmailConflict(): Boolean {
    val causa = mostSpecificCause as? PSQLException
    return causa?.serverErrorMessage?.constraint == "accounts_email_unique"
}

/** Persiste a conta, a credencial derivada e as atribuições atuais de roles. */
@Repository
@Profile("!bootstrap")
class AccountPersistence(
    private val agregados: JdbcAggregateTemplate,
    private val banco: JdbcClient,
    private val contas: AccountRepository,
) {
    /**
     * Executa [operacao] sob o bloqueio da linha de [accountId] na mesma transação.
     * Retorna nulo se a conta não existir. Propaga falhas revertendo as gravações.
     */
    @Transactional(rollbackFor = [Exception::class])
    fun <T : Any> withAccountLock(accountId: UUID, operacao: () -> T): T? =
        if (contas.lockById(accountId) == null) null else operacao()

    /** Grava os campos editáveis e a data de atualização da [conta] bloqueada pelo chamador. */
    fun updateProfile(conta: AccountRecord) {
        banco.sql(
            """
            update accounts set username = :username, first_name = :nome,
                last_name = :sobrenome, updated_at = greatest(updated_at, :agora)
            where id = :id
            """.trimIndent(),
        ).param("id", conta.id).param("username", conta.username)
            .param("nome", conta.firstName, Types.VARCHAR).param("sobrenome", conta.lastName, Types.VARCHAR)
            .param("agora", conta.updatedAt.atOffset(ZoneOffset.UTC)).update()
    }

    /** Grava [email] em [accountId] já bloqueada. Propaga conflitos do índice de unicidade. */
    fun updateEmail(accountId: UUID, email: String, agora: Instant) {
        banco.sql(
            """
            update accounts set email = :email, updated_at = greatest(updated_at, :agora)
            where id = :id
            """.trimIndent(),
        ).param("id", accountId).param("email", email)
            .param("agora", agora.atOffset(ZoneOffset.UTC)).update()
    }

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
