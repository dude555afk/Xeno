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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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

private val TabHeaderTint = Color(0xFF998795)

@Composable
fun TabSwitcherScreen(
    visible: Boolean,
    tabs: List<CoreTab>,
    snapshots: Map<String, ImageBitmap>,
    activeTabId: Long,
    s: Float,
    onSelect: (CoreTab) -> Unit,
    onClose: (CoreTab) -> Unit,
    onUndoClose: () -> Unit,
    onNewSearch: () -> Unit,
    onClearAllTabs: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeIndex = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)),
        pageCount = { tabs.size.coerceAtLeast(1) }
    )
    val headerTab = tabs.getOrNull(pagerState.currentPage)
    var hasClosedTab by remember { mutableStateOf(false) }
    var expandProgress by remember { mutableFloatStateOf(0f) }
    var activeGestureTabId by remember { mutableStateOf<Long?>(null) }
    var skipExitScale by remember { mutableStateOf(false) }

    LaunchedEffect(visible, activeIndex) {
        if (visible) {
            skipExitScale = false
            expandProgress = 0f
            activeGestureTabId = null
            if (tabs.isNotEmpty() && pagerState.currentPage != activeIndex) {
                pagerState.scrollToPage(activeIndex.coerceIn(0, tabs.lastIndex))
            }
        } else {
            hasClosedTab = false
        }
    }

    BackHandler(enabled = visible) { onDismiss() }

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(if (skipExitScale) 110 else 180))
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewportWidth = maxWidth
            val viewportHeight = maxHeight

            AmbientMeshBackdrop(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - expandProgress }
            )

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = (activeGestureTabId == null),
                key = { page -> tabs.getOrNull(page)?.id ?: page },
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
                val tab = tabs.getOrNull(page)
                if (tab != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (activeGestureTabId == tab.id) 10f else 0f),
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
                        .statusBarsPadding()
                        .padding(top = (128f * s).dp)
                        .graphicsLayer { alpha = 1f - expandProgress }
                ) {
                    Icon(
                        Icons.Rounded.Language,
                        contentDescription = null,
                        tint = TabHeaderTint,
                        modifier = Modifier
                            .width((24f * s).dp)
                            .height((24f * s).dp)
                    )
                    Text(
                        header,
                        color = TabHeaderTint,
                        fontSize = (17f * s).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = (9f * s).dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = hasClosedTab && tabs.isNotEmpty(),
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = (105f * s).dp)
            ) {
                TextButton(
                    onClick = {
                        hasClosedTab = false
                        onClearAllTabs()
                    },
                    modifier = Modifier
                        .height((48f * s).dp)
                        .graphicsLayer { alpha = 1f - expandProgress }
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Color.White)
                    Text(
                        "Clear All Tabs",
                        color = Color.White,
                        fontSize = (15f * s).sp,
                        modifier = Modifier.padding(start = (8f * s).dp)
                    )
                }
            }

            CoreBottomDock(
                s = s,
                browserMode = false,
                onOpenTabs = onDismiss,
                onNewSearch = onNewSearch,
                onRightAction = onDismiss,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = 1f - expandProgress }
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

    Box(
        modifier = Modifier
            .size(cardWidth, cardHeight)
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
                    translationY = if (offset.value < 0f) offset.value else 0f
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
                    Column(
                        modifier = Modifier.fillMaxSize().padding((20f * s).dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            domain,
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = (16f * s).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Column {
                            Text(
                                tab.title.ifBlank { "New tab" },
                                color = Color.White,
                                fontSize = (20f * s).sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                tab.url,
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = (12f * s).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = (8f * s).dp)
                            )
                        }
                    }
                }
            }
        }
    }
}