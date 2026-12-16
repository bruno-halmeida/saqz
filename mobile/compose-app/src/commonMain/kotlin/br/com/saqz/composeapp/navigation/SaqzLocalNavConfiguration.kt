package br.com.saqz.composeapp.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.savedstate.serialization.SavedStateConfiguration
import br.com.saqz.access.navigation.AccessRoute
import br.com.saqz.groups.presentation.navigation.GroupsRoute
import br.com.saqz.groups.presentation.navigation.FinanceRoute
import br.com.saqz.profile.presentation.navigation.ProfileRoute
import br.com.saqz.subscriptions.presentation.navigation.SubscriptionsRoute
import br.com.saqz.receivables.presentation.ReceiptFinanceHomeRoute
import br.com.saqz.receivables.presentation.ReceiptWalletRoute
import br.com.saqz.receivables.presentation.FinancialManagementRoute
import br.com.saqz.receivables.presentation.FinancialOnboardingRoute
import br.com.saqz.receivables.presentation.AthleteChargesRoute
import br.com.saqz.receivables.presentation.AutopayRoute
import br.com.saqz.receivables.presentation.FeePolicyRoute
import br.com.saqz.receivables.presentation.FirstReviewRoute
import br.com.saqz.receivables.presentation.PaymentReviewRoute
import br.com.saqz.receivables.presentation.ReceivablePaymentRoute
import br.com.saqz.receivables.presentation.SettleLinkRoute
import br.com.saqz.receivables.presentation.ReceiptConfigurationRoute
import kotlinx.serialization.KSerializer
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

/**
 * C1: the app-owned [SavedStateConfiguration] for the single acesso→shell back stack,
 * replacing `:navigation`'s product-wide one (that module dies in C3). Reflection-based
 * route serialization is unavailable on iOS, so every concrete key is registered
 * explicitly under [NavKey] — omit a leaf and restoration fails for that route.
 */
val saqzLocalNavConfiguration: SavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(ReceiptFinanceHomeRoute::class, ReceiptFinanceHomeRoute.serializer())
            subclass(ReceiptWalletRoute::class, ReceiptWalletRoute.serializer())
            subclass(FinancialManagementRoute::class, FinancialManagementRoute.serializer())
            subclass(AthleteChargesRoute::class, AthleteChargesRoute.serializer())
            subclass(ReceivablePaymentRoute::class, ReceivablePaymentRoute.serializer())
            subclass(AutopayRoute::class, AutopayRoute.serializer())
            subclass(SettleLinkRoute::class, SettleLinkRoute.serializer())
            subclass(FeePolicyRoute::class, FeePolicyRoute.serializer())
            subclass(FirstReviewRoute::class, FirstReviewRoute.serializer())
            subclass(PaymentReviewRoute::class, PaymentReviewRoute.serializer())
            subclass(FinancialOnboardingRoute::class, FinancialOnboardingRoute.serializer())
            subclass(ReceiptConfigurationRoute::class, ReceiptConfigurationRoute.serializer())
            subclass(AccessRoute.Starting::class, AccessRoute.Starting.serializer())
            subclass(AccessRoute.Login::class, AccessRoute.Login.serializer())
            subclass(AccessRoute.Register::class, AccessRoute.Register.serializer())
            subclass(AccessRoute.IdentityCompletion::class, AccessRoute.IdentityCompletion.serializer())
            subclass(AccessRoute.ForgotPassword::class, AccessRoute.ForgotPassword.serializer())
            subclass(AccessRoute.ResetCode::class, AccessRoute.ResetCode.serializer())
            subclass(AccessRoute.NewPassword::class, AccessRoute.NewPassword.serializer())
            subclass(AccessRoute.PasswordChanged::class, AccessRoute.PasswordChanged.serializer())
            subclass(AccessRoute.Bootstrap::class, AccessRoute.Bootstrap.serializer())
            subclass(AccessRoute.Suspended::class, AccessRoute.Suspended.serializer())
            subclass(AccessRoute.AppOnboarding::class, AccessRoute.AppOnboarding.serializer())
            subclass(SaqzShellDestination::class, SaqzShellDestination.serializer())
            subclass(SubscriptionRequired::class, SubscriptionRequired.serializer())
            subclass(SubscriptionLimitReached::class, SubscriptionLimitReached.serializer())
            // As rotas de grupo entram no VUL-72: agora que o stack tem profundidade, é
            // este registro que faz um `Details` sobreviver à rotação e ao Recents.
            subclass(GroupsRoute.Create::class, GroupsRoute.Create.serializer())
            subclass(GroupsRoute.Details::class, GroupsRoute.Details.serializer())
            subclass(GroupsRoute.Edit::class, GroupsRoute.Edit.serializer())
            subclass(GroupsRoute.Members::class, GroupsRoute.Members.serializer())
            subclass(GroupsRoute.MonthlyInvite::class, GroupsRoute.MonthlyInvite.serializer())
            subclass(GroupsRoute.Schedule::class, GroupsRoute.Schedule.serializer())
            subclass(GroupsRoute.PastGames::class, GroupsRoute.PastGames.serializer())
            subclass(GroupsRoute.TeamDraw::class, GroupsRoute.TeamDraw.serializer())
            subclass(GroupsRoute.SkillCard::class, GroupsRoute.SkillCard.serializer())
            subclass(GroupsRoute.TeamFeedback::class, GroupsRoute.TeamFeedback.serializer())
            subclass(GroupsRoute.AttendanceHistory::class, GroupsRoute.AttendanceHistory.serializer())
            subclass(GroupsRoute.Invite::class, GroupsRoute.Invite.serializer())
            subclass(GroupsRoute.InviteMessagePreview::class, GroupsRoute.InviteMessagePreview.serializer())
            subclass(GroupsRoute.InviteQr::class, GroupsRoute.InviteQr.serializer())
            subclass(GroupsRoute.InviteLanding::class, GroupsRoute.InviteLanding.serializer())
            subclass(GroupsRoute.AthleteRegistration::class, GroupsRoute.AthleteRegistration.serializer())
            subclass(GroupsRoute.MemberEditor::class, GroupsRoute.MemberEditor.serializer())
            subclass(GroupsRoute.MemberProfile::class, GroupsRoute.MemberProfile.serializer())
            subclass(GroupsRoute.Thread::class, GroupsRoute.Thread.serializer())
            subclass(GroupsRoute.AttendanceLink::class, GroupsRoute.AttendanceLink.serializer())
            subclass(GroupsRoute.Notifications::class, GroupsRoute.Notifications.serializer())
            // VUL-151: rotas de jogo — registro incondicional para sobreviver à rotação.
            subclass(GroupsRoute.GameEditor::class, GroupsRoute.GameEditor.serializer())
            subclass(GroupsRoute.GameDetail::class, GroupsRoute.GameDetail.serializer())
            subclass(GroupsRoute.PositionPicker::class, GroupsRoute.PositionPicker.serializer())
            subclass(GroupsRoute.WhatsApp::class, GroupsRoute.WhatsApp.serializer())
            // VUL-112: mesmo registro incondicional — 8e ainda não tem tela ligada ao
            // NavDisplay, mas a rota precisa sobreviver à rotação assim que alguém a empilhar.
            subclass(SubscriptionsRoute.MyPlan::class, SubscriptionsRoute.MyPlan.serializer())
            subclass(SubscriptionsRoute.ChangePlan::class, SubscriptionsRoute.ChangePlan.serializer())
            subclass(ProfileRoute.Edit::class, ProfileRoute.Edit.serializer())
            subclass(ProfileRoute.Exit::class, ProfileRoute.Exit.serializer())
            subclass(ProfileRoute.DeleteAccount::class, ProfileRoute.DeleteAccount.serializer())
            subclass(FinanceRoute.GroupCashbox::class, FinanceRoute.GroupCashbox.serializer())
            subclass(FinanceRoute.OwnMonthlyPayments::class, FinanceRoute.OwnMonthlyPayments.serializer())
            subclass(FinanceRoute.Statement::class, FinanceRoute.Statement.serializer())
            subclass(FinanceRoute.Reports::class, FinanceRoute.Reports.serializer())
            subclass(FinanceRoute.NewEntry::class, FinanceRoute.NewEntry.serializer())
            subclass(FinanceRoute.MonthlyGeneration::class, FinanceRoute.MonthlyGeneration.serializer())
            subclass(FinanceRoute.GameSettlement::class, FinanceRoute.GameSettlement.serializer())
            subclass(FinanceRoute.UnchargedReview::class, FinanceRoute.UnchargedReview.serializer())
            subclass(FinanceRoute.UnchargedGames::class, FinanceRoute.UnchargedGames.serializer())
        }
    }
}

/** The stack a cold start begins with, and the fallback for an unreadable saved stack. */
internal fun defaultAccessBackStack(): NavBackStack<NavKey> = NavBackStack(AccessRoute.Starting)

/**
 * Tolerant restore (VUL-35). A retained Android task can hold a back stack encoded by an
 * older build whose entries no longer exist: `Registration`/`PasswordReset` from this slice,
 * every `GroupsRoute`/`ProductRoute` since C1, e agora `Verification`, `NameCompletion` e
 * `PhoneCompletion`, que o VUL-84 tirou do conjunto de chaves.
 * Polymorphic decoding of an unregistered key throws inside the back stack restore, which
 * runs *before* [reconcileAccessStack] can canonicalize the stack — the app would fail to
 * reopen from Recents with no way out.
 *
 * So restoration is tolerant rather than exhaustive: any payload that does not decode under
 * the current key set is discarded for [defaultAccessBackStack], which the session
 * reconciliation immediately replaces with the real destination. The deleted routes are
 * *not* re-registered — this reset does not keep a legacy decode path alive.
 */
internal val saqzAccessBackStackSerializer: KSerializer<NavBackStack<NavKey>> =
    TolerantNavBackStackSerializer(NavBackStackSerializer(PolymorphicSerializer(NavKey::class)))

private class TolerantNavBackStackSerializer(
    private val delegate: KSerializer<NavBackStack<NavKey>>,
) : KSerializer<NavBackStack<NavKey>> {
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun serialize(encoder: Encoder, value: NavBackStack<NavKey>) =
        delegate.serialize(encoder, value)

    // Deliberately broad: an unreadable saved stack has no partial recovery worth
    // attempting, and the failure shape varies (unknown polymorphic discriminator,
    // missing field, wrong container). Anything that does not decode is a cold start.
    override fun deserialize(decoder: Decoder): NavBackStack<NavKey> =
        runCatching { delegate.deserialize(decoder) }.getOrElse { defaultAccessBackStack() }
}
