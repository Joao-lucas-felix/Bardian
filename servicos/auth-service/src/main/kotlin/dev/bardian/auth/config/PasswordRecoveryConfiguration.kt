/** Monta o processamento assíncrono e a entrega de recuperação quando habilitados. */
package dev.bardian.auth.config

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.CredentialMutationPersistence
import dev.bardian.auth.repositories.RecoveryProofPersistence
import dev.bardian.auth.repositories.SessionPersistence
import dev.bardian.auth.services.PasswordRecoveryService
import dev.bardian.auth.services.RecoveryEmail
import java.net.URI
import java.time.Clock
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.PlatformTransactionManager

/** Habilita o fluxo somente em ambientes com destino HTTPS e entrega provisionados. */
@Configuration(proxyBeanMethods = false)
@Profile("!bootstrap")
@ConditionalOnProperty(prefix = "bardian.auth.recovery", name = ["enabled"], havingValue = "true")
class PasswordRecoveryConfiguration {
    /** Limita os pedidos pendentes e rejeita sobrecarga sem executar na thread do solicitante. */
    @Bean(destroyMethod = "shutdown")
    fun recoveryExecutor(): ThreadPoolExecutor =
        ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, ArrayBlockingQueue(256))

    /** Usa o remetente configurado em todos os avisos que contêm um link de recuperação. */
    @Bean
    fun recoveryEmail(
        envio: JavaMailSender,
        @Value("\${bardian.auth.recovery.from}") remetente: String,
    ): RecoveryEmail {
        require(remetente.isNotBlank()) { "Configure o remetente da recuperação de senha." }
        return RecoveryEmail { destinatario, link ->
            envio.send(SimpleMailMessage().apply {
                from = remetente
                setTo(destinatario)
                subject = "Recuperação de senha do Bardian"
                text = "Use o link abaixo para redefinir sua senha em até 30 minutos.\n\n$link\n"
            })
        }
    }

    /** Compartilha as transações de identidade e usa o relógio UTC do ambiente. */
    @Bean
    fun passwordRecoveryService(
        contas: AccountRepository,
        credenciais: CredentialMutationPersistence,
        provas: RecoveryProofPersistence,
        sessoes: SessionPersistence,
        codificador: PasswordEncoder,
        transacoes: PlatformTransactionManager,
        recoveryExecutor: ThreadPoolExecutor,
        recoveryEmail: RecoveryEmail,
        @Value("\${bardian.auth.recovery.url}") destino: URI,
    ): PasswordRecoveryService = PasswordRecoveryService(
        contas, credenciais, provas, sessoes, codificador, Clock.systemUTC(), transacoes,
        recoveryExecutor, destino, recoveryEmail,
    )
}
