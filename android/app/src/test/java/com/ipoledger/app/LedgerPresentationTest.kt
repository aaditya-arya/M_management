package com.ipoledger.app

import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class LedgerPresentationTest {
    private fun record(id: String, kind: String, person: String, vararg lines: Pair<String, String>) = LedgerRecordView(
        id, kind, "REF-$id", "2026-01-10", "2026-01-10T10:00:0$id", person, if (person.isBlank()) "Capital provider" else "Priya Sharma",
        if (person.isBlank()) "" else "ipo-1", if (person.isBlank()) "" else "Example Technologies", "APP-1", BigDecimal("100"),
        lines.map { LedgerLineView(it.first, BigDecimal(it.second)) }
    )
    private val rows = listOf(record("1", "Opening Capital", "", "bank" to "1000.10", "capital" to "-1000.10"),
        record("2", "Advance to Participant", "priya", "advances" to "200.05", "bank" to "-200.05"),
        record("3", "Allotment debit confirmed", "priya", "investments" to "100.01", "advances" to "-100.01"),
        record("4", "Correction / reversal", "priya", "bank" to "200.05", "advances" to "-200.05"))

    @Test fun moneyRemainsExactAndNoncashDoesNotMoveCash() {
        val totals = ledgerTotals(rows)
        assertEquals(BigDecimal("1200.15"), totals.inflow); assertEquals(BigDecimal("200.05"), totals.outflow)
        assertEquals(BigDecimal("1000.10"), totals.net); assertTrue(totals.balanced)
        assertEquals(0, ledgerTotals(listOf(rows[2])).net.signum())
    }
    @Test fun combinedFiltersRespectExactAccountsAndPerson() {
        val result = filterLedger(rows, LedgerScope(participant="priya", account="investments", direction="none", ipo="ipo-1"))
        assertEquals(listOf("3"), result.map { it.id })
        assertTrue(filterLedger(rows, LedgerScope(participant="someone-else")).isEmpty())
    }
    @Test fun searchFindsHumanNamesAndSourceReferences() {
        assertEquals(3, filterLedger(rows, LedgerScope(query="Priya")).size)
        assertEquals(1, filterLedger(rows, LedgerScope(query="share acquisition cost")).size)
        assertEquals("1", filterLedger(rows, LedgerScope(query="REF-1")).single().id)
    }
    @Test fun runningBalanceUsesAllChronologicalPostingsAndExactPaise() {
        val balances=ledgerRunningCash(rows.reversed())
        assertEquals(BigDecimal("800.05"), balances["2"])
        assertEquals(BigDecimal("800.05"), balances["3"])
        assertEquals(BigDecimal("1000.10"), balances["4"])
    }
    @Test fun boundariesAndDirectionsHaveIndependentMeaning() {
        assertEquals(4, filterLedger(rows, LedgerScope(start="2026-01-10", end="2026-01-10")).size)
        assertTrue(filterLedger(rows, LedgerScope(start="2026-01-11")).isEmpty())
        assertEquals(listOf("2"), filterLedger(rows, LedgerScope(direction="out")).map { it.id })
    }
    @Test fun unbalancedViewIsDisclosed() {
        assertFalse(ledgerTotals(listOf(record("5","Bad import","", "bank" to "10.01", "capital" to "-10.00"))).balanced)
    }
}
