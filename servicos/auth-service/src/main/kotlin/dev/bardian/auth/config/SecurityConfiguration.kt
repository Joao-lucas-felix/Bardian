package dev.bardian.auth.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.Customizer
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain

/** Mantém as rotas protegidas, com exceção da saudação e da leitura do JWKS. */
@Configuration
class SecurityConfiguration {
    /** Fornece o codificador Argon2id com os parâmetros padrão aprovados para credenciais locais. */
    @Bean
    fun passwordEncoder(): PasswordEncoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()

    /** Define o acesso HTTP enquanto os contratos de identidade estão pendentes. */
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http.authorizeHttpRequests { requests ->
            requests.requestMatchers(HttpMethod.GET, "/api/v1/greeting", "/.well-known/jwks.json").permitAll()
                .anyRequest().authenticated()
        }
        http.httpBasic(Customizer.withDefaults())
        return http.build()
    }
}
