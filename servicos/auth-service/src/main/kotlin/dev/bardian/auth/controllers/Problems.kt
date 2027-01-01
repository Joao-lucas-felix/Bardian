/** Respostas uniformes para recusas na cadeia de segurança e nos controladores. */
package dev.bardian.auth.controllers

import org.springframework.http.*
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.annotation.*
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException

/** Catálogo de erros sem incluir valores recebidos do cliente. */
enum class Problem(val status: HttpStatus, val detail: String) {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Verifique os dados informados."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Email ou senha inválidos."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Credencial ausente ou inválida."),
    INVALID_CSRF(HttpStatus.FORBIDDEN, "Prova CSRF ausente ou inválida."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Operação não permitida."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Conta não encontrada."),
    EMAIL_CONFLICT(HttpStatus.CONFLICT, "Endereço indisponível."),
    UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Serviço temporariamente indisponível.");

    /** Monta o documento RFC 9457 com identificador independente da mensagem. */
    fun body() = ProblemDetail.forStatusAndDetail(status, detail).apply {
        setProperty("code", name.lowercase())
    }
}

/** Interrompe a operação com uma recusa prevista no contrato. */
class Refusal(val problem: Problem) : RuntimeException()

/** Converte recusas e erros de leitura sem revelar detalhes internos. */
@RestControllerAdvice
class Problems {
    /** Traduz o resultado de negócio para o status correspondente. */
    @ExceptionHandler
    fun refused(error: Refusal) = error.problem.body()

    /** JSON inválido ou UUID malformado recebe a mesma resposta de validação. */
    @ExceptionHandler(HttpMessageNotReadableException::class, MethodArgumentTypeMismatchException::class)
    fun invalid() = Problem.INVALID_REQUEST.body()
}
