package br.com.saqz.bootstrap.configuration

import br.com.saqz.groups.adapter.input.http.TeamLineupImageController
import br.com.saqz.groups.adapter.input.http.TeamsController
import br.com.saqz.groups.adapter.input.http.VerifiedGroupActorResolver
import br.com.saqz.groups.adapter.input.scheduling.TeamFeedbackNoticeJob
import br.com.saqz.groups.adapter.output.jdbc.teams.JdbcPublishedLineups
import br.com.saqz.groups.adapter.output.jdbc.teams.JdbcTeamFeedbackNotices
import br.com.saqz.groups.adapter.output.jdbc.teams.JdbcTeamsRepository
import br.com.saqz.groups.adapter.output.jdbc.transaction.JdbcTransactionRunner
import br.com.saqz.groups.adapter.output.whatsapp.TeamLineupImage
import br.com.saqz.groups.application.photo.MemberPhotoDirectory
import br.com.saqz.groups.application.teams.TeamLineupImages
import br.com.saqz.groups.application.teams.TeamCards
import br.com.saqz.groups.application.teams.TeamDraws
import br.com.saqz.groups.application.teams.TeamFeedback
import br.com.saqz.groups.application.teams.TeamFeedbackNotices
import br.com.saqz.groups.domain.teams.TeamLearningSettings
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.security.SecureRandom
import java.time.Instant
import javax.sql.DataSource

/**
 * Sorteio de times (SORT-001 a SORT-005), sem flag. O passo do ajuste automático depois do jogo é configuração do
 * servidor (`saqz.teams.learning.*`): 0,1 por jogo com ficha, 0,3 sem ficha, no máximo 1 ponto.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("spring.datasource.url")
class TeamDrawConfiguration {
    @Bean fun teamsRepository(dataSource: DataSource) = JdbcTeamsRepository(dataSource)

    @Bean fun teamCards(transaction: JdbcTransactionRunner, repository: JdbcTeamsRepository) =
        TeamCards(transaction, repository, Instant::now)

    @Bean fun teamDraws(transaction: JdbcTransactionRunner, repository: JdbcTeamsRepository): TeamDraws {
        val random = SecureRandom()
        return TeamDraws(transaction, repository, Instant::now, { random.nextInt().toLong() and 0xFFFFFFFFL })
    }

    @Bean fun teamLearningSettings(
        @Value("\${saqz.teams.learning.rated-step:0.1}") ratedStep: Double,
        @Value("\${saqz.teams.learning.unrated-step:0.3}") unratedStep: Double,
        @Value("\${saqz.teams.learning.max-adjustment:1.0}") maxAdjustment: Double,
    ) = TeamLearningSettings(ratedStep, unratedStep, maxAdjustment)

    @Bean fun teamFeedback(transaction: JdbcTransactionRunner, repository: JdbcTeamsRepository, learning: TeamLearningSettings) =
        TeamFeedback(transaction, repository, Instant::now, learning)

    @Bean fun teamsController(
        actor: VerifiedGroupActorResolver, cards: TeamCards, draws: TeamDraws, feedback: TeamFeedback, photos: MemberPhotoDirectory,
    ) = TeamsController(actor, cards, draws, feedback, photos)

    @Bean fun teamLineupImageController(
        actor: VerifiedGroupActorResolver, repository: JdbcTeamsRepository, dataSource: DataSource,
    ) = TeamLineupImageController(actor, TeamLineupImages(repository, JdbcPublishedLineups(dataSource), TeamLineupImage))

    @Bean fun teamFeedbackNotices(transaction: JdbcTransactionRunner, dataSource: DataSource) =
        TeamFeedbackNotices(transaction, JdbcTeamFeedbackNotices(dataSource), Instant::now)

    @Bean fun teamFeedbackNoticeJob(notices: TeamFeedbackNotices) = TeamFeedbackNoticeJob(notices)
}
