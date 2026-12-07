package com.ipoledger.app

import android.Manifest
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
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
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !model.darkMode
                        isAppearanceLightNavigationBars = !model.darkMode
                    }
                }
                LedgerApp(model, this, ::biometric)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (::model.isInitialized && model.authenticated && model.biometricEnabled && !isChangingConfigurations) {
            model.locked = true
        }
    }

    fun biometric(onSuccess: () -> Unit) {
        try {
            val prompt = BiometricPrompt.Builder(this)
                .setTitle("Unlock Ledger")
                .setDescription("Authenticate to view your capital workspace")
                .setNegativeButton("Cancel", mainExecutor) { _, _ -> }
                .build()
            prompt.authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onSuccess() }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { model.error = errString.toString() }
            })
        } catch (e: Exception) {
            model.error = e.message ?: "Biometrics are unavailable on this device"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LedgerApp(
    model: LedgerModel,
    activity: ComponentActivity,
    onBiometric: (() -> Unit) -> Unit,
    synchronize: Boolean = true
) {
    var destination by rememberSaveable { mutableStateOf("Home") }
    var section by rememberSaveable { mutableStateOf("") }
    var ledgerAccount by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("All") }
    var selected by rememberSaveable(stateSaver = RecordStateSaver) { mutableStateOf<Pair<String, JSONObject>?>(null) }
    var form by rememberSaveable(stateSaver = RecordStateSaver) { mutableStateOf<Pair<String, JSONObject>?>(null) }
    var showUpdateSheet by rememberSaveable { mutableStateOf(false) }
    var batchTransferContext by remember { mutableStateOf<Triple<String, JSONObject?, List<String>>?>(null) }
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
                while (output.size() <= 10 * 1024 * 1024) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            if (bytes != null) {
                model.upload(
                    app,
                    "Evidence-${System.currentTimeMillis()}.${if (mime == "application/pdf") "pdf" else if (mime == "image/png") "png" else "jpg"}",
                    mime,
                    bytes
                )
            }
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

    LaunchedEffect(model.authenticated) {
        if (!model.authenticated) {
            selected = null; form = null; showUpdateSheet = false; batchTransferContext = null
            destination = "Home"; section = ""; search = ""; ledgerAccount = ""
        }
    }
    LaunchedEffect(model.authenticated, model.locked, synchronize) {
        if (synchronize && model.authenticated && !model.locked) {
            model.synchronize()
            model.observeChanges()
        }
    }

    if (!model.authenticated) {
        LoginScreen(model)
        return
    }

    if (model.locked) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            AuroraDotMeshBackground(Modifier.fillMaxSize())
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LedgerLogoBadge(size = 64.dp)
                Spacer(Modifier.height(18.dp))
                Text("Ledger is locked", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Authenticate to keep your capital private.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 26.dp)
                )
                LiquidButton(
                    onClick = { onBiometric { model.locked = false; model.reload() } },
                    modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp)
                ) { Text("Unlock with biometrics") }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { model.logout() }) { Text("Sign out and use password") }
                if (model.error.isNotBlank()) {
                    Text(model.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        return
    }

    val data = model.data
    val index = remember(data) { data?.toSnapshotIndex() }
    fun person(id: String) = index?.personName(id) ?: "Capital provider"
    fun issue(id: String) = index?.ipoName(id) ?: "Issue"
    val navigate: (String) -> Unit = {
        destination = it; section = ""; search = ""; statusFilter = "All"; ledgerAccount = ""
    }

    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (adaptive.useRail) AdaptiveNavigation(destination, adaptive, navigate)
        Scaffold(
            modifier = Modifier.weight(1f),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (!adaptive.useRail && !keyboardVisible) AdaptiveNavigation(destination, adaptive, navigate)
            },
            floatingActionButton = {
                if (model.isAdmin && !model.offline && !keyboardVisible && destination in listOf("IPOs", "Applications", "People")) {
                    FloatingActionButton(
                        onClick = { form = "actions" to JSONObject() },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(Icons.Rounded.Add, "Quick entry")
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
            ) {
                if (model.busy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = AuroraViolet,
                        trackColor = Color.Transparent
                    )
                }
                if (model.error.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            model.error,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
                if (info.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clickable { info = "" }
                    ) {
                        Text(
                            info,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                if (data == null || index == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LiquidButton(onClick = { model.reload() }) { Text("Retry loading records") }
                    }
                    return@Column
                }

                val k = index.kpis
                val people = index.people
                val ipos = index.ipos
                val apps = index.apps

                PullToRefreshBox(
                    isRefreshing = model.busy,
                    onRefresh = { model.reload() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    AnimatedContent(
                        targetState = Triple(destination, section, ledgerAccount),
                        transitionSpec = {
                            (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { it / 16 }) togetherWith
                                (fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { -it / 24 })
                        },
                        label = "screen transition"
                    ) { (currentDest, currentSection, currentAccount) ->
                        when {
                            currentDest == "Home" -> {
                                LedgerHome(
                                    model = model,
                                    onNavigate = { next, target ->
                                        destination = next; section = target; search = ""; statusFilter = "All"; ledgerAccount = ""
                                    },
                                    onStatus = { status ->
                                        destination = "Applications"; section = ""; statusFilter = status; search = ""
                                    },
                                    onAccount = { account ->
                                        destination = "More"; section = "Transactions"; ledgerAccount = account
                                    },
                                    onOpen = { kind, row -> selected = kind to row },
                                    onAction = { kind, row -> form = kind to row },
                                    onCheckUpdates = {
                                        showUpdateSheet = true
                                        model.checkForUpdates()
                                    }
                                )
                            }

                            currentDest == "Applications" -> {
                                ApplicationsScreen(
                                    model = model,
                                    index = index,
                                    search = search,
                                    onSearch = { search = it },
                                    statusFilter = statusFilter,
                                    onStatusFilter = { statusFilter = it },
                                    onOpen = { kind, row -> selected = kind to row },
                                    onAction = { kind, row -> form = kind to row },
                                    onOpenBatchTransfer = { kind, ipo, personIds ->
                                        batchTransferContext = Triple(kind, ipo, personIds)
                                    }
                                )
                            }

                            currentDest == "More" && currentSection.isBlank() -> {
                                val userObj = data.optJSONObject("user")
                                val userName = userObj?.s("name")?.ifBlank { "Workspace member" } ?: "Workspace member"
                                val roleLabel = if (model.isAdmin) "Workspace administrator" else "Participant · read only"
                                LazyColumn(
                                    modifier = Modifier.testTag("more-menu"),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    item {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("More", style = MaterialTheme.typography.headlineSmall)
                                            if (data.optBoolean("demo")) StatusPill("Demo workspace", StatusTone.Aurora)
                                        }
                                    }
                                    item {
                                        GlassPanel(Modifier.fillMaxWidth(), radius = 24.dp) {
                                            Row(
                                                Modifier.padding(18.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                                            ) {
                                                LedgerLogoBadge(size = 46.dp)
                                                Column(Modifier.weight(1f)) {
                                                    Text(userName, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                                    Text(roleLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                StatusPill("v${BuildConfig.VERSION_NAME}", StatusTone.Neutral)
                                            }
                                        }
                                    }
                                    item {
                                        val updateSubtitle = when (val st = model.updateState) {
                                            is UpdateCheckState.UpdateAvailable -> "Version ${st.release.version} available · Tap to update"
                                            is UpdateCheckState.UpToDate -> "Up to date (v${st.currentVersion})"
                                            is UpdateCheckState.Checking -> "Checking website for updates…"
                                            else -> "Version ${BuildConfig.VERSION_NAME} · Check website for updates"
                                        }
                                        InfoCard(
                                            title = "Check for updates",
                                            subtitle = updateSubtitle,
                                            icon = Icons.Rounded.SystemUpdate,
                                            accentBg = AuroraBlush,
                                            accentFg = Color(0xFF7B3FC8),
                                            onClick = {
                                                showUpdateSheet = true
                                                model.checkForUpdates()
                                            }
                                        )
                                    }
                                    if (model.isAdmin && !model.offline) {
                                        item {
                                            InfoCard(
                                                title = "Send / return money",
                                                subtitle = "Record advances or returns for multiple people together",
                                                icon = Icons.Rounded.SwapHoriz,
                                                accentBg = LimeSoft,
                                                accentFg = EmeraldForest,
                                                onClick = { batchTransferContext = Triple("Advance to Participant", null, emptyList()) }
                                            )
                                        }
                                    }
                                    items(listOf("Capital", "Investments", "Trades", "Settlements", "Transactions", "Reconciliation", "Reports")) { label ->
                                        val (icon, subtitle) = when (label) {
                                            "Capital" -> Icons.Rounded.AccountBalanceWallet to "Cash ${if (model.hideBalances) "••••" else currency(k.s("cash"))} / advances ${if (model.hideBalances) "••••" else currency(k.s("advances"))}"
                                            "Investments" -> Icons.Rounded.PieChart to "${data.rows("investments").sumOf { it.optInt("remaining_qty") }} shares / cost ${if (model.hideBalances) "••••" else currency(k.s("invested"))}"
                                            "Trades" -> Icons.Rounded.SwapHoriz to "${data.rows("trades").size} recorded exits / ${if (model.hideBalances) "••••" else currency(k.s("receivables"))} awaiting receipt"
                                            "Settlements" -> Icons.Rounded.Payments to "${if (model.hideBalances) "••••" else currency(k.s("payable"))} still payable to participants"
                                            "Transactions" -> Icons.AutoMirrored.Rounded.ReceiptLong to "${data.rows("journals").size} source journals / search, filter and expand"
                                            "Reconciliation" -> Icons.Rounded.VerifiedUser to "${data.optJSONObject("reconciliation")?.rows("issues")?.size ?: 0} items requiring attention"
                                            else -> Icons.Rounded.Description to "Capital, issue, people, P&L, settlement and complete-ledger statements"
                                        }
                                        InfoCard(label, subtitle, icon = icon) {
                                            section = label; search = ""; ledgerAccount = ""
                                        }
                                    }
                                    item {
                                        InfoCard(
                                            "Appearance",
                                            if (model.darkMode) "Dark mode · tap for light" else "Light mode · tap for dark",
                                            icon = if (model.darkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode
                                        ) { model.toggleTheme() }
                                    }
                                    item {
                                        InfoCard(
                                            "Balance privacy",
                                            if (model.hideBalances) "Balances masked · tap to reveal" else "Balances visible · tap to mask",
                                            icon = if (model.hideBalances) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility
                                        ) { model.toggleHideBalances() }
                                    }
                                    item {
                                        InfoCard(
                                            "Biometric lock",
                                            if (model.biometricEnabled) "Enabled · tap to disable" else "Authenticate to enable",
                                            icon = Icons.Rounded.Fingerprint
                                        ) {
                                            if (model.biometricEnabled) model.enableBiometrics(false) else onBiometric { model.enableBiometrics(true) }
                                        }
                                    }
                                    item {
                                        InfoCard(
                                            "Schedule local reminders",
                                            "Opening, closing, allotment, listing and pending work",
                                            icon = Icons.Rounded.NotificationsActive
                                        ) {
                                            if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            else info = "${scheduleReminders(activity, model)} reminders scheduled"
                                        }
                                    }
                                    item {
                                        Spacer(Modifier.height(4.dp))
                                        OutlinedButton(
                                            onClick = { model.logout() },
                                            shape = RoundedCornerShape(28.dp),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) {
                                            Text("Sign out", color = RoseNegative, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }

                            currentDest == "More" && currentSection in listOf("Transactions", "Capital") -> {
                                AccountDetailsScreen(
                                    model = model,
                                    initialAccount = currentAccount,
                                    onBack = { section = ""; ledgerAccount = "" },
                                    onOpen = { kind, row -> selected = kind to row },
                                    onReport = { section = "Reports" }
                                )
                            }

                            currentSection == "Reports" -> {
                                Column(
                                    Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier.size(40.dp).clip(CircleShape).clickable { section = "" }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.size(20.dp))
                                            }
                                        }
                                        Text("Reports", style = MaterialTheme.typography.headlineSmall)
                                    }
                                    ReportScreen(model) { path, filename ->
                                        reportPath = path
                                        exportDocument.launch(filename)
                                    }
                                }
                            }

                            else -> {
                                val key = when {
                                    currentDest == "IPOs" -> "ipos"
                                    currentDest == "Applications" -> "applications"
                                    currentDest == "People" -> "people"
                                    currentSection == "Investments" -> "investments"
                                    currentSection == "Trades" -> "trades"
                                    currentSection == "Settlements" -> "settlements"
                                    currentSection == "Reconciliation" -> "issues"
                                    else -> "journals"
                                }
                                val list = when (key) {
                                    "ipos" -> index.ipos
                                    "people" -> index.people
                                    "applications" -> index.apps
                                    "investments" -> index.investments
                                    "trades" -> index.trades
                                    "settlements" -> index.settlements
                                    "issues" -> index.issues
                                    else -> index.journals
                                }
                                val filtered = remember(list, statusFilter, search, key, index) {
                                    list.filter {
                                        statusFilter == "All" || key !in listOf("ipos", "applications", "people") || it.s("status") == statusFilter
                                    }.filter {
                                        search.isBlank() || it.toString().contains(search, true) ||
                                            (key == "applications" && (issue(it.s("ipo_id")) + person(it.s("participant_id"))).contains(search, true))
                                    }
                                }

                                LazyColumn(
                                    modifier = Modifier.testTag("records-list"),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    item {
                                        Row(
                                            Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            if (currentSection.isNotBlank()) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.surface,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable { section = "" }
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.size(20.dp))
                                                    }
                                                }
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(currentSection.ifBlank { currentDest }, style = MaterialTheme.typography.headlineSmall)
                                                Text(
                                                    "${filtered.size} record${if (filtered.size == 1) "" else "s"}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (data.optBoolean("demo")) StatusPill("Demo", StatusTone.Aurora)
                                        }
                                    }
                                    item {
                                        GlassTextField(
                                            value = search,
                                            onValueChange = { search = it },
                                            label = { Text("Search records") },
                                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true
                                        )
                                    }
                                    if (key in listOf("ipos", "applications", "people")) {
                                        item {
                                            ReportChoice(
                                                "Status",
                                                statusFilter,
                                                listOf("All" to "All statuses") + (list.map { it.s("status") } + listOf(statusFilter))
                                                    .filter { it != "All" }
                                                    .distinct()
                                                    .map { it to it }
                                            ) { statusFilter = it }
                                        }
                                    }
                                    if (filtered.isEmpty()) {
                                        item {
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
                                    }
                                    items(filtered, key = { row -> row.s("id").ifBlank { row.hashCode().toString() } }) { row ->
                                        val title = when (key) {
                                            "ipos" -> row.s("company")
                                            "people" -> row.s("name")
                                            "applications" -> issue(row.s("ipo_id"))
                                            "journals" -> row.s("kind")
                                            "issues" -> row.s("title")
                                            else -> index.appsById[row.s("application_id")]?.let { issue(it.s("ipo_id")) } ?: row.s("reference")
                                        }
                                        val subtitle = when (key) {
                                            "ipos" -> {
                                                val ipoApps = index.appsByIpo[row.s("id")].orEmpty()
                                                val appliedSum = ipoApps.fold(BigDecimal.ZERO) { acc, a -> acc + (a.s("amount").toBigDecimalOrNull() ?: BigDecimal.ZERO) }
                                                val summary = if (ipoApps.isEmpty()) "closes ${row.s("close_date")}"
                                                else "${ipoApps.size} applied · ${if (model.hideBalances) "••••" else currency(appliedSum.toPlainString())}"
                                                "${row.s("status")} · ${currency(row.s("price"))} · $summary"
                                            }
                                            "people" -> {
                                                val blockedAmt = row.s("blocked").toBigDecimalOrNull() ?: BigDecimal.ZERO
                                                val blockedNote = if (blockedAmt > BigDecimal.ZERO) " · blocked ${if (model.hideBalances) "••••" else currency(row.s("blocked"))}" else ""
                                                "Advance ${if (model.hideBalances) "••••" else currency(row.s("outstanding"))}$blockedNote · payable ${if (model.hideBalances) "••••" else currency(row.s("pending"))}"
                                            }
                                            "applications" -> "${person(row.s("participant_id"))} · ${row.s("status")}\n${row.s("reference")} · ${if (model.hideBalances) "••••" else currency(row.s("amount"))}"
                                            "issues" -> row.s("detail")
                                            "investments" -> "${row.optInt("remaining_qty")} shares · cost ${if (model.hideBalances) "••••" else currency(row.s("remaining_cost"))}"
                                            "trades" -> "Net ${if (model.hideBalances) "••••" else currency(row.s("net"))} · P&L ${if (model.hideBalances) "••••" else currency(row.s("pnl"))}"
                                            else -> "${if (model.hideBalances) "••••" else currency(row.s("amount"))} · ${row.s("date")}"
                                        }
                                        val rowIcon = when (key) {
                                            "ipos" -> Icons.AutoMirrored.Rounded.ShowChart
                                            "people" -> Icons.Rounded.Person
                                            "applications" -> Icons.Rounded.Description
                                            "issues" -> Icons.Rounded.Schedule
                                            "investments" -> Icons.Rounded.PieChart
                                            "trades" -> Icons.Rounded.SwapHoriz
                                            else -> Icons.AutoMirrored.Rounded.ReceiptLong
                                        }
                                        InfoCard(title, subtitle, icon = rowIcon) {
                                            if (key == "issues") {
                                                index.appsById[row.s("application_id")]?.let { selected = "application" to it }
                                            } else {
                                                val itemKind = when (key) {
                                                    "ipos" -> "ipo"
                                                    "people" -> "person"
                                                    "applications" -> "application"
                                                    "investments" -> "investment"
                                                    "trades" -> "trade"
                                                    "settlements" -> "settlement"
                                                    else -> "journal"
                                                }
                                                selected = itemKind to row
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUpdateSheet) {
        AppUpdateSheet(
            state = model.updateState,
            currentVersion = BuildConfig.VERSION_NAME,
            baseUrl = model.baseUrl,
            onCheck = { model.checkForUpdates() },
            onDownload = { targetUrl ->
                runCatching {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                }.onFailure {
                    info = "Open $targetUrl in your browser to download the update."
                }
                showUpdateSheet = false
            },
            onDismiss = { showUpdateSheet = false }
        )
    }

    selected?.let { (kind, row) ->
        ModalBottomSheet(
            onDismissRequest = { selected = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            var showAuditDetails by remember(kind, row.s("id")) { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(.88f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (kind == "person") row.s("name") else if (kind == "ipo") row.s("company") else row.s("reference").ifBlank { kind.replaceFirstChar { it.uppercase() } },
                    style = MaterialTheme.typography.headlineSmall
                )
                if (kind == "application" && index != null) {
                    val status = row.s("status")
                    val isZeroOutcome = status in setOf("Not Allotted", "Rejected") || (status == "Reconciled" && row.optInt("allotted_qty") == 0)
                    val pathText = if (isZeroOutcome) {
                        val blockPart = if (row.optBoolean("block_confirmed") || row.optBoolean("unblocked")) "Mandate Blocked" else "Block Not Marked"
                        val releasePart = if (row.optBoolean("unblocked")) "Unblocked" else "Unblock Pending"
                        "Applied → $blockPart → $status → $releasePart"
                    } else {
                        "Applied → Block Confirmed → Allotted → Sold → Reconciled"
                    }
                    StatusPill(pathText, if (row.optInt("allotted_qty") > 0) StatusTone.Mint else StatusTone.Aurora)
                }

                if (kind == "application" && index != null) {
                    val agreement = index.agreementsByApp[row.s("id")]
                    val isZeroOutcome = row.s("status") in setOf("Not Allotted", "Rejected") || (row.s("status") == "Reconciled" && row.optInt("allotted_qty") == 0)
                    val blockLabel = when {
                        row.optBoolean("unblocked") -> "Unblocked on ${row.s("unblock_date")} (not a cash receipt)"
                        row.optBoolean("block_confirmed") -> "Blocked ${currency(row.s("blocked"))} in bank"
                        else -> "Block not marked yet"
                    }
                    val primaryRows = listOf(
                        "IPO" to issue(row.s("ipo_id")),
                        "Applicant" to person(row.s("participant_id")),
                        "Applied date" to row.s("applied_date"),
                        "Lots & amount" to "${row.optInt("lots")} lot(s) · ${currency(row.s("amount"))}",
                        "Bank block" to blockLabel,
                        "Allotment" to if (row.optInt("allotted_qty") > 0) "${row.optInt("allotted_qty")} shares · ${currency(row.s("debit"))}" else "0 shares · ₹0.00",
                        "Profit split" to (agreement?.let { "${it.optInt("owner_bps") / 100}% you / ${it.optInt("participant_bps") / 100}% participant" } ?: "Only needed when selling shares")
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            primaryRows.forEachIndexed { idx, (label, value) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(label, Modifier.weight(0.9f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(value.ifBlank { "—" }, Modifier.weight(1.3f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                if (idx < primaryRows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                    if (!isZeroOutcome || showAuditDetails) {
                        val extraRows = buildList {
                            add("Reference" to row.s("reference"))
                            add("Securities holder" to person(row.s("holder_id")))
                            add("Beneficial owner" to person(row.s("beneficial_owner_id")))
                            add("Professional review" to "${row.s("compliance_status")} · ${row.s("compliance_reference").ifBlank { "No reference" }}")
                            if (agreement != null) {
                                add("Profit agreement" to agreement.s("reference"))
                                add("Separate loss share" to "${agreement.optInt("loss_participant_bps") / 100}% · ${agreement.s("loss_reference")}")
                            }
                            if (row.s("notes").isNotBlank()) add("Notes" to row.s("notes"))
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                extraRows.forEachIndexed { idx, (label, value) ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(label, Modifier.weight(0.9f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(value.ifBlank { "—" }, Modifier.weight(1.3f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                    if (idx < extraRows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                    if (isZeroOutcome) {
                        TextButton(onClick = { showAuditDetails = !showAuditDetails }) {
                            Text(if (showAuditDetails) "Hide reference & audit details" else "Show reference & audit details")
                        }
                    }
                } else {
                    val hidden = setOf("id", "capital_provider_id", "participant_id", "holder_id", "beneficial_owner_id", "ipo_id", "application_id", "investment_id", "created_by", "idempotency_key")
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val keys = row.keys().asSequence().filter { it !in hidden && it != "lines" }.toList()
                            keys.forEachIndexed { idx, key ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                                    Text(key.replace('_', ' ').replaceFirstChar { it.uppercase() }, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(row.s(key).ifBlank { "—" }, Modifier.weight(1.2f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                                if (idx < keys.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
                if (kind == "journal") {
                    row.rows("lines").forEach { line ->
                        Text("${line.s("account_code")}: ${currency(line.s("signed"))}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (model.isAdmin && !model.offline) {
                    fun act(label: String, key: String) = @Composable {
                        LiquidButton(onClick = { form = key to row }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                    }
                    if (kind == "application" && index != null) {
                        val status = row.s("status")
                        if (status == "Draft") act("Record professional review", "review")()
                        if (!row.optBoolean("block_confirmed") && !row.optBoolean("unblocked") && row.optInt("allotted_qty") == 0 && status != "Reconciled") {
                            OutlinedButton(
                                onClick = {
                                    val todayStr = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
                                    val body = JSONObject()
                                        .put("request_id", UUID.randomUUID().toString())
                                        .put("ipo_id", row.s("ipo_id"))
                                        .put("application_ids", JSONArray().put(row.s("id")))
                                        .put("action", "block")
                                        .put("date", todayStr)
                                        .put("confirmed", true)
                                    model.submit("/application-groups/update", body) { selected = null }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(28.dp),
                                enabled = !model.busy
                            ) { Text("Mark ${currency(row.s("amount"))} blocked") }
                        }
                        if (row.s("compliance_status") == "Approved" && status in listOf("Draft", "Submitted", "Mandate Pending", "Block Confirmed", "Allotment Pending")) act("Update application status", "status")()
                        if (row.s("compliance_status") == "Approved" && status in listOf("Block Confirmed", "Allotment Pending")) act("Confirm allotment debit", "allotment")()
                        if (!row.optBoolean("unblocked") && (status in listOf("Not Allotted", "Rejected") || (row.optBoolean("block_confirmed") && status in listOf("Allotted", "Partially Sold", "Fully Sold")))) act("Record funds unblock", "unblock")()
                        if (status in listOf("Allotted", "Partially Sold")) act("Record share sale", "sale")()
                        OutlinedButton(
                            onClick = { upload.launch(arrayOf("application/pdf", "image/png", "image/jpeg")) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(28.dp),
                            enabled = !model.busy
                        ) { Text("Attach evidence") }
                    }
                    if (kind == "investment") {
                        act("Update market estimate", "price")()
                        if (row.optInt("remaining_qty") > 0) act("Record sale", "sale")()
                    }
                    if (kind == "trade" && !row.optBoolean("received")) act("Confirm actual bank receipt", "receipt")()
                    if (kind == "person") {
                        LiquidButton(
                            onClick = {
                                val pid = row.s("id")
                                val out = row.s("outstanding").toBigDecimalOrNull() ?: BigDecimal.ZERO
                                val initialKind = if (out > BigDecimal.ZERO) "Unused Funds Returned" else "Advance to Participant"
                                selected = null
                                batchTransferContext = Triple(initialKind, null, listOf(pid))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Send / return money") }
                        OutlinedButton(
                            onClick = { form = "return" to row },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(28.dp)
                        ) { Text("Record capital return") }
                    }
                    if (kind == "journal" && row.s("kind") != "Correction / reversal" && row.s("id") !in (index?.reversedJournalIds ?: emptySet())) {
                        act("Post verified correction / reversal", "reverse")()
                    }
                }
                if (kind == "person" && index != null) {
                    Text("Applications", style = MaterialTheme.typography.titleMedium)
                    index.apps.filter { it.s("participant_id") == row.s("id") }.forEach { a ->
                        InfoCard(issue(a.s("ipo_id")), "${a.s("reference")} · ${a.s("status")}", icon = Icons.Rounded.Description) { selected = "application" to a }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }

    batchTransferContext?.let { (transferKind, transferIpo, transferPeople) ->
        if (index != null) {
            BatchTransferSheet(
                model = model,
                index = index,
                initialKind = transferKind,
                ipo = transferIpo,
                defaultPersonIds = transferPeople,
                onDismiss = { batchTransferContext = null },
                onDone = { batchTransferContext = null }
            )
        }
    }

    form?.let { (kind, row) ->
        if (kind == "actions") {
            ModalBottomSheet(
                onDismissRequest = { form = null },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Quick entry", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Choose a verified record to add to your ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    listOf(
                        Triple("ipo", "Add issue", Icons.AutoMirrored.Rounded.ShowChart),
                        Triple("person", "Add participant", Icons.Rounded.PersonAdd),
                        Triple("application", "Register application", Icons.Rounded.Description),
                        Triple("batch", "Send / return money (batch)", Icons.Rounded.SwapHoriz),
                        Triple("capital", "Capital movement", Icons.Rounded.AccountBalanceWallet),
                        Triple("sale", "Record sale", Icons.AutoMirrored.Rounded.TrendingUp),
                        Triple("settlement", "Profit settlement", Icons.Rounded.Payments)
                    ).forEach { (key, label, icon) ->
                        InfoCard(label, "Tap to enter details", icon = icon) {
                            if (key == "batch") {
                                form = null
                                batchTransferContext = Triple("Advance to Participant", null, emptyList())
                            } else {
                                form = key to JSONObject()
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        } else {
            EntrySheet(kind, row, model, onDismiss = { form = null }, onDone = { form = null; selected = null })
        }
    }
}

@Composable
fun InfoCard(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    accentBg: Color? = null,
    accentFg: Color? = null,
    onClick: () -> Unit
) {
    val interaction = remember(title, subtitle) { MutableInteractionSource() }
    GlassPanel(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        radius = 22.dp
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (icon != null) {
                Surface(
                    shape = CircleShape,
                    color = accentBg ?: MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, Modifier.size(20.dp), tint = accentFg ?: MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LoginScreen(model: LedgerModel) {
    var showForm by rememberSaveable { mutableStateOf(model.hasSavedWorkspace) }
    var showConnectionSettings by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AnimatedContent(
        targetState = showForm,
        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
        label = "welcome to login"
    ) { onSignIn ->
        if (!onSignIn) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AuroraDotMeshBackground(Modifier.fillMaxSize())
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                Modifier.padding(start = 8.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LedgerLogoBadge(size = 24.dp)
                                Text(
                                    "Ledger",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(top = 96.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "Personal",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            LedgerLogoBadge(size = 40.dp)
                        }
                        Text(
                            "Ledger Solutions",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            "Built Around You",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            "Every rupee, capital movement, and settlement in one clear picture.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showForm = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Get Started",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    "Continue to sign in",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AuroraCornerGlow(Modifier.fillMaxWidth().height(260.dp))
                Column(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(38.dp).clip(CircleShape).clickable { showForm = false }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", Modifier.size(18.dp))
                            }
                        }
                        LedgerLogoBadge(size = 30.dp)
                        Text("Ledger", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
                    }
                    Spacer(Modifier.height(26.dp))
                    Text("Clarity starts here.", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "Sign in to your shared capital workspace.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
                    )
                    TextButton(onClick = { showConnectionSettings = !showConnectionSettings }) {
                        Text(if (showConnectionSettings) "Hide connection settings" else "Connection settings")
                    }
                    AnimatedVisibility(showConnectionSettings) {
                        Column {
                            GlassTextField(
                                model.baseUrl,
                                { model.baseUrl = it },
                                label = { Text("Shared API URL") },
                                placeholder = { Text("https://your-workspace.onrender.com") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                            )
                            Text(
                                "Paste the workspace address shown on the website.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                            )
                        }
                    }
                    GlassTextField(
                        email,
                        { email = it },
                        label = { Text("Email") },
                        placeholder = { Text("Your email address") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassTextField(
                        password,
                        { password = it },
                        label = { Text("Password") },
                        placeholder = { Text("Enter your password") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    if (model.error.isNotBlank()) {
                        Text(model.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                    LiquidButton(
                        onClick = { model.login(email, password) },
                        enabled = !model.busy && email.isNotBlank() && password.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().padding(top = 22.dp).heightIn(min = 52.dp)
                    ) {
                        Text(if (model.busy) "Signing in…" else "Sign in securely")
                    }
                }
            }
        }
    }
}

data class EntryField(
    val key: String,
    val label: String,
    val initial: String = "",
    val choices: List<Pair<String, String>> = emptyList(),
    val number: Boolean = false,
    val optional: Boolean = false,
    val confirmation: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(kind: String, row: JSONObject, model: LedgerModel, onDismiss: () -> Unit, onDone: () -> Unit) {
    val data = model.data ?: return
    val index = remember(data) { data.toSnapshotIndex() }
    val today = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
    val people = remember(index) { index.people.map { it.s("id") to it.s("name") } }
    val apps = remember(index) { index.apps.map { it.s("id") to "${it.s("reference")} · ${index.ipoName(it.s("ipo_id"))}" } }
    val saleApps = remember(index) {
        val held = index.apps.filter { (index.investmentsByApp[it.s("id")]?.optInt("remaining_qty") ?: 0) > 0 }
            .map { it.s("id") to "${it.s("reference")} · ${index.personName(it.s("participant_id"))}" }
        held.ifEmpty { apps }
    }
    val dateField = EntryField("date", "Date (YYYY-MM-DD)", today)
    val ref = EntryField("reference", "Verified source / payment reference")
    fun choice(key: String, label: String, values: List<String>) = EntryField(key, label, choices = values.map { it to it })
    fun amount(key: String, label: String, value: String = "") = EntryField(key, label, value, number = true)
    var path = ""
    val fields = when (kind) {
        "person" -> {
            path = "/people"
            listOf(EntryField("name", "Full name"), EntryField("phone", "Phone", optional = true), EntryField("notes", "Internal notes", optional = true))
        }
        "ipo" -> {
            path = "/ipos"
            listOf(
                EntryField("company", "Company name"),
                EntryField("symbol", "Short label", optional = true),
                choice("category", "Category", listOf("Mainboard", "SME")),
                EntryField("open_date", "Opening date", today),
                EntryField("close_date", "Closing date", today),
                EntryField("allotment_date", "Allotment date", today),
                EntryField("listing_date", "Listing date", today),
                amount("price_low", "Lower price (INR)"),
                amount("price", "Upper price (INR)"),
                amount("lot_size", "Shares per lot"),
                choice("status", "Status", listOf("Upcoming", "Open", "Closed", "Allotment Pending", "Allotted", "Listed", "Completed")),
                EntryField("registrar", "Registrar", optional = true),
                EntryField("official_url", "Official HTTPS URL", optional = true),
                EntryField("notes", "Source / notes", optional = true)
            )
        }
        "application" -> {
            path = "/applications"
            val initialIpo = index.iposById[row.s("ipo_id")] ?: index.ipos.firstOrNull()
            val initialDate = initialIpo?.let {
                val open = it.s("open_date"); val close = it.s("close_date")
                when { open.isNotBlank() && today < open -> open; close.isNotBlank() && today > close -> close; else -> today }
            } ?: today
            listOf(
                EntryField("ipo_id", "Issue", initial = initialIpo?.s("id") ?: "", choices = index.ipos.map { it.s("id") to it.s("company") }),
                EntryField("participant_id", "Applicant", choices = people),
                EntryField("applied_date", "Application date", initialDate),
                amount("lots", "Lots", "1"),
                amount("bid", "Bid price (INR)", initialIpo?.s("price") ?: ""),
                EntryField("notes", "Notes", optional = true)
            )
        }
        "capital", "return" -> {
            path = "/capital"
            listOf(
                choice(
                    "kind",
                    "Movement type",
                    if (kind == "return") listOf("Unused Funds Returned", "Capital Returned")
                    else listOf("Advance to Participant", "Unused Funds Returned", "Capital Returned", "Additional Capital", "Opening Capital", "Brokerage / Charges", "Other Adjustment")
                ),
                amount("amount", "Amount (INR)"),
                EntryField("participant_id", "Participant (blank for provider)", if (kind == "return") row.s("id") else "", choices = listOf("" to "Capital provider") + people, optional = true),
                dateField,
                ref,
                EntryField("confirmed", "I verified the actual payment / receipt", confirmation = true)
            )
        }
        "review" -> {
            path = "/applications/${row.s("id")}/review"
            listOf(choice("status", "Professional decision", listOf("Approved", "Pending", "Rejected")), EntryField("reference", "Professional name and review reference"), dateField)
        }
        "status" -> {
            path = "/applications/${row.s("id")}/status"
            val states = when (row.s("status")) {
                "Draft" -> listOf("Block Confirmed", "Submitted", "Rejected")
                "Submitted" -> listOf("Mandate Pending", "Block Confirmed", "Rejected")
                "Mandate Pending" -> listOf("Block Confirmed", "Rejected")
                "Block Confirmed" -> listOf("Allotment Pending", "Not Allotted", "Rejected")
                else -> listOf("Not Allotted", "Rejected")
            }
            listOf(choice("status", "Next lifecycle status", states), amount("block_amount", "Reported block (INR)", row.s("amount")), ref)
        }
        "unblock" -> {
            path = "/applications/${row.s("id")}/unblock"
            listOf(dateField, ref)
        }
        "allotment" -> {
            path = "/applications/${row.s("id")}/allotment"
            val issue = index.iposById[row.s("ipo_id")]
            val defaultShares = if (issue != null && row.optInt("lots") > 0) (row.optInt("lots") * issue.optInt("lot_size", 1)).toString() else ""
            listOf(
                amount("quantity", "Shares allotted", defaultShares),
                amount("actual_debit", "Actual debit (INR)", row.s("amount")),
                amount("purchase_charges", "Purchase charges (INR)", "0"),
                dateField,
                ref,
                EntryField("confirmed", "I verified the actual debit and shares", confirmation = true)
            )
        }
        "sale" -> {
            path = "/trades"
            listOf(
                EntryField("application_id", "Application", row.s("application_id").ifBlank { row.s("id") }, choices = saleApps),
                amount("quantity", "Shares sold"),
                amount("price", "Sale price per share (INR)"),
                amount("charges", "Actual total charges (INR)", "0"),
                dateField,
                ref
            )
        }
        "receipt" -> {
            path = "/trades/${row.s("id")}/receipt"
            listOf(dateField, ref, EntryField("confirmed", "Net sale proceeds actually reached the administrator", confirmation = true))
        }
        "reverse" -> {
            path = "/journals/${row.s("id")}/reverse"
            listOf(dateField, ref, EntryField("reason", "Verified correction explanation (10+ characters)"))
        }
        "price" -> {
            path = "/investments/${row.s("id")}/price"
            listOf(amount("price", "Manual market estimate (INR)", row.s("market_price")), EntryField("timestamp", "Observed at (ISO timestamp)", java.time.Instant.now().toString()))
        }
        else -> {
            path = "/settlements"
            listOf(EntryField("application_id", "Application", choices = apps), amount("amount", "Profit payment (INR)"), dateField, ref, EntryField("confirmed", "I verified the actual profit payment", confirmation = true))
        }
    }

    val values = rememberSaveable(kind, row.s("id"), saver = StringFieldsSaver) {
        mutableStateMapOf<String, String>().apply {
            fields.forEach {
                put(it.key, if (it.key == "kind" && row.s("kind").isNotBlank()) row.s("kind") else it.initial.ifBlank { it.choices.firstOrNull()?.first ?: "" })
            }
        }
    }
    var importUrl by rememberSaveable(kind) { mutableStateOf("") }
    var importStatus by rememberSaveable(kind) { mutableStateOf("") }
    var splitParticipantPct by rememberSaveable(kind, row.s("id")) { mutableStateOf("") }
    var splitLossPct by rememberSaveable(kind, row.s("id")) { mutableStateOf("0") }
    var splitConfirmed by rememberSaveable(kind, row.s("id")) { mutableStateOf(false) }
    val selectedSaleAppId = values["application_id"] ?: ""
    val needsSaleSplit = kind == "sale" && selectedSaleAppId.isNotBlank() && index.agreementsByApp[selectedSaleAppId] == null

    val idempotency = rememberSaveable(kind, row.s("id")) { UUID.randomUUID().toString() }
    var localError by rememberSaveable { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = { if (!model.busy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.92f).imePadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(kind.replaceFirstChar { it.uppercase() } + " entry", style = MaterialTheme.typography.headlineSmall)
                Text("Enter the details from your verified record.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (kind == "ipo") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Start with an IPOji link (optional)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            GlassTextField(
                                value = importUrl,
                                onValueChange = { importUrl = it },
                                label = { Text("IPOji page link") },
                                placeholder = { Text("https://www.ipoji.com/ipo/company-ipo") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                            )
                            FilledTonalButton(
                                onClick = {
                                    importStatus = ""
                                    model.importIpoPreview(
                                        importUrl,
                                        onResult = { res ->
                                            val f = res.optJSONObject("fields") ?: JSONObject()
                                            listOf("company", "category", "open_date", "close_date", "allotment_date", "listing_date", "price_low", "price", "lot_size", "registrar").forEach { key ->
                                                val v = f.s(key)
                                                if (v.isNotBlank()) values[key] = v
                                            }
                                            if (f.s("status").isNotBlank()) values["status"] = f.s("status")
                                            if (res.s("source_url").isNotBlank()) {
                                                values["official_url"] = res.s("source_url")
                                                values["notes"] = "Imported from ${res.s("source_url")} on ${res.s("fetched_at")}. Review before saving."
                                            }
                                            importStatus = "Details filled. Review and edit below before saving."
                                        },
                                        onError = { err -> localError = err }
                                    )
                                },
                                enabled = !model.busy && importUrl.isNotBlank()
                            ) { Text("Fill from link") }
                            if (importStatus.isNotBlank()) Text(importStatus, fontSize = 12.sp, color = MintPositive)
                        }
                    }
                }
                fields.filter { !it.confirmation }.forEach { f ->
                    var expanded by remember(f.key) { mutableStateOf(false) }
                    if (f.choices.isNotEmpty()) {
                        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                            GlassTextField(
                                value = f.choices.find { it.first == values[f.key] }?.second ?: "Select",
                                onValueChange = {},
                                label = { Text(f.label) },
                                readOnly = true,
                                trailingIcon = { IconButton(onClick = { expanded = true }) { Icon(Icons.Rounded.ExpandMore, "Choose") } },
                                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(expanded, { expanded = false }) {
                                f.choices.forEach { (value, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = {
                                        values[f.key] = value
                                        if (kind == "application" && f.key == "ipo_id") {
                                            index.iposById[value]?.let { issue ->
                                                values["bid"] = issue.s("price")
                                            }
                                        }
                                        if (kind == "sale" && f.key == "application_id") splitConfirmed = false
                                        expanded = false
                                    })
                                }
                            }
                        }
                    } else {
                        GlassTextField(
                            value = values[f.key] ?: "",
                            onValueChange = { values[f.key] = it },
                            label = { Text(f.label + (if (f.optional) " (optional)" else "")) },
                            placeholder = { Text(entryPlaceholder(f.key, f.number)) },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = if (f.number) KeyboardType.Decimal else KeyboardType.Text)
                        )
                    }
                }
                if (needsSaleSplit) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Split the sale result", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("First sale for this application: confirm the agreed profit and loss shares.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                GlassTextField(
                                    value = splitParticipantPct,
                                    onValueChange = { splitParticipantPct = it; splitConfirmed = false },
                                    label = { Text("Participant gets (%)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                GlassTextField(
                                    value = splitLossPct,
                                    onValueChange = { splitLossPct = it; splitConfirmed = false },
                                    label = { Text("Covers losses (%)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { splitConfirmed = !splitConfirmed },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = splitConfirmed, onCheckedChange = { splitConfirmed = it })
                                Text("These are our agreed profit and loss shares.", fontSize = 12.sp)
                            }
                        }
                    }
                }
                AnimatedVisibility(localError.isNotBlank(), enter = fadeIn() + slideInVertically { it / 3 }) {
                    Text(localError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                if (model.error.isNotBlank()) Text(model.error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            val confirmation = fields.firstOrNull { it.confirmation }
            if (confirmation != null) {
                Text(
                    "By saving, you confirm: " + confirmation.label.removePrefix("I verified ").replaceFirstChar { it.lowercase() } + ".",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                )
            }
            LiquidButton(
                enabled = !model.busy && !model.offline,
                onClick = {
                    try {
                        localError = ""
                        fields.filter { !it.optional && !it.confirmation }.forEach {
                            require(!values[it.key].isNullOrBlank()) { "${it.label} is required" }
                        }
                        val body = JSONObject()
                        fields.forEach { f ->
                            body.put(
                                f.key,
                                if (f.confirmation) true
                                else if (f.key in listOf("lots", "lot_size", "quantity")) values[f.key]!!.toInt()
                                else values[f.key]
                            )
                        }
                        if (kind == "application") {
                            val pid = body.getString("participant_id")
                            body.put("holder_id", pid)
                            body.put("beneficial_owner_id", pid)
                        }
                        if (kind == "sale" && needsSaleSplit) {
                            require(splitParticipantPct.isNotBlank()) { "Participant gets (%) is required for the first sale" }
                            require(splitConfirmed) { "Confirm the agreed profit and loss shares" }
                            val pBps = BigDecimal(splitParticipantPct.trim()).movePointRight(2).intValueExact()
                            val lBps = BigDecimal(splitLossPct.trim().ifBlank { "0" }).movePointRight(2).intValueExact()
                            require(pBps in 0..10000 && lBps in 0..10000) { "Percentages must be between 0 and 100" }
                            body.put(
                                "agreement",
                                JSONObject()
                                    .put("participant_bps", pBps)
                                    .put("owner_bps", 10000 - pBps)
                                    .put("loss_participant_bps", lBps)
                                    .put("effective_date", body.getString("date"))
                                    .put("agreement_reference", "")
                                    .put("loss_reference", "")
                                    .put("confirmed", true)
                            )
                        }
                        if (kind in listOf("capital", "return") && body.optString("participant_id").isBlank()) body.put("participant_id", JSONObject.NULL)
                        if (kind in listOf("capital", "return", "allotment", "sale", "receipt", "settlement", "reverse")) body.put("idempotency_key", idempotency)
                        model.submit(path, body, onDone)
                    } catch (e: Exception) {
                        localError = e.message ?: "Check the entered values"
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).heightIn(min = 50.dp)
            ) {
                if (model.busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(9.dp))
                }
                Text(if (model.busy) "Saving…" else if (confirmation != null) "Confirm and save" else "Save record")
            }
        }
    }
}
