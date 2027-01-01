/** Exercita a fronteira HTTP com assinaturas e persistência reais. */
package dev.bardian.auth

import com.nimbusds.jose.crypto.RSASSAVerifier
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jwt.SignedJWT
import java.nio.file.Files
import java.util.UUID
import kotlin.test.*
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import tools.jackson.databind.json.JsonMapper

/** Cada cenário usa uma conta descartável e cookies emitidos pela aplicação. */
@SpringBootTest(properties = [
    "bardian.auth.recovery.enabled=true", "bardian.auth.recovery.url=https://example.org/reset",
    "bardian.auth.recovery.from=teste@example.org",
])
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class ApiTests(@Autowired val mvc: MockMvc, @Autowired val banco: JdbcClient) {
    @Autowired
    lateinit var contas: dev.bardian.auth.repositories.AccountPersistence

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    lateinit var envio: org.springframework.mail.javamail.JavaMailSender

    /** A resposta não distingue endereços e somente o primeiro uso do link altera a senha. */
    @Test
    fun recuperar() {
        val dados = """{"email":"$email","password":"$senha","username":"musicista"}"""
        assertEquals(204, mvc.perform(post("$auth/register").contentType("application/json")
            .content(dados)).andReturn().response.status)
        for (endereco in listOf("x$email", email)) {
            val resultado = mvc.perform(post("$auth/password/forgot").contentType("application/json")
                .content("""{"email":"$endereco"}""")).andReturn().response
            assertEquals(202, resultado.status)
            assertEquals("", resultado.contentAsString)
        }
        val carta = org.mockito.ArgumentCaptor.forClass(org.springframework.mail.SimpleMailMessage::class.java)
        org.mockito.Mockito.verify(envio, org.mockito.Mockito.timeout(5000)).send(carta.capture())
        val prova = carta.value.text!!.substringAfter("?proof=").trim()
        for (esperado in listOf(204, 400)) {
            val corpo = """{"token":"$prova","newPassword":"nova frase musical longa"}"""
            assertEquals(esperado, mvc.perform(post("$auth/password/reset").contentType("application/json")
                .content(corpo)).andReturn().response.status)
        }
    }

    private val email = "${UUID.randomUUID()}@example.org"
    private val auth = "/api/v1/auth"
    private val me = "/api/v1/accounts/me"
    private val senha = "uma frase musical longa"
    private val json = JsonMapper.builder().build()

    /** Limpa somente as contas deste teste. */
    @AfterTest
    fun limparConta() {
        banco.sql("delete from accounts where email in (:a,:b)").param("a", email).param("b", "x$email").update()
    }

    /** Verifica recusa antes de autenticar e corpo padronizado sem credencial. */
    @Test
    fun recusas() {
        for (rota in listOf("login", "refresh")) {
            assertEquals(403, mvc.perform(post("$auth/$rota")).andReturn().response.status)
        }
        val erro = mvc.perform(get(me)).andReturn().response
        assertEquals(401, erro.status)
        assertTrue(erro.contentType.orEmpty().startsWith("application/problem+json"))
        assertEquals("unauthorized", json.readTree(erro.contentAsString).path("code").stringValue())
    }

    /** Exercita concessão, remoção e colisão de endereço entre contas distintas. */
    @Test
    fun administrar() {
        val ids = listOf(email, "x$email").map { endereco ->
            val dados = """{"email":"$endereco","password":"$senha","username":"musico"}"""
            assertEquals(204, mvc.perform(post("$auth/register").contentType("application/json")
                .content(dados)).andReturn().response.status)
            banco.sql("select id from accounts where email = :email")
                .param("email", endereco).query(UUID::class.java).single()
        }
        contas.addRole(ids.first(), "admin")
        val prova = mvc.perform(get("$auth/csrf")).andReturn().response
        val login = mvc.perform(post("$auth/login").cookie(*prova.cookies)
            .header("X-XSRF-TOKEN", json.readTree(prova.contentAsString).path("token").stringValue())
            .contentType("application/json").content("""{"email":"$email","password":"$senha"}""")).andReturn().response
        val bearer = "Bearer " + json.readTree(login.contentAsString).path("accessToken").stringValue()
        val rota = "/api/v1/accounts/${ids.last()}/roles/admin"
        for ((pedido, esperado) in listOf(put(rota) to true, delete(rota) to false)) {
            assertEquals(204, mvc.perform(pedido.header("Authorization", bearer)).andReturn().response.status)
            assertEquals(esperado, "admin" in contas.findRoles(ids.last()))
        }
        val troca = """{"currentPassword":"$senha","newEmail":"x$email"}"""
        assertEquals(409, mvc.perform(patch("$me/email").header("Authorization", bearer)
            .contentType("application/json").content(troca)).andReturn().response.status)
    }

    /** Cadastro uniforme, autenticação, perfil, rotação e revogação de duas sessões. */
    @Test
    fun ciclo() {
        val dados = """{"email":"$email","password":"$senha"}"""
        repeat(2) {
            val corpo = dados.dropLast(1) + ""","username":"musico","firstName":"Ana"}"""
            assertEquals(204, mvc.perform(post("$auth/register").contentType("application/json")
                .content(corpo)).andReturn().response.status)
        }
        val prova = mvc.perform(get("$auth/csrf")).andReturn().response
        assertEquals(200, prova.status)
        val token = json.readTree(prova.contentAsString).path("token").stringValue()
        /** Simula o navegador que devolve a prova e o cookie associado. */
        fun enviar(rota: String) = post("$auth/$rota").cookie(*prova.cookies)
            .header("X-XSRF-TOKEN", token).contentType("application/json")
        val invalida = mvc.perform(enviar("login").content(dados.replace(senha, "errada"))).andReturn().response
        assertEquals(401, invalida.status)
        assertEquals("invalid_credentials", json.readTree(invalida.contentAsString).path("code").stringValue())
        val login = mvc.perform(enviar("login").content(dados)).andReturn().response
        assertEquals(200, login.status)
        val corpo = json.readTree(login.contentAsString)
        assertEquals(2, corpo.size())
        val acesso = corpo.path("accessToken").stringValue()
        val chaves = JWKSet.parse(mvc.perform(get("/.well-known/jwks.json")).andReturn().response.contentAsString)
        val jwt = SignedJWT.parse(acesso)
        assertTrue(jwt.verify(RSASSAVerifier(chaves.getKeyByKeyId(jwt.header.keyID).toRSAKey())))
        val cookie = assertNotNull(login.getCookie("bardian_refresh"))
        assertTrue(cookie.secure && cookie.isHttpOnly && cookie.maxAge in 1..43200)
        assertEquals("/api/v1/auth", cookie.path)
        assertEquals("Strict", cookie.getAttribute("SameSite"))
        assertEquals(401, mvc.perform(get(me).header("Authorization", "Bearer ${cookie.value}")).andReturn().response.status)
        val bearer = "Bearer $acesso"
        assertEquals(200, mvc.perform(get(me).header("Authorization", bearer)).andReturn().response.status)
        for (edicao in listOf("{}", """{"firstName":null}""")) {
            val perfil = mvc.perform(patch(me).header("Authorization", bearer).contentType("application/json")
                .content(edicao)).andReturn().response
            assertEquals(200, perfil.status)
            val conta = json.readTree(perfil.contentAsString)
            assertEquals(8, conta.size())
            assertEquals(edicao != "{}", conta.path("firstName").isNull)
        }
        assertEquals(403, mvc.perform(put("/api/v1/accounts/${UUID.randomUUID()}/roles/admin")
            .header("Authorization", bearer)).andReturn().response.status)
        assertEquals(401, mvc.perform(enviar("refresh").content("""{"refreshToken":"${cookie.value}"}""")).andReturn().response.status)
        val semProva = post("$auth/refresh").cookie(cookie, *prova.cookies).header("X-XSRF-TOKEN", "invalida")
        assertEquals(403, mvc.perform(semProva).andReturn().response.status)
        val nova = mvc.perform(enviar("refresh").cookie(cookie)).andReturn().response
        val rotacionado = assertNotNull(nova.getCookie(cookie.name))
        assertNotEquals(cookie.value, rotacionado.value)
        val segunda = mvc.perform(enviar("login").content(dados)).andReturn().response
        val fim = mvc.perform(post("$auth/logout").header("Authorization", bearer)).andReturn().response
        assertEquals(204, fim.status)
        assertEquals(0, fim.getCookie(cookie.name)?.maxAge)
        for (sessao in listOf(rotacionado, segunda.getCookie(cookie.name)!!)) {
            assertEquals(401, mvc.perform(enviar("refresh").cookie(sessao)).andReturn().response.status)
        }
        for ((rota, entrada) in listOf("email" to """"newEmail":"x$email"""",
            "password" to """"newPassword":"outra frase musical longa"""")) {
            val pedido = """{"currentPassword":"$senha",$entrada}"""
            assertEquals(204, mvc.perform(patch("$me/$rota").header("Authorization", bearer)
                .contentType("application/json").content(pedido)).andReturn().response.status)
        }
    }

    companion object {
        private val diretorio = Files.createTempDirectory("bardian-jwks-test-")
        private val arquivos = ArquivosDeChaves.criar(diretorio)

        /** Injeta a configuração explícita de assinatura no contexto isolado. */
        @JvmStatic
        @DynamicPropertySource
        fun configurar(registro: DynamicPropertyRegistry) {
            registro.add("bardian.auth.signing.enabled") { "true" }
            registro.add("bardian.auth.signing.issuer") { "https://auth.exemplo.test" }
            registro.add("bardian.auth.signing.active-kid") { "anterior" }
            registro.add("bardian.auth.signing.private-key") { arquivos.privadaAnterior.toUri().toString() }
            registro.add("bardian.auth.signing.public-jwks") { arquivos.publicas.toUri().toString() }
        }

        /** Remove os arquivos temporários criados exclusivamente para o contexto HTTP. */
        @JvmStatic
        @AfterAll
        fun limpar() {
            Files.deleteIfExists(arquivos.privadaAnterior)
            Files.deleteIfExists(arquivos.privadaNova)
            Files.deleteIfExists(arquivos.publicas)
            Files.deleteIfExists(diretorio)
        }
    }
}
