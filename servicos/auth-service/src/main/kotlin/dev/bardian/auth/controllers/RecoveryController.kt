/** Recuperação pública por prova temporária. */
package dev.bardian.auth.controllers

import dev.bardian.auth.models.dtos.requests.ForgotPasswordRequestDTO
import dev.bardian.auth.models.dtos.requests.ResetPasswordRequestDTO
import dev.bardian.auth.services.*
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Profile
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

/** Publica as rotas quando a entrega de email estiver configurada. */
@RestController
@Profile("!bootstrap")
@ConditionalOnProperty(name = ["bardian.auth.recovery.enabled"], havingValue = "true")
@RequestMapping("/api/v1/auth/password")
class RecoveryController(private val service: PasswordRecoveryService) {
    /** Aceita pedidos independentemente da existência de conta para o endereço. */
    @PostMapping("/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun solicitar(@RequestBody dados: ForgotPasswordRequestDTO) {
        if (emailError(dados.email.trim()) != null) throw Refusal(Problem.INVALID_REQUEST)
        if (service.request(dados.email) == RecoveryRequestResult.Unavailable) throw Refusal(Problem.UNAVAILABLE)
    }

    /** Uniformiza prova recusada e senha inválida. */
    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun concluir(@RequestBody dados: ResetPasswordRequestDTO) {
        if (service.reset(dados.token, dados.newPassword) != RecoveryResetResult.Changed) {
            throw Refusal(Problem.INVALID_REQUEST)
        }
    }
}
