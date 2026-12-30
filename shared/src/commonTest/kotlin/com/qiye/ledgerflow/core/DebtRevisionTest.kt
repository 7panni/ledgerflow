package com.qiye.ledgerflow.core

import kotlin.test.*

class DebtRevisionTest {
    private val today = LedgerCalendar.parse("2026-12-28")
    private fun add(s: LedgerState, day: Long) = RichLedger.createDebt(s, DebtKind.LENT, "小张", 10000, day, null, today+5, 0, "", today)
    private val loans = add(add(LedgerState(), today-3), today-1)
    private val id = loans.debts.last().id
    private fun edit(s: LedgerState, day: Long) = RichLedger.reviseDebt(s,id,"小张",15000,day,today+6,100,"第二笔",today,true)

    @Test fun editAndDeleteOneLoan() {
        val next = edit(loans,today-2)
        assertEquals(1,DebtGroups.people(next).size)
        assertEquals(loans.debts.first(),next.debts.first())
        assertEquals(loans.entries.first(),next.entries.first())
        val opening = next.entries.single { it.debtId == id }
        assertEquals(today-2,opening.epochDay)
        assertEquals(15000L,opening.amountMinor)
        assertEquals("第二笔",opening.note)
        assertEquals(listOf(15000L,100L),next.plans.filter { it.debtId==id }.map { it.amountMinor })
        val left = RichLedger.deleteDebt(next,id)
        assertEquals(loans.debts.first(),left.debts.single())
        assertEquals(loans.entries.first(),left.entries.single())
        assertEquals(loans.plans.first(),left.plans.single())
        assertTrue(DebtGroups.people(RichLedger.deleteDebt(left,left.debts.single().id)).isEmpty())
    }

    @Test fun protectRepayments() {
        val paid = DebtGroups.repay(loans,DebtGroups.all(loans).single().key,12000,today,600,null,"",today,"test")
        assertEquals(13000L,RichLedger.outstanding(edit(paid,today-2),id))
        assertFailsWith<IllegalArgumentException> { edit(paid,today-4) }
        assertFailsWith<IllegalArgumentException> { RichLedger.deleteDebt(paid,id) }
        assertFailsWith<IllegalArgumentException> { edit(loans,today+1) }
    }
}
