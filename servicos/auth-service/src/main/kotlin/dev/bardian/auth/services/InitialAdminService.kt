/** Provisiona a primeira conta administrativa sobre a persistência de identidade. */
package dev.bardian.auth.services

import dev.bardian.auth.repositories.AccountPersistence
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Mantém o cadastro inicial e a concessão da role administrativa em uma transação. */
@Service
@Profile("!bootstrap")
class InitialAdminService(
    private val banco: JdbcClient,
    private val cadastro: RegistrationService,
    private val contas: AccountPersistence,
) {
    /**
     * Valida [email], [username] e [password] sem expor seus valores.
     * Com administrador existente, a chamada é idempotente. Sem administrador,
     * cadastra a conta e falha se o endereço já pertencer a uma conta comum.
     */
    @Transactional
    fun provision(email: String, username: String, password: String) {
        check(
            emailError(email.trim()) == null &&
                usernameError(username.trim()) == null &&
                isValidNewPassword(normalizePassword(password)),
        ) { "Configuração inválida para o primeiro administrador." }

        // O catálogo já contém a role. Bloqueá-la coordena inicializações concorrentes.
        banco.sql("select name from roles where name = 'admin' for no key update")
            .query(String::class.java).single()
        val existeAdmin = banco.sql(
            "select exists (select 1 from account_roles where role_name = 'admin')",
        ).query(Boolean::class.javaObjectType).single()
        if (existeAdmin) return

        when (val resultado = cadastro.register(RegistrationCommand(email, username, password))) {
            is RegistrationResult.Registered -> contas.addRole(resultado.accountId, "admin")
            RegistrationResult.EmailAlreadyRegistered -> error("O endereço configurado já pertence a uma conta.")
            is RegistrationResult.InvalidFields -> error("Configuração inválida para o primeiro administrador.")
        }
    }
}
