/** Verifica alterações de credencial e privilégios no PostgreSQL. */
package dev.bardian.auth

import dev.bardian.auth.models.AccountRecord
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.RecoveryProofPersistence
import dev.bardian.auth.repositories.SessionPersistence
import dev.bardian.auth.services.PasswordChangeResult
import dev.bardian.auth.services.PasswordChangeService
import dev.bardian.auth.services.RoleAdministrationResult
import dev.bardian.auth.services.RoleAdministrationService
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder

/** Exercita os casos de uso pelos componentes transacionais configurados pela aplicação. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class PasswordAndRoleTests(
    @Autowired private val banco: JdbcClient,
    @Autowired private val contas: AccountPersistence,
    @Autowired private val sessoes: SessionPersistence,
    @Autowired private val provas: RecoveryProofPersistence,
    @Autowired private val codificador: PasswordEncoder,
    @Autowired private val senhas: PasswordChangeService,
    @Autowired private val roles: RoleAdministrationService,
) {
    private val titular = UUID.randomUUID()
    private val administrador = UUID.randomUUID()
    private val inicio = Instant.now().minusSeconds(60)
    private val senhaAtual = "uma senha com café"
    private val senhaNova = "nova senha com café "
    private val prova = byteArrayOf(1, 2, 3)

    /** Cria um titular e um administrador com credenciais locais independentes. */
    @BeforeEach
    fun prepararContas() {
        val hash = checkNotNull(codificador.encode(senhaAtual))
        for (id in listOf(titular, administrador)) {
            contas.create(AccountRecord(id, "$id@exemplo.test", "pessoa", "0042", null, null, inicio, inicio), hash)
        }
        contas.addRole(administrador, "admin")
    }

    /** Remove contas e vínculos de teste com as exclusões em cascata do esquema. */
    @AfterEach
    fun limparContas() {
        banco.sql("delete from accounts where id in (:titular, :administrador)")
            .param("titular", titular).param("administrador", administrador).update()
    }

    /** NFC e espaços são preservados e a troca revoga somente os acessos renováveis do titular. */
    @Test
    fun trocaSenhaEInvalidaSessoesEProva() {
        val primeira = abrirSessao(titular)
        val segunda = abrirSessao(titular)
        val externa = abrirSessao(administrador)
        provas.issue(titular, UUID.randomUUID(), prova, inicio)

        assertEquals(
            PasswordChangeResult.Changed,
            senhas.changePassword(titular, senhaAtual.replace("é", "e\u0301"), senhaNova.replace("é", "e\u0301")),
        )

        val hash = checkNotNull(contas.findPasswordHash(titular))
        assertTrue(codificador.matches(senhaNova, hash))
        assertFalse(codificador.matches(senhaNova.trimEnd(), hash))
        assertFalse(codificador.matches(senhaAtual, hash))
        assertTrue(revogada(primeira))
        assertTrue(revogada(segunda))
        assertFalse(revogada(externa))
        assertFalse(provas.consume(titular, prova, Instant.now()))
    }

    /** Senha atual incorreta ou nova senha fora dos limites preservam a credencial, a prova e a sessão. */
    @Test
    fun recusaCredenciaisOuNovaSenhaInvalidaSemEfeitos() {
        val sessao = abrirSessao(titular)
        val hash = contas.findPasswordHash(titular)
        provas.issue(titular, UUID.randomUUID(), prova, inicio)

        assertEquals(PasswordChangeResult.InvalidCredentials, senhas.changePassword(titular, "incorreta", senhaNova))
        for (tamanho in listOf(14, 129)) {
            assertEquals(
                PasswordChangeResult.InvalidNewPassword,
                senhas.changePassword(titular, senhaAtual, "🎵".repeat(tamanho)),
            )
        }
        assertEquals(hash, contas.findPasswordHash(titular))
        assertFalse(revogada(sessao))
        assertTrue(provas.consume(titular, prova, Instant.now()))
    }

    /** Claim e atribuição atuais são necessárias e a administração da própria conta é recusada. */
    @Test
    fun exigeClaimRoleAtualEOutraConta() {
        val sessao = abrirSessao(titular)
        val comAdmin = setOf("admin", "common_user")
        assertEquals(
            RoleAdministrationResult.Forbidden,
            roles.setAdmin(administrador, setOf("common_user"), titular, true),
        )
        assertEquals(RoleAdministrationResult.Forbidden, roles.setAdmin(titular, comAdmin, administrador, false))
        assertEquals(RoleAdministrationResult.Forbidden, roles.setAdmin(administrador, comAdmin, administrador, false))
        assertEquals(RoleAdministrationResult.TargetNotFound, roles.setAdmin(administrador, comAdmin, UUID.randomUUID(), true))
        assertEquals(setOf("common_user"), contas.findRoles(titular))
        assertEquals(comAdmin, contas.findRoles(administrador))
        assertFalse(revogada(sessao))
    }

    /** Promoções e retiradas efetivas revogam as sessões do alvo; repetições preservam sessões novas. */
    @Test
    fun modificaRolePreservandoRoleComumESessoesAlheias() {
        val rolesAtuais = setOf("admin", "common_user")
        val primeira = abrirSessao(titular)
        val segunda = abrirSessao(titular)
        val externa = abrirSessao(administrador)
        assertEquals(RoleAdministrationResult.Changed, roles.setAdmin(administrador, rolesAtuais, titular, true))
        assertEquals(rolesAtuais, contas.findRoles(titular))
        assertTrue(revogada(primeira))
        assertTrue(revogada(segunda))

        val posterior = abrirSessao(titular)
        assertEquals(RoleAdministrationResult.Unchanged, roles.setAdmin(administrador, rolesAtuais, titular, true))
        assertFalse(revogada(posterior))
        assertEquals(RoleAdministrationResult.Changed, roles.setAdmin(administrador, rolesAtuais, titular, false))
        assertEquals(setOf("common_user"), contas.findRoles(titular))
        assertTrue(revogada(posterior))
        val aposRetirada = abrirSessao(titular)
        assertEquals(RoleAdministrationResult.Unchanged, roles.setAdmin(administrador, rolesAtuais, titular, false))
        assertFalse(revogada(aposRetirada))
        assertFalse(revogada(externa))
    }

    /** Duas despromoções cruzadas encerram com um único administrador e uma recusa. */
    @Test
    fun retiradaConcorrentePreservaUmAdministrador() {
        contas.addRole(titular, "admin")
        val executor = Executors.newFixedThreadPool(2)
        val prontas = CountDownLatch(2)
        val largada = CountDownLatch(1)
        try {
            val chamadas = listOf(titular to administrador, administrador to titular).map { (ator, alvo) ->
                executor.submit<RoleAdministrationResult> {
                    prontas.countDown()
                    check(largada.await(10, SECONDS))
                    roles.setAdmin(ator, setOf("admin"), alvo, false)
                }
            }
            assertTrue(prontas.await(10, SECONDS))
            largada.countDown()
            assertEquals(
                setOf(RoleAdministrationResult.Changed, RoleAdministrationResult.Forbidden),
                chamadas.map { it.get(10, SECONDS) }.toSet(),
            )
            assertEquals(1, listOf(titular, administrador).count { "admin" in contas.findRoles(it) })
        } finally {
            executor.shutdownNow()
        }
    }

    /** Falha de revogação reverte as alterações de senha, prova e roles nas respectivas transações. */
    @Test
    fun falhaNaRevogacaoReverteMutacoes() {
        val sessao = abrirSessao(titular)
        val hash = contas.findPasswordHash(titular)
        provas.issue(titular, UUID.randomUUID(), prova, inicio)
        val restricao = "revogacao_falha_" + sessao.toString().replace("-", "")
        banco.sql("alter table sessions add constraint $restricao check (id <> '$sessao' or revoked_at is null)").update()
        try {
            assertFailsWith<DataIntegrityViolationException> { senhas.changePassword(titular, senhaAtual, senhaNova) }
            assertFailsWith<DataIntegrityViolationException> {
                roles.setAdmin(administrador, setOf("admin"), titular, true)
            }
            assertEquals(hash, contas.findPasswordHash(titular))
            assertTrue(provas.consume(titular, prova, Instant.now()))
            assertEquals(setOf("common_user"), contas.findRoles(titular))
            assertFalse(revogada(sessao))
        } finally {
            banco.sql("alter table sessions drop constraint $restricao").update()
        }
    }

    /** Abre uma sessão para [conta] e retorna seu identificador. */
    private fun abrirSessao(conta: UUID): UUID = UUID.randomUUID().also { sessao ->
        sessoes.create(conta, sessao, UUID.randomUUID(), inicio)
    }

    /** Consulta se a sessão [id] já não permite renovação por revogação. */
    private fun revogada(id: UUID): Boolean = banco.sql("select revoked_at is not null from sessions where id = :id")
        .param("id", id).query(Boolean::class.javaObjectType).single()
}
