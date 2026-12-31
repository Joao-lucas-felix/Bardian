/** Consultas e mutações das provas temporárias de recuperação. */
package dev.bardian.auth.repositories

import dev.bardian.auth.models.AccountRepository
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/** Persiste somente o resumo da prova e controla seu uso único. */
@Repository
@Profile("!bootstrap")
class RecoveryProofPersistence(
    private val banco: JdbcClient,
    private val contas: AccountRepository,
) {
    /** Registra o hash da prova, válido por 30 minutos, e invalida a anterior na mesma transação. */
    @Transactional
    fun issue(accountId: UUID, proofId: UUID, proofHash: ByteArray, createdAt: Instant) {
        requireNotNull(contas.lockById(accountId)) { "Conta inexistente" }
        invalidateActive(accountId, createdAt)
        val instante = createdAt.atOffset(ZoneOffset.UTC)
        banco.sql(
            """
            insert into password_recovery_proofs (id, account_id, proof_hash, created_at, expires_at)
            values (:id, :conta, :hash, :agora, :agora + interval '30 minutes')
            """.trimIndent(),
        ).param("id", proofId).param("conta", accountId).param("hash", proofHash)
            .param("agora", instante).update()
    }

    /** Retorna o instante da última emissão, inclusive se já encerrada. */
    fun findLastIssuedAt(accountId: UUID): Instant? = banco.sql(
        """
        select created_at from password_recovery_proofs
        where account_id = :conta order by created_at desc limit 1
        """.trimIndent(),
    ).param("conta", accountId).query(OffsetDateTime::class.java).optional().orElse(null)?.toInstant()

    /** Identifica a conta da prova ativa e vigente, sem consumir a prova. */
    fun findEligibleAccount(proofHash: ByteArray, now: Instant): UUID? = banco.sql(
        """
        select account_id from password_recovery_proofs
        where proof_hash = :hash and consumed_at is null and invalidated_at is null
          and created_at <= :agora and expires_at > :agora
        """.trimIndent(),
    ).param("hash", proofHash).param("agora", now.atOffset(ZoneOffset.UTC))
        .query(UUID::class.java).optional().orElse(null)

    /** Invalida provas abertas de [accountId] no instante [now], sob o bloqueio da conta. */
    @Transactional
    fun invalidateActive(accountId: UUID, now: Instant) {
        contas.lockById(accountId) ?: return
        banco.sql(
            """
            update password_recovery_proofs set invalidated_at = greatest(:agora, created_at)
            where account_id = :conta and consumed_at is null and invalidated_at is null
            """.trimIndent(),
        ).param("conta", accountId).param("agora", now.atOffset(ZoneOffset.UTC)).update()
    }

    /** Consome uma prova válida. Pode participar da transação que atualiza a credencial. */
    @Transactional
    fun consume(accountId: UUID, proofHash: ByteArray, now: Instant): Boolean {
        if (contas.lockById(accountId) == null) return false
        return banco.sql(
            """
            update password_recovery_proofs set consumed_at = :agora
            where account_id = :conta and proof_hash = :hash
              and consumed_at is null and invalidated_at is null
              and created_at <= :agora and expires_at > :agora
            """.trimIndent(),
        ).param("conta", accountId).param("hash", proofHash)
            .param("agora", now.atOffset(ZoneOffset.UTC)).update() == 1
    }
}
