/** Verifica os casos de uso internos da conta sobre PostgreSQL. */
package dev.bardian.auth

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.RecoveryProofPersistence
import dev.bardian.auth.repositories.SessionPersistence
import dev.bardian.auth.services.AccountService
import dev.bardian.auth.services.EmailChangeResult
import dev.bardian.auth.services.LoginResult
import dev.bardian.auth.services.LoginService
import dev.bardian.auth.services.ProfileEdit
import dev.bardian.auth.services.ProfileEditResult
import dev.bardian.auth.services.ProfileField
import dev.bardian.auth.services.RefreshResult
import dev.bardian.auth.services.RefreshService
import dev.bardian.auth.services.RegistrationCommand
import dev.bardian.auth.services.RegistrationResult
import dev.bardian.auth.services.RegistrationService
import dev.bardian.auth.services.TokenService
import java.security.KeyPairGenerator
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder

/** Usa contas isoladas por teste e verifica o estado após cada operação. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class AccountServiceTests(
    @Autowired private val cadastro: RegistrationService,
    @Autowired private val contas: AccountRepository,
    @Autowired private val persistencia: AccountPersistence,
    @Autowired private val sessoes: SessionPersistence,
    @Autowired private val provas: RecoveryProofPersistence,
    @Autowired private val codificador: PasswordEncoder,
    @Autowired private val servico: AccountService,
    @Autowired private val banco: JdbcClient,
) {
    private val ids = mutableListOf<UUID>()
    private val agora = Instant.now().minusSeconds(2)
    private val relogio = Clock.fixed(agora, ZoneOffset.UTC)
    private val tokens = TokenService(relogio, "https://auth.exemplo.test", "chave-de-teste", chave)
    private val login = LoginService(contas, persistencia, sessoes, codificador, tokens, relogio)
    private val renovacao = RefreshService(persistencia, sessoes, tokens, relogio)
    private val senha = " uma frase com café musical "

    /** Remove as contas isoladas e os registros que dependem delas. */
    @AfterEach
    fun limpar() {
        ids.forEach { banco.sql("delete from accounts where id = :id").param("id", it).update() }
    }

    /** C1. Projeta os dados do titular e preserva tag textual, nome ausente e roles atuais. */
    @Test
    fun consultaPropriaConta() {
        val email = novoEmail()
        val id = cadastrar(email)
        banco.sql("update accounts set tag = '0042' where id = :id").param("id", id).update()
        persistencia.addRole(id, "admin")

        val conta = checkNotNull(servico.findOwnAccount(id))
        assertEquals(id, conta.id)
        assertEquals(email, conta.email)
        assertEquals("musico", conta.username)
        assertEquals("0042", conta.tag)
        assertNull(conta.firstName)
        assertEquals("Silva", conta.lastName)
        assertEquals(setOf("common_user", "admin"), conta.roles)
        assertEquals(contas.findById(id)?.createdAt, conta.createdAt)
        assertNull(servico.findOwnAccount(UUID.randomUUID()))
    }

    /** C2. Nulo limpa o nome, omissão preserva o sobrenome e edição equivalente preserva data e sessão. */
    @Test
    fun editaParcialmenteSemInvalidarSessao() {
        val email = novoEmail()
        val id = cadastrar(email, "Lia")
        val sessao = autenticar(email)
        val anterior = checkNotNull(contas.findById(id))

        val resultado = servico.editProfile(
            id,
            ProfileEdit(username = ProfileField.Value(" tecladista "), firstName = ProfileField.Value(null)),
        )
        assertEquals(ProfileEditResult.Updated, resultado)
        val atual = checkNotNull(contas.findById(id))
        assertEquals("tecladista", atual.username)
        assertNull(atual.firstName)
        assertEquals("Silva", atual.lastName)
        assertTrue(atual.updatedAt > anterior.updatedAt)
        assertEquals(ProfileEditResult.Unchanged, servico.editProfile(id, ProfileEdit(firstName = ProfileField.Value(" "))))
        assertEquals(ProfileEditResult.Unchanged, servico.editProfile(id, ProfileEdit()))
        assertEquals(atual, contas.findById(id))
        assertIs<RefreshResult.Renewed>(renovacao.refresh(sessao.refreshToken))
    }

    /** C3. Uma edição inválida é recusada por inteiro e edições simultâneas preservam os campos omitidos. */
    @Test
    fun rejeitaEdicaoInvalidaESerializaEdicoesParciais() {
        val id = cadastrar(novoEmail())
        val antes = contas.findById(id)
        val invalido = assertIs<ProfileEditResult.InvalidFields>(
            servico.editProfile(
                id,
                ProfileEdit(username = ProfileField.Value(null), firstName = ProfileField.Value("Lia")),
            ),
        )
        assertEquals(setOf("username"), invalido.errors.keys)
        assertEquals(antes, contas.findById(id))

        val resultados = concorrer(
            { servico.editProfile(id, ProfileEdit(firstName = ProfileField.Value("Lia"))) },
            { servico.editProfile(id, ProfileEdit(lastName = ProfileField.Value("Costa"))) },
        )
        assertEquals(List(2) { ProfileEditResult.Updated }, resultados)
        val depois = checkNotNull(contas.findById(id))
        assertEquals("Lia", depois.firstName)
        assertEquals("Costa", depois.lastName)
    }

    /** C4. Rejeições preservam conta, prova e sessão. O banco resolve a disputa de unicidade. */
    @Test
    fun recusaEmailInvalidoOuOcupadoEArbitraDisputa() {
        val email = novoEmail()
        val id = cadastrar(email)
        val outroEmail = novoEmail()
        val outraConta = cadastrar(outroEmail)
        val sessao = autenticar(email)
        val prova = emitirProva(id)
        val antes = contas.findById(id)
        assertEquals(EmailChangeResult.InvalidCredentials, servico.changeEmail(id, novoEmail(), "senha incorreta"))
        assertIs<EmailChangeResult.InvalidFields>(servico.changeEmail(id, "inválido", senha))
        assertEquals(EmailChangeResult.EmailAlreadyRegistered, servico.changeEmail(id, outroEmail.uppercase(), senha))
        assertEquals(antes, contas.findById(id))
        assertTrue(provas.consume(id, prova, agora.plusSeconds(1)))
        assertIs<RefreshResult.Renewed>(renovacao.refresh(sessao.refreshToken))

        val disputado = novoEmail()
        val resultados = concorrer(
            { servico.changeEmail(id, disputado, senha) },
            { servico.changeEmail(outraConta, disputado.uppercase(), senha) },
        )
        assertEquals(setOf(EmailChangeResult.Updated, EmailChangeResult.EmailAlreadyRegistered), resultados.toSet())
    }

    /** C5. O email equivalente preserva o estado e a troca efetiva revoga ambos os refresh e a prova anterior. */
    @Test
    fun trataEmailEquivalenteEInvalidaProvaESessoesNaTroca() {
        val email = novoEmail()
        val id = cadastrar(email)
        val primeira = autenticar(email)
        val segunda = autenticar(email)
        val prova = emitirProva(id)
        val conta = contas.findById(id)
        assertEquals(EmailChangeResult.Unchanged, servico.changeEmail(id, " ${email.uppercase()} ", senha))
        assertEquals(conta, contas.findById(id))
        val primeiraRenovada = assertIs<RefreshResult.Renewed>(renovacao.refresh(primeira.refreshToken))
        val segundaRenovada = assertIs<RefreshResult.Renewed>(renovacao.refresh(segunda.refreshToken))

        val novoEmail = novoEmail()
        assertEquals(EmailChangeResult.Updated, servico.changeEmail(id, novoEmail, senha))
        assertNull(contas.findByEmail(email))
        assertEquals(id, contas.findByEmail(novoEmail)?.id)
        assertEquals(LoginResult.InvalidCredentials, login.login(email, senha))
        assertIs<LoginResult.Authenticated>(login.login(novoEmail, senha))
        assertFalse(provas.consume(id, prova, agora.plusSeconds(1)))
        assertEquals(RefreshResult.SessionRevoked, renovacao.refresh(primeiraRenovada.refreshToken))
        assertEquals(RefreshResult.SessionRevoked, renovacao.refresh(segundaRenovada.refreshToken))
    }

    /** S2. A falha da revogação reverte o email e preserva a prova e o refresh anteriores. */
    @Test
    fun reverteTrocaDeEmailQuandoRevogacaoFalha() {
        val email = novoEmail()
        val id = cadastrar(email)
        val sessao = autenticar(email)
        val prova = emitirProva(id)
        val novoEmail = novoEmail()
        val restricao = "email_falha_" + id.toString().replace("-", "")
        // Limita a falha à revogação da sessão criada neste teste.
        banco.sql(
            "alter table sessions add constraint $restricao check (account_id <> '$id' or revoked_at is null)",
        ).update()
        try {
            assertFailsWith<DataIntegrityViolationException> { servico.changeEmail(id, novoEmail, senha) }
            assertEquals(id, contas.findByEmail(email)?.id)
            assertNull(contas.findByEmail(novoEmail))
            assertTrue(provas.consume(id, prova, agora.plusSeconds(1)))
            assertIs<RefreshResult.Renewed>(renovacao.refresh(sessao.refreshToken))
        } finally {
            banco.sql("alter table sessions drop constraint $restricao").update()
        }
    }

    /** T1. Um login que confirma antes da troca de email tem sua nova sessão alcançada pela revogação. */
    @Test
    fun revogaSessaoQuandoLoginConfirmaAntesDaTrocaDeEmail() {
        val email = novoEmail()
        val id = cadastrar(email)
        val novoEmail = novoEmail()
        val iniciouTroca = CountDownLatch(1)
        Executors.newSingleThreadExecutor().use { executor ->
            val (sessao, troca) = checkNotNull(persistencia.withAccountLock(id) {
                // A troca usa outra transação e precisa aguardar a confirmação da sessão.
                val chamada = executor.submit<EmailChangeResult> {
                    iniciouTroca.countDown()
                    servico.changeEmail(id, novoEmail, senha)
                }
                check(iniciouTroca.await(10, TimeUnit.SECONDS))
                autenticar(email) to chamada
            })
            assertEquals(EmailChangeResult.Updated, troca.get(20, TimeUnit.SECONDS))
            assertEquals(RefreshResult.SessionRevoked, renovacao.refresh(sessao.refreshToken))
        }
    }

    /** Cria endereço isolado para as contas e alterações do cenário. */
    private fun novoEmail(): String = "${UUID.randomUUID()}@exemplo.test"

    /** Persiste uma conta rastreada para a limpeza do teste. */
    private fun cadastrar(email: String, nome: String? = null): UUID = assertIs<RegistrationResult.Registered>(
        cadastro.register(RegistrationCommand(email, "musico", senha, nome, "Silva")),
    ).accountId.also(ids::add)

    /** Abre uma sessão real para verificar o efeito da operação sobre a renovação. */
    private fun autenticar(email: String): LoginResult.Authenticated =
        assertIs<LoginResult.Authenticated>(login.login(email, senha))

    /** Persiste um resumo isolado e devolve o identificador usado pela operação de consumo. */
    private fun emitirProva(id: UUID): ByteArray {
        val prova = UUID.randomUUID().toString().toByteArray()
        provas.issue(id, UUID.randomUUID(), prova, agora)
        return prova
    }

    /** Inicia duas operações em transações independentes e aguarda ambas com limite. */
    private fun <T> concorrer(primeira: () -> T, segunda: () -> T): List<T> {
        val barreira = CyclicBarrier(2)
        return Executors.newFixedThreadPool(2).use { executor ->
            listOf(primeira, segunda).map { operacao ->
                executor.submit<T> {
                    barreira.await(10, TimeUnit.SECONDS)
                    operacao()
                }
            }.map { it.get(20, TimeUnit.SECONDS) }
        }
    }

    /** Material de assinatura exclusivo da suíte. */
    private companion object {
        val chave = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    }
}
