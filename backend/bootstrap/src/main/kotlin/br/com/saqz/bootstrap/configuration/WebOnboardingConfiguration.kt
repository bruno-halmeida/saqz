package br.com.saqz.bootstrap.configuration

import br.com.saqz.groups.adapter.input.http.VerifiedGroupActorResolver
import br.com.saqz.groups.adapter.input.http.WebOnboardingController
import br.com.saqz.groups.adapter.output.jdbc.group.create.JdbcGroupCreationRepository
import br.com.saqz.groups.adapter.output.jdbc.transaction.JdbcTransactionRunner
import br.com.saqz.groups.application.attendance.RespondAttendance
import br.com.saqz.groups.application.create.CreateGroup
import br.com.saqz.groups.application.game.ChangeGameLifecycle
import br.com.saqz.groups.application.game.CreateGame
import br.com.saqz.groups.application.game.GetGame
import br.com.saqz.groups.application.game.series.SyncScheduleSeries
import br.com.saqz.groups.application.onboarding.CreateGroupWithFirstGame
import br.com.saqz.groups.application.read.GetGroup
import br.com.saqz.sharedkernel.subscription.GroupCreationTrial
import br.com.saqz.sharedkernel.subscription.SubscriptionLimits
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

/** Onboarding da web: grupo, primeiro jogo e o Vou do dono numa chamada só, pelos serviços que o app já usa. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("spring.datasource.url")
class WebOnboardingConfiguration {
    @Bean
    @Suppress("LongParameterList")
    fun createGroupWithFirstGame(
        transaction: JdbcTransactionRunner,
        groups: JdbcGroupCreationRepository,
        subscriptionLimits: SubscriptionLimits,
        trial: GroupCreationTrial,
        createGame: CreateGame,
        lifecycle: ChangeGameLifecycle,
        attendance: RespondAttendance,
        scheduleSeries: SyncScheduleSeries,
        clock: Clock,
    ) = CreateGroupWithFirstGame(
        transaction,
        groups,
        // O mesmo CreateGroup do app, sem a série: ela abre outra conexão e roda depois do commit, no fim do caso de uso.
        CreateGroup(transaction, groups, subscriptionLimits, trial),
        createGame,
        lifecycle,
        attendance,
        scheduleSeries,
        clock,
    ) { groupId, failure ->
        // O grupo e o primeiro jogo já estão gravados; a rotina de hora em hora cria a série que faltou.
        LoggerFactory.getLogger(WebOnboardingConfiguration::class.java)
            .warn("web_onboarding_series_sync_failed groupId={}", groupId, failure)
    }

    @Bean
    fun webOnboardingController(
        actors: VerifiedGroupActorResolver,
        createGroupWithFirstGame: CreateGroupWithFirstGame,
        getGroup: GetGroup,
        getGame: GetGame,
    ) = WebOnboardingController(actors, createGroupWithFirstGame, getGroup, getGame)
}
