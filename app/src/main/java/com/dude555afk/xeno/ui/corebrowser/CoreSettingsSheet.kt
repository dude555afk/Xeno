package com.dude555afk.xeno.ui.corebrowser

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import com.dude555afk.xeno.core.browser.BookmarkEntry
import com.dude555afk.xeno.core.browser.CoreSearchEngine
import com.dude555afk.xeno.core.browser.CoreSettings
import com.dude555afk.xeno.core.browser.HistoryEntry

private val SettingsSheet = Color(0xFF2D2E32)
private val SettingsCard = Color(0xFF3D3E42)
private val SettingsAccent = Color(0xFF1CC9F6)
private val SettingsMuted = Color(0xFFB0B3BA)

private enum class SettingsPage(val title: String) { SETTINGS("Settings"), HISTORY("History"), BOOKMARKS("Bookmarks") }

@Composable
fun CoreSettingsSheet(
    visible: Boolean,
    s: Float,
    settings: CoreSettings,
    history: List<HistoryEntry>,
    bookmarks: List<BookmarkEntry>,
    activeUrl: String,
    activeTitle: String,
    onDismiss: () -> Unit,
    onUpdateSettings: (CoreSettings) -> Unit,
    onOpenUrl: (String) -> Unit,
    onRemoveHistory: (HistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    onClearBrowsingData: () -> Unit = {},
    onToggleBookmark: (url: String, title: String) -> Unit
) {
    var page by remember { mutableStateOf(SettingsPage.SETTINGS) }
    var filter by remember { mutableStateOf("") }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * .82f).dp

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f))) {
            Box(Modifier.fillMaxSize().clickable(onClick = onDismiss))
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(SettingsSheet)
                    .navigationBarsPadding()
                    .clickable(enabled = false) {}
                    .padding(horizontal = (20f * s).dp)
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = .25f)))
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(page.title, color = Color.White, fontSize = (21f * s).sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsPage.entries.forEach { item ->
                        val selected = page == item
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(50))
                                .background(if (selected) SettingsCard else Color.Transparent)
                                .clickable { page = item; filter = "" }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(item.title, color = if (selected) SettingsAccent else SettingsMuted, fontSize = (13f * s).sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                when (page) {
                    SettingsPage.SETTINGS -> {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            item {
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SettingsCard).padding(14.dp)) {
                                    Text("Search engine", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (14f * s).sp)
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CoreSearchEngine.entries.forEach { engine ->
                                            val selected = settings.searchEngine == engine
                                            Box(Modifier.clip(RoundedCornerShape(50)).background(if (selected) SettingsAccent else Color(0xFF555B68)).clickable { onUpdateSettings(settings.copy(searchEngine = engine)) }.padding(horizontal = 13.dp, vertical = 9.dp)) {
                                                Text(engine.label, color = if (selected) Color(0xFF142027) else Color.White, fontSize = (12f * s).sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                            }
                            item { SettingSwitch("Restore tabs on launch", settings.restoreSession, s) { onUpdateSettings(settings.copy(restoreSession = it)) } }
                            item { SettingSwitch("Ad Shield by default", settings.adBlockByDefault, s) { onUpdateSettings(settings.copy(adBlockByDefault = it)) } }
                            item { SettingSwitch("Save browsing history", settings.saveHistory, s) { onUpdateSettings(settings.copy(saveHistory = it)) } }
                            item {
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SettingsCard)
                                    .clickable(enabled = history.isNotEmpty(), onClick = onClearHistory).padding(16.dp)) {
                                    Text("Clear history (${history.size})", color = if (history.isEmpty()) SettingsMuted else Color.White, fontSize = (14f * s).sp)
                                }
                            }
                            item {
                                Box(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                        .background(SettingsCard).clickable(onClick = onClearBrowsingData)
                                        .padding(16.dp)
                                ) {
                                    Text(
                                        "Clear cookies, cache & history",
                                        color = Color(0xFFFF7B7B),
                                        fontSize = (14f * s).sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                    SettingsPage.HISTORY -> {
                        BasicTextField(
                            value = filter, onValueChange = { filter = it }, singleLine = true,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0xFF4F5052)).padding(horizontal = 16.dp, vertical = 13.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = (14f * s).sp),
                            decorationBox = { inner -> Box { if (filter.isEmpty()) Text("Search history", color = SettingsMuted, fontSize = (14f * s).sp); inner() } }
                        )
                        val filtered = history.sortedByDescending { it.visitedAt }.filter { it.title.contains(filter, true) || it.url.contains(filter, true) }
                        if (filtered.isEmpty()) EmptyState("No browsing history yet", s)
                        else LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                            items(filtered, key = { "${it.url}-${it.visitedAt}" }) { entry ->
                                EntryRow(entry.title, entry.url, s, { onOpenUrl(entry.url) }, { onRemoveHistory(entry) })
                            }
                        }
                    }
                    SettingsPage.BOOKMARKS -> {
                        val currentSaved = bookmarks.any { it.url == activeUrl }
                        if (activeUrl.startsWith("http")) {
                            Box(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(SettingsCard)
                                .clickable { onToggleBookmark(activeUrl, activeTitle.ifBlank { activeUrl }) }.padding(15.dp)) {
                                Text(if (currentSaved) "Remove current bookmark" else "Bookmark current page", color = Color.White, fontSize = (14f * s).sp)
                            }
                        }
                        if (bookmarks.isEmpty()) EmptyState("No bookmarks yet", s)
                        else LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                            items(bookmarks, key = { it.url }) { entry ->
                                EntryRow(entry.title, entry.url, s, { onOpenUrl(entry.url) }, { onToggleBookmark(entry.url, entry.title) })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, s: Float, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SettingsCard).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = (14f * s).sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked, colors = SwitchDefaults.colors(checkedTrackColor = SettingsAccent))
    }
}

@Composable
private fun EmptyState(label: String, s: Float) {
    Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
        Text(label, color = SettingsMuted, fontSize = (14f * s).sp)
    }
}

@Composable
private fun EntryRow(title: String, url: String, s: Float, onOpen: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).clickable(onClick = onOpen).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title.ifBlank { url }, color = Color.White, fontSize = (14f * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Uri.parse(url).host.orEmpty().removePrefix("www."), color = SettingsMuted, fontSize = (12f * s).sp, maxLines = 1)
        }
        IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = SettingsMuted, modifier = Modifier.size(20.dp)) }
    }
}
