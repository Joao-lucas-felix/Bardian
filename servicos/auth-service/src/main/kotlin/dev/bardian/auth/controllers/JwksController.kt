/** Publica o conjunto de chaves públicas do serviço de identidade. */
package dev.bardian.auth.controllers

import com.nimbusds.jose.jwk.JWKSet
import java.time.Duration
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** Expõe o JWKS quando o material de assinatura está habilitado. */
@RestController
@ConditionalOnProperty(prefix = "bardian.auth.signing", name = ["enabled"], havingValue = "true")
class JwksController(private val publicSigningKeys: JWKSet) {
    /** Devolve exclusivamente o material público, com cache HTTP de cinco minutos. */
    @GetMapping("/.well-known/jwks.json", produces = [MediaType.APPLICATION_JSON_VALUE])
    fun publicar(): ResponseEntity<Map<String, Any>> = ResponseEntity.ok()
        .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
        .body(publicSigningKeys.toJSONObject(true))
}
