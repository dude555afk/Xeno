package com.dude555afk.xeno.ui.corebrowser

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.dude555afk.xeno.core.browser.CoreTab
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.absoluteValue

private val TabHeaderTint = Color(0xFF998795)

@Composable
fun TabSwitcherScreen(
    visible: Boolean,
    tabs: List<CoreTab>,
    snapshots: Map<String, ImageBitmap>,
    activeTabId: Long,
    s: Float,
    onRequestSnapshot: (String) -> Unit = {},
    onSelect: (CoreTab) -> Unit,
    onClose: (CoreTab) -> Unit,
    onUndoClose: () -> Unit,
    onNewSearch: () -> Unit,
    onClearAllTabs: () -> Unit,
    onDismiss: () -> Unit
) {
    var gridMode by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    val needle = filterQuery.trim()
    val displayedTabs = if (!searching || needle.isEmpty()) tabs else tabs.filter {
        it.title.contains(needle, ignoreCase = true) || it.url.contains(needle, ignoreCase = true)
    }

    val activeIndex = displayedTabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, (displayedTabs.size - 1).coerceAtLeast(0)),
        pageCount = { displayedTabs.size.coerceAtLeast(1) }
    )
    val headerTab = displayedTabs.getOrNull(pagerState.currentPage)
    var hasClosedTab by remember { mutableStateOf(false) }
    var expandProgress by remember { mutableFloatStateOf(0f) }
    var activeGestureTabId by remember { mutableStateOf<Long?>(null) }
    var skipExitScale by remember { mutableStateOf(false) }

    LaunchedEffect(visible, activeIndex) {
        if (visible) {
            skipExitScale = false
            expandProgress = 0f
            activeGestureTabId = null
            if (displayedTabs.isNotEmpty() && pagerState.currentPage != activeIndex) {
                pagerState.scrollToPage(activeIndex.coerceIn(0, displayedTabs.lastIndex))
            }
        } else {
            hasClosedTab = false
            searching = false
            filterQuery = ""
        }
    }

    BackHandler(enabled = visible) {
        if (searching) {
            searching = false
            filterQuery = ""
        } else {
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(if (skipExitScale) 110 else 180))
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewportWidth = maxWidth
            val viewportHeight = maxHeight

            AmbientMeshBackdrop(Modifier.fillMaxSize())

            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // Top bar: tab search toggle + domain header (carousel)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = (16f * s).dp, vertical = (10f * s).dp)
                        .graphicsLayer { alpha = 1f - expandProgress },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (tabs.size == 1) "1 Tab" else "${tabs.size} Tabs",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = (15f * s).sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = (6f * s).dp)
                    )
                    IconButton(onClick = {
                        searching = !searching
                        if (!searching) filterQuery = ""
                    }) {
                        Icon(
                            if (searching) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = if (searching) "Stop searching tabs" else "Search tabs",
                            tint = Color.White
                        )
                    }
                }

                if (searching) {
                    val focusRequester = remember { FocusRequester() }
                    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = (16f * s).dp)
                            .padding(bottom = (8f * s).dp)
                            .height((48f * s).dp)
                            .background(Color(0xFF2D2E32), CircleShape)
                            .padding(horizontal = (16f * s).dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.6f))
                        Spacer(Modifier.width((10f * s).dp))
                        BasicTextField(
                            value = filterQuery,
                            onValueChange = { filterQuery = it },
                            singleLine = true,
                            cursorBrush = SolidColor(Color(0xFF1CC9F6)),
                            textStyle = TextStyle(color = Color.White, fontSize = (15f * s).sp),
                            modifier = Modifier.weight(1f).focusRequester(focusRequester),
                            decorationBox = { inner ->
                                Box {
                                    if (filterQuery.isEmpty()) {
                                        Text("Search open tabs", color = Color.White.copy(alpha = 0.5f), fontSize = (15f * s).sp)
                                    }
                                    inner()
                                }
                            }
                        )
                    }
                }

                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (displayedTabs.isEmpty()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (searching && needle.isNotEmpty()) "No tab matches" else "No open tabs",
                                color = Color.White,
                                fontSize = (18f * s).sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                if (searching && needle.isNotEmpty()) "Try a word from its title or URL" else "Tap + to start browsing",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = (14f * s).sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    } else if (gridMode || searching) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive((156f * s).dp),
                            contentPadding = PaddingValues(horizontal = (16f * s).dp, vertical = (12f * s).dp),
                            horizontalArrangement = Arrangement.spacedBy((12f * s).dp),
                            verticalArrangement = Arrangement.spacedBy((14f * s).dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedTabs, key = { it.id }) { tab ->
                                LaunchedEffect(tab.id) { onRequestSnapshot(tab.id.toString()) }
                                GridTabCard(
                                    tab = tab,
                                    s = s,
                                    isActive = tab.id == activeTabId,
                                    snapshot = snapshots[tab.id.toString()],
                                    onSelect = { onSelect(tab) },
                                    onClose = {
                                        hasClosedTab = true
                                        onClose(tab)
                                    }
                                )
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize()) {
                            HorizontalPager(
                                state = pagerState,
                                userScrollEnabled = (activeGestureTabId == null),
                                key = { page -> displayedTabs.getOrNull(page)?.id ?: page },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .animateEnterExit(
                                        enter = scaleIn(
                                            initialScale = 1.28f,
                                            animationSpec = spring(stiffness = 360f, dampingRatio = 0.88f)
                                        ) + fadeIn(tween(180)),
                                        exit = if (skipExitScale) {
                                            fadeOut(tween(110))
                                        } else {
                                            scaleOut(
                                                targetScale = 1.28f,
                                                animationSpec = tween(180, easing = FastOutSlowInEasing)
                                            ) + fadeOut(tween(160))
                                        }
                                    ),
                                pageSize = PageSize.Fixed((294f * s).dp),
                                pageSpacing = (20f * s).dp,
                                contentPadding = PaddingValues(horizontal = (84f * s).dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) { page ->
                                val tab = displayedTabs.getOrNull(page)
                                if (tab != null) {
                                    LaunchedEffect(tab.id) { onRequestSnapshot(tab.id.toString()) }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(if (activeGestureTabId == tab.id) 10f else 0f)
                                            .graphicsLayer {
                                                if (expandProgress == 0f && activeGestureTabId != tab.id) {
                                                    val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                                        .absoluteValue.coerceIn(0f, 1f)
                                                    val scale = 1f - 0.08f * offset
                                                    scaleX = scale
                                                    scaleY = scale
                                                    alpha = 1f - 0.35f * offset
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        TabPreviewCard(
                                            tab = tab,
                                            s = s,
                                            snapshot = snapshots[tab.id.toString()],
                                            viewportWidth = viewportWidth,
                                            viewportHeight = viewportHeight,
                                            onSelect = {
                                                skipExitScale = false
                                                onSelect(tab)
                                            },
                                            onExpandComplete = {
                                                skipExitScale = true
                                                onSelect(tab)
                                            },
                                            onClose = {
                                                hasClosedTab = true
                                                onClose(tab)
                                            },
                                            onExpandProgress = { expandProgress = it },
                                            onGestureActive = { active ->
                                                activeGestureTabId = if (active) tab.id else null
                                            }
                                        )
                                    }
                                }
                            }

                            if (headerTab != null) {
                                val header = runCatching { Uri.parse(headerTab.url).host }
                                    .getOrNull()?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: "New tab"
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = (56f * s).dp)
                                        .graphicsLayer { alpha = 1f - expandProgress }
                                ) {
                                    Icon(
                                        Icons.Rounded.Language,
                                        contentDescription = null,
                                        tint = TabHeaderTint,
                                        modifier = Modifier.size((22f * s).dp)
                                    )
                                    Text(
                                        header,
                                        color = TabHeaderTint,
                                        fontSize = (17f * s).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = (8f * s).dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom bar: Grid/Carousel toggle · New Tab (+) · Clear All
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((85f * s).dp)
                        .padding(horizontal = (24f * s).dp)
                        .graphicsLayer { alpha = 1f - expandProgress },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { gridMode = !gridMode }, modifier = Modifier.size((48f * s).dp)) {
                        Icon(
                            if (gridMode) Icons.Rounded.ViewCarousel else Icons.Rounded.GridView,
                            contentDescription = if (gridMode) "Card view" else "Grid view",
                            tint = Color.White,
                            modifier = Modifier.size((26f * s).dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size((96f * s).dp, (55f * s).dp)
                            .clip(RoundedCornerShape((27.5f * s).dp))
                            .background(Color(0xFF566076))
                            .clickable(onClick = onNewSearch),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "New tab",
                            tint = Color.White,
                            modifier = Modifier.size((28f * s).dp)
                        )
                    }
                    if (hasClosedTab && tabs.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                hasClosedTab = false
                                onClearAllTabs()
                            }
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Color.White)
                            Text("Clear", color = Color.White, fontSize = (14f * s).sp, modifier = Modifier.padding(start = 4.dp))
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text("Done", color = Color.White, fontSize = (15f * s).sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridTabCard(
    tab: CoreTab,
    s: Float,
    isActive: Boolean,
    snapshot: ImageBitmap?,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val domain = runCatching { Uri.parse(tab.url).host }
        .getOrNull()?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: "New tab"
    Column {
        Row(
            Modifier.fillMaxWidth().padding(bottom = (4f * s).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                tab.title.ifBlank { domain },
                color = Color.White.copy(alpha = 0.88f),
                fontSize = (12f * s).sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose, modifier = Modifier.size((28f * s).dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close tab", tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(16.dp))
            }
        }
        Surface(
            onClick = onSelect,
            shape = RoundedCornerShape((18f * s).dp),
            color = Color(0xFF202126),
            border = BorderStroke(if (isActive) 2.dp else 1.dp, if (isActive) Color(0xFF1CC9F6) else Color(0xFF3F3F43)),
            modifier = Modifier.fillMaxWidth().aspectRatio(0.72f)
        ) {
            if (snapshot != null) {
                Image(
                    bitmap = snapshot,
                    contentDescription = tab.title,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                DomainLetterFallback(domain, s, compact = true)
            }
        }
    }
}

@Composable
private fun DomainLetterFallback(domain: String, s: Float, compact: Boolean = false) {
    val letter = domain.firstOrNull()?.uppercase() ?: "•"
    Box(Modifier.fillMaxSize().background(Color(0xFF202126)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(if (compact) (44f * s).dp else (72f * s).dp)
                    .clip(CircleShape)
                    .background(Color(0xFF332D4D)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    letter,
                    color = Color.White,
                    fontSize = (if (compact) 20f else 30f * s).sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height((10f * s).dp))
            Text(
                domain,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = (13f * s).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
private fun TabPreviewCard(
    tab: CoreTab,
    s: Float,
    snapshot: ImageBitmap?,
    viewportWidth: Dp,
    viewportHeight: Dp,
    onSelect: () -> Unit,
    onExpandComplete: () -> Unit,
    onClose: () -> Unit,
    onExpandProgress: (Float) -> Unit,
    onGestureActive: (Boolean) -> Unit
) {
    val offset = remember(tab.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val closeThresholdPx = with(density) { (120f * s).dp.toPx() }
    val expandThresholdPx = with(density) { 180.dp.toPx() }
    val expandProgress = (offset.value / expandThresholdPx).coerceIn(0f, 1f)
    val fadeDistancePx = with(density) { (520f * s).dp.toPx() }
    val maxSwipePx = with(density) { (700f * s).dp.toPx() }
    val cardWidth = (294f * s).dp
    val cardHeight = (554f * s).dp
    val domain = runCatching { Uri.parse(tab.url).host }
        .getOrNull()?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: "New tab"

    val currentW = lerp(cardWidth, viewportWidth, expandProgress)
    val currentH = lerp(cardHeight, viewportHeight, expandProgress)
    val viewportHeightPx = with(density) { viewportHeight.toPx() }
    var cardCenterY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .size(cardWidth, cardHeight)
            .onGloballyPositioned { coords ->
                cardCenterY = coords.positionInRoot().y + coords.size.height / 2f
            }
            .zIndex(if (expandProgress > 0f) 10f else 0f),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onSelect,
            modifier = Modifier
                .then(
                    if (offset.value >= 0f) {
                        Modifier.requiredSize(currentW, currentH)
                    } else {
                        Modifier.size(cardWidth, cardHeight)
                    }
                )
                .graphicsLayer {
                    translationY = when {
                        offset.value < 0f -> offset.value
                        expandProgress > 0f && cardCenterY > 0f -> (viewportHeightPx / 2f - cardCenterY) * expandProgress
                        else -> 0f
                    }
                    alpha = if (offset.value < 0f) {
                        (1f - abs(offset.value) / fadeDistancePx).coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                }
                .pointerInput(tab.id) {
                    detectVerticalDragGestures(
                        onDragStart = { onGestureActive(true) },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offset.snapTo(
                                    (offset.value + dragAmount).coerceIn(-maxSwipePx, expandThresholdPx)
                                )
                                onExpandProgress((offset.value / expandThresholdPx).coerceIn(0f, 1f))
                            }
                        },
                        onDragEnd = {
                            if (offset.value < -closeThresholdPx) {
                                scope.launch {
                                    offset.animateTo(-maxSwipePx, tween(140))
                                    onGestureActive(false)
                                    onClose()
                                }
                            } else if ((offset.value / expandThresholdPx).coerceIn(0f, 1f) > 0.35f) {
                                scope.launch {
                                    offset.animateTo(
                                        expandThresholdPx,
                                        tween(160, easing = FastOutSlowInEasing)
                                    ) {
                                        onExpandProgress((value / expandThresholdPx).coerceIn(0f, 1f))
                                    }
                                    onGestureActive(false)
                                    onExpandComplete()
                                }
                            } else {
                                scope.launch {
                                    offset.animateTo(
                                        0f,
                                        animationSpec = spring(stiffness = 380f, dampingRatio = 0.86f)
                                    ) {
                                        onExpandProgress((value / expandThresholdPx).coerceIn(0f, 1f))
                                    }
                                    onExpandProgress(0f)
                                    onGestureActive(false)
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                offset.animateTo(
                                    0f,
                                    animationSpec = spring(stiffness = 380f, dampingRatio = 0.86f)
                                ) {
                                    onExpandProgress((value / expandThresholdPx).coerceIn(0f, 1f))
                                }
                                onExpandProgress(0f)
                                onGestureActive(false)
                            }
                        }
                    )
                },
            shape = RoundedCornerShape((15f * s * (1f - expandProgress)).dp),
            color = Color(0xFF202126),
            border = BorderStroke(
                1.5.dp,
                Color(0xFF3F3F43).copy(alpha = 1f - expandProgress)
            )
        ) {
            Box(Modifier.fillMaxSize().background(Color(0xFF202126))) {
                if (snapshot != null) {
                    Image(
                        bitmap = snapshot,
                        contentDescription = tab.title,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    DomainLetterFallback(domain, s)
                }
            }
        }
    }
}
