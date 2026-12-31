/** Regras da credencial local compartilhadas por cadastro, verificação e redefinição. */
package dev.bardian.auth.services

import java.text.Normalizer

/** Normaliza [password] em NFC antes de verificar ou gerar o hash, preservando espaços. */
internal fun normalizePassword(password: String): String = Normalizer.normalize(password, Normalizer.Form.NFC)

/** Aceita [normalizedPassword] quando contém de 15 a 128 pontos de código após NFC. */
internal fun isValidNewPassword(normalizedPassword: String): Boolean =
    normalizedPassword.codePointCount(0, normalizedPassword.length) in 15..128
