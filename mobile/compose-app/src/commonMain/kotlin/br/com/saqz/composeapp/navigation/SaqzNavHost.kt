package br.com.saqz.composeapp.navigation

import br.com.saqz.composeapp.shell.SaqzShellGroupsTab
import br.com.saqz.composeapp.shell.SaqzShellHomeTab
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.saqz.receivables.presentation.ReceivablesCoordinator
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import br.com.saqz.access.navigation.AccessRoute
import br.com.saqz.access.presentation.SessionAccessState
import br.com.saqz.access.presentation.SessionIntent
import br.com.saqz.access.presentation.accountVerified
import br.com.saqz.access.presentation.register.RegisterInviteContext
import br.com.saqz.access.ui.AccountSuspendedMailto
import br.com.saqz.access.ui.AccountSuspendedScreen
import br.com.saqz.access.ui.BootstrapAccessScreen
import br.com.saqz.access.ui.AppOnboardingRoot
import br.com.saqz.access.ui.ForgotPasswordRoot
import br.com.saqz.access.ui.IdentityCompletionRoot
import br.com.saqz.access.ui.LoginRoot
import br.com.saqz.access.ui.NewPasswordRoot
import br.com.saqz.access.ui.PasswordChangedScreen
import br.com.saqz.access.ui.RegisterRoot
import br.com.saqz.access.ui.ResetCodeRoot
import br.com.saqz.composeapp.shell.EmailVerificationBanner
import br.com.saqz.composeapp.shell.SaqzAppShell
import br.com.saqz.core.common.analytics.SaqzAnalytics
import br.com.saqz.core.common.analytics.analyticsName
import br.com.saqz.designsystem.SaqzSpinner
import br.com.saqz.designsystem.theme.SaqzTheme
import br.com.saqz.domain.SaqzResult
import br.com.saqz.groups.domain.membership.InviteRedeemStatus
import br.com.saqz.groups.domain.membership.InviteError
import br.com.saqz.groups.invite.GroupInviteCoordinator
import br.com.saqz.groups.invite.GroupInviteEffect
import br.com.saqz.groups.presentation.details.GroupDetailsEffect
import br.com.saqz.groups.presentation.navigation.InviteLandingRouteError
import br.com.saqz.groups.presentation.navigation.FinanceRoute
import br.com.saqz.groups.presentation.navigation.GroupsRoute
import br.com.saqz.groups.presentation.positionpicker.PositionPickerOrigin
import br.com.saqz.groups.presentation.membereditor.MemberEditorRoot
import br.com.saqz.groups.presentation.newentry.NewEntryPrefill
import br.com.saqz.groups.presentation.newentry.NewEntryEffect
import br.com.saqz.groups.presentation.newentry.NewEntryRoot
import br.com.saqz.groups.presentation.monthlygeneration.MonthlyGenerationRoot
import br.com.saqz.groups.presentation.setup.GroupSetupMode
import br.com.saqz.groups.presentation.reports.ReportsRoot
import br.com.saqz.groups.presentation.statement.StatementEffect
import br.com.saqz.groups.presentation.statement.StatementRoot
import br.com.saqz.groups.presentation.ui.athleteregistration.AthleteRegistrationRoot
import br.com.saqz.groups.presentation.ui.details.GroupDetailsRoot
import br.com.saqz.groups.presentation.ui.finance.overview.FinanceOverviewRoot
import br.com.saqz.groups.presentation.ui.finance.groupcash.GroupCashboxRoot
import br.com.saqz.groups.presentation.ui.finance.review.UnchargedGamesRoot
import br.com.saqz.groups.presentation.ui.finance.review.UnchargedReviewRoot
import br.com.saqz.groups.presentation.ui.finance.settlement.GameSettlementRoot
import br.com.saqz.groups.presentation.ui.gameeditor.GameEditorRoot
import br.com.saqz.groups.presentation.ui.gamedetail.GameDetailRoot
import br.com.saqz.groups.presentation.ui.home.HomeOwnChargesBannerRoot
import br.com.saqz.groups.presentation.ui.home.HomeRoot
import br.com.saqz.groups.presentation.memberprofile.MemberProfileRoot
import br.com.saqz.groups.presentation.monthlypayments.OwnMonthlyPaymentsRoot
import br.com.saqz.groups.presentation.ui.invite.GroupInviteRoot
import br.com.saqz.groups.presentation.ui.invite.InviteLandingRoot
import br.com.saqz.groups.presentation.ui.invite.InvitePreviewMessageRoot
import br.com.saqz.groups.presentation.ui.invite.InviteQrRoot
import br.com.saqz.groups.presentation.ui.list.GroupListRoot
import br.com.saqz.groups.presentation.ui.LocalOpenSubscriptionPlans
import br.com.saqz.groups.presentation.ui.members.GroupMembersRoot
import br.com.saqz.groups.presentation.ui.schedule.GroupScheduleRoot
import br.com.saqz.groups.presentation.ui.setup.GroupSetupRoot
import br.com.saqz.groups.presentation.whatsappbinding.WhatsAppBindingRoot
import br.com.saqz.profile.presentation.edit.ui.EditProfileRoot
import br.com.saqz.profile.presentation.exit.ProfileExitRoot
import br.com.saqz.profile.presentation.navigation.ProfileRoute
import br.com.saqz.profile.presentation.own.ui.OwnProfileRoot
import br.com.saqz.subscriptions.presentation.navigation.SubscriptionsRoute
import br.com.saqz.groups.presentation.ui.monthlyinvite.MonthlyInviteRoot
import br.com.saqz.subscriptions.presentation.ui.changeplan.ChangePlanRoot
import kotlinx.coroutines.launch
import br.com.saqz.subscriptions.presentation.ui.myplan.MyPlanRoot
import br.com.saqz.receivables.presentation.ReceiptFinanceHomeRoute
import br.com.saqz.receivables.presentation.ReceiptFinanceHomeRoot
import br.com.saqz.receivables.presentation.FinancialManagementRoute
import br.com.saqz.receivables.presentation.FinancialManagementRoot
import br.com.saqz.receivables.presentation.ReceiptWalletRoute
import br.com.saqz.receivables.presentation.ReceiptWalletRoot
import br.com.saqz.receivables.presentation.FinancialOnboardingRoute
import br.com.saqz.receivables.presentation.FinancialOnboardingRoot
import br.com.saqz.groups.port.GroupLinkEvent
import br.com.saqz.receivables.domain.MemberAutopayStatus
import br.com.saqz.receivables.presentation.AthleteChargesRoot
import br.com.saqz.receivables.presentation.CashboxReceivablesCard
import br.com.saqz.receivables.presentation.FeePreviewLine
import br.com.saqz.receivables.presentation.GroupReceivingSection
import br.com.saqz.receivables.presentation.GroupValuesReceivables
import br.com.saqz.receivables.presentation.rememberGroupReceivingActive
import br.com.saqz.receivables.presentation.rememberMemberAutopay
import br.com.saqz.groups.presentation.members.MemberAutopayUi
import br.com.saqz.groups.presentation.ui.setup.GroupSetupReceivables
import br.com.saqz.receivables.presentation.AthleteChargesRoute
import br.com.saqz.receivables.presentation.AutopayRoot
import br.com.saqz.receivables.presentation.AutopayRoute
import br.com.saqz.receivables.presentation.FeePolicyRoot
import br.com.saqz.receivables.presentation.FirstReviewRoot
import br.com.saqz.receivables.presentation.FirstReviewRoute
import br.com.saqz.receivables.presentation.FeePolicyRoute
import br.com.saqz.receivables.presentation.PaymentReviewRoot
import br.com.saqz.receivables.presentation.PaymentReviewRoute
import br.com.saqz.receivables.presentation.PaymentRoot
import br.com.saqz.receivables.presentation.ReceivablePaymentRoute
import br.com.saqz.receivables.presentation.SettleLinkRoot
import br.com.saqz.receivables.presentation.SettleLinkRoute
import br.com.saqz.receivables.presentation.ReceiptConfigurationRoot
import br.com.saqz.receivables.presentation.ReceiptConfigurationRoute
import org.koin.compose.koinInject

// Legacy observable contract carried over from the product host: exactly one active
// destination host in the tree (rotation/recreation tests count this tag).
internal const val SaqzDestinationHostTag = "authenticated-access-destination"

/**
 * The single Navigation3 [NavDisplay] over the acesso→shell→grupos back stack. The access
 * screens and the group screens are feature-owned Roots (each resolves its own ViewModel
 * through Koin); the only app-owned destination is the shell.
 *
 * O stack tem profundidade dos dois lados da sessão, e por motivos diferentes:
 *
 * - **acima da base**, as rotas de grupo e de perfil empilham sobre o shell. Quem empilha são
 *   as lambdas que cada `Root` recebe — navegação entre features é callback (AGENTS.md §6),
 *   e o `Root` não conhece `NavDisplay`;
 * - **no lado deslogado**, as seis telas do fluxo 1 que a pessoa alcança clicando (1b a 1h)
 *   empilham sobre o login (VUL-84).
 *
 * [reconcileAccessStack] deriva a **base** do stack do estado de sessão autoritativo, e é
 * onde as duas profundidades se conciliam: ele nunca reescreve o que a pessoa empilhou por
 * cima de uma base correta. O voltar desfaz.
 *
 * As rotas do fluxo 1 ainda são andaimes: um `Text` com o nome da rota e os links para as
 * próximas. Os sete tickets de tela da onda 5 trocam cada `AccessSkeleton` pelo seu Root,
 * uma linha por ticket.
 */
@Composable
internal fun SaqzNavHost(
    state: AccessUiState,
    onIntent: (AccessIntent) -> Unit,
    backStack: NavBackStack<NavKey> = rememberSerializable(
        serializer = saqzAccessBackStackSerializer,
        configuration = saqzLocalNavConfiguration,
    ) { defaultAccessBackStack() },
    modifier: Modifier = Modifier,
    catalogEnabled: Boolean = false,
    initialGroupId: String? = null,
    openWebCheckout: ((() -> Unit) -> Unit)? = null,
) {
    // A primeira passagem depois de uma recriação do host não é transição de sessão: o
    // `LaunchedEffect` roda de novo com o mesmo `SignedOut` de sempre, e canonicalizar ali
    // jogaria fora o stack que acabou de ser restaurado — girar o aparelho no meio do 1b, ou
    // voltar do app de e-mail durante o 1e, devolveria a pessoa ao login.
    val restoring = remember { booleanArrayOf(true) }
    // Os contadores vivem **fora** do `NavDisplay`: um lançamento salvo empurra o número para
    // telas que estão paradas no fundo da pilha, e quem estiver lá recarrega quando voltar.
    // Por isso eles sobrevivem ao pop das entradas, à rotação e à morte de processo — e por
    // isso nenhum Root pode ler `> 0` como "recarregue" (VUL-205): depois do primeiro
    // lançamento da sessão o número nunca mais volta a zero, e uma entrada **nova** nasceria
    // somando o `Retry` ao `init { load() }` da ViewModel recém-construída.
    //
    // O que cada Root guarda é o valor de quando a ViewModel dele nasceu, em `rememberSaveable`
    // — é o que empata com o ciclo de vida do `ViewModelStore` da entrada, porque os dois
    // decorators abaixo morrem juntos no mesmo `onPop`: `removeState` joga fora o estado
    // salvo e `clearViewModelStoreOwnerForKey` limpa o store. Com `remember` puro a referência
    // se perderia enquanto a entrada está no fundo da pilha (o `SaveableStateProvider` só
    // guarda o que é saveable), e aí a recarga que o lançamento pediu nunca aconteceria.
    //
    // ponytail: sobra o encontro de morte de processo com contador já incrementado — o estado
    // salvo volta e o store não, então a primeira reentrada naquela tela carrega duas vezes.
    // Se incomodar, a referência passa a viver no `SavedStateHandle` da própria ViewModel.
    var profileRefreshVersion by rememberSaveable { mutableIntStateOf(0) }
    // Entrar num grupo por link muda a Início (some o "Seu grupo em 1 minuto"): recarrega ao voltar.
    var homeRefreshVersion by rememberSaveable { mutableIntStateOf(0) }
    var scheduleRefreshVersion by rememberSaveable { mutableIntStateOf(0) }
    var groupDetailsRefreshVersion by rememberSaveable { mutableIntStateOf(0) }
    // Grupo cujo detalhe deve confirmar "Jogo marcado." na volta do editor; some ao ser mostrado,
    // então sair e voltar ao detalhe não repete o aviso.
    var gameCreatedToastGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var groupCashboxRefreshVersion by rememberSaveable { mutableIntStateOf(0) }
    var statementRefreshVersion by rememberSaveable { mutableIntStateOf(0) }
    var settlementRefreshVersion by rememberSaveable { mutableIntStateOf(0) }
    var myPlanRefreshVersion by rememberSaveable { mutableIntStateOf(0) }
    val inviteCopy = rememberSaveable(saver = InviteCopy.Saver) { InviteCopy() }
    var pendingInviteCode by inviteCopy::code
    var inviteContext by inviteCopy::context
    var coordinatorAuthenticated by remember { mutableStateOf(false) }
    // Os dois já ouvem desde a abertura (SaqzKoinBootstrap): o link chega antes da primeira tela.
    // Aqui só garante quem compõe sem o bootstrap; parar fica com o grafo, não com a tela.
    val attendanceLinks = koinInject<br.com.saqz.composeapp.notifications.AttendanceLinkInbox>()
    val attendanceLink by attendanceLinks.pending.collectAsStateWithLifecycle()
    LaunchedEffect(attendanceLinks) { attendanceLinks.start() }
    val notificationOpen = koinInject<br.com.saqz.composeapp.notifications.NotificationOpenInbox>()
    val notificationOpenPending by notificationOpen.pending.collectAsStateWithLifecycle()
    LaunchedEffect(notificationOpen) { notificationOpen.start() }
    val inviteCoordinator = koinInject<GroupInviteCoordinator>()
    val inviteRedeeming by inviteCoordinator.redeeming.collectAsStateWithLifecycle()
    val receiptsCoordinator = koinInject<ReceivablesCoordinator>()
    val receipts = receiptsCoordinator.state.collectAsStateWithLifecycle().value
    // Recebimento pelo app (FIN-011): o lado do atleta não depende da disponibilidade (que é por pessoa e, no piloto,
    // só libera gestores). Quem decide é o grupo: `receivablesActive` no grupo e na Início, e o `active` do `/me`.
    val payCharges: (String, String) -> Unit = { groupId, groupName -> backStack.add(AthleteChargesRoute(groupId, groupName)) }
    // Botão da hora do acerto (FIN-013): espera a sessão; o servidor resolve o código e o `/me` diz se dá para pagar.
    val settleLinks = koinInject<br.com.saqz.composeapp.receivables.SettleLinkInbox>()
    val settleCode by settleLinks.pending.collectAsStateWithLifecycle()
    LaunchedEffect(settleLinks) { settleLinks.start() }
    LaunchedEffect(settleCode, state.session) {
        val code = settleCode ?: return@LaunchedEffect
        if (state.session !is SessionAccessState.Ready) return@LaunchedEffect
        backStack.add(SettleLinkRoute(code))
        settleLinks.consume()
    }
    val planAnalytics = koinInject<br.com.saqz.composeapp.analytics.PlanAnalytics>()
    val storeCheckout = koinInject<br.com.saqz.composeapp.subscriptiongate.StoreCheckout>()
    val groupLimitResolver = koinInject<br.com.saqz.subscriptions.presentation.limit.GroupLimitResolver>()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // O servidor decide se o WhatsApp existe; o app só pergunta ao entrar na sessão.
    val whatsAppAvailability = koinInject<br.com.saqz.groups.presentation.whatsappbinding.WhatsAppAvailability>()
    val whatsAppEnabled by whatsAppAvailability.enabled.collectAsStateWithLifecycle()
    val sessionReady = state.session is SessionAccessState.Ready
    LaunchedEffect(whatsAppAvailability, sessionReady) {
        if (sessionReady) whatsAppAvailability.refresh()
    }
    // Convite pendente sendo tratado, ou ainda na tela do convite: o shell fica só no carregando.
    val inviteHandoffActive = isInviteHandoffPending(
        sessionReady = sessionReady,
        hasPendingInvite = pendingInviteCode != null,
        coordinatorAuthenticated = coordinatorAuthenticated,
        redeeming = inviteRedeeming,
    )
    var inviteHeld by remember { mutableStateOf(false) }
    var inviteHoldExpired by remember { mutableStateOf(false) }
    val signedOutNow = state.session is SessionAccessState.SignedOut
    // iPhone: o link que a página copiou antes de abrir a loja. O adapter lê uma vez por instalação.
    val clipboardLink = koinInject<br.com.saqz.access.domain.port.ClipboardLinkPort>()
    LaunchedEffect(signedOutNow) {
        if (shouldReadClipboardLink(signedOutNow, pendingInviteCode != null, attendanceLink != null)) clipboardLink.readOnce()
    }
    LaunchedEffect(inviteHandoffActive, sessionReady, signedOutNow, backStack.lastOrNull()) {
        inviteHeld = nextInviteHold(
            held = inviteHeld,
            active = inviteHandoffActive,
            sessionReady = sessionReady,
            signedOut = signedOutNow,
            topIsInviteScreen = isInviteScreen(backStack.lastOrNull()),
        )
    }
    // Saída garantida: nunca prende a pessoa no carregando.
    LaunchedEffect(inviteHandoffActive || inviteHeld) {
        if (inviteHandoffActive || inviteHeld) {
            kotlinx.coroutines.delay(INVITE_HANDOFF_TIMEOUT_MILLIS)
            inviteHoldExpired = true
            inviteHeld = false
        } else {
            inviteHoldExpired = false
        }
    }
    // Uma linha para as ~45 rotas: rota nova entra sozinha. Só o nome da classe, nunca os campos.
    val topRoute = backStack.lastOrNull()
    // Depois da autenticação, o botão do onboarding abre o grupo uma única vez.
    var pendingGroup by rememberSaveable { mutableStateOf(initialGroupId) }
    LaunchedEffect(sessionReady, topRoute, pendingGroup) {
        val groupId = pendingGroup ?: return@LaunchedEffect
        if (sessionReady && topRoute is SaqzShellDestination) {
            pendingGroup = null
            backStack.add(GroupsRoute.Details(groupId))
        }
    }
    val launchStack = backStack.filter { it.isAvailableAtLaunch() }.ifEmpty { listOf(AccessRoute.Starting) }
    LaunchedEffect(backStack.toList()) { backStack.removeAll { !it.isAvailableAtLaunch() } }
    // Voltar de qualquer tela (botão do app, gesto ou tecla do sistema) deixa Início e grupo com dado
    // velho por baixo, e nem todo caminho de volta tinha o seu contador. Qualquer volta pede a recarga
    // por baixo das duas: elas são silenciosas (sem esqueleto) e a ViewModel ignora o pedido repetido.
    var lastStackSize by remember { mutableIntStateOf(backStack.size) }
    LaunchedEffect(backStack.size) {
        if (backStack.size < lastStackSize) {
            homeRefreshVersion++
            groupDetailsRefreshVersion++
        }
        lastStackSize = backStack.size
    }
    LaunchedEffect(topRoute) {
        if (topRoute == null) return@LaunchedEffect
        SaqzAnalytics.screen(analyticsName(topRoute))
        // Evento próprio, além do screen_view: meta de A/B no Firebase é nome de evento.
        if (topRoute is SubscriptionRequired || topRoute is SubscriptionLimitReached || topRoute is SubscribeForAccess) {
            val origin = backStack.getOrNull(backStack.lastIndex - 1)?.let(::analyticsName) ?: "none"
            SaqzAnalytics.event("paywall_shown", "origin" to origin)
        }
    }
    LaunchedEffect(inviteCoordinator) {
        if (pendingInviteCode == null) {
            // This must run before the session gate as well: a signed-out relaunch needs the
            // preview to reach RegisterRoot when the user chooses the registration path.
            pendingInviteCode = inviteCoordinator.readPendingInviteCode()
        }
    }
    // Sair da conta apaga o convite guardado e a cópia daqui (o login não pode seguir mostrando
    // "Entrando no <grupo>" do convite anterior). Só a transição para SignedOut conta: Ready →
    // Bootstrapping acontece sem logout e não pode perder o convite.
    LaunchedEffect(state.session) {
        inviteCopy.onSessionChanged(state.session, inviteCoordinator)
    }
    LaunchedEffect(state.session, state.appOnboarding) {
        SaqzAnalytics.setUser((state.session as? SessionAccessState.Ready)?.session?.user?.id)
        reconcileAccessStack(backStack, state.session, restoring = restoring[0])
        reconcileAppOnboardingStack(backStack, state.session, state.appOnboarding)
        restoring[0] = false
        if (state.session is SessionAccessState.Ready && !coordinatorAuthenticated) {
            coordinatorAuthenticated = true
            inviteCoordinator.onAuthenticated()
            storeCheckout.sync?.onAuthenticated()
            planAnalytics.refresh()
        } else if (state.session !is SessionAccessState.Ready && coordinatorAuthenticated) {
            coordinatorAuthenticated = false
            inviteCoordinator.onSignedOut()
            storeCheckout.sync?.onSignedOut()
        }
    }
    // Renovação, Ask to Buy aprovado, pagamento pendente que caiu ou troca de plano feita na
    // loja: o backend já respondeu com a assinatura nova, então o plano e o acesso se atualizam.
    val currentOnIntent by androidx.compose.runtime.rememberUpdatedState(onIntent)
    LaunchedEffect(storeCheckout) {
        storeCheckout.sync?.deliveries?.collect {
            myPlanRefreshVersion++
            currentOnIntent(AccessIntent.Session(SessionIntent.RefreshAccess))
        }
    }
    LaunchedEffect(attendanceLink, state.session) {
        val link = attendanceLink
        if (link != null && state.session is SessionAccessState.Ready) {
            if (backStack.none { it is GroupsRoute.AttendanceLink && it.code == link.code && it.decline == link.decline }) {
                backStack.add(GroupsRoute.AttendanceLink(link.code, decline = link.decline))
            }
            attendanceLinks.consume(link)
        }
    }
    LaunchedEffect(inviteCoordinator, state.session) {
        inviteCoordinator.effects.collect { effect ->
            when (effect) {
                is GroupInviteEffect.OpenInviteLanding -> {
                    pendingInviteCode = effect.code
                    if (state.session is SessionAccessState.Ready) {
                        backStack.add(GroupsRoute.InviteLanding(effect.code))
                    } else {
                        // The access roots already expose the login-to-register path. The
                        // coordinator keeps the invite in secure storage while it is used.
                        backStack.resetTo(AccessRoute.Login)
                    }
                }
                is GroupInviteEffect.NavigateToGroup -> when (effect.status) {
                    InviteRedeemStatus.JOINED -> {
                        inviteCopy.onRedeemed(effect.status)
                        // Uma navegação só: o cadastro de atleta abre primeiro, no lugar do que a pessoa
                        // já tenha aberto por cima da Início; a Início recarrega depois, por baixo.
                        backStack.openAthleteRegistrationAfterJoin(effect.groupId)
                        homeRefreshVersion++
                    }
                    InviteRedeemStatus.PENDING -> {
                        inviteCopy.onRedeemed(effect.status)
                        backStack.openRequestSentWithAthleteRegistration(effect.inviteCode, effect.groupId)
                    }
                }
                is GroupInviteEffect.RedeemFailed -> {
                    backStack.add(
                        GroupsRoute.InviteLanding(
                            code = effect.code,
                            redeemError = effect.error.toRouteError(),
                        ),
                    )
                }
                is GroupInviteEffect.PendingInviteStorageFailed -> {
                    backStack.add(pendingInviteStorageFailureRoute(effect.code, pendingInviteCode))
                }
            }
            inviteCoordinator.redeemHandled()
        }
    }
    // Link de presença guardado sem sessão vale como convite: login e cadastro mostram o grupo, como
    // no link de convite (o backend aceita o código de presença na prévia). Com sessão, quem cuida
    // dele é a rota AttendanceLink, que entra no grupo e confirma.
    val inviteGateway = koinInject<br.com.saqz.groups.domain.membership.InviteGateway>()
    val attendanceInviteCode = attendanceLink?.code?.takeIf { state.session !is SessionAccessState.Ready }
    LaunchedEffect(pendingInviteCode, attendanceInviteCode) {
        val preview = when {
            pendingInviteCode != null -> inviteCoordinator.previewPending()
            attendanceInviteCode != null -> inviteGateway.preview(br.com.saqz.groups.domain.membership.InviteCode(attendanceInviteCode))
            else -> {
                inviteContext = null
                return@LaunchedEffect
            }
        }
        inviteContext = when (preview) {
            is SaqzResult.Success -> RegisterInviteContext.preview(
                groupName = preview.value.groupName,
                inviterName = preview.value.inviterName,
                entryRequiresApproval = preview.value.entryRequiresApproval,
            )
            else -> RegisterInviteContext.Generic
        }
    }
    val onboardingCoordinator = koinInject<br.com.saqz.access.presentation.appaccess.AppOnboardingAuthCoordinator>()
    // O primeiro jogo do único grupo da conta tem um atalho para o convite.
    val isOnlyOwnedGroup: (String) -> Boolean = { groupId ->
        (state.session as? SessionAccessState.Ready)?.session?.isOnlyOwnedGroup(groupId) == true
    }
    val pop: () -> Unit = {
        if (backStack.lastOrNull() != AccessRoute.AppOnboarding) {
            backStack.removeLastOrNull()
        } else if (!state.appOnboarding.isNativeHandoffBusy()) {
            onboardingCoordinator.cancel()
            backStack.removeLastOrNull()
        }
    }
    // "Ver planos" dos diálogos de assinatura em Marcar jogo/Editar grupo e o toque nos avisos do teste e do
    // atraso: quem nunca assinou vai à mesma tela de Perfil → Meu plano → "Continuar com o Organizador"
    // (a loja do aparelho); quem já assina vai a Meu plano
    // (SubscriptionPlansNavigation.kt). Ao voltar, o plano e o acesso se atualizam.
    val subscriptionGateway = koinInject<br.com.saqz.subscriptions.domain.subscription.SubscriptionGateway>()
    var openingPlans by remember { mutableStateOf(false) }
    val checkoutReturn: () -> Unit = {
        myPlanRefreshVersion++
        groupDetailsRefreshVersion++
        homeRefreshVersion++
        onIntent(AccessIntent.Session(SessionIntent.RefreshAccess))
    }
    val openPlans: (PlansEntry) -> Unit = { entry ->
        // Toques repetidos (push, folha, central) enquanto a consulta roda abrem uma tela só.
        if (!openingPlans) {
            openingPlans = true
            scope.launch {
                val subscription = try {
                    subscriptionGateway.mySubscription()
                } finally {
                    openingPlans = false
                }
                if (openWebCheckout != null && subscription.needsCheckout()) {
                    openWebCheckout(checkoutReturn)
                } else {
                    backStack.openSubscriptionPlans(subscription, entry)
                }
            }
        }
    }
    val trialGateway = koinInject<br.com.saqz.subscriptions.domain.trial.TrialGateway>()
    val openSubscriptionPlans: () -> Unit = { openPlans(PlansEntry.Default) }
    suspend fun openTrialNotice(groupId: String?) {
        val trial = (trialGateway.ownerTrial() as? SaqzResult.Success)?.value
        when {
            trial == null || trial.scheduleActive -> backStack.add(SubscriptionsRoute.MyPlan)
            trial.status == br.com.saqz.subscriptions.domain.trial.TrialStatus.Active &&
                (trial.usage?.automaticGames ?: 0) < 2 -> {
                if (groupId != null) backStack.add(GroupsRoute.Details(groupId))
                else if (backStack.none { it is GroupsRoute.Notifications }) backStack.add(GroupsRoute.Notifications())
            }
            else -> openSubscriptionPlans()
        }
    }
    LaunchedEffect(notificationOpenPending, state.session) {
        val opened = notificationOpenPending ?: return@LaunchedEffect
        if (state.session is SessionAccessState.Ready) {
            val groupId = opened.groupId
            val gameId = opened.gameId
            // Push de jogo abre o jogo (onde se confirma); o do teste e do atraso abre os planos (ou Meu plano, para
            // quem já assina); os outros, a central.
            // "Vou" do push de jogo com posições: a tela de posição, que abre o jogo depois de confirmar (DEB-107).
            // Avisos do recebimento (canal PAYMENT): ver `paymentPushDestination`.
            val gameFeeNotice = gameFeeNoticeDestination(opened.eventKind, groupId)
            val teamFeedback = teamFeedbackDestination(opened.eventKind, groupId, opened.settleGameId ?: gameId)
            if (teamFeedback != null) {
                backStack.add(teamFeedback)
            } else if (gameFeeNotice != null) {
                backStack.add(gameFeeNotice)
            } else if (opened.channel == PAYMENT_CHANNEL && groupId != null) {
                backStack.add(paymentPushDestination(opened, groupId, state.session.administers(groupId)))
            } else if (groupId != null && gameId != null && opened.pickPosition) {
                backStack.add(GroupsRoute.PositionPicker(groupId, gameId, PositionPickerOrigin.Push.routeValue))
            } else if (groupId != null && gameId != null) backStack.add(GroupsRoute.GameDetail(groupId, gameId))
            else if (opened.channel == "TRIAL_ENDING") openTrialNotice(groupId)
            else if (backStack.none { it is GroupsRoute.Notifications }) backStack.add(GroupsRoute.Notifications())
            notificationOpen.consume()
        }
    }
    val shell = launchStack.firstOrNull() as? SaqzShellDestination
    val selectedTab = rememberSaveable(shell) { mutableStateOf(shell?.resolvedTab() ?: SaqzShellHomeTab) }
    val selectDashboardTab: (String) -> Unit = { tab ->
        if (sessionReady && shell != null) {
            selectedTab.value = tab
            while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        }
    }
    val navigation: @Composable () -> Unit = {
        NavDisplay(
            backStack = launchStack,
            // O `NavDisplay` só habilita o back quando há entrada anterior
            // (`isBackEnabled = scene.previousEntries.isNotEmpty()`, NavDisplay.kt:557 do
            // navigation3-ui 1.1.1), então isto nunca esvazia a base que o gate garante — é o
            // mesmo corpo do `onBack` padrão da própria biblioteca.
            onBack = pop,
            // VUL-204: sem isto o `LocalViewModelStoreOwner` de dentro de uma entrada é a
            // Activity, e toda ViewModel de `koinViewModel()` é singleton **de processo**.
            //
            // Os decorators, nesta ordem — `foldRight` deixa o **primeiro** como o mais
            // externo (DecoratedNavEntries.kt:224-229):
            //
            // - o fundo opaco envolve cada destino para o slide do iOS não vazar o shell.
            //   O `SaqzApp` só pinta atrás da pilha; no `AnimatedContent` as duas cenas
            //   estão uma sobre a outra, e a que entra oca deixa a barra deslocada ¼
            //   visível nos ~500 ms da transição;
            // - `entryDecorators` **substitui** a lista padrão do `navigation3-ui`, que é
            //   `listOf(rememberSaveableStateHolderNavEntryDecorator())` (NavDisplay.kt:259 e
            //   343 do 1.1.1). Omitir o saveable não custa só o `rememberSaveable` do app: sem
            //   ele não há `LocalSavedStateRegistryOwner` por entrada, e o
            //   `ViewModelStoreNavEntryDecorator` estoura no primeiro quadro ("The Lifecycle
            //   state is already beyond INITIALIZED"). **Quem provê esse owner é o Compose, não
            //   o navigation3**: o decorator só chama `SaveableStateProvider`/`removeState`, e
            //   é o `SaveableStateHolderImpl` do `compose runtime-saveable` que faz o
            //   `LocalSavedStateRegistryOwner provides registry` (SaveableStateHolder.kt:82-86
            //   do 1.11.2). O requisito é da versão do Compose: baixar `runtime-saveable`
            //   derruba o app com esse mesmo erro, com os decorators no lugar;
            // - saveable **antes** de ViewModel. Trocar os dois de lugar deixa o decorator de
            //   ViewModel lendo o owner de fora da entrada — o mesmo estouro. Os dois casos
            //   estão travados em `SaqzNavHostViewModelScopeTest`.
            entryDecorators = listOf(
                rememberSaqzOpaqueEntryDecorator(),
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                entry<AccessRoute.Starting>(metadata = OwnsNavigationInset) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(SaqzTheme.colors.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        SaqzSpinner()
                    }
                }
                entry<AccessRoute.Login>(metadata = OwnsNavigationInset) {
                    LoginRoot(
                        onCreateAccount = { backStack.add(AccessRoute.Register) },
                        onForgotPassword = { backStack.add(AccessRoute.ForgotPassword) },
                        inviteContext = inviteContext,
                    )
                }
                entry<AccessRoute.Register>(metadata = OwnsNavigationInset) {
                    // As duas saídas para a 1a são o mesmo desempilhar — a 1b só é alcançável
                    // por cima do login. O que muda entre elas ("Entrar?" do e-mail duplicado
                    // leva o e-mail junto) já aconteceu na ViewModel, no formulário que a 1a
                    // projeta. Cadastrar não empilha a 1c: vira sessão, e quem reage a sessão é
                    // o `reconcileAccessStack`.
                    RegisterRoot(
                        onBack = pop,
                        onOpenLogin = pop,
                        inviteContext = inviteContext,
                    )
                }
                entry<AccessRoute.IdentityCompletion>(metadata = OwnsNavigationInset) { IdentityCompletionRoot() }
                entry<AccessRoute.ForgotPassword>(metadata = OwnsNavigationInset) {
                    ForgotPasswordRoot(
                        onBack = pop,
                        onOpenResetCode = { email, codeLength -> backStack.add(AccessRoute.ResetCode(email, codeLength)) },
                    )
                }
                entry<AccessRoute.ResetCode>(metadata = OwnsNavigationInset) { route ->
                    ResetCodeRoot(
                        email = route.email,
                        codeLength = route.codeLength,
                        onBack = pop,
                        // "Lembrou a senha? Entrar ›" desiste da troca: o stack volta à base.
                        onSignIn = { backStack.abandonPasswordRecovery(state.session) },
                        onOpenNewPassword = { email, token ->
                            backStack.add(AccessRoute.NewPassword(email, token))
                        },
                    )
                }
                entry<AccessRoute.NewPassword>(metadata = OwnsNavigationInset) { route ->
                    NewPasswordRoot(
                        token = route.token,
                        onBack = pop,
                        onFinish = { backStack.completePasswordReset(state.session) },
                        // Ticket morto pede o código de novo, e o 1e é exatamente a entrada
                        // anterior — é para ela reaparecer intacta que a rota do 1g carrega o
                        // e-mail. Empilhar um `ResetCode` novo deixaria dois na pilha.
                        onRestartCode = pop,
                    )
                }
                entry<AccessRoute.PasswordChanged>(metadata = OwnsNavigationInset) {
                    // Quem chega aqui já teve o stack colapsado por [completePasswordReset]:
                    // a recuperação consumida saiu, e a base depende de a sessão estar viva.
                    PasswordChangedScreen(
                        onSignIn = { backStack.finishPasswordChanged(state.session) },
                        onBack = pop,
                    )
                }
                entry<AccessRoute.Bootstrap>(metadata = OwnsNavigationInset) {
                    BootstrapAccessScreen(
                        state = state.session,
                        onIntent = { onIntent(AccessIntent.Session(it)) },
                    )
                }
                entry<AccessRoute.Suspended>(metadata = OwnsNavigationInset) {
                    val uriHandler = LocalUriHandler.current
                    AccountSuspendedScreen(
                        onContact = { uriHandler.openUri(AccountSuspendedMailto) },
                        onLogout = { onIntent(AccessIntent.Session(SessionIntent.Logout)) },
                    )
                }
                entry<AccessRoute.AppOnboarding>(metadata = OwnsNavigationInset) {
                    AppOnboardingRoot(
                        session = state.session,
                        onClose = { backStack.removeAll { it == AccessRoute.AppOnboarding } },
                        onOpenLogin = { backStack.resetTo(AccessRoute.Login) },
                        onCreateGroup = {
                            backStack.removeAll { it == AccessRoute.AppOnboarding }
                            backStack.add(GroupsRoute.Create)
                        },
                    )
                }
                entry<SaqzShellDestination>(metadata = OwnsNavigationInset) { route ->
                    // Convite sendo tratado (ou tela do convite ainda aberta): a Início não é composta nem
                    // recebe toque, só o carregando, até a pessoa sair da tela do convite.
                    if (!inviteHoldExpired && (inviteHandoffActive || inviteHeld)) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(SaqzTheme.colors.background),
                            contentAlignment = Alignment.Center,
                        ) {
                            SaqzSpinner()
                        }
                        return@entry
                    }
                    SaqzAppShell(
                        catalogEnabled = catalogEnabled,
                        initialTab = route.resolvedTab(),
                        currentTab = selectedTab.value,
                        onSelectTab = { selectedTab.value = it },
                        financeTabVisible = state.session.isAccountOwner(),
                        financeTab = {
                            FinanceOverviewRoot(
                                onOpenGroup = { backStack.add(FinanceRoute.GroupCashbox(it)) },
                                onNewEntry = { groupId, out -> backStack.add(FinanceRoute.NewEntry(groupId, out = out)) },
                            )
                        },
                        homeTab = { onOpenGroups ->
                            HomeRoot(
                                trialProgress = { TrialCountdownHost(sessionReady, openSubscriptionPlans) },
                                refreshVersion = homeRefreshVersion,
                                onOpenGroup = { backStack.add(GroupsRoute.Details(it)) },
                                onRateMembers = { backStack.add(GroupsRoute.SkillCard(it, mode = "Sequence")) },
                                onOpenTeamDraw = { groupId, gameId -> backStack.add(GroupsRoute.TeamDraw(groupId, gameId)) },
                                onOpenGroups = onOpenGroups,
                                onOpenGame = { groupId, gameId ->
                                    backStack.add(GroupsRoute.GameDetail(groupId, gameId))
                                },
                                onPickPosition = { groupId, gameId ->
                                    backStack.add(GroupsRoute.PositionPicker(groupId, gameId, PositionPickerOrigin.Home.routeValue))
                                },
                                onOpenMembers = { backStack.add(GroupsRoute.Members(it)) },
                                onOpenCashbox = { backStack.add(FinanceRoute.GroupCashbox(it)) },
                                onOpenTeamFeedback = { groupId, gameId -> backStack.add(GroupsRoute.TeamFeedback(groupId, gameId)) },
                                onOpenGameSettlement = { groupId, gameId ->
                                    backStack.add(FinanceRoute.GameSettlement(groupId, gameId))
                                },
                                onOpenGameEditor = { backStack.add(GroupsRoute.GameEditor(it)) },
                                onOpenInvite = { backStack.add(GroupsRoute.Invite(it)) },
                                onOpenNotifications = { backStack.add(GroupsRoute.Notifications()) },
                                onCreateGroup = { backStack.add(GroupsRoute.Create) },
                                // Link colado na folha "Tenho um convite": mesmo caminho do deep link.
                                onAcceptInviteCode = inviteCoordinator::acceptInvite,
                                onPayCharges = payCharges,
                            )
                        },
                        profileTab = {
                            OwnProfileRoot(
                                onOpenEditor = { backStack.add(ProfileRoute.Edit) },
                                onOpenPasswordRecovery = { backStack.add(AccessRoute.ForgotPassword) },
                                onOpenAccountDeletion = { backStack.add(ProfileRoute.DeleteAccount) },
                                onSignOut = { backStack.add(ProfileRoute.Exit) },
                                onOpenMyPlan = { backStack.add(SubscriptionsRoute.MyPlan) },
                                onOpenAthleteProfile = { backStack.add(GroupsRoute.AthleteRegistration(it, fromProfile = true)) },
                                onOpenMonthlyPayments = { backStack.add(FinanceRoute.OwnMonthlyPayments) },
                                onOpenReceipts = if (state.session.canOpenReceipts(receipts)) {
                                    { backStack.add(ReceiptFinanceHomeRoute) }
                                } else null,
                                onOpenSettings = { backStack.add(GroupsRoute.Notifications(settings = true)) },
                                onOpenNotifications = { backStack.add(GroupsRoute.Notifications()) },
                                isPlanOwner = (state.session as? SessionAccessState.Ready)?.session?.planOwner == true,
                                refreshVersion = profileRefreshVersion,
                                // O shell já aplicou a status bar: sem isto o `SaqzTopAppBar`
                                // descia de novo e o título Perfil ficava um inset abaixo da faixa.
                                topBarWindowInsets = WindowInsets(),
                            )
                        },
                        banner = { onOpenHome ->
                            // Uma faixa por vez — duas seriam dois blocos escuros sobre o
                            // conteúdo —, e o desempate é por **estado da dívida**, não por
                            // ordem fixa (VUL-202):
                            //
                            // - **cobrança vencida ganha de tudo.** A ordem fixa "e-mail
                            //   primeiro" partia de que a faixa de e-mail acaba, e ela não
                            //   acaba: o VUL-76 tirou a trava do backend de propósito, então
                            //   quem nunca confirma entra e fica. Quem entrou por convite, não
                            //   abriu o e-mail e vive na aba Grupos passaria meses devendo sem
                            //   um sinal fora da Início — exatamente a aba que não visita;
                            // - **no prazo, o e-mail passa na frente.** Aí o argumento de
                            //   duração continua valendo, e a cobrança não se perde: a seção da
                            //   Home fica lá o tempo todo, e a faixa aparece assim que a
                            //   pendência vence ou o e-mail sai da frente.
                            //
                            // Quem decide é o `HomeOwnChargesBannerRoot`, porque `overdue` só
                            // existe no estado da Home; a faixa de e-mail entra lá como slot. O
                            // Root é montado sempre — inclusive com o e-mail na frente —, e é
                            // dele o recarregamento na volta ao app.
                            val ready = state.session as? SessionAccessState.Ready
                            // Dispensar a faixa de e-mail vale para **esta** sessão. O estado
                            // vive aqui, na composição do shell autenticado, então sair derruba
                            // junto e o próximo login lembra de novo — que é o ponto: o aviso
                            // não some para sempre, só sai da frente de quem já entendeu.
                            // `rememberSaveable` porque girar o aparelho não pode ressuscitá-lo.
                            var emailBannerDismissed by rememberSaveable { mutableStateOf(false) }
                            HomeOwnChargesBannerRoot(
                                onOpenHome = onOpenHome,
                                onPayCharges = payCharges,
                                emailBanner = if (ready != null && !ready.accountVerified && !emailBannerDismissed) {
                                    {
                                        EmailVerificationBanner(
                                            onRefresh = {
                                                onIntent(AccessIntent.Session(SessionIntent.RefreshEmailVerification))
                                                onIntent(AccessIntent.Session(SessionIntent.RefreshAccess))
                                            },
                                            onDismiss = { emailBannerDismissed = true },
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        },
                        groupsTab = {
                            // A aba Grupos é o 2n. `GroupsRoute.List` não vira `entry` porque
                            // seria um segundo host da mesma tela — e a barra do 10q fica sob
                            // a lista só enquanto o shell é quem a desenha.
                            GroupListRoot(
                                onOpenGroup = { backStack.add(GroupsRoute.Details(it)) },
                                onRateMembers = { backStack.add(GroupsRoute.SkillCard(it, mode = "Sequence")) },
                                onOpenTeamDraw = { groupId, gameId -> backStack.add(GroupsRoute.TeamDraw(groupId, gameId)) },
                                onCreateGame = { backStack.add(GroupsRoute.GameEditor(it)) },
                                // Com plano ativo com vaga de grupo o "+" de 2n atalha direto
                                // para o 2a (`GroupListEffect.OpenCreateGroup`); sem plano
                                // entitulador — ou limite atingido — ele abre o gate de assinatura;
                                // quando autorizado, o gate substitui a si mesmo pelo 2a.
                                onCreateGroup = { backStack.add(GroupsRoute.Create) },
                                onOpenPlans = {
                                    // Se foi o limite de grupos, a assinatura diz isso no topo da tela de planos.
                                    scope.launch {
                                        val limit = groupLimitResolver.resolve()
                                        if (limit != null) {
                                            backStack.add(
                                                SubscriptionLimitReached(limit.groupsUsed, limit.groupsLimit, limit.planName),
                                            )
                                        } else {
                                            // Quem já assina vai a Meu plano; quem nunca assinou compra e segue para a criação do grupo.
                                            openPlans(PlansEntry.GroupCreation)
                                        }
                                    }
                                },
                                isPlanOwner = (state.session as? SessionAccessState.Ready)?.session?.planOwner == true,
                                onAcceptInviteCode = inviteCoordinator::acceptInvite,
                                // "Vou" na folha do Confirmar em jogo com posições: a mesma tela da Início, que fecha ao confirmar.
                                onPickPosition = { groupId, gameId ->
                                    backStack.add(GroupsRoute.PositionPicker(groupId, gameId, PositionPickerOrigin.Home.routeValue))
                                },
                            )
                        },
                    )
                }
                entry<ProfileRoute.Edit> {
                    EditProfileRoot(
                        onSave = {
                            pop()
                            profileRefreshVersion++
                        },
                        onBack = pop,
                    )
                }
                entry<ProfileRoute.DeleteAccount> {
                    br.com.saqz.profile.presentation.deletion.AccountDeletionRoot(
                        onBack = pop, onDeletionComplete = { onIntent(AccessIntent.ConfirmLogout) },
                        notice = { br.com.saqz.composeapp.subscriptiongate.AppStoreDeletionNotice() },
                    )
                }
                entry<ProfileRoute.Exit> {
                    ProfileExitRoot(
                        onClose = pop,
                        onLogout = { onIntent(AccessIntent.ConfirmLogout) },
                    )
                }
                entry<ReceiptFinanceHomeRoute> {
                    ReceiptFinanceHomeRoot(onBack = pop, onWallet = { backStack.add(ReceiptWalletRoute) },
                        onRegistration = { backStack.add(FinancialOnboardingRoute) })
                }
                entry<FinancialOnboardingRoute> {
                    FinancialOnboardingRoot(onBack = { receiptsCoordinator.refresh(); profileRefreshVersion++; pop() },
                        onChange = { receiptsCoordinator.refresh(); profileRefreshVersion++ },
                        onOpenWallet = { backStack.add(ReceiptWalletRoute) },
                        onOpenManagement = { backStack.add(FinancialManagementRoute) })
                }
                entry<FinancialManagementRoute> {
                    FinancialManagementRoot(onBack = pop, onChange = {
                        receiptsCoordinator.refresh(); profileRefreshVersion++
                    })
                }
                entry<ReceiptWalletRoute> { ReceiptWalletRoot(onBack = pop) }
                entry<ReceiptConfigurationRoute> { route ->
                    ReceiptConfigurationRoot(route.groupId, onBack = pop,
                        onRegistration = { backStack.add(FinancialOnboardingRoute) })
                }
                // Recebimento pelo app v1 (DEB-141): atleta.
                entry<AthleteChargesRoute> { route ->
                    AthleteChargesRoot(route, onBack = pop,
                        onOpenPayment = { ids -> backStack.add(ReceivablePaymentRoute(route.groupId, route.groupName,
                            ids.joinToString(","))) },
                        onOpenAutopay = { backStack.add(AutopayRoute(route.groupId, route.groupName)) })
                }
                entry<ReceivablePaymentRoute> { route ->
                    PaymentRoot(route, onClose = { groupDetailsRefreshVersion++; homeRefreshVersion++; pop() },
                        onOpenAutopay = {
                            backStack.removeLastOrNull()
                            backStack.add(AutopayRoute(route.groupId, route.groupName))
                        })
                }
                entry<AutopayRoute> { route -> AutopayRoot(route, onBack = pop) }
                entry<FirstReviewRoute> { route ->
                    // Troca a si mesma pelo destino: voltar não reabre a busca.
                    FirstReviewRoot(route.groupId,
                        onOpenReview = { accountId, reviewId ->
                            backStack.removeLastOrNull()
                            backStack.add(PaymentReviewRoute(route.groupId, accountId, reviewId))
                        },
                        onOpenCashbox = {
                            backStack.removeLastOrNull()
                            backStack.add(FinanceRoute.GroupCashbox(route.groupId))
                        })
                }
                entry<SettleLinkRoute> { route ->
                    // O link some da pilha ao abrir o pagamento: voltar não reabre a consulta.
                    SettleLinkRoot(route.code, onBack = pop, onOpen = { target ->
                        backStack.removeLastOrNull()
                        backStack.add(ReceivablePaymentRoute(target.groupId, target.groupName.orEmpty(), gameId = target.gameId,
                            billingMonth = target.billingMonth))
                    })
                }
                // Recebimento pelo app v1: gestor.
                entry<FeePolicyRoute> { route ->
                    FeePolicyRoot(route, onBack = pop, onSave = pop)
                }
                entry<PaymentReviewRoute> { route ->
                    PaymentReviewRoot(route, onBack = pop, onResolve = { groupCashboxRefreshVersion++; pop() })
                }
                entry<FinanceRoute.GroupCashbox> { route ->
                    GroupCashboxRoot(
                        groupId = route.groupId,
                        onBack = pop,
                        onMutationSuccess = { groupDetailsRefreshVersion++ },
                        refreshVersion = groupCashboxRefreshVersion,
                        receivingInApp = receipts.configurationEntryAvailable && rememberGroupReceivingActive(route.groupId),
                        receivablesHeader = if (receipts.configurationEntryAvailable) {
                            {
                                CashboxReceivablesCard(route.groupId, onOpenWallet = { backStack.add(ReceiptWalletRoute) },
                                    onOpenReview = { accountId, reviewId ->
                                        backStack.add(PaymentReviewRoute(route.groupId, accountId, reviewId))
                                    })
                            }
                        } else null,
                        onOpenMonthlyGeneration = { backStack.add(FinanceRoute.MonthlyGeneration(it)) },
                        onOpenNewEntry = { groupId, out ->
                            backStack.add(FinanceRoute.NewEntry(groupId, out = out))
                        },
                        onOpenUnchargedReview = { groupId, gameId ->
                            backStack.add(FinanceRoute.UnchargedReview(groupId, gameId))
                        },
                        onOpenUnchargedGames = { groupId -> backStack.add(FinanceRoute.UnchargedGames(groupId)) },
                        onOpenGroupSettings = { groupId -> backStack.add(GroupsRoute.Edit(groupId)) },
                        onOpenStatement = { groupId ->
                            backStack.add(FinanceRoute.Statement(groupId))
                        },
                    )
                }
                entry<FinanceRoute.Statement> { route ->
                    StatementRoot(
                        groupId = route.groupId,
                        onBack = pop,
                        onEffect = { effect ->
                            when (effect) {
                                is StatementEffect.OpenNewEntry -> backStack.add(
                                    FinanceRoute.NewEntry(effect.groupId, out = effect.out),
                                )
                                is StatementEffect.OpenEditEntry -> backStack.add(
                                    FinanceRoute.NewEntry(effect.groupId, expenseId = effect.expenseId),
                                )
                                StatementEffect.Voided -> {
                                    groupCashboxRefreshVersion++
                                    settlementRefreshVersion++
                                    groupDetailsRefreshVersion++
                                }
                            }
                        },
                        refreshVersion = statementRefreshVersion,
                    )
                }
                // FIN-016: a revisão de quem jogou sem cobrança e a lista dos jogos da pendência do caixa.
                entry<FinanceRoute.UnchargedReview> { route ->
                    UnchargedReviewRoot(
                        groupId = route.groupId,
                        gameId = route.gameId,
                        onBack = pop,
                        onDone = {
                            pop()
                            groupCashboxRefreshVersion++
                            settlementRefreshVersion++
                            statementRefreshVersion++
                            groupDetailsRefreshVersion++
                        },
                    )
                }
                entry<FinanceRoute.UnchargedGames> { route ->
                    UnchargedGamesRoot(
                        groupId = route.groupId,
                        onBack = pop,
                        onOpenReview = { groupId, gameId -> backStack.add(FinanceRoute.UnchargedReview(groupId, gameId)) },
                        refreshVersion = groupCashboxRefreshVersion,
                    )
                }
                entry<FinanceRoute.Reports> { route ->
                    ReportsRoot(groupId = route.groupId, onBack = pop)
                }
                entry<FinanceRoute.NewEntry> { route ->
                    NewEntryRoot(
                        groupId = route.groupId,
                        onBack = pop,
                        prefill = route.prefill,
                        expenseId = route.expenseId,
                        out = route.out,
                        onEffect = { effect ->
                            when (effect) {
                                NewEntryEffect.Saved -> {
                                    pop()
                                    statementRefreshVersion++
                                    groupCashboxRefreshVersion++
                                    settlementRefreshVersion++
                                    groupDetailsRefreshVersion++
                                }
                            }
                        },
                    )
                }
                entry<FinanceRoute.MonthlyGeneration> { route ->
                    MonthlyGenerationRoot(
                        groupId = route.groupId,
                        onBack = pop,
                        onGenerationSuccess = {
                            pop()
                            groupCashboxRefreshVersion++
                            groupDetailsRefreshVersion++
                        },
                    )
                }
                entry<FinanceRoute.GameSettlement> { route ->
                    GameSettlementRoot(
                        groupId = route.groupId,
                        gameId = route.gameId,
                        onBack = pop,
                        onMutationSuccess = { groupDetailsRefreshVersion++ },
                        refreshVersion = settlementRefreshVersion,
                        onOpenNewEntry = { groupId, localDate ->
                            backStack.add(FinanceRoute.NewEntry(groupId, NewEntryPrefill.GameCourt(localDate)))
                        },
                        onOpenCashbox = { groupId -> backStack.add(FinanceRoute.GroupCashbox(groupId)) },
                        onOpenUnchargedReview = { groupId, gameId ->
                            backStack.add(FinanceRoute.UnchargedReview(groupId, gameId))
                        },
                    )
                }
                entry<SubscriptionsRoute.MyPlan> {
                    MyPlanRoot(
                        onBack = pop,
                        onOpenChangePlan = { backStack.add(SubscriptionsRoute.ChangePlan) },
                        // Trial vencido ou assinatura encerrada ("Assinar de novo"): a loja do aparelho pelo portão.
                        onOpenSubscribe = {
                            if (openWebCheckout != null) openWebCheckout(checkoutReturn)
                            else backStack.add(SubscribeForAccess)
                        },
                        refreshVersion = myPlanRefreshVersion,
                        onManageStoreSubscription = if (storeCheckout.canManageSubscriptions) {
                            { storeCheckout.manageSubscriptions { myPlanRefreshVersion++ } }
                        } else {
                            null
                        },
                        deviceStore = storeCheckout.deviceStore,
                        purchasesAvailable = openWebCheckout != null || storeCheckout.anyPurchaseAvailable,
                    )
                }
                entry<SubscriptionsRoute.ChangePlan> {
                    ChangePlanRoot(
                        onBack = {
                            myPlanRefreshVersion++
                            pop()
                        },
                    )
                }
                entry<SubscriptionRequired> {
                    SubscriptionRequiredDestination(
                        onBack = pop,
                        onAuthorizationSuccess = {
                            planAnalytics.purchased()
                            backStack.replaceSubscriptionRequiredWithGroupCreation()
                        },
                        onAccessAlreadyActive = { backStack.replaceSubscriptionRequiredWithGroupCreation() },
                    )
                }
                entry<SubscriptionLimitReached> { route ->
                    SubscriptionRequiredDestination(
                        onBack = pop,
                        onAuthorizationSuccess = {
                            planAnalytics.purchased()
                            backStack.replaceSubscriptionRequiredWithGroupCreation()
                        },
                        onAccessAlreadyActive = { backStack.replaceSubscriptionRequiredWithGroupCreation() },
                        groupLimit = route.toLimit(),
                    )
                }
                entry<SubscribeForAccess> {
                    SubscriptionRequiredDestination(
                        onBack = pop,
                        onAuthorizationSuccess = {
                            planAnalytics.purchased()
                            myPlanRefreshVersion++
                            groupDetailsRefreshVersion++
                            onIntent(AccessIntent.Session(SessionIntent.RefreshAccess))
                            backStack.returnFromAccessSubscription()
                        },
                        // Já tinha acesso ao abrir: nada foi comprado, então não há "purchase" a registrar.
                        onAccessAlreadyActive = {
                            myPlanRefreshVersion++
                            backStack.returnFromAccessSubscription()
                        },
                        viewModel = org.koin.compose.viewmodel.koinViewModel(
                            qualifier = br.com.saqz.composeapp.subscriptiongate.paidSubscriptionGateQualifier,
                        ),
                    )
                }
                entry<GroupsRoute.Create> {
                    br.com.saqz.subscriptions.presentation.trial.TrialEntryRoot(
                        onBack = pop,
                        onSubscribe = {
                            scope.launch {
                                // Limite de grupos: a explicação vem antes dos planos, por qualquer caminho.
                                val limit = groupLimitResolver.resolve()
                                if (limit != null) {
                                    backStack.add(
                                        SubscriptionLimitReached(limit.groupsUsed, limit.groupsLimit, limit.planName),
                                    )
                                } else {
                                    openPlans(PlansEntry.GroupCreation)
                                }
                            }
                        },
                        purchasesAvailable = openWebCheckout != null || storeCheckout.anyPurchaseAvailable,
                    ) {
                        GroupSetupDestination(
                            mode = GroupSetupMode.Create,
                            backStack = backStack,
                            showTrialOffer = false,
                            onGroupListChange = {
                                planAnalytics.refresh()
                                onIntent(AccessIntent.Session(SessionIntent.RefreshAccess))
                            },
                        )
                    }
                }
                entry<GroupsRoute.Edit> { route ->
                    GroupSetupDestination(
                        mode = GroupSetupMode.Edit(route.groupId, route.focusGameFee),
                        backStack = backStack,
                        receivables = if (receipts.configurationEntryAvailable) {
                            GroupSetupReceivables(
                                active = rememberGroupReceivingActive(route.groupId),
                                receiving = {
                                    GroupReceivingSection(route.groupId,
                                        onOpenFees = { accountId -> backStack.add(FeePolicyRoute(route.groupId, accountId)) },
                                        onOpenWallet = { backStack.add(ReceiptWalletRoute) },
                                        onOpenActivation = if (state.session.canOpenReceipts(receipts)) {
                                            { backStack.add(ReceiptConfigurationRoute(route.groupId)) }
                                        } else null)
                                },
                                values = {
                                    GroupValuesReceivables(route.groupId,
                                        onOpenFees = { accountId -> backStack.add(FeePolicyRoute(route.groupId, accountId)) })
                                },
                                feePreview = { cents -> FeePreviewLine(route.groupId, cents) },
                            )
                        } else null,
                        onOpenWhatsApp = if (whatsAppEnabled) {
                            { backStack.add(GroupsRoute.WhatsApp(route.groupId)) }
                        } else {
                            null
                        },
                        onGroupListChange = {
                            // Edit empilha sobre Details: a lista recarrega sozinha ao reaparecer; o
                            // detalhe ficava com foto e nome antigos porque a ViewModel sobrevive no
                            // fundo da pilha — o mesmo buraco do acerto (VUL-195).
                            groupDetailsRefreshVersion++
                        },
                    )
                }
                entry<GroupsRoute.WhatsApp> { route ->
                    WhatsAppBindingRoot(groupId = route.groupId, onBack = pop)
                }
                entry<GroupsRoute.Details> { route ->
                    GroupWorkspace(
                        authenticated = sessionReady && shell != null,
                        financeVisible = state.session.isAccountOwner(),
                        onSelect = selectDashboardTab,
                    ) {
                        GroupDetailsRoot(
                            groupId = route.groupId,
                            photoFailed = route.photoFailed,
                            onlyOwnedGroup = isOnlyOwnedGroup(route.groupId),
                            onBack = pop,
                            gameCreatedToast = gameCreatedToastGroupId == route.groupId,
                            onConsumeGameCreatedToast = { gameCreatedToastGroupId = null },
                            paymentsEnabled = true,
                            onEffect = { effect ->
                                if (effect is GroupDetailsEffect.OpenPayment) {
                                    backStack.add(AthleteChargesRoute(effect.groupId, effect.groupName))
                                } else if (effect is GroupDetailsEffect.Left) {
                                    onIntent(AccessIntent.Session(SessionIntent.MembershipRemoved(route.groupId)))
                                    profileRefreshVersion++
                                    backStack.resetTo(SaqzShellDestination.Groups)
                                } else if (effect is GroupDetailsEffect.OpenCreateGame) {
                                    // Só o primeiro grupo leva do jogo criado ao convite.
                                    backStack.add(
                                        GroupsRoute.GameEditor(
                                            effect.groupId,
                                            firstGame = effect.firstGame && isOnlyOwnedGroup(route.groupId),
                                        ),
                                    )
                                } else {
                                    backStack.onDetailsEffect(effect, pop)
                                }
                            },
                            refreshVersion = groupDetailsRefreshVersion,
                        )
                    }
                }
                entry<GroupsRoute.Invite> { route ->
                    GroupInviteRoot(
                        groupId = route.groupId,
                        gameCreated = route.gameCreated,
                        // Pedido aprovado muda "Esperando você" e a contagem da galera do detalhe.
                        onBack = { groupDetailsRefreshVersion++; pop() },
                        onOpenMessagePreview = { groupName, inviteUrl ->
                            backStack.add(GroupsRoute.InviteMessagePreview(groupName, inviteUrl))
                        },
                        onOpenQr = { groupName, inviteUrl ->
                            backStack.add(GroupsRoute.InviteQr(groupName, inviteUrl))
                        },
                    )
                }
                entry<GroupsRoute.InviteMessagePreview> { route ->
                    InvitePreviewMessageRoot(
                        groupName = route.groupName,
                        inviteUrl = route.inviteUrl,
                        onBack = pop,
                    )
                }
                entry<GroupsRoute.InviteQr> { route ->
                    InviteQrRoot(
                        groupName = route.groupName,
                        inviteUrl = route.inviteUrl,
                        onBack = pop,
                    )
                }
                entry<GroupsRoute.InviteLanding> { route ->
                    InviteLandingRoot(
                        code = route.code,
                        onJoin = { groupId ->
                            inviteCopy.joinFromLanding(inviteCoordinator, route.code) {
                                pop()
                                backStack.add(GroupsRoute.AthleteRegistration(groupId))
                            }
                        },
                        onRequest = { groupId ->
                            inviteCopy.requestFromLanding(inviteCoordinator, route.code)
                            backStack.openAthleteRegistrationAfterRequest(groupId)
                        },
                        onBrowseOtherGroups = {
                            backStack.openInviteOtherGroups()
                        },
                        onExploreApp = {
                            backStack.openInviteExplore()
                        },
                        onOpenAnotherGroup = {
                            backStack.openInviteOtherGroups()
                        },
                        onRequestNewInvite = pop,
                        initialRequestSent = route.requestSent,
                        initialRedeemError = route.redeemError,
                    )
                }
                entry<GroupsRoute.AthleteRegistration> { route ->
                    AthleteRegistrationRoot(
                        groupId = route.groupId,
                        onSave = {
                            // Pedido pendente: ainda não há vínculo; voltar mostra o "Pedido enviado".
                            if (route.pendingRequest) {
                                pop()
                                return@AthleteRegistrationRoot
                            }
                            profileRefreshVersion++
                            groupDetailsRefreshVersion++
                            pop()
                            val attendanceCode = route.attendanceCode
                            if (attendanceCode != null) {
                                backStack.add(GroupsRoute.AttendanceLink(attendanceCode, decline = route.attendanceDecline))
                            } else if (!route.fromProfile) backStack.add(GroupsRoute.Details(route.groupId))
                        },
                        onBack = pop,
                        pendingRequest = route.pendingRequest,
                    )
                }
                entry<GroupsRoute.MemberEditor> { route ->
                    MemberEditorRoot(
                        groupId = route.groupId,
                        userId = route.userId,
                        onBack = pop,
                        onRemove = pop,
                        onOpenSkillCard = { mixed ->
                            backStack.add(GroupsRoute.SkillCard(route.groupId, userId = route.userId, mixed = mixed))
                        },
                    )
                }
                entry<FinanceRoute.OwnMonthlyPayments> {
                    LifecycleResumeEffect(receiptsCoordinator) {
                        receiptsCoordinator.refresh()
                        onPauseOrDispose { }
                    }
                    // O pagamento pelo app é por grupo (Minhas cobranças do grupo): daqui se abre o grupo.
                    OwnMonthlyPaymentsRoot(onBack = pop, onOpenGroup = { backStack.add(GroupsRoute.Details(it)) })
                }
                entry<GroupsRoute.MemberProfile> { route ->
                    MemberProfileRoot(route.groupId, route.userId, onBack = pop)
                }
                entry<GroupsRoute.Thread> { route ->
                    br.com.saqz.groups.presentation.communication.GroupThreadRoot(route.groupId, route.notices, onBack = {
                        groupDetailsRefreshVersion++
                        pop()
                    })
                }
                entry<GroupsRoute.AttendanceLink> { route ->
                    br.com.saqz.groups.presentation.attendancelink.AttendanceLinkRoot(
                        route.code, route.decline, pop,
                        onRegister = { groupId ->
                            pop()
                            backStack.add(
                                GroupsRoute.AthleteRegistration(
                                    groupId,
                                    attendanceCode = route.code,
                                    attendanceDecline = route.decline,
                                ),
                            )
                        },
                        // Empilha por cima do link (sem pop): o voltar traz a pessoa de novo à tela pendente.
                        onAdvanceRegistration = { groupId ->
                            backStack.add(GroupsRoute.AthleteRegistration(groupId, pendingRequest = true))
                        },
                        // Por cima do link: confirmar volta a ele, que mostra o resultado com a posição.
                        onPickPosition = { destination ->
                            val origin = PositionPickerOrigin.Link.routeValue
                            backStack.add(GroupsRoute.PositionPicker(destination.groupId.value, destination.gameId, origin))
                        },
                    ) { destination ->
                        pop()
                        backStack.add(GroupsRoute.GameDetail(destination.groupId.value, destination.gameId))
                    }
                }
                entry<GroupsRoute.Notifications> { route ->
                    br.com.saqz.groups.presentation.communication.NotificationCenterRoot(route.settings, onBack = pop) { effect ->
                        val gameFeeNotice = gameFeeNoticeDestination(effect.eventKind, effect.groupId)
                        val teamFeedback = teamFeedbackDestination(effect.eventKind, effect.groupId, effect.gameId)
                        if (teamFeedback != null) {
                            backStack.add(teamFeedback)
                        } else if (gameFeeNotice != null) {
                            backStack.add(gameFeeNotice)
                        } else if (effect.channel == br.com.saqz.groups.domain.communication.CommunicationChannel.ENTRY_REQUEST) {
                            // Pedido para entrar: abre Convidar, onde ficam os pedidos para aprovar.
                            backStack.add(GroupsRoute.Invite(effect.groupId))
                        } else if (effect.channel == br.com.saqz.groups.domain.communication.CommunicationChannel.TRIAL_ENDING) {
                            scope.launch { openTrialNotice(effect.groupId) }
                        } else if (effect.channel == br.com.saqz.groups.domain.communication.CommunicationChannel.CHARGE ||
                            effect.channel == br.com.saqz.groups.domain.communication.CommunicationChannel.FIRST_MEMBER ||
                            effect.channel == br.com.saqz.groups.domain.communication.CommunicationChannel.AUTO_CONFIRMATION
                        ) {
                            // Cobrança, "primeiro atleta" e confirmação automática não têm jogo: abrem o grupo.
                            backStack.add(GroupsRoute.Details(effect.groupId))
                        } else if (effect.gameId != null) backStack.add(GroupsRoute.GameDetail(effect.groupId, effect.gameId!!))
                        else backStack.add(GroupsRoute.Thread(
                            effect.groupId,
                            effect.channel == br.com.saqz.groups.domain.communication.CommunicationChannel.NOTICE,
                        ))
                    }
                }
                entry<GroupsRoute.Members> { route ->
                    GroupMembersRoot(
                        groupId = route.groupId,
                        // Membro removido muda a contagem e a prévia da galera do detalhe.
                        onBack = { groupDetailsRefreshVersion++; pop() },
                        onOpenProfile = { userId -> backStack.add(GroupsRoute.MemberProfile(route.groupId, userId)) },
                        onOpenMemberEditor = { userId ->
                            backStack.add(GroupsRoute.MemberEditor(route.groupId, userId))
                        },
                        onOpenInvite = { groupId ->
                            backStack.add(GroupsRoute.Invite(groupId))
                        },
                        onOpenMonthlyInvite = { groupId -> backStack.add(GroupsRoute.MonthlyInvite(groupId)) },
                        onRateMembers = { groupId -> backStack.add(GroupsRoute.SkillCard(groupId, mode = "Sequence")) },
                        autopay = if (receipts.configurationEntryAvailable) {
                            rememberMemberAutopay(route.groupId)?.mapValues { (_, status) ->
                                if (status == MemberAutopayStatus.ACTIVE) MemberAutopayUi.Active else MemberAutopayUi.Refused
                            }
                        } else null,
                    )
                }
                entry<GroupsRoute.MonthlyInvite> { route ->
                    MonthlyInviteRoot(
                        groupId = route.groupId,
                        onBack = pop,
                        onConfigureFee = { groupId -> backStack.add(GroupsRoute.Edit(groupId)) },
                        onOpenPlans = { backStack.add(SubscriptionsRoute.ChangePlan) },
                    )
                }
                entry<GroupsRoute.Schedule> { route ->
                    GroupScheduleRoot(
                        groupId = route.groupId,
                        onBack = pop,
                        // 4 · Detalhe do jogo da agenda.
                        onOpenGame = { gameId -> backStack.add(GroupsRoute.GameDetail(route.groupId, gameId)) },
                        refreshVersion = scheduleRefreshVersion,
                        onSave = {
                            groupDetailsRefreshVersion++
                            scheduleRefreshVersion++
                        },
                    )
                }
                entry<GroupsRoute.PastGames> { route ->
                    br.com.saqz.groups.presentation.ui.pastgames.PastGamesRoot(
                        groupId = route.groupId,
                        onBack = pop,
                        onOpenGame = { gameId -> backStack.add(GroupsRoute.GameDetail(route.groupId, gameId)) },
                    )
                }
                entry<GroupsRoute.TeamDraw> { route ->
                    br.com.saqz.groups.presentation.ui.teams.TeamDrawRoot(
                        groupId = route.groupId,
                        gameId = route.gameId,
                        onBack = pop,
                        onRateMember = { userId, mixed ->
                            backStack.add(GroupsRoute.SkillCard(route.groupId, userId = userId, mixed = mixed, mode = "Quick"))
                        },
                        onRateGuest = { name, host, gender, mixed ->
                            backStack.add(
                                GroupsRoute.SkillCard(
                                    route.groupId,
                                    guestName = name,
                                    hostName = host,
                                    guestGender = gender?.name,
                                    mixed = mixed,
                                    mode = "Quick",
                                ),
                            )
                        },
                    )
                }
                entry<GroupsRoute.SkillCard> { route ->
                    br.com.saqz.groups.presentation.ui.teams.SkillCardRoot(
                        target = br.com.saqz.groups.presentation.teams.SkillCardTarget(
                            groupId = route.groupId,
                            userId = route.userId,
                            guestName = route.guestName,
                            hostName = route.hostName,
                            guestGender = br.com.saqz.groups.domain.athlete.AthleteGender.entries
                                .firstOrNull { it.name == route.guestGender },
                            mixed = route.mixed,
                            mode = br.com.saqz.groups.presentation.teams.SkillCardMode.entries.firstOrNull { it.name == route.mode }
                                ?: br.com.saqz.groups.presentation.teams.SkillCardMode.Single,
                        ),
                        onDone = pop,
                        onBack = pop,
                    )
                }
                entry<GroupsRoute.TeamFeedback> { route ->
                    br.com.saqz.groups.presentation.ui.teams.TeamFeedbackRoot(
                        groupId = route.groupId,
                        gameId = route.gameId,
                        onBack = pop,
                        onRateMember = { userId, mixed ->
                            backStack.add(GroupsRoute.SkillCard(route.groupId, userId = userId, mixed = mixed, mode = "Quick"))
                        },
                        onRateGuest = { name, host, mixed ->
                            backStack.add(
                                GroupsRoute.SkillCard(route.groupId, guestName = name, hostName = host, mixed = mixed, mode = "Quick"),
                            )
                        },
                    )
                }
                entry<GroupsRoute.AttendanceHistory> { route ->
                    br.com.saqz.groups.presentation.ui.attendancehistory.AttendanceHistoryRoot(
                        groupId = route.groupId,
                        gameId = route.gameId,
                        subtitle = route.subtitle,
                        onBack = pop,
                    )
                }
                entry<GroupsRoute.GameEditor> { route ->
                    GameEditorRoot(
                        groupId = route.groupId,
                        gameId = route.gameId,
                        onBack = pop,
                        onOpenGameDetail = { gameId -> backStack.add(GroupsRoute.GameDetail(route.groupId, gameId)) },
                        onSave = {
                            groupDetailsRefreshVersion++
                            scheduleRefreshVersion++
                        },
                        // Aviso só quando o detalhe é quem está logo abaixo; pela Agenda ela recarrega.
                        onGameCreate = {
                            if (backStack.getOrNull(backStack.lastIndex - 1) is GroupsRoute.Details) {
                                gameCreatedToastGroupId = route.groupId
                            }
                        },
                        firstGame = route.firstGame,
                        // O editor sai da pilha: voltar do convite cai no detalhe, já recarregado.
                        onFirstGameCreate = {
                            backStack.removeLastOrNull()
                            backStack.add(GroupsRoute.Invite(route.groupId, gameCreated = true))
                        },
                    )
                }
                entry<GroupsRoute.PositionPicker> { route ->
                    br.com.saqz.groups.presentation.positionpicker.ui.PositionPickerRoot(
                        groupId = route.groupId,
                        gameId = route.gameId,
                        origin = route.origin,
                        onBack = pop,
                        onDone = { effect ->
                            // A tela de baixo (Início, grupo, jogo, link) se atualiza sozinha ao reaparecer (RefreshWhenVisible).
                            pop()
                            if (effect is br.com.saqz.groups.presentation.positionpicker.PositionPickerEffect.OpenGame) {
                                backStack.add(GroupsRoute.GameDetail(effect.groupId, effect.gameId))
                            }
                        },
                    )
                }
                entry<GroupsRoute.GameDetail> { route ->
                    GameDetailRoot(
                        groupId = route.groupId,
                        gameId = route.gameId,
                        // Resposta dada no jogo muda o placar do hero e o chip da agenda do detalhe.
                        onBack = { groupDetailsRefreshVersion++; pop() },
                        onOpenEditor = { backStack.add(GroupsRoute.GameEditor(route.groupId, route.gameId)) },
                        onOpenSettlement = {
                            backStack.add(FinanceRoute.GameSettlement(route.groupId, route.gameId))
                        },
                        onCancel = {
                            scheduleRefreshVersion++
                            groupDetailsRefreshVersion++
                            pop()
                        },
                        onPickPosition = {
                            backStack.add(GroupsRoute.PositionPicker(route.groupId, route.gameId, PositionPickerOrigin.Game.routeValue))
                        },
                        onOpenHistory = { subtitle ->
                            backStack.add(GroupsRoute.AttendanceHistory(route.groupId, route.gameId, subtitle))
                        },
                        // PROM-010: o mesmo Pagar do grupo (Minhas cobranças).
                        onPay = { groupId, groupName -> backStack.add(AthleteChargesRoute(groupId, groupName)) },
                        onOpenTeamDraw = { backStack.add(GroupsRoute.TeamDraw(route.groupId, route.gameId)) },
                        onOpenTeamFeedback = { backStack.add(GroupsRoute.TeamFeedback(route.groupId, route.gameId)) },
                    )
                }
            },
            modifier = modifier.testTag(SaqzDestinationHostTag),
        )
    }
    CompositionLocalProvider(
        LocalOpenSubscriptionPlans provides openSubscriptionPlans,
    ) {
        if (openWebCheckout == null) {
            navigation()
        } else {
            WebWorkspace(
                route = topRoute,
                authenticated = sessionReady && shell != null,
                financeVisible = state.session.isAccountOwner(),
                selected = if (topRoute is GroupsRoute) SaqzShellGroupsTab else selectedTab.value,
                onSelect = selectDashboardTab,
                content = navigation,
            )
        }
    }
}

private const val OWNS_NAVIGATION_INSET_KEY = "saqz.ownsNavigationInset"

/** Metadata das entradas que cuidam sozinhas do inset de navegação (shell e acesso). */
private val OwnsNavigationInset: Map<String, Any> = mapOf(OWNS_NAVIGATION_INSET_KEY to true)

/**
 * Fundo opaco em volta de cada destino. Sem isto o slide do iOS deixa o shell
 * visível pelos buracos da tela que entra — o conteúdo frequentemente não chega
 * no rodapé, e o `SaqzApp` só pinta atrás da pilha, não entre as duas cenas.
 */
@Composable
private fun rememberSaqzOpaqueEntryDecorator(): NavEntryDecorator<NavKey> {
    val background = SaqzTheme.colors.background
    return remember(background) {
        NavEntryDecorator { entry ->
            SaqzEntryFrame(
                background = background,
                ownsNavigationInset = entry.metadata[OWNS_NAVIGATION_INSET_KEY] == true,
            ) { entry.Content() }
        }
    }
}

/**
 * Fundo opaco + inset de navegação de um destino. Rodapé fixo de tela empilhada (Marcar jogo,
 * Salvar, Convidar…) não aplica o inset sozinho: o app é edge-to-edge e, sem isto, a barra de
 * gestos (ou os 3 botões) do Android cobre o botão. O padding fica **dentro** do fundo — a faixa
 * continua pintada — e consome o inset para os filhos, então quem já aplica
 * (`navigationBarsPadding` da conversa, a folha) não soma duas vezes. Ficam de fora o shell, cuja
 * `SaqzBottomNav` já é dona do inset, e o acesso, com a curva do rodapé encostada na borda
 * ([ownsNavigationInset]). O teclado entra na mesma união (`navigationBars ∪ ime`, que é o maior
 * dos dois, não a soma): sem isso o "Salvar" e o campo focado ficam atrás do teclado nas telas que
 * não lembraram de pôr `imePadding`. Quem já aplica `imePadding` não soma, porque o quadro consome.
 * [insets] existe para o teste injetar uma barra e um teclado.
 */
@Composable
internal fun SaqzEntryFrame(
    background: Color,
    ownsNavigationInset: Boolean,
    insets: WindowInsets = WindowInsets.navigationBars.union(WindowInsets.ime),
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(background)) {
        Box(
            if (ownsNavigationInset) Modifier.fillMaxSize()
            else Modifier.fillMaxSize().windowInsetsPadding(insets),
        ) {
            content()
        }
    }
}

/** Uma tela feia: o nome da rota e um link por saída. */
@Composable
private fun AccessSkeleton(name: String, vararg next: Pair<String, () -> Unit>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SaqzTheme.colors.background)
            .padding(24.dp)
            .testTag("skeleton-$name"),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(name)
        next.forEach { (label, go) -> Text("→ $label", modifier = Modifier.clickable(onClick = go)) }
    }
}

private fun NavBackStack<NavKey>.resetTo(route: NavKey) {
    clear()
    add(route)
}

private fun InviteError.toRouteError(): InviteLandingRouteError = when (this) {
    is InviteError.InvalidOrExpired -> InviteLandingRouteError.Invalid
    InviteError.GroupDeleted -> InviteLandingRouteError.GroupDeleted
    is InviteError.Expired -> InviteLandingRouteError.Expired(expiredAt)
    is InviteError.RateLimited -> InviteLandingRouteError.RateLimited(retryAfterSeconds)
    InviteError.PlanLimit -> InviteLandingRouteError.PlanLimit
    InviteError.GroupNotReceiving -> InviteLandingRouteError.NotReceiving
    is InviteError.DataFailure -> InviteLandingRouteError.Network
}

internal fun NavBackStack<NavKey>.openInviteExplore() {
    // "Explorar o app" é a entrada geral — o default do shell (aba Início, VUL-193).
    resetTo(SaqzShellDestination.Home)
}

/** Replace the gate entry with the group form after the shared entitlement is granted. */
internal fun MutableList<NavKey>.replaceSubscriptionRequiredWithGroupCreation() {
    if (lastOrNull() == SubscriptionRequired || lastOrNull() is SubscriptionLimitReached) removeLastOrNull()
    add(GroupsRoute.Create)
}

/**
 * VUL-193: os callbacks do invite landing (BrowseOtherGroups e OpenAnotherGroup, mais o
 * back da top-bar) prometem a lista de grupos. O destino carrega `initialTab = Grupos`
 * para o shell abrir na aba certa — sem isto o reset cairia na aba Início (default).
 */
internal fun NavBackStack<NavKey>.openInviteOtherGroups() {
    resetTo(SaqzShellDestination.Groups)
}

internal fun pendingInviteStorageFailureRoute(
    code: String?,
    fallbackCode: String?,
): GroupsRoute.InviteLanding = GroupsRoute.InviteLanding(
    code = code ?: fallbackCode.orEmpty(),
    redeemError = InviteLandingRouteError.Network,
)

/** Os papéis que o backend devolve para quem administra o grupo. */
private val AdministratorRoles = setOf("OWNER", "ADMIN")

/**
 * VUL-200: a aba Caixa só existe para quem administra — o
 * `GET /api/me/finance/overview` já filtra por `owner_user_id = :actorId OR
 * memberships.role = 'ADMIN'` (CTE `administered_groups`), então para os outros ela abria
 * uma tela zerada. **Os dois lados do `OR` importam**: o dono entra pela coluna do grupo, e
 * a membership dele é `OWNER` — por isso [AdministratorRoles] tem os dois papéis, e reduzir
 * a lista a `ADMIN` esconderia a aba de quem é dono do próprio grupo.
 *
 * Quem **paga o plano** (`planOwner`) também é owner da conta, mesmo com zero grupos: a
 * aba acende no bootstrap, sem esperar o primeiro grupo. O overview vazio ("sem grupo
 * administrado") é o estado certo até o 2a.
 *
 * A fonte do papel é a **própria sessão**, não o `ownProfile()`: o `AccessSession` já chega
 * com `memberships`, `role` e `planOwner` do `PUT /api/session`, e o shell só existe em
 * [SessionAccessState.Ready] (o gate garante). Ou seja, o papel é conhecido **antes do
 * primeiro quadro** do shell — nenhuma chamada de rede a mais, nenhuma guarda de geração, e
 * principalmente nenhuma piscada da aba aparecendo depois que o perfil carrega.
 *
 * `role` é `String` crua de propósito no domínio de acesso ("membership role preserves
 * access owned raw value"), então a comparação é nossa; `uppercase` porque quem escolhe a
 * caixa do valor é o backend.
 *
 * ponytail: as memberships são as do bootstrap da sessão. Criar o primeiro grupo no meio da
 * sessão só acende a aba no próximo bootstrap — **exceto** o pagador do plano, que já entra
 * como owner. O caixa daquele grupo continua a um toque pelo detalhe. Se isso incomodar, o
 * conserto é um `SessionIntent` de recarregar a sessão depois do 2a, não um segundo
 * carregador de papel aqui.
 */
internal fun SessionAccessState.administersAnyGroup(): Boolean =
    this is SessionAccessState.Ready &&
        session.memberships.any { it.role.value.uppercase() in AdministratorRoles }

internal fun SessionAccessState.isAccountOwner(): Boolean =
    this is SessionAccessState.Ready &&
        (session.planOwner || administersAnyGroup())

/**
 * O `2a`/`2i`: as duas rotas do formulário compartilham a mesma ligação, porque o modo já
 * carrega a diferença. Os cinco efeitos saem por callback (AGENTS.md §6) e cada um é
 * tratado — o formulário sempre fecha quando termina, só o destino muda. Salvar o `2i`
 * avisa a lista e o detalhe (os dois ficam no fundo da pilha); criar só a lista, porque
 * o detalhe do grupo novo ainda vai nascer.
 */
@Composable
private fun GroupSetupDestination(
    mode: GroupSetupMode,
    backStack: NavBackStack<NavKey>,
    onGroupListChange: () -> Unit,
    onOpenWhatsApp: (() -> Unit)? = null,
    showTrialOffer: Boolean = false,
    receivables: GroupSetupReceivables? = null,
) {
    val pop: () -> Unit = { backStack.removeLastOrNull() }
    GroupSetupRoot(
        mode = mode,
        receivables = receivables,
        showTrialOffer = showTrialOffer,
        onOpenWhatsApp = onOpenWhatsApp,
        // Criou: o formulário sai do stack e o grupo novo entra no lugar dele.
        onGroupCreate = { groupId, photoFailed ->
            onGroupListChange()
            pop()
            backStack.add(GroupsRoute.Details(groupId, photoFailed))
        },
        onGroupSave = {
            onGroupListChange()
            pop()
        },
        // Apagou: `Details` e `Edit` do grupo morto ficam para trás; volta para a lista.
        onGroupDelete = {
            onGroupListChange()
            while (backStack.size > 1) backStack.removeLastOrNull()
        },
        onBack = pop,
    )
}

/** Mantém o tratamento exaustivo para que todo efeito novo de detalhe ganhe um destino explícito. */
internal fun MutableList<NavKey>.onDetailsEffect(effect: GroupDetailsEffect, pop: () -> Unit) {
    when (effect) {
        is GroupDetailsEffect.OpenEdit -> add(GroupsRoute.Edit(effect.groupId, effect.focusGameFee))
        is GroupDetailsEffect.OpenTeamDraw -> add(GroupsRoute.TeamDraw(effect.groupId, effect.gameId))
        is GroupDetailsEffect.RateMembers -> add(GroupsRoute.SkillCard(effect.groupId, mode = "Sequence"))
        is GroupDetailsEffect.OpenMembers -> add(GroupsRoute.Members(effect.groupId))
        is GroupDetailsEffect.OpenSchedule -> add(GroupsRoute.Schedule(effect.groupId))
        // Sair do grupo devolve à lista; o efeito é a confirmação, não a pergunta.
        GroupDetailsEffect.Left -> pop()
        // 4 · Criar jogo: abre o editor com gameId null.
        is GroupDetailsEffect.OpenCreateGame -> add(GroupsRoute.GameEditor(effect.groupId))
        // 4c · O card do próximo jogo e a agenda abrem o mesmo detalhe.
        is GroupDetailsEffect.OpenGame -> add(GroupsRoute.GameDetail(effect.groupId, effect.gameId))
        // JOGO-011 · "Jogos anteriores" do rodapé da agenda (gestor).
        is GroupDetailsEffect.OpenPastGames -> add(GroupsRoute.PastGames(effect.groupId))
        // "Vou" em jogo com posições (DEB-107).
        is GroupDetailsEffect.PickPosition ->
            add(GroupsRoute.PositionPicker(effect.groupId, effect.gameId, PositionPickerOrigin.Group.routeValue))
        is GroupDetailsEffect.OpenCashbox -> add(FinanceRoute.GroupCashbox(effect.groupId))
        is GroupDetailsEffect.OpenReports -> add(FinanceRoute.Reports(effect.groupId))
        is GroupDetailsEffect.OpenSettlement -> add(FinanceRoute.GameSettlement(effect.groupId, effect.gameId))
        is GroupDetailsEffect.OpenInviteLink -> add(GroupsRoute.Invite(effect.groupId))
        is GroupDetailsEffect.OpenWhatsApp -> add(GroupsRoute.WhatsApp(effect.groupId))
        is GroupDetailsEffect.OpenThread -> add(GroupsRoute.Thread(effect.groupId, effect.notices))
        // O próprio detalhe já trata mapa, Pix, compartilhamento, denúncia e pagamento.
        is GroupDetailsEffect.OpenMap, is GroupDetailsEffect.CopyPix, is GroupDetailsEffect.ShareSaqz,
        is GroupDetailsEffect.ReportGroup, is GroupDetailsEffect.OpenPayment -> Unit
    }
}

/**
 * O gate de acesso, garantindo a **base** do stack em dois casos e **canonicalizando** no
 * resto.
 *
 * Garante só a base quando a profundidade acima dela é navegação legítima da pessoa, e são
 * dois caminhos independentes que chegam à mesma regra:
 *
 * - `Ready` (VUL-72), porque as rotas de grupo empilham sobre o shell. Antes o stack tinha
 *   exatamente uma entrada e `Ready` reescrevia tudo; com elas empilháveis, reescrever
 *   zeraria a navegação a cada emissão de estado de sessão — e a sessão emite mais de uma vez;
 * - [restoring] (VUL-84), a primeira passagem depois de uma recriação do host, que **não** é
 *   transição — é o mesmo estado de sempre chegando de novo. Sem isso, girar o aparelho no
 *   meio do 1b, ou voltar do app de e-mail durante o 1e, jogaria a pessoa de volta ao login.
 *
 * Nos dois, "base correta" é a raiz do stack bater com o destino. O que **não** nasce sob
 * ele cai de qualquer forma: o `[Starting]` de um início a frio, ou um stack restaurado de
 * uma sessão que já morreu.
 *
 * Fora deles, canonicaliza: cada `SessionAccessState` colapsa o stack para o seu destino
 * único. É isso que impede tela autenticada de aparecer sem sessão e o que faz o logout
 * limpar o stack inteiro — não pode afrouxar.
 */
internal fun reconcileAccessStack(
    stack: MutableList<NavKey>,
    session: SessionAccessState,
    restoring: Boolean = false,
) {
    val destination = session.toDestination()
    if (session is SessionAccessState.Ready || restoring) {
        // Ready can be re-emitted after leaving a group. Groups and Home are both
        // authenticated shell roots; the selected destination must not be reset by that update.
        val authenticatedShell = session is SessionAccessState.Ready && stack.firstOrNull() is SaqzShellDestination
        if (!authenticatedShell && stack.firstOrNull() != destination) {
            stack.clear()
            stack.add(destination)
        }
        return
    }
    val target: List<NavKey> = listOf(destination)
    if (stack != target) {
        stack.clear()
        stack.addAll(target)
    }
}

private fun SessionAccessState.toDestination(): NavKey = when (this) {
    SessionAccessState.SignedOut -> AccessRoute.Login
    is SessionAccessState.CompletingIdentity -> AccessRoute.IdentityCompletion
    SessionAccessState.Bootstrapping, SessionAccessState.BootstrapError -> AccessRoute.Bootstrap
    SessionAccessState.Suspended -> AccessRoute.Suspended
    is SessionAccessState.Ready -> SaqzShellDestination.Home
}

/** A conta é dona de exatamente um grupo, e é este. */
private fun br.com.saqz.access.domain.session.AccessSession.isOnlyOwnedGroup(groupId: String): Boolean =
    memberships.filter { it.role.value == OwnerRole }.map { it.groupId.value } == listOf(groupId)

private const val OwnerRole = "OWNER"

/** Canal dos pushes do recebimento pelo app (`MessageChannel.PAYMENT` no backend). */
internal const val PAYMENT_CHANNEL = "PAYMENT"


/**
 * Para onde vai o toque num push do recebimento (FIN-013/FIN-014), pelo `paymentKind` (rodada 3):
 * - `REVIEW`: o primeiro Pix em aberto da conta (ou o caixa); `PAID`: o caixa; `AUTOPAY_CANCELLED`: os membros;
 * - `CONFIRMED`: Minhas cobranças; `PRICE_CHANGE`: o automático;
 * - `REFUSED`: para o atleta, o pagamento do mês com "Atualizar cartão"; para o gestor (sem mês), os membros;
 * - `SETTLE` e push sem a chave (servidor anterior): pelo `settleGameId`/`settleBillingMonth`, senão caixa ou Minhas cobranças.
 */
internal fun paymentPushDestination(opened: GroupLinkEvent.NotificationOpen, groupId: String, administers: Boolean): NavKey {
    val settles = opened.settleGameId != null || opened.settleBillingMonth != null
    return when (opened.paymentKind) {
        "REVIEW" -> FirstReviewRoute(groupId)
        "PAID" -> FinanceRoute.GroupCashbox(groupId)
        "AUTOPAY_CANCELLED" -> GroupsRoute.Members(groupId)
        "CONFIRMED" -> AthleteChargesRoute(groupId, "")
        "PRICE_CHANGE" -> AutopayRoute(groupId, "")
        "REFUSED" -> if (settles) {
            ReceivablePaymentRoute(groupId, "", billingMonth = opened.settleBillingMonth, offerCardUpdate = true)
        } else {
            GroupsRoute.Members(groupId)
        }
        else -> when {
            settles -> ReceivablePaymentRoute(groupId, "", gameId = opened.settleGameId, billingMonth = opened.settleBillingMonth)
            administers -> FinanceRoute.GroupCashbox(groupId)
            else -> AthleteChargesRoute(groupId, "")
        }
    }
}

internal fun SessionAccessState.administers(groupId: String): Boolean =
    this is SessionAccessState.Ready &&
        session.memberships.any { it.groupId.value == groupId && it.role.value.uppercase() in AdministratorRoles }
