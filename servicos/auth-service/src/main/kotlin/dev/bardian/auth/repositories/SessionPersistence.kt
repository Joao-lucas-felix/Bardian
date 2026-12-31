/** Persistência e transições das sessões autenticadas. */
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

    /** Mantém o resultado resumido para os chamadores de persistência. */
    @Transactional
    fun rotate(
        accountId: UUID,
        sessionId: UUID,
        tokenId: UUID,
        nextTokenId: UUID,
        now: Instant,
    ): RefreshOutcome = when (
        rotateAndPrepare(accountId, sessionId, tokenId, nextTokenId, { now }) { _, _ -> Unit }
    ) {
        is SessionRotation.Rotated -> RefreshOutcome.ROTATED
        SessionRotation.Reused -> RefreshOutcome.REUSED
        else -> RefreshOutcome.REJECTED
    }

    /**
     * Classifica o token sob bloqueio da conta usando [relogio] após a espera.
     * Se informado, [expiracaoDoToken] tem precedência sobre o vínculo.
     * Em caso de rotação, [preparar] recebe o instante da decisão e o prazo
     * absoluto da sessão na mesma transação.
     * Uma falha na preparação ou na gravação reverte a rotação.
     */
    @Transactional(rollbackFor = [Exception::class])
    internal fun <T> rotateAndPrepare(
        accountId: UUID,
        sessionId: UUID,
        tokenId: UUID,
        nextTokenId: UUID,
        relogio: () -> Instant,
        expiracaoDoToken: Instant? = null,
        preparar: (Instant, Instant) -> T,
    ): SessionRotation<T> {
        val contaBloqueada = contas.lockById(accountId)
        val now = relogio()
        if (expiracaoDoToken != null && now >= expiracaoDoToken) return SessionRotation.Expired
        if (contaBloqueada == null) return SessionRotation.Invalid
        val sessao = banco.sql(
            """
            select active_refresh_token_id, created_at, expires_at, revoked_at
            from sessions where id = :sessao and account_id = :conta
            """.trimIndent(),
        ).param("sessao", sessionId).param("conta", accountId)
            .query { linha, _ ->
                EstadoDaSessao(
                    linha.getObject("active_refresh_token_id", UUID::class.java),
                    linha.getObject("created_at", OffsetDateTime::class.java).toInstant(),
                    linha.getObject("expires_at", OffsetDateTime::class.java).toInstant(),
                    linha.getObject("revoked_at", OffsetDateTime::class.java) != null,
                )
            }.optional().orElse(null) ?: return SessionRotation.Invalid

        if (now < sessao.criadaEm) return SessionRotation.Invalid
        if (now >= sessao.expiraEm) return SessionRotation.Expired
        val ativo = tokenId == sessao.tokenAtivo
        if (!ativo && !foiConsumido(sessionId, tokenId)) return SessionRotation.Invalid
        if (sessao.revogada) return SessionRotation.Revoked

        if (ativo) {
            require(nextTokenId != tokenId) { "O novo token deve ter um identificador distinto" }
            banco.sql("insert into consumed_refresh_tokens (token_id, session_id) values (:token, :sessao)")
                .param("token", tokenId).param("sessao", sessionId).update()
            banco.sql("update sessions set active_refresh_token_id = :novo where id = :sessao")
                .param("novo", nextTokenId).param("sessao", sessionId).update()
            return SessionRotation.Rotated(preparar(now, sessao.expiraEm))
        }

        // O retorno confirma a revogação mesmo quando o caso de uso recusa a renovação.
        banco.sql("update sessions set revoked_at = :agora where id = :sessao")
            .param("agora", now.atOffset(ZoneOffset.UTC)).param("sessao", sessionId).update()
        return SessionRotation.Reused
    }

    /** Verifica se o identificador já foi consumido na sessão indicada. */
    private fun foiConsumido(sessao: UUID, token: UUID): Boolean = banco.sql(
        "select exists (select 1 from consumed_refresh_tokens where token_id = :token and session_id = :sessao)",
    ).param("token", token).param("sessao", sessao).query(Boolean::class.javaObjectType).single()

    /** Estado persistido necessário para classificar o refresh sob bloqueio. */
    private data class EstadoDaSessao(
        val tokenAtivo: UUID,
        val criadaEm: Instant,
        val expiraEm: Instant,
        val revogada: Boolean,
    )

    /**
     * Revoga as sessões encontradas sob o bloqueio da conta. Se um login
     * concorrente gravou uma sessão antes do bloqueio, a revogação também a
     * alcança e seu instante respeita a data de criação.
     */
    @Transactional
    fun revokeAll(accountId: UUID, now: Instant) {
        if (contas.lockById(accountId) == null) return
        banco.sql(
            """
            update sessions set revoked_at = greatest(:agora, created_at)
            where account_id = :conta and revoked_at is null
            """.trimIndent(),
        ).param("conta", accountId).param("agora", now.atOffset(ZoneOffset.UTC)).update()
    }
}

/** Resultado detalhado da rotação e valor preparado na mesma transação. */
internal sealed interface SessionRotation<out T> {
    /** A rotação foi aceita e o valor preparado será devolvido após a confirmação. */
    data class Rotated<T>(val valor: T) : SessionRotation<T>

    /** A sessão foi revogada pela reapresentação de um token já consumido. */
    data object Reused : SessionRotation<Nothing>

    /** O vínculo entre conta, sessão e token não permitiu a renovação. */
    data object Invalid : SessionRotation<Nothing>

    /** O prazo absoluto da sessão foi atingido. */
    data object Expired : SessionRotation<Nothing>

    /** A sessão correspondente já estava revogada. */
    data object Revoked : SessionRotation<Nothing>
}
