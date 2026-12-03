package com.ipoledger.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun JSONObject.ledgerRecords(): List<LedgerRecordView> {
    val journals = rows("journals")
    return journals.map { journal ->
        val app = rows("applications").find { it.s("id") == journal.s("application_id") }
        val person = rows("people").find { it.s("id") == journal.s("participant_id") }
        val ipo = rows("ipos").find { it.s("id") == app?.s("ipo_id") }
        LedgerRecordView(journal.s("id"), journal.s("kind"), journal.s("reference"), journal.s("date"), journal.s("created_at"),
            journal.s("participant_id"), person?.s("name") ?: "Capital provider", ipo?.s("id") ?: "", ipo?.s("company") ?: "", app?.s("reference") ?: "",
            journal.s("amount").toBigDecimalOrNull() ?: BigDecimal.ZERO,
            journal.rows("lines").map { LedgerLineView(it.s("account_code"), it.s("signed").toBigDecimal()) },
            journals.any { it.s("reversal_of") == journal.s("id") })
    }
}

fun shortLedgerDate(date: String): String = runCatching { LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("en-IN"))) }.getOrDefault(date)

@Composable
fun LedgerSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.animateContentSize(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp), content = content)
}

@Composable
fun NativeLedger(data: JSONObject, compact: Boolean = false, initialAccount: String = "", onOpen: (String, JSONObject) -> Unit, onReport: () -> Unit, onViewAll: () -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }; var person by rememberSaveable { mutableStateOf("") }
    var ipo by rememberSaveable { mutableStateOf("") }; var account by rememberSaveable(initialAccount) { mutableStateOf(initialAccount) }
    var kind by rememberSaveable { mutableStateOf("") }; var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }; var direction by rememberSaveable { mutableStateOf("") }
    var filtersVisible by rememberSaveable(initialAccount) { mutableStateOf(initialAccount.isNotBlank()) }; var entryView by rememberSaveable { mutableStateOf(false) }
    var visible by rememberSaveable { mutableIntStateOf(if (compact) 4 else 20) }
    var expanded by rememberSaveable { mutableStateOf("") }
    val records = remember(data) { data.ledgerRecords() }
    val scope = LedgerScope(query, person, ipo, account, kind, from, to, direction)
    val filtered = remember(records, scope) { filterLedger(records, scope) }
    val totals = remember(filtered) { ledgerTotals(filtered) }
    val balances = remember(records) { ledgerRunningCash(records) }
    val admin = data.optJSONObject("user")?.s("role") == "admin"
    val filtersCount = listOf(person, ipo, account, kind, from, to).count { it.isNotBlank() }
    LedgerSurface(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(18.dp, 18.dp, 14.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("EVERY MOVEMENT, CONNECTED", fontSize = 9.sp, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (compact) "Your live ledger" else "Explore your ledger", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 5.dp))
            }
            Text("● Live", fontSize = 11.sp, color = MaterialTheme.colorScheme.secondary)
            IconButton(onClick = onReport) { Icon(Icons.Default.Description, "Open statements", Modifier.size(19.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it; visible = if (compact) 4 else 20 }, placeholder = { Text("Find a person, IPO, reference", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) }, singleLine = true,
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), textStyle = MaterialTheme.typography.bodySmall)
            FilledTonalIconButton(onClick = { filtersVisible = !filtersVisible }) { Icon(Icons.Default.Tune, "Filters${if (filtersCount > 0) ": $filtersCount active" else ""}", Modifier.size(20.dp)) }
        }
        AnimatedVisibility(filtersVisible) {
            Column(Modifier.fillMaxWidth().padding(16.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportChoice("Person", person, listOf("" to "All people") + data.rows("people").map { it.s("id") to it.s("name") }) { person = it }
                ReportChoice("IPO", ipo, listOf("" to "All issues") + data.rows("ipos").map { it.s("id") to it.s("company") }) { ipo = it }
                ReportChoice("Account", account, listOf("" to "All accounts") + ledgerAccountNames.entries.map { it.key to it.value }) { account = it }
                ReportChoice("Movement", kind, listOf("" to "All movements") + records.map { it.kind }.distinct().sorted().map { it to it }) { kind = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(from, { from = it }, label = { Text("From", fontSize = 12.sp) }, placeholder = { Text("YYYY-MM-DD", fontSize = 10.sp) },
                        modifier = Modifier.weight(1f), singleLine = true, textStyle = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(to, { to = it }, label = { Text("To", fontSize = 12.sp) }, placeholder = { Text("YYYY-MM-DD", fontSize = 10.sp) },
                        modifier = Modifier.weight(1f), singleLine = true, textStyle = MaterialTheme.typography.bodySmall)
                }
                if ((from.isNotBlank() && runCatching { LocalDate.parse(from) }.isFailure) || (to.isNotBlank() && runCatching { LocalDate.parse(to) }.isFailure))
                    Text("Use a complete date: YYYY-MM-DD", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                TextButton(onClick = { query = ""; person = ""; ipo = ""; account = ""; kind = ""; from = ""; to = ""; direction = "" }) { Text("Clear filters") }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("" to "All", "in" to "Cash in", "out" to "Cash out", "none" to "Non-cash").forEach { (key, label) ->
                FilterChip(selected = direction == key, onClick = { direction = key }, label = { Text(label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer))
            }
        }
        Row(Modifier.fillMaxWidth().padding(18.dp, 0.dp, 18.dp, 15.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniLedgerStat("Posted cash in", currency(totals.inflow.toPlainString()), Modifier.weight(1f), true)
            MiniLedgerStat("Posted cash out", currency(totals.outflow.toPlainString()), Modifier.weight(1f))
        }
        if (!compact) Row(Modifier.fillMaxWidth().padding(18.dp, 0.dp, 18.dp, 15.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniLedgerStat("Net cash in view", currency(totals.net.toPlainString()), Modifier.weight(1f))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Default.VerifiedUser, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                    Text(if (totals.balanced) "Debits = credits" else "Review imbalance", fontSize = 12.sp, color = if (totals.balanced) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
                }
                Text("${filtered.size} journals in view", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))
        if (!compact) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${filtered.size} posted journal${if (filtered.size == 1) "" else "s"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { entryView = !entryView }) { Icon(if (entryView) Icons.AutoMirrored.Filled.List else Icons.Default.TableRows, null, Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text(if (entryView) "Journal view" else "Debit / credit", fontSize = 12.sp) }
        }
        if (filtered.isEmpty()) Column(Modifier.fillMaxWidth().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.SearchOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("No movements match this view", fontSize = 14.sp)
            Text("Change the search or filters to explore your records.", fontSize = 12.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        filtered.take(visible).forEach { record ->
            val open = expanded == record.id
            Column(Modifier.fillMaxWidth().animateContentSize()) {
                if (!entryView) Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Show entries for ${record.reference}") { expanded = if (open) "" else record.id }.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    Surface(color = if (record.cash.signum() > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                        Icon(if (record.cash.signum() > 0) Icons.Default.SouthWest else if (record.cash.signum() < 0) Icons.Default.NorthEast else Icons.Default.SwapHoriz,
                            null, Modifier.padding(9.dp).size(17.dp), tint = if (record.cash.signum() > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(record.kind, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp)
                        Text(record.participantName + if (record.ipoName.isNotBlank()) " · ${record.ipoName}" else "", fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        Text(shortLedgerDate(record.date) + if (record.reversed) " · Reversed" else "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                    }
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 126.dp)) {
                        Text(currency(record.value.toPlainString()), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(if (record.cash.signum() == 0) "No cash movement" else "${if (record.cash.signum() > 0) "+" else ""}${currency(record.cash.toPlainString())} cash",
                            fontSize = 10.sp, lineHeight = 15.sp, textAlign = TextAlign.End, color = if (record.cash.signum() > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp))
                        Icon(Icons.Default.ExpandMore, null, Modifier.padding(top = 4.dp).size(14.dp).rotate(if (open) 180f else 0f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (open || entryView) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (entryView) Text("${record.kind} · ${shortLedgerDate(record.date)}", fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 10.dp))
                    Text("Source: ${record.reference}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (admin) Text("Cash after entry: ${currency(balances[record.id]?.toPlainString() ?: "")} · posting-date order", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            LedgerEntryRow("Account", "Debit", "Credit", header = true)
                            record.lines.forEach { line -> LedgerEntryRow(ledgerAccountNames[line.account] ?: line.account,
                                if (line.signed.signum() > 0) currency(line.signed.toPlainString()) else "—",
                                if (line.signed.signum() < 0) currency(line.signed.abs().toPlainString()) else "—") }
                        }
                    }
                    TextButton(onClick = { data.rows("journals").find { it.s("id") == record.id }?.let { onOpen("journal", it) } }) {
                        Text("Open source & audit details", fontSize = 12.sp); Spacer(Modifier.width(5.dp)); Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(14.dp))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${minOf(visible, filtered.size)} of ${filtered.size} · INR", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (compact) TextButton(onClick = onViewAll) { Text("Full ledger", fontSize = 12.sp) }
            else if (filtered.size > visible) TextButton(onClick = { visible += 20 }) { Text("Show more", fontSize = 12.sp) }
        }
    }
}

@Composable
fun MiniLedgerStat(label: String, value: String, modifier: Modifier = Modifier, positive: Boolean = false) {
    Column(modifier) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = if (positive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun LedgerEntryRow(account: String, debit: String, credit: String, header: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Text(account, Modifier.weight(1.4f), fontSize = if (header) 10.sp else 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp)
        Text(debit, Modifier.weight(1f), fontSize = if (header) 10.sp else 12.sp, textAlign = TextAlign.End)
        Text(credit, Modifier.weight(1f), fontSize = if (header) 10.sp else 12.sp, textAlign = TextAlign.End)
    }
}
