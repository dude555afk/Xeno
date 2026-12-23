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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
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

private val ArcBg = Color(0xFF1A1B1F)
private val ArcGroup = Color(0xFF25262B)
private val ArcDivider = Color.White.copy(alpha = 0.06f)
private val ArcText = Color.White
private val ArcMuted = Color(0xFFA4A5A8)
private val ArcToggleOn = Color(0xFF6858FF)
private val ArcToggleOff = Color(0xFF4A4B52)
private val ArcDanger = Color(0xFFFF6B6B)

private enum class SettingsPage(val title: String) {
    MAIN("Settings"),
    ENGINE("Search engine"),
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
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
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
                        imageVector = if (page == SettingsPage.MAIN) Icons.Rounded.Close else Icons.Rounded.ArrowBack,
                        contentDescription = if (page == SettingsPage.MAIN) "Close" else "Back",
                        tint = ArcText
                    )
                }
                Text(
                    text = page.title,
                    color = ArcText,
                    fontSize = (20f * s).sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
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

            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState != SettingsPage.MAIN
                    val enter = slideInHorizontally(tween(200)) { if (forward) it / 6 else -it / 6 } + fadeIn(tween(180))
                    val exit = slideOutHorizontally(tween(160)) { if (forward) -it / 6 else it / 6 } + fadeOut(tween(140))
                    enter togetherWith exit
                },
                label = "settings-subpage",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { currentPage ->
                when (currentPage) {
                    SettingsPage.MAIN -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            SectionLabel("GENERAL")
                            GroupCard {
                                SettingsNavRow(
                                    icon = Icons.Rounded.Search,
                                    title = "Search engine",
                                    trailingText = settings.searchEngine.label,
                                    onClick = { page = SettingsPage.ENGINE }
                                )
                                RowDivider()
                                SettingsToggleRow(
                                    icon = Icons.Rounded.Restore,
                                    title = "Restore tabs on launch",
                                    checked = settings.restoreSession,
                                    onToggle = { onUpdateSettings(settings.copy(restoreSession = it)) }
                                )
                            }

                            Spacer(Modifier.height(22.dp))
                            SectionLabel("LIBRARY")
                            GroupCard {
                                SettingsNavRow(
                                    icon = Icons.Rounded.History,
                                    title = "History",
                                    trailingText = if (history.isEmpty()) null else history.size.toString(),
                                    onClick = { page = SettingsPage.HISTORY }
                                )
                                RowDivider()
                                SettingsNavRow(
                                    icon = Icons.Rounded.Bookmark,
                                    title = "Bookmarks",
                                    trailingText = if (bookmarks.isEmpty()) null else bookmarks.size.toString(),
                                    onClick = { page = SettingsPage.BOOKMARKS }
                                )
                            }

                            Spacer(Modifier.height(22.dp))
                            SectionLabel("PRIVACY & DATA")
                            GroupCard {
                                SettingsToggleRow(
                                    icon = Icons.Rounded.Shield,
                                    title = "Ad Shield by default",
                                    checked = settings.adBlockByDefault,
                                    onToggle = { onUpdateSettings(settings.copy(adBlockByDefault = it)) }
                                )
                                RowDivider()
                                SettingsToggleRow(
                                    icon = Icons.Rounded.Visibility,
                                    title = "Save browsing history",
                                    checked = settings.saveHistory,
                                    onToggle = { onUpdateSettings(settings.copy(saveHistory = it)) }
                                )
                                RowDivider()
                                SettingsActionRow(
                                    icon = Icons.Rounded.DeleteOutline,
                                    title = "Clear cookies, cache & history",
                                    tint = ArcDanger,
                                    onClick = onClearBrowsingData
                                )
                            }
                            Spacer(Modifier.height(28.dp))
                        }
                    }

                    SettingsPage.ENGINE -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            SectionLabel("DEFAULT ENGINE")
                            GroupCard {
                                CoreSearchEngine.entries.forEachIndexed { index, engine ->
                                    val selected = settings.searchEngine == engine
                                    val domain = runCatching { Uri.parse(engine.queryPrefix).host?.removePrefix("www.") }.getOrNull().orEmpty()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onUpdateSettings(settings.copy(searchEngine = engine))
                                                page = SettingsPage.MAIN
                                            }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = engine.label,
                                                color = ArcText,
                                                fontSize = 15.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                            if (domain.isNotEmpty()) {
                                                Text(
                                                    text = domain,
                                                    color = ArcMuted,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = ArcToggleOn,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    if (index < CoreSearchEngine.entries.lastIndex) RowDivider()
                                }
                            }
                        }
                    }

                    SettingsPage.HISTORY -> {
                        val filtered = history
                            .sortedByDescending { it.visitedAt }
                            .filter { it.title.contains(filter, true) || it.url.contains(filter, true) }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 14.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(ArcGroup)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = ArcMuted,
                                    modifier = Modifier.size(18.dp)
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
                                EmptyLibraryState(
                                    icon = Icons.Rounded.History,
                                    label = if (filter.isBlank()) "No browsing history yet" else "No matching history"
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(ArcGroup)
                                ) {
                                    itemsIndexed(
                                        items = filtered,
                                        key = { _, entry -> "${entry.url}-${entry.visitedAt}" }
                                    ) { index, entry ->
                                        LibraryEntryRow(
                                            title = entry.title,
                                            url = entry.url,
                                            onOpen = { onOpenUrl(entry.url) },
                                            onRemove = { onRemoveHistory(entry) }
                                        )
                                        if (index < filtered.lastIndex) RowDivider()
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }

                    SettingsPage.BOOKMARKS -> {
                        val currentSaved = bookmarks.any { it.url == activeUrl }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                        ) {
                            if (activeUrl.startsWith("http")) {
                                GroupCard {
                                    SettingsActionRow(
                                        icon = if (currentSaved) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd,
                                        title = if (currentSaved) "Remove current bookmark" else "Bookmark current page",
                                        tint = if (currentSaved) ArcDanger else ArcText,
                                        onClick = { onToggleBookmark(activeUrl, activeTitle.ifBlank { activeUrl }) }
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                            }

                            if (bookmarks.isEmpty()) {
                                EmptyLibraryState(
                                    icon = Icons.Rounded.Bookmark,
                                    label = "No bookmarks yet"
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(ArcGroup)
                                ) {
                                    itemsIndexed(
                                        items = bookmarks,
                                        key = { _, entry -> entry.url }
                                    ) { index, entry ->
                                        LibraryEntryRow(
                                            title = entry.title,
                                            url = entry.url,
                                            onOpen = { onOpenUrl(entry.url) },
                                            onRemove = { onToggleBookmark(entry.url, entry.title) }
                                        )
                                        if (index < bookmarks.lastIndex) RowDivider()
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = ArcMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 12.dp, bottom = 8.dp)
    )
}

@Composable
private fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ArcGroup),
        content = content
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = ArcDivider,
        thickness = 1.dp,
        modifier = Modifier.padding(start = 52.dp)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = ArcText, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(15.dp))
        Text(
            text = title,
            color = ArcText,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f)
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                color = ArcMuted,
                fontSize = 14.sp,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = ArcMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = ArcText, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(15.dp))
        Text(
            text = title,
            color = ArcText,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f)
        )
        ArcPillToggle(checked = checked)
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(15.dp))
        Text(
            text = title,
            color = tint,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ArcPillToggle(checked: Boolean) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(stiffness = 460f, dampingRatio = 0.78f),
        label = "arc-toggle-thumb"
    )
    Box(
        modifier = Modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(CircleShape)
            .background(if (checked) ArcToggleOn else ArcToggleOff)
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
private fun EmptyLibraryState(icon: ImageVector, label: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ArcMuted.copy(alpha = 0.6f),
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(text = label, color = ArcMuted, fontSize = 15.sp)
        }
    }
}

@Composable
private fun LibraryEntryRow(
    title: String,
    url: String,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title.ifBlank { url },
                color = ArcText,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = runCatching { Uri.parse(url).host.orEmpty().removePrefix("www.") }.getOrDefault(""),
                color = ArcMuted,
                fontSize = 12.sp,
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
