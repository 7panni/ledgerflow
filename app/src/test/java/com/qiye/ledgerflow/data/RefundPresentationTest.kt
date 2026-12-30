package com.qiye.ledgerflow.data

import com.qiye.ledgerflow.cashflow.data.BudgetEntity
import com.qiye.ledgerflow.cashflow.data.BudgetPeriod
import com.qiye.ledgerflow.core.*
import com.qiye.ledgerflow.ui.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RefundPresentationTest {
    private val purchase = LedgerCalendar.parse("2026-11-30")
    private val receipt = purchase + 1
    private fun sample(): LedgerState {
        val budget = BudgetEntity(name="测试",totalCents=20000,remainingCents=20000,
            period=BudgetPeriod.MONTHLY,startDateEpochDay=purchase-29,endDateEpochDay=purchase,accountName="")
        var s = RichLedger.saveBudget(LedgerState(),budget)
        s = LedgerEngine.addAccount(s,"测试支付",20000)
        s = LedgerEngine.addAccount(s,"测试到账",0)
        s = LedgerEngine.saveEntry(s,EntryDraft(EntryKind.EXPENSE,10000,purchase,30,"测试",s.accounts.first().id),receipt)
        return refund(s,3000)
    }
    private fun refund(s:LedgerState, amount:Long) = LedgerEngine.saveEntry(s,
        EntryDraft(EntryKind.REFUND,amount,receipt,45,"测试",s.accounts.last().id,refundOfId=s.entries.first().id),receipt)

    @Test fun netRowsKeepTheOriginalAndAnUnsignedZero() {
        val partial = sample()
        val expense = partial.entries.first()
        assertEquals(expense.copy(amountMinor=7000),partial.netEntries().single())
        assertEquals("−¥70.00",partial.netEntries().single().toBill(partial).amountText())
        val full = refund(partial,7000)
        assertEquals(1,full.visibleEntryCount)
        assertEquals(0L,full.netEntries().single().amountMinor)
        assertEquals("¥0.00",full.netEntries().single().toBill(full).amountText())
        assertEquals(10000L,full.entries.first().amountMinor)
        assertEquals(10000L,LedgerEngine.balances(full).accountsMinor.getValue(full.accounts.first().id))
        assertEquals(10000L,LedgerEngine.balances(full).accountsMinor.getValue(full.accounts.last().id))
        assertEquals(partial.netEntries(),LedgerEngine.deleteEntry(full,full.entries.last().id).netEntries())
        val row = StatisticsData.rows(StatisticsData.entries(full,purchase..receipt),EntryKind.EXPENSE).single()
        assertEquals(1,row.entries.size)
        assertEquals(0L,row.amountMinor)
    }

    @Test fun timingChangesReportsAndFrozenBudgetOnly() {
        val original = sample()
        for (onReceipt in listOf(false,true)) {
            val s = original.copy(settings=original.settings.copy(refundOnReceipt=onReceipt))
            val oldSpend = if(onReceipt) 10000L else 7000L
            val newSpend = if(onReceipt) -3000L else 0L
            assertEquals(7000L,s.netEntries(purchase..purchase).single().amountMinor)
            assertTrue(s.netEntries(receipt..receipt).isEmpty())
            assertEquals(LedgerEngine.balances(original),LedgerEngine.balances(s))
            val cleared = DataModules.clearBook(s,receipt)
            val b = s.budgets.single()
            for ((day,expected) in listOf(purchase to oldSpend, receipt to newSpend)) {
                val cycle = BudgetRules.cycle(s,b,day)!!
                assertEquals(expected,BudgetRules.spent(s,b,cycle))
                assertEquals(expected,BudgetRules.spent(cleared,b,cycle))
                assertEquals(expected,LedgerEngine.periodSummary(s,day..day).expenseMinor)
                val details = StatisticsData.rows(StatisticsData.entries(s,day..day),EntryKind.EXPENSE)
                assertEquals(expected,details.sumOf { it.amountMinor })
                assertEquals(if(day==purchase) 1 else 0,details.sumOf { it.entries.size })
            }
            assertEquals(7000L,LedgerEngine.periodSummary(s,purchase..receipt).expenseMinor)
        }
    }

    @Test fun onlyColdStartOrAnExplicitWidgetRequestOpensTheForm() {
        val home = LedgerSettings()
        val quick = home.copy(startQuickEntry=true)
        assertFalse(shouldOpenQuickEntry(home,true,false))
        assertTrue(shouldOpenQuickEntry(quick,true,false))
        assertFalse(shouldOpenQuickEntry(quick,false,false))
        assertTrue(shouldOpenQuickEntry(home,false,true))
    }

    @Test fun settingsRoundTripAndLegacyDefaults() {
        val codec = JsonLedgerCodec()
        val state = sample().copy(settings=LedgerSettings(startQuickEntry=true,refundOnReceipt=true))
        val encoded = codec.encode(state)
        assertEquals(state,codec.decode(encoded))
        val old = JSONObject(encoded)
        old.getJSONObject("settings").apply { remove("startQuickEntry");remove("refundOnReceipt") }
        val restored = codec.decode(old.toString())
        assertFalse(restored.settings.startQuickEntry)
        assertFalse(restored.settings.refundOnReceipt)
        assertEquals(7000L,restored.netEntries().single().amountMinor)
    }
}
