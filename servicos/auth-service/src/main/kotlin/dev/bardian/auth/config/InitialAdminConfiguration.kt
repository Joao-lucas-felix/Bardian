/** Configuração opcional de provisionamento do primeiro administrador. */
package dev.bardian.auth.config

import dev.bardian.auth.services.InitialAdminService
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile

/** Habilita a inicialização da conta administrativa por configuração explícita. */
@Configuration(proxyBeanMethods = false)
@Profile("!bootstrap")
@ConditionalOnProperty(prefix = "bardian.auth.initial-admin", name = ["enabled"], havingValue = "true")
class InitialAdminConfiguration {
    /**
     * Executa depois da inicialização do contexto e das migrações.
     * [email], [username] e [password] vêm da configuração do ambiente.
     * Erros de configuração ou provisão impedem a inicialização da aplicação.
     */
    @Bean
    fun provisionInitialAdmin(
        provisionamento: InitialAdminService,
        @Value("\${bardian.auth.initial-admin.email:}") email: String,
        @Value("\${bardian.auth.initial-admin.username:}") username: String,
        @Value("\${bardian.auth.initial-admin.password:}") password: String,
    ): ApplicationRunner = ApplicationRunner {
        provisionamento.provision(email, username, password)
    }
}
