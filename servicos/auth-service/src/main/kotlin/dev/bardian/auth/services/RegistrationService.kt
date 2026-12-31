/** Caso de uso de cadastro interno e tipos do seu contrato. */
package dev.bardian.auth.services

import dev.bardian.auth.models.AccountRecord
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.isAccountEmailConflict
import java.time.Instant
import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.dao.DuplicateKeyException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service

/**
 * Dados do cadastro. Email, nome de usuário e senha são obrigatórios.
 * Nome e sobrenome são opcionais. A entrada pode conter uma senha em claro.
 */
data class RegistrationCommand(
    val email: String,
    val username: String,
    val password: String,
    val firstName: String? = null,
    val lastName: String? = null,
) {
    /** Mantém a senha e os demais dados pessoais fora da representação textual. */
    override fun toString(): String = "RegistrationCommand"
}

/** Resultados esperados do cadastro, sem incluir credenciais. */
sealed interface RegistrationResult {
    /** Identifica a conta após a gravação confirmada. */
    data class Registered(val accountId: UUID) : RegistrationResult

    /** Associa cada campo inválido a um motivo, sem incluir o valor recebido. */
    data class InvalidFields(val errors: Map<String, String>) : RegistrationResult

    /** Indica conflito com a unicidade de email, inclusive em chamadas concorrentes. */
    data object EmailAlreadyRegistered : RegistrationResult
}

/**
 * Valida a entrada e delega a gravação atômica da conta, da credencial e da role inicial.
 * Recebe o repositório transacional, o codificador de senhas e o gerador de tags.
 */
@Service
@Profile("!bootstrap")
class RegistrationService(
    private val persistencia: AccountPersistence,
    private val codificador: PasswordEncoder,
    private val tags: RegistrationTagGenerator,
) {
    /**
     * Cadastra a conta descrita em [entrada] e devolve o seu UUID ou uma rejeição de domínio.
     * Falhas de gravação diferentes de email duplicado são propagadas.
     */
    fun register(entrada: RegistrationCommand): RegistrationResult {
        val email = entrada.email.trim()
        val username = entrada.username.trim()
        val senha = normalizePassword(entrada.password)
        val nome = normalizeDisplayName(entrada.firstName)
        val sobrenome = normalizeDisplayName(entrada.lastName)
        val erros = validar(email, username, senha, nome, sobrenome)
        if (erros.isNotEmpty()) return RegistrationResult.InvalidFields(erros)

        val agora = Instant.now()
        val conta = AccountRecord(UUID.randomUUID(), email, username, tags.generate(), nome, sobrenome, agora, agora)
        val hash = checkNotNull(codificador.encode(senha))
        try {
            persistencia.create(conta, hash)
        } catch (erro: DuplicateKeyException) {
            // O índice de email arbitra concorrência e a transação de criação já foi revertida.
            if (erro.isAccountEmailConflict()) return RegistrationResult.EmailAlreadyRegistered
            throw erro
        }
        return RegistrationResult.Registered(conta.id)
    }

    /** Devolve os motivos de validação para os campos já normalizados. */
    private fun validar(
        email: String,
        username: String,
        senha: String,
        nome: String?,
        sobrenome: String?,
    ): Map<String, String> = buildMap {
        emailError(email)?.let { put("email", it) }
        usernameError(username)?.let { put("username", it) }
        if (!isValidNewPassword(senha)) {
            put("password", "Use de 15 a 128 caracteres.")
        }
        displayNameError(nome)?.let { put("firstName", it) }
        displayNameError(sobrenome)?.let { put("lastName", it) }
    }
}
