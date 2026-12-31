/** Cenários de recuperação com transações reais e relógio controlado. */
package dev.bardian.auth

import dev.bardian.auth.models.AccountRecord
import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.CredentialMutationPersistence
import dev.bardian.auth.repositories.RecoveryProofPersistence
import dev.bardian.auth.repositories.SessionPersistence
import dev.bardian.auth.services.LoginResult
import dev.bardian.auth.services.LoginService
import dev.bardian.auth.services.PasswordRecoveryService
import dev.bardian.auth.services.RecoveryEmail
import dev.bardian.auth.services.RecoveryRequestResult
import dev.bardian.auth.services.RecoveryResetResult
import dev.bardian.auth.services.RefreshResult
import dev.bardian.auth.services.RefreshService
import dev.bardian.auth.services.TokenService
import java.net.URI
import java.security.KeyPairGenerator
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit.SECONDS
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/** Verifica aceite assíncrono, política de emissão e redefinição atômica. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class PasswordRecoveryTests(
    @Autowired private val banco: JdbcClient,
    @Autowired private val contas: AccountRepository,
    @Autowired private val cadastro: AccountPersistence,
    @Autowired private val credenciais: CredentialMutationPersistence,
    @Autowired private val provas: RecoveryProofPersistence,
    @Autowired private val sessoes: SessionPersistence,
    @Autowired private val codificador: PasswordEncoder,
    @Autowired private val transacoes: PlatformTransactionManager,
) {
    private val conta = UUID.randomUUID()
    private val endereco = "$conta@exemplo.test"
    private val relogio = RelogioDeTeste(Instant.parse("2026-12-29T12:00:00Z"))
    private val pendentes = ArrayDeque<Runnable>()
    private val entregas = mutableListOf<Pair<String, URI>>()
    private var falharEnvio = false
    private val senhaNova = "minha nova frase secreta"

    /** Cria uma credencial e mantém os fixtures isolados pelo UUID. */
    @BeforeEach
    fun prepararConta() {
        val agora = relogio.instant()
        cadastro.create(
            AccountRecord(conta, endereco, "pessoa", "0042", null, null, agora, agora),
            checkNotNull(codificador.encode("minha antiga frase secreta")),
        )
    }

    /** Remove a conta e seus registros dependentes. */
    @AfterEach
    fun limparConta() {
        banco.sql("delete from accounts where id = :conta").param("conta", conta).update()
    }

    /** R1. O aceite precede a execução do trabalho e independe do endereço. */
    @Test
    fun enfileiraSemConsultarContaOuAguardarEnvio() {
        val servico = servico()
        assertEquals(RecoveryRequestResult.Accepted, servico.request(" $endereco "))
        assertEquals(RecoveryRequestResult.Accepted, servico.request("ausente@exemplo.test"))
        assertTrue(entregas.isEmpty())
        falharEnvio = true
        pendentes.removeFirst().run()
        pendentes.removeFirst().run()
        assertEquals(listOf(endereco), entregas.map { it.first })

        val indisponivel = servico(Executor { throw RejectedExecutionException() })
        assertEquals(RecoveryRequestResult.Unavailable, indisponivel.request(endereco))
        assertEquals(RecoveryRequestResult.Unavailable, indisponivel.request("ausente@exemplo.test"))
    }

    /** R2. A falha de email preserva a prova, com reenvio permitido aos 60 segundos. */
    @Test
    fun aplicaIntervaloMesmoSeEnvioFalhar() {
        val servico = servico()
        falharEnvio = true
        val anterior = emitir(servico)
        falharEnvio = false
        relogio.agora = relogio.agora.plusSeconds(59)
        servico.request(endereco)
        pendentes.removeFirst().run()
        assertEquals(1, entregas.size)
        relogio.agora = relogio.agora.plusSeconds(1)
        val atual = emitir(servico)
        assertEquals(RecoveryResetResult.InvalidProof, servico.reset(anterior, senhaNova))
        assertEquals(RecoveryResetResult.Changed, servico.reset(atual, senhaNova))
    }

    /** R2. Um erro após a emissão e antes do commit impede o envio. */
    @Test
    fun naoEnviaQuandoEmissaoForRevertida() {
        val contasComFalha = object : AccountRepository by contas {
            /** Injeta a falha no commit da transação que bloqueou a conta. */
            override fun lockById(id: UUID): UUID? {
                TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
                    /** Reverte a emissão depois da gravação da prova. */
                    override fun beforeCommit(readOnly: Boolean) {
                        error("Falha simulada na confirmação da emissão.")
                    }
                })
                return contas.lockById(id)
            }
        }
        assertEquals(RecoveryRequestResult.Accepted, servico(repositorio = contasComFalha).request(endereco))
        pendentes.removeFirst().run()
        assertTrue(entregas.isEmpty())
        assertEquals(0L, banco.sql(
            "select count(*) from password_recovery_proofs where account_id = :conta",
        ).param("conta", conta).query(Long::class.javaObjectType).single())
    }

    /** R3. O limite é exclusivo e senha inválida preserva a prova vigente. */
    @Test
    fun rejeitaProvaExpiradaOuConsumidaERevogaSessoesAposTroca() {
        val servico = servico()
        val expirada = emitir(servico)
        relogio.agora = relogio.agora.plusSeconds(1800)
        assertEquals(RecoveryResetResult.InvalidProof, servico.reset(expirada, senhaNova))
        assertEquals(RecoveryResetResult.InvalidProof, servico.reset("malformada", senhaNova))
        val atual = emitir(servico)
        val tokens = TokenService(relogio, "https://auth.exemplo.test", "chave-de-teste", chave)
        val login = LoginService(contas, cadastro, sessoes, codificador, tokens, relogio)
        val renovacao = RefreshService(cadastro, sessoes, tokens, relogio)
        val anteriores = List(2) {
            assertIs<LoginResult.Authenticated>(login.login(endereco, "minha antiga frase secreta"))
        }
        assertEquals(RecoveryResetResult.InvalidPassword, servico.reset(atual, "curta"))
        assertEquals(RecoveryResetResult.Changed, servico.reset(atual, senhaNova))
        assertEquals(RecoveryResetResult.InvalidProof, servico.reset(atual, senhaNova))
        anteriores.forEach { assertEquals(RefreshResult.SessionRevoked, renovacao.refresh(it.refreshToken)) }
        assertEquals(LoginResult.InvalidCredentials, login.login(endereco, "minha antiga frase secreta"))
        assertIs<LoginResult.Authenticated>(login.login(endereco, senhaNova))
    }

    /** R4. Duas transações com a mesma prova só podem produzir uma alteração. */
    @Test
    fun consomeProvaUmaVezEmConcorrencia() {
        val servico = servico()
        val prova = emitir(servico)
        Executors.newFixedThreadPool(2).use { executores ->
            val resultados = List(2) { executores.submit<RecoveryResetResult> { servico.reset(prova, senhaNova) } }
            assertEquals(
                setOf(RecoveryResetResult.Changed, RecoveryResetResult.InvalidProof),
                resultados.map { it.get(15, SECONDS) }.toSet(),
            )
        }
    }

    /** R4. Após falha ao gravar a credencial, a mesma prova pode ser usada novamente. */
    @Test
    fun reverteConsumoQuandoCredencialNaoPodeSerGravada() {
        val servico = servico()
        val prova = emitir(servico)
        val hash = checkNotNull(cadastro.findPasswordHash(conta))
        banco.sql("delete from password_credentials where account_id = :conta").param("conta", conta).update()
        assertFailsWith<IllegalStateException> { servico.reset(prova, senhaNova) }
        banco.sql("insert into password_credentials (account_id, password_hash) values (:conta, :hash)")
            .param("conta", conta).param("hash", hash).update()
        assertEquals(RecoveryResetResult.Changed, servico.reset(prova, senhaNova))
    }

    /** R4. Se o endereço mudar entre a consulta e o bloqueio, o pedido não gera email. */
    @Test
    fun desconsideraEnderecoSubstituidoAntesDaEmissao() {
        Executors.newSingleThreadExecutor().use { executor ->
            val contasComAlteracao = object : AccountRepository by contas {
                /** Confirma a mudança por outra conexão antes de tomar o bloqueio da conta. */
                override fun lockById(id: UUID): UUID? {
                    executor.submit {
                        banco.sql("update accounts set email = :email where id = :conta")
                            .param("email", "novo.$endereco").param("conta", id).update()
                    }.get(10, SECONDS)
                    return contas.lockById(id)
                }
            }
            assertEquals(RecoveryRequestResult.Accepted, servico(repositorio = contasComAlteracao).request(endereco))
            pendentes.removeFirst().run()
        }
        assertTrue(entregas.isEmpty())
        assertEquals("novo.$endereco", contas.findById(conta)?.email)
    }

    /** Executa um pedido e extrai a prova somente do link entregue ao titular. */
    private fun emitir(servico: PasswordRecoveryService): String {
        assertEquals(RecoveryRequestResult.Accepted, servico.request(endereco))
        pendentes.removeFirst().run()
        return entregas.last().second.rawQuery.substringAfter("proof=")
    }

    /** Monta o caso de uso com entrega observável e executor controlado pelo teste. */
    private fun servico(
        executor: Executor = Executor { pendentes.addLast(it) },
        repositorio: AccountRepository = contas,
    ): PasswordRecoveryService =
        PasswordRecoveryService(
            repositorio, credenciais, provas, sessoes, codificador, relogio, transacoes, executor,
            URI.create("https://bardian.example/redefinir"),
            RecoveryEmail { destinatario, link ->
                entregas.add(destinatario to link)
                check(!falharEnvio) { "Falha simulada de email." }
            },
        )

    /** Permite avançar o relógio sem esperar pelo prazo real. */
    private class RelogioDeTeste(var agora: Instant) : Clock() {
        /** Mantém o relógio civil do teste em UTC. */
        override fun getZone(): ZoneId = ZoneOffset.UTC

        /** Mantém o mesmo instante ao mudar a representação de zona. */
        override fun withZone(zone: ZoneId): Clock = fixed(agora, zone)

        /** Informa o instante definido pelo cenário. */
        override fun instant(): Instant = agora
    }

    /** Usa uma chave descartável para testar o login e a renovação reais após a troca. */
    private companion object {
        val chave = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    }
}
