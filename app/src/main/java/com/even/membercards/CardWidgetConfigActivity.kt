package com.even.membercards

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.even.membercards.data.AppSettings
import com.even.membercards.data.CardRepository
import com.even.membercards.ui.AppTheme
import com.even.membercards.ui.CardGlyph
import com.even.membercards.ui.Hud
import com.even.membercards.ui.Palettes
import com.even.membercards.ui.hudBackground

/** 新增單卡小工具時選擇要放哪張卡 */
class CardWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        Hud.palette = Palettes.of(AppSettings.instance(this).theme)
        val repo = CardRepository.instance(applicationContext)
        setContent {
            AppTheme {
                Column(Modifier.fillMaxSize().hudBackground().safeDrawingPadding()) {
                    Text(
                        "選擇要放在桌面的卡片",
                        color = Hud.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(20.dp),
                    )
                    val cards = repo.cards.filter { !it.isInactive }.sortedByDescending { it.useCount }
                    if (cards.isEmpty()) {
                        Text("還沒有會員卡，先到 App 裡新增一張。", color = Hud.TextDim, modifier = Modifier.padding(20.dp))
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(cards, key = { it.id }) { c ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Hud.Surface)
                                    .border(1.dp, Hud.Line, RoundedCornerShape(10.dp))
                                    .clickable {
                                        CardWidget.setCard(this@CardWidgetConfigActivity, widgetId, c.id)
                                        CardWidget.update(this@CardWidgetConfigActivity, AppWidgetManager.getInstance(this@CardWidgetConfigActivity), widgetId)
                                        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                                        finish()
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CardGlyph(c, 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, color = Hud.Text, fontSize = 16.sp)
                                    Text(
                                        if (c.number.isNotBlank()) c.number else c.appLabel.ifBlank { "—" },
                                        color = Hud.TextDim, fontSize = 12.sp, maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
