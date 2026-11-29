package com.even.membercards.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/** 代墊／借款：lend = 別人欠我，borrow = 我欠別人 */
data class Debt(
    val id: String = UUID.randomUUID().toString(),
    val person: String,
    val amount: Double,
    val note: String = "",
    val time: Long = System.currentTimeMillis(),
    val direction: String = LEND,
    val settled: Boolean = false,
    val settledAt: Long = 0L,
) {
    val isLend: Boolean get() = direction == LEND

    fun toJson(): JSONObject = JSONObject().put("id", id).put("person", person).put("amount", amount)
        .put("note", note).put("time", time).put("direction", direction).put("settled", settled)
        .put("settledAt", settledAt)

    companion object {
        const val LEND = "lend"
        const val BORROW = "borrow"
        fun fromJson(o: JSONObject) = Debt(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            person = o.optString("person"),
            amount = o.optDouble("amount", 0.0),
            note = o.optString("note"),
            time = o.optLong("time", System.currentTimeMillis()),
            direction = o.optString("direction", LEND),
            settled = o.optBoolean("settled"),
            settledAt = o.optLong("settledAt"),
        )
    }
}

/** 存錢目標；連結帳戶時進度 = 帳戶餘額，否則用手動存入金額 */
data class SavingGoal(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val target: Double,
    val deadline: LocalDate? = null,
    val saved: Double = 0.0,
    val account: String = "",
    val emoji: String = "🎯",
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("target", target)
        .put("deadline", deadline?.toString() ?: "").put("saved", saved).put("account", account)
        .put("emoji", emoji).put("createdAt", createdAt)

    companion object {
        fun fromJson(o: JSONObject) = SavingGoal(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = o.optString("name"),
            target = o.optDouble("target", 0.0),
            deadline = o.optString("deadline").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            saved = o.optDouble("saved", 0.0),
            account = o.optString("account"),
            emoji = o.optString("emoji").ifBlank { "🎯" },
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        )
    }
}

/**
 * 信用卡／支付回饋規則。keyword 空白代表「一般消費」的基本回饋；
 * 否則比對店家名稱、會員卡名稱、資料夾或記帳分類（例：「超商」「全家」「餐廳」）。
 */
data class RewardRule(
    val id: String = UUID.randomUUID().toString(),
    val account: String,
    val keyword: String = "",
    val rate: Double,
    val note: String = "",
) {
    fun keywords(): List<String> = keyword.split(',', '，', '、', ' ').map { it.trim() }.filter { it.isNotEmpty() }

    fun matches(vararg texts: String): Boolean {
        val kws = keywords()
        if (kws.isEmpty()) return true
        return kws.any { k -> texts.any { t -> t.isNotBlank() && (t.contains(k, ignoreCase = true) || k.contains(t, ignoreCase = true) && t.length >= 2) } }
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("account", account).put("keyword", keyword)
        .put("rate", rate).put("note", note)

    companion object {
        fun fromJson(o: JSONObject) = RewardRule(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            account = o.optString("account"),
            keyword = o.optString("keyword"),
            rate = o.optDouble("rate", 0.0),
            note = o.optString("note"),
        )
    }
}

class ExtrasRepository private constructor(context: Context) {
    private val file = File(context.filesDir, "extras.json")
    val debts = mutableStateListOf<Debt>()
    val goals = mutableStateListOf<SavingGoal>()
    val rewards = mutableStateListOf<RewardRule>()

    init {
        runCatching { if (file.exists()) apply(JSONObject(file.readText())) }
    }

    private fun apply(o: JSONObject) {
        fun <T> load(key: String, list: MutableList<T>, f: (JSONObject) -> T) {
            o.optJSONArray(key)?.let { a ->
                list.clear()
                list.addAll((0 until a.length()).map { f(a.getJSONObject(it)) })
            }
        }
        load("debts", debts, { Debt.fromJson(it) })
        load("goals", goals, { SavingGoal.fromJson(it) })
        load("rewards", rewards, { RewardRule.fromJson(it) })
    }

    fun exportJson(): JSONObject = JSONObject()
        .put("debts", JSONArray().also { a -> debts.forEach { a.put(it.toJson()) } })
        .put("goals", JSONArray().also { a -> goals.forEach { a.put(it.toJson()) } })
        .put("rewards", JSONArray().also { a -> rewards.forEach { a.put(it.toJson()) } })

    fun importJson(o: JSONObject) {
        // 合併：同 id 覆蓋
        fun <T> merge(key: String, list: MutableList<T>, f: (JSONObject) -> T, id: (T) -> String) {
            val a = o.optJSONArray(key) ?: return
            (0 until a.length()).map { f(a.getJSONObject(it)) }.forEach { item ->
                val i = list.indexOfFirst { id(it) == id(item) }
                if (i >= 0) list[i] = item else list.add(item)
            }
        }
        merge("debts", debts, { Debt.fromJson(it) }) { it.id }
        merge("goals", goals, { SavingGoal.fromJson(it) }) { it.id }
        merge("rewards", rewards, { RewardRule.fromJson(it) }) { it.id }
        save()
    }

    fun save() {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(exportJson().toString())
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText()); tmp.delete()
            }
        }
    }

    private fun <T> upsert(list: MutableList<T>, item: T, id: (T) -> String) {
        val i = list.indexOfFirst { id(it) == id(item) }
        if (i >= 0) list[i] = item else list.add(item)
        save()
    }

    fun upsertDebt(d: Debt) = upsert(debts, d) { it.id }
    fun deleteDebt(id: String) { debts.removeAll { it.id == id }; save() }
    fun upsertGoal(g: SavingGoal) = upsert(goals, g) { it.id }
    fun deleteGoal(id: String) { goals.removeAll { it.id == id }; save() }
    fun upsertReward(r: RewardRule) = upsert(rewards, r) { it.id }
    fun deleteReward(id: String) { rewards.removeAll { it.id == id }; save() }

    /** 某人的未結清淨額（正 = 對方欠我） */
    fun balanceOf(person: String): Double =
        debts.filter { !it.settled && it.person == person }.sumOf { if (it.isLend) it.amount else -it.amount }

    /** 存錢目標目前進度 */
    fun progress(g: SavingGoal, ledger: LedgerRepository): Double =
        if (g.account.isNotBlank()) ledger.accounts.firstOrNull { it.id == g.account }?.let { ledger.balance(it) } ?: g.saved
        else g.saved

    /** 距離目標每月還要存多少（沒設期限回傳 null） */
    fun monthlyNeeded(g: SavingGoal, ledger: LedgerRepository): Double? {
        val d = g.deadline ?: return null
        val left = (g.target - progress(g, ledger)).coerceAtLeast(0.0)
        val months = ChronoUnit.MONTHS.between(LocalDate.now().withDayOfMonth(1), d.withDayOfMonth(1)).coerceAtLeast(0) + 1
        return left / months
    }

    /** 對某店家／卡片／分類，各支付帳戶的最佳回饋（由高到低） */
    fun bestRewards(ledger: LedgerRepository, vararg texts: String): List<Pair<Account, RewardRule>> =
        ledger.accounts.mapNotNull { acc ->
            val rules = rewards.filter { it.account == acc.id && it.matches(*texts) }
            // 有特定通路規則時優先用特定規則，否則用基本回饋
            val specific = rules.filter { it.keywords().isNotEmpty() }.maxByOrNull { it.rate }
            val base = rules.filter { it.keywords().isEmpty() }.maxByOrNull { it.rate }
            val best = listOfNotNull(specific, base).maxByOrNull { it.rate } ?: return@mapNotNull null
            acc to best
        }.sortedByDescending { it.second.rate }

    /** 一筆消費預估回饋 */
    fun rewardFor(e: LedgerEntry): Double {
        if (!e.isExpense) return 0.0
        val rules = rewards.filter { it.account == e.account && it.matches(e.merchant, e.category, e.note) }
        val r = rules.filter { it.keywords().isNotEmpty() }.maxByOrNull { it.rate } ?: rules.maxByOrNull { it.rate } ?: return 0.0
        return e.amount * r.rate / 100.0
    }

    companion object {
        @Volatile
        private var INSTANCE: ExtrasRepository? = null

        fun instance(context: Context): ExtrasRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: ExtrasRepository(context.applicationContext).also { INSTANCE = it }
            }
    }
}
