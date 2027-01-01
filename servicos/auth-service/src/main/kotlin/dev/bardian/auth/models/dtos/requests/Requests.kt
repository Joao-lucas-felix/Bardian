/** Entradas HTTP sem representação textual de credenciais. */
package dev.bardian.auth.models.dtos.requests

import dev.bardian.auth.services.ProfileField
import tools.jackson.databind.JsonNode

/** Cadastro sem tag nem atribuições administrativas. */
class RegisterRequestDTO(val email: String, val username: String, val password: String,
                         val firstName: String? = null, val lastName: String? = null)

/** Credenciais de entrada. */
class LoginRequestDTO(val email: String, val password: String)

/** Confirmação de titularidade para trocar o endereço. */
class ChangeEmailRequestDTO(val currentPassword: String, val newEmail: String)

/** Confirmação de titularidade para substituir a senha. */
class ChangePasswordRequestDTO(val currentPassword: String, val newPassword: String)

/** Destinatário da recuperação. */
class ForgotPasswordRequestDTO(val email: String)

/** Prova de uso único e senha substituta. */
class ResetPasswordRequestDTO(val token: String, val newPassword: String)

/** Preserva a distinção entre propriedade ausente e nulo explícito. */
class UpdateAccountRequestDTO {
    var username: JsonNode? = null
    var firstName: JsonNode? = null
    var lastName: JsonNode? = null

    /** O desserializador representa nulo explícito com NullNode. */
    fun campo(valor: JsonNode?): ProfileField = when {
        valor == null -> ProfileField.Omitted
        valor.isNull -> ProfileField.Value(null)
        valor.isString -> ProfileField.Value(valor.stringValue())
        else -> throw IllegalArgumentException("Campo de perfil inválido")
    }
}
