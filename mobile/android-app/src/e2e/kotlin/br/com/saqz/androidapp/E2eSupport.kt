package br.com.saqz.androidapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import java.net.HttpURLConnection
import java.net.URL

/** Real launcher + production composition. No setContent, fake gateway or auth override. */
internal abstract class InstalledE2e(private val scenarioName: String) {
    protected val ui = createAndroidComposeRule<MainActivity>()
    private val environment = TestRule { base, _ ->
        object : org.junit.runners.model.Statement() {
            override fun evaluate() {
                check(BuildConfig.APPLICATION_ID == "app.saqz.e2e")
                check(BuildConfig.FIREBASE_USE_EMULATOR && BuildConfig.FIREBASE_PROJECT_ID == "saqz-local")
                check(BuildConfig.API_BASE_URL == "http://10.0.2.2:18080")
                assertNull("E2E must use production composition", MainActivityComposition.factoryOverride)
                base.evaluate()
            }
        }
    }

    @get:Rule
    val rules: TestRule = RuleChain.outerRule(environment).around(SignedOutAccessRule()).around(ui)

    private val fixture by lazy {
        InstrumentationRegistry.getInstrumentation().context.assets.open("e2e-fixture.json")
            .bufferedReader().use { JSONObject(it.readText()) }
    }
    protected val data: JSONObject get() = fixture.getJSONObject("scenarios").getJSONObject(scenarioName)
    protected val group: String get() = data.getString("group")
    protected val secondGroup: String get() = data.getString("secondGroup")
    protected fun actor(role: String) = data.getJSONObject(role)
    /** Avulsos que completam as 4 vagas mínimas (DEB-019) nos cenários de presença. */
    protected fun fillerIds(): Set<String> = data.getJSONArray("fillers").let { list ->
        (0 until list.length()).map { list.getJSONObject(it).getString("id") }.toSet()
    }
    protected val auth get() = AndroidFirebaseBootstrap.initialize(InstrumentationRegistry.getInstrumentation().targetContext)

    protected fun waitTag(tag: String) {
        try {
            ui.waitUntil(20_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().size == 1 }
        } catch (failure: ComposeTimeoutException) {
            // Mostra o que havia na tela: sem isso, o timeout não diz se faltou carga, rolagem ou outra tela.
            ui.onRoot(useUnmergedTree = true).printToLog("E2eFailure[$tag]")
            throw failure
        }
    }

    protected fun waitText(text: String) {
        // A message still in the editable draft is not evidence that it was sent.
        val displayedText = hasText(text) and !hasSetTextAction() and !hasAnyAncestor(hasSetTextAction())
        try {
            ui.waitUntil(20_000) { ui.onAllNodes(displayedText).fetchSemanticsNodes().size == 1 }
        } catch (failure: ComposeTimeoutException) {
            ui.onRoot(useUnmergedTree = true).printToLog("E2eFailure")
            throw failure
        }
    }

    protected fun click(tag: String, scroll: Boolean = false) {
        waitTag(tag)
        val node = ui.onNodeWithTag(tag)
        if (scroll) node.performScrollTo()
        // Text replacement can precede collection/recomposition of the enabled state.
        waitEnabled(tag)
        node.assertIsDisplayed().assertIsEnabled().performClick()
    }

    /** Como [click], mas só rola quando há rolagem: serve para conteúdo e para rodapé fixo. */
    protected fun tap(tag: String) {
        waitTag(tag)
        waitEnabled(tag)
        val node = ui.onNodeWithTag(tag)
        try {
            node.performScrollTo()
        } catch (_: AssertionError) {
            // Rodapé ou barra fixa: não há pai rolável.
        }
        node.assertIsDisplayed().performClick()
    }

    /** Toca na opção [label] do segmentado (ou grupo de escolhas) com a tag [tag]. */
    protected fun selectOption(tag: String, label: String) {
        val matcher = hasText(label) and isSelectable() and hasAnyAncestor(hasTestTag(tag))
        ui.waitUntil(20_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        val node = ui.onNode(matcher)
        try {
            node.performScrollTo()
        } catch (_: AssertionError) {
            // Fora de lista rolável.
        }
        node.performClick()
    }

    protected fun waitEnabled(tag: String) {
        ui.waitUntil(20_000) { ui.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().size == 1 }
        ui.onNodeWithTag(tag).assertIsEnabled()
    }

    protected fun input(tag: String, text: String, scroll: Boolean = true) {
        waitTag(tag)
        if (scroll) ui.onNodeWithTag(tag).performScrollTo()
        ui.onNode(
            hasSetTextAction() and (hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))),
            useUnmergedTree = true,
        ).performTextReplacement(text)
    }

    protected fun login(role: String, password: String = fixture.getString("password")) {
        enterCredentials(role, password)
        waitTag("saqz-shell-content")
        assertEquals(actor(role).getString("uid"), auth.currentUser?.uid)
    }

    protected fun enterCredentials(role: String, password: String) {
        input("login-email", actor(role).getString("email"))
        input("login-password", password)
        click("login-submit", scroll = true)
    }

    protected fun tab(label: String) {
        waitTag("saqz-shell-content")
        ui.onNode(hasText(label) and isSelectable()).assertIsDisplayed().performClick()
    }

    protected fun groups() = tab("Grupos")

    protected fun openGroup(id: String = group) {
        groups()
        listCard(id)
        click("group-list-group-$id")
        waitTag("group-details")
    }

    /**
     * Espera o cartão do grupo na aba Grupos. Os cartões são altos e a grade só compõe o que aparece: rola até a linha
     * de título do cartão (tag `group-list-group-<id>`) antes de esperar a tag.
     */
    protected fun listCard(id: String) {
        val tag = "group-list-group-$id"
        ui.waitUntil(20_000) {
            ui.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() ||
                ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        if (ui.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().size == 1) {
            ui.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
        }
        waitTag(tag)
    }

    protected fun back() {
        ui.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    /**
     * Depois da resposta de presença a folha "Quer saber quando tem jogo?" pode subir sobre a tela do
     * grupo; é ela que fica na frente do "Voltar": o primeiro toque a fecha, o segundo sai da tela.
     * Ela só aparece com o pedido de aviso ainda não feito e fora dos 3 dias depois de um "Agora não",
     * e essa memória é do aparelho (sobrevive entre cenários), então fecha só se subiu.
     */
    protected fun dismissNotificationPrompt() {
        val shown = try {
            ui.waitUntil(5_000) { ui.onAllNodesWithTag("notification-prompt-not-now").fetchSemanticsNodes().isNotEmpty() }
            true
        } catch (_: ComposeTimeoutException) {
            false
        }
        if (!shown) return
        click("notification-prompt-not-now")
        ui.waitUntil(20_000) { ui.onAllNodesWithTag("notification-prompt").fetchSemanticsNodes().isEmpty() }
    }

    /** Volta até a aba do shell (o editor pode deixar mais de uma tela empilhada sobre o grupo). */
    protected fun backToShell(max: Int = 4) {
        repeat(max) {
            if (ui.onAllNodesWithTag("saqz-shell-content").fetchSemanticsNodes().isNotEmpty() &&
                ui.onAllNodesWithTag("group-details").fetchSemanticsNodes().isEmpty() &&
                ui.onAllNodesWithTag("game-detail").fetchSemanticsNodes().isEmpty()
            ) return
            back()
        }
    }

    protected fun logout() {
        tab("Perfil")
        click("own-profile-sign-out", scroll = true)
        click("profile-exit-logout")
        waitTag("login-submit")
        assertNull(auth.currentUser)
        ui.onNodeWithTag("saqz-shell-content").assertDoesNotExist()
    }

    protected fun api(role: String, path: String, method: String = "GET", body: JSONObject? = null, status: Int = 200, headers: Map<String, String> = emptyMap()): JSONObject {
        val identity = http(
            "http://10.0.2.2:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-saqz-local-api-key",
            "POST", JSONObject().put("email", actor(role).getString("email"))
                .put("password", fixture.getString("password")).put("returnSecureToken", true),
        )
        return http("${BuildConfig.API_BASE_URL}$path", method, body, identity.getString("idToken"), status, headers)
    }

    /** Como [api], mas devolve o corpo cru (listas JSON na raiz). */
    protected fun apiRaw(role: String, path: String, status: Int = 200): String {
        val identity = http(
            "http://10.0.2.2:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-saqz-local-api-key",
            "POST", JSONObject().put("email", actor(role).getString("email"))
                .put("password", fixture.getString("password")).put("returnSecureToken", true),
        )
        return httpText("${BuildConfig.API_BASE_URL}$path", "GET", null, identity.getString("idToken"), status)
    }

    /**
     * Print da tela inteira em `/data/local/tmp/saqz-e2e-shots/<cenário>/<NN>-<passo>.png`, numerado na ordem de
     * execução do cenário; o runner limpa a pasta antes e a puxa no fim. Chame depois que a tela parou (texto ou tag
     * esperados), nunca no meio de animação.
     */
    protected fun shot(step: String) {
        ui.waitForIdle()
        // Deixa a última animação curta (folha, troca de aba) assentar antes do quadro.
        Thread.sleep(400)
        val number = synchronized(shotCounters) { (shotCounters[scenarioName] ?: 0).plus(1).also { shotCounters[scenarioName] = it } }
        val dir = "/data/local/tmp/saqz-e2e-shots/$scenarioName"
        shell("mkdir -p $dir")
        shell("screencap -p $dir/${number.toString().padStart(2, '0')}-$step.png")
    }

    /** Lê a saída até o fim: só assim o comando terminou (e o arquivo do print está completo). */
    protected fun shell(command: String): String {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes().decodeToString() }
    }

    /** Espera um texto que contém [text] (a tela usa espaço fino/inseparável em "R$ 20"). */
    protected fun waitContains(text: String, count: Int = 1) {
        val matcher = hasText(text, substring = true) and !hasSetTextAction()
        try {
            ui.waitUntil(20_000) { ui.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size >= count }
        } catch (failure: ComposeTimeoutException) {
            ui.onRoot(useUnmergedTree = true).printToLog("E2eFailure[$text]")
            throw failure
        }
    }

    /**
     * A resposta registrada no cartão do próximo jogo do grupo: o selo "Você vai ⌄" / "Não vou ⌄" ao lado de "Próximo
     * jogo" (tag `group-game-response-change`), que é também o "Alterar". Com a resposta salva os botões Vou/Não vou
     * somem do rodapé.
     */
    protected fun waitAnswer(text: String) {
        val answer = hasTestTag("group-game-response-change") and hasText(text)
        try {
            ui.waitUntil(20_000) {
                ui.onAllNodes(answer).fetchSemanticsNodes().size == 1 &&
                    ui.onAllNodesWithTag("group-game-response-going").fetchSemanticsNodes().isEmpty() &&
                    ui.onAllNodesWithTag("group-game-response-not-going").fetchSemanticsNodes().isEmpty()
            }
        } catch (failure: ComposeTimeoutException) {
            ui.onRoot(useUnmergedTree = true).printToLog("E2eFailure[answer:$text]")
            throw failure
        }
        ui.onNode(answer).performScrollTo().assertIsDisplayed()
    }

    protected fun waitGone(tag: String) {
        ui.waitUntil(20_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty() }
    }

    /** Jogo publicado pelo dono (precondição pela API): `date` AAAA-MM-DD e `time` HH:MM em São Paulo, 6 vagas. */
    protected fun publishGame(date: String, time: String, fee: Long?, venue: String): String {
        val starts = java.time.LocalDate.parse(date).atTime(java.time.LocalTime.parse(time))
            .atZone(java.time.ZoneId.of("America/Sao_Paulo")).toInstant()
        val body = JSONObject().put("requestId", java.util.UUID.randomUUID().toString()).put("title", venue)
            .put("venue", JSONObject().put("name", venue).put("address", "Rua Teste 100"))
            .put("localDate", date).put("localTime", time).put("zoneId", "America/Sao_Paulo")
            .put("startsAt", starts.toString()).put("durationMinutes", 90).put("capacity", 6)
            .put("confirmationDeadline", starts.minusSeconds(7200).toString())
        fee?.let { body.put("gameFeeCents", it).put("useDefaultGameFee", false) }
        val created = api("owner", "/api/groups/$group/games", "POST", body, status = 201)
        val id = created.getString("id")
        api("owner", "/api/groups/$group/games/$id/publish", "POST", headers = mapOf("If-Match" to "\"${created.getLong("version")}\""))
        return id
    }

    protected fun membershipIds(role: String): Set<String> {
        val memberships = api(role, "/api/session", "PUT").getJSONArray("memberships")
        return (0 until memberships.length()).map { memberships.getJSONObject(it).getString("groupId") }.toSet()
    }
}

private val shotCounters = mutableMapOf<String, Int>()

/** "R$ 20,00" com o espaço inseparável que a formatação do app usa. */
internal fun brl(text: String) = "R$\u00A0$text"

/** Independent HTTP oracle: validates persisted server state, never invokes app gateways. */
private fun http(url: String, method: String, body: JSONObject?, token: String? = null, status: Int = 200, headers: Map<String, String> = emptyMap()): JSONObject =
    httpText(url, method, body, token, status, headers).let { if (it.isBlank()) JSONObject() else JSONObject(it) }

private fun httpText(url: String, method: String, body: JSONObject?, token: String? = null, status: Int = 200, headers: Map<String, String> = emptyMap()): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = method
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Content-Type", "application/json")
        token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        body?.let {
            connection.doOutput = true
            connection.outputStream.use { stream -> stream.write(it.toString().toByteArray()) }
        }
        assertEquals("$method ${URL(url).path}", status, connection.responseCode)
        val stream = if (status < 400) connection.inputStream else connection.errorStream
        return stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    } finally {
        connection.disconnect()
    }
}
