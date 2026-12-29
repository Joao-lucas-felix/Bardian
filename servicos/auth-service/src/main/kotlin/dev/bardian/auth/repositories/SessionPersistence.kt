package dev.bardian.auth.repositories

import dev.bardian.auth.models.AccountRepository
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/** Resultado da tentativa de persistir uma rotação de refresh token. */
enum class RefreshOutcome {
    ROTATED,
    REUSED,
    REJECTED,
}

/** Guarda sessões e serializa as transições que afetam as sessões de uma conta. */
@Repository
@Profile("!bootstrap")
class SessionPersistence(
    private val banco: JdbcClient,
    private val contas: AccountRepository,
) {
    /** Persiste a sessão e o primeiro token, com expiração 12 horas após a criação. */
    @Transactional
    fun create(accountId: UUID, sessionId: UUID, tokenId: UUID, createdAt: Instant) {
        requireNotNull(contas.lockById(accountId)) { "Conta inexistente" }
        banco.sql(
            """
            insert into sessions (id, account_id, active_refresh_token_id, created_at, expires_at)
            values (:sessao, :conta, :token, :criacao, :criacao + interval '12 hours')
            """.trimIndent(),
        ).param("sessao", sessionId).param("conta", accountId).param("token", tokenId)
            .param("criacao", createdAt.atOffset(ZoneOffset.UTC)).update()
    }

    /**
     * Verifica o token apresentado para a sessão da conta no instante informado,
     * e devolve o resultado após registrar a rotação ou a detecção de reutilização.
     * Token desconhecido, prazo encerrado ou sessão revogada resultam em rejeição.
     */
    @Transactional
    fun rotate(
        accountId: UUID,
        sessionId: UUID,
        tokenId: UUID,
        nextTokenId: UUID,
        now: Instant,
    ): RefreshOutcome {
        if (contas.lockById(accountId) == null) return RefreshOutcome.REJECTED
        val instante = now.atOffset(ZoneOffset.UTC)
        val tokenAtivo = banco.sql(
            """
            select active_refresh_token_id from sessions
            where id = :sessao and account_id = :conta
              and revoked_at is null and created_at <= :agora and expires_at > :agora
            """.trimIndent(),
        ).param("sessao", sessionId).param("conta", accountId).param("agora", instante)
            .query(UUID::class.java).optional().orElse(null) ?: return RefreshOutcome.REJECTED

        if (tokenId == tokenAtivo) {
            require(nextTokenId != tokenId) { "O novo token deve ter um identificador distinto" }
            banco.sql("insert into consumed_refresh_tokens (token_id, session_id) values (:token, :sessao)")
                .param("token", tokenId).param("sessao", sessionId).update()
            banco.sql("update sessions set active_refresh_token_id = :novo where id = :sessao")
                .param("novo", nextTokenId).param("sessao", sessionId).update()
            return RefreshOutcome.ROTATED
        }

        val consumido = banco.sql(
            "select exists (select 1 from consumed_refresh_tokens where token_id = :token and session_id = :sessao)",
        ).param("token", tokenId).param("sessao", sessionId).query(Boolean::class.javaObjectType).single()
        if (!consumido) return RefreshOutcome.REJECTED

        // O retorno normal confirma a revogação mesmo quando o chamador recusa a renovação.
        banco.sql("update sessions set revoked_at = :agora where id = :sessao")
            .param("agora", instante).param("sessao", sessionId).update()
        return RefreshOutcome.REUSED
    }

    /** Revoga as sessões existentes da conta no instante informado. */
    @Transactional
    fun revokeAll(accountId: UUID, now: Instant) {
        if (contas.lockById(accountId) == null) return
        banco.sql(
            """
            update sessions set revoked_at = :agora
            where account_id = :conta and revoked_at is null and created_at <= :agora
            """.trimIndent(),
        ).param("conta", accountId).param("agora", now.atOffset(ZoneOffset.UTC)).update()
    }
}
