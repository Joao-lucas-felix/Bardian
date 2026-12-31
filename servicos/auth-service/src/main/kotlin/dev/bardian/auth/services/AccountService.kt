/** Consulta e alterações que a conta autenticada pode executar sobre si mesma. */
package dev.bardian.auth.services

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.RecoveryProofPersistence
import dev.bardian.auth.repositories.SessionPersistence
import dev.bardian.auth.repositories.isAccountEmailConflict
import java.time.Instant
import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.dao.DuplicateKeyException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional

/** Dados visíveis ao titular, com tag textual e roles consultadas no banco. */
data class OwnAccount(
    val id: UUID,
    val email: String,
    val username: String,
    val tag: String,
    val firstName: String?,
    val lastName: String?,
    val roles: Set<String>,
    val createdAt: Instant,
)

/** Distingue campo omitido de valor explícito, inclusive nulo. */
sealed interface ProfileField {
    /** Preserva o campo armazenado. */
    data object Omitted : ProfileField

    /** Aplica [value]. Nulo é válido apenas para nomes opcionais. */
    data class Value(val value: String?) : ProfileField
}

/** Campos que o titular pode editar sem alterar a credencial de login. */
data class ProfileEdit(
    val username: ProfileField = ProfileField.Omitted,
    val firstName: ProfileField = ProfileField.Omitted,
    val lastName: ProfileField = ProfileField.Omitted,
)

/** Resultados da edição de perfil. Falhas inesperadas do banco são propagadas. */
sealed interface ProfileEditResult {
    /** Os dados e a data de atualização foram gravados. */
    data object Updated : ProfileEditResult

    /** A edição não alterou os valores armazenados. */
    data object Unchanged : ProfileEditResult

    /** A identidade autenticada deixou de corresponder a uma conta. */
    data object AccountNotFound : ProfileEditResult

    /** [errors] informa campos inválidos sem reproduzir os valores recebidos. */
    data class InvalidFields(val errors: Map<String, String>) : ProfileEditResult
}

/** Resultados da troca de email. Falhas inesperadas do banco são propagadas. */
sealed interface EmailChangeResult {
    /** Email, revogação de sessões e invalidação da prova foram confirmados juntos. */
    data object Updated : EmailChangeResult

    /** O email solicitado é equivalente ao armazenado segundo o banco. */
    data object Unchanged : EmailChangeResult

    /** A identidade autenticada deixou de corresponder a uma conta. */
    data object AccountNotFound : EmailChangeResult

    /** A senha atual não confirmou a credencial da conta. */
    data object InvalidCredentials : EmailChangeResult

    /** O índice único recusou o endereço em uso por outra conta. */
    data object EmailAlreadyRegistered : EmailChangeResult

    /** [errors] informa o motivo da rejeição sem incluir o endereço. */
    data class InvalidFields(val errors: Map<String, String>) : EmailChangeResult
}

/** Usa a identidade já autenticada pelo chamador como única conta das operações. */
@Service
@Profile("!bootstrap")
class AccountService(
    private val contas: AccountRepository,
    private val persistencia: AccountPersistence,
    private val sessoes: SessionPersistence,
    private val provas: RecoveryProofPersistence,
    private val codificador: PasswordEncoder,
) {
    /** Consulta dados e roles de [contaAutenticada] no mesmo retrato transacional. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun findOwnAccount(contaAutenticada: UUID): OwnAccount? = contas.findById(contaAutenticada)?.let { conta ->
        OwnAccount(
            conta.id, conta.email, conta.username, conta.tag, conta.firstName, conta.lastName,
            persistencia.findRoles(conta.id), conta.createdAt,
        )
    }

    /**
     * Aplica apenas os campos presentes em [edicao] à [contaAutenticada].
     * Edições simultâneas leem o estado vigente sob o bloqueio. Não revoga sessões.
     */
    fun editProfile(contaAutenticada: UUID, edicao: ProfileEdit): ProfileEditResult =
        persistencia.withAccountLock(contaAutenticada) {
            val anterior = checkNotNull(contas.findById(contaAutenticada))
            val username = edicao.username.resolver(anterior.username) { it?.trim() }
            val nome = edicao.firstName.resolver(anterior.firstName, ::normalizeDisplayName)
            val sobrenome = edicao.lastName.resolver(anterior.lastName, ::normalizeDisplayName)
            val erros = buildMap {
                if (edicao.username is ProfileField.Value) usernameError(username)?.let { put("username", it) }
                if (edicao.firstName is ProfileField.Value) displayNameError(nome)?.let { put("firstName", it) }
                if (edicao.lastName is ProfileField.Value) displayNameError(sobrenome)?.let { put("lastName", it) }
            }
            if (erros.isNotEmpty()) return@withAccountLock ProfileEditResult.InvalidFields(erros)

            val atual = anterior.copy(username = checkNotNull(username), firstName = nome, lastName = sobrenome)
            if (atual == anterior) return@withAccountLock ProfileEditResult.Unchanged
            persistencia.updateProfile(atual.copy(updatedAt = Instant.now()))
            ProfileEditResult.Updated
        } ?: ProfileEditResult.AccountNotFound

    /**
     * Troca o endereço de [contaAutenticada] para [novoEmail] após confirmar [senhaAtual].
     * A alteração efetiva invalida a prova pendente e revoga todas as sessões no mesmo commit.
     * Um conflito de unicidade retorna um resultado de domínio após a reversão da gravação.
     */
    fun changeEmail(contaAutenticada: UUID, novoEmail: String, senhaAtual: String): EmailChangeResult {
        val email = novoEmail.trim()
        emailError(email)?.let { return EmailChangeResult.InvalidFields(mapOf("email" to it)) }

        try {
            return persistencia.withAccountLock(contaAutenticada) {
                val hash = persistencia.findPasswordHash(contaAutenticada)
                if (hash == null || !codificador.matches(normalizePassword(senhaAtual), hash)) {
                    return@withAccountLock EmailChangeResult.InvalidCredentials
                }
                if (contas.findByEmail(email)?.id == contaAutenticada) return@withAccountLock EmailChangeResult.Unchanged

                val agora = Instant.now()
                persistencia.updateEmail(contaAutenticada, email, agora)
                provas.invalidateActive(contaAutenticada, agora)
                sessoes.revokeAll(contaAutenticada, agora)
                EmailChangeResult.Updated
            } ?: EmailChangeResult.AccountNotFound
        } catch (erro: DuplicateKeyException) {
            if (erro.isAccountEmailConflict()) return EmailChangeResult.EmailAlreadyRegistered
            throw erro
        }
    }

    /** Preserva [anterior] para campo omitido e aplica [normalizar] apenas ao valor informado. */
    private fun ProfileField.resolver(anterior: String?, normalizar: (String?) -> String?): String? = when (this) {
        ProfileField.Omitted -> anterior
        is ProfileField.Value -> normalizar(value)
    }
}
