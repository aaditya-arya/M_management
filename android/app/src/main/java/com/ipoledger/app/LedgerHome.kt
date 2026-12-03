package com.ipoledger.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun LedgerHome(model: LedgerModel, onNavigate: (String, String) -> Unit, onStatus: (String) -> Unit,
               onAccount: (String) -> Unit, onOpen: (String, JSONObject) -> Unit, onAction: (String, JSONObject) -> Unit) {
    val data = model.data ?: return
    val k = data.optJSONObject("kpis") ?: JSONObject()
    val people = data.rows("people"); val apps = data.rows("applications")
    val issues = data.optJSONObject("reconciliation")?.rows("issues") ?: emptyList()
    val today = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString()
    val upcoming = data.rows("ipos").filter { it.s("close_date") >= today }.sortedBy { it.s("open_date") }
    LazyVerticalGrid(columns = GridCells.Adaptive(300.dp), contentPadding = PaddingValues(16.dp, 13.dp, 16.dp, 95.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("YOUR PERSONAL CAPITAL DESK", fontSize = 10.sp, letterSpacing = 1.3.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Your capital, in perspective.", style = MaterialTheme.typography.headlineSmall)
                Text("${people.size} people · ${data.rows("ipos").size} issues · one clear picture", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (people.isEmpty() && data.rows("ipos").isEmpty() && data.rows("journals").isEmpty() && model.isAdmin) item(span = { GridItemSpan(maxLineSpan) }) {
            GlassPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.secondary)
                    Text("Your workspace is ready.", style = MaterialTheme.typography.titleLarge)
                    Text("Start with your opening balance, then add the people and IPOs you want to track.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LiquidButton(onClick = { onAction("capital", JSONObject().put("kind", "Opening Capital")) }, enabled = !model.offline, modifier = Modifier.fillMaxWidth()) { Text("Add opening capital") }
                    OutlinedButton(onClick = { onAction("person", JSONObject()) }, enabled = !model.offline, modifier = Modifier.fillMaxWidth()) { Text("Add your first participant") }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Surface(color = LedgerLime, contentColor = LedgerInk, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Box {
                    Canvas(Modifier.matchParentSize()) {
                        drawCircle(Color(0x18638430), 130.dp.toPx(), Offset(size.width + 20.dp.toPx(), 0f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                        drawCircle(Color(0x1CD9ECAD), 105.dp.toPx(), Offset(size.width + 15.dp.toPx(), 10.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(18.dp.toPx()))
                    }
                    Column(Modifier.padding(22.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (model.isAdmin) "Total capital contributed" else "Realized profit entitlement", fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.AccountBalanceWallet, null, Modifier.size(19.dp))
                        }
                        AutoFitMoney(k.s(if (model.isAdmin) "capital" else "entitlement"), LedgerInk,
                            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 19.dp), maximum = 31f)
                        HorizontalDivider(color = LedgerInk.copy(alpha = .12f))
                        AdaptiveAmounts(Modifier.padding(top = 14.dp),
                            first = { HeroPosition(if (model.isAdmin) "Available cash" else "Profit payable", k.s(if (model.isAdmin) "cash" else "payable"), it) { if (model.isAdmin) onAccount("bank") else onNavigate("More", "Settlements") } },
                            second = { HeroPosition(if (model.isAdmin) "With participants" else "Outstanding advance", k.s("advances"), it) { onAccount("advances") } })
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdaptiveAmounts(first = { GlanceMetric("Capital invested", k.s("invested"), "Remaining cost of shares", Icons.Default.InsertChartOutlined, it) { onAccount("investments") } },
                    second = { GlanceMetric("Realized net P&L", k.s("realized"), "After actual charges", Icons.AutoMirrored.Filled.TrendingUp, it, positive = true) { onNavigate("More", "Reports") } })
                AdaptiveAmounts(first = { GlanceMetric("Reported blocked", k.s("blocked"), "Part of advances", Icons.Default.LockClock, it) { onNavigate("Applications", "") } },
                    second = { GlanceMetric("Profit still payable", k.s("payable"), "After verified payments", Icons.Default.Handshake, it) { onNavigate("More", "Settlements") } })
            }
        }
        if (model.isAdmin) item(span = { GridItemSpan(maxLineSpan) }) {
            LedgerSurface(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf(Triple("Advance", Icons.Default.NorthEast, "advance"), Triple("Return", Icons.Default.SouthWest, "return"),
                        Triple("Sale", Icons.Default.CandlestickChart, "sale"), Triple("Settle", Icons.Default.Handshake, "settlement")).forEach { (label, icon, kind) ->
                        Column(Modifier.weight(1f).clickable(enabled = !model.offline) {
                            if (kind == "advance" || kind == "return") onAction("capital", JSONObject().put("kind", if (kind == "advance") "Advance to Participant" else "Unused Funds Returned"))
                            else onAction(kind, JSONObject())
                        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(Modifier.height(37.dp), contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface) }
                            }
                            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item(span={GridItemSpan(maxLineSpan)}) { NativeLedger(data,compact=true,onOpen=onOpen,onReport={onNavigate("More","Reports")},onViewAll={onNavigate("More","Transactions")}) }
        item {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("Application pulse", "From application to allotment.") { onNavigate("Applications", "") }
                Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f)) { Text(k.s("applications"), fontSize = 28.sp, fontWeight = FontWeight.SemiBold); Text("Total applications", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Column(Modifier.weight(1f)) { Text(k.s("allotments"), fontSize = 28.sp, fontWeight = FontWeight.SemiBold); Text("Verified allotments", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                LinearProgressIndicator(progress = { if (apps.isEmpty()) 0f else k.optInt("allotments").toFloat() / apps.size },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(6.dp).clip(RoundedCornerShape(5.dp)), color = LedgerLime, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    listOf("Draft" to "In draft", "Block Confirmed" to "Block confirmed", "Allotment Pending" to "Awaiting allotment", "Allotted" to "Shares allotted").forEach { (status,label) ->
                        Row(Modifier.fillMaxWidth().clickable { onStatus(status) }, verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(5.dp).clip(RoundedCornerShape(2.dp)).background(if (status == "Allotted") LedgerLime else LedgerAmber.copy(alpha=.65f)))
                            Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 7.dp))
                            Text(apps.count { it.s("status") == status }.toString(), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Icon(Icons.Default.ChevronRight, null, Modifier.padding(start=5.dp).size(14.dp), tint=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { NativeReturnChart(data) }
        item {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("Where your capital sits", "Separate balances. One clear view.") { onNavigate("More", "Capital") }
                val allocations = listOf(Triple("Available cash", "cash", "bank"), Triple("With participants", "advances", "advances"),
                    Triple("Invested in shares", "invested", "investments"), Triple("Sale receivables", "receivables", "receivables"), Triple("Reconciliation", "suspense", "suspense"))
                    .filter { model.isAdmin || it.second != "cash" }
                val colors = listOf(LedgerLime, Color(0xFFD5E7B2), Color(0xFF8C9F75), Color(0xFFE6BA7B), Color(0xFFB7BFB0))
                val total = allocations.fold(BigDecimal.ZERO) { sum, row -> sum + k.s(row.second).toBigDecimal() }
                Text(currency(total.toPlainString()), fontSize = 25.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(18.dp, 18.dp, 18.dp, 12.dp))
                Row(Modifier.fillMaxWidth().height(25.dp).padding(horizontal = 18.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    allocations.forEachIndexed { index, row ->
                        val value = k.s(row.second).toBigDecimal()
                        if (value.signum() > 0 && total.signum() > 0) Box(Modifier.fillMaxHeight().weight(value.divide(total, 8, java.math.RoundingMode.HALF_UP).toFloat().coerceAtLeast(.003f)).background(colors[index]).clickable { onAccount(row.third) })
                    }
                }
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    allocations.forEachIndexed { index, row -> Row(Modifier.fillMaxWidth().clickable { onAccount(row.third) }, verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(colors[index]))
                        Text(row.first, Modifier.weight(1f).padding(start=7.dp), fontSize=12.sp, color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(currency(k.s(row.second)),fontSize=13.sp,fontWeight=FontWeight.Medium)
                        Icon(Icons.Default.ChevronRight,null,Modifier.padding(start=5.dp).size(13.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    } }
                }
                Text("Mandate blocks are included in advances, not extra assets.",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(18.dp,0.dp,18.dp,17.dp))
            }
        }
        item {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("A closer look", "${issues.size} items to keep in good order.") { onNavigate("More","Reconciliation") }
                Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    issues.groupBy{it.s("title")}.entries.take(4).forEach { (title, records) ->
                        Row(Modifier.fillMaxWidth().clickable {
                            val issue=records.first(); val app=data.rows("applications").find{it.s("id")==issue.s("application_id")}
                            if(records.size==1&&app!=null)onOpen("application",app) else onNavigate("More","Reconciliation")
                        },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                            Icon(Icons.Default.Schedule,null,Modifier.size(17.dp),tint=LedgerAmber)
                            Text(title,Modifier.weight(1f),fontSize=13.sp,lineHeight=18.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(records.size.toString(),fontSize=14.sp,fontWeight=FontWeight.Medium)
                            Icon(Icons.Default.ChevronRight,null,Modifier.size(14.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if(issues.isEmpty())Text("Everything is in good order.",fontSize=14.sp,color=MaterialTheme.colorScheme.secondary)
                }
                HomeFooter("Open reconciliation",Icons.Default.VerifiedUser){onNavigate("More","Reconciliation")}
            }
        }
        item(span={GridItemSpan(maxLineSpan)}) {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("Behind every application.","Each person. Their own clear picture."){onNavigate("People","")}
                LazyRow(contentPadding=PaddingValues(18.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    items(people){person->
                        Column(Modifier.width(130.dp).clickable{onOpen("person",person)},verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Surface(color=MaterialTheme.colorScheme.secondaryContainer,shape=RoundedCornerShape(10.dp)) {
                                Text(person.s("name").split(' ').take(2).joinToString(""){it.take(1)},fontSize=12.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(10.dp))
                            }
                            Text(person.s("name").substringBefore(' '),fontSize=14.sp,fontWeight=FontWeight.Medium)
                            Text(currency(person.s("outstanding")),fontSize=15.sp,fontWeight=FontWeight.Medium)
                            Text("Outstanding capital",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(currency(person.s("pending")),fontSize=14.sp,color=MaterialTheme.colorScheme.secondary)
                            Text("Profit payable",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item(span={GridItemSpan(maxLineSpan)}) {
            LedgerSurface(Modifier.fillMaxWidth()) {
                HomeWidgetHeading("Next on your calendar","Dates worth keeping in sight."){onNavigate("IPOs","")}
                Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(17.dp)) {
                    upcoming.take(3).forEach{ipo->
                        val date=LocalDate.parse(ipo.s(if(ipo.s("status")=="Open")"close_date" else "open_date"))
                        Row(Modifier.fillMaxWidth().clickable{onOpen("ipo",ipo)},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            Surface(color=MaterialTheme.colorScheme.surfaceVariant,shape=RoundedCornerShape(10.dp)) {
                                Column(Modifier.width(43.dp).padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
                                    Text(date.dayOfMonth.toString(),fontSize=18.sp,fontWeight=FontWeight.Medium)
                                    Text(date.format(DateTimeFormatter.ofPattern("MMM",Locale.forLanguageTag("en-IN"))).uppercase(),fontSize=9.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(Modifier.weight(1f)) { Text(ipo.s("company"),fontSize=14.sp,fontWeight=FontWeight.Medium);Text("${if(ipo.s("status")=="Open")"Closing" else "Opening"} · ${ipo.s("category")}",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=5.dp)) }
                            Icon(Icons.Default.ChevronRight,null,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if(upcoming.isEmpty())Text("No upcoming dates. Add a verified IPO issue to start tracking.",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun HeroPosition(label:String,value:String,modifier:Modifier=Modifier,onClick:()->Unit) {
    Column(modifier.clickable(onClick=onClick)) {Text(label,fontSize=11.sp,color=LedgerInk.copy(alpha=.75f));AutoFitMoney(value,LedgerInk,Modifier.fillMaxWidth().padding(top=6.dp),maximum=18f)}
}
@Composable
fun GlanceMetric(label:String,value:String,note:String,icon:ImageVector,modifier:Modifier=Modifier,positive:Boolean=false,onClick:()->Unit) {
    LedgerSurface(modifier.clickable(onClick=onClick)) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f),fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant);Icon(icon,null,Modifier.size(14.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
            AutoFitMoney(value, color=if(positive&&value.toBigDecimalOrNull()?.signum()==-1)MaterialTheme.colorScheme.error else if(positive)MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface, modifier=Modifier.padding(top=12.dp))
            Text(note,fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=6.dp))
        }
    }
}
@Composable
fun AutoFitMoney(value: String, color: Color, modifier: Modifier = Modifier, maximum: Float = 20f) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier) {
        var size by remember(value, maxWidth, fontScale, maximum) { mutableFloatStateOf(maximum) }
        Text(currency(value), fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = color,
            // Very long amounts may wrap rather than hide digits at the minimum size.
            softWrap = size <= 13f, onTextLayout = { if (it.didOverflowWidth && size > 13f) size = (size - .5f).coerceAtLeast(13f) })
    }
}

@Composable
fun HomeWidgetHeading(title:String,subtitle:String,onOpen:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(18.dp,17.dp,12.dp,0.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){Text(title,fontSize=16.sp,fontWeight=FontWeight.Medium);Text(subtitle,fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=4.dp))}
        IconButton(onClick=onOpen){Icon(Icons.Default.NorthEast,"Explore $title",Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
}
@Composable
fun HomeFooter(label:String,icon:ImageVector,onOpen:()->Unit) {
    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
    TextButton(onClick=onOpen,modifier=Modifier.fillMaxWidth().padding(vertical=3.dp)){Icon(icon,null,Modifier.size(15.dp));Spacer(Modifier.width(6.dp));Text(label,fontSize=12.sp);Spacer(Modifier.width(5.dp));Icon(Icons.Default.ChevronRight,null,Modifier.size(14.dp))}
}

@Composable
fun NativeReturnChart(data:JSONObject) {
    var period by rememberSaveable { mutableStateOf("All") };var selected by rememberSaveable { mutableStateOf("") }
    val cutoff=if(period=="All")"" else LocalDate.now(ZoneId.of("Asia/Kolkata")).minusMonths(if(period=="3M")3 else 6).toString().take(7)
    val months=data.rows("monthly").filter{cutoff.isBlank()||it.s("month")>=cutoff}
    val active=months.find{it.s("month")==selected}
    val displayed=active?.s("realized")?.toBigDecimal()?:months.fold(BigDecimal.ZERO){sum,month->sum+month.s("realized").toBigDecimal()}
    val maxValue=months.map{it.s("realized").toBigDecimal().abs()}.maxOrNull()?.takeIf{it.signum()>0}?:BigDecimal.ONE
    val axis=MaterialTheme.colorScheme.outlineVariant
    LedgerSurface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {Text("Realized returns",fontSize=16.sp,fontWeight=FontWeight.Medium,modifier=Modifier.weight(1f));listOf("3M","6M","All").forEach{p->TextButton(onClick={period=p;selected=""},contentPadding=PaddingValues(horizontal=7.dp),modifier=Modifier.widthIn(min=33.dp)){Text(p,fontSize=11.sp,color=if(period==p)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)}}}
            Text(currency(displayed.toPlainString()),fontSize=28.sp,fontWeight=FontWeight.SemiBold,color=if(displayed.signum()<0)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary)
            Text(if(active!=null)"${active.s("month")} · participant share ${currency(active.s("participant"))}" else "${if(period=="All")"All recorded months"else "Last $period"} · net profit / loss after charges",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(months.isEmpty())Text("Record a share sale to begin your performance history.",fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(vertical=25.dp))
            else Row(Modifier.fillMaxWidth().height(120.dp).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                months.forEach{month->
                    val value=month.s("realized").toBigDecimal()
                    val ratio=value.abs().divide(maxValue,8,java.math.RoundingMode.HALF_UP).toFloat()
                    Column(Modifier.width(36.dp).clickable{selected=if(selected==month.s("month"))""else month.s("month")},horizontalAlignment=Alignment.CenterHorizontally){
                        Canvas(Modifier.fillMaxWidth().height(91.dp)){
                            val baseline=size.height*.53f;val height=(size.height*.43f*ratio).coerceAtLeast(1f)
                            drawLine(axis,Offset(0f,baseline),Offset(size.width,baseline),strokeWidth=1.dp.toPx())
                            drawRoundRect(if(value.signum()<0)Color(0xFFD6927D)else if(selected==month.s("month"))Color(0xFF88AA4F)else LedgerLime,
                                topLeft=Offset(5.dp.toPx(),if(value.signum()<0)baseline+2.dp.toPx()else baseline-height-2.dp.toPx()),size=Size(size.width-10.dp.toPx(),height),cornerRadius=CornerRadius(4.dp.toPx()))
                        }
                        Text(LocalDate.parse(month.s("month")+"-15").format(DateTimeFormatter.ofPattern("MMM",Locale.forLanguageTag("en-IN"))),fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            HorizontalDivider(color=axis.copy(alpha=.65f))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Unrealized estimate",fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(currency(data.optJSONObject("kpis")?.s("unrealized")?:""),fontSize=14.sp,fontWeight=FontWeight.Medium)}
            Text("Manual prices · ${data.optJSONObject("kpis")?.optInt("unpriced_holdings")?:0} unpriced holdings excluded",fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
