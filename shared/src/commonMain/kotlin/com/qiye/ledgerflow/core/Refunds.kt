package com.qiye.ledgerflow.core

/** Read-only amounts for lists. Editing, reversal and balance calculations use the stored entries. */
fun LedgerState.netEntries(range: LongRange? = null): List<Entry> = entries.mapNotNull { entry ->
    if (entry.refundOfId != null || (range != null && entry.epochDay !in range)) return@mapNotNull null
    val refunds = refundsByExpense[entry.id] ?: return@mapNotNull entry
    entry.copy(amountMinor = entry.amountMinor - refunds.sumOf { it.amountMinor })
}

/** In receipt mode only refunds received in the selected window reduce its spending.
 * If the expense lies outside the window, retain the credit for category totals only.
 */
fun LedgerState.statisticsEntries(range: LongRange): List<Entry> {
    if (!settings.refundOnReceipt) return netEntries(range).filter { it.inStatistics() }
    val selected = entries.filter { it.epochDay in range && it.inStatistics() }
    val expenses = selected.filter { it.kind == EntryKind.EXPENSE }.mapTo(mutableSetOf()) { it.id }
    return selected.mapNotNull { entry ->
        if (entry.refundOfId in expenses) return@mapNotNull null
        val refunds = refundsByExpense[entry.id] ?: return@mapNotNull entry
        val credit = refunds.filter { it.epochDay in range && it.inStatistics() }.sumOf { it.amountMinor }
        entry.copy(amountMinor = entry.amountMinor - credit)
    }
}

private fun Entry.inStatistics() = !excludeFromStatistics && currencyCode == "CNY" && kind.isOrdinary()
