/** Geração da tag de exibição atribuída no cadastro. */
package dev.bardian.auth.services

import java.util.concurrent.ThreadLocalRandom
import org.springframework.stereotype.Component

/** Sorteia tags de exibição, que podem se repetir entre contas. */
@Component
class RegistrationTagGenerator {
    /** Retorna quatro dígitos decimais, incluindo os zeros à esquerda. */
    fun generate(): String =
        ThreadLocalRandom.current().nextInt(10_000).toString().padStart(4, '0')
}
