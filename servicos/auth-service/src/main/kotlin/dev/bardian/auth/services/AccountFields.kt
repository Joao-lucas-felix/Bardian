/** Regras de validação dos campos de conta usadas por cadastro e edição. */
package dev.bardian.auth.services

// Aceita endereços ASCII com pontos entre segmentos e domínio com rótulos DNS.
private const val SEGMENTO_EMAIL = "[A-Za-z0-9!#\$%&'*+/=?^_`{|}~-]+"
private const val ROTULO_DOMINIO = "[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
private val EMAIL = Regex("(?=[^@]{1,64}@)$SEGMENTO_EMAIL(?:\\.$SEGMENTO_EMAIL)*@(?:$ROTULO_DOMINIO\\.)+$ROTULO_DOMINIO")
private val USERNAME = Regex("[\\p{L}\\p{N}_-]+")

/** Devolve o motivo de rejeição do [email] sem reproduzir o endereço, já aparado. */
internal fun emailError(email: String): String? =
    if (email.length > 254 || !EMAIL.matches(email)) "Informe um endereço de email válido com até 254 caracteres." else null

/** Exige um [username] já aparado, com 3 a 32 pontos de código do conjunto permitido. */
internal fun usernameError(username: String?): String? =
    if (username == null || username.codePointCount(0, username.length) !in 3..32 || !USERNAME.matches(username)) {
        "Use de 3 a 32 letras, números, sublinhados ou hífens."
    } else {
        null
    }

/** Apara um [nome] opcional e converte texto vazio em ausência. */
internal fun normalizeDisplayName(nome: String?): String? = nome?.trim()?.ifEmpty { null }

/** Devolve o motivo de rejeição de um [nome] opcional já normalizado. */
internal fun displayNameError(nome: String?): String? =
    if (nome != null && nome.codePointCount(0, nome.length) > 80) "Use até 80 caracteres." else null
