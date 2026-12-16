package br.com.saqz.groups.presentation.di

import br.com.saqz.groups.presentation.ui.finance.sheets.ChargeReminderViewModel

import br.com.saqz.groups.domain.athlete.AthleteGateway
import br.com.saqz.groups.domain.game.GameGateway
import br.com.saqz.groups.domain.group.GroupGateway
import br.com.saqz.groups.domain.group.GroupProfileGateway
import br.com.saqz.groups.domain.membership.GroupMembershipGateway
import br.com.saqz.groups.domain.photo.GroupPhotoEncoderPort
import br.com.saqz.groups.domain.photo.GroupPhotoGateway
import br.com.saqz.groups.domain.photo.GroupPhotoPreviewPort
import br.com.saqz.groups.domain.photo.GroupPhotoSelectionPort
import br.com.saqz.groups.port.GroupSystemTimeZonePort
import br.com.saqz.groups.port.GroupNowPort
import br.com.saqz.groups.presentation.details.GroupDetailsViewModel
import br.com.saqz.groups.presentation.finance.overview.FinanceOverviewViewModel
import br.com.saqz.groups.presentation.gamedetail.GameDetailViewModel
import br.com.saqz.groups.presentation.positionpicker.PositionPickerViewModel
import br.com.saqz.groups.presentation.gameeditor.GameEditorViewModel
import br.com.saqz.groups.presentation.home.HomeViewModel
import br.com.saqz.groups.presentation.list.GroupListViewModel
import br.com.saqz.groups.presentation.members.GroupMembersViewModel
import br.com.saqz.groups.presentation.memberprofile.MemberProfileViewModel
import br.com.saqz.groups.presentation.moderation.BlockedPeopleRepository
import br.com.saqz.groups.presentation.moderation.ModerationViewModel
import br.com.saqz.groups.presentation.monthlypayments.OwnMonthlyPaymentsViewModel
import br.com.saqz.groups.presentation.newentry.NewEntryViewModel
import br.com.saqz.groups.presentation.monthlygeneration.MonthlyGenerationViewModel
import br.com.saqz.groups.presentation.photo.GroupPhotoViewModel
import br.com.saqz.groups.presentation.schedule.GroupScheduleViewModel
import br.com.saqz.groups.presentation.setup.GroupSetupMode
import br.com.saqz.groups.presentation.setup.GroupSetupState
import br.com.saqz.groups.presentation.setup.GroupSetupViewModel
import br.com.saqz.groups.presentation.reports.ReportsViewModel
import br.com.saqz.groups.presentation.statement.StatementViewModel
import br.com.saqz.groups.presentation.ui.finance.groupcash.GroupCashboxViewModel
import br.com.saqz.groups.presentation.ui.finance.review.UnchargedGamesViewModel
import br.com.saqz.groups.presentation.ui.finance.review.UnchargedReviewViewModel
import br.com.saqz.groups.presentation.ui.finance.settlement.GameSettlementViewModel
import org.koin.core.parameter.ParametersHolder
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Grafo das cinco telas: toda carga real começa na própria ViewModel.
 *
 * `viewModel { }`, e não `viewModelOf`, é intencional. Os argumentos de rota (`groupId` e
 * `GroupSetupMode`) e o `SavedStateHandle` chegam por `parametersOf`; não são dependências
 * globais. O estado é skeleton para as leituras remotas, e cada ViewModel remove-o quando
 * a resposta chega. Conteúdo de amostra pertence apenas às previews e às capturas.
 */
@Suppress("LongMethod")
fun groupsPresentationModule(): Module = module {
    viewModel { params -> ChargeReminderViewModel(params.get(), get(), get()) }
    viewModel { GroupListViewModel(get(), get(), get(), get(), get()) }
    viewModel { HomeViewModel(get(), get(), get(), get<GroupNowPort>(), getOrNull(), getOrNull(), getOrNull(), getOrNull()) }
    viewModel { FinanceOverviewViewModel(get(), get(), get(), get(), get()) }
    viewModel { params ->
        val mode = params.get<GroupSetupMode>()
        GroupSetupViewModel(
            initialState = GroupSetupState(
                mode = mode,
                isLoading = mode is GroupSetupMode.Edit,
            ),
            savedState = params.get(),
            groupGateway = get(),
            profileGateway = get(),
            timeZonePort = get<GroupSystemTimeZonePort>(),
            trialAccess = getOrNull(),
            placesGateway = getOrNull(),
            athleteGateway = get(),
            positionSlotsGateway = getOrNull(),
        )
    }
    viewModel { params -> StatementViewModel(params.get(), get(), get(), get()) }
    viewModel { params -> ReportsViewModel(params.get(), get(), get()) }
    viewModel { params -> NewEntryViewModel(params.get(), params.get(), get(), get<GroupNowPort>()) }
    viewModel { params -> MonthlyGenerationViewModel(params.get(), params.get(), get(), get(), get(), get<GroupNowPort>()) }
    viewModel {
        params ->
        GroupDetailsViewModel(
            params.get(), get(), get(), get(), get(), get(), get(), get(), get<GroupNowPort>(), get(), get(), get(),
            getOrNull(), get(), whatsAppAvailability = getOrNull(), reports = getOrNull(),
            trialAccess = getOrNull(),
            notificationPrompt = getOrNull(),
        )
    }
    viewModel { params -> UnchargedReviewViewModel(params.get(), params.get(), get(), get()) }
    viewModel { params -> UnchargedGamesViewModel(params.get(), get()) }
    viewModel { params -> GroupCashboxViewModel(params.get(), get(), get(), get(), get(), get<GroupNowPort>(), get()) }
    viewModel {
        params ->
        GameSettlementViewModel(params.get(), params.get(), get(), get(), get(), get(), get(), get(), get<GroupNowPort>())
    }
    // Uma lista de bloqueados para o app inteiro: o bloqueio feito no perfil some com o aviso na thread.
    singleOf(::BlockedPeopleRepository)
    viewModelOf(::ModerationViewModel)
    viewModel { params -> GroupMembersViewModel(params.get(), get(), get(), get(), get(), get(), getOrNull(), getOrNull()) }
    viewModel { params -> br.com.saqz.groups.presentation.members.GroupInviteesViewModel(params.get(), get()) }
    viewModel { params ->
        br.com.saqz.groups.presentation.monthlyinvite.MonthlyInviteViewModel(params.get(), get(), get(), get(), get(), get())
    }
    viewModel { params -> MemberProfileViewModel(params[0], params[1], get(), get()) }
    viewModel { OwnMonthlyPaymentsViewModel(get(), get()) }
    viewModel { params ->
        br.com.saqz.groups.presentation.communication.GroupThreadViewModel(params[0], params[1], get(), get(), get(), get(), get())
    }
    viewModel { params ->
        br.com.saqz.groups.presentation.attendancelink.AttendanceLinkViewModel(
            params[0], params[1], get(), get(), get(), getOrNull(), getOrNull(), getOrNull(), getOrNull(),
        )
    }
    viewModel { params -> br.com.saqz.groups.presentation.communication.NotificationCenterViewModel(params.get(), get(), get()) }
    viewModel { params -> GroupScheduleViewModel(params.get(), get(), get()) }
    viewModel { params -> br.com.saqz.groups.presentation.pastgames.PastGamesViewModel(params.get(), get(), get()) }
    // Sorteio de times (SORT-001 a SORT-005).
    viewModel { params -> br.com.saqz.groups.presentation.teams.SkillCardViewModel(params.get(), get()) }
    viewModel { params -> br.com.saqz.groups.presentation.teams.TeamDrawViewModel(params[0], params[1], get(), get(), get(), get()) }
    viewModel { params -> br.com.saqz.groups.presentation.teams.TeamFeedbackViewModel(params[0], params[1], get(), get(), get()) }
    viewModel { params ->
        br.com.saqz.groups.presentation.attendancehistory.AttendanceHistoryViewModel(params[0], params[1], get())
    }
    viewModel { params ->
        val (groupId, gameId) = gameEditorRouteArguments(params)
        GameEditorViewModel(groupId, gameId, params.get(), get(), get(), get(), getOrNull(), getOrNull(), getOrNull())
    }
    viewModel { params -> gameDetailViewModel(params) }
    viewModel { params -> PositionPickerViewModel(params[0], params[1], params[2], params.get(), get(), get(), get(), getOrNull()) }
    viewModel {
        GroupPhotoViewModel(
            profileGateway = get(),
            photoGateway = get<GroupPhotoGateway>(),
            selection = get<GroupPhotoSelectionPort>(),
            encoder = get<GroupPhotoEncoderPort>(),
            previews = get<GroupPhotoPreviewPort>(),
        )
    }
}

internal fun gameEditorRouteArguments(params: ParametersHolder): Pair<String, String?> {
    val groupId: String = params[0]
    val gameId: String? = params[1]
    return groupId to gameId
}

private fun org.koin.core.scope.Scope.gameDetailViewModel(params: org.koin.core.parameter.ParametersHolder) = GameDetailViewModel(
    params.get(), params.get(), get(), get(), get(), get(), getOrNull(), getOrNull(), get(),
    organizerFinance = getOrNull(),
    pastGames = getOrNull(),
    whatsApp = getOrNull(),
    whatsAppAvailability = getOrNull(),
    athleteFinance = getOrNull(),
    teamsGateway = getOrNull(),
)
