package br.com.saqz.subscriptions.application

import br.com.saqz.sharedkernel.subscription.OwnerPlanUsageLookup
import br.com.saqz.subscriptions.application.SubscriptionPricing.discountedPriceCents
import br.com.saqz.subscriptions.application.SubscriptionPricing.initialPeriodEnd
import br.com.saqz.subscriptions.domain.Coupon
import br.com.saqz.subscriptions.domain.CouponRedemption
import br.com.saqz.subscriptions.domain.Plan
import br.com.saqz.subscriptions.domain.Subscription
import br.com.saqz.subscriptions.domain.SubscriptionCycle
import br.com.saqz.subscriptions.domain.SubscriptionStatus
import java.time.Clock
import java.time.Instant
import java.util.UUID

data class CreateSubscriptionCommand(
    val ownerUserId: UUID,
    val requestId: UUID,
    val plan: Plan,
    val cycle: SubscriptionCycle,
    val billingType: AsaasBillingType,
    val name: String,
    val email: String,
    val cpfCnpj: String,
    val couponCode: String? = null,
    /** Obrigatórios (validados em [CreateSubscription.execute]) quando billingType é CREDIT_CARD. */
    val creditCard: CreditCardDetails? = null,
    val creditCardHolderInfo: CreditCardHolderInfo? = null,
    /** IP do pagador — resolvido pelo controller a partir da request, nunca enviado pelo cliente. */
    val remoteIp: String? = null,
    val authorizedDue: java.time.LocalDate? = null,
    val authorizedCents: Long? = null,
)

sealed interface CreateSubscriptionResult {
    data class Success(
        val subscription: Subscription,
        val billingType: AsaasBillingType,
        val pixCopyPaste: String?,
        val pixQrCodeBase64: String?,
        val invoiceUrl: String?,
    ) : CreateSubscriptionResult

    data object PlanDoesNotFitUsage : CreateSubscriptionResult
    data object AlreadySubscribed : CreateSubscriptionResult
    data object CouponNotFound : CreateSubscriptionResult
    data object CouponExpired : CreateSubscriptionResult
    data object CouponAlreadyRedeemed : CreateSubscriptionResult
    data object CouponNotEligible : CreateSubscriptionResult
    data object CouponExhausted : CreateSubscriptionResult
    data object CouponNotValidForPlan : CreateSubscriptionResult
    data object InvalidCustomerDetails : CreateSubscriptionResult
    data class InvalidCreditCardDetails(val fieldErrors: Map<String, List<String>>) : CreateSubscriptionResult

    /**
     * Cartão recusado pela Asaas. `reason` é o código de recusa da Asaas repassado como veio
     * (ex.: "invalid_creditCard") — contrato pinado com o mobile (VUL-196), não inventar um
     * enum próprio aqui. `asaasDescription` já vem em PT-BR da Asaas.
     */
    data class CardDeclined(val reason: String, val asaasDescription: String) : CreateSubscriptionResult

    /** A Asaas não aceita a forma de pagamento nesta conta (ex.: Pix sem chave) — nada foi gravado. */
    data class PaymentMethodUnavailable(val billingType: AsaasBillingType) : CreateSubscriptionResult

    /** An unconfirmed subscription is pending for a DIFFERENT plan/cycle than this request. */
    data object PendingCheckoutMismatch : CreateSubscriptionResult
}

class CreateSubscription(
    private val subscriptions: SubscriptionRepository,
    private val coupons: CouponRepository,
    private val asaasGateway: AsaasGateway,
    private val transaction: SubscriptionsTransactionRunner,
    private val clock: Clock,
    private val usageLookup: OwnerPlanUsageLookup,
    private val creditCardTokens: CreditCardTokenStore = CreditCardTokenStore { _, _, _, _ -> },
    private val appStoreSubscriptions: AppStoreSubscriptionRepository? = null,
    private val googlePlaySubscriptions: GooglePlaySubscriptionRepository? = null,
    private val couponEligibility: CouponEligibilityLookup? = null,
    private val trials: OrganizerTrialRepository? = null,
    private val prompts: TrialPromptStore? = null,
) {
    private val recoverUnconfirmed = RecoverUnconfirmedPayment(
        subscriptions,
        asaasGateway,
        transaction,
        clock,
    )
    fun execute(command: CreateSubscriptionCommand): CreateSubscriptionResult {
        val name = command.name.trim()
        val email = command.email.trim()
        val cpfDigits = command.cpfCnpj.filter { it.isDigit() }
        if (name.isBlank() || !isValidEmail(email) || !isValidCpfCnpj(cpfDigits)) {
            return CreateSubscriptionResult.InvalidCustomerDetails
        }
        if (command.billingType == AsaasBillingType.CREDIT_CARD) {
            val fieldErrors = validateCreditCard(command)
            if (fieldErrors.isNotEmpty()) return CreateSubscriptionResult.InvalidCreditCardDetails(fieldErrors)
        }

        val now = clock.instant()
        // Assinante pela App Store ou pelo Google Play não compra de novo na web: seriam duas
        // cobranças pelo mesmo acesso.
        if (appStoreSubscriptions?.findByOwner(command.ownerUserId)?.any { it.isEntitlingAt(now) } == true ||
            googlePlaySubscriptions?.findByOwner(command.ownerUserId)?.any { it.isEntitlingAt(now) } == true
        ) {
            return CreateSubscriptionResult.AlreadySubscribed
        }

        // Commit local row first (Asaas side effects + insert/reactivate). Checkout is best-effort after.
        // Coupon resolution only runs for a genuinely new Asaas subscription (new or reactivated) — an
        // unconfirmed subscription being recovered must not re-check redemption, since it was already
        // recorded on the first attempt and would wrongly fail the retry.
        val outcome = try {
            transaction.inTransaction {
                subscriptions.lockOwner(command.ownerUserId)
                val existing = subscriptions.findByOwnerUserIdForUpdate(command.ownerUserId)
                val scheduled = prompts?.schedule(command.ownerUserId)
                val due = command.authorizedDue
                if (scheduled != null) {
                    if (existing == null || scheduled.firstDue != due || scheduled.priceCents != command.authorizedCents ||
                        existing.plan != command.plan || existing.cycle != command.cycle
                    ) return@inTransaction CommitOutcome.Rejected(CreateSubscriptionResult.PendingCheckoutMismatch)
                    return@inTransaction CommitOutcome.Committed(existing)
                }
                if (due != null) {
                    val trial = trials?.find(command.ownerUserId)
                    if (trial == null || !trial.isActiveAt(clock.instant()) || prompts == null ||
                        due != trial.endsAt.atZone(TRIAL_ZONE).toLocalDate().plusDays(1) ||
                        command.billingType != AsaasBillingType.CREDIT_CARD ||
                        existing != null && existing.status != SubscriptionStatus.CANCELED
                    ) return@inTransaction CommitOutcome.Rejected(CreateSubscriptionResult.PendingCheckoutMismatch)
                }
                when {
                    existing == null -> newSubscriptionOutcome(command, now) { c, v ->
                        createNew(command, name, email, cpfDigits, c, v, now)
                    }
                    existing.status == SubscriptionStatus.CANCELED ->
                        newSubscriptionOutcome(command, now) { c, v ->
                            reactivate(existing, command, name, email, cpfDigits, c, v, now)
                        }
                    existing.firstConfirmedAt == null ->
                        // Legacy rows predating billingType have it null — only enforce the match once
                        // we actually know what the existing charge's billing type was.
                        if (existing.plan == command.plan &&
                            existing.cycle == command.cycle &&
                            (existing.billingType == null || existing.billingType == command.billingType)
                        ) {
                            CommitOutcome.Committed(existing, reusedUnconfirmed = true)
                        } else {
                            CommitOutcome.Rejected(CreateSubscriptionResult.PendingCheckoutMismatch)
                        }
                    else -> CommitOutcome.Committed(existing) // confirmed active/past_due — AlreadySubscribed after commit
                }
            }
        } catch (ex: CardDeclinedException) {
            return CreateSubscriptionResult.CardDeclined(reason = ex.asaasCode, asaasDescription = ex.asaasDescription)
        } catch (ex: PaymentMethodUnavailableException) {
            return CreateSubscriptionResult.PaymentMethodUnavailable(ex.billingType)
        }

        val committedOutcome = when (outcome) {
            is CommitOutcome.Rejected -> return outcome.result
            is CommitOutcome.Committed -> outcome
        }
        val committed = committedOutcome.subscription

        if (command.authorizedDue != null) {
            return CreateSubscriptionResult.Success(committed, AsaasBillingType.CREDIT_CARD, null, null, null)
        }
        if (committed.status != SubscriptionStatus.CANCELED &&
            committed.firstConfirmedAt == null
        ) {
            return unconfirmedCheckout(
                committed = committed,
                command = command,
                name = name,
                email = email,
                cpfDigits = cpfDigits,
                now = now,
                allowReplace = committedOutcome.reusedUnconfirmed,
            )
        }

        return CreateSubscriptionResult.AlreadySubscribed
    }

    private fun newSubscriptionOutcome(
        command: CreateSubscriptionCommand,
        now: Instant,
        create: (Coupon?, Long) -> Subscription,
    ): CommitOutcome {
        val usage = usageLookup.usageFor(command.ownerUserId)
        if ((command.plan.maxGroups != null && usage.ownedGroupCount > command.plan.maxGroups) ||
            (command.plan.maxAthletes != null && usage.largestGroupAthleteCount > command.plan.maxAthletes)
        ) return CommitOutcome.Rejected(CreateSubscriptionResult.PlanDoesNotFitUsage)
        val couponOutcome = resolveCoupon(command.couponCode, command.ownerUserId, now, command.plan, command.cycle)
        if (couponOutcome is CouponOutcome.Failure) return CommitOutcome.Rejected(couponOutcome.result)
        val coupon = (couponOutcome as CouponOutcome.Ok).coupon
        val valueCents = discountedPriceCents(command.plan, command.cycle, coupon)
        if (command.authorizedDue != null && command.authorizedCents != valueCents) {
            return CommitOutcome.Rejected(CreateSubscriptionResult.PendingCheckoutMismatch)
        }
        return CommitOutcome.Committed(create(coupon, valueCents))
    }

    /**
     * Checkout ainda não pago: reaproveita a cobrança da Asaas se ela existir. Se as
     * cobranças foram apagadas, ou se o cupom só entrou depois, cria uma assinatura
     * nova com o valor certo — senão o front mostra desconto e a Asaas cobra o cheio.
     */
    private fun unconfirmedCheckout(
        committed: Subscription,
        command: CreateSubscriptionCommand,
        name: String,
        email: String,
        cpfDigits: String,
        now: Instant,
        allowReplace: Boolean,
    ): CreateSubscriptionResult {
        val checkout = resolveCheckout(committed)
        if (checkout.subscription.firstConfirmedAt != null) {
            return successOf(checkout, command.billingType)
        }
        if (!allowReplace || !shouldReplaceCheckout(committed, command, checkout)) {
            return successOf(checkout, command.billingType)
        }
        val couponOutcome = couponForReplace(committed, command, now)
        if (couponOutcome is CouponOutcome.Failure) return couponOutcome.result
        val coupon = (couponOutcome as CouponOutcome.Ok).coupon
        val replaced = try {
            transaction.inTransaction {
                subscriptions.lockOwner(command.ownerUserId)
                replaceUnconfirmed(committed, command, name, email, cpfDigits, coupon, now)
            }
        } catch (ex: CardDeclinedException) {
            return CreateSubscriptionResult.CardDeclined(reason = ex.asaasCode, asaasDescription = ex.asaasDescription)
        } catch (ex: PaymentMethodUnavailableException) {
            return CreateSubscriptionResult.PaymentMethodUnavailable(ex.billingType)
        }
        return successOf(resolveCheckout(replaced), command.billingType)
    }

    private fun shouldReplaceCheckout(
        existing: Subscription,
        command: CreateSubscriptionCommand,
        checkout: Checkout,
    ): Boolean {
        if (checkout.paymentLookupFailed) return false
        val couponPending = !command.couponCode.isNullOrBlank() && existing.couponId == null
        return couponPending || !checkout.hasPayment
    }

    private fun successOf(checkout: Checkout, billingType: AsaasBillingType) =
        CreateSubscriptionResult.Success(
            subscription = checkout.subscription,
            billingType = billingType,
            pixCopyPaste = checkout.pixCopyPaste,
            pixQrCodeBase64 = checkout.pixQrCodeBase64,
            invoiceUrl = checkout.invoiceUrl,
        )

    private sealed interface CommitOutcome {
        data class Committed(
            val subscription: Subscription,
            val reusedUnconfirmed: Boolean = false,
        ) : CommitOutcome
        data class Rejected(val result: CreateSubscriptionResult) : CommitOutcome
    }

    private fun createNew(
        command: CreateSubscriptionCommand,
        name: String,
        email: String,
        cpfDigits: String,
        coupon: Coupon?,
        valueCents: Long,
        now: Instant,
    ): Subscription {
        val customerId = asaasGateway.createCustomer(command.ownerUserId, name, email, cpfDigits)
        val creation = createAsaasSubscription(command, customerId, valueCents)
        val subscription = blankSubscription(
            ownerUserId = command.ownerUserId,
            plan = command.plan,
            cycle = command.cycle,
            customerId = customerId,
            asaasSubscriptionId = creation.asaasSubscriptionId,
            billingType = command.billingType,
            now = command.authorizedDue?.atStartOfDay(TRIAL_ZONE)?.toInstant() ?: now,
            coupon = coupon,
        )
        subscriptions.insert(subscription)
        command.authorizedDue?.let { due ->
            requireNotNull(prompts).record(command.ownerUserId, creation.asaasSubscriptionId, due, valueCents, now)
        }
        persistCreditCardToken(creation)
        if (coupon != null) {
            coupons.saveRedemption(CouponRedemption(coupon.id, command.ownerUserId, now))
        }
        return subscription
    }

    private fun createAsaasSubscription(
        command: CreateSubscriptionCommand,
        customerId: String,
        valueCents: Long,
        idempotencyKey: String = "subscription-create:${command.ownerUserId}:${command.requestId}",
    ): AsaasSubscriptionCreation =
        if (command.authorizedDue != null) {
            val reference = "${command.ownerUserId}:${command.requestId}:${command.plan}:${command.cycle}:$valueCents:${command.authorizedDue}"
            val key = "trial:${UUID.nameUUIDFromBytes(reference.toByteArray())}"
            asaasGateway.scheduleCard(customerId, command, valueCents, key, command.authorizedDue)
        } else asaasGateway.createSubscription(
            asaasCustomerId = customerId,
            plan = command.plan,
            cycle = command.cycle,
            valueCents = valueCents,
            billingType = command.billingType,
            idempotencyKey = idempotencyKey,
            creditCard = command.creditCard,
            creditCardHolderInfo = command.creditCardHolderInfo,
            remoteIp = command.remoteIp,
        )

    /**
     * Roda em toda criação/reativação, com ou sem cartão: a linha de `subscriptions` é reaproveitada
     * por owner, então uma reativação em PIX depois de uma assinatura de cartão cancelada precisa
     * limpar o token/last4/brand antigos — senão ficam órfãos, apontando para um cartão que não tem
     * mais nenhuma relação com o `asaasSubscriptionId` atual (achado do Codex no PR #179).
     */
    private fun persistCreditCardToken(creation: AsaasSubscriptionCreation) {
        val card = creation.creditCard
        creditCardTokens.save(creation.asaasSubscriptionId, card?.token, card?.lastFourDigits, card?.brand)
    }

    private fun reactivate(
        existing: Subscription,
        command: CreateSubscriptionCommand,
        name: String,
        email: String,
        cpfDigits: String,
        coupon: Coupon?,
        valueCents: Long,
        now: Instant,
    ): Subscription {
        val customerId = asaasGateway.createCustomer(command.ownerUserId, name, email, cpfDigits)
        val creation = createAsaasSubscription(command, customerId, valueCents)
        val reactivated = blankSubscription(
            ownerUserId = command.ownerUserId,
            plan = command.plan,
            cycle = command.cycle,
            customerId = customerId,
            asaasSubscriptionId = creation.asaasSubscriptionId,
            billingType = command.billingType,
            now = command.authorizedDue?.atStartOfDay(TRIAL_ZONE)?.toInstant() ?: now,
            coupon = coupon,
        )
        subscriptions.save(reactivated)
        command.authorizedDue?.let { due ->
            requireNotNull(prompts).record(command.ownerUserId, creation.asaasSubscriptionId, due, valueCents, now)
        }
        persistCreditCardToken(creation)
        if (coupon != null && !coupons.hasRedemption(coupon.id, command.ownerUserId)) {
            coupons.saveRedemption(CouponRedemption(coupon.id, command.ownerUserId, now))
        }
        return reactivated
    }

    private fun replaceUnconfirmed(
        existing: Subscription,
        command: CreateSubscriptionCommand,
        name: String,
        email: String,
        cpfDigits: String,
        coupon: Coupon?,
        now: Instant,
    ): Subscription {
        val valueCents = discountedPriceCents(command.plan, command.cycle, coupon)
        runCatching { asaasGateway.cancelSubscription(existing.asaasSubscriptionId) }
        val customerId = existing.asaasCustomerId.ifBlank {
            asaasGateway.createCustomer(command.ownerUserId, name, email, cpfDigits)
        }
        val creation = createAsaasSubscription(
            command,
            customerId,
            valueCents,
            idempotencyKey = "subscription-replace:${command.ownerUserId}:${existing.asaasSubscriptionId}",
        )
        val replaced = blankSubscription(
            ownerUserId = command.ownerUserId,
            plan = command.plan,
            cycle = command.cycle,
            customerId = customerId,
            asaasSubscriptionId = creation.asaasSubscriptionId,
            billingType = command.billingType,
            now = now,
            coupon = coupon,
        )
        subscriptions.save(replaced)
        persistCreditCardToken(creation)
        if (coupon != null && !coupons.hasRedemption(coupon.id, command.ownerUserId)) {
            coupons.saveRedemption(CouponRedemption(coupon.id, command.ownerUserId, now))
        }
        return replaced
    }

    private fun couponForReplace(
        existing: Subscription,
        command: CreateSubscriptionCommand,
        now: Instant,
    ): CouponOutcome {
        if (existing.couponId != null) {
            return CouponOutcome.Ok(coupons.findById(existing.couponId))
        }
        return resolveCoupon(command.couponCode, command.ownerUserId, now, command.plan, command.cycle)
    }

    private fun blankSubscription(
        ownerUserId: UUID,
        plan: Plan,
        cycle: SubscriptionCycle,
        customerId: String,
        asaasSubscriptionId: String,
        billingType: AsaasBillingType,
        now: Instant,
        coupon: Coupon?,
    ) = Subscription(
        ownerUserId = ownerUserId,
        plan = plan,
        cycle = cycle,
        asaasCustomerId = customerId,
        asaasSubscriptionId = asaasSubscriptionId,
        billingType = billingType,
        currentPeriodEnd = initialPeriodEnd(now, cycle),
        status = SubscriptionStatus.PAST_DUE,
        pastDueSince = now,
        canceledAt = null,
        pendingPlan = null,
        pendingPlanEffectiveAt = null,
        couponId = coupon?.id,
        couponCyclesRemaining = coupon?.durationCycles,
        firstConfirmedAt = null,
        pendingUpgradePlan = null,
        pendingUpgradeChargeId = null,
    )

    private sealed interface CouponOutcome {
        data class Ok(val coupon: Coupon?) : CouponOutcome
        data class Failure(val result: CreateSubscriptionResult) : CouponOutcome
    }

    private fun resolveCoupon(code: String?, ownerUserId: UUID, now: Instant, plan: Plan, cycle: SubscriptionCycle): CouponOutcome {
        if (code.isNullOrBlank()) return CouponOutcome.Ok(null)
        val coupon = coupons.findByCode(code.trim())
            ?: return CouponOutcome.Failure(CreateSubscriptionResult.CouponNotFound)
        val validUntil = coupon.validUntil
        if ((validUntil != null && validUntil.isBefore(now)) || coupon.endedAt?.isAfter(now) == false) {
            return CouponOutcome.Failure(CreateSubscriptionResult.CouponExpired)
        }
        if (!coupon.covers(plan, cycle)) return CouponOutcome.Failure(CreateSubscriptionResult.CouponNotValidForPlan)
        if (coupons.hasRedemption(coupon.id, ownerUserId)) {
            return CouponOutcome.Failure(CreateSubscriptionResult.CouponAlreadyRedeemed)
        }
        val max = coupon.maxUses
        if (max != null && coupons.countRedemptions(coupon.id) >= max) {
            return CouponOutcome.Failure(CreateSubscriptionResult.CouponExhausted)
        }
        if (CouponCampaignRules.eligibility(coupon, ownerUserId, couponEligibility) == CouponCampaignRules.Eligibility.NotEligible) {
            return CouponOutcome.Failure(CreateSubscriptionResult.CouponNotEligible)
        }
        return CouponOutcome.Ok(coupon)
    }

    private data class Checkout(
        val subscription: Subscription,
        val pixCopyPaste: String?,
        val pixQrCodeBase64: String?,
        val invoiceUrl: String?,
        val paymentLookupFailed: Boolean = false,
        val hasPayment: Boolean = false,
    )

    /**
     * Recupera a cobranca que ja existe no Asaas para uma assinatura ainda nao confirmada.
     *
     * O webhook e push e acontece uma vez so: se a entrega se perdeu, ninguem mais avisa que a
     * cobranca foi paga. Por isso aqui se pergunta o estado direto ao Asaas antes de oferecer
     * pagamento — sem isso o usuario e convidado a pagar de novo algo que ja pagou.
     *
     * Enriquecimento continua best-effort (falha de rede nao pode derrubar um create que ja
     * comitou), mas o `invoiceUrl` agora sai do mesmo GET do status: se o Pix nao puder ser
     * regerado, a cobranca ainda chega ao usuario pelo boleto/fatura em vez de sumir.
     */
    private fun resolveCheckout(committed: Subscription): Checkout {
        val recovered = recoverUnconfirmed.recoverIfPaid(committed)
        if (recovered.firstConfirmedAt != null) {
            return Checkout(recovered, null, null, null)
        }
        val paymentIdResult = runCatching {
            asaasGateway.findLatestPaymentIdForSubscription(committed.asaasSubscriptionId)
        }
        if (paymentIdResult.isFailure) {
            return Checkout(committed, null, null, null, paymentLookupFailed = true)
        }
        val paymentId = paymentIdResult.getOrNull() ?: return Checkout(committed, null, null, null)
        val payment = runCatching { asaasGateway.findPayment(paymentId) }.getOrNull()
        val pix = runCatching { asaasGateway.regeneratePixPayload(paymentId) }.getOrNull()
        val invoice = payment?.invoiceUrl
            ?: runCatching { asaasGateway.findPaymentInvoiceUrl(paymentId) }.getOrNull()
        return Checkout(
            committed,
            pixCopyPaste = pix?.payload,
            pixQrCodeBase64 = pix?.encodedImage,
            invoiceUrl = invoice,
            hasPayment = true,
        )
    }

    private fun isValidEmail(email: String): Boolean =
        email.length in 3..254 && email.contains('@') && email.indexOf('@') in 1 until email.lastIndex

    private fun isValidCpfCnpj(digits: String): Boolean =
        digits.length == 11 || digits.length == 14

    /**
     * Validação de presença/formato na borda — 400 com o campo, nunca 500 por dado faltando lá
     * na frente na chamada à Asaas. Não valida Luhn do número: isso é da tela de captura (mobile,
     * ticket seguinte); aqui é só sanidade de formato para não estourar na Asaas.
     */
    private fun validateCreditCard(command: CreateSubscriptionCommand): Map<String, List<String>> {
        val errors = mutableMapOf<String, MutableList<String>>()
        fun fail(field: String, message: String) {
            errors.getOrPut(field) { mutableListOf() }.add(message)
        }

        val card = command.creditCard
        if (card == null) {
            fail("creditCard", "is required for CREDIT_CARD billing")
        } else {
            if (card.holderName.isBlank()) fail("creditCard.holderName", "is required")
            if (card.number.filter { it.isDigit() }.length !in 13..19) {
                fail("creditCard.number", "must have 13 to 19 digits")
            }
            if (!card.expiryMonth.matches(EXPIRY_MONTH_PATTERN)) {
                fail("creditCard.expiryMonth", "must be 2 digits between 01 and 12")
            }
            if (!card.expiryYear.matches(FOUR_DIGITS_PATTERN)) fail("creditCard.expiryYear", "must have 4 digits")
            if (!card.ccv.matches(CCV_PATTERN)) fail("creditCard.ccv", "must have 3 or 4 digits")
        }

        val holder = command.creditCardHolderInfo
        if (holder == null) {
            fail("creditCardHolderInfo", "is required for CREDIT_CARD billing")
        } else {
            if (holder.name.isBlank()) fail("creditCardHolderInfo.name", "is required")
            if (!isValidEmail(holder.email.trim())) fail("creditCardHolderInfo.email", "must be a valid email")
            if (!isValidCpfCnpj(holder.cpfCnpj.filter { it.isDigit() })) {
                fail("creditCardHolderInfo.cpfCnpj", "must have 11 (CPF) or 14 (CNPJ) digits")
            }
            if (holder.postalCode.filter { it.isDigit() }.length != 8) {
                fail("creditCardHolderInfo.postalCode", "must have 8 digits")
            }
            if (holder.addressNumber.isBlank()) fail("creditCardHolderInfo.addressNumber", "is required")
            if (holder.phone.filter { it.isDigit() }.length < 10) {
                fail("creditCardHolderInfo.phone", "must be a valid phone number")
            }
        }

        if (command.remoteIp.isNullOrBlank()) fail("remoteIp", "is required for CREDIT_CARD billing")

        return errors
    }

    private companion object {
        val EXPIRY_MONTH_PATTERN = Regex("^(0[1-9]|1[0-2])$")
        val FOUR_DIGITS_PATTERN = Regex("^\\d{4}$")
        val CCV_PATTERN = Regex("^\\d{3,4}$")
    }
}
