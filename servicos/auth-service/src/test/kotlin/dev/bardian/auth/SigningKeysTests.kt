/** Especificação de inicialização, rotação manual e publicação das chaves de assinatura. */
package dev.bardian.auth

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jwt.SignedJWT
import dev.bardian.auth.config.SigningKeysConfiguration
import dev.bardian.auth.services.TokenService
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.json.JsonMapper

/** Carrega arquivos reais em contextos independentes, como numa troca de configuração. */
class SigningKeysTests {
    @TempDir
    private lateinit var diretorio: Path

    private val contexto = ApplicationContextRunner()
        .withUserConfiguration(SigningKeysConfiguration::class.java)
        .withPropertyValues("bardian.auth.signing.enabled=true", "bardian.auth.signing.issuer=https://auth.exemplo.test")

    /** Reiniciar com os mesmos arquivos conserva o identificador e valida tokens já emitidos. */
    @Test
    fun preservaChaveEValidacaoAoReiniciar() {
        val arquivos = ArquivosDeChaves.criar(diretorio)
        val primeiro = carregar(arquivos, ativa = "anterior")
        val par = emitir(primeiro)
        val reiniciado = carregar(arquivos, ativa = "anterior")

        assertEquals("anterior", SignedJWT.parse(par.accessToken).header.keyID)
        assertEquals("anterior", SignedJWT.parse(emitir(reiniciado).accessToken).header.keyID)
        assertTrue(reiniciado.isValidAccessToken(par.accessToken))
        assertTrue(reiniciado.isValidRefreshToken(par.refreshToken))
    }

    /** Configuração obrigatória ausente ou um caminho ilegível impedem a inicialização. */
    @Test
    fun falhaSemMaterialObrigatorio() {
        contexto.run { assertTrue(it.startupFailure != null) }
        val arquivos = ArquivosDeChaves.criar(diretorio)
        configurar(arquivos, ativa = "anterior", privada = diretorio.resolve("inexistente.pem"))
            .run { assertTrue(it.startupFailure != null) }
    }

    /** Uma privada de outro par ou um identificador público ausente invalidam a configuração. */
    @Test
    fun falhaComPrivadaIncompativelOuIdentificadorAusente() {
        val arquivos = ArquivosDeChaves.criar(diretorio)
        configurar(arquivos, ativa = "anterior", privada = arquivos.privadaNova)
            .run { assertTrue(it.startupFailure != null) }
        configurar(arquivos, ativa = "ausente", privada = arquivos.privadaAnterior)
            .run { assertTrue(it.startupFailure != null) }
    }

    /** Identificadores repetidos tornam ambígua a chave de validação e impedem a inicialização. */
    @Test
    fun falhaComIdentificadoresDuplicados() {
        val arquivos = ArquivosDeChaves.criar(diretorio)
        val chaves = JWKSet.parse(Files.readString(arquivos.publicas)).keys
        val duplicado = RSAKey.Builder((chaves.last() as RSAKey).toRSAPublicKey())
            .keyID("anterior").keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).build()
        Files.writeString(arquivos.publicas, JWKSet(listOf(chaves.first(), duplicado)).toString())

        configurar(arquivos, ativa = "anterior").run { assertTrue(it.startupFailure != null) }
    }

    /** A troca assina com a nova chave e mantém a validação anterior até a remoção manual. */
    @Test
    fun sobreposicaoValidaOsDoisParesAteRemoverAChaveAnterior() {
        val arquivos = ArquivosDeChaves.criar(diretorio)
        val anterior = emitir(carregar(arquivos, ativa = "anterior"))
        val emRotacao = carregar(arquivos, ativa = "nova", privada = arquivos.privadaNova)
        val novo = emitir(emRotacao)

        assertEquals("nova", SignedJWT.parse(novo.accessToken).header.keyID)
        assertEquals("nova", SignedJWT.parse(novo.refreshToken).header.keyID)
        assertTrue(emRotacao.isValidAccessToken(anterior.accessToken))
        assertTrue(emRotacao.isValidRefreshToken(anterior.refreshToken))
        assertTrue(emRotacao.isValidAccessToken(novo.accessToken))
        assertTrue(emRotacao.isValidRefreshToken(novo.refreshToken))

        // Simula a retirada operacional, com JWTs ainda vigentes para isolar a seleção da chave.
        val publicas = JWKSet.parse(Files.readString(arquivos.publicas))
        Files.writeString(arquivos.publicas, JWKSet(publicas.getKeyByKeyId("nova")).toString())
        val aposRemocao = carregar(arquivos, ativa = "nova", privada = arquivos.privadaNova)
        assertFalse(aposRemocao.isValidAccessToken(anterior.accessToken))
        assertFalse(aposRemocao.isValidRefreshToken(anterior.refreshToken))
        assertTrue(aposRemocao.isValidAccessToken(novo.accessToken))
        assertTrue(aposRemocao.isValidRefreshToken(novo.refreshToken))
    }

    /** Define os caminhos e a chave ativa para a próxima inicialização. */
    private fun configurar(arquivos: ArquivosDeChaves, ativa: String, privada: Path = arquivos.privadaAnterior) =
        contexto.withPropertyValues(
            "bardian.auth.signing.active-kid=$ativa",
            "bardian.auth.signing.private-key=${privada.toUri()}",
            "bardian.auth.signing.public-jwks=${arquivos.publicas.toUri()}",
        )

    /** Obtém o emissor configurado com os arquivos informados. */
    private fun carregar(arquivos: ArquivosDeChaves, ativa: String, privada: Path = arquivos.privadaAnterior): TokenService {
        lateinit var emissor: TokenService
        configurar(arquivos, ativa, privada).run { emissor = it.getBean(TokenService::class.java) }
        return emissor
    }

    /** Emite um par vigente para verificar a seleção da chave após cada inicialização. */
    private fun emitir(emissor: TokenService) = Instant.now().let { agora ->
        emissor.emitir(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), setOf("common_user"),
            agora, agora.plusSeconds(12 * 60 * 60),
        )
    }
}

/** Exercita o contrato HTTP pela configuração de segurança real, sem banco de dados. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("bootstrap")
class JwksPublicationTests(@Autowired private val mvc: MockMvc) {
    /** Publica somente campos públicos, inclusive da chave que ainda não assina. */
    @Test
    fun jwksPublicoIncluiChavesValidasECacheDeCincoMinutos() {
        val resposta = mvc.perform(get("/.well-known/jwks.json"))
            .andExpect(status().isOk)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andReturn().response
        val diretivas = resposta.getHeader("Cache-Control")?.split(",")?.map(String::trim)?.toSet()
        assertEquals(setOf("public", "max-age=300"), diretivas)
        val corpo = JsonMapper.builder().build().readTree(resposta.contentAsByteArray)
        val chaves = JWKSet.parse(resposta.contentAsString).keys
        assertEquals(setOf("anterior", "nova"), chaves.map { it.keyID }.toSet())
        assertEquals(2, chaves.size)
        assertTrue(chaves.none { it.isPrivate })
        for (indice in 0 until corpo.path("keys").size()) {
            val chave = corpo.path("keys").path(indice)
            assertEquals(setOf("kty", "kid", "use", "alg", "n", "e"), chave.properties().map { it.key }.toSet())
            assertEquals("RSA", chave.path("kty").stringValue())
            assertEquals("sig", chave.path("use").stringValue())
            assertEquals("RS256", chave.path("alg").stringValue())
        }
    }

    /** Mantém o acesso autenticado nas rotas que não são públicas. */
    @Test
    fun liberarJwksNaoLiberaOutrasRotas() {
        mvc.perform(get("/api/v1/recurso-inexistente")).andExpect(status().isUnauthorized)
    }

    /** Fornece material descartável ao contexto HTTP antes da inicialização. */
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

/** Arquivos de teste com dois pares RSA de 3072 bits e um conjunto exclusivamente público. */
internal data class ArquivosDeChaves(val privadaAnterior: Path, val privadaNova: Path, val publicas: Path) {
    companion object {
        private val pares by lazy {
            val gerador = KeyPairGenerator.getInstance("RSA").apply { initialize(3072) }
            gerador.generateKeyPair() to gerador.generateKeyPair()
        }

        /** Materializa o PEM PKCS#8 e o JWKS no diretório temporário informado. */
        fun criar(diretorio: Path): ArquivosDeChaves {
            val anterior = gravarPem(diretorio.resolve("anterior.pem"), pares.first)
            val nova = gravarPem(diretorio.resolve("nova.pem"), pares.second)
            val publicas = JWKSet(listOf(jwk("anterior", pares.first), jwk("nova", pares.second)))
            return ArquivosDeChaves(anterior, nova, Files.writeString(diretorio.resolve("jwks.json"), publicas.toString()))
        }

        /** Grava o formato PEM com a codificação PKCS#8 da chave privada. */
        private fun gravarPem(caminho: Path, par: KeyPair): Path {
            val base64 = Base64.getMimeEncoder(64, byteArrayOf(10)).encodeToString(par.private.encoded)
            return Files.writeString(caminho, "-----BEGIN PRIVATE KEY-----\n$base64\n-----END PRIVATE KEY-----\n")
        }

        /** Constrói somente a parte pública da chave de assinatura. */
        private fun jwk(id: String, par: KeyPair): RSAKey =
            RSAKey.Builder(par.public as RSAPublicKey).keyID(id).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).build()
    }
}
