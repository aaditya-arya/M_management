package com.ipoledger.app

import org.json.JSONObject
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

/** O(N) pre-indexed snapshot lookup structure to avoid repeated O(N^2) JSON traversals during composition. */
data class SnapshotIndex(
    val kpis: JSONObject,
    val people: List<JSONObject>,
    val ipos: List<JSONObject>,
    val apps: List<JSONObject>,
    val investments: List<JSONObject>,
    val trades: List<JSONObject>,
    val settlements: List<JSONObject>,
    val journals: List<JSONObject>,
    val issues: List<JSONObject>,
    val peopleById: Map<String, JSONObject>,
    val iposById: Map<String, JSONObject>,
    val appsById: Map<String, JSONObject>,
    val appsByIpo: Map<String, List<JSONObject>>,
    val agreementsByApp: Map<String, JSONObject>,
    val investmentsByApp: Map<String, JSONObject>,
    val reversedJournalIds: Set<String>
) {
    fun personName(id: String): String = peopleById[id]?.s("name") ?: "Capital provider"
    fun ipoName(id: String): String = iposById[id]?.s("company") ?: "Issue"
}

fun JSONObject.toSnapshotIndex(): SnapshotIndex {
    val kpis = optJSONObject("kpis") ?: JSONObject()
    val people = rows("people")
    val ipos = rows("ipos")
    val apps = rows("applications")
    val investments = rows("investments")
    val trades = rows("trades")
    val settlements = rows("settlements")
    val agreements = rows("agreements")
    val journals = rows("journals")
    val issues = optJSONObject("reconciliation")?.rows("issues") ?: emptyList()
    val reversedSet = HashSet<String>(journals.size)
    for (j in journals) {
        val rev = j.s("reversal_of")
        if (rev.isNotBlank()) reversedSet.add(rev)
    }
    return SnapshotIndex(
        kpis = kpis,
        people = people,
        ipos = ipos,
        apps = apps,
        investments = investments,
        trades = trades,
        settlements = settlements,
        journals = journals,
        issues = issues,
        peopleById = people.associateBy { it.s("id") },
        iposById = ipos.associateBy { it.s("id") },
        appsById = apps.associateBy { it.s("id") },
        appsByIpo = apps.groupBy { it.s("ipo_id") },
        agreementsByApp = agreements.associateBy { it.s("application_id") },
        investmentsByApp = investments.associateBy { it.s("application_id") },
        reversedJournalIds = reversedSet
    )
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
