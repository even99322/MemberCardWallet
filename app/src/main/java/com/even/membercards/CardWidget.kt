package com.even.membercards

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.even.membercards.data.AppSettings
import com.even.membercards.data.Barcodes
import com.even.membercards.data.CardRepository
import com.even.membercards.data.Shortcuts
import com.even.membercards.ui.Palettes

/** 單張會員卡桌面小工具：直接顯示條碼，點一下開啟卡片頁（會調亮螢幕）。 */
class CardWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, manager, it) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val p = prefs(context).edit()
        appWidgetIds.forEach { p.remove(key(it)) }
        p.apply()
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("card_widgets", Context.MODE_PRIVATE)
        private fun key(id: Int) = "w_$id"

        fun setCard(context: Context, widgetId: Int, cardId: String) {
            prefs(context).edit().putString(key(widgetId), cardId).apply()
        }

        private val handler = android.os.Handler(android.os.Looper.getMainLooper())
        private var pending: Runnable? = null

        /** 卡片資料變更後呼叫（延遲合併，避免在資料載入中途重入） */
        fun updateAll(context: Context) {
            val app = context.applicationContext
            pending?.let { handler.removeCallbacks(it) }
            val r = Runnable {
                runCatching {
                    val manager = AppWidgetManager.getInstance(app)
                    manager.getAppWidgetIds(ComponentName(app, CardWidget::class.java)).forEach { update(app, manager, it) }
                }
            }
            pending = r
            handler.postDelayed(r, 400)
        }

        fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val v = RemoteViews(context.packageName, R.layout.widget_card)
            val p = Palettes.of(AppSettings.instance(context).theme)
            v.setInt(R.id.cw_bg, "setColorFilter", p.surface.toArgb())
            v.setTextColor(R.id.cw_name, p.text.toArgb())
            v.setTextColor(R.id.cw_number, p.textDim.toArgb())

            val cardId = prefs(context).getString(key(id), null)
            val card = cardId?.let { CardRepository.instance(context).get(it) }
            if (card == null) {
                v.setTextViewText(R.id.cw_name, "會員卡已刪除")
                v.setViewVisibility(R.id.cw_code, View.GONE)
                v.setViewVisibility(R.id.cw_hint, View.VISIBLE)
                v.setTextViewText(R.id.cw_hint, "長按小工具重新選擇")
                manager.updateAppWidget(id, v)
                return
            }
            v.setTextViewText(R.id.cw_name, card.name)
            val bmp = runCatching { Barcodes.encode(card.number, card.format, 600) }.getOrNull()
            if (bmp != null) {
                v.setImageViewBitmap(R.id.cw_code, bmp)
                v.setViewVisibility(R.id.cw_code, View.VISIBLE)
                v.setViewVisibility(R.id.cw_hint, View.GONE)
                v.setTextViewText(R.id.cw_number, card.number)
            } else {
                // 綁定 App 的動態條碼：點一下開啟
                v.setViewVisibility(R.id.cw_code, View.GONE)
                v.setViewVisibility(R.id.cw_hint, View.VISIBLE)
                v.setTextViewText(R.id.cw_hint, if (card.appLabel.isNotBlank()) "點一下開啟 ${card.appLabel}" else "點一下開啟")
                v.setTextViewText(R.id.cw_number, "")
            }
            val pi = PendingIntent.getActivity(
                context,
                5000 + id,
                Shortcuts.openIntent(context, card.id).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.cw_root, pi)
            manager.updateAppWidget(id, v)
        }
    }
}
