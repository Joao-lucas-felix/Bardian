package dev.bardian.auth

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

/**
 * Inicializa o auth-service.
 * As capacidades de domínio serão adicionadas em incrementos posteriores.
 */
@SpringBootApplication
class AuthServiceApplication

/** Inicia a aplicação com os argumentos recebidos da linha de comando. */
fun main(args: Array<String>) {
	runApplication<AuthServiceApplication>(*args)
}
