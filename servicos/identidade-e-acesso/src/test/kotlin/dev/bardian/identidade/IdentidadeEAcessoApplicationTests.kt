package dev.bardian.identidade

import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.test.context.ActiveProfiles

/**
 * Verifica a inicialização básica do serviço antes da disponibilidade do banco.
 * O perfil de bootstrap deve permitir carregar o contexto sem infraestrutura externa.
 */
@SpringBootTest
@ActiveProfiles("bootstrap")
class IdentidadeEAcessoApplicationTests(
    @Autowired private val contexto: ApplicationContext,
) {
    /** Confirma que a aplicação está disponível no contexto iniciado para o teste. */
    @Test
    fun contextoInicializaSemBanco() {
        assertNotNull(contexto.getBean(IdentidadeEAcessoApplication::class.java))
    }
}
