package br.com.saqz.groups.adapter.input.scheduling

import br.com.saqz.groups.application.teams.TeamFeedbackNotices
import br.com.saqz.sharedkernel.job.JobLog
import org.springframework.scheduling.annotation.Scheduled

/** A cada 10 minutos: o dono recebe "Os times ficaram equilibrados?" quando o jogo com times divulgados termina (SORT-005). */
class TeamFeedbackNoticeJob(private val notices: TeamFeedbackNotices) {
    @Scheduled(fixedDelayString = "\${saqz.teams.feedback-notice.delay-ms:600000}", initialDelayString = "\${saqz.teams.feedback-notice.initial-delay-ms:90000}")
    fun run() {
        JobLog.frequent("team_feedback_notice", { notices.run() }) { mapOf("sent" to it) }
    }
}
