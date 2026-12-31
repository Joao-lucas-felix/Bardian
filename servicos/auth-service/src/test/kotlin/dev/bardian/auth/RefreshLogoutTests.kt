/** Especificação dos resultados internos de renovação e logout. */
package dev.bardian.auth

import com.nimbusds.jwt.SignedJWT
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.SessionPersistence
import dev.bardian.auth.services.LogoutService
import dev.bardian.auth.services.LoginResult
import dev.bardian.auth.services.RefreshResult
import dev.bardian.auth.services.RefreshService
import dev.bardian.auth.services.TokenService
import java.security.KeyPairGenerator
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/** Exercita o contrato com PostgreSQL, relógio controlado e assinatura exclusiva de teste. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class RefreshLogoutTests(
    @Autowired private val banco: JdbcClient,
    @Autowired private val contas: AccountPersistence,
    @Autowired private val sessoes: SessionPersistence,
    @Autowired private val transacoes: PlatformTransactionManager,
) {
    private val conta = UUID.randomUUID()
    private val outraConta = UUID.randomUUID()
    private val inicio = Instant.parse("2026-12-29T12:00:00Z")
    private val agora = inicio.plusSeconds(60)
    private val fim = inicio.plusSeconds(12 * 60 * 60L)

    /** Cria duas contas independentes para verificar o alcance das revogações. */
    @BeforeEach
    fun prepararContas() {
        for (id in listOf(conta, outraConta)) {
            banco.sql(
                """
                insert into accounts (id, email, username, tag, created_at, updated_at)
                values (:id, :email, 'pessoa', '0042', current_timestamp, current_timestamp)
                """.trimIndent(),
            ).param("id", id).param("email", "$id@exemplo.test").update()
            banco.sql("insert into account_roles (account_id, role_name) values (:id, 'common_user')")
                .param("id", id).update()
        }
    }

    /** Remove os registros isolados do cenário. */
    @AfterEach
    fun limparContas() {
        banco.sql("delete from accounts where id in (:conta, :outra)")
            .param("conta", conta).param("outra", outraConta).update()
    }

    /** Confere o novo par, o consumo do token anterior e o prazo preservado. */
    @Test
    fun renovaRefreshAtivo() {
        val original = abrirSessao()
        val novo = assertIs<RefreshResult.Renewed>(renovacao().refresh(original.refreshToken))
        val claims = SignedJWT.parse(novo.refreshToken).jwtClaimsSet
        val sessao = idSessao(original.refreshToken)

        assertTrue(emissor().isValidAccessToken(novo.accessToken))
        assertTrue(emissor().isValidRefreshToken(novo.refreshToken))
        assertEquals(conta.toString(), claims.subject)
        assertEquals(sessao.toString(), claims.getStringClaim("sid"))
        assertEquals(fim, claims.expirationTime.toInstant())
        assertNotEquals(idToken(original.refreshToken), idToken(novo.refreshToken))
        assertEquals(idToken(novo.refreshToken), tokenAtivo(sessao))
        assertEquals(1L, consumidos(sessao))
        assertEquals(fim, instante(sessao, "expires_at"))
    }

    /** A validação do perfil e da assinatura precede a classificação de expiração. */
    @Test
    fun recusaRefreshInvalidoAntesDaExpiracao() {
        val original = abrirSessao(validade = agora.minusSeconds(1))
        val partes = original.refreshToken.split(".")
        val inicioAssinatura = if (partes[2].startsWith("A")) "B" else "A"
        val adulterado = "${partes[0]}.${partes[1]}.$inicioAssinatura${partes[2].drop(1)}"
        val acessoValido = abrirSessao().accessToken

        for (token in listOf("malformado", acessoValido, adulterado)) {
            assertEquals(RefreshResult.Invalid, renovacao().refresh(token))
        }
        val sessao = idSessao(original.refreshToken)
        assertEquals(idToken(original.refreshToken), tokenAtivo(sessao))
        assertEquals(0L, consumidos(sessao))
        assertNull(instante(sessao, "revoked_at"))
    }

    /** Recusa vínculos incompatíveis mesmo se a assinatura e o prazo forem válidos. */
    @Test
    fun recusaVinculoIncompativel() {
        val original = abrirSessao().refreshToken
        val sessao = idSessao(original)
        val token = idToken(original)
        val incompatibilidades = listOf(
            Triple(outraConta, sessao, token),
            Triple(conta, UUID.randomUUID(), token),
            Triple(conta, sessao, UUID.randomUUID()),
        )

        for ((titular, sessaoDeclarada, tokenDeclarado) in incompatibilidades) {
            val refresh = emissor().emitir(titular, sessaoDeclarada, tokenDeclarado, emptySet(), inicio, fim)
            assertEquals(RefreshResult.Invalid, renovacao().refresh(refresh.refreshToken))
        }
        assertEquals(token, tokenAtivo(sessao))
        assertEquals(0L, consumidos(sessao))
        assertNull(instante(sessao, "revoked_at"))
    }

    /** O instante exato do prazo do JWT ou da sessão produz Expired antes da revogação. */
    @Test
    fun expiraNoLimiteDoJwtOuDaSessao() {
        val venceAgora = abrirSessao(validade = agora).refreshToken
        val venceComSessao = abrirSessao().refreshToken
        // Emite um JWT ainda dentro do prazo para isolar a expiração do registro da sessão.
        val jwtMaisNovo = emissor().emitir(
            conta, idSessao(venceComSessao), idToken(venceComSessao), emptySet(), agora, fim.plusSeconds(60),
        ).refreshToken
        sessoes.revokeAll(conta, inicio.plusSeconds(1))

        assertEquals(RefreshResult.Expired, renovacao().refresh(venceAgora))
        assertEquals(RefreshResult.Expired, renovacao(fim).refresh(jwtMaisNovo))
    }

    /** Avança o relógio com a renovação bloqueada no PostgreSQL e verifica que nada foi consumido. */
    @Test
    fun expiraEnquantoAguardaBloqueioDaConta() {
        val original = abrirSessao().refreshToken
        val sessao = idSessao(original)
        val tempo = AtomicReference(fim.minusSeconds(1))
        val relogio = mock(Clock::class.java)
        `when`(relogio.instant()).thenAnswer { tempo.get() }
        val servico = RefreshService(contas, sessoes, emissor(), relogio)

        val resultado = Executors.newSingleThreadExecutor().use { executor ->
            val chamada = checkNotNull(TransactionTemplate(transacoes).execute {
                val bloqueador = banco.sql("select pg_backend_pid()").query(Int::class.javaObjectType).single()
                banco.sql("select id from accounts where id = :id for update")
                    .param("id", conta).query(UUID::class.java).single()
                val pendente = executor.submit<RefreshResult> { servico.refresh(original) }
                aguardarBloqueio(bloqueador)
                tempo.set(fim)
                pendente
            })
            chamada.get(10, SECONDS)
        }

        assertEquals(RefreshResult.Expired, resultado)
        assertEquals(idToken(original), tokenAtivo(sessao))
        assertEquals(0L, consumidos(sessao))
        assertNull(instante(sessao, "revoked_at"))
        assertEquals(fim, instante(sessao, "expires_at"))
    }

    /** Confirma que outra conexão está efetivamente à espera da transação [bloqueadora]. */
    private fun aguardarBloqueio(bloqueadora: Int) {
        val limite = System.nanoTime() + SECONDS.toNanos(10)
        while (System.nanoTime() < limite) {
            val emEspera = banco.sql(
                "select exists (select 1 from pg_stat_activity where :pid = any(pg_blocking_pids(pid)))",
            ).param("pid", bloqueadora).query(Boolean::class.javaObjectType).single()
            if (emEspera) return
            Thread.sleep(10)
        }
        error("A renovação não aguardou o bloqueio da conta.")
    }

    /** Uma sessão revogada preserva seu instante de revogação mesmo com um refresh consumido. */
    @Test
    fun revogacaoTemPrecedenciaSobreConsumo() {
        val original = abrirSessao().refreshToken
        val sessao = idSessao(original)
        val ativo = UUID.randomUUID()
        sessoes.rotate(conta, sessao, idToken(original), ativo, inicio.plusSeconds(1))
        val novo = emissor().emitir(conta, sessao, ativo, emptySet(), inicio, fim).refreshToken
        val revogadaEm = inicio.plusSeconds(2)
        sessoes.revokeAll(conta, revogadaEm)

        assertEquals(RefreshResult.SessionRevoked, renovacao().refresh(original))
        assertEquals(RefreshResult.SessionRevoked, renovacao().refresh(novo))
        assertEquals(revogadaEm, instante(sessao, "revoked_at"))
    }

    /** A reutilização revoga a sessão afetada e permite que outra sessão continue. */
    @Test
    fun reutilizacaoRevogaSomenteASessaoAfetada() {
        val original = abrirSessao().refreshToken
        val outraSessao = abrirSessao().refreshToken
        val servico = renovacao()
        val novo = assertIs<RefreshResult.Renewed>(servico.refresh(original))

        assertEquals(RefreshResult.Reused, servico.refresh(original))
        assertEquals(agora, instante(idSessao(original), "revoked_at"))
        assertEquals(RefreshResult.SessionRevoked, servico.refresh(novo.refreshToken))
        assertIs<RefreshResult.Renewed>(servico.refresh(outraSessao))
    }

    /** Duas chamadas concorrentes têm um vencedor e a reutilização revoga o refresh emitido. */
    @Test
    fun concorrenciaAceitaApenasUmaRenovacao() {
        val original = abrirSessao().refreshToken
        val servico = renovacao()
        val prontas = CountDownLatch(2)
        val largada = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val chamadas = List(2) {
                executor.submit<RefreshResult> {
                    prontas.countDown()
                    check(largada.await(10, SECONDS))
                    servico.refresh(original)
                }
            }
            assertTrue(prontas.await(10, SECONDS))
            largada.countDown()
            val resultados = chamadas.map { it.get(10, SECONDS) }
            val sucesso = resultados.filterIsInstance<RefreshResult.Renewed>().single()

            assertEquals(1, resultados.count { it == RefreshResult.Reused })
            assertEquals(agora, instante(idSessao(original), "revoked_at"))
            assertEquals(RefreshResult.SessionRevoked, servico.refresh(sucesso.refreshToken))
        } finally {
            executor.shutdownNow()
        }
    }

    /** Logout global e repetido preserva as sessões de outra conta e permite nova sessão. */
    @Test
    fun logoutRevogaTodasAsSessoesDaConta() {
        val primeira = abrirSessao()
        val segunda = abrirSessao()
        val externa = abrirSessao(outraConta)
        val logout = LogoutService(sessoes, relogio(agora))
        val renovacao = renovacao()

        assertEquals(Unit, logout.logout(conta))
        assertEquals(Unit, LogoutService(sessoes, relogio(agora.plusSeconds(1))).logout(conta))
        for (par in listOf(primeira, segunda)) {
            assertEquals(agora, instante(idSessao(par.refreshToken), "revoked_at"))
            assertEquals(RefreshResult.SessionRevoked, renovacao.refresh(par.refreshToken))
            assertTrue(emissor().isValidAccessToken(par.accessToken))
        }
        assertIs<RefreshResult.Renewed>(renovacao.refresh(externa.refreshToken))
        val posterior = abrirSessao(criacao = agora.plusSeconds(2))
        assertIs<RefreshResult.Renewed>(renovacao(agora.plusSeconds(3)).refresh(posterior.refreshToken))
    }

    /** A conta sem sessões ativas recebe a mesma confirmação de logout. */
    @Test
    fun logoutSemSessoesRetornaUnit() {
        assertEquals(Unit, LogoutService(sessoes, relogio(agora)).logout(conta))
    }

    /** Força falha na atualização da sessão após o registro do consumo para verificar o rollback. */
    @Test
    fun falhaNaRenovacaoReverteConsumo() {
        val original = abrirSessao().refreshToken
        val sessao = idSessao(original)
        val token = idToken(original)

        comRestricao("id <> '$sessao' or active_refresh_token_id = '$token'") {
            assertFailsWith<DataIntegrityViolationException> { renovacao().refresh(original) }
            assertEquals(token, tokenAtivo(sessao))
            assertEquals(0L, consumidos(sessao))
        }
    }

    /** Força falha na revogação de uma sessão e verifica que nenhuma é revogada. */
    @Test
    fun falhaNoLogoutReverteRevogacao() {
        val primeira = idSessao(abrirSessao().refreshToken)
        val segunda = idSessao(abrirSessao().refreshToken)

        comRestricao("id <> '$segunda' or revoked_at is null") {
            assertFailsWith<DataIntegrityViolationException> {
                LogoutService(sessoes, relogio(agora)).logout(conta)
            }
            assertNull(instante(primeira, "revoked_at"))
            assertNull(instante(segunda, "revoked_at"))
        }
    }

    /** Persiste a sessão de [titular] e permite controlar a validade do JWT separadamente. */
    private fun abrirSessao(
        titular: UUID = conta,
        criacao: Instant = inicio,
        validade: Instant = criacao.plusSeconds(12 * 60 * 60L),
    ): LoginResult.Authenticated {
        val sessao = UUID.randomUUID()
        val token = UUID.randomUUID()
        sessoes.create(titular, sessao, token, criacao)
        return emissor().emitir(titular, sessao, token, setOf("common_user"), criacao, validade)
    }

    /** Instancia o caso de uso com o mesmo instante de validação e rotação. */
    private fun renovacao(agora: Instant = this.agora) =
        RefreshService(contas, sessoes, emissor(agora), relogio(agora))

    /** Configura o emissor e validador com material exclusivo dos testes. */
    private fun emissor(agora: Instant = this.agora) =
        TokenService(relogio(agora), "https://auth.exemplo.test", "chave-de-teste", chave)

    /** Fixa [agora] em UTC para verificar os limites sem depender do relógio do sistema. */
    private fun relogio(agora: Instant): Clock = Clock.fixed(agora, ZoneOffset.UTC)

    /** Lê o identificador de sessão de um JWT emitido pelo próprio teste. */
    private fun idSessao(jwt: String): UUID =
        UUID.fromString(SignedJWT.parse(jwt).jwtClaimsSet.getStringClaim("sid"))

    /** Lê o identificador de refresh de um JWT emitido pelo próprio teste. */
    private fun idToken(jwt: String): UUID = UUID.fromString(SignedJWT.parse(jwt).jwtClaimsSet.jwtid)

    /** Consulta o identificador ativo persistido da sessão. */
    private fun tokenAtivo(sessao: UUID): UUID =
        banco.sql("select active_refresh_token_id from sessions where id = :id")
            .param("id", sessao).query(UUID::class.java).single()

    /** Conta os tokens consumidos persistidos para a sessão. */
    private fun consumidos(sessao: UUID): Long =
        banco.sql("select count(*) from consumed_refresh_tokens where session_id = :id")
            .param("id", sessao).query(Long::class.javaObjectType).single()

    /** Lê o instante na [coluna] interna escolhida pelo teste, que pode conter nulo. */
    private fun instante(sessao: UUID, coluna: String): Instant? =
        banco.sql("select $coluna from sessions where id = :id")
            .param("id", sessao).query { linha, _ ->
                linha.getObject(1, OffsetDateTime::class.java)?.toInstant()
            }.list().single()

    /** Instala uma restrição de teste e a remove mesmo se o cenário falhar. */
    private fun comRestricao(condicao: String, executar: () -> Unit) {
        val nome = "sessao_falha_" + conta.toString().replace("-", "")
        banco.sql("alter table sessions add constraint $nome check ($condicao)").update()
        try {
            executar()
        } finally {
            banco.sql("alter table sessions drop constraint $nome").update()
        }
    }

    /** Par de chaves efêmero compartilhado entre os cenários da suíte. */
    private companion object {
        val chave = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    }
}
