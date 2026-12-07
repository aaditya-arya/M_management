package com.ipoledger.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class AccountTile(
    val key: String,
    val title: String,
    val subtitle: String,
    val amount: String,
    val icon: ImageVector,
    val tintBg: Color,
    val tintFg: Color,
    val onClick: () -> Unit
)

@Composable
fun LedgerHome(
    model: LedgerModel,
    onNavigate: (String, String) -> Unit,
    onStatus: (String) -> Unit,
    onAccount: (String) -> Unit,
    onOpen: (String, JSONObject) -> Unit,
    onAction: (String, JSONObject) -> Unit,
    onCheckUpdates: () -> Unit = {}
) {
    val data = model.data ?: return
    val index = remember(data) { data.toSnapshotIndex() }
    val k = index.kpis
    val people = index.people
    val apps = index.apps
    val issues = index.issues
    val zone = ZoneId.of("Asia/Kolkata")
    val todayDate = LocalDate.now(zone)
    val today = todayDate.toString()
    val upcoming = remember(index, today) { index.ipos.filter { it.s("close_date") >= today }.sortedBy { it.s("open_date") } }
    val activeBlockCount = remember(apps) { apps.count { it.optBoolean("block_confirmed") && !it.optBoolean("unblocked") } }
    val unmarkedCount = remember(apps) {
        apps.count { !it.optBoolean("block_confirmed") && !it.optBoolean("unblocked") && it.optInt("allotted_qty") == 0 && it.s("status") != "Reconciled" }
    }
    val userName = data.optJSONObject("user")?.s("name")?.trim().orEmpty()
    val firstName = userName.substringBefore(' ').ifBlank { "there" }
    val dateLine = remember(today) {
        "It's " + todayDate.format(DateTimeFormatter.ofPattern("EEEE, dd MMMM", Locale.ENGLISH))
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        modifier = Modifier.testTag("home-grid"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Hello $firstName",
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = dateLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        HeaderCircleButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Synchronize",
                            onClick = { model.reload() }
                        )
                        Box {
                            HeaderCircleButton(
                                icon = Icons.Outlined.Notifications,
                                contentDescription = "Reconciliation alerts",
                                onClick = { onNavigate("More", "Reconciliation") }
                            )
                            if (issues.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 8.dp, end = 8.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(AuroraPink)
                                )
                            }
                        }
                        HeaderCircleButton(
                            icon = if (model.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle theme",
                            onClick = { model.toggleTheme() }
                        )
                    }
                }
                if (data.optBoolean("demo") || model.offline) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (data.optBoolean("demo")) StatusPill("Demo workspace · INR", StatusTone.Aurora)
                        if (model.offline) StatusPill("Offline snapshot", StatusTone.Rose)
                    }
                }
            }
        }

        if (people.isEmpty() && index.ipos.isEmpty() && index.journals.isEmpty() && model.isAdmin) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                GlassPanel(Modifier.fillMaxWidth(), radius = 26.dp) {
                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatusPill("New workspace", StatusTone.Aurora)
                        Text("Your workspace is ready.", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Start with your opening balance, then add the participants and issues you want to track.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LiquidButton(
                            onClick = { onAction("capital", JSONObject().put("kind", "Opening Capital")) },
                            enabled = !model.offline,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Add opening capital") }
                        OutlinedButton(
                            onClick = { onAction("person", JSONObject()) },
                            enabled = !model.offline,
                            shape = RoundedCornerShape(28.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text("Add your first participant") }
                    }
                }
            }
        }

        // Hero Balance Card + Integrated Quick Actions (Reference Screen 2)
        item(span = { GridItemSpan(maxLineSpan) }) {
            val realized = k.s("realized").toBigDecimalOrNull() ?: BigDecimal.ZERO
            val realizedPositive = realized.signum() >= 0
            GlassPanel(modifier = Modifier.fillMaxWidth(), radius = 28.dp) {
                Box(Modifier.fillMaxWidth()) {
                    AuroraCornerGlow(Modifier.matchParentSize())
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (model.isAdmin) "Total Capital" else "Profit Entitlement",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { model.toggleHideBalances() },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (model.hideBalances) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    contentDescription = if (model.hideBalances) "Show balances" else "Hide balances",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(Modifier.weight(1f)) {
                                AnimatedContent(
                                    targetState = model.hideBalances,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "hero balance privacy"
                                ) { hidden ->
                                    if (hidden) {
                                        Text(
                                            text = "₹ •••••••",
                                            style = MaterialTheme.typography.displaySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    } else {
                                        AutoFitMoney(
                                            value = k.s(if (model.isAdmin) "capital" else "entitlement"),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maximum = 34f
                                        )
                                    }
                                }
                            }
                            if (!model.hideBalances) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                                ) {
                                    Text(
                                        text = (if (realizedPositive) "+" else "") + currency(realized.toPlainString()),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (realizedPositive) MintPositive else RoseNegative
                                    )
                                    Icon(
                                        imageVector = if (realizedPositive) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                        contentDescription = null,
                                        tint = if (realizedPositive) MintPositive else RoseNegative,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        AdaptiveAmounts(
                            first = {
                                HeroPosition(
                                    label = if (model.isAdmin) "Available cash" else "Profit payable",
                                    value = k.s(if (model.isAdmin) "cash" else "payable"),
                                    hidden = model.hideBalances,
                                    modifier = it
                                ) { if (model.isAdmin) onAccount("bank") else onNavigate("More", "Settlements") }
                            },
                            second = {
                                HeroPosition(
                                    label = if (model.isAdmin) "With participants" else "Outstanding advance",
                                    value = k.s("advances"),
                                    hidden = model.hideBalances,
                                    modifier = it
                                ) { onAccount("advances") }
                            }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (model.isAdmin) {
                                QuickActionCircle(
                                    label = "Advance",
                                    icon = Icons.Rounded.NorthEast,
                                    enabled = !model.offline,
                                    onClick = { onAction("capital", JSONObject().put("kind", "Advance to Participant")) },
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionCircle(
                                    label = "Return",
                                    icon = Icons.Rounded.SouthWest,
                                    enabled = !model.offline,
                                    onClick = { onAction("capital", JSONObject().put("kind", "Unused Funds Returned")) },
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionCircle(
                                    label = "Sale",
                                    icon = Icons.Rounded.SwapHoriz,
                                    enabled = !model.offline,
                                    onClick = { onAction("sale", JSONObject()) },
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionCircle(
                                    label = "Add",
                                    icon = Icons.Rounded.Add,
                                    enabled = !model.offline,
                                    onClick = { onAction("actions", JSONObject()) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                QuickActionCircle(
                                    label = "Accounts",
                                    icon = Icons.Rounded.AccountBalanceWallet,
                                    onClick = { onNavigate("More", "Capital") },
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionCircle(
                                    label = "Ledger",
                                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                                    onClick = { onNavigate("More", "Transactions") },
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionCircle(
                                    label = "Reports",
                                    icon = Icons.Rounded.Description,
                                    onClick = { onNavigate("More", "Reports") },
                                    modifier = Modifier.weight(1f)
                                )
                                QuickActionCircle(
                                    label = "Updates",
                                    icon = Icons.Rounded.SystemUpdate,
                                    onClick = onCheckUpdates,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Horizontal Capital Accounts Carousel (Reference Screen 2 "My Accounts Balance")
        item(span = { GridItemSpan(maxLineSpan) }) {
            val tiles = buildList {
                if (model.isAdmin) {
                    add(AccountTile("cash", "Cash", "Administrator bank", k.s("cash"), Icons.Rounded.AccountBalanceWallet, AuroraBlush, Color(0xFF7B3FC8)) { onAccount("bank") })
                }
                add(AccountTile("advances", "Advances", "With participants", k.s("advances"), Icons.Rounded.People, Color(0xFFEAF1FF), Color(0xFF2F64D4)) { onAccount("advances") })
                add(AccountTile("invested", "Invested", "Unsold share cost", k.s("invested"), Icons.Rounded.PieChart, MintSoft, MintPositive) { onAccount("investments") })
                add(AccountTile("payable", "Payable", "Participant profit", k.s("payable"), Icons.Rounded.Payments, AmberSoft, AmberWarn) { onNavigate("More", "Settlements") })
                val blockedSubtitle = when {
                    activeBlockCount > 0 -> "$activeBlockCount mandate${if (activeBlockCount == 1) "" else "s"} active"
                    unmarkedCount > 0 -> "$unmarkedCount not marked"
                    else -> "Mandate holds"
                }
                add(AccountTile("blocked", "Blocked", blockedSubtitle, k.s("blocked"), Icons.Rounded.LockClock, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant) { onNavigate("Applications", "") })
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Capital Accounts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "View All",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onNavigate("More", "Capital") }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(tiles, key = { it.key }) { tile ->
                        val interaction = remember(tile.key) { MutableInteractionSource() }
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .width(156.dp)
                                .pressScale(interaction)
                                .clickable(interactionSource = interaction, indication = null, onClick = tile.onClick)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = tile.tintBg,
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(tile.icon, null, Modifier.size(16.dp), tint = tile.tintFg)
                                        }
                                    }
                                    Text(
                                        tile.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (model.hideBalances) "₹ •••••" else currency(tile.amount),
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tile.subtitle,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (model.isAdmin) {
                        item(key = "add-tile") {
                            val outlineColor = MaterialTheme.colorScheme.outline
                            Box(
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(114.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable(enabled = !model.offline) { onAction("capital", JSONObject()) },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(Modifier.matchParentSize()) {
                                    drawRoundRect(
                                        color = outlineColor,
                                        cornerRadius = CornerRadius(22.dp.toPx()),
                                        style = Stroke(
                                            width = 1.4.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                                        )
                                    )
                                }
                                Icon(
                                    Icons.Rounded.Add,
                                    "Add capital movement",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions + Searchable Live Ledger
        item(span = { GridItemSpan(maxLineSpan) }) {
            NativeLedger(
                data = data,
                compact = true,
                hideBalances = model.hideBalances,
                onOpen = onOpen,
                onReport = { onNavigate("More", "Reports") },
                onViewAll = { onNavigate("More", "Transactions") }
            )
        }

        // Application Pulse
        item {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("Application pulse", "From draft to verified allotment") { onNavigate("Applications", "") }
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(k.s("applications"), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text("Total applications", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(k.s("allotments"), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text("Verified allotments", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val progress by animateFloatAsState(
                    targetValue = if (apps.isEmpty()) 0f else (k.optInt("allotments").toFloat() / apps.size).coerceIn(0f, 1f),
                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                    label = "allotment progress"
                )
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(7.dp).clip(RoundedCornerShape(999.dp)),
                    color = AuroraViolet,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        "Draft" to "In draft",
                        "Block Confirmed" to "Block confirmed",
                        "Allotment Pending" to "Awaiting allotment",
                        "Allotted" to "Shares allotted",
                        "Not Allotted" to "Not allotted"
                    ).forEach { (status, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onStatus(status) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (status == "Allotted") MintPositive else AuroraViolet)
                            )
                            Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 10.dp))
                            Text(apps.count { it.s("status") == status }.toString(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(start = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Realized Returns Chart
        item { NativeReturnChart(data, hideBalances = model.hideBalances) }

        // Where Your Capital Sits (Textured Segmented Bar)
        item {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("Where your capital sits", "Tap any segment to inspect") { onNavigate("More", "Capital") }
                val allocations = listOf(
                    Triple("Available cash", "cash", "bank"),
                    Triple("With participants", "advances", "advances"),
                    Triple("Invested in shares", "invested", "investments"),
                    Triple("Sale receivables", "receivables", "receivables"),
                    Triple("Reconciliation", "suspense", "suspense")
                ).filter { model.isAdmin || it.second != "cash" }
                val segments = listOf(
                    AllocationSegment("bank", "Cash", if (model.isAdmin) k.s("cash").toBigDecimalOrNull() ?: BigDecimal.ZERO else BigDecimal.ZERO, SegmentPattern.AuroraGradient),
                    AllocationSegment("advances", "Advances", k.s("advances").toBigDecimalOrNull() ?: BigDecimal.ZERO, SegmentPattern.Dotted),
                    AllocationSegment("investments", "Invested", k.s("invested").toBigDecimalOrNull() ?: BigDecimal.ZERO, SegmentPattern.DiagonalHatch),
                    AllocationSegment(
                        "receivables",
                        "Other",
                        (k.s("receivables").toBigDecimalOrNull() ?: BigDecimal.ZERO) + (k.s("suspense").toBigDecimalOrNull() ?: BigDecimal.ZERO),
                        SegmentPattern.VerticalTint
                    )
                )
                val total = allocations.fold(BigDecimal.ZERO) { sum, row -> sum + (k.s(row.second).toBigDecimalOrNull() ?: BigDecimal.ZERO) }
                Text(
                    if (model.hideBalances) "₹ •••••••" else currency(total.toPlainString()),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp)
                )
                SegmentedAllocationBar(
                    segments = segments,
                    onSelect = { onAccount(it) },
                    modifier = Modifier.padding(horizontal = 20.dp),
                    height = 56.dp
                )
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    allocations.forEachIndexed { index, row ->
                        val dotColor = when (index) {
                            0 -> AuroraPink
                            1 -> SlateMuted
                            2 -> MaterialTheme.colorScheme.outline
                            else -> AuroraBlue
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onAccount(row.third) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                            Text(row.first, Modifier.weight(1f).padding(start = 10.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (model.hideBalances) "₹ •••••" else currency(k.s(row.second)), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(start = 4.dp).size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text(
                    "Mandate blocks are included in advances, not extra assets.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 18.dp)
                )
            }
        }

        // Reconciliation Closer Look
        item {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("A closer look", "${issues.size} items to keep in good order") { onNavigate("More", "Reconciliation") }
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    issues.groupBy { it.s("title") }.entries.take(4).forEach { (title, records) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val issue = records.first()
                                    val app = data.rows("applications").find { it.s("id") == issue.s("application_id") }
                                    if (records.size == 1 && app != null) onOpen("application", app) else onNavigate("More", "Reconciliation")
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(shape = CircleShape, color = AmberSoft, modifier = Modifier.size(32.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Schedule, null, Modifier.size(16.dp), tint = AmberWarn)
                                }
                            }
                            Text(title, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(records.size.toString(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (issues.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp), tint = MintPositive)
                            Text("Everything is in good order.", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MintPositive)
                        }
                    }
                }
                HomeFooter("Open reconciliation", Icons.Rounded.VerifiedUser) { onNavigate("More", "Reconciliation") }
            }
        }

        // People Carousel
        item(span = { GridItemSpan(maxLineSpan) }) {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("Participants", "Each person, their own clear picture") { onNavigate("People", "") }
                if (people.isEmpty()) {
                    Text(
                        "No participants added yet.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                } else {
                    LazyRow(contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(people, key = { it.s("id") }) { person ->
                            val blockedAmt = person.s("blocked").toBigDecimalOrNull() ?: BigDecimal.ZERO
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .width(156.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onOpen("person", person) }
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = CircleShape,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                person.s("name").split(' ').take(2).joinToString("") { it.take(1) },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Text(person.s("name").substringBefore(' '), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (model.hideBalances) "₹ •••••" else currency(person.s("outstanding")), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text("Outstanding capital", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (blockedAmt > BigDecimal.ZERO) {
                                        Text(
                                            "Blocked: ${if (model.hideBalances) "₹ •••••" else currency(person.s("blocked"))}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(if (model.hideBalances) "₹ •••••" else currency(person.s("pending")), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MintPositive)
                                    Text("Profit payable", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Upcoming Calendar
        item(span = { GridItemSpan(maxLineSpan) }) {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("Upcoming dates", "Dates worth keeping in sight") { onNavigate("IPOs", "") }
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    upcoming.take(3).forEach { ipo ->
                        val date = LocalDate.parse(ipo.s(if (ipo.s("status") == "Open") "close_date" else "open_date"))
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpen("ipo", ipo) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp)) {
                                Column(Modifier.width(46.dp).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(date.dayOfMonth.toString(), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text(date.format(DateTimeFormatter.ofPattern("MMM", Locale.forLanguageTag("en-IN"))).uppercase(), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(ipo.s("company"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${if (ipo.s("status") == "Open") "Closing" else "Opening"} · ${ipo.s("category")}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (upcoming.isEmpty()) {
                        Text(
                            "No upcoming dates. Add a verified issue to start tracking.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderCircleButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun HeroPosition(
    label: String,
    value: String,
    hidden: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (hidden) {
                Text("₹ •••••", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
            } else {
                AutoFitMoney(value, MaterialTheme.colorScheme.onSurface, Modifier.fillMaxWidth().padding(top = 4.dp), maximum = 17f)
            }
        }
    }
}

@Composable
fun AutoFitMoney(value: String, color: Color, modifier: Modifier = Modifier, maximum: Float = 20f) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier) {
        var size by remember(value, maxWidth, fontScale, maximum) { mutableFloatStateOf(maximum) }
        Text(
            text = currency(value),
            fontSize = size.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
            color = color,
            softWrap = size <= 13f,
            onTextLayout = { if (it.didOverflowWidth && size > 13f) size = (size - .5f).coerceAtLeast(13f) }
        )
    }
}

@Composable
fun HomeWidgetHeading(title: String, subtitle: String, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
        }
        IconButton(onClick = onOpen) {
            Icon(Icons.Rounded.ArrowOutward, "Explore $title", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun HomeFooter(label: String, icon: ImageVector, onOpen: () -> Unit) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    TextButton(onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Icon(icon, null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp))
    }
}

@Composable
fun NativeReturnChart(data: JSONObject, hideBalances: Boolean = false) {
    var period by rememberSaveable { mutableStateOf("All") }
    var selected by rememberSaveable { mutableStateOf("") }
    val cutoff = if (period == "All") "" else LocalDate.now(ZoneId.of("Asia/Kolkata")).minusMonths(if (period == "3M") 3 else 6).toString().take(7)
    val months = data.rows("monthly").filter { cutoff.isBlank() || it.s("month") >= cutoff }
    val active = months.find { it.s("month") == selected }
    val displayed = active?.s("realized")?.toBigDecimal() ?: months.fold(BigDecimal.ZERO) { sum, month -> sum + month.s("realized").toBigDecimal() }
    val maxValue = months.map { it.s("realized").toBigDecimal().abs() }.maxOrNull()?.takeIf { it.signum() > 0 } ?: BigDecimal.ONE
    val axis = MaterialTheme.colorScheme.outlineVariant

    LedgerSurface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Realized returns", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf("3M", "6M", "All").forEach { p ->
                        val activePeriod = period == p
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (activePeriod) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { period = p; selected = "" }
                        ) {
                            Text(
                                p,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (activePeriod) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = if (hideBalances) "₹ •••••••" else currency(displayed.toPlainString()),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = if (displayed.signum() < 0) RoseNegative else MintPositive
            )
            Text(
                if (active != null) "${active.s("month")} · participant share ${if (hideBalances) "₹ •••••" else currency(active.s("participant"))}"
                else "${if (period == "All") "All recorded months" else "Last $period"} · net profit / loss after charges",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (months.isEmpty()) {
                Text(
                    "Record a share sale to begin your performance history.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 22.dp)
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().height(124.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    months.forEach { month ->
                        val value = month.s("realized").toBigDecimal()
                        val targetRatio = value.abs().divide(maxValue, 8, java.math.RoundingMode.HALF_UP).toFloat()
                        val ratio by animateFloatAsState(
                            targetValue = targetRatio,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                            label = "bar ratio ${month.s("month")}"
                        )
                        val isSelected = selected == month.s("month")
                        Column(
                            Modifier.width(36.dp).clickable { selected = if (isSelected) "" else month.s("month") },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Canvas(Modifier.fillMaxWidth().height(92.dp)) {
                                val baseline = size.height * 0.54f
                                val height = (size.height * 0.42f * ratio).coerceAtLeast(3.dp.toPx())
                                drawLine(axis, Offset(0f, baseline), Offset(size.width, baseline), strokeWidth = 1.dp.toPx())
                                val topY = if (value.signum() < 0) baseline + 2.dp.toPx() else baseline - height - 2.dp.toPx()
                                if (value.signum() < 0) {
                                    drawRoundRect(
                                        color = if (isSelected) RoseNegative else RoseNegative.copy(alpha = 0.72f),
                                        topLeft = Offset(5.dp.toPx(), topY),
                                        size = Size(size.width - 10.dp.toPx(), height),
                                        cornerRadius = CornerRadius(6.dp.toPx())
                                    )
                                } else {
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            if (isSelected) listOf(AuroraPink, AuroraViolet)
                                            else listOf(AuroraViolet.copy(alpha = 0.85f), AuroraBlue.copy(alpha = 0.75f))
                                        ),
                                        topLeft = Offset(5.dp.toPx(), topY),
                                        size = Size(size.width - 10.dp.toPx(), height),
                                        cornerRadius = CornerRadius(6.dp.toPx())
                                    )
                                }
                            }
                            Text(
                                LocalDate.parse(month.s("month") + "-15").format(DateTimeFormatter.ofPattern("MMM", Locale.forLanguageTag("en-IN"))),
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = axis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Unrealized estimate", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (hideBalances) "₹ •••••" else currency(data.optJSONObject("kpis")?.s("unrealized") ?: ""), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Manual prices · ${data.optJSONObject("kpis")?.optInt("unpriced_holdings") ?: 0} unpriced holdings excluded",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
