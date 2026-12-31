/** Renovação do par de tokens de uma sessão autenticada. */
package dev.bardian.auth.services

import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.SessionPersistence
import dev.bardian.auth.repositories.SessionRotation
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service

/** Resultado interno da renovação, sem exposição de tokens nas recusas. */
sealed interface RefreshResult {
    /** Novo par de uma rotação confirmada. */
    data class Renewed(val accessToken: String, val refreshToken: String) : RefreshResult {
        /** Omite os tokens em mensagens e registros. */
        override fun toString(): String = "Renewed"
    }

    /** O perfil, a assinatura ou o vínculo do token é inválido. */
    data object Invalid : RefreshResult

    /** O token ou a sessão atingiu o prazo de validade. */
    data object Expired : RefreshResult

    /** A reapresentação de um token consumido revogou a sessão. */
    data object Reused : RefreshResult

    /** A sessão já estava revogada. */
    data object SessionRevoked : RefreshResult
}

/** Valida o refresh e coordena sua rotação com as roles atuais da conta. */
@Service
@Profile("!bootstrap")
@ConditionalOnProperty(prefix = "bardian.auth.signing", name = ["enabled"], havingValue = "true")
class RefreshService(
    private val contas: AccountPersistence,
    private val sessoes: SessionPersistence,
    private val tokens: TokenService,
    private val relogio: Clock,
) {
    /**
     * Classifica [refreshToken] e revalida seu prazo após obter o bloqueio.
     * A assinatura do novo par faz parte da transação, e falhas de assinatura
     * ou persistência são propagadas sem entregar tokens.
     */
    fun refresh(refreshToken: String): RefreshResult {
        val agora = relogio.instant()
        val claims = tokens.lerRefresh(refreshToken, agora) ?: return RefreshResult.Invalid
        if (agora >= claims.expiraEm) return RefreshResult.Expired

        val novoId = UUID.randomUUID()
        val rotacao = sessoes.rotateAndPrepare(
            claims.conta, claims.sessao, claims.token, novoId, relogio::instant, claims.expiraEm,
        ) { instanteDaRotacao, fim ->
            val roles = contas.findRoles(claims.conta)
            val emissao = instanteDaRotacao.truncatedTo(ChronoUnit.SECONDS)
            val par = tokens.emitir(claims.conta, claims.sessao, novoId, roles, emissao, fim)
            RefreshResult.Renewed(par.accessToken, par.refreshToken)
        }
        return when (rotacao) {
            is SessionRotation.Rotated -> rotacao.valor
            SessionRotation.Invalid -> RefreshResult.Invalid
            SessionRotation.Expired -> RefreshResult.Expired
            SessionRotation.Reused -> RefreshResult.Reused
            SessionRotation.Revoked -> RefreshResult.SessionRevoked
        }
    }
}
