package com.ipoledger.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun JSONObject.ledgerRecords(index: SnapshotIndex = toSnapshotIndex()): List<LedgerRecordView> {
    return index.journals.map { journal ->
        val app = index.appsById[journal.s("application_id")]
        val person = index.peopleById[journal.s("participant_id")]
        val ipo = app?.let { index.iposById[it.s("ipo_id")] }
        LedgerRecordView(
            journal.s("id"), journal.s("kind"), journal.s("reference"), journal.s("date"), journal.s("created_at"),
            journal.s("participant_id"), person?.s("name") ?: "Capital provider", ipo?.s("id") ?: "", ipo?.s("company") ?: "", app?.s("reference") ?: "",
            journal.s("amount").toBigDecimalOrNull() ?: BigDecimal.ZERO,
            journal.rows("lines").map { LedgerLineView(it.s("account_code"), it.s("signed").toBigDecimal()) },
            journal.s("id") in index.reversedJournalIds
        )
    }
}

fun shortLedgerDate(date: String): String = runCatching {
    LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("en-IN")))
}.getOrDefault(date)

@Composable
fun LedgerSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    GlassPanel(modifier, content = content)
}

@Composable
fun NativeLedger(
    data: JSONObject,
    compact: Boolean = false,
    initialAccount: String = "",
    hideBalances: Boolean = false,
    onOpen: (String, JSONObject) -> Unit,
    onReport: () -> Unit,
    onViewAll: () -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    var person by rememberSaveable { mutableStateOf("") }
    var ipo by rememberSaveable { mutableStateOf("") }
    var account by rememberSaveable(initialAccount) { mutableStateOf(initialAccount) }
    var kind by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var direction by rememberSaveable { mutableStateOf("") }
    var filtersVisible by rememberSaveable(initialAccount) { mutableStateOf(initialAccount.isNotBlank()) }
    var entryView by rememberSaveable { mutableStateOf(false) }
    var visible by rememberSaveable { mutableIntStateOf(if (compact) 4 else 20) }
    var expanded by rememberSaveable { mutableStateOf("") }

    val index = remember(data) { data.toSnapshotIndex() }
    val records = remember(index) { data.ledgerRecords(index) }
    val scope = LedgerScope(query, person, ipo, account, kind, from, to, direction)
    val filtered = remember(records, scope) { filterLedger(records, scope) }
    val totals = remember(filtered) { ledgerTotals(filtered) }
    val balances = remember(records) { ledgerRunningCash(records) }
    val admin = data.optJSONObject("user")?.s("role") == "admin"
    val filtersCount = listOf(person, ipo, account, kind, from, to).count { it.isNotBlank() }
    val movementKinds = remember(records) { records.map { it.kind }.distinct().sorted().map { it to it } }

    LedgerSurface(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (compact) "Transactions" else "Explore your ledger",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    if (compact) "Latest posted movements" else "Connected journal lines · exact paise",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            if (compact) {
                TextButton(onClick = onViewAll) {
                    Text("View all", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            } else {
                StatusPill("Live", StatusTone.Mint)
                IconButton(onClick = onReport) {
                    Icon(Icons.Default.Description, "Open statements", Modifier.size(20.dp))
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassTextField(
                value = query,
                onValueChange = { query = it; visible = if (compact) 4 else 20 },
                placeholder = { Text("Find a person, issue, reference", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyMedium
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (filtersVisible || filtersCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { filtersVisible = !filtersVisible }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Tune,
                        "Filters${if (filtersCount > 0) ": $filtersCount active" else ""}",
                        Modifier.size(20.dp),
                        tint = if (filtersVisible || filtersCount > 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = filtersVisible,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReportChoice("Person", person, listOf("" to "All people") + index.people.map { it.s("id") to it.s("name") }) { person = it }
                ReportChoice("Issue", ipo, listOf("" to "All issues") + index.ipos.map { it.s("id") to it.s("company") }) { ipo = it }
                ReportChoice("Account", account, listOf("" to "All accounts") + ledgerAccountNames.entries.map { it.key to it.value }) { account = it }
                ReportChoice("Movement", kind, listOf("" to "All movements") + movementKinds) { kind = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassTextField(
                        from, { from = it },
                        label = { Text("From", fontSize = 12.sp) },
                        placeholder = { Text("YYYY-MM-DD", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                    GlassTextField(
                        to, { to = it },
                        label = { Text("To", fontSize = 12.sp) },
                        placeholder = { Text("YYYY-MM-DD", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                }
                if ((from.isNotBlank() && runCatching { LocalDate.parse(from) }.isFailure) || (to.isNotBlank() && runCatching { LocalDate.parse(to) }.isFailure))
                    Text("Use a complete date: YYYY-MM-DD", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                TextButton(onClick = { query = ""; person = ""; ipo = ""; account = ""; kind = ""; from = ""; to = ""; direction = "" }) {
                    Text("Clear filters")
                }
            }
        }

        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("" to "All", "in" to "Cash in", "out" to "Cash out", "none" to "Non-cash").forEach { (key, label) ->
                val selected = direction == key
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { direction = key }
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        AdaptiveAmounts(
            Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            first = { MiniLedgerStat("Posted cash in", if (hideBalances) "₹ •••••" else currency(totals.inflow.toPlainString()), it, true) },
            second = { MiniLedgerStat("Posted cash out", if (hideBalances) "₹ •••••" else currency(totals.outflow.toPlainString()), it) }
        )

        if (!compact) Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniLedgerStat("Net cash in view", if (hideBalances) "₹ •••••" else currency(totals.net.toPlainString()), Modifier.weight(1f))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                StatusPill(
                    text = if (totals.balanced) "Debits = credits" else "Review imbalance",
                    tone = if (totals.balanced) StatusTone.Mint else StatusTone.Rose
                )
                Text(
                    "${filtered.size} journals in view",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 6.dp))

        if (!compact) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${filtered.size} posted journal${if (filtered.size == 1) "" else "s"}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { entryView = !entryView }) {
                Icon(if (entryView) Icons.AutoMirrored.Filled.List else Icons.Default.TableRows, null, Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(if (entryView) "Journal view" else "Debit / credit", fontSize = 12.sp)
            }
        }

        if (filtered.isEmpty()) Column(
            Modifier.fillMaxWidth().padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.SearchOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("No movements match this view", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text("Change the search or filters to explore your records.", fontSize = 12.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        filtered.take(visible).forEachIndexed { rowIndex, record ->
            val open = expanded == record.id
            val chevronAngle by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
            val isInflow = record.cash.signum() > 0
            val isOutflow = record.cash.signum() < 0
            Column(Modifier.fillMaxWidth().animateContentSize()) {
                if (!entryView) Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = "Show entries for ${record.reference}") {
                            expanded = if (open) "" else record.id
                        }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = when {
                            isInflow -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = CircleShape,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when {
                                    isInflow -> Icons.Rounded.SouthWest
                                    isOutflow -> Icons.Rounded.NorthEast
                                    else -> Icons.Rounded.SwapHoriz
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (isInflow) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            record.kind,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            record.participantName + if (record.ipoName.isNotBlank()) " · ${record.ipoName}" else "",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val signedPrefix = when {
                            isInflow -> "+"
                            isOutflow -> "−"
                            else -> ""
                        }
                        val displayAmount = if (hideBalances) "₹ •••••" else "$signedPrefix${currency(record.value.abs().toPlainString())}"
                        Text(
                            displayAmount,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isInflow) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                shortLedgerDate(record.date) + if (record.reversed) " · Rev" else "",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                Icons.Default.ExpandMore,
                                null,
                                Modifier.size(14.dp).rotate(chevronAngle),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (open || entryView) Column(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (entryView) Text("${record.kind} · ${shortLedgerDate(record.date)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                    Text("Source: ${record.reference}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (admin) Text(
                        "Cash after entry: ${if (hideBalances) "₹ •••••" else currency(balances[record.id]?.toPlainString() ?: "")} · posting-date order",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LedgerEntryRow("Account", "Debit", "Credit", header = true)
                            record.lines.forEach { line ->
                                LedgerEntryRow(
                                    ledgerAccountNames[line.account] ?: line.account,
                                    if (line.signed.signum() > 0) (if (hideBalances) "••••" else currency(line.signed.toPlainString())) else "—",
                                    if (line.signed.signum() < 0) (if (hideBalances) "••••" else currency(line.signed.abs().toPlainString())) else "—"
                                )
                            }
                        }
                    }
                    TextButton(onClick = { index.journals.find { it.s("id") == record.id }?.let { onOpen("journal", it) } }) {
                        Text("Open source & audit details", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(5.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(14.dp))
                    }
                }
                if (rowIndex < filtered.take(visible).lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 18.dp))
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${minOf(visible, filtered.size)} of ${filtered.size} · INR", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (compact) TextButton(onClick = onViewAll) { Text("Full ledger", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            else if (filtered.size > visible) TextButton(onClick = { visible += 20 }) { Text("Show more", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
fun MiniLedgerStat(label: String, value: String, modifier: Modifier = Modifier, positive: Boolean = false) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (positive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun LedgerEntryRow(account: String, debit: String, credit: String, header: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Text(account, Modifier.weight(1.4f), fontSize = if (header) 10.sp else 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp)
        Text(debit, Modifier.weight(1f), fontSize = if (header) 10.sp else 12.sp, textAlign = TextAlign.End, fontWeight = if (header) FontWeight.Normal else FontWeight.Medium)
        Text(credit, Modifier.weight(1f), fontSize = if (header) 10.sp else 12.sp, textAlign = TextAlign.End, fontWeight = if (header) FontWeight.Normal else FontWeight.Medium)
    }
}
