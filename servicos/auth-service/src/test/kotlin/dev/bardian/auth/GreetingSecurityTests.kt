package dev.bardian.auth

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** Verifica o acesso público à saudação sem liberar as demais rotas. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("bootstrap")
class GreetingSecurityTests(@Autowired private val mvc: MockMvc) {
    /** Confirma a resposta da saudação mesmo sem credenciais. */
    @Test
    fun saudacaoPublicaAceitaNome() {
        mvc.perform(get("/api/v1/greeting").param("name", "Joao"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.message").value("Hello, Joao!"))
    }

    /** Confirma o nome padrão quando o parâmetro está ausente. */
    @Test
    fun saudacaoPublicaUsaNomePadrao() {
        mvc.perform(get("/api/v1/greeting"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.message").value("Hello, World!"))
    }

    /** Evita que a exceção da saudação torne outras rotas públicas. */
    @Test
    fun outraRotaExigeAutenticacao() {
        mvc.perform(get("/api/v1/recurso-inexistente").accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isUnauthorized)
    }
}
