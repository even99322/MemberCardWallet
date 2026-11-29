package com.even.membercards.data

import android.content.Context

/** 到店推薦：用卡片記下的使用地點、以及記帳中有位置的消費，找出附近的會員卡。 */
object Nearby {
    private const val RADIUS_M = 200.0

    /** 常見同義店名（記帳上的店名 ↔ 會員卡名稱） */
    private val aliases = listOf(
        listOf("7-ELEVEN", "7-11", "統一超商", "OPENPOINT", "小七"),
        listOf("全家", "FamilyMart", "全家便利商店"),
        listOf("全聯", "PX MART", "PXPay"),
        listOf("萊爾富", "Hi-Life"),
        listOf("OK超商", "OKmart", "OK mart"),
        listOf("家樂福", "Carrefour"),
        listOf("屈臣氏", "Watsons"),
        listOf("康是美", "COSMED"),
        listOf("星巴克", "Starbucks"),
        listOf("好市多", "Costco"),
    )

    private fun namesOf(c: MemberCard): List<String> {
        val base = listOf(c.name, c.appLabel).filter { it.length >= 2 }
        val extra = aliases.filter { g -> g.any { a -> base.any { it.contains(a, true) || a.contains(it, true) } } }.flatten()
        return (base + extra).distinct()
    }

    fun matchCard(text: String, cards: List<MemberCard>): MemberCard? {
        if (text.length < 2) return null
        return cards.firstOrNull { c -> namesOf(c).any { n -> text.contains(n, true) || (n.contains(text, true) && text.length >= 2) } }
    }

    data class Hit(val card: MemberCard, val distance: Double)

    fun find(context: Context, lat: Double, lng: Double, limit: Int = 3): List<Hit> {
        val cards = CardRepository.instance(context).cards.toList().filter { !it.isInactive }
        val best = mutableMapOf<String, Double>()
        cards.forEach { c ->
            c.places.forEach { (la, lo) ->
                val d = distanceM(la, lo, lat, lng)
                if (d <= RADIUS_M && d < (best[c.id] ?: Double.MAX_VALUE)) best[c.id] = d
            }
        }
        LedgerRepository.instance(context).entries.toList()
            .filter { it.hasLocation && it.isExpense }
            .forEach { e ->
                val d = distanceM(e.lat!!, e.lng!!, lat, lng)
                if (d > RADIUS_M) return@forEach
                val c = matchCard(e.merchant.ifBlank { e.title }, cards) ?: matchCard(e.place, cards) ?: return@forEach
                if (d < (best[c.id] ?: Double.MAX_VALUE)) best[c.id] = d
            }
        return best.entries.sortedBy { it.value }.take(limit).mapNotNull { (id, d) -> cards.firstOrNull { it.id == id }?.let { Hit(it, d) } }
    }
}
