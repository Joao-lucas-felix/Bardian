package dev.bardian.identidade

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

/**
 * Inicializa o serviço de identidade e acesso.
 * As capacidades de domínio serão adicionadas em incrementos posteriores.
 */
@SpringBootApplication
class IdentidadeEAcessoApplication

/** Inicia a aplicação com os argumentos recebidos da linha de comando. */
fun main(args: Array<String>) {
	runApplication<IdentidadeEAcessoApplication>(*args)
}
