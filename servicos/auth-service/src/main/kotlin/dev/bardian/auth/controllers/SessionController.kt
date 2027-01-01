/** Transporte de credenciais do navegador e encerramento das sessões. */
package dev.bardian.auth.controllers

import com.nimbusds.jwt.SignedJWT
import dev.bardian.auth.models.dtos.requests.LoginRequestDTO
import dev.bardian.auth.models.dtos.responses.TokenResponseDTO
import dev.bardian.auth.services.*
import java.time.Clock
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Profile
import org.springframework.http.*
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.annotation.*

private const val COOKIE = "bardian_refresh"

/** Habilita operações de sessão apenas quando há chaves provisionadas. */
@RestController
@RequestMapping("/api/v1/auth")
@Profile("!bootstrap")
@ConditionalOnProperty(name = ["bardian.auth.signing.enabled"], havingValue = "true")
class SessionController(
    private val login: LoginService,
    private val refresh: RefreshService,
    private val logout: LogoutService,
    private val clock: Clock,
) {
    /** Materializa a prova mascarada e o cookie correspondente. */
    @GetMapping("/csrf")
    fun csrf(prova: CsrfToken) = ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(mapOf("token" to prova.token))

    /** Entrega o par somente após confirmar as credenciais. */
    @PostMapping("/login")
    fun entrar(@RequestBody dados: LoginRequestDTO): ResponseEntity<TokenResponseDTO> {
        val par = login.login(dados.email, dados.password) as? LoginResult.Authenticated
            ?: throw Refusal(Problem.INVALID_CREDENTIALS)
        return entregar(par.accessToken, par.refreshToken)
    }

    /** Aceita exclusivamente o cookie e uniformiza as recusas de renovação. */
    @PostMapping("/refresh")
    fun renovar(@CookieValue(COOKIE, required = false) valor: String?): ResponseEntity<TokenResponseDTO> {
        val par = valor?.let(refresh::refresh) as? RefreshResult.Renewed ?: throw Refusal(Problem.UNAUTHORIZED)
        return entregar(par.accessToken, par.refreshToken)
    }

    /** Expira o cookie após revogar as sessões do titular. */
    @PostMapping("/logout")
    fun sair(@AuthenticationPrincipal titular: TokenService.Identidade): ResponseEntity<Void> {
        logout.logout(titular.id)
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", 0)).build()
    }

    /** Lê apenas tokens recém-emitidos pelo serviço para preservar o limite original da sessão. */
    private fun entregar(acesso: String, renovacao: String): ResponseEntity<TokenResponseDTO> {
        val agora = clock.instant().epochSecond
        /** Calcula segundos restantes sem estender o prazo assinado. */
        fun restante(jwt: String) = (SignedJWT.parse(jwt).jwtClaimsSet.expirationTime.toInstant().epochSecond - agora)
            .coerceAtLeast(0)
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .header(HttpHeaders.SET_COOKIE, cookie(renovacao, restante(renovacao)))
            .body(TokenResponseDTO(acesso, restante(acesso)))
    }

    /** Mantém escopo e atributos idênticos na emissão e remoção. */
    private fun cookie(valor: String, segundos: Long) = ResponseCookie.from(COOKIE, valor)
        .secure(true).httpOnly(true).sameSite("Strict").path("/api/v1/auth").maxAge(segundos).build().toString()
}
