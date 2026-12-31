/** Especificação do cadastro interno e dos seus efeitos no PostgreSQL. */
package dev.bardian.auth

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.services.RegistrationCommand
import dev.bardian.auth.services.RegistrationResult
import dev.bardian.auth.services.RegistrationService
import dev.bardian.auth.services.RegistrationTagGenerator
import java.text.Normalizer
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.mockito.Mockito.doReturn
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean
import kotlin.test.assertFailsWith

/** Exercita o contrato aprovado usando contas isoladas em um banco de testes. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class RegistrationTests(
    @Autowired private val cadastro: RegistrationService,
    @Autowired private val contas: AccountRepository,
    @Autowired private val persistencia: AccountPersistence,
    @Autowired private val banco: JdbcClient,
) {
    @MockitoBean
    private lateinit var geradorDeTag: RegistrationTagGenerator

    @MockitoSpyBean
    private lateinit var codificador: PasswordEncoder

    private val identificador = UUID.randomUUID().toString()
    private val email = "Pessoa-$identificador@exemplo.test"
    private val emailMaximo = identificador.padEnd(64, 'a') + "@" +
        "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(61)
    private val senha = " frase de cafe\u0301 musical "

    /** Fixa a tag para verificar a preservação dos zeros sem depender do sorteio. */
    @BeforeEach
    fun fixarTag() {
        doReturn("0042").`when`(geradorDeTag).generate()
    }

    /** Remove as contas desta execução, incluindo as criadas nos testes de limite. */
    @AfterEach
    fun limparContas() {
        banco.sql("delete from accounts where lower(email) like :padrao or email = :emailMaximo")
            .param("padrao", "%$identificador@exemplo.test")
            .param("emailMaximo", emailMaximo)
            .update()
    }

    /** Sucesso devolve o UUID da conta confirmada, com credencial derivada, role comum e zero sessões. */
    @Test
    fun cadastraContaComCredencialERoleInicial() {
        val resultado = assertIs<RegistrationResult.Registered>(
            cadastro.register(
                comando().copy(email = " $email ", username = " João_2- ", firstName = " Ana-María ", lastName = "  "),
            ),
        )
        val conta = assertNotNull(contas.findById(resultado.accountId))
        assertEquals(email, conta.email)
        assertEquals("João_2-", conta.username)
        assertEquals("Ana-María", conta.firstName)
        assertNull(conta.lastName)
        assertEquals("0042", conta.tag)
        assertEquals(setOf("common_user"), persistencia.findRoles(conta.id))
        val hash = assertNotNull(persistencia.findPasswordHash(conta.id))
        assertTrue(hash.startsWith("\$argon2id\$"))
        val codificador = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()
        assertTrue(codificador.matches(Normalizer.normalize(senha, Normalizer.Form.NFC), hash))
        assertEquals(
            0L,
            banco.sql("select count(*) from sessions where account_id = :id")
                .param("id", conta.id).query(Long::class.javaObjectType).single(),
        )
    }

    /** Uma falha na inserção da credencial propaga o erro e desfaz a inserção anterior da conta. */
    @Test
    fun desfazContaQuandoGravacaoDaCredencialFalha() {
        val senhaNormalizada = Normalizer.normalize(senha, Normalizer.Form.NFC)
        // O PostgreSQL rejeita o hash sem o prefixo Argon2id após a inserção da conta.
        doReturn("hash deliberadamente inválido").`when`(codificador).encode(senhaNormalizada)

        assertFailsWith<DataIntegrityViolationException> {
            cadastro.register(comando())
        }
        assertNull(contas.findByEmail(email))
    }

    /** Rejeita todos os campos fora das regras, sem gravar a conta ou devolver os valores inválidos. */
    @Test
    fun informaCamposInvalidosSemEcoarValores() {
        val entrada = comando().copy(
            username = "nome inválido",
            password = "curta-segredo",
            firstName = "a".repeat(81),
            lastName = "b".repeat(81),
        )
        val falha = assertIs<RegistrationResult.InvalidFields>(cadastro.register(entrada))
        assertEquals(setOf("username", "password", "firstName", "lastName"), falha.errors.keys)
        assertTrue(falha.errors.values.all { it.isNotBlank() })
        assertTrue(listOf(entrada.username, entrada.password, entrada.firstName, entrada.lastName).none {
            it != null && falha.toString().contains(it)
        })
        assertNull(contas.findByEmail(email))
    }

    /** Valida os limites inclusivos e conta pontos de código da senha após a normalização. */
    @Test
    fun aplicaLimitesDeComprimento() {
        val senhaMinima = "e\u0301".repeat(15)
        val senhaMaxima = "🎼".repeat(128)
        val entradasInvalidas = listOf(
            "email" to comando().copy(email = "sem-arroba"),
            "email" to comando().copy(email = emailMaximo + "e"),
            "username" to comando().copy(username = "ab"),
            "username" to comando().copy(username = "a".repeat(33)),
            "password" to comando().copy(password = "e\u0301".repeat(14)),
            "password" to comando().copy(password = senhaMaxima + "a"),
        )
        for ((campo, entrada) in entradasInvalidas) {
            val falha = assertIs<RegistrationResult.InvalidFields>(cadastro.register(entrada))
            assertEquals(setOf(campo), falha.errors.keys)
        }
        assertIs<RegistrationResult.Registered>(
            cadastro.register(comando().copy(username = "abc", password = senhaMinima)),
        )
        assertIs<RegistrationResult.Registered>(
            cadastro.register(
                comando().copy(
                    email = emailMaximo,
                    username = "a".repeat(32),
                    password = senhaMaxima,
                    firstName = "a".repeat(80),
                    lastName = "b".repeat(80),
                ),
            ),
        )
    }

    /** Email com caixa diferente recebe resultado de duplicidade e preserva a conta original. */
    @Test
    fun rejeitaEmailDuplicadoSemDistinguirMaiusculas() {
        val sucesso = assertIs<RegistrationResult.Registered>(cadastro.register(comando()))
        assertIs<RegistrationResult.EmailAlreadyRegistered>(
            cadastro.register(comando().copy(email = email.lowercase())),
        )
        assertEquals(sucesso.accountId, contas.findByEmail(email)?.id)
    }

    /** Duas chamadas simultâneas retornam exatamente um UUID e um resultado de duplicidade. */
    @Test
    fun cadastrosConcorrentesTemUmUnicoVencedor() {
        val prontas = CountDownLatch(2)
        val inicio = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            // Libera as chamadas juntas, sem compartilhar uma transação entre as threads.
            val chamadas = listOf(email, email.lowercase()).map { endereco ->
                executor.submit<RegistrationResult> {
                    prontas.countDown()
                    check(inicio.await(10, TimeUnit.SECONDS))
                    cadastro.register(comando().copy(email = endereco))
                }
            }
            check(prontas.await(10, TimeUnit.SECONDS))
            inicio.countDown()
            val resultados = chamadas.map { it.get(15, TimeUnit.SECONDS) }
            val sucesso = resultados.filterIsInstance<RegistrationResult.Registered>().single()
            assertIs<RegistrationResult.EmailAlreadyRegistered>(
                resultados.single { it != sucesso },
            )
            assertEquals(sucesso.accountId, contas.findByEmail(email)?.id)
        } finally {
            executor.shutdownNow()
        }
    }

    /** Devolve uma entrada válida com endereço isolado para cada cenário. */
    private fun comando() = RegistrationCommand(email = email, username = "pessoa", password = senha)
}
