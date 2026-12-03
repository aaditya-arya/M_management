package com.ipoledger.app

import android.Manifest
import android.app.Activity
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

fun currency(value: String): String = runCatching {
    // Format Indian grouping explicitly; many Android locale providers use western grouping.
    val amount = BigDecimal(value).setScale(2, java.math.RoundingMode.HALF_UP)
    val parts = amount.abs().toPlainString().split('.')
    val whole = parts[0]
    val grouped = if (whole.length <= 3) whole else whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
    (if (amount.signum() < 0) "−" else "") + "₹" + grouped + "." + parts[1]
}.getOrDefault("—")

class MainActivity : ComponentActivity() {
    private lateinit var model: LedgerModel
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model = ViewModelProvider(this)[LedgerModel::class.java]
        setContent {
            LedgerTheme(dark = model.darkMode) {
                SideEffect { WindowCompat.getInsetsController(window, window.decorView).apply { isAppearanceLightStatusBars = !model.darkMode; isAppearanceLightNavigationBars = !model.darkMode } }
                LedgerApp(model, this, ::biometric)
            }
        }
    }
    override fun onStop() {
        super.onStop()
        if (::model.isInitialized && model.authenticated && model.biometricEnabled && !isChangingConfigurations) model.locked = true
    }
    fun biometric(onSuccess: () -> Unit) {
        try {
            val prompt = BiometricPrompt.Builder(this).setTitle("Unlock IPO Ledger")
                .setDescription("Authenticate to view your capital workspace")
                .setNegativeButton("Cancel", mainExecutor) { _, _ -> }.build()
            prompt.authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onSuccess() }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { model.error = errString.toString() }
            })
        } catch (e: Exception) { model.error = e.message ?: "Biometrics are unavailable on this device" }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LedgerApp(model: LedgerModel, activity: ComponentActivity, onBiometric: (() -> Unit) -> Unit, synchronize: Boolean = true) {
    var destination by rememberSaveable { mutableStateOf("Home") }
    var section by rememberSaveable { mutableStateOf("") }
    var ledgerAccount by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("All") }
    var selected by rememberSaveable(stateSaver = RecordStateSaver) { mutableStateOf<Pair<String, JSONObject>?>(null) }
    var form by rememberSaveable(stateSaver = RecordStateSaver) { mutableStateOf<Pair<String, JSONObject>?>(null) }
    var info by remember { mutableStateOf("") }
    var reportPath by rememberSaveable { mutableStateOf("") }
    val exportDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) model.downloadReport(reportPath, uri) { info = "Report saved to your selected location" }
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        info = if (it) "${scheduleReminders(activity, model)} reminders scheduled" else "Notification permission was declined"
    }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val app = selected?.second?.s("id") ?: return@let
            val mime = activity.contentResolver.getType(it) ?: "application/octet-stream"
            val bytes = activity.contentResolver.openInputStream(it)?.use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (output.size() <= 10 * 1024 * 1024) { val count = stream.read(buffer); if (count < 0) break; output.write(buffer, 0, count) }
                output.toByteArray()
            }
            if (bytes != null) model.upload(app, "Evidence-${System.currentTimeMillis()}.${if(mime=="application/pdf")"pdf" else if(mime=="image/png")"png" else "jpg"}", mime, bytes)
        }
    }
    val feedback = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model.savedMessage) {
        if (model.savedMessage.isNotBlank()) {
            feedback.performHapticFeedback(HapticFeedbackType.Confirm)
            snackbar.showSnackbar(model.savedMessage)
            model.savedMessage = ""
        }
    }
    val adaptive = currentAdaptiveWindow()
    val keyboardVisible = WindowInsets.isImeVisible
    LaunchedEffect(model.authenticated) { if (!model.authenticated) { selected = null; form = null; destination = "Home"; section = ""; search = ""; ledgerAccount = "" } }
    LaunchedEffect(model.authenticated, model.locked, synchronize) {
        if (synchronize && model.authenticated && !model.locked) { model.synchronize(); model.observeChanges() }
    }
    if (!model.authenticated) { LoginScreen(model); return }
    if (model.locked) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Lock, null, Modifier.size(46.dp), tint = MaterialTheme.colorScheme.primary)
            Text("Your capital stays private.", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 22.dp))
            LiquidButton(onClick = { onBiometric { model.locked = false; model.reload() } }) { Text("Unlock with biometrics") }
            TextButton(onClick = { model.logout() }) { Text("Sign out and use password") }
            if (model.error.isNotBlank()) Text(model.error, color = MaterialTheme.colorScheme.error)
        }; return
    }
    val data = model.data
    val navigate: (String) -> Unit = { destination = it; section = ""; search = ""; statusFilter = "All"; ledgerAccount = "" }
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    if (adaptive.useRail) AdaptiveNavigation(destination, adaptive, navigate)
    Scaffold(modifier = Modifier.weight(1f), snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!adaptive.compactHeader) Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Default.StackedBarChart, null, Modifier.padding(9.dp).size(22.dp), tint = MaterialTheme.colorScheme.secondary)
                }
                Column { Text("ipo ledger", fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = (-.7).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (adaptive.fontScale <= 1.3f) Text(if(data?.optBoolean("demo")==true) "DEMO WORKSPACE / INR" else "PERSONAL CAPITAL DESK", fontSize = 9.sp, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } }, actions = { IconButton(onClick = { model.reload() }) { Icon(Icons.Default.Refresh, "Synchronize", Modifier.size(21.dp)) }; IconButton(onClick = { model.toggleTheme() }) { Icon(Icons.Default.Contrast, "Toggle theme", Modifier.size(21.dp)) } })
    }, bottomBar = {
        if (!adaptive.useRail && !keyboardVisible) AdaptiveNavigation(destination, adaptive, navigate)
    }, floatingActionButton = {
        if (model.isAdmin && !model.offline && !keyboardVisible) FloatingActionButton(onClick = { form = "actions" to JSONObject() }, containerColor = MaterialTheme.colorScheme.primary) { Icon(Icons.Default.Add, "Quick entry") }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            Surface(color = if (model.offline) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer) {
                Text(if (adaptive.compactHeader) { if (model.offline) "Offline · cached snapshot" else "Synchronized · ${data?.s("as_of")?.take(10) ?: "loading"}" } else if (model.offline) "Offline · cached ${data?.s("as_of")?.take(16) ?: "snapshot"}. Connect to make changes." else "Synchronized · ${data?.s("as_of")?.take(16) ?: "loading"} UTC", fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp))
            }
            if (data?.optBoolean("demo") == true) Text(if (adaptive.compactHeader) "Demo workspace · fictional records" else "Fictional records. No live IPO or market data.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(18.dp, 7.dp))
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (model.error.isNotBlank()) Text(model.error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(16.dp, 8.dp))
            if (info.isNotBlank()) TextButton(onClick = { info = "" }) { Text(info) }
            if (data == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LiquidButton(onClick = { model.reload() }) { Text("Retry loading records") } }; return@Column }
            val k = data.optJSONObject("kpis") ?: JSONObject()
            val people = data.rows("people"); val ipos = data.rows("ipos"); val apps = data.rows("applications")
            fun person(id: String) = people.find { it.s("id") == id }?.s("name") ?: "Capital provider"
            fun issue(id: String) = ipos.find { it.s("id") == id }?.s("company") ?: "IPO"
            if (destination == "Home") {
                LedgerHome(model,
                    onNavigate = { next, target -> destination = next; section = target; search = ""; statusFilter = "All"; ledgerAccount = "" },
                    onStatus = { status -> destination = "Applications"; section = ""; statusFilter = status; search = "" },
                    onAccount = { account -> destination = "More"; section = "Transactions"; ledgerAccount = account },
                    onOpen = { kind, row -> selected = kind to row }, onAction = { kind, row -> form = kind to row })
            } else if (destination == "More" && section.isBlank()) {
                LazyColumn(modifier = Modifier.testTag("more-menu"), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(listOf("Capital", "Investments", "Trades", "Settlements", "Transactions", "Reconciliation", "Reports")) { label -> InfoCard(label, when (label) {
                        "Capital" -> "Cash ${currency(k.s("cash"))} / advances ${currency(k.s("advances"))}"
                        "Investments" -> "${data.rows("investments").sumOf { it.optInt("remaining_qty") }} shares / cost ${currency(k.s("invested"))}"
                        "Trades" -> "${data.rows("trades").size} recorded exits / ${currency(k.s("receivables"))} awaiting receipt"
                        "Settlements" -> "${currency(k.s("payable"))} still payable to participants"
                        "Transactions" -> "${data.rows("journals").size} source journals / search, filter and expand"
                        "Reconciliation" -> "${data.optJSONObject("reconciliation")?.rows("issues")?.size ?: 0} items requiring attention"
                        else -> "Capital, IPO, people, P&L, settlement and complete-ledger statements"
                    }, { section = label; search = ""; ledgerAccount = "" }) }
                    item { InfoCard("Appearance", if (model.darkMode) "Dark mode" else "Light mode", { model.toggleTheme() }) }
                    item { InfoCard("Biometric lock", if (model.biometricEnabled) "Enabled · tap to disable" else "Authenticate to enable", { if (model.biometricEnabled) model.enableBiometrics(false) else onBiometric { model.enableBiometrics(true) } }) }
                    item { InfoCard("Schedule local reminders", "Opening, closing, allotment, listing and pending work", { if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else info = "${scheduleReminders(activity, model)} reminders scheduled" }) }
                    item { TextButton(onClick = { model.logout() }) { Text("Sign out") } }
                }
            } else if (destination == "More" && section in listOf("Transactions", "Capital")) {
                LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 90.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    item { Row(verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = { section = ""; ledgerAccount = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }; Text(section, style = MaterialTheme.typography.headlineSmall) } }
                    item { key(ledgerAccount) { NativeLedger(data, initialAccount = ledgerAccount, onOpen = { kind, row -> selected = kind to row }, onReport = { section = "Reports" }) } }
                }
            } else if (section == "Reports") {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                    Text("Reports", style = MaterialTheme.typography.headlineSmall)
                    ReportScreen(model) { path, filename -> reportPath = path; exportDocument.launch(filename) }
                }
            } else {
                val key = when { destination == "IPOs" -> "ipos"; destination == "Applications" -> "applications"; destination == "People" -> "people"; section == "Investments" -> "investments"; section == "Trades" -> "trades"; section == "Settlements" -> "settlements"; section == "Reconciliation" -> "issues"; else -> "journals" }
                val list = if (key == "issues") data.optJSONObject("reconciliation")?.rows("issues") ?: emptyList() else data.rows(key)

                val filtered = list.filter { statusFilter == "All" || key !in listOf("ipos","applications","people") || it.s("status") == statusFilter }.filter { it.toString().contains(search, true) || (key == "applications" && (issue(it.s("ipo_id")) + person(it.s("participant_id"))).contains(search, true)) }
                LazyColumn(modifier = Modifier.testTag("records-list"), contentPadding = PaddingValues(18.dp, 0.dp, 18.dp, 90.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    item {
                        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (section.isNotBlank()) IconButton(onClick = { section = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                            Text(section.ifBlank { destination }, style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    item {
                        OutlinedTextField(search, { search = it }, label = { Text("Search records") }, leadingIcon = { Icon(Icons.Default.Search, null) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    }
                    if (key in listOf("ipos", "applications", "people")) item {
                        ReportChoice("Status", statusFilter, listOf("All" to "All statuses") + (list.map { it.s("status") } + listOf(statusFilter)).filter { it != "All" }.distinct().map { it to it }) { statusFilter = it }
                    }
                    if (filtered.isEmpty()) item { Text("No records in this view.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(18.dp)) }
                    items(filtered) { row ->
                        val title = when (key) { "ipos" -> row.s("company"); "people" -> row.s("name"); "applications" -> issue(row.s("ipo_id")); "journals" -> row.s("kind"); "issues" -> row.s("title"); else -> apps.find { it.s("id") == row.s("application_id") }?.let { issue(it.s("ipo_id")) } ?: row.s("reference") }
                        val subtitle = when(key) { "ipos" -> "${row.s("status")} · ${currency(row.s("price"))} · closes ${row.s("close_date")}"; "people" -> "Advance ${currency(row.s("outstanding"))} · payable ${currency(row.s("pending"))}"; "applications" -> "${person(row.s("participant_id"))} · ${row.s("status")}\n${row.s("reference")} · ${currency(row.s("amount"))}"; "issues" -> row.s("detail"); "investments" -> "${row.optInt("remaining_qty")} shares · cost ${currency(row.s("remaining_cost"))}"; "trades" -> "Net ${currency(row.s("net"))} · P&L ${currency(row.s("pnl"))}"; else -> "${currency(row.s("amount"))} · ${row.s("date")}" }
                        InfoCard(title, subtitle, { if (key == "issues") { apps.find { it.s("id") == row.s("application_id") }?.let { selected = "application" to it } } else selected = when(key){"ipos"->"ipo";"people"->"person";"applications"->"application";"investments"->"investment";"trades"->"trade";"settlements"->"settlement";else->"journal"} to row })
                    }
                }
            }
        }
    }
    }
    selected?.let { (kind, row) ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if(kind=="person")row.s("name") else if(kind=="ipo")row.s("company") else row.s("reference").ifBlank { kind.replaceFirstChar { it.uppercase() } }, style = MaterialTheme.typography.headlineSmall)
                if (kind == "application") Text("Draft → Submitted → Mandate → Block → Allotment → Sales → Reconciled", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                val hidden = setOf("id", "capital_provider_id", "participant_id", "holder_id", "beneficial_owner_id", "ipo_id", "application_id", "investment_id", "created_by", "idempotency_key")
                row.keys().asSequence().filter { it !in hidden && it != "lines" }.forEach { key ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                        Text(key.replace('_', ' ').replaceFirstChar { it.uppercase() }, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(row.s(key).ifBlank { "—" }, Modifier.weight(1.2f), fontSize = 13.sp)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
                }
                if (kind == "journal") row.rows("lines").forEach { line -> Text("${line.s("account_code")}: ${currency(line.s("signed"))}", fontSize = 13.sp) }
                if (kind == "application") {
                    val people = model.data?.rows("people") ?: emptyList()
                    listOf("participant_id" to "Applicant", "holder_id" to "Securities holder", "beneficial_owner_id" to "Beneficial owner").forEach { (key,label) -> Text("$label: ${people.find { it.s("id")==row.s(key) }?.s("name") ?: row.s(key)}", fontSize=13.sp) }
                    model.data?.rows("agreements")?.find { it.s("application_id")==row.s("id") }?.let { agreement ->
                        Text("Frozen profit share: ${agreement.optInt("participant_bps")/100.0}% participant. Separately agreed loss share: ${agreement.optInt("loss_participant_bps")/100.0}%.", fontSize=13.sp)
                        Text("${agreement.s("reference")} · ${agreement.s("loss_reference")}",fontSize=12.sp)
                    }
                }
                if (model.isAdmin && !model.offline) {
                    fun act(label: String, key: String) = @Composable { LiquidButton(onClick = { form = key to row }, modifier = Modifier.fillMaxWidth()) { Text(label) } }
                    if (kind == "application") {
                        if (row.s("status") == "Draft") act("Record professional review", "review")()
                        if (row.s("compliance_status") == "Approved" && row.s("status") in listOf("Draft","Submitted","Mandate Pending","Block Confirmed","Allotment Pending")) act("Update application status", "status")()
                        if (row.s("status") in listOf("Block Confirmed","Allotment Pending")) act("Confirm allotment debit", "allotment")()
                        if (row.s("status") in listOf("Not Allotted","Rejected","Allotted","Partially Sold","Fully Sold") && !row.optBoolean("unblocked") && row.optBoolean("block_confirmed")) act("Record funds unblock", "unblock")()
                        if (row.s("status") in listOf("Allotted","Partially Sold")) act("Record share sale", "sale")()
                        OutlinedButton(onClick = { upload.launch(arrayOf("application/pdf","image/png","image/jpeg")) }, modifier = Modifier.fillMaxWidth(), enabled = !model.busy) { Text("Attach evidence") }
                    }
                    if (kind == "investment") { act("Update market estimate", "price")(); if(row.optInt("remaining_qty")>0)act("Record sale", "sale")() }
                    if (kind == "trade" && !row.optBoolean("received")) act("Confirm actual bank receipt", "receipt")()
                    if (kind == "person") act("Record capital return", "return")()
                    if (kind == "journal" && row.s("kind") != "Correction / reversal" && model.data?.rows("journals")?.none { it.s("reversal_of")==row.s("id") } == true) act("Post verified correction / reversal", "reverse")()
                }
                if (kind == "person") {
                    Text("Applications", style=MaterialTheme.typography.titleMedium)
                    model.data?.rows("applications")?.filter { it.s("participant_id")==row.s("id") }?.forEach { a -> InfoCard(a.s("reference"), a.s("status"), {selected="application" to a}) }
                }
                Spacer(Modifier.height(25.dp))
            }
        }
    }
    form?.let { (kind,row) ->
        if (kind == "actions") ModalBottomSheet(onDismissRequest = { form = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).verticalScroll(rememberScrollState()).padding(22.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Quick entry",style=MaterialTheme.typography.headlineSmall)
                listOf("ipo" to "Add IPO", "person" to "Add participant", "application" to "Register application", "capital" to "Capital movement", "sale" to "Record sale", "settlement" to "Profit settlement").forEach { (key,label) ->
                    TextButton(onClick={form=key to JSONObject()},modifier=Modifier.fillMaxWidth()){Text(label)}
                }
            }
        } else EntrySheet(kind,row,model,onDismiss={form=null},onDone={form=null;selected=null})
    }
}

@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha=.42f)), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(16.dp)) { Text(label, fontSize = 11.sp, color=MaterialTheme.colorScheme.onSurfaceVariant); Text(value, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top=12.dp)) }
    }
}
@Composable
fun InfoCard(title: String, subtitle: String, onClick: () -> Unit) {
    LedgerSurface(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                Text(subtitle, fontSize = 12.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)) }
            Icon(Icons.Default.ChevronRight, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable
fun LoginScreen(model: LedgerModel) {
    var email by rememberSaveable { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().verticalScroll(rememberScrollState()).padding(28.dp),verticalArrangement=Arrangement.Center) {
        Text("ipo ledger",fontWeight=FontWeight.Bold,fontSize=28.sp,color=MaterialTheme.colorScheme.primary)
        Text("Every rupee.\nOne clear picture.",fontSize=36.sp,lineHeight=43.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(top=35.dp,bottom=15.dp))
        Text("Sign in to your shared capital workspace.",color=MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(25.dp))
        OutlinedTextField(model.baseUrl,{model.baseUrl=it},label={Text("Shared API URL")},placeholder={Text("https://your-workspace.onrender.com")},modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri))
        Text("Paste the workspace address shown on the website.",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
        OutlinedTextField(email,{email=it},label={Text("Email")},placeholder={Text("Your email address")},modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(password,{password=it},label={Text("Password")},placeholder={Text("Enter your password")},modifier=Modifier.fillMaxWidth(),singleLine=true,visualTransformation=PasswordVisualTransformation())
        if(model.error.isNotBlank())Text(model.error,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(top=12.dp))
        LiquidButton(onClick={model.login(email,password)},enabled=!model.busy&&email.isNotBlank()&&password.isNotBlank(),modifier=Modifier.fillMaxWidth().padding(top=22.dp).heightIn(min=50.dp)){Text(if(model.busy)"Signing in…" else "Sign in securely")}

    }
}

data class EntryField(val key:String,val label:String,val initial:String="",val choices:List<Pair<String,String>> = emptyList(),val number:Boolean=false,val optional:Boolean=false,val checkbox:Boolean=false)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(kind:String,row:JSONObject,model:LedgerModel,onDismiss:()->Unit,onDone:()->Unit) {
    val data=model.data?:return
    val today=LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
    val people=data.rows("people").map{it.s("id") to it.s("name")}
    val apps=data.rows("applications").map{it.s("id") to it.s("reference")}
    val dateField=EntryField("date","Date (YYYY-MM-DD)",today)
    val ref=EntryField("reference","Verified source / payment reference")
    fun choice(key:String,label:String,values:List<String>)=EntryField(key,label,choices=values.map{it to it})
    fun amount(key:String,label:String,value:String="")=EntryField(key,label,value,number=true)
    var path=""
    val fields=when(kind) {
        "person" -> { path="/people";listOf(EntryField("name","Full name"),EntryField("phone","Phone",optional=true),EntryField("notes","Internal notes",optional=true)) }
        "ipo" -> { path="/ipos";listOf(EntryField("company","Company name"),EntryField("symbol","Short label"),choice("category","Category",listOf("Mainboard","SME")),EntryField("open_date","Opening date",today),EntryField("close_date","Closing date",today),EntryField("allotment_date","Allotment date",today),EntryField("listing_date","Listing date",today),amount("price_low","Lower price (INR)"),amount("price","Upper price (INR)"),amount("lot_size","Shares per lot"),choice("status","Status",listOf("Upcoming","Open","Closed","Allotment Pending","Allotted","Listed","Completed")),EntryField("registrar","Registrar",optional=true),EntryField("official_url","Official HTTPS URL",optional=true),EntryField("notes","Source / notes",optional=true)) }
        "application" -> { path="/applications";listOf(EntryField("ipo_id","IPO",choices=data.rows("ipos").map{it.s("id") to it.s("company")}),EntryField("participant_id","Applicant",choices=people),EntryField("holder_id","Securities holder",choices=people),EntryField("beneficial_owner_id","Beneficial owner",choices=people),EntryField("reference","Application reference"),EntryField("applied_date","Application date",today),amount("lots","Lots","1"),amount("bid","Bid price (INR)"),amount("participant_percent","Participant profit share (%)"),amount("owner_percent","Capital provider profit share (%)"),amount("loss_percent","Separately agreed participant loss share (%)","0"),EntryField("agreement_reference","Profit agreement reference"),EntryField("loss_reference","Separate loss agreement reference"),EntryField("effective_date","Agreement effective date",today)) }
        "capital","return" -> { path="/capital";listOf(choice("kind","Movement type",if(kind=="return")listOf("Unused Funds Returned","Capital Returned")else listOf("Advance to Participant","Unused Funds Returned","Capital Returned","Additional Capital","Opening Capital","Brokerage / Charges","Other Adjustment")),amount("amount","Amount (INR)"),EntryField("participant_id","Participant (blank for provider)",if(kind=="return")row.s("id")else "",choices=listOf("" to "Capital provider")+people,optional=true),dateField,ref,EntryField("confirmed","I verified the actual payment / receipt",checkbox=true)) }
        "review" -> { path="/applications/${row.s("id")}/review";listOf(choice("status","Professional decision",listOf("Approved","Pending","Rejected")),EntryField("reference","Professional name and review reference"),dateField) }
        "status" -> {
            path="/applications/${row.s("id")}/status"
            val states=when(row.s("status")){"Draft"->listOf("Submitted","Rejected");"Submitted"->listOf("Mandate Pending","Block Confirmed","Rejected");"Mandate Pending"->listOf("Block Confirmed","Rejected");"Block Confirmed"->listOf("Allotment Pending","Not Allotted","Rejected");else->listOf("Not Allotted","Rejected")}
            listOf(choice("status","Next lifecycle status",states),amount("block_amount","Reported block (INR)",row.s("amount")),ref)
        }
        "unblock" -> { path="/applications/${row.s("id")}/unblock";listOf(dateField,ref) }
        "allotment" -> { path="/applications/${row.s("id")}/allotment";listOf(amount("quantity","Shares allotted"),amount("actual_debit","Actual debit (INR)"),amount("purchase_charges","Purchase charges (INR)","0"),dateField,ref,EntryField("confirmed","I verified the actual debit and shares",checkbox=true)) }
        "sale" -> { path="/trades";listOf(EntryField("application_id","Application",row.s("application_id").ifBlank{row.s("id")},choices=apps),amount("quantity","Shares sold"),amount("price","Sale price per share (INR)"),amount("charges","Actual total charges (INR)","0"),dateField,ref) }
        "receipt" -> { path="/trades/${row.s("id")}/receipt";listOf(dateField,ref,EntryField("confirmed","Net sale proceeds actually reached the administrator",checkbox=true)) }
        "reverse" -> { path="/journals/${row.s("id")}/reverse";listOf(dateField,ref,EntryField("reason","Verified correction explanation (10+ characters)")) }
        "price" -> { path="/investments/${row.s("id")}/price";listOf(amount("price","Manual market estimate (INR)",row.s("market_price")),EntryField("timestamp","Observed at (ISO timestamp)",java.time.Instant.now().toString())) }
        else -> { path="/settlements";listOf(EntryField("application_id","Application",choices=apps),amount("amount","Profit payment (INR)"),dateField,ref,EntryField("confirmed","I verified the actual profit payment",checkbox=true)) }
    }
    val values=rememberSaveable(kind,row.s("id"),saver=StringFieldsSaver){mutableStateMapOf<String,String>().apply{fields.forEach{put(it.key,if(it.key=="kind"&&row.s("kind").isNotBlank())row.s("kind")else it.initial.ifBlank{it.choices.firstOrNull()?.first?:""})}}}
    val checked=rememberSaveable(kind,row.s("id"),saver=CheckedFieldsSaver){mutableStateMapOf<String,Boolean>()}
    val idempotency=rememberSaveable(kind,row.s("id")){UUID.randomUUID().toString()}
    var localError by rememberSaveable{mutableStateOf("")}
    ModalBottomSheet(onDismissRequest={if(!model.busy)onDismiss()}, containerColor=MaterialTheme.colorScheme.background, sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).imePadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(22.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                Text(kind.replaceFirstChar{it.uppercase()}+" entry",style=MaterialTheme.typography.headlineSmall)
                Text("Enter the details from your verified record.",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                fields.forEach { f ->
                    var expanded by remember(f.key){mutableStateOf(false)}
                    if(f.checkbox) Row(Modifier.fillMaxWidth().toggleable(value=checked[f.key]?:false,role=Role.Checkbox,onValueChange={checked[f.key]=it}),verticalAlignment=Alignment.CenterVertically) { Checkbox(checked[f.key]?:false,null);Text(f.label,fontSize=13.sp) }
                    else if(f.choices.isNotEmpty()) ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}) {
                        OutlinedTextField(f.choices.find{it.first==values[f.key]}?.second?:"Select",{},label={Text(f.label)},readOnly=true,trailingIcon={IconButton(onClick={expanded=true}){Icon(Icons.Default.ExpandMore,"Choose")}},modifier=Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable))
                        ExposedDropdownMenu(expanded,{expanded=false}){f.choices.forEach{(value,label)->DropdownMenuItem(text={Text(label)},onClick={values[f.key]=value;expanded=false})}}
                    } else OutlinedTextField(values[f.key]?:"",{values[f.key]=it},label={Text(f.label+(if(f.optional)" (optional)"else ""))},placeholder={Text(entryPlaceholder(f.key,f.number))},shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth(),keyboardOptions=KeyboardOptions(keyboardType=if(f.number)KeyboardType.Decimal else KeyboardType.Text))
                }
                AnimatedVisibility(localError.isNotBlank(),enter=fadeIn()+slideInVertically { it/3 }) { Text(localError,color=MaterialTheme.colorScheme.error,fontSize=13.sp) }
                if(model.error.isNotBlank())Text(model.error,color=MaterialTheme.colorScheme.error,fontSize=13.sp)
            }
            LiquidButton(enabled=!model.busy&&!model.offline,onClick={
                try {
                    localError=""
                    fields.filter{!it.optional&&!it.checkbox}.forEach{require(!values[it.key].isNullOrBlank()){ "${it.label} is required" }}
                    fields.filter{it.checkbox}.forEach{require(checked[it.key]==true){"Confirm the verified movement before saving"}}
                    val body=JSONObject()
                    fields.forEach{f->body.put(f.key,if(f.checkbox)checked[f.key]?:false else if(f.key in listOf("lots","lot_size","quantity","participant_bps","owner_bps","loss_participant_bps"))values[f.key]!!.toInt()else values[f.key])}
                    if(kind == "application") { listOf("participant_percent" to "participant_bps", "owner_percent" to "owner_bps", "loss_percent" to "loss_participant_bps").forEach { (input, output) -> body.put(output, BigDecimal(body.getString(input)).movePointRight(2).intValueExact()); body.remove(input) } }
                    if(kind in listOf("capital","return") && body.optString("participant_id").isBlank())body.put("participant_id",JSONObject.NULL)
                    if(kind in listOf("capital","return","allotment","sale","receipt","settlement","reverse"))body.put("idempotency_key",idempotency)
                    model.submit(path,body,onDone)
                }catch(e:Exception){localError=e.message?:"Check the entered values"}
            },modifier=Modifier.fillMaxWidth().padding(horizontal=22.dp,vertical=12.dp).heightIn(min=48.dp)){if(model.busy) { CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp,color=MaterialTheme.colorScheme.onPrimary);Spacer(Modifier.width(9.dp)) };Text(if(model.busy)"Saving…"else "Save record")}
        }
    }
}
