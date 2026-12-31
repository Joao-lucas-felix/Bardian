package dev.bardian.auth

import dev.bardian.auth.config.InitialAdminConfiguration
import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.services.InitialAdminService
import dev.bardian.auth.services.RegistrationCommand
import dev.bardian.auth.services.RegistrationResult
import dev.bardian.auth.services.RegistrationService
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Verifica o provisionamento em um banco de testes sem administrador inicial. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class InitialAdminTests(
    @Autowired private val contexto: ApplicationContext,
    @Autowired private val banco: JdbcClient,
    @Autowired private val contas: AccountRepository,
    @Autowired private val dados: AccountPersistence,
    @Autowired private val cadastro: RegistrationService,
    @Autowired private val codificador: PasswordEncoder,
    @Autowired private val provisionamento: InitialAdminService,
) {
    private val dominio = "${UUID.randomUUID()}.exemplo.test"
    private val email = "admin@$dominio"
    private val senha = "frase teste para admin"

    /** Remove somente contas criadas pelo cenário atual. */
    @AfterEach
    fun limparContas() {
        banco.sql("delete from accounts where split_part(email, '@', 2) = :dominio")
            .param("dominio", dominio).update()
    }

    /** Sem habilitação não há bean de execução. O bean habilitado cria a conta com o hash e as duas roles. */
    @Test
    fun provisionaSomenteQuandoExecutado() {
        assertTrue(contexto.getBeansOfType(InitialAdminConfiguration::class.java).isEmpty())
        assertNull(contas.findByEmail(email))
        InitialAdminConfiguration().provisionInitialAdmin(provisionamento, email, "admin-teste", senha)
            .run(DefaultApplicationArguments())

        val conta = assertNotNull(contas.findByEmail(email))
        assertEquals("admin-teste", conta.username)
        assertNull(conta.firstName)
        assertNull(conta.lastName)
        assertEquals(setOf("common_user", "admin"), dados.findRoles(conta.id))
        assertTrue(codificador.matches(senha, assertNotNull(dados.findPasswordHash(conta.id))))
    }

    /** Entradas ausentes ou inválidas falham sem gravar uma conta. */
    @Test
    fun rejeitaConfiguracaoInvalida() {
        listOf(
            Triple("", "admin-teste", senha),
            Triple("email-invalido", "admin-teste", senha),
            Triple(email, "!", senha),
            Triple(email, "admin-teste", "curta"),
        ).forEach { (endereco, usuario, senhaInformada) ->
            assertFailsWith<IllegalStateException> { provisionamento.provision(endereco, usuario, senhaInformada) }
        }
        assertNull(contas.findByEmail(email))
    }

    /** A colisão ignora caixa e preserva o hash e a role comum existentes. */
    @Test
    fun preservaContaComumEmColisao() {
        val registro = cadastro.register(RegistrationCommand(email, "conta-comum", senha)) as RegistrationResult.Registered
        val hash = dados.findPasswordHash(registro.accountId)

        assertFailsWith<IllegalStateException> { provisionamento.provision(email.uppercase(), "admin-teste", senha) }
        assertEquals(setOf("common_user"), dados.findRoles(registro.accountId))
        assertEquals(hash, dados.findPasswordHash(registro.accountId))
    }

    /** Reinicializar não troca a credencial nem cria um segundo administrador. */
    @Test
    fun preservaAdministradorEmReinicios() {
        provisionamento.provision(email, "admin-teste", senha)
        val conta = assertNotNull(contas.findByEmail(email))
        val hash = dados.findPasswordHash(conta.id)

        provisionamento.provision(email, "admin-teste", "outra senha para inicializar")
        provisionamento.provision("outro@$dominio", "outro-teste", senha)
        assertEquals(hash, dados.findPasswordHash(conta.id))
        assertNull(contas.findByEmail("outro@$dominio"))
    }

    /** Duas transações que iniciam juntas provisionam somente uma conta. */
    @Test
    fun serializaInstanciasConcorrentes() {
        val inicio = CyclicBarrier(2)
        val enderecos = listOf(email, "outro@$dominio")
        Executors.newFixedThreadPool(2).use { executores ->
            val tarefas = enderecos.map { endereco ->
                executores.submit {
                    inicio.await(10, TimeUnit.SECONDS)
                    provisionamento.provision(endereco, "admin-teste", senha)
                }
            }
            tarefas.forEach { it.get(20, TimeUnit.SECONDS) }
        }
        val conta = enderecos.mapNotNull(contas::findByEmail).single()
        assertEquals(setOf("common_user", "admin"), dados.findRoles(conta.id))
    }

    /** Uma falha ao inserir admin reverte a conta, o hash e a role comum gravados antes. */
    @Test
    fun reverteCadastroQuandoAtribuicaoFalha() {
        // A restrição temporária rejeita somente a última inserção do provisionamento.
        banco.sql("alter table account_roles add constraint teste_bloqueia_admin check (role_name <> 'admin')")
            .update()
        try {
            assertFailsWith<DataIntegrityViolationException> {
                provisionamento.provision(email, "admin-teste", senha)
            }
            assertNull(contas.findByEmail(email))
        } finally {
            banco.sql("alter table account_roles drop constraint teste_bloqueia_admin").update()
        }
    }
}
