package dev.bardian.auth.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.Customizer
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.SecurityFilterChain

/** Mantém as rotas protegidas e libera apenas a saudação de verificação local. */
@Configuration
class SecurityConfiguration {
    /** Define o acesso HTTP enquanto os contratos de identidade estão pendentes. */
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http.authorizeHttpRequests { requests ->
            requests.requestMatchers(HttpMethod.GET, "/api/v1/greeting").permitAll()
                .anyRequest().authenticated()
        }
        http.httpBasic(Customizer.withDefaults())
        return http.build()
    }
}
