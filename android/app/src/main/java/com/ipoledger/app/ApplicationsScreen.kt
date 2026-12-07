package com.ipoledger.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val waitingStatuses = setOf("Draft", "Submitted", "Mandate Pending", "Block Confirmed", "Allotment Pending")
private val finalStatuses = setOf("Not Allotted", "Rejected", "Allotted", "Partially Sold", "Fully Sold")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApplicationsScreen(
    model: LedgerModel,
    index: SnapshotIndex,
    search: String,
    onSearch: (String) -> Unit,
    statusFilter: String,
    onStatusFilter: (String) -> Unit,
    onOpen: (String, JSONObject) -> Unit,
    onAction: (String, JSONObject) -> Unit,
    onOpenBatchTransfer: (String, JSONObject?, List<String>) -> Unit
) {
    val ipos = index.ipos
    var selectedIpoId by rememberSaveable { mutableStateOf(ipos.firstOrNull()?.s("id") ?: "") }
    val activeIpo = ipos.find { it.s("id") == selectedIpoId } ?: ipos.firstOrNull()
    val effectiveIpoId = activeIpo?.s("id") ?: ""

    var selectedIds by rememberSaveable(effectiveIpoId) { mutableStateOf(emptySet<String>()) }
    var showAddApplicants by rememberSaveable { mutableStateOf(false) }
    var groupAction by remember { mutableStateOf<Pair<String, List<JSONObject>>?>(null) }
    var checklistApp by remember { mutableStateOf<JSONObject?>(null) }

    val ipoApps = remember(index, effectiveIpoId) {
        if (effectiveIpoId.isBlank()) index.apps else index.appsByIpo[effectiveIpoId].orEmpty()
    }
    val filteredApps = remember(ipoApps, search, statusFilter, index) {
        ipoApps.filter { app ->
            val matchesStatus = statusFilter == "All" || app.s("status") == statusFilter
            val personName = index.personName(app.s("participant_id"))
            val ipoName = index.ipoName(app.s("ipo_id"))
            val matchesSearch = search.isBlank() ||
                app.toString().contains(search, ignoreCase = true) ||
                personName.contains(search, ignoreCase = true) ||
                ipoName.contains(search, ignoreCase = true)
            matchesStatus && matchesSearch
        }
    }

    val pendingApps = remember(ipoApps) { ipoApps.filter { it.s("status") in waitingStatuses } }
    val chosenApps = remember(ipoApps, selectedIds) { ipoApps.filter { it.s("id") in selectedIds } }
    val scopeApps = if (chosenApps.isNotEmpty()) chosenApps else ipoApps
    val noSharesChosen = remember(chosenApps) { chosenApps.filter { it.s("status") in waitingStatuses } }
    val blockCandidates = remember(scopeApps) {
        scopeApps.filter {
            !it.optBoolean("block_confirmed") &&
                !it.optBoolean("unblocked") &&
                it.optInt("allotted_qty") == 0 &&
                it.s("status") != "Reconciled"
        }
    }
    val unblockCandidates = remember(scopeApps) {
        scopeApps.filter {
            !it.optBoolean("unblocked") &&
                (it.s("status") in setOf("Not Allotted", "Rejected") ||
                    (it.optBoolean("block_confirmed") && it.s("status") in setOf("Allotted", "Partially Sold", "Fully Sold")))
        }
    }

    val appliedTotal = remember(ipoApps) {
        ipoApps.fold(BigDecimal.ZERO) { acc, a -> acc + (a.s("amount").toBigDecimalOrNull() ?: BigDecimal.ZERO) }
    }
    val blockedApps = remember(ipoApps) { ipoApps.filter { it.optBoolean("block_confirmed") && !it.optBoolean("unblocked") } }
    val blockedTotal = remember(blockedApps) {
        blockedApps.fold(BigDecimal.ZERO) { acc, a -> acc + (a.s("blocked").toBigDecimalOrNull() ?: BigDecimal.ZERO) }
    }
    val unblockedApps = remember(ipoApps) { ipoApps.filter { it.optBoolean("unblocked") } }
    val unblockedTotal = remember(unblockedApps) {
        unblockedApps.fold(BigDecimal.ZERO) { acc, a -> acc + (a.s("amount").toBigDecimalOrNull() ?: BigDecimal.ZERO) }
    }
    val allottedApps = remember(ipoApps) { ipoApps.filter { it.optInt("allotted_qty") > 0 } }
    val allottedTotal = remember(allottedApps) {
        allottedApps.fold(BigDecimal.ZERO) { acc, a -> acc + (a.s("debit").toBigDecimalOrNull() ?: BigDecimal.ZERO) }
    }
    val unmarkedCount = remember(ipoApps) {
        ipoApps.count {
            !it.optBoolean("block_confirmed") && !it.optBoolean("unblocked") &&
                it.optInt("allotted_qty") == 0 && it.s("status") != "Reconciled"
        }
    }
    val totalLots = remember(ipoApps) { ipoApps.sumOf { it.optInt("lots") } }

    LazyColumn(
        modifier = Modifier.testTag("records-list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Applications", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${filteredApps.size} record${if (filteredApps.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (model.data?.optBoolean("demo") == true) StatusPill("Demo", StatusTone.Aurora)
            }
        }

        item(key = "search") {
            GlassTextField(
                value = search,
                onValueChange = onSearch,
                label = { Text("Search records") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        if (ipos.isNotEmpty() && activeIpo != null) {
            item(key = "ipo-picker") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReportChoice(
                        label = "Choose IPO",
                        value = effectiveIpoId,
                        choices = ipos.map { it.s("id") to it.s("company") }
                    ) {
                        selectedIpoId = it
                        selectedIds = emptySet()
                    }
                    if (model.isAdmin) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onOpenBatchTransfer(
                                        "Advance to Participant",
                                        activeIpo,
                                        ipoApps.map { it.s("participant_id") }
                                    )
                                },
                                enabled = !model.offline,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                            ) {
                                Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send / return", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            LiquidButton(
                                onClick = { showAddApplicants = true },
                                enabled = !model.offline,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add applicants", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        } else if (model.isAdmin) {
            item(key = "empty-ipo") {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Start with an IPO", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Add an IPO issue first, then select everyone who applied together.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LiquidButton(
                            onClick = { onAction("ipo", JSONObject()) },
                            enabled = !model.offline,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Add an IPO") }
                    }
                }
            }
        }

        if (ipoApps.isNotEmpty()) {
            item(key = "money-summary") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoneySummaryTile(
                            label = "Applied total",
                            value = if (model.hideBalances) "₹ •••••" else currency(appliedTotal.toPlainString()),
                            subtitle = "${ipoApps.size} ${if (ipoApps.size == 1) "person" else "people"} · $totalLots ${if (totalLots == 1) "lot" else "lots"}",
                            modifier = Modifier.weight(1f)
                        )
                        MoneySummaryTile(
                            label = "Blocked in bank",
                            value = if (model.hideBalances) "₹ •••••" else currency(blockedTotal.toPlainString()),
                            subtitle = when {
                                blockedApps.isNotEmpty() -> "${blockedApps.size} ${if (blockedApps.size == 1) "mandate" else "mandates"} active"
                                unmarkedCount > 0 -> "$unmarkedCount not marked"
                                else -> "0 active"
                            },
                            highlight = blockedApps.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MoneySummaryTile(
                            label = "Unblocked",
                            value = if (model.hideBalances) "₹ •••••" else currency(unblockedTotal.toPlainString()),
                            subtitle = "${unblockedApps.size} released",
                            modifier = Modifier.weight(1f)
                        )
                        MoneySummaryTile(
                            label = "Allotted",
                            value = if (model.hideBalances) "₹ •••••" else currency(allottedTotal.toPlainString()),
                            subtitle = "${allottedApps.size} got shares",
                            highlight = allottedApps.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (model.isAdmin && !model.offline && activeIpo != null && pendingApps.isEmpty() &&
                activeIpo.s("status") in setOf("Upcoming", "Open", "Closed", "Allotment Pending")
            ) {
                item(key = "ipo-status-sync") {
                    val targetStatus = if (allottedApps.isNotEmpty()) "Allotted" else "Completed"
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "All results recorded",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    "IPO status is still ${activeIpo.s("status")}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    val payload = JSONObject()
                                        .put("company", activeIpo.s("company"))
                                        .put("category", activeIpo.s("category"))
                                        .put("open_date", activeIpo.s("open_date"))
                                        .put("close_date", activeIpo.s("close_date"))
                                        .put("allotment_date", activeIpo.s("allotment_date"))
                                        .put("listing_date", activeIpo.s("listing_date"))
                                        .put("price", activeIpo.s("price"))
                                        .put("price_low", activeIpo.s("price_low"))
                                        .put("lot_size", activeIpo.optInt("lot_size"))
                                        .put("status", targetStatus)
                                        .put("registrar", activeIpo.s("registrar"))
                                        .put("official_url", activeIpo.s("official_url"))
                                        .put("notes", activeIpo.s("notes"))
                                    model.submit("/ipos/${activeIpo.s("id")}", payload, "PATCH") {}
                                },
                                enabled = !model.busy
                            ) {
                                Text("Mark $targetStatus")
                            }
                        }
                    }
                }
            }
        }

        item(key = "status-filter") {
            ReportChoice(
                "Status",
                statusFilter,
                listOf("All" to "All statuses") + (ipoApps.map { it.s("status") } + listOf(statusFilter))
                    .filter { it != "All" }
                    .distinct()
                    .map { it to it }
            ) { onStatusFilter(it) }
        }

        if (model.isAdmin && ipoApps.isNotEmpty()) {
            item(key = "group-actions") {
                GlassPanel(Modifier.fillMaxWidth(), radius = 20.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedIds = if (chosenApps.size == ipoApps.size) emptySet()
                                    else ipoApps.map { it.s("id") }.toSet()
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = ipoApps.isNotEmpty() && chosenApps.size == ipoApps.size,
                                onCheckedChange = { checked ->
                                    selectedIds = if (checked) ipoApps.map { it.s("id") }.toSet() else emptySet()
                                }
                            )
                            Text(
                                if (chosenApps.isNotEmpty()) "${chosenApps.size} selected" else "Select applicants",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (pendingApps.isEmpty()) "All outcomes saved" else "${pendingApps.size} awaiting",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val uniformAmount = if (blockCandidates.isNotEmpty() &&
                            blockCandidates.all { it.s("amount") == blockCandidates.first().s("amount") }
                        ) blockCandidates.first().s("amount") else null

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { groupAction = "not_allotted" to pendingApps },
                                enabled = pendingApps.isNotEmpty() && !model.offline,
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Text("Nobody allotted")
                            }
                            if (noSharesChosen.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { groupAction = "not_allotted" to noSharesChosen },
                                    enabled = !model.offline,
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text("Not allotted (${noSharesChosen.size})")
                                }
                            }
                            if (blockCandidates.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = { groupAction = "block" to blockCandidates },
                                    enabled = !model.offline,
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, null, Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        if (uniformAmount != null) "Mark ${currency(uniformAmount)} blocked (${blockCandidates.size})"
                                        else "Mark blocked (${blockCandidates.size})"
                                    )
                                }
                            }
                            if (unblockCandidates.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = { groupAction = "unblock" to unblockCandidates },
                                    enabled = !model.offline,
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Icon(Icons.Rounded.LockOpen, null, Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Money unblocked (${unblockCandidates.size})")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filteredApps.isEmpty()) {
            item(key = "empty-apps") {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.SearchOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("No records in this view.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            items(filteredApps, key = { it.s("id") }) { app ->
                val appId = app.s("id")
                val personName = index.personName(app.s("participant_id"))
                val lots = app.optInt("lots", 1)
                val status = app.s("status")
                val isWaiting = status in waitingStatuses
                val blockConfirmed = app.optBoolean("block_confirmed")
                val unblocked = app.optBoolean("unblocked")
                val allottedQty = app.optInt("allotted_qty")

                val (chipText, chipTone) = when {
                    allottedQty > 0 -> "${if (model.hideBalances) "••••" else currency(app.s("debit"))} debited" to StatusTone.Mint
                    unblocked -> "Unblocked" to StatusTone.Neutral
                    blockConfirmed -> "${if (model.hideBalances) "••••" else currency(app.s("blocked"))} blocked" to StatusTone.Aurora
                    else -> "Block not marked" to StatusTone.Amber
                }
                val outcomeLabel = when {
                    allottedQty > 0 -> "Got $allottedQty shares"
                    status in setOf("Draft", "Submitted", "Mandate Pending") -> "Waiting for result"
                    status in setOf("Block Confirmed", "Allotment Pending") -> "Awaiting allotment"
                    else -> status
                }
                val outcomeTone = when {
                    allottedQty > 0 -> StatusTone.Mint
                    status == "Not Allotted" || status == "Rejected" -> StatusTone.Neutral
                    else -> StatusTone.Amber
                }
                val readyForAllotment = app.s("compliance_status") == "Approved" && status in setOf("Block Confirmed", "Allotment Pending")

                GlassPanel(
                    Modifier.fillMaxWidth().clickable { onOpen("application", app) },
                    radius = 20.dp
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (model.isAdmin) {
                                Checkbox(
                                    checked = appId in selectedIds,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + appId else selectedIds - appId
                                    }
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(personName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "$lots ${if (lots == 1) "lot" else "lots"} · ${if (model.hideBalances) "₹ •••••" else currency(app.s("amount"))}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusPill(outcomeLabel, outcomeTone)
                                StatusPill(chipText, chipTone)
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (model.isAdmin && isWaiting && !model.offline) {
                                TextButton(onClick = {
                                    if (readyForAllotment) onAction("allotment", app) else checklistApp = app
                                }) {
                                    Text("Got shares")
                                }
                            }
                            TextButton(onClick = { onOpen("application", app) }) {
                                Text("Details")
                                Spacer(Modifier.width(2.dp))
                                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddApplicants && activeIpo != null) {
        AddApplicantsSheet(
            ipo = activeIpo,
            index = index,
            model = model,
            onDismiss = { showAddApplicants = false },
            onIndividual = {
                showAddApplicants = false
                onAction("application", JSONObject().put("ipo_id", activeIpo.s("id")))
            }
        )
    }

    groupAction?.let { (action, apps) ->
        if (activeIpo != null) {
            GroupConfirmSheet(
                action = action,
                ipo = activeIpo,
                apps = apps,
                index = index,
                model = model,
                onDismiss = { groupAction = null },
                onDone = {
                    groupAction = null
                    selectedIds = emptySet()
                }
            )
        }
    }

    checklistApp?.let { app ->
        if (activeIpo != null) {
            AllotmentChecklistSheet(
                app = app,
                ipo = activeIpo,
                index = index,
                model = model,
                onDismiss = { checklistApp = null },
                onAction = onAction,
                onBatchAdvance = {
                    checklistApp = null
                    onOpenBatchTransfer("Advance to Participant", activeIpo, listOf(app.s("participant_id")))
                }
            )
        }
    }
}

@Composable
private fun MoneySummaryTile(
    label: String,
    value: String,
    subtitle: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddApplicantsSheet(
    ipo: JSONObject,
    index: SnapshotIndex,
    model: LedgerModel,
    onDismiss: () -> Unit,
    onIndividual: () -> Unit
) {
    val existingPeople = remember(index, ipo) {
        index.appsByIpo[ipo.s("id")].orEmpty().map { it.s("participant_id") }.toSet()
    }
    val available = remember(index, existingPeople) {
        index.people.filter { it.s("status") == "Active" && it.s("id") !in existingPeople }
    }
    val todayStr = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
    val defaultApplied = remember(ipo, todayStr) {
        val open = ipo.s("open_date")
        val close = ipo.s("close_date")
        when {
            open.isNotBlank() && todayStr < open -> open
            close.isNotBlank() && todayStr > close -> close
            else -> todayStr
        }
    }

    var selectedIds by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var lots by rememberSaveable { mutableStateOf("1") }
    var bid by rememberSaveable { mutableStateOf(ipo.s("price")) }
    var appliedDate by rememberSaveable { mutableStateOf(defaultApplied) }
    var blockConfirmed by rememberSaveable { mutableStateOf(false) }
    var localError by remember { mutableStateOf("") }
    val requestId = rememberSaveable { UUID.randomUUID().toString() }

    val lotSize = ipo.optInt("lot_size", 1).coerceAtLeast(1)
    val lotsInt = lots.toIntOrNull()?.takeIf { it > 0 }
    val bidDecimal = bid.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }
    val perPerson = if (lotsInt != null && bidDecimal != null) {
        bidDecimal.multiply(BigDecimal(lotsInt * lotSize))
    } else null
    val totalAmount = if (perPerson != null && selectedIds.isNotEmpty()) {
        perPerson.multiply(BigDecimal(selectedIds.size))
    } else null

    ModalBottomSheet(
        onDismissRequest = { if (!model.busy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .imePadding()
                .navigationBarsPadding()
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Who applied?", style = MaterialTheme.typography.headlineSmall)
                Text(ipo.s("company"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (available.isEmpty()) {
                    Text(
                        "Everyone active already has an application for this IPO, or no participants have been added.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Choose applicants", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        TextButton(onClick = {
                            selectedIds = if (selectedIds.size == available.size) emptySet()
                            else available.map { it.s("id") }.toSet()
                        }) {
                            Text(if (selectedIds.size == available.size) "Clear selection" else "Select everyone")
                        }
                    }

                    available.forEach { person ->
                        val pid = person.s("id")
                        val checked = pid in selectedIds
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedIds = if (checked) selectedIds - pid else selectedIds + pid }
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selectedIds = if (it) selectedIds + pid else selectedIds - pid
                                })
                                Text(person.s("name"), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassTextField(
                        value = lots,
                        onValueChange = { lots = it },
                        label = { Text("Lots / person") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    GlassTextField(
                        value = bid,
                        onValueChange = { bid = it },
                        label = { Text("Price / share (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                Text(
                    text = buildString {
                        append(perPerson?.let { "${currency(it.toPlainString())} per person" } ?: "— per person")
                        append(" · ${selectedIds.size} selected")
                        if (totalAmount != null) append(" · ${currency(totalAmount.toPlainString())} total")
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { blockConfirmed = !blockConfirmed }
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = blockConfirmed, onCheckedChange = { blockConfirmed = it })
                        Text(
                            "UPI / ASBA mandate already blocked (${perPerson?.let { currency(it.toPlainString()) } ?: "₹0"} per person)",
                            fontSize = 13.sp
                        )
                    }
                }

                GlassTextField(
                    value = appliedDate,
                    onValueChange = { appliedDate = it },
                    label = { Text("Applied on (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                TextButton(onClick = onIndividual) {
                    Text("Different account details? Add individually")
                }

                if (localError.isNotBlank()) Text(localError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                if (model.error.isNotBlank()) Text(model.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }

            LiquidButton(
                onClick = {
                    if (selectedIds.isEmpty()) {
                        localError = "Select at least one applicant."
                        return@LiquidButton
                    }
                    if (lotsInt == null || bidDecimal == null) {
                        localError = "Enter valid lots and bid price."
                        return@LiquidButton
                    }
                    localError = ""
                    val arr = JSONArray()
                    selectedIds.forEach { pid ->
                        arr.put(
                            JSONObject()
                                .put("ipo_id", ipo.s("id"))
                                .put("participant_id", pid)
                                .put("holder_id", pid)
                                .put("beneficial_owner_id", pid)
                                .put("applied_date", appliedDate.trim())
                                .put("lots", lotsInt)
                                .put("bid", bid.trim())
                                .apply { if (blockConfirmed) put("block_confirmed", true) }
                        )
                    }
                    val body = JSONObject().put("request_id", requestId).put("applications", arr)
                    model.submit("/application-groups/register", body, onDismiss)
                },
                enabled = !model.busy && selectedIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(if (model.busy) "Saving…" else "Add ${selectedIds.size} applicant${if (selectedIds.size == 1) "" else "s"}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupConfirmSheet(
    action: String,
    ipo: JSONObject,
    apps: List<JSONObject>,
    index: SnapshotIndex,
    model: LedgerModel,
    onDismiss: () -> Unit,
    onDone: () -> Unit
) {
    val todayStr = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
    val defaultDate = remember(action, ipo, todayStr) {
        if (action == "not_allotted") {
            val allot = ipo.s("allotment_date")
            if (allot.isNotBlank() && allot <= todayStr) allot else todayStr
        } else todayStr
    }
    var date by rememberSaveable { mutableStateOf(defaultDate) }
    var confirmed by rememberSaveable { mutableStateOf(false) }
    val requestId = rememberSaveable { UUID.randomUUID().toString() }

    val title = when (action) {
        "block" -> "Confirm bank blocks"
        "unblock" -> "Confirm money unblocked"
        else -> "No shares allotted"
    }
    val confirmLabel = when (action) {
        "block" -> "Bank / UPI mandates are blocked for everyone listed. This does not move cash."
        "unblock" -> "Their bank blocks were released. This does not record money returned to me."
        else -> "Everyone listed received zero shares."
    }

    ModalBottomSheet(
        onDismissRequest = { if (!model.busy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text("${ipo.s("company")} · ${apps.size} applicants", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    apps.forEach { app ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(index.personName(app.s("participant_id")), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(
                                when (action) {
                                    "block" -> "${currency(app.s("amount"))} blocked"
                                    "unblock" -> "${currency(app.s("amount"))} released"
                                    else -> "Not allotted"
                                },
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            GlassTextField(
                value = date,
                onValueChange = { date = it },
                label = { Text(if (action == "block") "Blocked on (YYYY-MM-DD)" else if (action == "unblock") "Unblocked on (YYYY-MM-DD)" else "Result date (YYYY-MM-DD)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { confirmed = !confirmed }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = confirmed, onCheckedChange = { confirmed = it })
                Text(confirmLabel, fontSize = 13.sp)
            }

            if (model.error.isNotBlank()) Text(model.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)

            LiquidButton(
                onClick = {
                    val ids = JSONArray().apply { apps.forEach { put(it.s("id")) } }
                    val body = JSONObject()
                        .put("request_id", requestId)
                        .put("ipo_id", ipo.s("id"))
                        .put("application_ids", ids)
                        .put("action", action)
                        .put("date", date.trim())
                        .put("confirmed", true)
                    model.submit("/application-groups/update", body, onDone)
                },
                enabled = !model.busy && confirmed,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Text(if (model.busy) "Saving…" else "Save for everyone")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchTransferSheet(
    model: LedgerModel,
    index: SnapshotIndex,
    initialKind: String = "Advance to Participant",
    ipo: JSONObject? = null,
    defaultPersonIds: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onDone: () -> Unit
) {
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    val activePeople = remember(index) {
        index.people.filter { it.s("status") == "Active" || (it.s("outstanding").toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO }
    }
    val ipoAppsMap = remember(index, ipo) {
        if (ipo == null) emptyMap() else index.appsByIpo[ipo.s("id")].orEmpty().associateBy { it.s("participant_id") }
    }

    val initialSelection = remember(kind, ipo, defaultPersonIds, activePeople) {
        when {
            defaultPersonIds.isNotEmpty() -> defaultPersonIds.toSet()
            kind == "Unused Funds Returned" -> activePeople.filter {
                (it.s("outstanding").toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO
            }.map { it.s("id") }.toSet()
            ipo != null -> ipoAppsMap.keys
            else -> emptySet()
        }
    }
    var selectedIds by remember { mutableStateOf(initialSelection) }
    val amounts = remember {
        mutableStateMapOf<String, String>().apply {
            activePeople.forEach { p ->
                val pid = p.s("id")
                put(
                    pid,
                    if (kind == "Unused Funds Returned") {
                        val out = p.s("outstanding").toBigDecimalOrNull() ?: BigDecimal.ZERO
                        if (out > BigDecimal.ZERO) out.toPlainString() else ""
                    } else {
                        ipoAppsMap[pid]?.s("amount") ?: ""
                    }
                )
            }
        }
    }
    var sharedAmount by rememberSaveable { mutableStateOf(ipoAppsMap.values.firstOrNull()?.s("amount") ?: "") }
    var reference by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()) }
    var confirmed by rememberSaveable { mutableStateOf(false) }
    var localError by remember { mutableStateOf("") }
    val requestId = rememberSaveable { UUID.randomUUID().toString() }

    val isAdvance = kind == "Advance to Participant"
    val validItems = selectedIds.mapNotNull { pid ->
        val raw = amounts[pid]?.trim().orEmpty()
        val dec = raw.toBigDecimalOrNull()
        if (dec != null && dec > BigDecimal.ZERO) pid to dec else null
    }
    val totalAmount = validItems.fold(BigDecimal.ZERO) { sum, (_, amt) -> sum + amt }
    val availableCash = index.kpis.s("cash").toBigDecimalOrNull() ?: BigDecimal.ZERO
    val exceedsCash = isAdvance && totalAmount > availableCash

    ModalBottomSheet(
        onDismissRequest = { if (!model.busy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .imePadding()
                .navigationBarsPadding()
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Send or return money", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${ipo?.let { "${it.s("company")} · " } ?: ""}Available cash ${currency(availableCash.toPlainString())}",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isAdvance,
                        onClick = {
                            if (!isAdvance) {
                                kind = "Advance to Participant"
                                selectedIds = if (ipo != null) ipoAppsMap.keys else emptySet()
                                activePeople.forEach { p ->
                                    val pid = p.s("id")
                                    amounts[pid] = ipoAppsMap[pid]?.s("amount") ?: ""
                                }
                            }
                        },
                        label = { Text("Send money") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !isAdvance,
                        onClick = {
                            if (isAdvance) {
                                kind = "Unused Funds Returned"
                                val withBalance = activePeople.filter {
                                    (it.s("outstanding").toBigDecimalOrNull() ?: BigDecimal.ZERO) > BigDecimal.ZERO
                                }
                                selectedIds = withBalance.map { it.s("id") }.toSet()
                                activePeople.forEach { p ->
                                    val out = p.s("outstanding").toBigDecimalOrNull() ?: BigDecimal.ZERO
                                    amounts[p.s("id")] = if (out > BigDecimal.ZERO) out.toPlainString() else ""
                                }
                            }
                        },
                        label = { Text("Money returned") },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isAdvance) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassTextField(
                            value = sharedAmount,
                            onValueChange = { sharedAmount = it },
                            label = { Text("Same amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        FilledTonalButton(
                            onClick = {
                                if (sharedAmount.isNotBlank()) {
                                    selectedIds.forEach { pid -> amounts[pid] = sharedAmount.trim() }
                                }
                            },
                            enabled = selectedIds.isNotEmpty() && sharedAmount.isNotBlank()
                        ) { Text("Apply") }
                    }
                }

                activePeople.forEach { person ->
                    val pid = person.s("id")
                    val checked = pid in selectedIds
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(checked = checked, onCheckedChange = {
                                selectedIds = if (it) selectedIds + pid else selectedIds - pid
                            })
                            Column(Modifier.weight(1f)) {
                                Text(person.s("name"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    "Outstanding: ${currency(person.s("outstanding"))}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GlassTextField(
                                value = amounts[pid] ?: "",
                                onValueChange = { amounts[pid] = it },
                                enabled = checked,
                                placeholder = { Text("0.00") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.width(120.dp),
                                singleLine = true
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Total ${if (isAdvance) "to send" else "returned"}: ${currency(totalAmount.toPlainString())} (${validItems.size} ${if (validItems.size == 1) "person" else "people"})",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        if (exceedsCash) {
                            Text("Exceeds available cash (${currency(availableCash.toPlainString())})", color = RoseNegative, fontSize = 12.sp)
                        }
                    }
                }

                GlassTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Bank / UPI reference") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                GlassTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Money moved on (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { confirmed = !confirmed },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = confirmed, onCheckedChange = { confirmed = it })
                    Text("I have verified the actual bank / UPI transfers.", fontSize = 13.sp)
                }

                if (localError.isNotBlank()) Text(localError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                if (model.error.isNotBlank()) Text(model.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }

            LiquidButton(
                onClick = {
                    if (selectedIds.isEmpty() || validItems.size != selectedIds.size) {
                        localError = "Enter a valid positive amount for everyone selected."
                        return@LiquidButton
                    }
                    if (reference.trim().length < 3) {
                        localError = "Enter a bank or UPI reference (3+ characters)."
                        return@LiquidButton
                    }
                    localError = ""
                    val itemsArray = JSONArray()
                    validItems.forEach { (pid, amt) ->
                        val item = JSONObject().put("participant_id", pid).put("amount", amt.toPlainString())
                        ipoAppsMap[pid]?.let { item.put("application_id", it.s("id")) }
                        itemsArray.put(item)
                    }
                    val body = JSONObject()
                        .put("request_id", requestId)
                        .put("kind", kind)
                        .put("date", date.trim())
                        .put("reference", reference.trim())
                        .put("confirmed", true)
                        .put("items", itemsArray)
                    model.submit("/capital/batch", body, onDone)
                },
                enabled = !model.busy && confirmed && selectedIds.isNotEmpty() && !exceedsCash,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text(
                    if (model.busy) "Saving…"
                    else if (isAdvance) "Send ${currency(totalAmount.toPlainString())}"
                    else "Record ${currency(totalAmount.toPlainString())} returned"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllotmentChecklistSheet(
    app: JSONObject,
    ipo: JSONObject,
    index: SnapshotIndex,
    model: LedgerModel,
    onDismiss: () -> Unit,
    onAction: (String, JSONObject) -> Unit,
    onBatchAdvance: () -> Unit
) {
    val person = index.peopleById[app.s("participant_id")]
    val reviewed = app.s("compliance_status") == "Approved"
    val blocked = app.optBoolean("block_confirmed") && app.s("status") in setOf("Block Confirmed", "Allotment Pending")
    val outstanding = person?.s("outstanding")?.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val needed = app.s("amount").toBigDecimalOrNull() ?: BigDecimal.ZERO
    val hasAdvance = outstanding >= needed
    val todayStr = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Before recording shares", style = MaterialTheme.typography.headlineSmall)
            Text(
                "${ipo.s("company")} · ${person?.s("name") ?: "Applicant"} · ${currency(app.s("amount"))}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ChecklistRow(
                title = "1. Professional review",
                subtitle = if (reviewed) "Approved (${app.s("compliance_reference").ifBlank { "Recorded" }})" else "Required before financial posting",
                done = reviewed,
                actionLabel = if (reviewed) null else "Record review",
                onAction = { onDismiss(); onAction("review", app) }
            )
            ChecklistRow(
                title = "2. Bank mandate block (${currency(app.s("amount"))})",
                subtitle = if (blocked) "Block confirmed" else "Confirm the mandate block matches the bid",
                done = blocked,
                actionLabel = if (blocked || !reviewed) null else "Confirm block",
                onAction = {
                    val body = if (!app.optBoolean("block_confirmed")) {
                        JSONObject()
                            .put("request_id", UUID.randomUUID().toString())
                            .put("ipo_id", ipo.s("id"))
                            .put("application_ids", JSONArray().put(app.s("id")))
                            .put("action", "block")
                            .put("date", todayStr)
                            .put("confirmed", true)
                    } else {
                        JSONObject()
                            .put("status", "Block Confirmed")
                            .put("block_amount", app.s("amount"))
                            .put("reference", "BLOCK-${app.s("reference")}")
                    }
                    val path = if (!app.optBoolean("block_confirmed")) "/application-groups/update" else "/applications/${app.s("id")}/status"
                    model.submit(path, body, onDismiss)
                }
            )
            ChecklistRow(
                title = "3. Participant advance",
                subtitle = "Outstanding: ${currency(outstanding.toPlainString())} · Needed: up to ${currency(needed.toPlainString())}",
                done = hasAdvance,
                actionLabel = if (hasAdvance) null else "Send advance",
                onAction = onBatchAdvance
            )

            LiquidButton(
                onClick = { onDismiss(); onAction("allotment", app) },
                enabled = reviewed && blocked,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp)
            ) {
                Text("Continue to Got shares")
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    title: String,
    subtitle: String,
    done: Boolean,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = if (done) BorderStroke(1.dp, MintPositive.copy(alpha = 0.5f)) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                null,
                tint = if (done) MintPositive else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (actionLabel != null) {
                FilledTonalButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}
