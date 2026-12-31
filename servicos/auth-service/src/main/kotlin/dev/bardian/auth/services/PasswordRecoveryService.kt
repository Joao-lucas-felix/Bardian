/** Emite e consome provas temporárias de recuperação de senha. */
package dev.bardian.auth.services

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.CredentialMutationPersistence
import dev.bardian.auth.repositories.RecoveryProofPersistence
import dev.bardian.auth.repositories.SessionPersistence
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.util.Base64
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import org.slf4j.LoggerFactory
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/** Saída operacional para entregar [link] somente ao [destinatario] cadastrado. */
fun interface RecoveryEmail {
    /** Envia a mensagem ou sinaliza falha ao processador de recuperação. */
    fun send(destinatario: String, link: URI)
}

/** Estado da admissão do pedido na fila, independente da existência da conta. */
enum class RecoveryRequestResult {
    Accepted,
    Unavailable,
}

/** Resultado de uma tentativa de redefinição de senha. */
enum class RecoveryResetResult {
    Changed,
    InvalidProof,
    InvalidPassword,
}

/**
 * Admite pedidos em um [Executor] assíncrono e envia por [RecoveryEmail] após o commit.
 * A URL HTTPS configura o destino da aplicação. O banco recebe apenas o resumo da prova.
 * A conclusão usa o mesmo bloqueio de conta que as demais mutações de identidade.
 */
class PasswordRecoveryService(
    private val contas: AccountRepository,
    private val credenciais: CredentialMutationPersistence,
    private val provas: RecoveryProofPersistence,
    private val sessoes: SessionPersistence,
    private val codificador: PasswordEncoder,
    private val relogio: Clock,
    gerenciador: PlatformTransactionManager,
    private val fila: Executor,
    private val destino: URI,
    private val email: RecoveryEmail,
) {
    private val transacao = TransactionTemplate(gerenciador)
    private val aleatorio = SecureRandom()
    private val logger = LoggerFactory.getLogger(javaClass)

    init {
        require(destino.scheme.equals("https", ignoreCase = true) && destino.host != null &&
            destino.rawUserInfo == null && destino.rawQuery == null && destino.rawFragment == null
        ) { "Configure uma URL HTTPS de recuperação sem credenciais, consulta ou fragmento." }
    }

    /**
     * Enfileira o pedido de [endereco] sem consultar contas nem esperar a entrega.
     * Fila cheia ou encerrada devolve [RecoveryRequestResult.Unavailable].
     */
    fun request(endereco: String): RecoveryRequestResult {
        val candidato = endereco.trim().takeIf { it.length <= 254 }.orEmpty()
        return try {
            fila.execute { processar(candidato) }
            RecoveryRequestResult.Accepted
        } catch (falha: RejectedExecutionException) {
            RecoveryRequestResult.Unavailable
        }
    }

    /**
     * Redefine [novaSenha] usando [prova]. Prova inelegível recebe uma rejeição
     * comum. Senha inválida preserva a prova. Falhas de persistência propagam
     * após reverter o consumo, a credencial e a revogação das sessões.
     */
    fun reset(prova: String, novaSenha: String): RecoveryResetResult {
        if (!FORMATO_PROVA.matches(prova)) return RecoveryResetResult.InvalidProof
        val bytes = Base64.getUrlDecoder().decode(prova)
        if (BASE64_URL.encodeToString(bytes) != prova) return RecoveryResetResult.InvalidProof

        val resumo = resumir(bytes)
        val conta = provas.findEligibleAccount(resumo, relogio.instant()) ?: return RecoveryResetResult.InvalidProof
        val senha = normalizePassword(novaSenha)
        // Derivar antes do bloqueio reduz o tempo em que a conta fica indisponível.
        val hash = if (isValidNewPassword(senha)) checkNotNull(codificador.encode(senha)) else null
        return checkNotNull(transacao.execute {
            if (contas.lockById(conta) == null) return@execute RecoveryResetResult.InvalidProof
            val agora = relogio.instant()
            if (hash == null) {
                return@execute if (provas.findEligibleAccount(resumo, agora) == conta) {
                    RecoveryResetResult.InvalidPassword
                } else {
                    RecoveryResetResult.InvalidProof
                }
            }
            if (!provas.consume(conta, resumo, agora)) return@execute RecoveryResetResult.InvalidProof
            credenciais.updatePasswordHash(conta, hash)
            sessoes.revokeAll(conta, agora)
            RecoveryResetResult.Changed
        })
    }

    /** Confirma a emissão antes de chamar o provedor e registra falhas sem dados do pedido. */
    private fun processar(endereco: String) {
        val entrega = try {
            transacao.execute { emitir(endereco) }
        } catch (falha: RuntimeException) {
            logger.error("Não foi possível emitir a prova de recuperação.")
            return
        }
        if (entrega == null) return

        try {
            email.send(entrega.endereco, entrega.link)
        } catch (falha: RuntimeException) {
            logger.warn("Não foi possível entregar o email de recuperação.")
        }
    }

    /** Revalida o vínculo do email e controla o reenvio sob o bloqueio da conta. */
    private fun emitir(endereco: String): Entrega? {
        val localizada = contas.findByEmail(endereco) ?: return null
        if (contas.lockById(localizada.id) == null) return null
        val atual = contas.findByEmail(endereco)?.takeIf { it.id == localizada.id } ?: return null
        val agora = relogio.instant()
        val anterior = provas.findLastIssuedAt(atual.id)
        if (anterior != null && agora.isBefore(anterior.plusSeconds(60))) return null

        val bytes = ByteArray(32).also(aleatorio::nextBytes)
        provas.issue(atual.id, UUID.randomUUID(), resumir(bytes), agora)
        return Entrega(atual.email, URI.create("${destino.toASCIIString()}?proof=${BASE64_URL.encodeToString(bytes)}"))
    }

    /** Deriva o verificador persistido a partir dos bytes aleatórios da prova. */
    private fun resumir(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    /** Material usado exclusivamente para o envio depois da confirmação da transação. */
    private class Entrega(val endereco: String, val link: URI)

    /** Mantém a representação canônica da prova compatível com parâmetros de URL. */
    private companion object {
        val BASE64_URL = Base64.getUrlEncoder().withoutPadding()
        val FORMATO_PROVA = Regex("[A-Za-z0-9_-]{43}")
    }
}
