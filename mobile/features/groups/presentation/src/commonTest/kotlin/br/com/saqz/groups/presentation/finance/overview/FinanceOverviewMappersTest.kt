package br.com.saqz.groups.presentation.finance.overview

import br.com.saqz.groups.domain.finance.ChargeKind
import br.com.saqz.groups.domain.finance.FinanceOverviewQuery
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FinanceOverviewMappersTest {
    @Test
    fun `period options start at the current month cross the year and end with the year`() {
        val options = financePeriodOptions(LocalDate(2027, 2, 28))

        assertEquals(
            listOf(
                FinancePeriodUi(2027, 2),
                FinancePeriodUi(2027, 1),
                FinancePeriodUi(2026, 12),
                FinancePeriodUi(2026, 11),
                FinancePeriodUi(2026, 10),
                FinancePeriodUi(2026, 9),
                FinancePeriodUi(2027),
            ),
            options,
        )
        assertEquals(FinanceOverviewQuery(month = "2027-02"), options.first().query)
        assertEquals(FinanceOverviewQuery(year = 2027), options.last().query)
    }

    @Test
    fun `date range covers the whole month including leap day and the whole year`() {
        assertEquals(LocalDate(2028, 2, 1)..LocalDate(2028, 2, 29), FinancePeriodUi(2028, 2).dateRange())
        assertEquals(LocalDate(2026, 12, 1)..LocalDate(2026, 12, 31), FinancePeriodUi(2026, 12).dateRange())
        assertEquals(LocalDate(2026, 1, 1)..LocalDate(2026, 12, 31), FinancePeriodUi(2026).dateRange())
        assertTrue(FinancePeriodUi(2026).isYear)
    }

    @Test
    fun `sections sum cents and keep overdue first`() {
        val items = listOf(
            receivable("b", ChargeKind.Monthly, 4_050, day = 20, overdue = false),
            receivable("a", ChargeKind.Monthly, 4_000, day = 10, overdue = true),
            receivable("g", ChargeKind.Game, 2_000, day = 3, overdue = true),
        )

        val sections = receivableSections(items)

        assertEquals(listOf(ChargeKind.Monthly, ChargeKind.Game), sections.map { it.kind })
        assertEquals("R$ 80,50", sections[0].total)
        assertEquals(listOf(true, false), sections[0].groups.map { it.overdue })
        assertEquals("R$ 40,50", sections[0].groups[1].total)
        assertEquals(listOf("g"), sections[1].groups.single().items.map { it.chargeId })
    }

    private fun receivable(id: String, kind: ChargeKind, cents: Long, day: Int, overdue: Boolean) = FinanceReceivableUi(
        chargeId = id,
        groupId = "group",
        groupName = "Grupo",
        name = id,
        kind = kind,
        month = null,
        amount = "",
        amountCents = cents,
        dueDay = day,
        dueMonth = 12,
        overdue = overdue,
        version = 1,
    )
}
