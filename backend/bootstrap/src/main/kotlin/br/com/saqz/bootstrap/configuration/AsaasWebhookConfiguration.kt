package br.com.saqz.bootstrap.configuration

import br.com.saqz.subscriptions.adapter.input.http.AsaasWebhookController
import br.com.saqz.subscriptions.adapter.input.http.ReceiptController
import br.com.saqz.subscriptions.adapter.input.http.SubscriptionActorResolver
import br.com.saqz.subscriptions.adapter.input.http.SubscriptionCommandController
import br.com.saqz.subscriptions.adapter.output.asaas.AsaasClientSettings
import br.com.saqz.subscriptions.adapter.output.asaas.HttpAsaasGateway
import br.com.saqz.groups.adapter.output.jdbc.plan.JdbcOwnerPlanUsageLookup
import br.com.saqz.sharedkernel.subscription.OwnerPlanUsageLookup
import br.com.saqz.subscriptions.adapter.output.jdbc.JdbcAsaasIdempotencyStore
import br.com.saqz.subscriptions.adapter.output.jdbc.JdbcCreditCardTokenStore
import br.com.saqz.subscriptions.adapter.output.jdbc.JdbcSubscriptionEventStore
import br.com.saqz.subscriptions.application.AppStoreSubscriptionRepository
import br.com.saqz.subscriptions.application.AsaasGateway
import br.com.saqz.subscriptions.application.GooglePlaySubscriptionRepository
import br.com.saqz.subscriptions.application.AsaasIdempotencyStore
import br.com.saqz.subscriptions.application.CancelSubscription
import br.com.saqz.subscriptions.application.ReactivateSubscription
import br.com.saqz.subscriptions.application.ChangePlan
import br.com.saqz.subscriptions.application.CouponEligibilityLookup
import br.com.saqz.subscriptions.application.CouponRepository
import br.com.saqz.subscriptions.application.CreateSubscription
import br.com.saqz.subscriptions.application.CreditCardTokenStore
import br.com.saqz.subscriptions.application.ListReceipts
import br.com.saqz.subscriptions.application.ProcessAsaasWebhook
import br.com.saqz.subscriptions.application.RecoverUnconfirmedPayment
import br.com.saqz.subscriptions.application.SubscriptionEventStore
import br.com.saqz.subscriptions.application.SubscriptionRepository
import br.com.saqz.subscriptions.application.SubscriptionsTransactionRunner
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Conditional
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import java.time.Clock
import javax.sql.DataSource

/**
 * Webhook Asaas + cliente HTTP + write endpoints de assinatura. Só sobe quando o
 * token do webhook está configurado e não-vazio (`saqz.asaas.webhook-token` /
 * `SAQZ_ASAAS_WEBHOOK_TOKEN`), para não exigir chave Asaas nos testes que não
 * exercitam billing.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("spring.datasource.url")
@Conditional(AsaasWebhookTokenConfiguredCondition::class)
class AsaasWebhookConfiguration {
    @Bean
    fun asaasClientSettings(environment: Environment): AsaasClientSettings =
        AsaasClientSettings.fromProperties { key ->
            environment.getProperty(key) ?: System.getenv(key)
        }

    @Bean
    fun asaasIdempotencyStore(dataSource: DataSource): AsaasIdempotencyStore =
        JdbcAsaasIdempotencyStore(dataSource)

    @Bean
    fun asaasGateway(
        settings: AsaasClientSettings,
        store: AsaasIdempotencyStore,
    ): AsaasGateway = HttpAsaasGateway(settings, store)

    @Bean
    fun subscriptionEventStore(dataSource: DataSource): SubscriptionEventStore =
        JdbcSubscriptionEventStore(dataSource)

    @Bean
    fun creditCardTokenStore(dataSource: DataSource): CreditCardTokenStore =
        JdbcCreditCardTokenStore(dataSource)

    @Bean
    fun ownerPlanUsageLookup(dataSource: DataSource): OwnerPlanUsageLookup =
        JdbcOwnerPlanUsageLookup(dataSource)

    @Bean
    fun processAsaasWebhook(
        @Value("\${saqz.asaas.webhook-token}") webhookToken: String,
        events: SubscriptionEventStore,
        subscriptions: SubscriptionRepository,
        asaasGateway: AsaasGateway,
        transaction: SubscriptionsTransactionRunner,
        clock: Clock,
        coupons: CouponRepository,
    ) = ProcessAsaasWebhook(
        expectedToken = webhookToken,
        events = events,
        subscriptions = subscriptions,
        asaasGateway = asaasGateway,
        transaction = transaction,
        clock = clock,
        coupons = coupons,
    )

    @Bean
    fun recoverUnconfirmedPayment(
        subscriptions: SubscriptionRepository,
        asaasGateway: AsaasGateway,
        transaction: SubscriptionsTransactionRunner,
        clock: Clock,
        coupons: CouponRepository,
    ) = RecoverUnconfirmedPayment(subscriptions, asaasGateway, transaction, clock, coupons)

    @Bean
    fun asaasWebhookController(processAsaasWebhook: ProcessAsaasWebhook) =
        AsaasWebhookController(processAsaasWebhook)

    @Bean
    fun createSubscription(
        subscriptions: SubscriptionRepository,
        coupons: CouponRepository,
        asaasGateway: AsaasGateway,
        transaction: SubscriptionsTransactionRunner,
        clock: Clock,
        creditCardTokens: CreditCardTokenStore,
        usageLookup: OwnerPlanUsageLookup,
        appStoreSubscriptions: AppStoreSubscriptionRepository,
        googlePlaySubscriptions: GooglePlaySubscriptionRepository,
        couponEligibility: CouponEligibilityLookup,
        trials: br.com.saqz.subscriptions.application.OrganizerTrialRepository,
        prompts: br.com.saqz.subscriptions.application.TrialPromptStore,
    ) = CreateSubscription(
        subscriptions,
        coupons,
        asaasGateway,
        transaction,
        clock,
        usageLookup,
        creditCardTokens,
        appStoreSubscriptions,
        googlePlaySubscriptions,
        couponEligibility, trials, prompts,
    )

    @Bean
    fun changePlan(
        subscriptions: SubscriptionRepository,
        asaasGateway: AsaasGateway,
        usageLookup: OwnerPlanUsageLookup,
        coupons: CouponRepository,
        transaction: SubscriptionsTransactionRunner,
        clock: Clock,
    ) = ChangePlan(subscriptions, asaasGateway, usageLookup, coupons, transaction, clock)

    @Bean
    fun cancelSubscription(
        subscriptions: SubscriptionRepository,
        asaasGateway: AsaasGateway,
        transaction: SubscriptionsTransactionRunner,
        clock: Clock,
        schedules: br.com.saqz.subscriptions.application.TrialPromptStore,
    ) = CancelSubscription(subscriptions, asaasGateway, transaction, clock, schedules)

    @Bean
    fun reactivateSubscription(
        subscriptions: SubscriptionRepository,
        asaasGateway: AsaasGateway,
        transaction: SubscriptionsTransactionRunner,
        clock: Clock,
        coupons: CouponRepository,
        dataSource: DataSource,
        appStoreSubscriptions: AppStoreSubscriptionRepository,
        googlePlaySubscriptions: GooglePlaySubscriptionRepository,
    ) = ReactivateSubscription(
        subscriptions,
        asaasGateway,
        transaction,
        clock,
        coupons,
        JdbcCreditCardTokenStore(dataSource),
        appStoreSubscriptions,
        googlePlaySubscriptions,
    )

    @Bean
    fun listReceipts(
        events: SubscriptionEventStore,
        appStoreSubscriptions: AppStoreSubscriptionRepository,
        googlePlaySubscriptions: GooglePlaySubscriptionRepository,
    ) = ListReceipts(
        events,
        appStoreSubscriptions = appStoreSubscriptions,
        googlePlaySubscriptions = googlePlaySubscriptions,
    )

    @Bean
    fun subscriptionCommandController(
        actors: SubscriptionActorResolver,
        createSubscription: CreateSubscription,
        changePlan: ChangePlan,
        cancelSubscription: CancelSubscription,
        reactivateSubscription: ReactivateSubscription,
    ) = SubscriptionCommandController(actors, createSubscription, changePlan, cancelSubscription, reactivateSubscription)

    @Bean
    fun receiptController(
        actors: SubscriptionActorResolver,
        listReceipts: ListReceipts,
    ) = ReceiptController(actors, listReceipts)
}
