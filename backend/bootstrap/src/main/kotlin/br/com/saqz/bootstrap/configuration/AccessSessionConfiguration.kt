package br.com.saqz.bootstrap.configuration

import br.com.saqz.groups.adapter.input.http.AccessGroupController
import br.com.saqz.groups.adapter.input.http.AthleteController
import br.com.saqz.groups.adapter.input.http.AccessGroupListController
import br.com.saqz.groups.adapter.input.http.AccessGroupReadController
import br.com.saqz.groups.adapter.input.http.AccessGroupSettingsController
import br.com.saqz.groups.adapter.input.http.AccessInviteManagementController
import br.com.saqz.groups.adapter.input.http.AccessInviteRedemptionController
import br.com.saqz.groups.adapter.input.http.AccessInvitePreviewController
import br.com.saqz.groups.adapter.input.http.AccessMembershipController
import br.com.saqz.groups.adapter.input.http.AccessEntryRequestController
import br.com.saqz.groups.adapter.input.http.AttendanceShareController
import br.com.saqz.access.adapter.input.http.AccessSessionController
import br.com.saqz.access.adapter.input.http.AppOnboardingController
import br.com.saqz.access.adapter.input.http.EmailVerificationController
import br.com.saqz.access.adapter.input.http.PasswordResetController
import br.com.saqz.access.adapter.output.jdbc.passwordreset.JdbcPasswordResetRepository
import br.com.saqz.access.adapter.input.http.PhoneConfirmationController
import br.com.saqz.access.adapter.output.jdbc.session.JdbcPhoneConfirmationStore
import br.com.saqz.access.application.emailverification.ConfirmAccountPhone
import br.com.saqz.access.application.emailverification.PhoneConfirmationStore
import br.com.saqz.access.application.emailverification.RequestEmailVerification
import br.com.saqz.groups.application.communication.NotificationWhatsAppSender
import org.springframework.beans.factory.ObjectProvider
import br.com.saqz.access.application.emailverification.VerificationLinkGenerator
import br.com.saqz.access.application.emailverification.VerificationLinkMailer
import br.com.saqz.access.application.emailverification.VerificationSendLog
import br.com.saqz.access.application.passwordreset.PasswordAccounts
import br.com.saqz.access.application.passwordreset.PasswordChangedNotifier
import br.com.saqz.access.application.passwordreset.PasswordReset
import br.com.saqz.access.application.passwordreset.ResetCodeNotifier
import br.com.saqz.access.application.passwordreset.ResetSecretHasher
import br.com.saqz.access.application.passwordreset.SecureResetSecrets
import com.google.firebase.FirebaseApp
import org.slf4j.LoggerFactory
import br.com.saqz.groups.adapter.output.crypto.JcaSecureTokenGenerator
import br.com.saqz.groups.adapter.output.jdbc.attendance.share.JdbcAttendanceLinkRepository
import br.com.saqz.groups.adapter.output.jdbc.group.create.JdbcGroupCreationRepository
import br.com.saqz.groups.adapter.output.jdbc.group.delete.JdbcGroupDeletionRepository
import br.com.saqz.groups.adapter.output.jdbc.group.read.JdbcGroupReadRepository
import br.com.saqz.groups.adapter.output.jdbc.group.read.JdbcGroupSummariesReadRepository
import br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupSettingsRepository
import br.com.saqz.groups.adapter.output.jdbc.photo.JdbcGroupPhotoRepository
import br.com.saqz.groups.adapter.output.jdbc.photo.JdbcMemberPhotoDirectory
import br.com.saqz.groups.adapter.input.http.MemberPhotoController
import br.com.saqz.groups.application.photo.MemberPhotoDirectory
import br.com.saqz.groups.adapter.output.media.GroupPhotoValidator
import br.com.saqz.groups.adapter.output.jdbc.invite.JdbcInviteManagementRepository
import br.com.saqz.groups.adapter.output.jdbc.invite.JdbcInviteRedemptionRepository
import br.com.saqz.groups.adapter.output.jdbc.invite.JdbcInvitePreviewRepository
import br.com.saqz.groups.adapter.output.jdbc.membership.JdbcMembershipRepository
import br.com.saqz.access.adapter.input.http.UserPhotoController
import br.com.saqz.access.adapter.output.jdbc.photo.JdbcUserPhotoRepository
import br.com.saqz.access.adapter.output.media.UserPhotoConverter
import br.com.saqz.access.application.photo.UserPhotoService
import br.com.saqz.access.adapter.output.jdbc.session.JdbcSessionRepository
import br.com.saqz.access.adapter.output.jdbc.session.JdbcAppOnboardingTokenStore
import br.com.saqz.access.adapter.output.mail.EmailVerificationMailer
import br.com.saqz.access.adapter.output.mail.VerificationCodeMailer
import br.com.saqz.groups.adapter.output.jdbc.transaction.JdbcTransactionRunner
import br.com.saqz.groups.adapter.output.link.PublicAttendanceLinkFactory
import br.com.saqz.groups.adapter.output.link.PublicInviteLinkFactory
import br.com.saqz.groups.application.attendance.share.ResolveAttendanceLink
import br.com.saqz.groups.application.create.CreateGroup
import br.com.saqz.groups.application.delete.DeleteGroup
import br.com.saqz.groups.application.delete.DeleteGroupResult
import br.com.saqz.groups.application.read.GetGroup
import br.com.saqz.groups.application.read.ListGroups
import br.com.saqz.groups.application.settings.UpdateGroupSettings
import br.com.saqz.groups.application.invite.manage.ExpireInvite
import br.com.saqz.groups.application.invite.manage.GetInviteMetadata
import br.com.saqz.groups.application.invite.manage.RotateInvite
import br.com.saqz.groups.application.invite.redeem.RedeemInvite
import br.com.saqz.groups.application.invite.preview.AnonymousInvitePreviewRateLimiter
import br.com.saqz.groups.application.invite.preview.PreviewInvite
import br.com.saqz.sharedkernel.subscription.OwnedGroupCounter
import br.com.saqz.sharedkernel.subscription.PlanOwnerLookup
import br.com.saqz.sharedkernel.subscription.SubscriptionLimits
import br.com.saqz.sharedkernel.group.GroupAdministrationRevocation
import br.com.saqz.subscriptions.adapter.output.jdbc.JdbcSubscriptionPlanLookup
import br.com.saqz.subscriptions.application.SubscriptionLimitsAdapter
import br.com.saqz.subscriptions.application.SubscriptionPlanLookup
import br.com.saqz.groups.application.membership.ChangeMemberRole
import br.com.saqz.groups.application.membership.ListAccessMemberships
import br.com.saqz.groups.application.entryrequest.ApproveEntryRequest
import br.com.saqz.groups.application.entryrequest.ListEntryRequests
import br.com.saqz.groups.application.entryrequest.CancelOwnEntryRequest
import br.com.saqz.groups.application.entryrequest.RejectEntryRequest
import br.com.saqz.groups.application.entryrequest.GetOwnEntryRequest
import br.com.saqz.groups.application.entryrequest.SaveEntryRequestAthleteProfile
import br.com.saqz.groups.adapter.output.jdbc.athlete.JdbcAthleteRepository
import br.com.saqz.groups.adapter.output.jdbc.athlete.JdbcAthleteRosterRepository
import br.com.saqz.groups.adapter.output.jdbc.athlete.JdbcAthleteStatsRepository
import br.com.saqz.groups.application.athlete.GetOwnAthleteProfile
import br.com.saqz.groups.application.athlete.GetAthleteStats
import br.com.saqz.groups.application.athlete.ListAthletes
import br.com.saqz.groups.application.athlete.RemoveAthlete
import br.com.saqz.groups.application.athlete.UpdateAthlete
import br.com.saqz.groups.application.athlete.UpdateOwnAthleteProfile
import br.com.saqz.groups.application.photo.GroupPhotoService
import br.com.saqz.groups.adapter.input.http.GroupPhotoController
import br.com.saqz.groups.adapter.input.http.GameController
import br.com.saqz.groups.adapter.input.http.ChargeController
import br.com.saqz.groups.adapter.input.http.ExpenseController
import br.com.saqz.groups.adapter.input.http.FinanceStatementController
import br.com.saqz.groups.adapter.input.http.AttendanceController
import br.com.saqz.groups.adapter.input.http.AutoConfirmationController
import br.com.saqz.groups.adapter.input.http.WeeklySeriesController
import br.com.saqz.groups.adapter.input.http.MyFinanceOverviewController
import br.com.saqz.groups.adapter.input.http.MyHomeController
import br.com.saqz.groups.adapter.output.jdbc.game.JdbcGameOccurrenceRepository
import br.com.saqz.groups.adapter.output.jdbc.game.JdbcOccurrenceMaterializationRepository
import br.com.saqz.groups.adapter.output.jdbc.game.JdbcSeriesBoundaryRepository
import br.com.saqz.groups.adapter.output.jdbc.game.JdbcWeeklySeriesRepository
import br.com.saqz.groups.adapter.output.jdbc.finance.JdbcChargeManagementRepository
import br.com.saqz.groups.adapter.output.jdbc.finance.JdbcChargeTransactionRepository
import br.com.saqz.groups.adapter.output.jdbc.finance.JdbcExpenseRepository
import br.com.saqz.groups.adapter.output.jdbc.finance.JdbcFinanceOverviewRepository
import br.com.saqz.groups.adapter.output.jdbc.home.JdbcHomeRepository
import br.com.saqz.groups.adapter.output.jdbc.finance.JdbcFinanceStatementRepository
import br.com.saqz.groups.adapter.output.jdbc.attendance.AttendanceChargeAdapter
import br.com.saqz.groups.adapter.output.jdbc.attendance.JdbcAttendanceCommandRepository
import br.com.saqz.groups.application.attendance.AdjustGameCapacity
import br.com.saqz.groups.application.attendance.AttendanceDetailQuery
import br.com.saqz.groups.application.attendance.AttendanceRosterQuery
import br.com.saqz.groups.application.attendance.GameGuests
import br.com.saqz.groups.application.attendance.RespondAttendance
import br.com.saqz.groups.application.communication.GameCancelledNotice
import br.com.saqz.groups.application.communication.GameOpenOnPublish
import br.com.saqz.groups.application.communication.GroupCommunicationService
import br.com.saqz.groups.application.game.ChangeGameLifecycle
import br.com.saqz.groups.application.game.CreateGame
import br.com.saqz.groups.application.game.EditGame
import br.com.saqz.groups.application.game.GameAttendanceCountSource
import br.com.saqz.groups.application.game.GameSideEffectPort
import br.com.saqz.groups.application.game.GameSideEffects
import br.com.saqz.groups.application.game.GetGame
import br.com.saqz.groups.application.game.ListGames
import br.com.saqz.groups.application.game.recurrence.GameIdFactory
import br.com.saqz.groups.application.game.recurrence.MaterializeWeeklySeries
import br.com.saqz.groups.application.game.series.ApplySeriesBoundary
import br.com.saqz.groups.application.game.series.WeeklySeriesService
import br.com.saqz.groups.adapter.input.scheduling.MonthlyChargeJob
import br.com.saqz.groups.application.finance.charge.ChargeManagement
import br.com.saqz.groups.application.finance.charge.ChargeTransactions
import br.com.saqz.groups.application.finance.charge.MonthlyChargeSchedule
import br.com.saqz.groups.application.finance.charge.GameFinanceSideEffects
import br.com.saqz.groups.application.finance.expense.ExpenseService
import br.com.saqz.groups.application.finance.overview.FinanceOverviewQuery
import br.com.saqz.groups.application.home.HomeQuery
import br.com.saqz.groups.application.finance.statement.FinanceStatementService
import br.com.saqz.access.application.session.BootstrapSession
import br.com.saqz.access.application.session.IssueAppOnboardingLink
import br.com.saqz.access.application.session.RedeemAppOnboardingLink
import br.com.saqz.access.application.session.GetAppOnboarding
import br.com.saqz.access.application.session.CompleteAppOnboarding
import br.com.saqz.access.application.session.SessionActorResult
import br.com.saqz.access.application.session.CompleteSessionProfile
import br.com.saqz.access.application.session.AccountGroupCleanup
import br.com.saqz.access.application.session.AccountTransactionRunner
import br.com.saqz.access.application.session.DeleteAccount
import br.com.saqz.groups.domain.GroupAccessPolicy
import br.com.saqz.access.adapter.input.http.AccountSuspendedException
import br.com.saqz.groups.adapter.input.http.InvalidDisplayNameException
import br.com.saqz.groups.adapter.input.http.VerifiedGroupActorResolver
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.flywaydb.core.Flyway
import org.springframework.core.env.Environment
import org.springframework.jdbc.core.simple.JdbcClient
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.scheduling.annotation.EnableScheduling
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.sql.DataSource

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("spring.datasource.url")
@EnableScheduling
class AccessSessionConfiguration {
    @Bean
    // Pool de verdade: DriverManagerDataSource abria uma conexao fisica por query, e contra
    // um Postgres remoto com TLS + SCRAM cada handshake custa ~125ms (4 queries = ~500ms por
    // request). Pool pequeno porque o Supavisor em session mode segura um slot por conexao.
    fun accessDataSource(environment: Environment): DataSource = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = environment.getRequiredProperty("spring.datasource.url")
            username = environment.getProperty("spring.datasource.username").orEmpty()
            password = environment.getProperty("spring.datasource.password").orEmpty()
            // Ajustável para o teste de carga (tests/load); o padrão continua pequeno pelo motivo acima.
            maximumPoolSize = environment.getProperty("saqz.db.max-pool-size", Int::class.java, 5)
        },
    )

    @Bean(initMethod = "migrate")
    fun accessFlyway(dataSource: DataSource): Flyway = Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .load()

    @Bean
    fun sessionRepository(dataSource: DataSource) = JdbcSessionRepository(dataSource)

    @Bean
    fun planOwnerLookup(lookup: SubscriptionPlanLookup, trials: br.com.saqz.subscriptions.application.OrganizerTrialRepository) =
        PlanOwnerLookup { lookup.findEntitlingPlan(it) != null || trials.find(it) != null }

    @Bean
    fun bootstrapSession(repository: JdbcSessionRepository, planOwners: PlanOwnerLookup) =
        BootstrapSession(repository, planOwners)

    @Bean
    fun verifiedGroupActorResolver(bootstrapSession: BootstrapSession) = VerifiedGroupActorResolver { identity ->
        when (val result = bootstrapSession.actorId(identity)) {
            SessionActorResult.InvalidDisplayName -> throw InvalidDisplayNameException()
            SessionActorResult.Suspended -> throw AccountSuspendedException()
            is SessionActorResult.Found -> result.userId
        }
    }

    @Bean
    fun completeSessionProfile(repository: JdbcSessionRepository, planOwners: PlanOwnerLookup) =
        CompleteSessionProfile(repository, planOwners)

    @Bean
    fun deleteAccount(
        transaction: JdbcTransactionRunner,
        repository: JdbcSessionRepository,
        deleteGroup: DeleteGroup,
        athleteRepository: JdbcAthleteRepository,
        attendanceRelease: br.com.saqz.groups.application.attendance.AttendanceRelease,
        dataSource: DataSource,
    ): DeleteAccount {
        val jdbc = JdbcClient.create(dataSource)
        val cleanup = object : AccountGroupCleanup {
            override fun deleteOwnedGroups(ownerUserId: UUID) {
                ownedGroupIds(ownerUserId).forEach { groupId ->
                    when (deleteGroup.execute(ownerUserId, groupId)) {
                        DeleteGroupResult.Success,
                        DeleteGroupResult.GroupNotFound,
                        -> Unit
                        DeleteGroupResult.AccessForbidden ->
                            error("account owner could not soft-delete owned group")
                    }
                }
            }

            override fun removeMemberships(userId: UUID) {
                membershipGroupIds(userId).forEach { groupId ->
                    attendanceRelease.release(groupId, userId, userId)
                    athleteRepository.remove(groupId, userId)
                }
                jdbc.sql("DELETE FROM group_entry_requests WHERE user_id = :userId")
                    .param("userId", userId)
                    .update()
                removeDeletedAccountPersonalData(jdbc, userId)
            }

            private fun ownedGroupIds(ownerUserId: UUID): List<UUID> = jdbc.sql(
                """
                SELECT id
                FROM access_groups
                WHERE owner_user_id = :ownerUserId AND deleted_at IS NULL
                ORDER BY id
                FOR UPDATE
                """.trimIndent(),
            )
                .param("ownerUserId", ownerUserId)
                .query(UUID::class.java)
                .list()
                .filterNotNull()

            private fun membershipGroupIds(userId: UUID): List<UUID> = jdbc.sql(
                """
                SELECT memberships.group_id
                FROM group_memberships memberships
                JOIN access_groups groups ON groups.id = memberships.group_id
                WHERE memberships.user_id = :userId
                  AND groups.owner_user_id <> :userId
                  AND groups.deleted_at IS NULL
                ORDER BY memberships.group_id
                FOR UPDATE OF memberships, groups
                """.trimIndent(),
            )
                .param("userId", userId)
                .query(UUID::class.java)
                .list()
                .filterNotNull()
        }
        return DeleteAccount(
            transactionRunner = object : AccountTransactionRunner {
                override fun <T> inTransaction(block: () -> T): T = transaction.inTransaction(block)
            },
            repository = repository,
            groupCleanup = cleanup,
        )
    }

    @Bean
    fun accessSessionController(
        useCase: BootstrapSession,
        profile: CompleteSessionProfile,
        deleteAccount: DeleteAccount,
        verification: RequestEmailVerification,
    ) = AccessSessionController(useCase, profile, deleteAccount, verification)

    @Bean
    fun appOnboardingTokenStore(dataSource: DataSource) = JdbcAppOnboardingTokenStore(dataSource)

    @Bean
    fun issueAppOnboardingLink(tokenStore: JdbcAppOnboardingTokenStore, clock: Clock) =
        IssueAppOnboardingLink(tokenStore, clock)

    @Bean
    fun appOnboardingLinkFactory(@Value("\${saqz.links.domain}") linksDomain: String) =
        AppOnboardingLinkFactory(URI(linksDomain))

    @Bean
    fun appOnboardingController(
        issue: IssueAppOnboardingLink,
        redeem: RedeemAppOnboardingLink,
        getOnboarding: GetAppOnboarding,
        completeOnboarding: CompleteAppOnboarding,
        factory: AppOnboardingLinkFactory,
    ) = AppOnboardingController(issue, redeem, getOnboarding, completeOnboarding, factory::create)

    @Bean
    fun redeemAppOnboardingLink(
        tokenStore: JdbcAppOnboardingTokenStore,
        identitySessions: br.com.saqz.access.application.session.AppOnboardingIdentitySessions,
        clock: Clock,
    ) = RedeemAppOnboardingLink(tokenStore, identitySessions, clock)

    @Bean
    fun appOnboardingIdentitySessions(firebaseApp: FirebaseApp) = FirebaseAppOnboardingSessions(firebaseApp)

    @Bean
    fun getAppOnboarding(tokenStore: JdbcAppOnboardingTokenStore) = GetAppOnboarding(tokenStore)

    @Bean
    fun completeAppOnboarding(tokenStore: JdbcAppOnboardingTokenStore) = CompleteAppOnboarding(tokenStore)

    @Bean fun userPhotoRepository(dataSource: DataSource) = JdbcUserPhotoRepository(dataSource)
    @Bean fun userPhotoConverter() = UserPhotoConverter()
    @Bean fun userPhotoService(converter: UserPhotoConverter, repository: JdbcUserPhotoRepository) =
        UserPhotoService(converter, repository)
    @Bean fun userPhotoController(bootstrapSession: BootstrapSession, service: UserPhotoService) =
        UserPhotoController(bootstrapSession, service)

    @Bean
    fun verificationCodeMailer(sender: JavaMailSender, @Value("\${saqz.mail.from}") from: String) =
        VerificationCodeMailer(sender, from)

    @Bean
    fun passwordResetRepository(dataSource: DataSource) = JdbcPasswordResetRepository(dataSource)

    @Bean
    fun passwordAccounts(firebaseApp: FirebaseApp): PasswordAccounts = FirebasePasswordAccounts(firebaseApp)

    /**
     * O caso de uso engole a falha de entrega para não virar oráculo de quem tem conta,
     * então o registro do SMTP fora do ar tem que sair daqui — senão ninguém fica sabendo.
     */
    @Bean
    fun resetCodeNotifier(mailer: VerificationCodeMailer) = ResetCodeNotifier { recipient, code, validity ->
        try {
            mailer.send(recipient, code, validity)
        } catch (failure: Exception) {
            LoggerFactory.getLogger(AccessSessionConfiguration::class.java)
                .error("password_reset_mail_failed", failure)
            throw failure
        }
    }

    /** DEB-083: a troca já foi gravada, então a falha só é registrada (rótulo próprio) e o caso de uso a engole. */
    @Bean
    fun passwordChangedNotifier(mailer: VerificationCodeMailer) = PasswordChangedNotifier { recipient ->
        try {
            mailer.sendPasswordChanged(recipient)
        } catch (failure: Exception) {
            LoggerFactory.getLogger(AccessSessionConfiguration::class.java)
                .error("password_changed_mail_failed", failure)
            throw failure
        }
    }

    /** Bean para o teste de validade poder mover o relógio sem trocar a fiação inteira. */
    @Bean
    fun passwordResetClock(): Clock = Clock.systemUTC()

    /**
     * Sem default de propósito: o segredo do HMAC é o que impede um dump do banco de
     * virar tomada de conta, então subir sem ele tem que quebrar alto, como o
     * `saqz.links.domain`.
     */
    @Bean
    fun resetSecretHasher(@Value("\${saqz.password-reset.secret}") secret: String) = ResetSecretHasher(secret)

    @Bean
    fun passwordReset(
        repository: JdbcPasswordResetRepository,
        accounts: PasswordAccounts,
        notifier: ResetCodeNotifier,
        hasher: ResetSecretHasher,
        clock: Clock,
        passwordChanged: PasswordChangedNotifier,
    ) = PasswordReset(repository, accounts, notifier, SecureResetSecrets(), hasher, clock, passwordChanged)

    @Bean
    fun passwordResetController(passwordReset: PasswordReset) = PasswordResetController(passwordReset)

    @Bean
    fun emailVerificationMailer(sender: JavaMailSender, @Value("\${saqz.mail.from}") from: String) =
        EmailVerificationMailer(sender, from)

    @Bean
    fun verificationLinkGenerator(firebaseApp: FirebaseApp) = FirebaseVerificationLinks(firebaseApp)

    @Bean
    fun verificationSendLog(repository: JdbcPasswordResetRepository) = VerificationSendLog { bucket, now, floor ->
        repository.recordRateLimit(bucket, now, floor)
    }

    @Bean
    fun verificationLinkMailer(mailer: EmailVerificationMailer) = VerificationLinkMailer { recipient, link ->
        try {
            mailer.send(recipient, link)
        } catch (failure: Exception) {
            LoggerFactory.getLogger(AccessSessionConfiguration::class.java)
                .error("email_verification_mail_failed", failure)
            throw failure
        }
    }

    @Bean
    fun phoneConfirmationStore(dataSource: DataSource): PhoneConfirmationStore = JdbcPhoneConfirmationStore(dataSource)

    /** WhatsApp desligado (`saqz.notifications.whatsapp.enabled`) = só o e-mail sai. */
    @Bean
    fun requestEmailVerification(
        links: VerificationLinkGenerator,
        mailer: VerificationLinkMailer,
        sends: VerificationSendLog,
        clock: Clock,
        phones: PhoneConfirmationStore,
        whatsApp: ObjectProvider<NotificationWhatsAppSender>,
        @Value("\${saqz.public-api-url:https://api.saqz.app}") apiBaseUrl: String,
        @Value("\${saqz.links.domain:https://links.saqz.app}") linksDomain: String,
    ) = RequestEmailVerification(
        links,
        mailer,
        sends,
        clock,
        phones = phones,
        whatsApp = whatsApp.ifAvailable?.let { WhatsAppPhoneConfirmation(it, apiBaseUrl, linksDomain) },
    )

    @Bean
    fun phoneConfirmationController(phones: PhoneConfirmationStore, clock: Clock) =
        PhoneConfirmationController(ConfirmAccountPhone(phones, clock))

    @Bean
    fun emailVerificationController(verification: RequestEmailVerification) =
        EmailVerificationController(verification)

    @Bean
    fun groupCreationRepository(dataSource: DataSource) = JdbcGroupCreationRepository(dataSource)

    @Bean
    fun ownedGroupCounter(repository: JdbcGroupCreationRepository): OwnedGroupCounter =
        OwnedGroupCounter(repository::countOwnedGroups)

    @Bean
    fun accessTransactionRunner(dataSource: DataSource) = JdbcTransactionRunner(dataSource)

    @Bean
    fun subscriptionPlanLookup(dataSource: DataSource): SubscriptionPlanLookup =
        JdbcSubscriptionPlanLookup(dataSource)

    @Bean
    fun subscriptionLimits(lookup: SubscriptionPlanLookup, trials: br.com.saqz.subscriptions.application.OrganizerTrialRepository, clock: Clock): SubscriptionLimits =
        SubscriptionLimitsAdapter(lookup, trials, clock)

    @Bean
    fun createGroup(
        transaction: JdbcTransactionRunner,
        repository: JdbcGroupCreationRepository,
        subscriptionLimits: SubscriptionLimits,
        trial: br.com.saqz.sharedkernel.subscription.GroupCreationTrial,
        scheduleSeries: br.com.saqz.groups.application.game.series.SyncScheduleSeries,
    ) = CreateGroup(transaction, repository, subscriptionLimits, trial, scheduleSeries)

    @Bean
    fun syncScheduleSeries(
        schedules: br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupScheduleRepository,
        series: JdbcWeeklySeriesRepository,
        boundary: ApplySeriesBoundary,
        ids: GameIdFactory,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
        release: br.com.saqz.groups.application.game.series.ReleaseSeriesOccurrences,
        weeklyAllowance: br.com.saqz.groups.application.game.WeeklyGameAllowance,
    ) = br.com.saqz.groups.application.game.series.SyncScheduleSeries(
        schedules,
        series,
        boundary,
        ids,
        Clock.systemUTC(),
        horizon,
        release,
        weeklyAllowance,
    )

    @Bean
    fun groupDeletionRepository(dataSource: DataSource, receivables: br.com.saqz.sharedkernel.group.GroupReceivables) =
        JdbcGroupDeletionRepository(dataSource, receivables)

    @Bean
    fun deleteGroup(
        transaction: JdbcTransactionRunner,
        repository: JdbcGroupDeletionRepository,
    ) = DeleteGroup(transaction, repository)

    @Bean
    fun accessGroupController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        createGroup: CreateGroup,
        getGroup: GetGroup,
        deleteGroup: DeleteGroup,
    ) = AccessGroupController(verifiedGroupActorResolver, createGroup, getGroup, deleteGroup)

    @Bean
    fun groupReadRepository(dataSource: DataSource) = JdbcGroupReadRepository(dataSource)

    @Bean
    fun getGroup(repository: JdbcGroupReadRepository) = GetGroup(repository, GroupAccessPolicy())

    @Bean
    fun accessGroupReadController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        getGroup: GetGroup,
        pastGames: br.com.saqz.groups.application.game.PastGames,
        receivables: br.com.saqz.sharedkernel.group.GroupReceivables,
    ) = AccessGroupReadController(verifiedGroupActorResolver, getGroup, pastGames, receivables)

    @Bean
    fun pastGames(transaction: JdbcTransactionRunner, dataSource: DataSource) = br.com.saqz.groups.application.game.PastGames(
        transaction, br.com.saqz.groups.adapter.output.jdbc.game.JdbcPastGamesRepository(dataSource), Instant::now,
    )

    @Bean
    fun pastGamesController(actor: VerifiedGroupActorResolver, pastGames: br.com.saqz.groups.application.game.PastGames) =
        br.com.saqz.groups.adapter.input.http.PastGamesController(actor, pastGames)

    @Bean
    fun attendanceHistoryController(actor: VerifiedGroupActorResolver, dataSource: DataSource, photos: MemberPhotoDirectory) =
        br.com.saqz.groups.adapter.input.http.AttendanceHistoryController(
            actor,
            br.com.saqz.groups.application.game.AttendanceHistory(
                br.com.saqz.groups.adapter.output.jdbc.game.JdbcAttendanceHistoryRepository(dataSource),
            ),
            photos,
        )

    @Bean
    fun groupSummariesReadRepository(dataSource: DataSource) = JdbcGroupSummariesReadRepository(dataSource)

    @Bean
    fun listGroups(repository: JdbcGroupSummariesReadRepository) = ListGroups(repository)

    @Bean
    fun accessGroupListController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        listGroups: ListGroups,
    ) = AccessGroupListController(verifiedGroupActorResolver, listGroups)

    @Bean
    fun groupScheduleRepository(dataSource: DataSource) =
        br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupScheduleRepository(dataSource)

    @Bean
    fun groupScheduleService(
        transaction: JdbcTransactionRunner,
        groups: JdbcGroupReadRepository,
        schedules: br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupScheduleRepository,
        scheduleSeries: br.com.saqz.groups.application.game.series.SyncScheduleSeries,
    ) = br.com.saqz.groups.application.settings.GroupScheduleService(transaction, groups, schedules, scheduleSeries)

    @Bean
    fun groupScheduleController(
        actors: VerifiedGroupActorResolver,
        service: br.com.saqz.groups.application.settings.GroupScheduleService,
    ) = br.com.saqz.groups.adapter.input.http.GroupScheduleController(actors, service)

    @Bean
    fun groupSettingsRepository(dataSource: DataSource) = JdbcGroupSettingsRepository(dataSource)

    @Bean
    fun updateGroupSettings(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        settingsRepository: JdbcGroupSettingsRepository,
        scheduleSeries: br.com.saqz.groups.application.game.series.SyncScheduleSeries,
        dataSource: DataSource,
    ) = UpdateGroupSettings(
        transaction, readRepository, settingsRepository, GroupAccessPolicy(), scheduleSeries,
        br.com.saqz.groups.adapter.output.jdbc.game.JdbcGameFeePropagation(dataSource),
    )

    @Bean
    fun groupPositionSlotsRepository(dataSource: DataSource) =
        br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupPositionSlotsRepository(dataSource)

    @Bean
    fun groupPositionSlotsService(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        repository: br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupPositionSlotsRepository,
    ) = br.com.saqz.groups.application.settings.GroupPositionSlotsService(transaction, readRepository, repository)

    @Bean
    fun groupPositionSlotsController(
        actors: VerifiedGroupActorResolver,
        service: br.com.saqz.groups.application.settings.GroupPositionSlotsService,
    ) = br.com.saqz.groups.adapter.input.http.GroupPositionSlotsController(actors, service)

    @Bean
    fun accessGroupSettingsController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        updateGroupSettings: UpdateGroupSettings,
        getGroup: GetGroup,
    ) = AccessGroupSettingsController(verifiedGroupActorResolver, updateGroupSettings, getGroup)

    @Bean fun groupPhotoRepository(dataSource: DataSource) = JdbcGroupPhotoRepository(dataSource)
    @Bean fun memberPhotoDirectory(dataSource: DataSource) = JdbcMemberPhotoDirectory(dataSource)
    @Bean fun memberPhotoController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        photos: MemberPhotoDirectory,
    ) = MemberPhotoController(verifiedGroupActorResolver, photos)
    @Bean fun groupPhotoValidator() = GroupPhotoValidator()
    @Bean fun groupPhotoService(
        getGroup: GetGroup,
        validator: GroupPhotoValidator,
        repository: JdbcGroupPhotoRepository,
    ) = GroupPhotoService(getGroup, validator, repository)
    @Bean fun groupPhotoController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        service: GroupPhotoService,
    ) = GroupPhotoController(verifiedGroupActorResolver, service)

    @Bean
    fun membershipRepository(dataSource: DataSource) = JdbcMembershipRepository(dataSource)

    @Bean
    fun listAccessMemberships(
        readRepository: JdbcGroupReadRepository,
        membershipRepository: JdbcMembershipRepository,
    ) = ListAccessMemberships(readRepository, membershipRepository, GroupAccessPolicy())

    @Bean
    fun changeMemberRole(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        membershipRepository: JdbcMembershipRepository,
        administrationRevocation: GroupAdministrationRevocation,
        dataSource: DataSource,
    ) = ChangeMemberRole(
        transaction,
        readRepository,
        membershipRepository,
        GroupAccessPolicy(),
        administrationRevocation,
        br.com.saqz.groups.adapter.output.jdbc.communication.JdbcAdministratorPromotionNotice(dataSource),
    )

    @Bean
    fun accessMembershipController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        listAccessMemberships: ListAccessMemberships,
        changeMemberRole: ChangeMemberRole,
        photos: MemberPhotoDirectory,
    ) = AccessMembershipController(verifiedGroupActorResolver, listAccessMemberships, changeMemberRole, photos)

    @Bean
    fun listEntryRequests(
        readRepository: JdbcGroupReadRepository,
        repository: JdbcInviteRedemptionRepository,
    ) = ListEntryRequests(readRepository, repository, GroupAccessPolicy())

    @Bean
    fun approveEntryRequest(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        repository: JdbcInviteRedemptionRepository,
        membershipRepository: JdbcMembershipRepository,
        subscriptionLimits: SubscriptionLimits,
        dataSource: DataSource,
        writeAccess: br.com.saqz.sharedkernel.subscription.GroupWriteAccess,
        onboardingNotices: br.com.saqz.groups.adapter.output.jdbc.communication.JdbcOnboardingNotices,
    ) = ApproveEntryRequest(
        transaction,
        readRepository,
        repository,
        membershipRepository,
        subscriptionLimits,
        GroupAccessPolicy(),
        Clock.systemUTC(),
        br.com.saqz.groups.adapter.output.jdbc.communication.JdbcEntryApprovalNotice(dataSource),
        writeAccess,
        onboardingNotices,
    )

    @Bean
    fun rejectEntryRequest(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        repository: JdbcInviteRedemptionRepository,
    ) = RejectEntryRequest(transaction, readRepository, repository, GroupAccessPolicy())

    @Bean
    fun cancelOwnEntryRequest(
        transaction: JdbcTransactionRunner,
        repository: JdbcInviteRedemptionRepository,
    ) = CancelOwnEntryRequest(transaction, repository)

    @Bean
    fun saveEntryRequestAthleteProfile(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        repository: JdbcInviteRedemptionRepository,
    ) = SaveEntryRequestAthleteProfile(transaction, readRepository, repository)

    @Bean
    fun getOwnEntryRequest(
        readRepository: JdbcGroupReadRepository,
        repository: JdbcInviteRedemptionRepository,
    ) = GetOwnEntryRequest(readRepository, repository)

    @Bean
    fun accessEntryRequestController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        listEntryRequests: ListEntryRequests,
        approveEntryRequest: ApproveEntryRequest,
        rejectEntryRequest: RejectEntryRequest,
        saveEntryRequestAthleteProfile: SaveEntryRequestAthleteProfile,
        getOwnEntryRequest: GetOwnEntryRequest,
        cancelOwnEntryRequest: CancelOwnEntryRequest,
    ) = AccessEntryRequestController(
        verifiedGroupActorResolver,
        listEntryRequests,
        approveEntryRequest,
        rejectEntryRequest,
        saveEntryRequestAthleteProfile,
        getOwnEntryRequest,
        cancelOwnEntryRequest,
    )

    @Bean
    fun inviteManagementRepository(dataSource: DataSource) = JdbcInviteManagementRepository(dataSource)

    @Bean
    fun inviteTokenGenerator() = JcaSecureTokenGenerator()

    @Bean
    fun inviteLinkFactory(@Value("\${saqz.links.domain}") linksDomain: String) =
        PublicInviteLinkFactory(URI(linksDomain))

    @Bean
    fun rotateInvite(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        inviteRepository: JdbcInviteManagementRepository,
        tokenGenerator: JcaSecureTokenGenerator,
        linkFactory: PublicInviteLinkFactory,
    ) = RotateInvite(
        transaction,
        readRepository,
        inviteRepository,
        GroupAccessPolicy(),
        tokenGenerator,
        linkFactory,
    )

    @Bean
    fun expireInvite(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        inviteRepository: JdbcInviteManagementRepository,
    ) = ExpireInvite(transaction, readRepository, inviteRepository, GroupAccessPolicy())

    @Bean
    fun getInviteMetadata(
        transaction: JdbcTransactionRunner,
        readRepository: JdbcGroupReadRepository,
        inviteRepository: JdbcInviteManagementRepository,
        clock: Clock,
        tokenGenerator: JcaSecureTokenGenerator,
        linkFactory: PublicInviteLinkFactory,
    ) = GetInviteMetadata(
        transaction,
        readRepository,
        inviteRepository,
        GroupAccessPolicy(),
        clock,
        tokenGenerator,
        linkFactory,
    )

    @Bean
    fun accessInviteManagementController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        rotateInvite: RotateInvite,
        expireInvite: ExpireInvite,
        getInviteMetadata: GetInviteMetadata,
    ) = AccessInviteManagementController(verifiedGroupActorResolver, rotateInvite, expireInvite, getInviteMetadata)

    @Bean
    fun inviteRedemptionRepository(dataSource: DataSource) = JdbcInviteRedemptionRepository(dataSource)

    @Bean
    fun redeemInvite(
        transaction: JdbcTransactionRunner,
        repository: JdbcInviteRedemptionRepository,
        subscriptionLimits: SubscriptionLimits,
        clock: Clock,
        writeAccess: br.com.saqz.sharedkernel.subscription.GroupWriteAccess,
        onboardingNotices: br.com.saqz.groups.adapter.output.jdbc.communication.JdbcOnboardingNotices,
        monthlyJoinNotices: br.com.saqz.groups.adapter.output.jdbc.communication.JdbcMonthlyJoinNotices,
    ) = RedeemInvite(
        transaction, repository, subscriptionLimits, clock, writeAccess, onboardingNotices, onboardingNotices, monthlyJoinNotices,
    )

    @Bean
    fun onboardingNotices(
        dataSource: DataSource,
        communication: br.com.saqz.groups.adapter.output.jdbc.communication.JdbcGroupCommunicationRepository,
    ) = br.com.saqz.groups.adapter.output.jdbc.communication.JdbcOnboardingNotices(dataSource, communication)

    @Bean
    fun accessInviteRedemptionController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        redeemInvite: RedeemInvite,
    ) = AccessInviteRedemptionController(verifiedGroupActorResolver, redeemInvite)

    @Bean
    fun invitePreviewRepository(dataSource: DataSource) = JdbcInvitePreviewRepository(dataSource)

    @Bean
    fun invitePreviewAnonymousRateLimiter() = AnonymousInvitePreviewRateLimiter()

    @Bean
    fun previewInvite(
        transaction: JdbcTransactionRunner,
        repository: JdbcInvitePreviewRepository,
        anonymousRateLimiter: AnonymousInvitePreviewRateLimiter,
    ) = PreviewInvite(transaction, repository, anonymousRateLimiter, Clock.systemUTC())

    @Bean
    fun accessInvitePreviewController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        previewInvite: PreviewInvite,
    ) = AccessInvitePreviewController(verifiedGroupActorResolver, previewInvite)

    @Bean
    fun attendanceLinkRepository(dataSource: DataSource) = JdbcAttendanceLinkRepository(dataSource)

    @Bean
    fun attendanceLinkFactory(
        @Value("\${saqz.links.domain}") linksDomain: String,
        @Value("\${saqz.web.domain:https://saqz.app}") webDomain: String,
    ) = PublicAttendanceLinkFactory(URI(linksDomain), URI(webDomain))

    @Bean
    fun resolveAttendanceLink(
        transaction: JdbcTransactionRunner,
        repository: JdbcAttendanceLinkRepository,
    ) = ResolveAttendanceLink(transaction, repository, Clock.systemUTC())

    @Bean
    fun attendanceShareController(
        verifiedGroupActorResolver: VerifiedGroupActorResolver,
        resolveAttendanceLink: ResolveAttendanceLink,
    ) = AttendanceShareController(verifiedGroupActorResolver, resolveAttendanceLink)

    @Bean fun gameRepository(dataSource: DataSource) = JdbcGameOccurrenceRepository(dataSource)
    @Bean fun attendanceRepository(dataSource: DataSource) =
        JdbcAttendanceCommandRepository(dataSource, br.com.saqz.groups.adapter.output.jdbc.communication.JdbcAttendanceChangeNotice(dataSource))
    /** Limite semanal de jogos do plano do dono do grupo (Titular: 1 por semana de calendário local). */
    @Bean fun weeklyGameAllowance(
        owners: br.com.saqz.sharedkernel.subscription.GroupPlanOwnerLookup,
        limits: SubscriptionLimits,
    ) = br.com.saqz.groups.application.game.WeeklyGameAllowance { groupId ->
        owners.ownerOf(groupId)?.let(limits::weeklyGameLimitFor)
    }
    @Bean fun weeklyGameQuota(
        allowance: br.com.saqz.groups.application.game.WeeklyGameAllowance,
        dataSource: DataSource,
    ) = br.com.saqz.groups.application.game.WeeklyGameQuota(
        allowance,
        br.com.saqz.groups.adapter.output.jdbc.game.TransactionalWeeklyGameLedger(dataSource),
    )
    @Bean fun createGame(
        transaction: JdbcTransactionRunner, repository: JdbcGameOccurrenceRepository, clock: Clock,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
        weekly: br.com.saqz.groups.application.game.WeeklyGameQuota,
    ) = CreateGame(transaction, repository, clock, horizon, weekly)
    @Bean fun editGame(
        transaction: JdbcTransactionRunner, repository: JdbcGameOccurrenceRepository, effects: GameSideEffectPort, clock: Clock,
        capacity: AdjustGameCapacity, dataSource: DataSource,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
        weekly: br.com.saqz.groups.application.game.WeeklyGameQuota,
    ) = EditGame(
        transaction, repository, effects, clock, capacity,
        br.com.saqz.groups.adapter.output.jdbc.communication.JdbcGameScheduleChangeNotice(dataSource),
        horizon,
        weekly,
    )
    @Bean fun changeGameLifecycle(
        transaction: JdbcTransactionRunner, repository: JdbcGameOccurrenceRepository, effects: GameSideEffectPort, clock: Clock,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
        weekly: br.com.saqz.groups.application.game.WeeklyGameQuota,
    ) = ChangeGameLifecycle(transaction, repository, effects, clock, horizon, weekly)
    @Bean fun listGames(repository: JdbcGameOccurrenceRepository, counts: GameAttendanceCountSource) = ListGames(repository, counts)
    @Bean fun getGame(repository: JdbcGameOccurrenceRepository, counts: GameAttendanceCountSource) = GetGame(repository, counts)
    @Bean fun gameController(
        actor: VerifiedGroupActorResolver,
        create: CreateGame,
        edit: EditGame,
        lifecycle: ChangeGameLifecycle,
        list: ListGames,
        get: GetGame,
        attendance: AttendanceDetailQuery,
    ) = GameController(actor, create, edit, lifecycle, list, get, attendance)
    @Bean fun gameIdFactory() = GameIdFactory(java.util.UUID::randomUUID)
    @Bean fun occurrenceMaterializationRepository(dataSource: DataSource) = JdbcOccurrenceMaterializationRepository(dataSource)
    @Bean fun materializeWeeklySeries(
        schedules: br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupScheduleRepository,
        transaction: JdbcTransactionRunner,
        repository: JdbcOccurrenceMaterializationRepository,
        ids: GameIdFactory,
        writeAccess: br.com.saqz.sharedkernel.subscription.GroupWriteAccess,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
        weeklyAllowance: br.com.saqz.groups.application.game.WeeklyGameAllowance,
    ) = MaterializeWeeklySeries(
        transaction,
        repository,
        ids,
        Clock.systemUTC(),
        writeAccess,
        schedules,
        horizon,
        weeklyAllowance,
    )
    @Bean fun weeklySeriesRepository(dataSource: DataSource) = JdbcWeeklySeriesRepository(dataSource)
    @Bean fun weeklySeriesService(
        repository: JdbcWeeklySeriesRepository,
        ids: GameIdFactory,
        writeAccess: br.com.saqz.sharedkernel.subscription.GroupWriteAccess,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
        weeklyAllowance: br.com.saqz.groups.application.game.WeeklyGameAllowance,
    ) = WeeklySeriesService(
        repository,
        ids,
        Clock.systemUTC(),
        writeAccess,
        horizon,
        weeklyAllowance,
    )
    @Bean fun seriesBoundaryRepository(dataSource: DataSource) = JdbcSeriesBoundaryRepository(dataSource)
    @Bean fun applySeriesBoundary(
        repository: JdbcSeriesBoundaryRepository,
        ids: GameIdFactory,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
        weeklyAllowance: br.com.saqz.groups.application.game.WeeklyGameAllowance,
    ) = ApplySeriesBoundary(
        repository,
        ids::create,
        Clock.systemUTC(),
        horizon,
        weeklyAllowance,
    )
    @Bean fun seriesReleaseRepository(dataSource: DataSource) =
        br.com.saqz.groups.adapter.output.jdbc.game.JdbcSeriesReleaseRepository(dataSource)
    @Bean fun releaseSeriesOccurrences(
        repository: br.com.saqz.groups.adapter.output.jdbc.game.JdbcSeriesReleaseRepository,
        lifecycle: ChangeGameLifecycle,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
    ) = br.com.saqz.groups.application.game.series.ReleaseSeriesOccurrences(
        repository, lifecycle, horizon, Clock.systemUTC(),
    ) { what, failure ->
        org.slf4j.LoggerFactory.getLogger(br.com.saqz.groups.application.game.series.ReleaseSeriesOccurrences::class.java)
            .warn("game series release failed for {}", what, failure)
    }
    // Grupo congelado guarda os jogos em rascunho e o plano de volta os publica de novo (rotina da recorrência).
    @Bean fun holdGamesWhileFrozen(
        dataSource: DataSource,
        lifecycle: ChangeGameLifecycle,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
    ) = br.com.saqz.groups.application.game.HoldGamesWhileFrozen(
        br.com.saqz.groups.adapter.output.jdbc.game.JdbcFrozenGroupGamesRepository(dataSource), lifecycle, horizon, Clock.systemUTC(),
    ) { what, failure ->
        org.slf4j.LoggerFactory.getLogger(br.com.saqz.groups.application.game.HoldGamesWhileFrozen::class.java)
            .warn("frozen group games step failed for {}", what, failure)
    }
    @Bean fun extendGameSeries(
        series: JdbcWeeklySeriesRepository,
        schedules: br.com.saqz.groups.adapter.output.jdbc.group.settings.JdbcGroupScheduleRepository,
        materialize: MaterializeWeeklySeries,
        scheduleSeries: br.com.saqz.groups.application.game.series.SyncScheduleSeries,
        horizon: br.com.saqz.sharedkernel.subscription.GameCreationHorizon,
        release: br.com.saqz.groups.application.game.series.ReleaseSeriesOccurrences,
        frozen: br.com.saqz.groups.application.game.HoldGamesWhileFrozen,
    ) = br.com.saqz.groups.application.game.series.ExtendGameSeries(
        series, schedules, materialize, scheduleSeries, horizon, Clock.systemUTC(), release, frozen,
    ) { what, failure ->
        val log = org.slf4j.LoggerFactory.getLogger(br.com.saqz.groups.application.game.series.ExtendGameSeries::class.java)
        // Grupo antigo que já tem série do editor no mesmo horário: a série da agenda não nasce, e isso não é erro.
        if (failure is br.com.saqz.groups.application.game.GameScheduleConflictWriteException) {
            log.debug("game series extension skipped for {}: schedule conflict", what)
        } else {
            log.warn("game series extension failed for {}", what, failure)
        }
    }
    @Bean fun extendGameSeriesJob(extend: br.com.saqz.groups.application.game.series.ExtendGameSeries) =
        br.com.saqz.groups.adapter.input.scheduling.ExtendGameSeriesJob(extend)
    @Bean fun completeFinishedGames(dataSource: DataSource) = br.com.saqz.groups.application.game.CompleteFinishedGames(
        br.com.saqz.groups.adapter.output.jdbc.game.JdbcFinishedGamesRepository(dataSource), Clock.systemUTC(),
    )
    @Bean fun completeFinishedGamesJob(complete: br.com.saqz.groups.application.game.CompleteFinishedGames) =
        br.com.saqz.groups.adapter.input.scheduling.CompleteFinishedGamesJob(complete)
    @Bean fun settleWaitlistAtDeadline(
        transaction: JdbcTransactionRunner,
        dataSource: DataSource,
        repository: JdbcAttendanceCommandRepository,
        charges: AttendanceChargeAdapter,
        communication: br.com.saqz.groups.adapter.output.jdbc.communication.JdbcGroupCommunicationRepository,
        writeAccess: br.com.saqz.sharedkernel.subscription.GroupWriteAccess,
    ) = br.com.saqz.groups.application.attendance.SettleWaitlistAtDeadline(
        transaction,
        br.com.saqz.groups.adapter.output.jdbc.attendance.JdbcDeadlineWaitlistRepository(dataSource),
        repository,
        charges,
        { candidate, body ->
            communication.publish(
                candidate.groupId, candidate.ownerId, br.com.saqz.groups.application.communication.MessageChannel.WAITLIST_DEADLINE,
                java.util.UUID.randomUUID(), body, candidate.gameId,
            )
        },
        Instant::now,
        writeAccess,
    ) { what, failure ->
        org.slf4j.LoggerFactory.getLogger(br.com.saqz.groups.application.attendance.SettleWaitlistAtDeadline::class.java)
            .warn("waitlist deadline settlement failed for {}", what, failure)
    }
    @Bean fun remindStalledEntryRequests(
        transaction: JdbcTransactionRunner,
        onboardingNotices: br.com.saqz.groups.adapter.output.jdbc.communication.JdbcOnboardingNotices,
        writeAccess: br.com.saqz.sharedkernel.subscription.GroupWriteAccess,
    ) = br.com.saqz.groups.application.communication.RemindStalledEntryRequests(transaction, onboardingNotices, writeAccess) { request, failure ->
        org.slf4j.LoggerFactory.getLogger(br.com.saqz.groups.application.communication.RemindStalledEntryRequests::class.java)
            .warn("entry request reminder failed for group {} user {}", request.groupId, request.userId, failure)
    }
    @Bean fun remindStalledEntryRequestsJob(remind: br.com.saqz.groups.application.communication.RemindStalledEntryRequests) =
        br.com.saqz.groups.adapter.input.scheduling.RemindStalledEntryRequestsJob(remind)
    @Bean fun settleWaitlistAtDeadlineJob(settle: br.com.saqz.groups.application.attendance.SettleWaitlistAtDeadline) =
        br.com.saqz.groups.adapter.input.scheduling.SettleWaitlistAtDeadlineJob(settle)
    @Bean fun weeklySeriesController(actor: VerifiedGroupActorResolver, series: WeeklySeriesService, boundaries: ApplySeriesBoundary) = WeeklySeriesController(actor, series, boundaries)
    @Bean fun chargeTransactionRepository(dataSource: DataSource, cancellation: br.com.saqz.sharedkernel.group.GroupChargePaymentCancellation,
        receivables: br.com.saqz.sharedkernel.group.GroupReceivables) = JdbcChargeTransactionRepository(dataSource, cancellation, receivables)
    @Bean fun chargeTransactions(transaction: JdbcTransactionRunner, repository: JdbcChargeTransactionRepository, writeAccess: br.com.saqz.sharedkernel.subscription.GroupWriteAccess) = ChargeTransactions(transaction, repository, Instant::now, writeAccess)
    @Bean
    fun gameSideEffects(
        charges: ChargeTransactions,
        communication: GroupCommunicationService,
        @Value("\${saqz.notifications.reminder.enabled:false}") reminders: Boolean,
    ): GameSideEffectPort =
        GameSideEffects(listOf(GameFinanceSideEffects(charges), GameOpenOnPublish(communication, reminders), GameCancelledNotice(communication)))
    @Bean fun attendanceCharges(charges: ChargeTransactions) = AttendanceChargeAdapter(charges)
    @Bean fun respondAttendance(
        transaction: JdbcTransactionRunner,
        repository: JdbcAttendanceCommandRepository,
        charges: AttendanceChargeAdapter,
        onboardingNotices: br.com.saqz.groups.adapter.output.jdbc.communication.JdbcOnboardingNotices,
    ) = RespondAttendance(transaction, repository, charges, Instant::now, firstConfirmation = onboardingNotices)
    @Bean fun attendanceRelease(repository: JdbcAttendanceCommandRepository, charges: AttendanceChargeAdapter): br.com.saqz.groups.application.attendance.AttendanceRelease =
        br.com.saqz.groups.application.attendance.ReleaseMemberAttendance(repository, charges, Instant::now)
    @Bean fun gameGuests(transaction: JdbcTransactionRunner, repository: JdbcAttendanceCommandRepository, responses: RespondAttendance) = GameGuests(transaction, repository, responses, Instant::now)
    @Bean fun adjustGameCapacity(transaction: JdbcTransactionRunner, repository: JdbcAttendanceCommandRepository, charges: AttendanceChargeAdapter) = AdjustGameCapacity(transaction, repository, charges, Instant::now)
    @Bean fun attendanceController(actor: VerifiedGroupActorResolver, responses: RespondAttendance, capacities: AdjustGameCapacity, details: AttendanceDetailQuery, rosters: AttendanceRosterQuery, guests: GameGuests, photos: MemberPhotoDirectory) = AttendanceController(actor, responses, capacities, details, rosters, guests, photos)
    @Bean fun autoConfirmationController() = AutoConfirmationController()
    @Bean fun chargeManagementRepository(dataSource: DataSource) = JdbcChargeManagementRepository(dataSource)
    @Bean fun chargeManagement(transaction: JdbcTransactionRunner, repository: JdbcChargeManagementRepository) = ChargeManagement(transaction, repository, Instant::now, java.util.UUID::randomUUID)
    @Bean fun chargeController(actor: VerifiedGroupActorResolver, management: ChargeManagement, generation: ChargeTransactions) = ChargeController(actor, management, generation)
    // Saldo inicial do caixa (DEB-148, FIN-006).
    @Bean fun openingBalanceController(actor: VerifiedGroupActorResolver, transaction: JdbcTransactionRunner, dataSource: DataSource) =
        br.com.saqz.groups.adapter.input.http.OpeningBalanceController(
            actor,
            br.com.saqz.groups.application.finance.openingbalance.OpeningBalanceService(
                transaction, br.com.saqz.groups.adapter.output.jdbc.finance.JdbcOpeningBalanceRepository(dataSource), Instant::now,
            ),
        )
    // Diária retroativa (DEB-147, FIN-016).
    @Bean fun unchargedReview(transaction: JdbcTransactionRunner, dataSource: DataSource, charges: ChargeTransactions, lookup: JdbcChargeManagementRepository) =
        br.com.saqz.groups.application.finance.uncharged.UnchargedReview(
            transaction, br.com.saqz.groups.adapter.output.jdbc.finance.JdbcUnchargedRepository(dataSource), charges, lookup, Instant::now,
        )
    @Bean fun unchargedController(actor: VerifiedGroupActorResolver, review: br.com.saqz.groups.application.finance.uncharged.UnchargedReview) =
        br.com.saqz.groups.adapter.input.http.UnchargedController(actor, review)
    @Bean fun expenseRepository(dataSource: DataSource) = JdbcExpenseRepository(dataSource)
    @Bean fun expenseService(transaction: JdbcTransactionRunner, repository: JdbcExpenseRepository) = ExpenseService(transaction, repository, java.util.UUID::randomUUID, Instant::now)
    @Bean fun expenseController(actor: VerifiedGroupActorResolver, expenses: ExpenseService, charges: ChargeManagement) = ExpenseController(actor, expenses, charges)
    @Bean fun financeOverviewRepository(
        dataSource: DataSource,
        @Value("\${saqz.finance.monthly-charges.zone}") zone: String,
    ) = JdbcFinanceOverviewRepository(dataSource, ZoneId.of(zone))
    @Bean fun financeOverviewQuery(
        repository: JdbcFinanceOverviewRepository,
        @Value("\${saqz.finance.monthly-charges.zone}") zone: String,
    ) = FinanceOverviewQuery(repository, Clock.systemUTC(), ZoneId.of(zone))
    @Bean fun financeOverviewController(actor: VerifiedGroupActorResolver, query: FinanceOverviewQuery) = MyFinanceOverviewController(actor, query)
    @Bean fun homeRepository(dataSource: DataSource) = JdbcHomeRepository(dataSource)
    @Bean fun homeQuery(
        repository: JdbcHomeRepository,
        @Value("\${saqz.finance.monthly-charges.zone}") zone: String,
    ) = HomeQuery(repository, Clock.systemUTC(), ZoneId.of(zone))
    @Bean fun homeController(actor: VerifiedGroupActorResolver, query: HomeQuery, photos: MemberPhotoDirectory,
        receivables: br.com.saqz.sharedkernel.group.GroupReceivables,
        teamFeedback: br.com.saqz.groups.application.teams.TeamFeedback) = MyHomeController(actor, query, photos, receivables, teamFeedback)
    @Bean fun financeStatementRepository(dataSource: DataSource) = JdbcFinanceStatementRepository(dataSource)
    @Bean fun financeStatementService(repository: JdbcFinanceStatementRepository) = FinanceStatementService(repository)
    @Bean fun financeStatementController(actor: VerifiedGroupActorResolver, service: FinanceStatementService) = FinanceStatementController(actor, service)
    @Bean fun groupReportRepository(dataSource: DataSource) = br.com.saqz.groups.adapter.output.jdbc.report.JdbcGroupReportRepository(dataSource)
    @Bean fun reportsEntitlement(lookup: br.com.saqz.subscriptions.application.SubscriptionPlanLookup): br.com.saqz.sharedkernel.subscription.ReportsEntitlement =
        br.com.saqz.subscriptions.application.PlanReportsEntitlement(lookup)
    @Bean fun groupReportService(
        repository: br.com.saqz.groups.adapter.output.jdbc.report.JdbcGroupReportRepository,
        entitlement: br.com.saqz.sharedkernel.subscription.ReportsEntitlement,
        clock: Clock,
    ) = br.com.saqz.groups.application.report.GroupReportService(repository, entitlement, clock)
    @Bean fun groupReportController(actor: VerifiedGroupActorResolver, service: br.com.saqz.groups.application.report.GroupReportService) =
        br.com.saqz.groups.adapter.input.http.GroupReportController(actor, service)
    @Bean fun monthlyChargeSchedule(
        repository: JdbcChargeTransactionRepository,
        charges: ChargeTransactions,
        @Value("\${saqz.finance.monthly-charges.zone}") zone: String,
    ) = MonthlyChargeSchedule(
        repository,
        charges,
        { LocalDate.now(ZoneId.of(zone)) },
        { membership, reason ->
            LoggerFactory.getLogger(MonthlyChargeSchedule::class.java)
                .warn("mensalidade nao gerada para o membro {} do grupo {}: {}", membership.memberId, membership.groupId, reason)
        },
    )
    @Bean fun monthlyChargeJob(schedule: MonthlyChargeSchedule) = MonthlyChargeJob(schedule)

    @Bean fun athleteRepository(dataSource: DataSource) = JdbcAthleteRepository(dataSource)
    @Bean fun athleteRosterRepository(dataSource: DataSource) = JdbcAthleteRosterRepository(dataSource)
    @Bean fun athleteStatsRepository(dataSource: DataSource) = JdbcAthleteStatsRepository(dataSource)
    @Bean fun updateOwnAthleteProfile(transaction: JdbcTransactionRunner, readRepository: JdbcGroupReadRepository, athletes: JdbcAthleteRepository) = UpdateOwnAthleteProfile(transaction, readRepository, athletes)
    @Bean fun updateAthlete(transaction: JdbcTransactionRunner, readRepository: JdbcGroupReadRepository, athletes: JdbcAthleteRepository, charges: JdbcChargeManagementRepository) = UpdateAthlete(transaction, readRepository, athletes, GroupAccessPolicy(), charges)
    @Bean fun removeAthlete(transaction: JdbcTransactionRunner, readRepository: JdbcGroupReadRepository, athletes: JdbcAthleteRepository, administrationRevocation: GroupAdministrationRevocation, attendanceRelease: br.com.saqz.groups.application.attendance.AttendanceRelease) = RemoveAthlete(transaction, readRepository, athletes, GroupAccessPolicy(), administrationRevocation, attendanceRelease)
    @Bean fun listAthletes(readRepository: JdbcGroupReadRepository, roster: JdbcAthleteRosterRepository) = ListAthletes(readRepository, roster, GroupAccessPolicy())
    @Bean fun getOwnAthleteProfile(roster: JdbcAthleteRosterRepository) = GetOwnAthleteProfile(roster)
    @Bean fun getAthleteStats(readRepository: JdbcGroupReadRepository, athletes: JdbcAthleteRepository, stats: JdbcAthleteStatsRepository) = GetAthleteStats(readRepository, athletes, stats)
    @Bean fun athleteController(actor: VerifiedGroupActorResolver, list: ListAthletes, updateOwn: UpdateOwnAthleteProfile, update: UpdateAthlete, remove: RemoveAthlete, ownProfile: GetOwnAthleteProfile, stats: GetAthleteStats, photos: MemberPhotoDirectory) = AthleteController(actor, list, updateOwn, update, remove, ownProfile, stats, photos)
}
