package dev.bardian.auth

import dev.bardian.auth.models.AccountRecord
import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import java.time.Instant
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.annotation.Transactional

/**
 * Verifica o esquema criado pelo Flyway em um PostgreSQL descartável.
 * A execução exige um banco vazio configurado pelas variáveis do DataSource.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class PersistenceMigrationTests(
    @Autowired private val banco: JdbcClient,
    @Autowired private val contas: AccountRepository,
    @Autowired private val cadastro: AccountPersistence,
) {
    /** O contexto deve aplicar as migrações e criar todas as tabelas de identidade. */
    @Test
    fun flywayCriaEsquemaDeIdentidade() {
        val tabelas = banco.sql(
            """
            select table_name
              from information_schema.tables
             where table_schema = current_schema()
               and table_type = 'BASE TABLE'
            """.trimIndent(),
        ).query(String::class.java).list().toSet()

        assertEquals(
            setOf(
                "flyway_schema_history",
                "accounts",
                "password_credentials",
                "roles",
                "account_roles",
                "sessions",
                "consumed_refresh_tokens",
                "password_recovery_proofs",
            ),
            tabelas,
        )
    }

    /** Permite repetir nome e tag, mas rejeita outro email que difere só pela caixa. */
    @Test
    fun emailUnicoSemRestringirNomeETag() {
        assertEquals("0042", criarConta("Pessoa@exemplo.test", "0042"))
        assertEquals("0042", criarConta("Outra@exemplo.test", "0042"))

        assertThrows<DuplicateKeyException> {
            criarConta("pessoa@exemplo.test", "0042")
        }
    }

    /** Recusa uma tag curta, pois o formato persistido exige quatro dígitos. */
    @Test
    fun tagDeveConterQuatroDigitos() {
        assertThrows<DataIntegrityViolationException> {
            criarConta("Pessoa@exemplo.test", "42")
        }
    }

    /** Guarda a conta, sua role inicial e o hash em registros consultáveis separadamente. */
    @Test
    fun cadastroPersisteCredencialSeparadaEMultiplasRoles() {
        val instante = Instant.parse("2026-12-22T08:00:00Z")
        val conta = AccountRecord(UUID.randomUUID(), "Pessoa@exemplo.test", "pessoa", "0042", null, null, instante, instante)
        val hashDeTeste = "\$argon2id\$v=19\$m=19456,t=2,p=1\$c2FsdA\$Zml4dHVyZQ"
        cadastro.create(conta, hashDeTeste)
        assertEquals(setOf("common_user"), cadastro.findRoles(conta.id))
        cadastro.addRole(conta.id, "admin")
        assertEquals(setOf("common_user", "admin"), cadastro.findRoles(conta.id))
        assertEquals(conta, contas.findByEmail("pessoa@exemplo.test"))
        assertEquals(hashDeTeste, cadastro.findPasswordHash(conta.id))
    }

    /** Insere uma conta de teste com o email e a tag informados e lê a tag persistida. */
    private fun criarConta(email: String, tag: String): String = banco.sql(
        """
        insert into accounts (id, username, tag, email, created_at, updated_at)
        values (:id, 'pessoa', :tag, :email, current_timestamp, current_timestamp)
        returning tag
        """.trimIndent(),
    ).param("id", UUID.randomUUID())
        .param("tag", tag)
        .param("email", email)
        .query(String::class.java).single()
}
