package com.dude555afk.xeno.ui.corebrowser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dude555afk.xeno.core.browser.PageSnapshot
import com.dude555afk.xeno.core.browser.WebViewHost
import com.dude555afk.xeno.core.browser.WebViewPool
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val BrowserSheet = Color(0xFF2D2E32)
private val BrowserPill = Color(0xFF4F5052)
private val BrowserTiles = Color(0xFF3D3E42)
private val BrowserTileSelected = Color(0xFF555B68)

private val TrackingParams = setOf(
    "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid",
    "mc_cid", "mc_eid", "igshid", "igsh", "yclid", "twclid", "ttclid",
    "li_fat_id", "_hsenc", "_hsmi", "hsctatracking", "vero_id", "vero_conv",
    "oly_anon_id", "oly_enc_id", "s_cid", "mkt_tok", "ref_src", "ref_url",
    "si", "spm", "srsltid"
)

private fun cleanTrackingUrl(url: String): String = runCatching {
    val uri = Uri.parse(url)
    if (uri.isOpaque || uri.query.isNullOrEmpty()) return url
    val kept = uri.encodedQuery.orEmpty().split('&').filter { part ->
        val name = Uri.decode(part.substringBefore('=')).lowercase()
        name.isNotEmpty() && !name.startsWith("utm_") && name !in TrackingParams
    }
    uri.buildUpon().clearQuery()
        .encodedQuery(kept.joinToString("&").ifEmpty { null })
        .build()
        .toString()
}.getOrDefault(url)

@Composable
fun BrowserScreen(
    pool: WebViewPool,
    tabId: Long,
    tabCount: Int,
    snapshot: PageSnapshot,
    s: Float,
    onOpenTabs: () -> Unit,
    onCloseCurrentTab: () -> Unit,
    onNewSearch: () -> Unit,
    onEditUrl: (String) -> Unit,
    onSwipeTab: (Int) -> Unit,
    isPinned: Boolean,
    onTogglePin: (Boolean) -> Unit,
    onVoiceSearch: () -> Unit = {}
) {
    var actionsVisible by remember { mutableStateOf(false) }
    var findVisible by remember(tabId) { mutableStateOf(false) }
    var findQuery by remember(tabId) { mutableStateOf("") }
    var dockHidden by remember(tabId) { mutableStateOf(false) }
    val density = LocalDensity.current
    var dockHeightPx by remember { mutableFloatStateOf(0f) }
    val dockOffset = remember { Animatable(0f) }

    DisposableEffect(pool, tabId) {
        pool.onScrollDelta = { id, dy ->
            if (id == tabId && !findVisible) {
                val dyDp = with(density) { dy.toDp().value }
                if (dyDp > 12f) dockHidden = true else if (dyDp < -8f) dockHidden = false
            }
        }
        onDispose { pool.onScrollDelta = null }
    }
    LaunchedEffect(dockHidden, dockHeightPx) {
        if (dockHeightPx > 0f) {
            dockOffset.animateTo(if (dockHidden) dockHeightPx else 0f, tween(220, easing = FastOutSlowInEasing))
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
        WebViewHost(
            pool = pool,
            tabId = tabId,
            modifier = Modifier.fillMaxSize()
        )
        if (findVisible) {
            Row(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .background(BrowserSheet, RoundedCornerShape(18.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = findQuery,
                    onValueChange = {
                        findQuery = it
                        if (it.isNotBlank()) pool.find(tabId, it) else pool.clearFind(tabId)
                    },
                    modifier = Modifier.weight(1f),
                    cursorBrush = SolidColor(Color.White),
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    decorationBox = { inner ->
                        Box {
                            if (findQuery.isEmpty()) Text("Find in page", color = Color.LightGray)
                            inner()
                        }
                    }
                )
                IconButton(onClick = { pool.findNext(tabId, false) }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Previous match", tint = Color.White)
                }
                IconButton(onClick = { pool.findNext(tabId, true) }) {
                    Icon(Icons.Rounded.ArrowForward, contentDescription = "Next match", tint = Color.White)
                }
                IconButton(onClick = {
                    pool.clearFind(tabId)
                    findQuery = ""
                    findVisible = false
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close find", tint = Color.White)
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .onSizeChanged { dockHeightPx = it.height.toFloat() }
                .graphicsLayer { translationY = dockOffset.value }
        ) {
            CoreBottomDock(
                s = s,
                browserMode = true,
                tabCount = tabCount,
                onOpenTabs = onOpenTabs,
                onCloseCurrentTab = onCloseCurrentTab,
                onNewSearch = onNewSearch,
                onRightAction = { actionsVisible = true },
                onSwipeTab = onSwipeTab,
                onVoiceSearch = onVoiceSearch
            )
            if (snapshot.loading) LinearProgressIndicator(
                progress = { snapshot.progress.coerceIn(0f, 1f) },
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(3.dp),
                color = Color(0xFF1CC9F6),
                trackColor = Color.Transparent
            )
        }
    }

    ArcSheet(
        visible = actionsVisible,
        s = s,
        onDismiss = { actionsVisible = false }
    ) {
        PageActionSheetContent(
            pool = pool,
            tabId = tabId,
            snapshot = snapshot,
            s = s,
            isPinned = isPinned,
            onTogglePin = onTogglePin,
            onEditUrl = {
                actionsVisible = false
                onEditUrl(snapshot.url)
            },
            onFind = {
                actionsVisible = false
                findVisible = true
            },
            onOpenTabs = {
                actionsVisible = false
                onOpenTabs()
            },
            onNewSearch = {
                actionsVisible = false
                onNewSearch()
            },
            onDismiss = { actionsVisible = false }
        )
    }
}

@Composable
private fun ArcSheet(
    visible: Boolean,
    s: Float,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160))
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(spring(stiffness = 380f, dampingRatio = 0.88f)) { it },
        exit = slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it },
        modifier = Modifier.fillMaxSize()
    ) {
        if (visible) BackHandler(onBack = onDismiss)
        val drag = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val dismiss by rememberUpdatedState(onDismiss)
        val pull = remember {
            object : NestedScrollConnection {
                var scrolled = false
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y >= 0f || drag.value <= 0f) return Offset.Zero
                    val take = maxOf(available.y, -drag.value)
                    scope.launch { drag.snapTo(drag.value + take) }
                    return Offset(0f, take)
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (consumed.y != 0f) scrolled = true
                    if (scrolled || available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                    scope.launch { drag.snapTo(drag.value + available.y) }
                    return Offset(0f, available.y)
                }
                override suspend fun onPreFling(available: Velocity): Velocity {
                    scrolled = false
                    if (drag.value <= 0f) return Velocity.Zero
                    if (drag.value > 180f || available.y > 1800f) dismiss()
                    drag.animateTo(0f, spring(stiffness = 400f, dampingRatio = 0.86f))
                    return available
                }
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                shape = RoundedCornerShape(topStart = (44f * s).dp, topEnd = (44f * s).dp),
                color = BrowserSheet,
                contentColor = Color.White,
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    .nestedScroll(pull)
                    .draggable(
                        rememberDraggableState { delta ->
                            scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
                        },
                        Orientation.Vertical,
                        onDragStopped = { velocity ->
                            if (drag.value > 180f || velocity > 1800f) dismiss()
                            drag.animateTo(0f, spring(stiffness = 400f, dampingRatio = 0.86f))
                        }
                    )
            ) {
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(start = (18f * s).dp, end = (18f * s).dp, top = (22f * s).dp, bottom = (14f * s).dp)
                ) {
                    content()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageActionSheetContent(
    pool: WebViewPool,
    tabId: Long,
    snapshot: PageSnapshot,
    s: Float,
    isPinned: Boolean,
    onTogglePin: (Boolean) -> Unit,
    onEditUrl: () -> Unit,
    onFind: () -> Unit,
    onOpenTabs: () -> Unit,
    onNewSearch: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var zoom by remember(tabId) { mutableIntStateOf(pool.zoomLevel(tabId)) }
    var foldPx by remember { mutableIntStateOf(0) }
    val host = runCatching { Uri.parse(snapshot.url).host }.getOrNull()
        ?.removePrefix("www.") ?: "New tab"

    Column(
        Modifier
            .then(if (foldPx > 0) Modifier.heightIn(max = with(density) { foldPx.toDp() }) else Modifier)
            .verticalScroll(scroll)
    ) {
        // URL pill: back · forward · tappable domain · copy/clean-copy · reload
        Row(
            modifier = Modifier.fillMaxWidth().height((58f * s).dp)
                .background(BrowserPill, RoundedCornerShape((29f * s).dp))
                .padding(horizontal = (7f * s).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { pool.goBack(tabId); onDismiss() }, enabled = snapshot.canGoBack) {
                Icon(
                    Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = if (snapshot.canGoBack) Color.White else Color.White.copy(alpha = 0.35f)
                )
            }
            IconButton(onClick = { pool.goForward(tabId); onDismiss() }, enabled = snapshot.canGoForward) {
                Icon(
                    Icons.Rounded.ArrowForward,
                    contentDescription = "Forward",
                    tint = if (snapshot.canGoForward) Color.White else Color.White.copy(alpha = 0.35f)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height((46f * s).dp)
                    .clip(RoundedCornerShape((18f * s).dp))
                    .clickable(onClick = onEditUrl),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val scheme = Uri.parse(snapshot.url).scheme?.lowercase()
                    if (scheme == "https" || scheme == "http") {
                        Icon(
                            imageVector = if (scheme == "https") Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (scheme == "https") "Secure connection" else "Insecure connection",
                            tint = if (scheme == "https") Color(0xFF1CC9F6) else Color(0xFFFF9F68),
                            modifier = Modifier.size((15f * s).dp)
                        )
                        Spacer(Modifier.width((6f * s).dp))
                    }
                    Text(
                        host,
                        color = Color.White,
                        fontSize = (15f * s).sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size((44f * s).dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = {
                            clipboard.setPrimaryClip(ClipData.newPlainText("Page URL", snapshot.url))
                            Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            clipboard.setPrimaryClip(ClipData.newPlainText("Clean URL", cleanTrackingUrl(snapshot.url)))
                            Toast.makeText(context, "Clean link copied", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy URL", tint = Color.White)
            }
            IconButton(onClick = { pool.reload(tabId); onDismiss() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = Color.White)
            }
        }

        Spacer(Modifier.height((18f * s).dp))

        // Primary connected tile row
        Row(
            modifier = Modifier.fillMaxWidth().height((92f * s).dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ConnectedActionTile(
                index = 0, count = 4, s = s,
                label = if (isPinned) "Pinned" else "Pin",
                selected = isPinned,
                icon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                onClick = { onTogglePin(!isPinned) },
                modifier = Modifier.weight(1f)
            )
            ConnectedActionTile(
                index = 1, count = 4, s = s,
                label = "Find",
                icon = { Icon(Icons.Rounded.FindInPage, contentDescription = null) },
                onClick = onFind,
                modifier = Modifier.weight(1f)
            )
            ConnectedActionTile(
                index = 2, count = 4, s = s,
                label = "Share",
                icon = { Icon(Icons.Rounded.IosShare, contentDescription = null) },
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, snapshot.url)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share page"))
                    onDismiss()
                },
                modifier = Modifier.weight(1f)
            )
            ConnectedActionTile(
                index = 3, count = 4, s = s,
                label = if (snapshot.desktopSite) "Desktop on" else "Desktop",
                selected = snapshot.desktopSite,
                icon = { Icon(Icons.Rounded.DesktopWindows, contentDescription = null) },
                onClick = { pool.setDesktopSite(tabId, !snapshot.desktopSite); onDismiss() },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height((22f * s).dp))

        // Zoom row
        Row(
            modifier = Modifier.fillMaxWidth().height((58f * s).dp).padding(horizontal = (4f * s).dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    "Zoom",
                    color = Color.White,
                    fontSize = (17f * s).sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "$zoom%",
                    color = Color(0xFFE2E3E5),
                    fontSize = (13f * s).sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { zoom = (zoom - 10).coerceAtLeast(50); pool.zoom(tabId, zoom) },
                    enabled = zoom > 50
                ) {
                    Icon(
                        Icons.Rounded.Remove,
                        contentDescription = "Zoom out",
                        tint = if (zoom > 50) Color.White else Color.White.copy(alpha = 0.35f)
                    )
                }
                IconButton(
                    onClick = { zoom = (zoom + 10).coerceAtMost(200); pool.zoom(tabId, zoom) },
                    enabled = zoom < 200
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = "Zoom in",
                        tint = if (zoom < 200) Color.White else Color.White.copy(alpha = 0.35f)
                    )
                }
            }
        }

        // "More" fold handle: sheet opens to this height; tapping or scrolling reveals extra tools.
        val opened = if (scroll.maxValue > 0) scroll.value.toFloat() / scroll.maxValue else 0f
        Row(
            Modifier
                .fillMaxWidth()
                .onPlaced { foldPx = (it.positionInParent().y + it.size.height).roundToInt() }
                .height((46f * s).dp)
                .clip(CircleShape)
                .clickable { scope.launch { scroll.animateScrollTo(if (opened > 0.5f) 0 else scroll.maxValue) } },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                if (opened > 0.5f) "Less" else "More",
                color = Color(0xFFE2E3E5),
                fontSize = (13f * s).sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = Color(0xFFE2E3E5),
                modifier = Modifier.size((20f * s).dp).rotate(180f * opened)
            )
        }

        Spacer(Modifier.height((10f * s).dp))

        // Below-the-fold extra tools
        Row(
            modifier = Modifier.fillMaxWidth().height((74f * s).dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ConnectedActionTile(
                index = 0, count = 4, s = s,
                label = "New tab",
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                onClick = onNewSearch,
                modifier = Modifier.weight(1f)
            )
            ConnectedActionTile(
                index = 1, count = 4, s = s,
                label = "Tabs",
                icon = { Icon(Icons.Rounded.ViewCarousel, contentDescription = null) },
                onClick = onOpenTabs,
                modifier = Modifier.weight(1f)
            )
            ConnectedActionTile(
                index = 2, count = 4, s = s,
                label = "Clean link",
                icon = { Icon(Icons.Rounded.LinkOff, contentDescription = null) },
                onClick = {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Clean URL", cleanTrackingUrl(snapshot.url)))
                    Toast.makeText(context, "Clean link copied", Toast.LENGTH_SHORT).show()
                    onDismiss()
                },
                modifier = Modifier.weight(1f)
            )
            ConnectedActionTile(
                index = 3, count = 4, s = s,
                label = "Reload",
                icon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                onClick = { pool.reload(tabId); onDismiss() },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height((14f * s).dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape((18f * s).dp))
                .background(Color(0xFF393A3F))
                .clickable {
                    pool.setAdBlockEnabled(tabId, !snapshot.adBlockEnabled)
                }
                .padding(horizontal = (14f * s).dp, vertical = (12f * s).dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((10f * s).dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = if (snapshot.adBlockEnabled) Color(0xFF1CC9F6) else Color(0xFF9EA2AB),
                    modifier = Modifier.size((20f * s).dp)
                )
                Column {
                    Text(
                        text = "Ad Shield",
                        color = Color.White,
                        fontSize = (15f * s).sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (snapshot.adBlockEnabled) {
                            "${snapshot.blockedCount} blocked on page"
                        } else {
                            "Paused — tap to enable"
                        },
                        color = Color(0xFFE2E3E5),
                        fontSize = (12f * s).sp
                    )
                }
            }
            Switch(
                checked = snapshot.adBlockEnabled,
                onCheckedChange = { pool.setAdBlockEnabled(tabId, it) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF141820),
                    checkedTrackColor = Color(0xFF1CC9F6),
                    uncheckedThumbColor = Color(0xFFE2E3E5),
                    uncheckedTrackColor = Color(0xFF565961)
                )
            )
        }

        Spacer(Modifier.height((8f * s).dp))
    }
}

@Composable
private fun ConnectedActionTile(
    index: Int,
    count: Int,
    s: Float,
    label: String,
    selected: Boolean = false,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val outer = (16f * s).dp
    val inner by animateDpAsState(
        targetValue = if (pressed) (14f * s).dp else (5f * s).dp,
        animationSpec = spring(stiffness = 420f, dampingRatio = 0.85f),
        label = "tile-corner"
    )
    val first = index == 0
    val last = index == count - 1
    val shape = RoundedCornerShape(
        topStart = if (first) outer else inner,
        bottomStart = if (first) outer else inner,
        topEnd = if (last) outer else inner,
        bottomEnd = if (last) outer else inner
    )
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (selected) BrowserTileSelected else BrowserTiles,
        contentColor = Color.White,
        interactionSource = interaction,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) { icon() }
            Text(
                label,
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 5.dp, start = 4.dp, end = 4.dp)
            )
        }
    }
}
