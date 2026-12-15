package br.com.saqz.subscriptions.presentation.myplan

import br.com.saqz.subscriptions.domain.subscription.SubscriptionProvider
import androidx.compose.runtime.Immutable
import br.com.saqz.designsystem.UiText
import br.com.saqz.subscriptions.domain.trial.TrialStatus
import br.com.saqz.subscriptions.domain.trial.TrialUsage

/**
 * 8e — plano atual, uso, recibos e o menu Gerenciar. Todo texto composto (modelo + valor
 * dinâmico) chega como [UiText.Res] com `args`: quem resolve o template pt-BR é o Screen,
 * via `asString()`, porque o ViewModel não está em contexto `@Composable` (AGENTS.md §8).
 * Valor já pronto e sem template — data formatada, nome do plano — é `String` puro.
 */
@Immutable
data class MyPlanState(
    val isLoading: Boolean = true,
    val loadError: UiText? = null,
    val plan: MyPlanCardUi? = null,
    val usage: MyPlanUsageUi? = null,
    val trial: MyPlanTrialUi? = null,
    val receipts: List<MyPlanReceiptUi> = emptyList(),
    val receiptsError: UiText? = null,
    val loadMoreReceiptsError: UiText? = null,
    // Paginação de recibos (VUL-120): sem total no contrato do backend, "tem mais" é a
    // página ter vindo cheia. Começa `false` — antes da primeira página não há o que pedir.
    val hasMoreReceipts: Boolean = false,
    val isLoadingMoreReceipts: Boolean = false,
    val isReceiptsSheetOpen: Boolean = false,
    val isCancelSheetOpen: Boolean = false,
    val isCanceling: Boolean = false,
    val cancelError: UiText? = null,
    /** Loja que cobra (App Store ou Google Play): troca e cancelamento acontecem lá, não no backend. */
    val managingStore: SubscriptionProvider? = null,
    /**
     * Assinatura encerrada que já não dá acesso: o backend devolve a última, vencida, e a tela mostra
     * "Cancelado". Sem isto não havia como assinar de novo (a revisão da Apple não achou as compras).
     */
    val canResubscribe: Boolean = false,
    /**
     * Cancelada, mas o período pago ainda dá acesso: o "Reativar" aparece para reengajar. Na web
     * o backend reativa; na loja o botão leva à gestão da assinatura, onde a renovação se religa.
     */
    val canReactivate: Boolean = false,
    val isReactivating: Boolean = false,
    val reactivateError: UiText? = null,
    /** Fatura vencida do site em atraso: com ela a tela mostra "Pagar agora". */
    val payUrl: String? = null,
    /** Só cortesia, sem assinatura: o cartão aparece, mas não há cobrança, recibos nem gestão de plano pago. */
    val courtesyOnly: Boolean = false,
) {
    val managedByStore: Boolean get() = managingStore != null
}

@Immutable
data class MyPlanTrialUi(
    val status: TrialStatus,
    val endsAt: String?,
    val isOwner: Boolean,
    val canSubscribe: Boolean,
    val trialDays: Int = 21,
    /** Dias de calendário até o fim; só no teste ativo do dono. */
    val daysLeft: Int? = null,
    val usage: TrialUsage? = null,
    val scheduledCard: br.com.saqz.subscriptions.domain.trial.TrialSchedule? = null,
)

enum class MyPlanStatusTone { Active, PastDue, Canceled }

/** O card "PLANO ATUAL" do 8e. */
@Immutable
data class MyPlanCardUi(
    val name: String,
    val statusLabel: UiText,
    val statusTone: MyPlanStatusTone,
    val nextChargeDate: String?,
    // Só numa assinatura cancelada (achado do Codex no PR #93): `currentPeriodEnd` não é
    // cobrança futura nenhuma quando `canceledAt != null` — é até quando o acesso dura,
    // porque o cancelamento já parou a cobrança no Asaas. `nextChargeDate` fica nulo nesse
    // caso e este campo assume, com um rótulo diferente ("acesso garantido até").
    val accessUntilDate: String? = null,
    // `accessUntilDate` já passou: a tela diz que o acesso terminou, em vez de garanti-lo.
    val accessEnded: Boolean = false,
    val pendingNote: UiText? = null,
    // Cortesia (DEB-097): título próprio quando é só cortesia, linha do prazo e, se o plano da
    // cortesia manda no cartão, a nota de que a cobrança segue sendo a da assinatura paga.
    val titleOverride: UiText? = null,
    val courtesyNote: UiText? = null,
    val subscriptionNote: UiText? = null,
)

/** [progress] nulo é o plano sem limite de grupos (Quadra Cheia): a barra não desenha. */
@Immutable
data class MyPlanUsageUi(
    val ratioLabel: UiText,
    val progress: Float?,
    val helperText: UiText?,
)

@Immutable
data class MyPlanReceiptUi(val id: String, val dateLabel: String, val valueLabel: String)

sealed interface MyPlanIntent {
    data object Retry : MyPlanIntent
    /** Recarrega `/me` depois de voltar da troca de plano — o ViewModel sobrevive no back stack. */
    data object Refresh : MyPlanIntent
    data object OpenReceipts : MyPlanIntent
    data object DismissReceipts : MyPlanIntent
    data object RetryReceipts : MyPlanIntent
    data object LoadMoreReceipts : MyPlanIntent
    data object RetryLoadMore : MyPlanIntent
    data object OpenCancel : MyPlanIntent
    data object DismissCancel : MyPlanIntent
    data object ConfirmCancel : MyPlanIntent
    data object OpenChangePlan : MyPlanIntent
    data object Reactivate : MyPlanIntent
    data object OpenSubscribe : MyPlanIntent
    data object ManageStoreSubscription : MyPlanIntent
}

sealed interface MyPlanEffect {
    data object OpenChangePlan : MyPlanEffect
    data object OpenSubscribe : MyPlanEffect
    data object ManageStoreSubscription : MyPlanEffect
}
