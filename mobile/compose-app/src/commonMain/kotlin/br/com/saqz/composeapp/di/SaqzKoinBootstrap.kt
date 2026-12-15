@file:OptIn(kotlin.experimental.ExperimentalObjCRefinement::class)

package br.com.saqz.composeapp.di

import br.com.saqz.access.domain.port.LocalAccessStatePort
import br.com.saqz.access.domain.port.NativeAuthPort
import br.com.saqz.access.presentation.appaccess.SerializedNativeAuthPort
import br.com.saqz.access.domain.port.NativeLinkPort
import br.com.saqz.access.domain.port.NativeProfilePhotoPort
import br.com.saqz.access.domain.port.NativeSharePort
import br.com.saqz.access.domain.verification.EmailVerificationGateway
import br.com.saqz.access.presentation.appupdate.AppUpdateCheck
import br.com.saqz.access.ui.AppUpdateStore
import br.com.saqz.composeapp.notifications.PushAttendance
import br.com.saqz.composeapp.SaqzPlatformDependencies
import br.com.saqz.composeapp.access.BackendEmailVerificationAuth
import br.com.saqz.composeapp.subscriptiongate.StoreCheckout
import br.com.saqz.composeapp.subscriptiongate.storeCheckoutModule
import br.com.saqz.core.common.analytics.SaqzAnalytics
import br.com.saqz.groups.domain.attendance.share.NativeAttendanceSharePort
import br.com.saqz.groups.domain.photo.GroupPhotoEncoderPort
import br.com.saqz.groups.domain.photo.GroupPhotoPreviewPort
import br.com.saqz.groups.domain.photo.GroupPhotoSelectionPort
import br.com.saqz.groups.data.di.groupsDataModule
import br.com.saqz.groups.data.di.inviteJourneyDataModule
import br.com.saqz.groups.data.di.inviteManagementDataModule
import br.com.saqz.composeapp.notifications.AttendanceLinkInbox
import br.com.saqz.composeapp.notifications.NotificationOpenInbox
import br.com.saqz.groups.invite.GroupInviteCoordinator
import br.com.saqz.groups.invite.groupsInviteModule
import br.com.saqz.groups.port.DefaultGroupSystemTimeZonePort
import br.com.saqz.groups.port.GroupInviteUrlStorePort
import br.com.saqz.groups.port.GroupOnboardingMemoryPort
import br.com.saqz.groups.port.GroupSystemTimeZonePort
import br.com.saqz.groups.port.GroupNowPort
import br.com.saqz.groups.port.DefaultGroupNowPort
import br.com.saqz.groups.port.LocalGroupStatePort
import br.com.saqz.groups.port.NativeGroupLinkPort
import br.com.saqz.groups.port.NativeInviteClipboardPort
import br.com.saqz.groups.port.NativeInviteSharePort
import br.com.saqz.groups.presentation.di.athleteRegistrationPresentationModule
import br.com.saqz.groups.presentation.di.groupsPresentationModule
import br.com.saqz.groups.presentation.di.inviteLandingPresentationModule
import br.com.saqz.groups.presentation.di.inviteManagementPresentationModule
import br.com.saqz.groups.presentation.di.whatsAppBindingPresentationModule
import br.com.saqz.groups.presentation.membereditor.memberEditorPresentationModule
import br.com.saqz.network.AppClient
import br.com.saqz.network.NetworkConfig
import br.com.saqz.network.authenticatedImageLoaderModule
import br.com.saqz.network.toNetworkEnvironment
import br.com.saqz.profile.data.di.profileDataModule
import br.com.saqz.profile.presentation.edit.di.editProfilePresentationModule
import br.com.saqz.profile.presentation.own.di.ownProfilePresentationModule
import br.com.saqz.profile.presentation.photo.di.profilePhotoPresentationModule
import br.com.saqz.subscriptions.presentation.myplan.di.myPlanPresentationModule
import coil3.PlatformContext
import org.koin.core.context.startKoin
import org.koin.core.context.loadKoinModules
import org.koin.core.context.stopKoin
import org.koin.core.context.unloadKoinModules
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import org.koin.core.qualifier.named
import org.koin.mp.KoinPlatformTools
import kotlin.native.HiddenFromObjC

private var platformModules: List<Module> = emptyList()
private object SaqzKoinMarker
private val markerModule = module { single { SaqzKoinMarker } }
private val commonModules = listOf(
    markerModule,
    coreNetworkModule,
    platformDraftsModule,
    accessDataModule,
    accessInvalidationModule,
    accessPresentationModule,
    composePresentationModule,
    subscriptionsDataModule,
    receivablesModule,
    myPlanPresentationModule(),
    subscriptionsCustomerInfoModule,
    groupCreationEntitlementModule,
    profileDataModule(),
    editProfilePresentationModule(),
    ownProfilePresentationModule(),
    groupsDataModule(),
    module {
        single { br.com.saqz.composeapp.notifications.NotificationSessionBinding(
            get<br.com.saqz.access.presentation.SessionAccessStateMachine>().activeSessionKey, get(), get(), get(),
        ) }
        singleOf(::PushAttendance)
        // O pedido do sistema só sai pela folha do app; ao conceder, o registro do aparelho é religado.
        single {
            br.com.saqz.groups.presentation.communication.NotificationPrompt(
                get(), get<kotlinx.coroutines.CoroutineScope>(),
                { kotlin.time.Clock.System.now().toEpochMilliseconds() },
                { get<br.com.saqz.composeapp.notifications.NotificationSessionBinding>().refresh() },
            )
        }
        single<br.com.saqz.groups.presentation.communication.NotificationPromptOffer> {
            get<br.com.saqz.groups.presentation.communication.NotificationPrompt>()
        }
    },
    groupsPresentationModule(),
    inviteJourneyDataModule(),
    inviteManagementDataModule(),
    inviteManagementPresentationModule(),
    whatsAppBindingPresentationModule(),
    inviteLandingPresentationModule(),
    athleteRegistrationPresentationModule(),
    memberEditorPresentationModule(),
    groupsInviteModule(),
)

internal fun startSaqzKoin() {
    KoinPlatformTools.defaultContext().getOrNull()?.let { existing ->
        check(existing.getOrNull<SaqzKoinMarker>() != null) { "A different Koin application is already running" }
        return
    }

    startKoin {
        modules(commonModules)
    }
}

@HiddenFromObjC
fun installSaqzKoinModules() {
    val koin = checkNotNull(KoinPlatformTools.defaultContext().getOrNull()) { "Koin must be started before installing Saqz modules" }
    if (koin.getOrNull<SaqzKoinMarker>() != null) return
    loadKoinModules(commonModules)
}

internal fun startSaqzKoin(
    dependencies: SaqzPlatformDependencies,
    imageLoaderContext: PlatformContext? = null,
) {
    startSaqzKoin()
    loadSaqzPlatformDependencies(dependencies, imageLoaderContext)
}

/** Falso num processo acordado por broadcast: a tela que carrega a plataforma ainda não existiu. */
@HiddenFromObjC
fun hasSaqzPlatformDependencies(): Boolean = platformModules.isNotEmpty()

@HiddenFromObjC
fun loadSaqzPlatformDependencies(
    dependencies: SaqzPlatformDependencies,
    imageLoaderContext: PlatformContext? = null,
) {
    val koin = checkNotNull(KoinPlatformTools.defaultContext().getOrNull()) {
        "Koin must be started before loading platform dependencies"
    }
    if (platformModules.isNotEmpty()) {
        koin.getOrNull<GroupInviteCoordinator>()?.stop()
        koin.getOrNull<AttendanceLinkInbox>()?.stop()
        koin.getOrNull<NotificationOpenInbox>()?.stop()
        koin.getOrNull<br.com.saqz.composeapp.receivables.SettleLinkInbox>()?.stop()
        unloadKoinModules(commonModules + platformModules)
        loadKoinModules(commonModules)
    }
    platformModules = listOf(
        platformBindingsModule(dependencies),
        storeCheckoutModule(dependencies.appStorePurchases, dependencies.googlePlayPurchases),
        profilePhotoPresentationModule(
            selection = dependencies.access.profilePhotoSelection,
            initialPhotoUrl = null,
        ),
        imageLoaderContext?.let(::authenticatedImageLoaderModule),
    ).filterNotNull().also(::loadKoinModules)
    koin.get<GroupInviteCoordinator>().start()
    // Presença e toque em push chegam já na abertura, antes da primeira tela: quem guarda os dois
    // ouve desde aqui, como o convite. Ligados só pela tela, o evento ia só para o convite e sumia.
    koin.get<AttendanceLinkInbox>().start()
    koin.get<NotificationOpenInbox>().start()
    koin.get<br.com.saqz.composeapp.receivables.SettleLinkInbox>().start()
    // Desde a abertura: renovação, Ask to Buy aprovado e pagamento pendente que caiu chegam
    // por `Transaction.updates` (App Store) ou pelo `PurchasesUpdatedListener` (Play).
    koin.get<StoreCheckout>().sync?.start()
    SaqzAnalytics.track = dependencies.analytics::track
    SaqzAnalytics.setUser = dependencies.analytics::setUserId
    SaqzAnalytics.log = dependencies.analytics::log
    SaqzAnalytics.setProperty = dependencies.analytics::setUserProperty
}

internal fun stopSaqzKoin() {
    if (platformModules.isNotEmpty()) {
        val koin = KoinPlatformTools.defaultContext().getOrNull()
        koin?.getOrNull<GroupInviteCoordinator>()?.stop()
        koin?.getOrNull<AttendanceLinkInbox>()?.stop()
        koin?.getOrNull<NotificationOpenInbox>()?.stop()
        koin?.getOrNull<br.com.saqz.composeapp.receivables.SettleLinkInbox>()?.stop()
    }
    platformModules = emptyList()
    stopKoin()
}

private fun platformBindingsModule(dependencies: SaqzPlatformDependencies) = module {
    single<br.com.saqz.receivables.domain.port.ReceiptDocumentPicker> { dependencies.financialDocuments }
    single { br.com.saqz.domain.AppVersion(dependencies.appVersionLabel) }
    single {
        NetworkConfig(
            environment = dependencies.environment.toNetworkEnvironment(),
            baseUrl = dependencies.apiBaseUrl,
            // Toda chamada diz qual app é; o backend põe a versão em cada linha de log.
            appClient = AppClient(dependencies.platform, dependencies.appVersion, dependencies.appBuild),
        )
    }
    single<br.com.saqz.groups.domain.communication.NativeNotificationPort> { dependencies.notifications }
    single { SaqzNativePorts(access = dependencies.access, groups = dependencies.groups) }
    single<NativeAuthPort>(named("raw-native-auth")) {
        BackendEmailVerificationAuth(
            auth = get<SaqzNativePorts>().access.auth,
            gateway = { get<EmailVerificationGateway>() },
        )
    }
    single<NativeAuthPort> { SerializedNativeAuthPort(get(named("raw-native-auth"))) }
    single<br.com.saqz.profile.domain.AccountDeletionAuthorization> {
        val session = get<br.com.saqz.access.presentation.SessionAccessStateMachine>()
        br.com.saqz.composeapp.profile.AccountDeletionAuthorizationBinding(get(named("raw-native-auth"))) {
            val key = session.activeSessionKey.value
            val ready = session.state.value as? br.com.saqz.access.presentation.SessionAccessState.Ready
            if (key == null || ready == null) null else br.com.saqz.composeapp.profile.DeletionSession(ready.session.user.id, key)
        }
    }
    single<NativeLinkPort> { get<SaqzNativePorts>().access.links }
    single<LocalAccessStatePort> { get<SaqzNativePorts>().access.localState }
    single<NativeSharePort> { get<SaqzNativePorts>().access.share }
    single<br.com.saqz.access.domain.port.ClipboardLinkPort> { get<SaqzNativePorts>().access.clipboardLink }
    single<NativeProfilePhotoPort> { get<SaqzNativePorts>().access.profilePhoto }
    single<br.com.saqz.access.domain.port.AppUpdateMemoryPort> { get<SaqzNativePorts>().access.updateMemory }
    // Os IDs da loja de produção valem também no build dev.
    single { if (dependencies.platform == "ios") AppUpdateStore.AppStore else AppUpdateStore.GooglePlay }
    // O navegador revalida os arquivos pelo servidor. A versão mínima das lojas não se aplica.
    single {
        val installed = if (dependencies.platform == "web") "web" else dependencies.appVersion
        AppUpdateCheck(get(), get(), installed, get<kotlinx.coroutines.CoroutineScope>())
    }
    single<NativeAttendanceSharePort> { get<SaqzNativePorts>().groups.attendanceShare }
    single<GroupPhotoSelectionPort> { get<SaqzNativePorts>().groups.photos.selection }
    single<GroupPhotoEncoderPort> { get<SaqzNativePorts>().groups.photos.encoder }
    single<GroupPhotoPreviewPort> { get<SaqzNativePorts>().groups.photos.previews }
    single<NativeGroupLinkPort> { get<SaqzNativePorts>().groups.links }
    single<LocalGroupStatePort> { get<SaqzNativePorts>().groups.state }
    single<GroupInviteUrlStorePort> { get<SaqzNativePorts>().groups.inviteUrlStore }
    single<NativeInviteSharePort> { get<SaqzNativePorts>().groups.inviteShare }
    single<br.com.saqz.groups.domain.map.GroupMapPort> { get<SaqzNativePorts>().groups.map }
    single<NativeInviteClipboardPort> { get<SaqzNativePorts>().groups.inviteClipboard }
    single<GroupOnboardingMemoryPort> { get<SaqzNativePorts>().groups.onboardingMemory }
    single<GroupSystemTimeZonePort> { DefaultGroupSystemTimeZonePort() }
    single<GroupNowPort> { DefaultGroupNowPort() }
    single { dependencies.drafts }
}
