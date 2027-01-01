/** Operações HTTP de conta, credenciais e administração. */
package dev.bardian.auth.controllers

import dev.bardian.auth.models.dtos.requests.*
import dev.bardian.auth.models.dtos.responses.AccountResponseDTO
import dev.bardian.auth.services.*
import dev.bardian.auth.services.TokenService.Identidade
import java.util.UUID
import org.springframework.context.annotation.Profile
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*

/** Delega as regras ao domínio e obtém o ator exclusivamente do contexto autenticado. */
@RestController
@RequestMapping("/api/v1")
@Profile("!bootstrap")
class AccountController(
    private val cadastro: RegistrationService,
    private val contas: AccountService,
    private val senhas: PasswordChangeService,
    private val roles: RoleAdministrationService,
) {
    /** Oculta a distinção entre endereço duplicado e criação. */
    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cadastrar(@RequestBody dados: RegisterRequestDTO) {
        val comando = with(dados) { RegistrationCommand(email, username, password, firstName, lastName) }
        if (cadastro.register(comando) is RegistrationResult.InvalidFields) throw Refusal(Problem.INVALID_REQUEST)
    }

    /** Devolve somente dados públicos ao próprio titular. */
    @GetMapping("/accounts/me")
    fun consultar(@AuthenticationPrincipal ator: Identidade) =
        contas.findOwnAccount(ator.id)?.let(::AccountResponseDTO) ?: throw Refusal(Problem.UNAUTHORIZED)

    /** Mantém propriedades omitidas e devolve o estado após a edição. */
    @PatchMapping("/accounts/me")
    fun editar(@AuthenticationPrincipal ator: Identidade, @RequestBody dados: UpdateAccountRequestDTO): AccountResponseDTO {
        val edicao = try {
            with(dados) { ProfileEdit(campo(username), campo(firstName), campo(lastName)) }
        } catch (_: IllegalArgumentException) {
            throw Refusal(Problem.INVALID_REQUEST)
        }
        return when (contas.editProfile(ator.id, edicao)) {
            ProfileEditResult.AccountNotFound -> throw Refusal(Problem.UNAUTHORIZED)
            is ProfileEditResult.InvalidFields -> throw Refusal(Problem.INVALID_REQUEST)
            ProfileEditResult.Updated, ProfileEditResult.Unchanged -> consultar(ator)
        }
    }

    /** Distingue colisão de endereço de falha na confirmação da senha. */
    @PatchMapping("/accounts/me/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun email(@AuthenticationPrincipal ator: Identidade, @RequestBody dados: ChangeEmailRequestDTO) {
        when (contas.changeEmail(ator.id, dados.newEmail, dados.currentPassword)) {
            EmailChangeResult.EmailAlreadyRegistered -> throw Refusal(Problem.EMAIL_CONFLICT)
            EmailChangeResult.AccountNotFound, EmailChangeResult.InvalidCredentials -> throw Refusal(Problem.UNAUTHORIZED)
            is EmailChangeResult.InvalidFields -> throw Refusal(Problem.INVALID_REQUEST)
            EmailChangeResult.Updated, EmailChangeResult.Unchanged -> Unit
        }
    }

    /** Exige a credencial atual antes de aceitar a nova senha. */
    @PatchMapping("/accounts/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun senha(@AuthenticationPrincipal ator: Identidade, @RequestBody dados: ChangePasswordRequestDTO) {
        when (senhas.changePassword(ator.id, dados.currentPassword, dados.newPassword)) {
            PasswordChangeResult.InvalidCredentials -> throw Refusal(Problem.UNAUTHORIZED)
            PasswordChangeResult.InvalidNewPassword -> throw Refusal(Problem.INVALID_REQUEST)
            PasswordChangeResult.Changed -> Unit
        }
    }

    /** Concede ou remove administração de outra conta com revalidação no banco. */
    @RequestMapping("/accounts/{id}/roles/admin", method = [RequestMethod.PUT, RequestMethod.DELETE])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun administrar(@AuthenticationPrincipal ator: Identidade, @PathVariable id: UUID,
                    pedido: jakarta.servlet.http.HttpServletRequest) {
        if ("admin" in ator.roles && ator.id == id) throw Refusal(Problem.INVALID_REQUEST)
        when (roles.setAdmin(ator.id, ator.roles, id, pedido.method == "PUT")) {
            RoleAdministrationResult.Forbidden -> throw Refusal(Problem.FORBIDDEN)
            RoleAdministrationResult.TargetNotFound -> throw Refusal(Problem.NOT_FOUND)
            RoleAdministrationResult.Changed, RoleAdministrationResult.Unchanged -> Unit
        }
    }
}
