/** Encerramento da capacidade de renovação de uma conta autenticada. */
package dev.bardian.auth.services

import dev.bardian.auth.repositories.SessionPersistence
import java.time.Clock
import java.util.UUID
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service

/** Revoga as sessões existentes da conta sem invalidar access tokens já emitidos. */
@Service
@Profile("!bootstrap")
@ConditionalOnProperty(prefix = "bardian.auth.signing", name = ["enabled"], havingValue = "true")
class LogoutService(
    private val sessoes: SessionPersistence,
    private val relogio: Clock,
) {
    /**
     * Revoga as sessões da [contaAutenticada] e retorna Unit após a confirmação.
     * Chamadas repetidas também têm sucesso. Falhas de persistência são propagadas.
     */
    fun logout(contaAutenticada: UUID) {
        sessoes.revokeAll(contaAutenticada, relogio.instant())
    }
}
