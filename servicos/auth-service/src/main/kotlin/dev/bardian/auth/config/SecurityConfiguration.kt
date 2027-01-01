package dev.bardian.auth.config

import dev.bardian.auth.controllers.Problem
import dev.bardian.auth.services.TokenService
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter
import org.springframework.security.web.csrf.*
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.security.web.util.matcher.OrRequestMatcher
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.json.JsonMapper
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain

/** Delimita operações públicas e autenticação sem sessão HTTP. */
@Configuration
class SecurityConfiguration {
    /** Fornece o codificador Argon2id com os parâmetros padrão aprovados para credenciais locais. */
    @Bean
    fun passwordEncoder(): PasswordEncoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()

    /** Protege login e renovação com prova mascarada e as demais ações privadas com Bearer. */
    @Bean
    fun securityFilterChain(http: HttpSecurity, tokens: TokenService?, json: JsonMapper): SecurityFilterChain {
        val caminhos = PathPatternRequestMatcher.withDefaults()
        val protegidas = OrRequestMatcher(listOf("login", "refresh").map {
            caminhos.matcher(HttpMethod.POST, "/api/v1/auth/$it")
        })
        val cookies = CookieCsrfTokenRepository().apply {
            setCookieCustomizer { it.secure(true).httpOnly(true).sameSite("Strict").path("/api/v1/auth") }
        }
        http.sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
        http.logout { it.disable() }
        http.csrf {
            it.csrfTokenRepository(cookies).requireCsrfProtectionMatcher(protegidas)
        }
        http.authorizeHttpRequests {
            it.requestMatchers(HttpMethod.GET, "/api/v1/greeting", "/.well-known/jwks.json", "/api/v1/auth/csrf").permitAll()
                .requestMatchers(protegidas).permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/password/forgot",
                    "/api/v1/auth/password/reset").permitAll()
                .anyRequest().authenticated()
        }
        http.exceptionHandling {
            it.authenticationEntryPoint { _, response, _ ->
                response.setHeader("WWW-Authenticate", "Bearer")
                responder(response, json, Problem.UNAUTHORIZED)
            }
            it.accessDeniedHandler { _, response, error ->
                responder(response, json, if (error is CsrfException) Problem.INVALID_CSRF else Problem.FORBIDDEN)
            }
        }
        if (tokens != null) http.addFilterBefore(BearerFilter(tokens), AnonymousAuthenticationFilter::class.java)
        return http.build()
    }

    /** Escreve erros anteriores ao despacho MVC no mesmo formato dos controladores. */
    private fun responder(response: HttpServletResponse, json: JsonMapper, problem: Problem) {
        response.status = problem.status.value()
        response.contentType = "application/problem+json"
        json.writeValue(response.outputStream, problem.body())
    }
}

/** Ignora credenciais inválidas, deixando a autorização exigir identidade nas rotas privadas. */
private class BearerFilter(private val tokens: TokenService) : OncePerRequestFilter() {
    /** O contexto da requisição guarda somente a identidade verificada. */
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val header = request.getHeader("Authorization")
        if (header != null && header.startsWith("Bearer ", ignoreCase = true)) {
            tokens.identidade(header.substring(7))?.let {
                SecurityContextHolder.getContext().authentication =
                    UsernamePasswordAuthenticationToken.authenticated(it, null, emptyList())
            }
        }
        chain.doFilter(request, response)
    }
}
