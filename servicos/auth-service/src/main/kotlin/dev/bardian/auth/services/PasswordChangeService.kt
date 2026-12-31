/** Caso de uso de troca autenticada da senha local. */
package dev.bardian.auth.services

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.CredentialMutationPersistence
import dev.bardian.auth.repositories.RecoveryProofPersistence
import dev.bardian.auth.repositories.SessionPersistence
import java.time.Instant
import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Resultados da troca de senha, sem incluir as credenciais recebidas. */
enum class PasswordChangeResult {
    Changed,
    InvalidCredentials,
    InvalidNewPassword,
}

/** Altera a credencial do titular e encerra sua capacidade de renovar sessões existentes. */
@Service
@Profile("!bootstrap")
class PasswordChangeService(
    private val contas: AccountRepository,
    private val credenciais: AccountPersistence,
    private val alteracoes: CredentialMutationPersistence,
    private val provas: RecoveryProofPersistence,
    private val sessoes: SessionPersistence,
    private val codificador: PasswordEncoder,
) {
    /**
     * Usa [titularAutenticado] derivado da autenticação e confirma [senhaAtual] sob bloqueio.
     * Aplica a política de cadastro a [novaSenha]. Em sucesso, altera o hash, invalida a prova
     * pendente e revoga todas as sessões do titular na mesma transação. Falhas de persistência
     * são propagadas e revertem os efeitos da troca.
     */
    @Transactional
    fun changePassword(titularAutenticado: UUID, senhaAtual: String, novaSenha: String): PasswordChangeResult {
        if (contas.lockById(titularAutenticado) == null) return PasswordChangeResult.InvalidCredentials
        val hash = credenciais.findPasswordHash(titularAutenticado) ?: return PasswordChangeResult.InvalidCredentials
        if (!codificador.matches(normalizePassword(senhaAtual), hash)) return PasswordChangeResult.InvalidCredentials

        val normalizada = normalizePassword(novaSenha)
        if (!isValidNewPassword(normalizada)) return PasswordChangeResult.InvalidNewPassword
        val novoHash = checkNotNull(codificador.encode(normalizada))

        val agora = Instant.now()
        alteracoes.updatePasswordHash(titularAutenticado, novoHash)
        provas.invalidateActive(titularAutenticado, agora)
        sessoes.revokeAll(titularAutenticado, agora)
        return PasswordChangeResult.Changed
    }
}
