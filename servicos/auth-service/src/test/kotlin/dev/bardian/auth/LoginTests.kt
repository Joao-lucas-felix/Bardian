/** Especificação do login interno, da sessão persistida e dos perfis JWT. */
package dev.bardian.auth

import dev.bardian.auth.models.AccountRepository
import dev.bardian.auth.repositories.AccountPersistence
import dev.bardian.auth.repositories.SessionPersistence
import dev.bardian.auth.services.LoginResult
import dev.bardian.auth.services.LoginService
import dev.bardian.auth.services.RegistrationCommand
import dev.bardian.auth.services.RegistrationResult
import dev.bardian.auth.services.RegistrationService
import dev.bardian.auth.services.TokenService
import java.nio.charset.StandardCharsets.UTF_8
import java.security.KeyPairGenerator
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import tools.jackson.databind.node.ObjectNode

/** Usa PostgreSQL real, um relógio fixo e uma chave RSA efêmera exclusiva da suíte. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BARDIAN_TEST_PERSISTENCE", matches = "true")
class LoginTests(
    @Autowired private val cadastro: RegistrationService,
    @Autowired private val contas: AccountRepository,
    @Autowired private val credenciais: AccountPersistence,
    @Autowired private val sessoes: SessionPersistence,
    @Autowired private val codificador: PasswordEncoder,
    @Autowired private val banco: JdbcClient,
) {
    private val email = "Pessoa-${UUID.randomUUID()}@exemplo.test"
    private val senha = " uma frase de cafe\u0301 musical "
    private val agora = Instant.parse("2026-12-29T12:00:00Z")
    private val relogio = Clock.fixed(agora, ZoneOffset.UTC)
    private val json = JsonMapper.builder().build()
    private val tokens = TokenService(relogio, "https://auth.exemplo.test", "chave-de-teste", chave)
    private val login = LoginService(contas, credenciais, sessoes, codificador, tokens, relogio)

    /** Remove a conta isolada do cenário e suas sessões dependentes. */
    @AfterEach
    fun limparConta() {
        banco.sql("delete from accounts where email = :email").param("email", email).update()
    }

    /** Email em outra caixa e senha Unicode equivalente criam sessão para a conta cadastrada. */
    @Test
    fun autenticaComEmailEmOutraCaixaESenhaEmNfc() {
        val contaId = cadastrarConta()
        val resultado = assertIs<LoginResult.Authenticated>(
            login.login(email.uppercase(Locale.ROOT), " uma frase de café musical "),
        )

        assertTrue(tokens.isValidAccessToken(resultado.accessToken))
        assertTrue(tokens.isValidRefreshToken(resultado.refreshToken))
        assertEquals(contaId.toString(), parteJson(resultado.accessToken, 1).path("sub").asText())
        assertEquals(1L, quantidadeDeSessoes(contaId))
    }

    /** Senha incorreta e email desconhecido retornam a mesma rejeição e não criam sessão. */
    @Test
    fun rejeitaCredenciaisInvalidasComOMesmoResultado() {
        val contaId = cadastrarConta()

        assertEquals(LoginResult.InvalidCredentials, login.login(email, " senha diferente "))
        assertEquals(LoginResult.InvalidCredentials, login.login("ausente-$email", senha))
        assertEquals(0L, quantidadeDeSessoes(contaId))
    }

    /** Força um conflito na inserção da sessão e exige que o login propague o erro de gravação. */
    @Test
    fun falhaAoGravarSessaoSemEntregarTokens() {
        val contaId = cadastrarConta()
        // A restrição temporária afeta apenas a conta deste cenário.
        val restricao = "login_falha_" + contaId.toString().replace("-", "")
        banco.sql("alter table sessions add constraint $restricao check (account_id <> '$contaId')").update()
        try {
            assertFailsWith<DataIntegrityViolationException> { login.login(email, senha) }
            assertEquals(0L, quantidadeDeSessoes(contaId))
        } finally {
            banco.sql("alter table sessions drop constraint $restricao").update()
        }
    }

    /** Confere os perfis, os prazos e o vínculo do refresh com a sessão persistida. */
    @Test
    fun emitePerfisComPrazosEIdentificadoresAprovados() {
        val contaId = cadastrarConta()
        val par = autenticar()
        val access = parteJson(par.accessToken, 1)
        val refresh = parteJson(par.refreshToken, 1)
        val sessaoId = UUID.fromString(refresh.path("sid").asText())
        val fimDaSessao = agora.plusSeconds(12 * 60 * 60)

        for ((jwt, tipo) in listOf(par.accessToken to "bardian-access+jwt", par.refreshToken to "bardian-refresh+jwt")) {
            val cabecalho = parteJson(jwt, 0)
            assertEquals(tipo, cabecalho.path("typ").asText())
            assertEquals("RS256", cabecalho.path("alg").asText())
            assertEquals("chave-de-teste", cabecalho.path("kid").asText())
        }
        for (claims in listOf(access, refresh)) {
            assertEquals("https://auth.exemplo.test", claims.path("iss").asText())
            assertEquals(contaId.toString(), claims.path("sub").asText())
            assertEquals(sessaoId.toString(), claims.path("sid").asText())
            assertEquals(agora.epochSecond, claims.path("iat").asLong())
        }
        assertEquals(listOf("bardian-auth-api"), audiencias(access))
        assertEquals(listOf("bardian-auth-refresh"), audiencias(refresh))
        assertEquals(agora.plusSeconds(15 * 60).epochSecond, access.path("exp").asLong())
        assertEquals(fimDaSessao.epochSecond, refresh.path("exp").asLong())
        assertEquals(listOf("common_user"), textosDoArray(access.path("roles")))
        assertFalse(refresh.has("roles"))
        val refreshId = UUID.fromString(refresh.path("jti").asText())
        assertNotEquals(UUID.fromString(access.path("jti").asText()), refreshId)

        banco.sql("select active_refresh_token_id, expires_at from sessions where id = :id and account_id = :conta")
            .param("id", sessaoId).param("conta", contaId)
            .query { linha, _ ->
                assertEquals(refreshId, linha.getObject("active_refresh_token_id", UUID::class.java))
                assertEquals(fimDaSessao, linha.getObject("expires_at", OffsetDateTime::class.java).toInstant())
            }.single()
    }

    /** Cada token válido em seu próprio perfil é recusado pelo validador do outro perfil. */
    @Test
    fun recusaATrocaEntreAccessERefresh() {
        cadastrarConta()
        val par = autenticar()

        assertTrue(tokens.isValidAccessToken(par.accessToken))
        assertTrue(tokens.isValidRefreshToken(par.refreshToken))
        assertFalse(tokens.isValidAccessToken(par.refreshToken))
        assertFalse(tokens.isValidRefreshToken(par.accessToken))
    }

    /** Alterar a role sem assinar novamente invalida um access token originalmente válido. */
    @Test
    fun recusaElevacaoDeRoleNoPayloadComAssinaturaOriginal() {
        cadastrarConta()
        val access = autenticar().accessToken
        assertTrue(tokens.isValidAccessToken(access))
        val (cabecalho, _, assinatura) = access.split(".")
        val claims = assertIs<ObjectNode>(parteJson(access, 1))
        assertEquals(listOf("common_user"), textosDoArray(claims.path("roles")))
        claims.putArray("roles").add("admin")
        val payloadAlterado = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(claims.toString().toByteArray(UTF_8))

        assertFalse(tokens.isValidAccessToken("$cabecalho.$payloadAlterado.$assinatura"))
    }

    /** T1. A troca de email confirmada depois da busca inicial impede criar sessão com o endereço anterior. */
    @Test
    fun rejeitaEmailAlteradoAntesDoBloqueioDoLogin() {
        val id = cadastrarConta()
        val novoEmail = "alterado-$email"
        try {
            val resultado = loginComMudancaConcorrente {
                banco.sql("update accounts set email = :novo where id = :id")
                    .param("novo", novoEmail).param("id", id).update()
            }

            assertEquals(LoginResult.InvalidCredentials, resultado)
            assertEquals(0L, quantidadeDeSessoes(id))
            assertIs<LoginResult.Authenticated>(login.login(novoEmail, senha))
        } finally {
            banco.sql("update accounts set email = :anterior where id = :id")
                .param("anterior", email).param("id", id).update()
        }
    }

    /** T1. A credencial e as roles lidas após a busca inicial precisam refletir o estado confirmado. */
    @Test
    fun consultaSenhaERolesVigentesDepoisDaBuscaInicial() {
        val id = cadastrarConta()
        val novaSenha = " uma nova frase musical "
        val hash = checkNotNull(codificador.encode(novaSenha))
        val resultado = loginComMudancaConcorrente {
            banco.sql("update password_credentials set password_hash = :hash where account_id = :id")
                .param("hash", hash).param("id", id).update()
        }
        assertEquals(LoginResult.InvalidCredentials, resultado)
        assertEquals(0L, quantidadeDeSessoes(id))

        val promovido = assertIs<LoginResult.Authenticated>(
            loginComMudancaConcorrente(novaSenha) { credenciais.addRole(id, "admin") },
        )
        assertEquals(setOf("admin", "common_user"), textosDoArray(parteJson(promovido.accessToken, 1).path("roles")).toSet())
    }

    /** Pausa a busca inicial após ler o banco e deixa outra operação confirmar antes do bloqueio. */
    private fun loginComMudancaConcorrente(
        senhaInformada: String = senha,
        mudar: () -> Unit,
    ): LoginResult {
        val leu = CountDownLatch(1)
        val liberar = CountDownLatch(1)
        val primeiraBusca = AtomicBoolean(true)
        val buscaControlada = object : AccountRepository by contas {
            /** Intercepta a primeira busca por email sem alterar seu resultado. */
            override fun findByEmail(email: String) = contas.findByEmail(email).also {
                if (primeiraBusca.getAndSet(false)) {
                    leu.countDown()
                    check(liberar.await(10, TimeUnit.SECONDS))
                }
            }
        }
        val controlado = LoginService(buscaControlada, credenciais, sessoes, codificador, tokens, relogio)
        return Executors.newSingleThreadExecutor().use { executor ->
            val chamada = executor.submit<LoginResult> { controlado.login(email, senhaInformada) }
            try {
                check(leu.await(10, TimeUnit.SECONDS))
                mudar()
            } finally {
                liberar.countDown()
            }
            chamada.get(15, TimeUnit.SECONDS)
        }
    }

    /** Cadastra os dados isolados e devolve o UUID confirmado. */
    private fun cadastrarConta(): UUID = assertIs<RegistrationResult.Registered>(
        cadastro.register(RegistrationCommand(email, "musico", senha)),
    ).accountId

    /** Autentica a conta do cenário e devolve o par de tokens emitido. */
    private fun autenticar(): LoginResult.Authenticated =
        assertIs<LoginResult.Authenticated>(login.login(email, senha))

    /** Conta as sessões registradas para a conta indicada. */
    private fun quantidadeDeSessoes(contaId: UUID): Long =
        banco.sql("select count(*) from sessions where account_id = :id")
            .param("id", contaId).query(Long::class.javaObjectType).single()

    /** Decodifica uma parte JSON para inspeção no teste, sem validar o JWT. */
    private fun parteJson(jwt: String, indice: Int): JsonNode =
        json.readTree(Base64.getUrlDecoder().decode(jwt.split(".")[indice]))

    /** Lê a audiência na forma de texto ou lista permitida pelo JWT. */
    private fun audiencias(claims: JsonNode): List<String> {
        val aud = claims.path("aud")
        return if (aud.isArray) textosDoArray(aud) else listOf(aud.asText())
    }

    /** Lê os elementos textuais de uma claim com formato de array JSON. */
    private fun textosDoArray(array: JsonNode): List<String> {
        assertTrue(array.isArray)
        return List(array.size()) { indice -> array.path(indice).asText() }
    }

    /** Material de assinatura gerado uma única vez para os cenários. */
    private companion object {
        val chave = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    }
}
