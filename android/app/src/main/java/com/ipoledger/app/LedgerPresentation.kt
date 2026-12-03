package com.ipoledger.app

import java.math.BigDecimal
import java.util.Locale

val ledgerAccountNames = mapOf(
    "bank" to "Administrator cash", "capital" to "Capital contributions", "advances" to "Participant advances",
    "investments" to "Share acquisition cost", "receivables" to "Sale receivables", "gains" to "Realized gains / losses",
    "charges" to "Transaction charges", "payable" to "Participant profit payable", "distributions" to "Profit allocations",
    "suspense" to "Awaiting reconciliation"
)
data class LedgerLineView(val account: String, val signed: BigDecimal)
data class LedgerRecordView(
    val id: String, val kind: String, val reference: String, val date: String, val createdAt: String,
    val participantId: String, val participantName: String, val ipoId: String, val ipoName: String,
    val applicationReference: String, val value: BigDecimal, val lines: List<LedgerLineView>, val reversed: Boolean = false
) {
    val cash: BigDecimal get() = lines.filter { it.account == "bank" }.fold(BigDecimal.ZERO) { total, line -> total + line.signed }
}
data class LedgerScope(
    val query: String = "", val participant: String = "", val ipo: String = "", val account: String = "",
    val kind: String = "", val start: String = "", val end: String = "", val direction: String = ""
)
data class LedgerTotals(val inflow: BigDecimal, val outflow: BigDecimal, val net: BigDecimal, val debit: BigDecimal, val credit: BigDecimal) {
    val balanced: Boolean get() = debit.compareTo(credit) == 0
}

fun filterLedger(records: List<LedgerRecordView>, scope: LedgerScope): List<LedgerRecordView> = records.filter { row ->
    val text = (listOf(row.kind, row.reference, row.id, row.participantName, row.ipoName, row.applicationReference)
        + row.lines.map { ledgerAccountNames[it.account] ?: it.account }).joinToString(" ").lowercase(Locale.ROOT)
    (scope.query.isBlank() || text.contains(scope.query.trim().lowercase(Locale.ROOT))) &&
        (scope.participant.isBlank() || row.participantId == scope.participant) && (scope.ipo.isBlank() || row.ipoId == scope.ipo) &&
        (scope.account.isBlank() || row.lines.any { it.account == scope.account }) && (scope.kind.isBlank() || row.kind == scope.kind) &&
        (scope.start.isBlank() || row.date >= scope.start) && (scope.end.isBlank() || row.date <= scope.end) &&
        (scope.direction.isBlank() || when (scope.direction) { "in" -> row.cash.signum() > 0; "out" -> row.cash.signum() < 0; else -> row.cash.signum() == 0 })
}

fun ledgerTotals(records: List<LedgerRecordView>): LedgerTotals {
    var incoming = BigDecimal.ZERO; var outgoing = BigDecimal.ZERO; var debit = BigDecimal.ZERO; var credit = BigDecimal.ZERO
    records.forEach { record ->
        if (record.cash.signum() > 0) incoming += record.cash else outgoing -= record.cash
        record.lines.forEach { line -> if (line.signed.signum() > 0) debit += line.signed else credit -= line.signed }
    }
    return LedgerTotals(incoming, outgoing, incoming - outgoing, debit, credit)
}

fun ledgerRunningCash(records: List<LedgerRecordView>): Map<String, BigDecimal> {
    var amount = BigDecimal.ZERO
    return records.sortedWith(compareBy<LedgerRecordView> { it.date }.thenBy { it.createdAt }.thenBy { it.id }).associate { record ->
        amount += record.cash; record.id to amount
    }
}
