package com.dude555afk.xeno.ui.corebrowser

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dude555afk.xeno.core.browser.BookmarkEntry
import com.dude555afk.xeno.core.browser.CoreSearchEngine
import com.dude555afk.xeno.core.browser.CoreSettings
import com.dude555afk.xeno.core.browser.HistoryEntry

private val ArcBg = Color(0xFF141418)
private val ArcSurface = Color(0xFF1F2026)
private val ArcText = Color.White
private val ArcMuted = Color(0xFF9C9DA4)
private val ArcToggleOn = Color(0xFF6B5BFF)
private val ArcToggleOffBorder = Color(0xFF7B7C86)
private val ArcToggleOffTrack = Color(0xFF282930)
private val ArcDanger = Color(0xFFFF6B6B)

private enum class SettingsPage(val title: String) {
    MAIN("App Settings"),
    ENGINE("Search Engines"),
    HISTORY("History"),
    BOOKMARKS("Bookmarks")
}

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
    var page by remember { mutableStateOf(SettingsPage.MAIN) }
    var filter by remember { mutableStateOf("") }

    LaunchedEffect(visible) {
        if (!visible) {
            page = SettingsPage.MAIN
            filter = ""
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 8 },
        exit = fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { it / 8 },
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ArcBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(enabled = false) {}
        ) {
            // Dedicated top back-arrow row (matches Arc Search)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (page == SettingsPage.MAIN) onDismiss()
                    else {
                        page = SettingsPage.MAIN
                        filter = ""
                    }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = ArcText
                    )
                }
                Spacer(Modifier.weight(1f))
                if (page == SettingsPage.HISTORY && history.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text(
                            text = "Clear",
                            color = ArcDanger,
                            fontSize = (14f * s).sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Large bold page title directly below back arrow
            Text(
                text = page.title,
                color = ArcText,
                fontSize = (28f * s).sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState != SettingsPage.MAIN
                    val enter = slideInHorizontally(tween(200)) { if (forward) it / 6 else -it / 6 } + fadeIn(tween(160))
                    val exit = slideOutHorizontally(tween(160)) { if (forward) -it / 6 else it / 6 } + fadeOut(tween(130))
                    enter togetherWith exit
                },
                label = "arc-settings-page",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { currentPage ->
                when (currentPage) {
                    SettingsPage.MAIN -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = 32.dp)
                        ) {
                            Spacer(Modifier.height(10.dp))
                            ArcSectionHeader("Defaults")
                            ArcFlatRow(
                                icon = Icons.Outlined.Search,
                                title = "Search Engines",
                                subtitle = settings.searchEngine.label,
                                onClick = { page = SettingsPage.ENGINE }
                            )

                            Spacer(Modifier.height(18.dp))
                            ArcSectionHeader("Storage")
                            ArcFlatRow(
                                icon = Icons.Outlined.History,
                                title = "History",
                                subtitle = if (history.isEmpty()) "No items" else "${history.size} visited",
                                onClick = { page = SettingsPage.HISTORY }
                            )
                            ArcFlatRow(
                                icon = Icons.Outlined.BookmarkBorder,
                                title = "Bookmarks",
                                subtitle = if (bookmarks.isEmpty()) "No items" else "${bookmarks.size} saved",
                                onClick = { page = SettingsPage.BOOKMARKS }
                            )
                            ArcFlatRow(
                                icon = Icons.Outlined.DeleteOutline,
                                title = "Clear Browsing Data",
                                subtitle = "Cookies, cache & history",
                                onClick = onClearBrowsingData
                            )

                            Spacer(Modifier.height(18.dp))
                            ArcSectionHeader("Options")
                            ArcFlatToggleRow(
                                icon = Icons.Outlined.Restore,
                                title = "Restore Tabs on Launch",
                                checked = settings.restoreSession,
                                onToggle = { onUpdateSettings(settings.copy(restoreSession = it)) }
                            )
                            ArcFlatToggleRow(
                                icon = Icons.Outlined.Shield,
                                title = "Ad Shield by Default",
                                checked = settings.adBlockByDefault,
                                onToggle = { onUpdateSettings(settings.copy(adBlockByDefault = it)) }
                            )
                            ArcFlatToggleRow(
                                icon = Icons.Outlined.Visibility,
                                title = "Save Browsing History",
                                checked = settings.saveHistory,
                                onToggle = { onUpdateSettings(settings.copy(saveHistory = it)) }
                            )

                            Spacer(Modifier.height(18.dp))
                            ArcSectionHeader("About")
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = "Xeno Version",
                                    color = ArcText,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Layer 4 Core",
                                    color = ArcMuted,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    SettingsPage.ENGINE -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 8.dp)
                        ) {
                            CoreSearchEngine.entries.forEach { engine ->
                                val selected = settings.searchEngine == engine
                                val domain = runCatching {
                                    Uri.parse(engine.queryPrefix).host?.removePrefix("www.")
                                }.getOrNull().orEmpty()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onUpdateSettings(settings.copy(searchEngine = engine))
                                            page = SettingsPage.MAIN
                                        }
                                        .padding(horizontal = 20.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = engine.label,
                                            color = ArcText,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (domain.isNotEmpty()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = domain,
                                                color = ArcMuted,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = ArcToggleOn,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsPage.HISTORY -> {
                        val filtered = history
                            .sortedByDescending { it.visitedAt }
                            .filter { it.title.contains(filter, true) || it.url.contains(filter, true) }

                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(ArcSurface)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = ArcMuted,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                BasicTextField(
                                    value = filter,
                                    onValueChange = { filter = it },
                                    singleLine = true,
                                    cursorBrush = SolidColor(ArcText),
                                    textStyle = TextStyle(color = ArcText, fontSize = 15.sp),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        Box {
                                            if (filter.isEmpty()) {
                                                Text("Search history", color = ArcMuted, fontSize = 15.sp)
                                            }
                                            inner()
                                        }
                                    }
                                )
                                if (filter.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = ArcMuted,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { filter = "" }
                                    )
                                }
                            }

                            if (filtered.isEmpty()) {
                                ArcEmptyState(
                                    icon = Icons.Outlined.History,
                                    label = if (filter.isBlank()) "No browsing history yet" else "No matching history"
                                )
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    items(
                                        items = filtered,
                                        key = { entry -> "${entry.url}-${entry.visitedAt}" }
                                    ) { entry ->
                                        ArcEntryRow(
                                            title = entry.title,
                                            url = entry.url,
                                            onOpen = { onOpenUrl(entry.url) },
                                            onRemove = { onRemoveHistory(entry) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsPage.BOOKMARKS -> {
                        val currentSaved = bookmarks.any { it.url == activeUrl }
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (activeUrl.startsWith("http")) {
                                ArcFlatRow(
                                    icon = if (currentSaved) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd,
                                    title = if (currentSaved) "Remove Current Bookmark" else "Bookmark Current Page",
                                    subtitle = runCatching { Uri.parse(activeUrl).host?.removePrefix("www.") }.getOrNull(),
                                    onClick = { onToggleBookmark(activeUrl, activeTitle.ifBlank { activeUrl }) }
                                )
                                Spacer(Modifier.height(8.dp))
                            }

                            if (bookmarks.isEmpty()) {
                                ArcEmptyState(
                                    icon = Icons.Outlined.BookmarkBorder,
                                    label = "No bookmarks yet"
                                )
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    items(
                                        items = bookmarks,
                                        key = { entry -> entry.url }
                                    ) { entry ->
                                        ArcEntryRow(
                                            title = entry.title,
                                            url = entry.url,
                                            onOpen = { onOpenUrl(entry.url) },
                                            onRemove = { onToggleBookmark(entry.url, entry.title) }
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
}

@Composable
private fun ArcSectionHeader(text: String) {
    Text(
        text = text,
        color = ArcMuted,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
    )
}

@Composable
private fun ArcFlatRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ArcText,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = ArcText,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = ArcMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ArcFlatToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ArcText,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(18.dp))
        Text(
            text = title,
            color = ArcText,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        ArcSearchToggle(checked = checked)
    }
}

@Composable
private fun ArcSearchToggle(checked: Boolean) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(stiffness = 460f, dampingRatio = 0.78f),
        label = "arc-search-toggle"
    )
    Box(
        modifier = Modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(CircleShape)
            .background(if (checked) ArcToggleOn else ArcToggleOffTrack)
            .then(
                if (checked) Modifier
                else Modifier.border(1.5.dp, ArcToggleOffBorder, CircleShape)
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (checked) Color(0xFF1A1636) else ArcToggleOffBorder)
        )
    }
}

@Composable
private fun ArcEmptyState(icon: ImageVector, label: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ArcMuted.copy(alpha = 0.55f),
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(text = label, color = ArcMuted, fontSize = 15.sp)
        }
    }
}

@Composable
private fun ArcEntryRow(
    title: String,
    url: String,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 20.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title.ifBlank { url },
                color = ArcText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = runCatching { Uri.parse(url).host.orEmpty().removePrefix("www.") }.getOrDefault(""),
                color = ArcMuted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove",
                tint = ArcMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
