package com.even.membercards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.even.membercards.data.Debt
import com.even.membercards.data.EntryType
import com.even.membercards.data.ExtrasRepository
import com.even.membercards.data.LedgerEntry
import com.even.membercards.data.LedgerRepository
import com.even.membercards.data.RewardRule
import com.even.membercards.data.SavingGoal
import com.even.membercards.data.formatMoney
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 記帳工具：月報／年報、代墊分帳、存錢目標、固定支出與分期、信用卡回饋。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerToolsScreen(
    ledger: LedgerRepository,
    extras: ExtrasRepository,
    initialPage: String = "hub",
    onBack: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(initialPage) }
    var recurringOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = page != "hub" && initialPage == "hub") { page = "hub" }
    val back = { if (page != "hub" && initialPage == "hub") page = "hub" else onBack() }
    val title = when (page) {
        "report" -> "月報／年報"
        "debts" -> "代墊／分帳"
        "goals" -> "存錢目標"
        "rewards" -> "信用卡回饋"
        else -> "記帳工具"
    }

    Box(Modifier.fillMaxSize().hudBackground()) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(title, fontWeight = FontWeight.SemiBold) },
                    navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                    colors = hudTopBarColors(),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (page) {
                    "report" -> ReportPage(ledger, extras)
                    "debts" -> DebtsPage(extras)
                    "goals" -> GoalsPage(ledger, extras)
                    "rewards" -> RewardsPage(ledger, extras)
                    else -> HubPage(ledger, extras, onOpen = { page = it }, onRecurring = { recurringOpen = true })
                }
            }
        }
    }
    if (recurringOpen) RecurringManagerDialog(ledger, onDismiss = { recurringOpen = false })
}

@Composable
private fun ToolRow(emoji: String, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Hud.Surface.copy(alpha = 0.9f))
            .border(1.dp, Hud.Line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, fontSize = 24.sp, modifier = Modifier.width(40.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Hud.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Hud.TextDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Hud.TextFaint)
    }
}

@Composable
private fun HubPage(ledger: LedgerRepository, extras: ExtrasRepository, onOpen: (String) -> Unit, onRecurring: () -> Unit) {
    val ym = YearMonth.now()
    val lend = extras.debts.filter { !it.settled && it.isLend }.sumOf { it.amount }
    val borrow = extras.debts.filter { !it.settled && !it.isLend }.sumOf { it.amount }
    val subs = ledger.recurring.filter { it.enabled && it.type == EntryType.EXPENSE && !it.isInstallment }
    val inst = ledger.recurring.count { it.enabled && it.isInstallment && it.remaining > 0 }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            ToolRow("📊", "月報／年報", "${ym.monthValue} 月支出 ${formatMoney(ledger.monthExpense(ym))}，和上月比較、花最多的分類與店家") { onOpen("report") }
        }
        item {
            ToolRow(
                "🤝", "代墊／分帳",
                if (lend + borrow == 0.0) "記下幫朋友代墊的錢、分帳，誰還沒還一目了然"
                else "別人欠我 ${formatMoney(lend)}" + if (borrow > 0) "　·　我欠別人 ${formatMoney(borrow)}" else "",
            ) { onOpen("debts") }
        }
        item {
            ToolRow(
                "🎯", "存錢目標",
                if (extras.goals.isEmpty()) "設定目標金額與日期，算出每月該存多少"
                else extras.goals.joinToString("、") { g -> "${g.name} ${(extras.progress(g, ledger) / g.target * 100).coerceIn(0.0, 999.0).toInt()}%" },
            ) { onOpen("goals") }
        }
        item {
            ToolRow(
                "🔁", "固定支出與分期",
                if (subs.isEmpty() && inst == 0) "訂閱、房租、信用卡分期，自動每月記帳"
                else "每月約 ${formatMoney(subs.sumOf { it.monthly })}" + if (inst > 0) "　·　分期中 $inst 筆" else "",
                onRecurring,
            )
        }
        item {
            val est = ledger.monthEntries(ym).sumOf { extras.rewardFor(it) }
            ToolRow(
                "💳", "信用卡回饋",
                if (extras.rewards.isEmpty()) "設定各卡在不同通路的回饋率，會員卡頁會提示刷哪張最划算"
                else "本月預估回饋 ${formatMoney(Math.round(est).toDouble())}",
            ) { onOpen("rewards") }
        }
    }
}

// ---------------- 月報／年報 ----------------

@Composable
private fun ReportPage(ledger: LedgerRepository, extras: ExtrasRepository) {
    var yearly by rememberSaveable { mutableStateOf(false) }
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthText)
    val zone = ZoneId.systemDefault()
    val (from, to) = if (yearly) LocalDate.of(month.year, 1, 1) to LocalDate.of(month.year, 12, 31)
    else month.atDay(1) to month.atEndOfMonth()
    val (pFrom, pTo) = if (yearly) LocalDate.of(month.year - 1, 1, 1) to LocalDate.of(month.year - 1, 12, 31)
    else month.minusMonths(1).atDay(1) to month.minusMonths(1).atEndOfMonth()

    fun inRange(e: LedgerEntry, a: LocalDate, b: LocalDate): Boolean {
        val d = Instant.ofEpochMilli(e.time).atZone(zone).toLocalDate()
        return !d.isBefore(a) && !d.isAfter(b)
    }
    val list = ledger.entries.filter { !it.isTransfer && inRange(it, from, to) }
    val prev = ledger.entries.filter { !it.isTransfer && inRange(it, pFrom, pTo) }
    val exp = list.filter { it.isExpense }
    val expense = exp.sumOf { it.amount }
    val income = list.filter { it.type == EntryType.INCOME }.sumOf { it.amount }
    val prevExpense = prev.filter { it.isExpense }.sumOf { it.amount }
    val today = LocalDate.now()
    val days = (if (to.isAfter(today)) java.time.temporal.ChronoUnit.DAYS.between(from, today) + 1
    else java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1).coerceAtLeast(1)
    val byCat = exp.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value }
    val byMerchant = exp.groupBy { it.title }.map { (k, v) -> Triple(k, v.size, v.sumOf { it.amount }) }.sortedByDescending { it.third }
    val biggest = exp.maxByOrNull { it.amount }
    val places = exp.filter { it.hasLocation && it.place.isNotBlank() }.groupBy { it.place }.entries.sortedByDescending { it.value.size }
    val reward = exp.sumOf { extras.rewardFor(it) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf(false to "月報", true to "年報").forEach { (k, label) ->
                    FilterChip(
                        selected = yearly == k, onClick = { yearly = k }, label = { Text(label) },
                        colors = hudChipColors(), border = hudChipBorder(yearly == k),
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { monthText = (if (yearly) month.minusYears(1) else month.minusMonths(1)).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上一期", tint = Hud.Cyan)
                }
                Text(if (yearly) "${month.year} 年" else "${month.year}/${month.monthValue}", color = Hud.Text, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { monthText = (if (yearly) month.plusYears(1) else month.plusMonths(1)).toString() }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下一期", tint = Hud.Cyan)
                }
            }
        }
        item {
            HudPanel {
                Row(Modifier.padding(vertical = 6.dp)) {
                    Stat("支出", formatMoney(expense), Hud.Text, Modifier.weight(1f))
                    Stat("收入", formatMoney(income), Hud.Ok, Modifier.weight(1f))
                    Stat("結餘", formatMoney(income - expense), if (income - expense < 0) Hud.Danger else Hud.Text, Modifier.weight(1f))
                }
                val diff = expense - prevExpense
                val pct = if (prevExpense > 0) diff / prevExpense * 100 else null
                Text(
                    (if (yearly) "比去年" else "比上個月") + when {
                        prevExpense == 0.0 -> "：沒有資料可比較"
                        diff > 0 -> "多花 ${formatMoney(diff)}（+${pct!!.toInt()}%）"
                        else -> "少花 ${formatMoney(-diff)}（${pct!!.toInt()}%）"
                    },
                    color = if (diff > 0 && prevExpense > 0) Hud.Warn else Hud.Ok, fontSize = 13.sp,
                )
                Text(
                    "平均每天 ${formatMoney(Math.round(expense / days).toDouble())} · 共 ${list.size} 筆" +
                        if (reward >= 1) " · 預估回饋 ${formatMoney(Math.round(reward).toDouble())}" else "",
                    color = Hud.TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                )
            }
        }
        if (byCat.isNotEmpty()) item {
            HudPanel {
                Text("花最多的分類", style = MonoLabel, color = Hud.TextDim, modifier = Modifier.padding(vertical = 6.dp))
                val max = byCat.first().value
                byCat.take(6).forEach { (name, v) ->
                    val c = ledger.category(name)
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${c.emoji} $name", color = Hud.Text, fontSize = 13.sp, modifier = Modifier.width(96.dp), maxLines = 1)
                        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Hud.Surface2)) {
                            Box(
                                Modifier.fillMaxWidth((v / max).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight()
                                    .background(Color(c.color).copy(alpha = 0.85f))
                            )
                        }
                        Text(
                            "  ${formatMoney(v)} ${(v / expense * 100).toInt()}%",
                            color = Hud.TextDim, fontSize = 12.sp, fontFamily = Mono,
                        )
                    }
                }
            }
        }
        if (byMerchant.isNotEmpty()) item {
            HudPanel {
                Text("最常消費", style = MonoLabel, color = Hud.TextDim, modifier = Modifier.padding(vertical = 6.dp))
                byMerchant.take(5).forEachIndexed { i, (name, n, v) ->
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", color = Hud.Cyan, fontFamily = Mono, modifier = Modifier.width(22.dp))
                        Text(name, color = Hud.Text, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$n 次  ", color = Hud.TextDim, fontSize = 12.sp)
                        Text(formatMoney(v), color = Hud.Text, fontFamily = Mono, fontSize = 13.sp)
                    }
                }
                biggest?.let {
                    HudDivider()
                    Text(
                        "最大一筆：${it.title} ${formatMoney(it.amount)}（${Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate().format(DateTimeFormatter.ofPattern("M/d"))}）",
                        color = Hud.TextDim, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }
        }
        if (places.isNotEmpty()) item {
            HudPanel {
                Text("常去的地方", style = MonoLabel, color = Hud.TextDim, modifier = Modifier.padding(vertical = 6.dp))
                places.take(3).forEach { (p, v) ->
                    Text("📍 $p　${v.size} 次 · ${formatMoney(v.sumOf { it.amount })}", color = Hud.Text, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 3.dp))
                }
            }
        }
        if (list.isEmpty()) item {
            Text("這段期間沒有記帳紀錄", color = Hud.TextDim, modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MonoLabel, color = Hud.TextDim)
        Text(value, color = color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ---------------- 代墊／分帳 ----------------

@Composable
private fun DebtsPage(extras: ExtrasRepository) {
    var adding by remember { mutableStateOf(false) }
    var showSettled by remember { mutableStateOf(false) }
    val open = extras.debts.filter { !it.settled }
    val people = open.groupBy { it.person }.entries.sortedByDescending { (p, _) -> kotlin.math.abs(extras.balanceOf(p)) }
    val fmt = DateTimeFormatter.ofPattern("M/d")
    val zone = ZoneId.systemDefault()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Column {
            HudPanel {
                Row(Modifier.padding(vertical = 6.dp)) {
                    Stat("別人欠我", formatMoney(open.filter { it.isLend }.sumOf { it.amount }), Hud.Ok, Modifier.weight(1f))
                    Stat("我欠別人", formatMoney(open.filter { !it.isLend }.sumOf { it.amount }), Hud.Warn, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            HudButton("＋ 新增代墊／分帳", onClick = { adding = true }, modifier = Modifier.fillMaxWidth().height(48.dp))
        } }
        if (people.isEmpty()) item {
            Text("目前沒有未結清的款項", color = Hud.TextDim, modifier = Modifier.padding(vertical = 12.dp))
        }
        people.forEach { (person, list) ->
            item(key = "p:$person") {
                val bal = extras.balanceOf(person)
                HudPanel {
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(person, color = Hud.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            if (bal >= 0) "欠我 ${formatMoney(bal)}" else "我欠 ${formatMoney(-bal)}",
                            color = if (bal >= 0) Hud.Ok else Hud.Warn, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    list.sortedByDescending { it.time }.forEach { d ->
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    (if (d.isLend) "我代墊 " else "對方代墊 ") + formatMoney(d.amount),
                                    color = Hud.Text, fontSize = 13.sp,
                                )
                                Text(
                                    Instant.ofEpochMilli(d.time).atZone(zone).toLocalDate().format(fmt) + if (d.note.isNotBlank()) " · ${d.note}" else "",
                                    color = Hud.TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(onClick = { extras.upsertDebt(d.copy(settled = true, settledAt = System.currentTimeMillis())) }) {
                                Text("已還", color = Hud.Cyan)
                            }
                        }
                    }
                    if (list.size > 1) {
                        TextButton(onClick = {
                            list.forEach { extras.upsertDebt(it.copy(settled = true, settledAt = System.currentTimeMillis())) }
                        }) { Text("全部結清", color = Hud.Ok) }
                    }
                }
            }
        }
        val settled = extras.debts.filter { it.settled }.sortedByDescending { it.settledAt }
        if (settled.isNotEmpty()) item {
            TextButton(onClick = { showSettled = !showSettled }) {
                Text(if (showSettled) "隱藏已結清（${settled.size}）" else "顯示已結清（${settled.size}）", color = Hud.TextDim)
            }
        }
        if (showSettled) items(settled.take(30), key = { it.id }) { d ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${d.person} · " + (if (d.isLend) "我代墊 " else "對方代墊 ") + formatMoney(d.amount) + if (d.note.isNotBlank()) " · ${d.note}" else "",
                    color = Hud.TextFaint, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { extras.deleteDebt(d.id) }) { Text("刪除", color = Hud.TextFaint, fontSize = 12.sp) }
            }
        }
    }
    if (adding) DebtAddDialog(extras) { adding = false }
}

@Composable
private fun DebtAddDialog(extras: ExtrasRepository, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var lend by remember { mutableStateOf(true) }
    var names by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var split by remember { mutableStateOf(false) }
    var includeMe by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }
    val known = extras.debts.map { it.person }.distinct().take(12)
    val nameList = names.split(',', '，', '、', ' ').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val totalV = total.toDoubleOrNull() ?: 0.0
    val heads = nameList.size + if (split && includeMe) 1 else 0
    val each = if (split && heads > 0) totalV / heads else totalV

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hud.Surface,
        title = { Text("新增代墊／分帳", color = Hud.Text) },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(true to "我幫別人付", false to "別人幫我付").forEach { (k, label) ->
                            FilterChip(selected = lend == k, onClick = { lend = k }, label = { Text(label) },
                                colors = hudChipColors(), border = hudChipBorder(lend == k))
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = names, onValueChange = { names = it },
                        label = { Text("對象（多人用逗號分隔）") }, singleLine = true,
                        colors = hudFieldColors(), modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (known.isNotEmpty()) item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(known) { k ->
                            FilterChip(
                                selected = k in nameList,
                                onClick = {
                                    names = if (k in nameList) nameList.filter { it != k }.joinToString("、")
                                    else (nameList + k).joinToString("、")
                                },
                                label = { Text(k) }, colors = hudChipColors(), border = hudChipBorder(k in nameList),
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = total, onValueChange = { v -> total = v.filter { it.isDigit() || it == '.' } },
                        label = { Text(if (split) "總金額" else "金額（每人）") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = hudFieldColors(), modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { split = !split }) {
                            androidx.compose.material3.Checkbox(checked = split, onCheckedChange = { split = it })
                            Text("平均分攤總金額", color = Hud.Text)
                        }
                        if (split) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { includeMe = !includeMe }) {
                                androidx.compose.material3.Checkbox(checked = includeMe, onCheckedChange = { includeMe = it })
                                Text("我也算一份", color = Hud.Text)
                            }
                        }
                        if (nameList.isNotEmpty() && totalV > 0) {
                            Text(
                                "每人 ${formatMoney(Math.round(each * 100) / 100.0)} × ${nameList.size} 人" +
                                    (if (split) "（$heads 人分）" else ""),
                                color = Hud.Cyan, fontSize = 13.sp,
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = note, onValueChange = { note = it }, label = { Text("備註（例：聚餐、電影票）") },
                        singleLine = true, colors = hudFieldColors(), modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (nameList.isEmpty() || totalV <= 0) {
                    context.toast("請輸入對象與金額")
                    return@TextButton
                }
                val amt = Math.round(each * 100) / 100.0
                nameList.forEach { n ->
                    extras.upsertDebt(Debt(person = n, amount = amt, note = note.trim(), direction = if (lend) Debt.LEND else Debt.BORROW))
                }
                onDismiss()
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

// ---------------- 存錢目標 ----------------

@Composable
private fun GoalsPage(ledger: LedgerRepository, extras: ExtrasRepository) {
    var editing by remember { mutableStateOf<SavingGoal?>(null) }
    var creating by remember { mutableStateOf(false) }
    var depositTo by remember { mutableStateOf<SavingGoal?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { HudButton("＋ 新增存錢目標", onClick = { creating = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) }
        if (extras.goals.isEmpty()) item {
            Text("例如：日本旅遊 50,000、緊急預備金 100,000。可以連結一個帳戶，進度自動跟帳戶餘額走。", color = Hud.TextDim, fontSize = 13.sp)
        }
        items(extras.goals, key = { it.id }) { g ->
            val cur = extras.progress(g, ledger)
            val ratio = if (g.target > 0) (cur / g.target).coerceIn(0.0, 1.0) else 0.0
            val need = extras.monthlyNeeded(g, ledger)
            HudPanel(Modifier.clickable { editing = g }) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.emoji, fontSize = 22.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(g.name, color = Hud.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${(ratio * 100).toInt()}%", color = if (ratio >= 1) Hud.Ok else Hud.Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Hud.Surface2)) {
                    Box(Modifier.fillMaxWidth(ratio.toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(if (ratio >= 1) Hud.Ok else Hud.Cyan))
                }
                Text("${formatMoney(cur)} / ${formatMoney(g.target)}", color = Hud.Text, fontSize = 13.sp)
                Text(
                    when {
                        ratio >= 1 -> "🎉 達成了！"
                        need != null && g.deadline != null -> "期限 ${g.deadline} · 每月還要存 ${formatMoney(Math.ceil(need))}"
                        else -> "還差 ${formatMoney(g.target - cur)}"
                    } + if (g.account.isNotBlank()) " · 連結帳戶" else "",
                    color = Hud.TextDim, fontSize = 12.sp,
                )
                if (g.account.isBlank() && ratio < 1) {
                    TextButton(onClick = { depositTo = g }) { Text("＋ 存入", color = Hud.Cyan) }
                } else Spacer(Modifier.height(6.dp))
            }
        }
    }
    if (creating) GoalEditDialog(ledger, extras, null) { creating = false }
    editing?.let { g -> GoalEditDialog(ledger, extras, g) { editing = null } }
    depositTo?.let { g ->
        var amt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { depositTo = null },
            containerColor = Hud.Surface,
            title = { Text("存入「${g.name}」", color = Hud.Text) },
            text = {
                OutlinedTextField(
                    value = amt, onValueChange = { v -> amt = v.filter { it.isDigit() || it == '.' || it == '-' } },
                    label = { Text("金額（提出請填負數）") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = hudFieldColors(), modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    amt.toDoubleOrNull()?.let { extras.upsertGoal(g.copy(saved = (g.saved + it).coerceAtLeast(0.0))) }
                    depositTo = null
                }) { Text("確定") }
            },
            dismissButton = { TextButton(onClick = { depositTo = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun GoalEditDialog(ledger: LedgerRepository, extras: ExtrasRepository, g: SavingGoal?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(g?.name ?: "") }
    var emoji by remember { mutableStateOf(g?.emoji ?: "🎯") }
    var target by remember { mutableStateOf(g?.target?.let { formatPlain(it) } ?: "") }
    var saved by remember { mutableStateOf(g?.saved?.let { formatPlain(it) } ?: "0") }
    var deadline by remember { mutableStateOf(g?.deadline?.toString() ?: "") }
    var account by remember { mutableStateOf(g?.account ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hud.Surface,
        title = { Text(if (g == null) "新增存錢目標" else "編輯存錢目標", color = Hud.Text) },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row {
                        OutlinedTextField(emoji, { if (it.length <= 4) emoji = it }, label = { Text("圖示") }, singleLine = true,
                            colors = hudFieldColors(), modifier = Modifier.width(76.dp))
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(name, { name = it }, label = { Text("名稱") }, singleLine = true,
                            colors = hudFieldColors(), modifier = Modifier.weight(1f))
                    }
                }
                item {
                    OutlinedTextField(target, { v -> target = v.filter { it.isDigit() || it == '.' } }, label = { Text("目標金額") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = hudFieldColors(), modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(deadline, { deadline = it }, label = { Text("期限（例：2027-06 或 2027-06-30，可留空）") },
                        singleLine = true, colors = hudFieldColors(), modifier = Modifier.fillMaxWidth())
                }
                item {
                    Column {
                        Text("進度計算", style = MonoLabel, color = Hud.TextDim)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(selected = account.isBlank(), onClick = { account = "" }, label = { Text("手動存入") },
                                    colors = hudChipColors(), border = hudChipBorder(account.isBlank()))
                            }
                            items(ledger.accounts) { a ->
                                FilterChip(selected = account == a.id, onClick = { account = a.id }, label = { Text("${a.emoji} ${a.name} 餘額") },
                                    colors = hudChipColors(), border = hudChipBorder(account == a.id))
                            }
                        }
                    }
                }
                if (account.isBlank()) item {
                    OutlinedTextField(saved, { v -> saved = v.filter { it.isDigit() || it == '.' } }, label = { Text("目前已存") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = hudFieldColors(), modifier = Modifier.fillMaxWidth())
                }
                if (g != null) item {
                    TextButton(onClick = { extras.deleteGoal(g.id); onDismiss() }) { Text("刪除這個目標", color = Hud.Danger) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = target.toDoubleOrNull()
                if (name.isBlank() || t == null || t <= 0) {
                    context.toast("請輸入名稱與目標金額")
                    return@TextButton
                }
                val d = deadline.trim().takeIf { it.isNotEmpty() }?.let { s ->
                    runCatching { LocalDate.parse(s) }.getOrNull()
                        ?: runCatching { YearMonth.parse(s).atEndOfMonth() }.getOrNull()
                }
                extras.upsertGoal(
                    (g ?: SavingGoal(name = name.trim(), target = t)).copy(
                        name = name.trim(), emoji = emoji.ifBlank { "🎯" }, target = t, deadline = d,
                        account = account, saved = saved.toDoubleOrNull() ?: 0.0,
                    )
                )
                onDismiss()
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun formatPlain(v: Double): String = if (v == Math.floor(v)) v.toLong().toString() else v.toString()

// ---------------- 信用卡回饋 ----------------

@Composable
private fun RewardsPage(ledger: LedgerRepository, extras: ExtrasRepository) {
    var editing by remember { mutableStateOf<RewardRule?>(null) }
    var creating by remember { mutableStateOf(false) }
    val ym = YearMonth.now()
    val monthEntries = ledger.monthEntries(ym)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Column {
            Text(
                "設定每張卡（或 LINE Pay 等支付）在不同通路的回饋率。通路留空代表一般消費的基本回饋。會員卡頁會提示該店刷哪張最划算，月報也會算預估回饋。",
                color = Hud.TextDim, fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            HudButton("＋ 新增回饋規則", onClick = { creating = true }, modifier = Modifier.fillMaxWidth().height(48.dp))
        } }
        ledger.accounts.filter { a -> extras.rewards.any { it.account == a.id } }.forEach { a ->
            item(key = a.id) {
                val est = monthEntries.filter { it.account == a.id }.sumOf { extras.rewardFor(it) }
                HudPanel {
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${a.emoji} ${a.name}", color = Hud.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("本月約 ${formatMoney(Math.round(est).toDouble())}", color = Hud.Ok, fontSize = 13.sp)
                    }
                    extras.rewards.filter { it.account == a.id }.sortedByDescending { it.rate }.forEach { r ->
                        Row(
                            Modifier.fillMaxWidth().clickable { editing = r }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(r.keyword.ifBlank { "一般消費" }, color = Hud.Text, fontSize = 14.sp, modifier = Modifier.weight(1f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (r.note.isNotBlank()) Text(r.note + "  ", color = Hud.TextFaint, fontSize = 11.sp, maxLines = 1)
                            Text("${formatPlain(r.rate)}%", color = Hud.Cyan, fontFamily = Mono, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
    if (creating) RewardEditDialog(ledger, extras, null) { creating = false }
    editing?.let { r -> RewardEditDialog(ledger, extras, r) { editing = null } }
}

@Composable
private fun RewardEditDialog(ledger: LedgerRepository, extras: ExtrasRepository, r: RewardRule?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val payAccounts = ledger.accounts.sortedBy { if (it.isCredit) 0 else if (it.type == "virtual") 1 else 2 }
    var account by remember { mutableStateOf(r?.account ?: payAccounts.firstOrNull()?.id.orEmpty()) }
    var keyword by remember { mutableStateOf(r?.keyword ?: "") }
    var rate by remember { mutableStateOf(r?.rate?.let { formatPlain(it) } ?: "") }
    var note by remember { mutableStateOf(r?.note ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Hud.Surface,
        title = { Text(if (r == null) "新增回饋規則" else "編輯回饋規則", color = Hud.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("卡片／支付", style = MonoLabel, color = Hud.TextDim)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(payAccounts) { a ->
                        FilterChip(selected = account == a.id, onClick = { account = a.id }, label = { Text("${a.emoji} ${a.name}") },
                            colors = hudChipColors(), border = hudChipBorder(account == a.id))
                    }
                }
                OutlinedTextField(keyword, { keyword = it }, label = { Text("通路（例：超商、全家、7-ELEVEN；留空 = 一般消費）") },
                    singleLine = true, colors = hudFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(rate, { v -> rate = v.filter { it.isDigit() || it == '.' } }, label = { Text("回饋率 %") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = hudFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("備註（例：上限 300 點）") },
                    singleLine = true, colors = hudFieldColors(), modifier = Modifier.fillMaxWidth())
                if (r != null) TextButton(onClick = { extras.deleteReward(r.id); onDismiss() }) { Text("刪除", color = Hud.Danger) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = rate.toDoubleOrNull()
                if (account.isBlank() || v == null || v < 0) {
                    context.toast("請選擇卡片並輸入回饋率")
                    return@TextButton
                }
                extras.upsertReward(
                    (r ?: RewardRule(account = account, rate = v)).copy(account = account, keyword = keyword.trim(), rate = v, note = note.trim())
                )
                onDismiss()
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
