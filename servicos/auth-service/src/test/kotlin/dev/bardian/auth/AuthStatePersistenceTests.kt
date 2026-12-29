package dev.bardian.auth

import dev.bardian.auth.repositories.RecoveryProofPersistence
import dev.bardian.auth.repositories.RefreshOutcome
import dev.bardian.auth.repositories.SessionPersistence
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.simple.JdbcClient

/** Exercita as transações de sessão e recuperação em conexões reais do PostgreSQL. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class AuthStatePersistenceTests(
    @Autowired private val banco: JdbcClient,
    @Autowired private val sessoes: SessionPersistence,
    @Autowired private val provas: RecoveryProofPersistence,
) {
    private val conta = UUID.randomUUID()
    private val criacao = Instant.parse("2026-12-22T08:00:00Z")

    /** Persiste a conta antes das transações concorrentes para que ambas a encontrem. */
    @BeforeEach
    fun criarConta() {
        banco.sql(
            """
            insert into accounts (id, email, username, tag, created_at, updated_at)
            values (:id, :email, 'pessoa', '0042', current_timestamp, current_timestamp)
            """.trimIndent(),
        ).param("id", conta).param("email", "$conta@exemplo.test").update()
    }

    /** Remove a conta de teste e os registros dependentes após cada cenário. */
    @AfterEach
    fun removerConta() {
        banco.sql("delete from accounts where id = :id").param("id", conta).update()
    }

    /** Aceita uma única rotação e revoga a sessão ao detectar o token já consumido. */
    @Test
    fun renovacoesConcorrentesRevogamApenasASessaoAfetada() {
        val sessao = UUID.randomUUID()
        val token = UUID.randomUUID()
        val outraSessao = UUID.randomUUID()
        val outroToken = UUID.randomUUID()
        sessoes.create(conta, sessao, token, criacao)
        sessoes.create(conta, outraSessao, outroToken, criacao)

        val renovarEm = criacao.plusSeconds(60)
        val novosTokens = List(2) { UUID.randomUUID() }
        val resultados = executarEmParalelo { indice ->
            sessoes.rotate(conta, sessao, token, novosTokens[indice], renovarEm)
        }

        assertEquals(setOf(RefreshOutcome.ROTATED, RefreshOutcome.REUSED), resultados.toSet())
        val tokenRotacionado = novosTokens[resultados.indexOf(RefreshOutcome.ROTATED)]
        assertEquals(RefreshOutcome.REJECTED, sessoes.rotate(conta, sessao, tokenRotacionado, UUID.randomUUID(), renovarEm))
        assertEquals(RefreshOutcome.ROTATED, sessoes.rotate(conta, outraSessao, outroToken, UUID.randomUUID(), renovarEm))
    }

    /** Logout invalida todas as sessões existentes e a renovação conserva o limite de 12 horas. */
    @Test
    fun logoutEExpiracaoImpedemRenovacao() {
        val sessao = UUID.randomUUID()
        val token = UUID.randomUUID()
        val novoToken = UUID.randomUUID()
        val outraSessao = UUID.randomUUID()
        val outroToken = UUID.randomUUID()
        val fim = criacao.plusSeconds(12 * 60 * 60)
        sessoes.create(conta, sessao, token, criacao)
        sessoes.create(conta, outraSessao, outroToken, criacao.plusSeconds(60))

        assertEquals(RefreshOutcome.ROTATED, sessoes.rotate(conta, sessao, token, novoToken, fim.minusSeconds(1)))
        assertEquals(RefreshOutcome.REJECTED, sessoes.rotate(conta, sessao, novoToken, UUID.randomUUID(), fim))

        sessoes.revokeAll(conta, fim)
        assertEquals(RefreshOutcome.REJECTED, sessoes.rotate(conta, outraSessao, outroToken, UUID.randomUUID(), fim))
    }

    /** Substitui a prova anterior e aceita um único consumo antes da expiração. */
    @Test
    fun novaProvaInvalidaAAnteriorEExpiraEmTrintaMinutos() {
        val anterior = ByteArray(32) { 1 }
        val atual = ByteArray(32) { 2 }
        val expirada = ByteArray(32) { 3 }
        provas.issue(conta, UUID.randomUUID(), anterior, criacao)
        provas.issue(conta, UUID.randomUUID(), atual, criacao.plusSeconds(1))

        assertEquals(false, provas.consume(conta, anterior, criacao.plusSeconds(2)))
        assertEquals(true, provas.consume(conta, atual, criacao.plusSeconds(2)))
        assertEquals(false, provas.consume(conta, atual, criacao.plusSeconds(3)))

        provas.issue(conta, UUID.randomUUID(), expirada, criacao.plusSeconds(3))
        assertEquals(false, provas.consume(conta, expirada, criacao.plusSeconds(1803)))
    }

    /** Duas transações que disputam a mesma prova registram um único consumo. */
    @Test
    fun consumoConcorrenteDaProvaTemUmUnicoVencedor() {
        val hash = ByteArray(32) { 4 }
        provas.issue(conta, UUID.randomUUID(), hash, criacao)

        val resultados = executarEmParalelo { provas.consume(conta, hash, criacao.plusSeconds(1)) }

        assertEquals(listOf(false, true), resultados.sortedBy { sucesso -> sucesso })
    }

    /** Libera duas chamadas em threads separadas e devolve os resultados na ordem de entrada. */
    private fun <T> executarEmParalelo(acao: (Int) -> T): List<T> {
        val prontas = CountDownLatch(2)
        val inicio = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val chamadas = List(2) { indice ->
                executor.submit<T> {
                    prontas.countDown()
                    check(inicio.await(10, TimeUnit.SECONDS))
                    acao(indice)
                }
            }
            check(prontas.await(10, TimeUnit.SECONDS))
            inicio.countDown()
            return chamadas.map { chamada -> chamada.get(15, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }
    }
}
