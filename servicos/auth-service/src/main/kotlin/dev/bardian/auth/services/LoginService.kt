/** Autenticação por credencial local e abertura de sessão. */
package dev.bardian.auth.services

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.SessionPersistence
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Profile
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service

/** Resultado interno da autenticação, com rejeição comum para credenciais inválidas. */
sealed interface LoginResult {
    /** Par emitido para uma sessão persistida. A representação textual omite os tokens. */
    data class Authenticated(val accessToken: String, val refreshToken: String) : LoginResult {
        /** Evita expor o par em mensagens e registros. */
        override fun toString(): String = "Authenticated"
    }

    /** Indica que o email ou a senha não permitiu autenticar a conta. */
    data object InvalidCredentials : LoginResult
}

/**
 * Autentica com o repositório de contas e o codificador de credenciais locais.
 * Usa o emissor de tokens e o relógio fornecidos pelo chamador.
 */
@Service
@Profile("!bootstrap")
@ConditionalOnProperty(prefix = "bardian.auth.signing", name = ["enabled"], havingValue = "true")
class LoginService(
    private val contas: AccountRepository,
    private val credenciais: AccountPersistence,
    private val sessoes: SessionPersistence,
    private val codificador: PasswordEncoder,
    private val tokens: TokenService,
    private val relogio: Clock,
) {
    // Executa a mesma verificação de hash quando não há uma credencial cadastrada.
    private val hashParaContaAusente = checkNotNull(codificador.encode(UUID.randomUUID().toString()))

    /**
     * Verifica [email] e [senha] e devolve a rejeição comum ou o par da nova sessão.
     * Serializa a validação da credencial, a leitura de roles e a criação da sessão
     * com alterações na conta.
     * Falhas de assinatura e persistência são propagadas sem entregar tokens.
     */
    fun login(email: String, senha: String): LoginResult {
        val endereco = email.trim()
        val normalizada = normalizePassword(senha)
        val conta = contas.findByEmail(endereco)
        if (conta == null) {
            codificador.matches(normalizada, hashParaContaAusente)
            return LoginResult.InvalidCredentials
        }
        return credenciais.withAccountLock(conta.id) {
            // A busca inicial encontra o UUID. O endereço pode ter mudado enquanto aguardávamos o bloqueio.
            val atual = contas.findByEmail(endereco)?.takeIf { it.id == conta.id }
            val hash = atual?.let { credenciais.findPasswordHash(it.id) }
            val senhaValida = codificador.matches(normalizada, hash ?: hashParaContaAusente)
            if (!senhaValida || hash == null) return@withAccountLock LoginResult.InvalidCredentials
            criarSessao(conta.id)
        } ?: LoginResult.InvalidCredentials
    }

    /** Prepara o par de tokens e grava a sessão sob o bloqueio da conta do login. */
    private fun criarSessao(contaId: UUID): LoginResult.Authenticated {
        // O banco e os JWTs recebem o mesmo instante, com a precisão de segundos do JWT.
        val agora = relogio.instant().truncatedTo(ChronoUnit.SECONDS)
        val sessao = UUID.randomUUID()
        val refreshId = UUID.randomUUID()
        val roles = credenciais.findRoles(contaId)
        val par = tokens.emitir(contaId, sessao, refreshId, roles, agora, agora.plusSeconds(12 * 60 * 60))
        sessoes.create(contaId, sessao, refreshId, agora)
        return par
    }
}
