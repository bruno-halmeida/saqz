package br.com.saqz.groups.adapter.input.http

import br.com.saqz.groups.application.home.HomeAdminGroup
import br.com.saqz.groups.application.home.HomeAdminReadModel
import br.com.saqz.groups.application.home.HomeGameToReview
import br.com.saqz.groups.application.home.HomeGameToSettle
import br.com.saqz.groups.application.home.HomeLastCompletedGame
import br.com.saqz.groups.application.home.HomeMemberGroup
import br.com.saqz.groups.application.home.HomeMemberReadModel
import br.com.saqz.groups.application.home.HomeMonthlyCharges
import br.com.saqz.groups.application.home.HomeNextGame
import br.com.saqz.groups.application.home.HomeOwnAttendance
import br.com.saqz.groups.application.home.HomeOwnChargeGroup
import br.com.saqz.groups.application.home.HomeOwnChargeOldest
import br.com.saqz.groups.application.home.HomeOwnChargesReadModel
import br.com.saqz.groups.application.home.HomeQuery
import br.com.saqz.groups.application.home.HomeReadModel
import br.com.saqz.groups.application.home.HomeRepository
import br.com.saqz.groups.application.home.HomeRosterMember
import br.com.saqz.groups.application.home.HomeRosterPreview
import br.com.saqz.groups.application.home.HomeUpcomingGame
import br.com.saqz.groups.domain.AthleteMembershipType
import br.com.saqz.groups.domain.GroupRole
import br.com.saqz.groups.domain.attendance.AttendanceStatus
import br.com.saqz.sharedkernel.RequestIdentity
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class MyHomeControllerTest {
    private val actor = UUID.randomUUID()
    private val group = UUID.randomUUID()
    private val otherGroup = UUID.randomUUID()
    private val nextGame = UUID.randomUUID()
    private val completedGame = UUID.randomUUID()
    private val cancelledGame = UUID.randomUUID()
    private val upcomingGame = UUID.randomUUID()
    private val otherUpcomingGame = UUID.randomUUID()
    private val identity = RequestIdentity("subject", emailVerified = true)
    private val now = Instant.parse("2026-08-01T12:00:00Z")

    @Test
    fun returnsTheCompleteHomeContractAndResolvedActor() {
        var requestedActor: UUID? = null
        val controller = controller(onFind = { requestedActor = it })

        val response = controller.home(identity)

        assertEquals(actor, requestedActor)
        assertEquals(group, response.member.nextGame?.groupId)
        assertEquals(nextGame, response.member.nextGame?.gameId)
        assertEquals("Quadra Central", response.member.nextGame?.local)
        assertEquals("America/Sao_Paulo", response.member.nextGame?.zoneId)
        assertEquals(now.plusSeconds(3_600), response.member.nextGame?.startsAt)
        assertEquals(now, response.member.nextGame?.confirmationDeadline)
        assertEquals(12, response.member.nextGame?.capacity)
        assertEquals(8, response.member.nextGame?.confirmedCount)
        assertEquals(1, response.member.nextGame?.declinedCount)
        assertEquals(2, response.member.nextGame?.pendingCount)
        assertEquals(3, response.member.nextGame?.waitlistCount)
        assertEquals(HomeOwnAttendanceResponse("WAITLISTED", 7), response.member.nextGame?.ownAttendance)
        assertEquals("AVULSO", response.member.nextGame?.membershipType)
        assertEquals(false, response.member.nextGame?.mensalistaPriority)
        assertEquals(
            listOf(HomeRosterMemberResponse("Ana", null)),
            response.member.nextGame?.rosterPreview?.confirmed,
        )
        assertEquals(
            listOf(HomeRosterMemberResponse("Bruno", 7)),
            response.member.nextGame?.rosterPreview?.waitlisted,
        )
        assertEquals(
            listOf(HomeGroupResponse(group, "Grupo Praia", "ATHLETE", 20, 4)),
            response.member.groups,
        )
        assertEquals(
            HomeLastCompletedGameResponse(
                groupId = group,
                groupName = "Grupo Praia",
                gameId = completedGame,
                zoneId = "America/Sao_Paulo",
                startsAt = now.minusSeconds(86_400),
                confirmedCount = 10,
                ownPlayed = true,
            ),
            response.member.lastCompletedGame,
        )
        assertEquals(
            listOf(
                HomeUpcomingGameResponse(
                    groupId = otherGroup,
                    groupName = "Grupo Quadra",
                    gameId = upcomingGame,
                    zoneId = "America/Sao_Paulo",
                    startsAt = now.plusSeconds(7_200),
                    confirmationDeadline = now.plusSeconds(3_600),
                    capacity = 10,
                    confirmedCount = 6,
                    ownStatus = null,
                ),
                HomeUpcomingGameResponse(
                    groupId = group,
                    groupName = "Grupo Praia",
                    gameId = otherUpcomingGame,
                    zoneId = "America/Sao_Paulo",
                    startsAt = now.plusSeconds(10_800),
                    confirmationDeadline = now.plusSeconds(7_200),
                    capacity = 12,
                    confirmedCount = 3,
                    ownStatus = "CONFIRMED",
                ),
            ),
            response.member.upcomingGames,
        )
        assertEquals(
            HomeAdminResponse(
                groups = listOf(
                    HomeAdminGroupResponse(
                        id = group,
                        name = "Grupo Praia",
                        entryRequestCount = 2,
                        monthlyCharges = HomeMonthlyChargesResponse(3, 450, "2026-08"),
                        gameToSettle = HomeGameToSettleResponse(completedGame, now.minusSeconds(86_400), "America/Sao_Paulo", 2, 500),
                        gameToReview = HomeGameToReviewResponse(cancelledGame, now.minusSeconds(172_800), "America/Sao_Paulo", 3, 2),
                    ),
                ),
            ),
            response.admin,
        )
        assertEquals(
            HomeOwnChargesResponse(
                groupCount = 2,
                totalCents = 900,
                groups = listOf(
                    HomeOwnChargeGroupResponse(
                        groupId = group,
                        groupName = "Grupo Praia",
                        count = 2,
                        totalCents = 600,
                        nextDueDate = LocalDate.of(2026, 7, 10),
                        overdue = true,
                        pixKey = "racha@saqz.test",
                        pixLabel = "Tesoureiro",
                        oldest = HomeOwnChargeOldestResponse(
                            kind = "MONTHLY",
                            month = "2026-07",
                            gameId = null,
                            gameStartsAt = null,
                            gameZoneId = null,
                            dueDate = LocalDate.of(2026, 7, 10),
                        ),
                    ),
                    HomeOwnChargeGroupResponse(
                        groupId = otherGroup,
                        groupName = "Grupo Quadra",
                        count = 1,
                        totalCents = 300,
                        nextDueDate = LocalDate.of(2026, 8, 10),
                        overdue = false,
                        pixKey = null,
                        pixLabel = null,
                        oldest = HomeOwnChargeOldestResponse(
                            kind = "GAME",
                            month = null,
                            gameId = completedGame,
                            gameStartsAt = now.minusSeconds(86_400),
                            gameZoneId = "America/Sao_Paulo",
                            dueDate = LocalDate.of(2026, 8, 10),
                        ),
                    ),
                ),
            ),
            response.ownCharges,
        )
    }

    /** FIN-009: `receivablesActive` por grupo vem da porta (a regra do `/me`); sem a porta, falso como hoje. */
    @Test
    fun ownChargesCarryWhetherTheAthleteCanPayInTheAppPerGroup() {
        val active = controller(receivables = object : br.com.saqz.sharedkernel.group.GroupReceivables {
            override fun active(groupId: java.util.UUID) = groupId == group
            override fun price(groupId: java.util.UUID, amountCents: Long): br.com.saqz.sharedkernel.group.ChargePricing? = null
        }).home(identity).ownCharges!!.groups
        assertEquals(listOf(true, false), active.map { it.receivablesActive })
        assertEquals(listOf(false, false), controller().home(identity).ownCharges!!.groups.map { it.receivablesActive })
    }

    @Test
    fun `inicio entrega as pendencias de ficha somente ao organizador`() {
        val groups = listOf(
            HomeMemberGroup(group, "Quadra", GroupRole.ADMIN, 12, 3, unratedTeamMemberCount = 4),
            HomeMemberGroup(otherGroup, "Outra quadra", GroupRole.ATHLETE, 10, 1, unratedTeamMemberCount = 2),
        )
        val home = controller(fixed = HomeReadModel(HomeMemberReadModel(null, null, groups), null)).home(identity)
        assertEquals(listOf(4, null), home.member.groups.map { it.unratedTeamMemberCount })
    }

    @Test
    fun exposesThePendingEntryRequestsOfTheActor() {
        val controller = controller(
            fixed = HomeReadModel(
                member = HomeMemberReadModel(
                    null,
                    null,
                    emptyList(),
                    pendingEntryRequests = listOf(
                        br.com.saqz.groups.application.home.HomePendingEntryRequest(group, "Grupo Praia", now),
                    ),
                ),
                admin = null,
            ),
        )

        val pending = controller.home(identity).member.pendingEntryRequests.single()

        assertEquals(group, pending.groupId)
        assertEquals("Grupo Praia", pending.groupName)
        assertEquals(now, pending.requestedAt)
    }

    @Test
    fun leavesGameToReviewNullWhenTheGroupHasNothingToReview() {
        val controller = controller(
            fixed = HomeReadModel(
                member = HomeMemberReadModel(null, null, emptyList()),
                admin = HomeAdminReadModel(
                    groups = listOf(
                        HomeAdminGroup(group, "Grupo Praia", 0, HomeMonthlyCharges(0, 0, YearMonth.from(now.atZone(ZoneId.of("UTC")))), null),
                    ),
                ),
            ),
        )

        assertNull(controller.home(identity).admin?.groups?.single()?.gameToReview)
    }

    @Test
    fun preservesAnEmptyMemberHomeAndNullAdminBlock() {
        val controller = controller(
            fixed = HomeReadModel(
                member = HomeMemberReadModel(null, null, emptyList()),
                admin = null,
            ),
        )

        val response = controller.home(identity)

        assertNull(response.member.nextGame)
        assertNull(response.member.lastCompletedGame)
        assertEquals(emptyList(), response.member.groups)
        assertEquals(emptyList(), response.member.upcomingGames)
        assertNull(response.admin)
        assertNull(response.ownCharges)
    }

    private fun controller(
        onFind: (UUID) -> Unit = {},
        fixed: HomeReadModel? = null,
        receivables: br.com.saqz.sharedkernel.group.GroupReceivables = br.com.saqz.sharedkernel.group.GroupReceivables.NONE,
    ): MyHomeController {
        val repository = object : HomeRepository {
            override fun find(actorId: UUID, now: Instant, today: LocalDate): HomeReadModel {
                onFind(actorId)
                return fixed ?: HomeReadModel(
                    member = HomeMemberReadModel(
                        nextGame = HomeNextGame(
                            groupId = group,
                            groupName = "Grupo Praia",
                            gameId = nextGame,
                            local = "Quadra Central",
                            zoneId = "America/Sao_Paulo",
                            startsAt = now.plusSeconds(3_600),
                            confirmationDeadline = now,
                            capacity = 12,
                            confirmedCount = 8,
                            declinedCount = 1,
                            pendingCount = 2,
                            waitlistCount = 3,
                            ownAttendance = HomeOwnAttendance(AttendanceStatus.WAITLISTED, 7),
                            membershipType = AthleteMembershipType.AVULSO,
                            mensalistaPriority = false,
                            rosterPreview = HomeRosterPreview(
                                confirmed = listOf(HomeRosterMember("Ana", null)),
                                waitlisted = listOf(HomeRosterMember("Bruno", 7)),
                            ),
                        ),
                        lastCompletedGame = HomeLastCompletedGame(
                            groupId = group,
                            groupName = "Grupo Praia",
                            gameId = completedGame,
                            zoneId = "America/Sao_Paulo",
                            startsAt = now.minusSeconds(86_400),
                            confirmedCount = 10,
                            ownPlayed = true,
                        ),
                        groups = listOf(HomeMemberGroup(group, "Grupo Praia", GroupRole.ATHLETE, 20, 4)),
                        upcomingGames = listOf(
                            HomeUpcomingGame(
                                groupId = otherGroup,
                                groupName = "Grupo Quadra",
                                gameId = upcomingGame,
                                zoneId = "America/Sao_Paulo",
                                startsAt = now.plusSeconds(7_200),
                                confirmationDeadline = now.plusSeconds(3_600),
                                capacity = 10,
                                confirmedCount = 6,
                                ownStatus = null,
                            ),
                            HomeUpcomingGame(
                                groupId = group,
                                groupName = "Grupo Praia",
                                gameId = otherUpcomingGame,
                                zoneId = "America/Sao_Paulo",
                                startsAt = now.plusSeconds(10_800),
                                confirmationDeadline = now.plusSeconds(7_200),
                                capacity = 12,
                                confirmedCount = 3,
                                ownStatus = AttendanceStatus.CONFIRMED,
                            ),
                        ),
                    ),
                    admin = HomeAdminReadModel(
                        groups = listOf(
                            HomeAdminGroup(
                                id = group,
                                name = "Grupo Praia",
                                entryRequestCount = 2,
                                monthlyCharges = HomeMonthlyCharges(3, 450, YearMonth.from(today)),
                                gameToSettle = HomeGameToSettle(completedGame, now.minusSeconds(86_400), "America/Sao_Paulo", 2, 500),
                                gameToReview = HomeGameToReview(cancelledGame, now.minusSeconds(172_800), "America/Sao_Paulo", 3, 2),
                            ),
                        ),
                    ),
                    ownCharges = HomeOwnChargesReadModel(
                        groupCount = 2,
                        totalCents = 900,
                        groups = listOf(
                            HomeOwnChargeGroup(
                                groupId = group,
                                groupName = "Grupo Praia",
                                count = 2,
                                totalCents = 600,
                                nextDueDate = LocalDate.of(2026, 7, 10),
                                overdue = true,
                                pixKey = "racha@saqz.test",
                                pixLabel = "Tesoureiro",
                                oldest = HomeOwnChargeOldest.Monthly(
                                    month = YearMonth.of(2026, 7),
                                    dueDate = LocalDate.of(2026, 7, 10),
                                ),
                            ),
                            HomeOwnChargeGroup(
                                groupId = otherGroup,
                                groupName = "Grupo Quadra",
                                count = 1,
                                totalCents = 300,
                                nextDueDate = LocalDate.of(2026, 8, 10),
                                overdue = false,
                                pixKey = null,
                                pixLabel = null,
                                oldest = HomeOwnChargeOldest.Game(
                                    gameId = completedGame,
                                    startsAt = now.minusSeconds(86_400),
                                    zoneId = "America/Sao_Paulo",
                                    dueDate = LocalDate.of(2026, 8, 10),
                                ),
                            ),
                        ),
                    ),
                )
            }
        }
        return MyHomeController(
            actorResolver = VerifiedGroupActorResolver { actor },
            query = HomeQuery(repository, Clock.fixed(now, ZoneId.of("UTC")), ZoneId.of("America/Sao_Paulo")),
            receivables = receivables,
        )
    }
}
