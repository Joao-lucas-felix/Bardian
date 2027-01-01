/** Emissão e validação dos perfis JWT internos de acesso e renovação. */
package dev.bardian.auth.services

import com.nimbusds.jose.JOSEException
import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.crypto.RSASSAVerifier
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import java.security.KeyPair
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.text.ParseException
import java.time.Clock
import java.time.Instant
import java.util.Date
import java.util.UUID

/**
 * Aplica os perfis JWT do Bardian com um relógio, emissor e chave RSA fornecidos.
 * O identificador da chave é incluído na assinatura e exigido na validação.
 */
class TokenService(
    private val relogio: Clock,
    private val emissor: String,
    private val chaveId: String,
    privada: RSAPrivateKey,
    publicas: Map<String, RSAPublicKey>,
) {
    private val assinador = RSASSASigner(privada)
    private val verificadores = publicas.mapValues { (_, chave) -> RSASSAVerifier(chave) }

    /** Configura o emissor com um único par RSA, útil para cenários isolados. */
    constructor(relogio: Clock, emissor: String, chaveId: String, chave: KeyPair) : this(
        relogio, emissor, chaveId, chave.private as RSAPrivateKey, mapOf(chaveId to chave.public as RSAPublicKey),
    )

    /** Emite o par da [sessao], com [roles] no acesso e [refreshId] na renovação. */
    internal fun emitir(
        conta: UUID,
        sessao: UUID,
        refreshId: UUID,
        roles: Set<String>,
        agora: Instant,
        fimDaSessao: Instant,
    ): LoginResult.Authenticated {
        val fimDoAcesso = minOf(agora.plusSeconds(15 * 60), fimDaSessao)
        val acesso = claims(Perfil.ACESSO, conta, sessao, UUID.randomUUID(), agora, fimDoAcesso)
            .claim("roles", roles.sorted())
        val renovacao = claims(Perfil.RENOVACAO, conta, sessao, refreshId, agora, fimDaSessao)
        return LoginResult.Authenticated(assinar(Perfil.ACESSO, acesso), assinar(Perfil.RENOVACAO, renovacao))
    }

    /** Obtém identidade e roles somente de acesso válido e ainda vigente. */
    internal fun identidade(token: String): Identidade? {
        val agora = relogio.instant()
        val dados = claimsVerificadas(token, Perfil.ACESSO, agora) ?: return null
        if (!dados.expirationTime.toInstant().isAfter(agora)) return null
        return Identidade(UUID.fromString(dados.subject), dados.getStringListClaim("roles").toSet())
    }

    /** Identidade autenticada para autorização local. */
    class Identidade(val id: UUID, val roles: Set<String>)

    /** Confirma que [token] tem assinatura válida e atende ao perfil de acesso. */
    fun isValidAccessToken(token: String): Boolean = validar(token, Perfil.ACESSO)

    /** Confirma o perfil de renovação de [token]. O estado da sessão é verificado à parte. */
    fun isValidRefreshToken(token: String): Boolean = validar(token, Perfil.RENOVACAO)

    /** Preenche as claims comuns e a audiência exclusiva do perfil. */
    private fun claims(
        perfil: Perfil,
        conta: UUID,
        sessao: UUID,
        tokenId: UUID,
        agora: Instant,
        expiracao: Instant,
    ): JWTClaimsSet.Builder = JWTClaimsSet.Builder()
        .issuer(emissor)
        .subject(conta.toString())
        .audience(perfil.audiencia)
        .issueTime(Date.from(agora))
        .expirationTime(Date.from(expiracao))
        .jwtID(tokenId.toString())
        .claim("sid", sessao.toString())

    /** Assina as claims e serializa o JWT com o tipo e o identificador da chave no cabeçalho. */
    private fun assinar(perfil: Perfil, claims: JWTClaimsSet.Builder): String {
        val cabecalho = JWSHeader.Builder(JWSAlgorithm.RS256).type(perfil.tipo).keyID(chaveId).build()
        val jwt = SignedJWT(cabecalho, claims.build())
        jwt.sign(assinador)
        return jwt.serialize()
    }

    /** Dados de um refresh com assinatura e perfil verificados. */
    internal data class RefreshClaims(val conta: UUID, val sessao: UUID, val token: UUID, val expiraEm: Instant)

    /** Extrai os identificadores de [token] antes de classificar seu prazo. */
    internal fun lerRefresh(token: String, agora: Instant): RefreshClaims? =
        claimsVerificadas(token, Perfil.RENOVACAO, agora)?.let {
            RefreshClaims(
                UUID.fromString(it.subject), UUID.fromString(it.getStringClaim("sid")),
                UUID.fromString(it.jwtid), it.expirationTime.toInstant(),
            )
        }

    /** Confirma que o token tem perfil válido e ainda está dentro do prazo. */
    private fun validar(token: String, perfil: Perfil): Boolean {
        val agora = relogio.instant()
        return claimsVerificadas(token, perfil, agora)?.expirationTime?.toInstant()?.isAfter(agora) == true
    }

    /** Rejeita tokens malformados, de outro perfil ou com assinatura ou claims inválidas. */
    private fun claimsVerificadas(token: String, perfil: Perfil, agora: Instant): JWTClaimsSet? = try {
        val jwt = SignedJWT.parse(token)
        val cabecalho = jwt.header
        val autentico = cabecalho.algorithm == JWSAlgorithm.RS256 &&
            cabecalho.type == perfil.tipo &&
            verificadores[cabecalho.keyID]?.let(jwt::verify) == true
        if (autentico) jwt.jwtClaimsSet.takeIf { validarClaims(it, perfil, agora) } else null
    } catch (_: ParseException) {
        null
    } catch (_: JOSEException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Confere emissor, finalidade, janela de validade e presença das claims tipadas. */
    private fun validarClaims(claims: JWTClaimsSet, perfil: Perfil, agora: Instant): Boolean {
        val emissao = claims.issueTime?.toInstant() ?: return false
        val expiracao = claims.expirationTime?.toInstant() ?: return false
        if (claims.issuer != emissor || claims.audience != listOf(perfil.audiencia) ||
            emissao > agora || expiracao <= emissao ||
            expiracao > emissao.plusSeconds(perfil.prazoMaximo)
        ) return false

        UUID.fromString(claims.subject ?: return false)
        UUID.fromString(claims.jwtid ?: return false)
        UUID.fromString(claims.getStringClaim("sid") ?: return false)
        val roles = claims.claims["roles"]
        return when (perfil) {
            Perfil.ACESSO -> roles is List<*> && roles.all { it is String && it.isNotBlank() }
            Perfil.RENOVACAO -> !claims.claims.containsKey("roles")
        }
    }

    /** Define as combinações exclusivas de tipo, audiência e prazo. */
    private enum class Perfil(tipo: String, val audiencia: String, val prazoMaximo: Long) {
        ACESSO("bardian-access+jwt", "bardian-auth-api", 15 * 60L),
        RENOVACAO("bardian-refresh+jwt", "bardian-auth-refresh", 12 * 60 * 60L);

        val tipo = JOSEObjectType(tipo)
    }
}
