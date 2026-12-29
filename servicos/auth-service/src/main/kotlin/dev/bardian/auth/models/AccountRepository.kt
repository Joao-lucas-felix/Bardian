package dev.bardian.auth.models

import java.time.Instant
import java.util.UUID
import org.springframework.data.annotation.Id
import org.springframework.data.jdbc.repository.query.Query
import org.springframework.data.relational.core.mapping.Table
import org.springframework.data.repository.Repository

/** Dados da conta. A tag preserva os quatro dígitos e a credencial tem armazenamento próprio. */
@Table("accounts")
data class AccountRecord(
    @Id val id: UUID,
    val email: String,
    val username: String,
    val tag: String,
    val firstName: String?,
    val lastName: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Consulta contas e permite ordenar operações concorrentes pela linha da conta. */
interface AccountRepository : Repository<AccountRecord, UUID> {
    /** Retorna os dados da conta identificada pelo UUID ou nulo se ela não existir. */
    fun findById(id: UUID): AccountRecord?

    /** Busca uma conta usando a mesma comparação de email do índice único. */
    @Query("select * from accounts where lower(email) = lower(:email)")
    fun findByEmail(email: String): AccountRecord?

    /** Bloqueia a conta até o fim da transação e retorna seu UUID, se encontrada. */
    @Query("select id from accounts where id = :id for update")
    fun lockById(id: UUID): UUID?
}
