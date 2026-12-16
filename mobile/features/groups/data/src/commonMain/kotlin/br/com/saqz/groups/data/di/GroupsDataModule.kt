package br.com.saqz.groups.data.di

import br.com.saqz.groups.data.athlete.KtorAthleteGateway
import br.com.saqz.groups.data.attendance.KtorAttendanceGateway
import br.com.saqz.groups.data.attendance.share.KtorAttendanceSharingGateway
import br.com.saqz.groups.data.finance.KtorAthleteFinanceGateway
import br.com.saqz.groups.data.finance.KtorCashboxGateway
import br.com.saqz.groups.data.finance.KtorFinanceOverviewGateway
import br.com.saqz.groups.data.finance.KtorFinanceStatementGateway
import br.com.saqz.groups.data.finance.KtorGroupReportGateway
import br.com.saqz.groups.domain.finance.GroupReportGateway
import br.com.saqz.groups.data.finance.KtorOrganizerFinanceGateway
import br.com.saqz.groups.data.game.KtorGameGateway
import br.com.saqz.groups.data.group.KtorGroupGateway
import br.com.saqz.groups.data.home.KtorHomeGateway
import br.com.saqz.groups.data.membership.KtorGroupMembershipGateway
import br.com.saqz.groups.data.moderation.KtorModerationGateway
import br.com.saqz.groups.data.photo.KtorGroupPhotoGateway
import br.com.saqz.groups.domain.athlete.AthleteGateway
import br.com.saqz.groups.domain.attendance.AttendanceGateway
import br.com.saqz.groups.domain.attendance.share.AttendanceSharingGateway
import br.com.saqz.groups.domain.finance.AthleteFinanceGateway
import br.com.saqz.groups.domain.finance.CashboxGateway
import br.com.saqz.groups.domain.finance.FinanceOverviewGateway
import br.com.saqz.groups.domain.finance.FinanceStatementGateway
import br.com.saqz.groups.domain.finance.OrganizerFinanceGateway
import br.com.saqz.groups.domain.game.GameGateway
import br.com.saqz.groups.domain.group.GroupGateway
import br.com.saqz.groups.domain.group.GroupProfileGateway
import br.com.saqz.groups.domain.home.HomeGateway
import br.com.saqz.groups.domain.membership.GroupMembershipGateway
import br.com.saqz.groups.domain.membership.GroupDepartureGateway
import br.com.saqz.groups.domain.moderation.ModerationGateway
import br.com.saqz.groups.domain.photo.GroupPhotoGateway
import org.koin.core.module.Module
import org.koin.dsl.module
import br.com.saqz.groups.domain.communication.CommunicationGateway
import br.com.saqz.groups.data.communication.KtorCommunicationGateway

/** Bindings da camada remota da feature de grupos. */
fun groupsDataModule(): Module = module {
    single<br.com.saqz.groups.domain.communication.NotificationDeviceGateway> {
        br.com.saqz.groups.data.communication.KtorNotificationDeviceGateway(get())
    }
    single<br.com.saqz.groups.domain.communication.ChargeReminderGateway> {
        br.com.saqz.groups.data.communication.KtorChargeReminderGateway(get())
    }
    single<CommunicationGateway> { KtorCommunicationGateway(get()) }
    single<br.com.saqz.groups.domain.communication.GroupWhatsAppGateway> {
        br.com.saqz.groups.data.communication.KtorGroupWhatsAppGateway(get())
    }
    single<br.com.saqz.groups.domain.place.PlacesGateway> {
        br.com.saqz.groups.data.place.KtorPlacesGateway(get())
    }
    single<br.com.saqz.groups.domain.group.GroupScheduleGateway> {
        br.com.saqz.groups.data.group.KtorGroupScheduleGateway(get())
    }
    single<br.com.saqz.groups.domain.group.GroupPositionSlotsGateway> {
        br.com.saqz.groups.data.group.KtorGroupPositionSlotsGateway(get())
    }
    single<KtorGroupGateway> { KtorGroupGateway(get()) }
    single<GroupGateway> { get<KtorGroupGateway>() }
    single<GroupProfileGateway> { get<KtorGroupGateway>() }
    single<AthleteGateway> { KtorAthleteGateway(get()) }
    single<br.com.saqz.groups.domain.teams.TeamsGateway> { br.com.saqz.groups.data.teams.KtorTeamsGateway(get()) }
    single<br.com.saqz.groups.domain.teams.TeamCardsGateway> { br.com.saqz.groups.data.teams.KtorTeamCardsGateway(get()) }
    single<br.com.saqz.groups.domain.membership.MonthlyInviteGateway> {
        br.com.saqz.groups.data.invite.KtorMonthlyInviteGateway(get())
    }
    single<GameGateway> { KtorGameGateway(get()) }
    single<br.com.saqz.groups.domain.game.PastGamesGateway> {
        br.com.saqz.groups.data.game.KtorPastGamesGateway(get())
    }
    single<br.com.saqz.groups.domain.game.AttendanceHistoryGateway> {
        br.com.saqz.groups.data.game.KtorAttendanceHistoryGateway(get())
    }
    single<KtorHomeGateway> { KtorHomeGateway(get()) }
    single<HomeGateway> { get<KtorHomeGateway>() }
    single<KtorGroupMembershipGateway> { KtorGroupMembershipGateway(get()) }
    single<GroupMembershipGateway> { get<KtorGroupMembershipGateway>() }
    single<GroupDepartureGateway> { get<KtorGroupMembershipGateway>() }
    single<ModerationGateway> { KtorModerationGateway(get()) }
    single<AthleteFinanceGateway> { KtorAthleteFinanceGateway(get()) }
    single<OrganizerFinanceGateway> { KtorOrganizerFinanceGateway(get()) }
    single<CashboxGateway> { KtorCashboxGateway(get()) }
    single<FinanceStatementGateway> { KtorFinanceStatementGateway(get()) }
    single<GroupReportGateway> { KtorGroupReportGateway(get()) }
    single<FinanceOverviewGateway> { KtorFinanceOverviewGateway(get()) }
    single<AttendanceGateway> { KtorAttendanceGateway(get()) }
    single<AttendanceSharingGateway> { KtorAttendanceSharingGateway(get()) }
    single<GroupPhotoGateway> { KtorGroupPhotoGateway(get()) }
}
