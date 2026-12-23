package com.dude555afk.xeno.ui.corebrowser

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.textclassifier.TextClassifier
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dude555afk.xeno.core.browser.BookmarkEntry
import com.dude555afk.xeno.core.browser.CoreTab
import com.dude555afk.xeno.core.browser.HistoryEntry
import kotlinx.coroutines.delay

private val SheetColor = Color(0xFF2D2E32)
private val SearchPillColor = Color(0xFF4F5052)
private val PinCardColor = Color(0xFF3D3E42)

private val KnownDomains = listOf(
    "google.com", "youtube.com", "github.com", "reddit.com", "wikipedia.org",
    "duckduckgo.com", "x.com", "amazon.com", "instagram.com", "netflix.com",
    "stackoverflow.com", "linkedin.com", "news.ycombinator.com"
)

private fun hostOfUrl(url: String): String? = runCatching {
    Uri.parse(url).host?.lowercase()?.removePrefix("www.")?.takeIf { it.contains('.') }
}.getOrNull()

private fun completeHost(typed: String, tabHosts: List<String>): String? {
    if (typed.length < 2 || typed.any { it == ' ' || it == '/' || it == '?' }) return null
    val bare = typed.lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.")
    if (bare.isEmpty() || bare.contains(':')) return null
    val hit = tabHosts.firstOrNull { it.length > bare.length && it.startsWith(bare) }
        ?: KnownDomains.firstOrNull { it.length > bare.length && it.startsWith(bare) }
        ?: return null
    return typed + hit.substring(bare.length)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchBottomSheet(
    visible: Boolean,
    s: Float,
    searchEnginePrefix: String = "https://duckduckgo.com/?q=",
    initialQuery: String = "",
    peekingTab: CoreTab?,
    peekingSnapshot: ImageBitmap?,
    recentTabs: List<CoreTab>,
    history: List<HistoryEntry> = emptyList(),
    bookmarks: List<BookmarkEntry> = emptyList(),
    pinnedTabs: List<CoreTab> = emptyList(),
    onDismiss: () -> Unit,
    onVoiceSearch: () -> Unit,
    onSelectRecent: (CoreTab) -> Unit,
    onUnpinTab: (CoreTab) -> Unit = {},
    onSubmit: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var query by remember { mutableStateOf(TextFieldValue("")) }
    var completing by remember { mutableStateOf(false) }
    var clipboardHint by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val backdropInteractionSource = remember { MutableInteractionSource() }
    val filteredRecentTabs = recentTabs.filter { it.url.isNotBlank() }.reversed()
    val tabHosts = remember(recentTabs, pinnedTabs, history, bookmarks) {
        (pinnedTabs.map { it.url } + recentTabs.map { it.url } + history.map { it.url } + bookmarks.map { it.url })
            .mapNotNull { hostOfUrl(it) }.distinct()
    }
    val typedText = if (completing) {
        query.text.substring(0, query.selection.min.coerceIn(0, query.text.length))
    } else {
        query.text
    }

    fun readClipboardUrl(): String? = runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = cm?.primaryClip?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
        text.takeIf { it.isNotEmpty() && it.length < 2000 && !it.contains(' ') && it.contains('.') }
    }.getOrNull()

    LaunchedEffect(visible, initialQuery) {
        if (visible) {
            completing = false
            query = TextFieldValue(initialQuery, TextRange(0, initialQuery.length))
            clipboardHint = if (Build.VERSION.SDK_INT >= 31) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val desc = runCatching { cm?.primaryClipDescription }.getOrNull()
                val isLink = desc != null &&
                    desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) &&
                    desc.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE &&
                    runCatching { desc.getConfidenceScore(TextClassifier.TYPE_URL) }.getOrDefault(0f) >= 0.5f
                if (isLink) "" else null
            } else {
                readClipboardUrl()
            }
            delay(40)
            focusRequester.requestFocus()
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    DisposableEffect(Unit) {
        onDispose { keyboard?.hide() }
    }

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(200))
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = backdropInteractionSource,
                        indication = null
                    ) {
                        keyboard?.hide()
                        onDismiss()
                    }
            ) {
                AmbientMeshBackdrop(Modifier.fillMaxSize())

                if (peekingTab != null) {
                    val domain = runCatching { Uri.parse(peekingTab.url).host }
                        .getOrNull()?.removePrefix("www.")
                        ?.takeIf { it.isNotBlank() } ?: "New tab"

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = (128f * s).dp)
                            .width((294f * s).dp)
                    ) {
                        Icon(
                            Icons.Rounded.Language,
                            contentDescription = null,
                            tint = Color(0xFF998795),
                            modifier = Modifier
                                .width((20f * s).dp)
                                .height((20f * s).dp)
                        )
                        Text(
                            text = domain,
                            color = Color(0xFF998795),
                            fontSize = (17f * s).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = (8f * s).dp)
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = (225f * s).dp)
                            .width((294f * s).dp)
                            .height((554f * s).dp)
                            .animateEnterExit(
                                enter = scaleIn(
                                    initialScale = 1.25f,
                                    animationSpec = spring(stiffness = 360f, dampingRatio = 0.88f)
                                ),
                                exit = fadeOut(tween(150))
                            ),
                        shape = RoundedCornerShape((15f * s).dp),
                        color = Color(0xFF202126),
                        border = BorderStroke(1.5.dp, Color(0xFF3E3F43))
                    ) {
                        if (peekingSnapshot != null) {
                            Image(
                                bitmap = peekingSnapshot,
                                contentDescription = peekingTab.title,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize().padding((20f * s).dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    domain,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = (16f * s).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    peekingTab.title.ifBlank { "New tab" },
                                    color = Color.White,
                                    fontSize = (20f * s).sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = (300f * s).dp)
                    .animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = tween(240, easing = FastOutSlowInEasing)
                        ) { it },
                        exit = slideOutVertically(
                            animationSpec = tween(200, easing = FastOutSlowInEasing)
                        ) { it }
                    ),
                color = SheetColor,
                contentColor = Color.White,
                shape = RoundedCornerShape(
                    topStart = (44f * s).dp,
                    topEnd = (44f * s).dp
                )
            ) {
                Column(Modifier.fillMaxSize().imePadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = (22f * s).dp,
                                end = (22f * s).dp,
                                top = (22f * s).dp
                            )
                            .height((68f * s).dp)
                            .background(
                                SearchPillColor,
                                RoundedCornerShape((34f * s).dp)
                            )
                            .padding(horizontal = (18f * s).dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((8f * s).dp)
                    ) {
                        BasicTextField(
                            value = query,
                            onValueChange = { nv ->
                                val before = typedText
                                val grew = nv.text.length > before.length &&
                                    nv.text.startsWith(before) &&
                                    nv.selection.collapsed &&
                                    nv.selection.end == nv.text.length
                                completing = false
                                query = nv
                                if (grew && nv.composition == null) {
                                    completeHost(nv.text, tabHosts)?.let { full ->
                                        query = TextFieldValue(full, TextRange(nv.text.length, full.length))
                                        completing = true
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).focusRequester(focusRequester),
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = (17f * s).sp
                            ),
                            cursorBrush = SolidColor(Color(0xFF4E66F8)),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                capitalization = KeyboardCapitalization.None,
                                imeAction = ImeAction.Search,
                                autoCorrectEnabled = false
                            ),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    val value = query.text.trim()
                                    if (value.isNotEmpty()) {
                                        keyboard?.hide()
                                        onSubmit(resolveSearchTarget(value, searchEnginePrefix))
                                    }
                                }
                            ),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (query.text.isEmpty()) {
                                        Text(
                                            "Search...",
                                            color = Color.White.copy(alpha = 0.62f),
                                            fontSize = (17f * s).sp,
                                            modifier = Modifier.padding(start = (6f * s).dp)
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )

                        if (query.text.isNotEmpty()) {
                            IconButton(onClick = { completing = false; query = TextFieldValue("") }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = Color.White
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    keyboard?.hide()
                                    onVoiceSearch()
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Mic,
                                    contentDescription = "Voice search",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    if (typedText.isBlank()) {
                        if (clipboardHint != null) {
                            Spacer(Modifier.height((12f * s).dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = (22f * s).dp)
                                    .clip(RoundedCornerShape((18f * s).dp))
                                    .background(PinCardColor)
                                    .clickable {
                                        val resolved = clipboardHint?.takeIf { it.isNotEmpty() } ?: readClipboardUrl()
                                        if (resolved != null) {
                                            keyboard?.hide()
                                            onSubmit(resolveSearchTarget(resolved, searchEnginePrefix))
                                        } else {
                                            clipboardHint = null
                                        }
                                    }
                                    .padding(horizontal = (14f * s).dp, vertical = (12f * s).dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.ContentPaste,
                                    contentDescription = null,
                                    tint = Color(0xFF1CC9F6),
                                    modifier = Modifier.size((20f * s).dp)
                                )
                                Column(Modifier.padding(start = (12f * s).dp).weight(1f)) {
                                    Text(
                                        "Open copied link",
                                        color = Color.White,
                                        fontSize = (14f * s).sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    clipboardHint?.takeIf { it.isNotEmpty() }?.let { url ->
                                        Text(
                                            url,
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = (12f * s).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (pinnedTabs.isNotEmpty()) {
                            Text(
                                "Pinned",
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = (13f * s).sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(
                                    start = (28f * s).dp,
                                    top = (16f * s).dp,
                                    bottom = (8f * s).dp
                                )
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = (22f * s).dp),
                                horizontalArrangement = Arrangement.spacedBy((10f * s).dp)
                            ) {
                                items(pinnedTabs, key = { "pin-${it.id}" }) { pin ->
                                    val pinHost = hostOfUrl(pin.url) ?: pin.url
                                    Surface(
                                        shape = RoundedCornerShape((18f * s).dp),
                                        color = PinCardColor,
                                        modifier = Modifier
                                            .size(width = (128f * s).dp, height = (76f * s).dp)
                                            .clip(RoundedCornerShape((18f * s).dp))
                                            .combinedClickable(
                                                onClick = {
                                                    keyboard?.hide()
                                                    onSelectRecent(pin)
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onUnpinTab(pin)
                                                }
                                            )
                                    ) {
                                        Column(
                                            Modifier.fillMaxSize().padding((12f * s).dp),
                                            verticalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Rounded.PushPin,
                                                    contentDescription = null,
                                                    tint = Color(0xFF1CC9F6),
                                                    modifier = Modifier.size((14f * s).dp)
                                                )
                                                Spacer(Modifier.width((6f * s).dp))
                                                Text(
                                                    pinHost,
                                                    color = Color.White.copy(alpha = 0.72f),
                                                    fontSize = (11f * s).sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                pin.title.ifBlank { pinHost },
                                                color = Color.White,
                                                fontSize = (13f * s).sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (filteredRecentTabs.isEmpty() && pinnedTabs.isEmpty()) {
                            Text(
                                "Your recent pages will appear here",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = (14f * s).sp,
                                modifier = Modifier.padding(
                                    horizontal = (28f * s).dp,
                                    vertical = (24f * s).dp
                                )
                            )
                        } else if (filteredRecentTabs.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = (22f * s).dp, vertical = (8f * s).dp)
                            ) {
                                items(filteredRecentTabs, key = { it.id }) { tab ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((64f * s).dp)
                                            .clickable {
                                                keyboard?.hide()
                                                onSelectRecent(tab)
                                            }
                                            .padding(horizontal = (8f * s).dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size((40f * s).dp)
                                                .background(Color(0xFF414247), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.Language,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.84f)
                                            )
                                        }
                                        Text(
                                            text = tab.title.ifBlank { "New tab" },
                                            color = Color.White,
                                            fontSize = (16f * s).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(start = (14f * s).dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val matchingTabs = recentTabs.filter {
                            it.url.isNotBlank() && (
                                it.title.contains(typedText, ignoreCase = true) ||
                                    it.url.contains(typedText, ignoreCase = true)
                                )
                        }.take(3)
                        val savedSuggestions = buildList {
                            val seenUrls = mutableSetOf<String>()
                            bookmarks.forEach { entry ->
                                if (entry.url.isNotBlank() && seenUrls.add(entry.url) &&
                                    (entry.title.contains(typedText, true) || entry.url.contains(typedText, true)))
                                    add(Triple(entry.url, entry.title, true))
                            }
                            history.forEach { entry ->
                                if (entry.url.isNotBlank() && seenUrls.add(entry.url) &&
                                    (entry.title.contains(typedText, true) || entry.url.contains(typedText, true)))
                                    add(Triple(entry.url, entry.title, false))
                            }
                        }.take(4)
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = (22f * s).dp, vertical = (8f * s).dp)
                        ) {
                            item(key = "submit-query") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((64f * s).dp)
                                        .clickable {
                                            keyboard?.hide()
                                            onSubmit(resolveSearchTarget(query.text, searchEnginePrefix))
                                        }
                                        .padding(horizontal = (8f * s).dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.82f)
                                    )
                                    Text(
                                        text = query.text,
                                        color = Color.White,
                                        fontSize = (16f * s).sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = (14f * s).dp)
                                    )
                                }
                            }
                            items(matchingTabs, key = { "match-${it.id}" }) { tab ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((60f * s).dp)
                                        .clickable {
                                            keyboard?.hide()
                                            onSelectRecent(tab)
                                        }
                                        .padding(horizontal = (8f * s).dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Language,
                                        contentDescription = null,
                                        tint = Color(0xFF1CC9F6)
                                    )
                                    Column(Modifier.padding(start = (14f * s).dp)) {
                                        Text(
                                            text = tab.title.ifBlank { "New tab" },
                                            color = Color.White,
                                            fontSize = (15f * s).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Switch to tab · ${hostOfUrl(tab.url) ?: tab.url}",
                                            color = Color.White.copy(alpha = 0.55f),
                                            fontSize = (12f * s).sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            items(savedSuggestions, key = { "saved-${it.first}" }) { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().height((60f * s).dp)
                                        .clickable { keyboard?.hide(); onSubmit(item.first) }
                                        .padding(horizontal = (8f * s).dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (item.third) Icons.Rounded.Bookmark else Icons.Rounded.History,
                                        contentDescription = if (item.third) "Bookmark" else "History",
                                        tint = if (item.third) Color(0xFF1CC9F6) else Color.White.copy(alpha = 0.72f)
                                    )
                                    Column(Modifier.padding(start = (14f * s).dp)) {
                                        Text(item.second.ifBlank { item.first }, color = Color.White,
                                            fontSize = (15f * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(item.first, color = Color.White.copy(alpha = 0.55f),
                                            fontSize = (12f * s).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

fun resolveSearchTarget(input: String, searchEnginePrefix: String = "https://duckduckgo.com/?q="): String {
    val text = input.trim()
    if (text.isEmpty()) return ""
    val candidate = if (text.startsWith("http://", true) || text.startsWith("https://", true)) {
        text
    } else {
        "https://" + text
    }
    val uri = runCatching { Uri.parse(candidate) }.getOrNull()
    val host = uri?.host
    val looksLikeUrl = !text.contains(' ') &&
        uri?.scheme?.lowercase() in listOf("http", "https") &&
        !host.isNullOrBlank() &&
        (host.contains('.') || host == "localhost" || host.startsWith("192.168.") || host.startsWith("10."))
    return if (looksLikeUrl) candidate else {
        searchEnginePrefix + Uri.encode(text)
    }
}
