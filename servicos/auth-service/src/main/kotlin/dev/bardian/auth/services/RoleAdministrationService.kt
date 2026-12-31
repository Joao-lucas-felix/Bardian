/** Caso de uso para atribuir ou retirar privilégios administrativos. */
package dev.bardian.auth.services

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.RoleMutationPersistence
import dev.bardian.auth.repositories.SessionPersistence
import java.time.Instant
import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Resultados de uma solicitação de alteração da role `admin`. */
enum class RoleAdministrationResult {
    Changed,
    Unchanged,
    Forbidden,
    TargetNotFound,
}

/** Autoriza mudanças na atribuição de `admin` e revoga sessões após mudanças efetivas. */
@Service
@Profile("!bootstrap")
class RoleAdministrationService(
    private val contas: AccountRepository,
    private val atribuicoes: AccountPersistence,
    private val alteracoes: RoleMutationPersistence,
    private val sessoes: SessionPersistence,
) {
    /**
     * [ator] e [rolesDoAccessTokenValidado] são extraídos de um access token já validado.
     * Se o ator possui `admin` no token e no banco, aplica [habilitado] a uma conta [alvo]
     * diferente. Uma mudança efetiva revoga as sessões do alvo na mesma transação.
     * Repetições preservam as sessões. Falhas de persistência revertem a mudança.
     */
    @Transactional
    fun setAdmin(
        ator: UUID,
        rolesDoAccessTokenValidado: Set<String>,
        alvo: UUID,
        habilitado: Boolean,
    ): RoleAdministrationResult {
        if (ator == alvo || "admin" !in rolesDoAccessTokenValidado) return RoleAdministrationResult.Forbidden

        // A ordem fixa evita impasse quando dois administradores tentam retirar a role um do outro.
        val bloqueadas = listOf(ator, alvo).sorted().mapNotNull(contas::lockById)
        if (ator !in bloqueadas || "admin" !in atribuicoes.findRoles(ator)) return RoleAdministrationResult.Forbidden
        if (alvo !in bloqueadas) return RoleAdministrationResult.TargetNotFound
        if (!alteracoes.setAdmin(alvo, habilitado)) return RoleAdministrationResult.Unchanged

        sessoes.revokeAll(alvo, Instant.now())
        return RoleAdministrationResult.Changed
    }
}
