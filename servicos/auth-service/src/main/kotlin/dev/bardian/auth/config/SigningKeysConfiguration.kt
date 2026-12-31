/** Carrega o material RSA provisionado e configura o emissor de tokens. */
package dev.bardian.auth.config

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import dev.bardian.auth.services.TokenService
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyFactory
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Clock
import java.util.Base64
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** Inicializa a assinatura somente quando habilitada para o ambiente. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "bardian.auth.signing", name = ["enabled"], havingValue = "true")
class SigningKeysConfiguration {
    /** Carrega o conjunto local e devolve exclusivamente JWKs públicas RSA para assinatura. */
    @Bean
    fun publicSigningKeys(@Value("\${bardian.auth.signing.public-jwks}") arquivo: String): JWKSet {
        val conjunto = JWKSet.parse(Files.readString(caminhoLocal(arquivo)))
        val ids = conjunto.keys.map { it.keyID }
        require(ids.isNotEmpty() && ids.all { !it.isNullOrBlank() } && ids.distinct().size == ids.size) {
            "O JWKS deve conter chaves com identificadores preenchidos e distintos."
        }
        val publicas = conjunto.keys.map { chave ->
            require(chave is RSAKey && !chave.isPrivate && chave.size() == 3072 &&
                chave.keyUse == KeyUse.SIGNATURE && chave.algorithm == JWSAlgorithm.RS256
            ) { "O JWKS deve conter somente chaves públicas RSA de 3072 bits para assinatura RS256." }
            // Reconstrói cada JWK com a lista de campos do contrato público.
            RSAKey.Builder(chave.modulus, chave.publicExponent)
                .keyID(chave.keyID).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256).build()
        }
        return JWKSet(publicas)
    }

    /** Fornece o relógio UTC usado para criar sessões e validar prazos. */
    @Bean
    fun signingClock(): Clock = Clock.systemUTC()

    /** Carrega a chave ativa, confere o par e configura a validação com todas as públicas publicadas. */
    @Bean
    fun tokenService(
        publicSigningKeys: JWKSet,
        signingClock: Clock,
        @Value("\${bardian.auth.signing.issuer}") emissor: String,
        @Value("\${bardian.auth.signing.active-kid}") chaveId: String,
        @Value("\${bardian.auth.signing.private-key}") arquivo: String,
    ): TokenService {
        require(emissor.isNotBlank()) { "O emissor dos JWTs deve ser preenchido." }
        val publicas = publicSigningKeys.keys.associate { it.keyID to (it as RSAKey).toRSAPublicKey() }
        val ativa = requireNotNull(publicas[chaveId]) { "O JWKS deve conter a chave pública do identificador ativo." }
        val privada = carregarPrivada(arquivo)
        require(privada.modulus == ativa.modulus && privada.publicExponent == ativa.publicExponent) {
            "A chave privada não corresponde à chave pública do identificador ativo."
        }
        return TokenService(signingClock, emissor, chaveId, privada, publicas)
    }

    /** Lê uma chave privada RSA PKCS#8 em PEM de um arquivo local. */
    private fun carregarPrivada(arquivo: String): RSAPrivateCrtKey {
        val linhas = Files.readAllLines(caminhoLocal(arquivo)).map(String::trim).filter(String::isNotEmpty)
        require(linhas.size >= 3 && linhas.first() == "-----BEGIN PRIVATE KEY-----" &&
            linhas.last() == "-----END PRIVATE KEY-----"
        ) { "O arquivo da chave privada deve estar no formato PEM PKCS#8." }
        val bytes = Base64.getDecoder().decode(linhas.subList(1, linhas.lastIndex).joinToString(""))
        val chave = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(bytes))
        require(chave is RSAPrivateCrtKey) { "O PEM deve conter uma chave privada RSA com parâmetros CRT." }
        return chave
    }

    /** Aceita caminho de arquivo ou URI local, como arquivos montados no contêiner. */
    private fun caminhoLocal(arquivo: String): Path =
        if (arquivo.startsWith("file:")) Path.of(URI.create(arquivo)) else Path.of(arquivo)
}
