package com.qiye.ledgerflow.data

import com.qiye.ledgerflow.cashflow.*
import com.qiye.ledgerflow.core.*
import com.qiyue.cashflow.shared.CoreRepeatRule
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeDatesTest {
    private val today = LocalDate.parse("2026-12-21")
    private val day = today.toEpochDay()

    @Test fun separatesOverdueWithoutMovingForecastBalances() {
        var state = LedgerEngine.savePlan(LedgerState(), PlanDraft("每周", EntryKind.EXPENSE,
            100, day - 14, "测试", repeatRule = CoreRepeatRule.WEEKLY))
        state = LedgerEngine.savePlan(state, PlanDraft("延期", EntryKind.INCOME, 50, day - 1, "测试"))
        state = RichLedger.postponeOccurrence(state, state.plans.last().id, day - 1, day + 6)
        val forecast = LedgerForecast.forecast(state, day, 8)
        val days = forecast.days.map {
            CashFlowDay(LocalDate.ofEpochDay(it.epochDay), it.cnyBalanceMinor, it.usdBalanceMinor,
                it.accountBalancesMinor, it.events.map { event -> event.toForecastEvent() })
        }
        val (overdue, upcoming) = days.homeEvents(today)
        assertEquals(listOf(today.minusDays(14), today.minusDays(7)), overdue.map { it.dueDate })
        assertEquals(listOf(today, today.plusDays(6)), upcoming.map { it.dueDate })
        assertEquals(-300L, days.first().balanceCents)
        assertEquals(-250L, days[6].balanceCents)
        assertEquals(-350L, days.last().balanceCents)
    }
}
