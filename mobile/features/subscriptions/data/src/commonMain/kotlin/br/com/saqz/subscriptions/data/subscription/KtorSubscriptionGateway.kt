package br.com.saqz.subscriptions.data.subscription

import br.com.saqz.domain.DataError
import br.com.saqz.domain.SaqzResult
import br.com.saqz.domain.ValidationDetails
import br.com.saqz.subscriptions.domain.subscription.*
import br.com.saqz.network.*
import io.ktor.http.HttpMethod
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
internal enum class PlanTransport { TITULAR, ORGANIZADOR, ILIMITADO }

@Serializable
internal enum class SubscriptionCycleTransport { MONTHLY, ANNUAL }

@Serializable
internal enum class SubscriptionStatusTransport { ACTIVE, PAST_DUE, CANCELED }

@Serializable
internal enum class SubscriptionProviderTransport { ASAAS, APP_STORE, GOOGLE_PLAY }

@Serializable
internal data class AppStoreProductIdsTransport(val monthly: String, val annual: String)

@Serializable
internal data class GooglePlayProductIdsTransport(
    val productId: String,
    val monthlyBasePlanId: String,
    val annualBasePlanId: String,
)

@Serializable
internal data class SubscriptionUsageTransport(
    val groupsUsed: Int,
    val groupsLimit: Int? = null,
)

@Serializable
internal data class CourtesyTransport(val plan: PlanTransport, val endsAt: String? = null)

@Serializable
internal data class MySubscriptionTransport(
    val status: SubscriptionStatusTransport,
    val entitled: Boolean,
    val plan: PlanTransport,
    val cycle: SubscriptionCycleTransport,
    val currentPeriodEnd: String,
    val usage: SubscriptionUsageTransport,
    val canceledAt: String? = null,
    val pendingPlan: PlanTransport? = null,
    val pendingPlanEffectiveAt: String? = null,
    // Backend anterior à App Store não manda o campo: toda assinatura dele é da web.
    val provider: SubscriptionProviderTransport = SubscriptionProviderTransport.ASAAS,
    val autoRenew: Boolean? = null,
    val paymentConfirmed: Boolean = true,
    val payUrl: String? = null,
    val courtesy: CourtesyTransport? = null,
)

@Serializable
internal data class PlanCatalogItemTransport(
    val id: PlanTransport,
    val monthlyPriceCents: Long,
    val annualPriceCents: Long,
    val maxGroups: Int? = null,
    val maxAthletes: Int? = null,
    val maxGamesPerWeek: Int? = null,
    val multiAdmin: Boolean,
    val reports: Boolean,
    val whatsappSla: Boolean,
    val appStoreProductIds: AppStoreProductIdsTransport? = null,
    val googlePlay: GooglePlayProductIdsTransport? = null,
)

@Serializable
internal data class ChangePlanRequestTransport(
    val requestId: String,
    val targetPlanId: PlanTransport,
)

@Serializable
internal data class ChangePlanTransport(
    val planId: PlanTransport,
    val pendingPlanId: PlanTransport? = null,
    val pendingPlanEffectiveAt: String? = null,
    val pendingUpgradePlanId: PlanTransport? = null,
    val status: SubscriptionStatusTransport,
    val chargedCents: Long? = null,
    val pixCopyPaste: String? = null,
    val invoiceUrl: String? = null,
    val pixQrCodeBase64: String? = null,
)

@Serializable
internal data class CanceledSubscriptionTransport(
    val status: SubscriptionStatusTransport,
    val canceledAt: String,
    val currentPeriodEnd: String,
)

@Serializable
internal data class ReactivatedSubscriptionTransport(
    val status: SubscriptionStatusTransport,
    val currentPeriodEnd: String,
)

@Serializable
internal data class ReceiptTransport(
    val asaasEventId: String,
    val asaasPaymentId: String? = null,
    val valueCents: Long? = null,
    val confirmedAt: String? = null,
    val processedAt: String,
)

@Serializable
internal data class ReceiptListTransport(val receipts: List<ReceiptTransport>)

class KtorSubscriptionGateway(
    private val network: AuthenticatedNetworkClient,
    private val json: Json = Json { explicitNulls = false; ignoreUnknownKeys = true },
    private val retryDelay: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
) : SubscriptionGateway {
    override suspend fun mySubscription() = retryTransport(RetrySafety.Read, delayMillis = retryDelay) {
        network.execute(HttpMethod.Get, "subscriptions/me", MySubscriptionTransport.serializer())
    }.mapSubscription { it.toDomain() }

    override suspend fun myCourtesy() = retryTransport(RetrySafety.Read, delayMillis = retryDelay) {
        network.execute(HttpMethod.Get, "subscriptions/me/courtesy", CourtesyTransport.serializer())
    }.mapSubscription { it.toDomain() }

    override suspend fun listPlans() = retryTransport(RetrySafety.Read, delayMillis = retryDelay) {
        network.execute(
            HttpMethod.Get,
            "plans",
            ListSerializer(PlanCatalogItemTransport.serializer()),
        )
    }.mapSubscription { items -> items.map(PlanCatalogItemTransport::toDomain) }

    override suspend fun changePlan(requestId: String, targetPlan: Plan) =
        retryTransport(RetrySafety.IdempotentWrite, delayMillis = retryDelay) {
            network.execute(
                HttpMethod.Post,
                "subscriptions/me/change-plan",
                ChangePlanTransport.serializer(),
                NetworkRequest(json.encodeToString(ChangePlanRequestTransport.serializer(), ChangePlanRequestTransport(
                    requestId = requestId,
                    targetPlanId = targetPlan.toTransport(),
                ))),
            )
        }.mapSubscription { it.toDomain() }

    override suspend fun cancel() = network.execute(
        HttpMethod.Post,
        "subscriptions/me/cancel",
        CanceledSubscriptionTransport.serializer(),
    ).mapSubscription { it.toDomain() }

    override suspend fun reactivate() = network.execute(
        HttpMethod.Post,
        "subscriptions/me/reactivate",
        ReactivatedSubscriptionTransport.serializer(),
    ).mapSubscription { ReactivatedSubscription(it.status.toDomain(), it.currentPeriodEnd) }

    override suspend fun receipts(limit: Int, offset: Int) =
        retryTransport(RetrySafety.Read, delayMillis = retryDelay) {
            network.execute(
                HttpMethod.Get,
                "subscriptions/me/receipts",
                ReceiptListTransport.serializer(),
                NetworkRequest(query = mapOf("limit" to limit.toString(), "offset" to offset.toString())),
            )
        }.mapSubscription { it.receipts.map(ReceiptTransport::toDomain) }
}

private inline fun <T, R> NetworkResult<T>.mapSubscription(mapper: (T) -> R): SaqzResult<R, SubscriptionError> =
    when (this) {
        is NetworkResult.Failure -> SaqzResult.Failure(error.toSubscriptionError())
        is NetworkResult.Success -> SaqzResult.Success(mapper(value))
    }

internal fun MySubscriptionTransport.toDomain() = MySubscription(
    status = status.toDomain(),
    entitled = entitled,
    plan = plan.toDomain(),
    cycle = cycle.toDomain(),
    currentPeriodEnd = currentPeriodEnd,
    usage = usage.toDomain(),
    canceledAt = canceledAt,
    pendingPlan = pendingPlan?.toDomain(),
    pendingPlanEffectiveAt = pendingPlanEffectiveAt,
    provider = when (provider) {
        SubscriptionProviderTransport.ASAAS -> SubscriptionProvider.Asaas
        SubscriptionProviderTransport.APP_STORE -> SubscriptionProvider.AppStore
        SubscriptionProviderTransport.GOOGLE_PLAY -> SubscriptionProvider.GooglePlay
    },
    autoRenew = autoRenew,
    paymentConfirmed = paymentConfirmed,
    payUrl = payUrl,
    courtesy = courtesy?.toDomain(),
)

private fun CourtesyTransport.toDomain() = Courtesy(plan.toDomain(), endsAt)

private fun PlanCatalogItemTransport.toDomain() = PlanCatalogItem(
    id = id.toDomain(),
    monthlyPriceCents = monthlyPriceCents,
    annualPriceCents = annualPriceCents,
    maxGroups = maxGroups,
    maxAthletes = maxAthletes,
    maxGamesPerWeek = maxGamesPerWeek,
    multiAdmin = multiAdmin,
    reports = reports,
    whatsappSla = whatsappSla,
    appStoreProductIds = appStoreProductIds?.let { AppStoreProductIds(monthly = it.monthly, annual = it.annual) },
    googlePlay = googlePlay?.let {
        GooglePlayProductIds(
            productId = it.productId,
            monthlyBasePlanId = it.monthlyBasePlanId,
            annualBasePlanId = it.annualBasePlanId,
        )
    },
)

private fun ChangePlanTransport.toDomain() = ChangedPlan(
    plan = planId.toDomain(),
    pendingPlan = pendingPlanId?.toDomain(),
    pendingPlanEffectiveAt = pendingPlanEffectiveAt,
    pendingUpgradePlan = pendingUpgradePlanId?.toDomain(),
    status = status.toDomain(),
    chargedCents = chargedCents,
    pixCopyPaste = pixCopyPaste,
    invoiceUrl = invoiceUrl,
    pixQrCodeBase64 = pixQrCodeBase64,
)

private fun SubscriptionUsageTransport.toDomain() = SubscriptionUsage(groupsUsed, groupsLimit)

private fun CanceledSubscriptionTransport.toDomain() =
    CanceledSubscription(status.toDomain(), canceledAt, currentPeriodEnd)

private fun ReceiptTransport.toDomain() = Receipt(asaasEventId, asaasPaymentId, valueCents, confirmedAt, processedAt)

private fun PlanTransport.toDomain() = when (this) {
    PlanTransport.TITULAR -> Plan.Titular
    PlanTransport.ORGANIZADOR -> Plan.Organizador
    PlanTransport.ILIMITADO -> Plan.Ilimitado
}

private fun Plan.toTransport() = when (this) {
    Plan.Titular -> PlanTransport.TITULAR
    Plan.Organizador -> PlanTransport.ORGANIZADOR
    Plan.Ilimitado -> PlanTransport.ILIMITADO
}

private fun SubscriptionCycleTransport.toDomain() = when (this) {
    SubscriptionCycleTransport.MONTHLY -> SubscriptionCycle.Monthly
    SubscriptionCycleTransport.ANNUAL -> SubscriptionCycle.Annual
}

private fun SubscriptionStatusTransport.toDomain() = when (this) {
    SubscriptionStatusTransport.ACTIVE -> SubscriptionStatus.Active
    SubscriptionStatusTransport.PAST_DUE -> SubscriptionStatus.PastDue
    SubscriptionStatusTransport.CANCELED -> SubscriptionStatus.Canceled
}

internal fun NetworkError.toSubscriptionError(): SubscriptionError = when (this) {
    is NetworkError.ApiProblemError -> when {
        problem.code == "VALIDATION_FAILED" -> SubscriptionError.Validation(
            DataError.Validation(
                ValidationDetails(
                    globalMessages = emptyList(),
                    fieldMessages = problem.fieldErrors.orEmpty(),
                ),
            ),
        )
        problem.code == "SUBSCRIPTION_NOT_FOUND" -> SubscriptionError.NotFound
        problem.code == "SUBSCRIPTION_CONFLICT" -> SubscriptionError.Conflict
        problem.code == "DOWNGRADE_BLOCKED" -> SubscriptionError.DowngradeBlocked
        else -> SubscriptionError.Data(problem.status.toDataError())
    }
    is NetworkError.HttpStatus -> SubscriptionError.Data(status.toDataError())
    NetworkError.Timeout -> SubscriptionError.Data(DataError.Timeout)
    NetworkError.Connectivity -> SubscriptionError.Data(DataError.Connectivity)
    NetworkError.InvalidResponse -> SubscriptionError.Data(DataError.InvalidResponse)
    NetworkError.PayloadTooLarge -> SubscriptionError.Data(DataError.PayloadTooLarge)
    NetworkError.Unavailable -> SubscriptionError.Data(DataError.Server)
    NetworkError.Unknown -> SubscriptionError.Data(DataError.Unknown)
}

internal fun Int.toDataError() = when (this) {
    401 -> DataError.Unauthenticated
    403 -> DataError.Forbidden
    404 -> DataError.NotFound
    409 -> DataError.Conflict
    413 -> DataError.PayloadTooLarge
    in 500..599 -> DataError.Server
    else -> DataError.Unknown
}
