package com.dude555afk.xeno.ui.corebrowser

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dude555afk.xeno.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt

private val DockPlus = Color(0xFF566076)

@Composable
fun AmbientMeshBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(Color(0xFF1A1438))
        val lights = listOf(
            Triple(Offset(size.width * 0.08f, size.height * 0.04f), Color(0xFF1A1438), size.maxDimension * 0.9f),
            Triple(Offset(size.width * 0.50f, size.height * 0.04f), Color(0xFF332034), size.maxDimension * 0.8f),
            Triple(Offset(size.width * 0.96f, size.height * 0.05f), Color(0xFF572F38), size.maxDimension * 0.82f),
            Triple(Offset(size.width * 0.48f, size.height * 1.02f), Color(0xFF38425D), size.maxDimension * 1.0f)
        )
        lights.forEach { (center, color, radius) ->
            drawRect(
                Brush.radialGradient(
                    colors = listOf(color, color.copy(alpha = 0f)),
                    center = center,
                    radius = radius
                )
            )
        }
    }
}

@Composable
fun HomeScreen(
    s: Float,
    hasTabs: Boolean = true,
    tabCount: Int = 0,
    onOpenTabs: () -> Unit,
    onNewSearch: () -> Unit,
    onSettings: () -> Unit,
    onVoiceSearch: () -> Unit = {}
) {
    Box(Modifier.fillMaxSize()) {
        AmbientMeshBackdrop()
        ArcStarburstLogo(s, Modifier.align(Alignment.Center))
        CoreBottomDock(
            s = s,
            browserMode = false,
            hasTabs = hasTabs,
            tabCount = tabCount,
            onOpenTabs = onOpenTabs,
            onNewSearch = onNewSearch,
            onRightAction = onSettings,
            onVoiceSearch = onVoiceSearch,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
fun ArcStarburstLogo(s: Float, modifier: Modifier = Modifier) {
    val rotation = remember { Animatable(0f) }
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragTranslationX by remember { mutableFloatStateOf(0f) }
    var dragTranslationY by remember { mutableFloatStateOf(0f) }
    var dragRotation by remember { mutableFloatStateOf(0f) }
    Image(
        painter = painterResource(id = R.drawable.arc_search_logo),
        contentDescription = "Arc Search logo",
        contentScale = ContentScale.Fit,
        modifier = modifier.size((183f * s).dp, (151f * s).dp)
            .pointerInput(Unit) {
                coroutineScope {
                    val gestureScope = this
                    val tracker = VelocityTracker()
                    var spinJob: Job? = null
                    var returnJob: Job? = null
                    var startAngle = 0f
                    var lastTouchAngle = 0f
                    var accumulatedDragRadians = 0f
                    var tx = 0f
                    var ty = 0f

                    fun finishDrag(omega0Deg: Float) {
                        returnJob?.cancel()
                        returnJob = gestureScope.launch {
                            offsetX.snapTo(dragTranslationX)
                            offsetY.snapTo(dragTranslationY)
                            isDragging = false
                            coroutineScope {
                                launch {
                                    offsetX.animateTo(
                                        0f,
                                        spring(stiffness = 260f, dampingRatio = 0.68f)
                                    )
                                }
                                launch {
                                    offsetY.animateTo(
                                        0f,
                                        spring(stiffness = 260f, dampingRatio = 0.68f)
                                    )
                                }
                            }
                        }

                        spinJob?.cancel()
                        spinJob = gestureScope.launch {
                            rotation.snapTo(dragRotation)
                            isDragging = false

                            val spinStart = rotation.value
                            var elapsedSec = 0f
                            var lastFrame = 0L
                            var lastBoundary = floor(spinStart / 45f).toInt()
                            while (abs(omega0Deg * exp(-1.15f * elapsedSec)) >= 20.05f) {
                                val frame = withFrameNanos { it }
                                if (lastFrame != 0L) {
                                    elapsedSec += (frame - lastFrame) / 1_000_000_000f
                                }
                                lastFrame = frame
                                val angle = spinStart + (omega0Deg / 1.15f) *
                                    (1f - exp(-1.15f * elapsedSec))
                                rotation.snapTo(angle)
                                val boundary = floor(angle / 45f).toInt()
                                val step = if (boundary >= lastBoundary) 1 else -1
                                while (lastBoundary != boundary) {
                                    lastBoundary += step
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }

                            val nearestUpright = (rotation.value / 360f).roundToInt() * 360f
                            rotation.animateTo(
                                nearestUpright,
                                animationSpec = spring(stiffness = 220f, dampingRatio = 0.74f)
                            )
                        }
                    }
                    detectDragGestures(
                        onDragStart = { point ->
                            spinJob?.cancel()
                            spinJob = null
                            returnJob?.cancel()
                            returnJob = null
                            tracker.resetTracking()
                            tracker.addPosition(android.os.SystemClock.uptimeMillis(), point)
                            startAngle = rotation.value
                            dragTranslationX = offsetX.value
                            dragTranslationY = offsetY.value
                            dragRotation = startAngle
                            tx = point.x - (size.width * 0.5f + dragTranslationX)
                            ty = point.y - (size.height * 0.53f + dragTranslationY)
                            lastTouchAngle = atan2(ty, tx)
                            accumulatedDragRadians = 0f
                            isDragging = true
                        },
                        onDrag = { change, dragAmount ->
                            tracker.addPosition(change.uptimeMillis, change.position)
                            dragTranslationX += dragAmount.x
                            dragTranslationY += dragAmount.y
                            tx = change.position.x - (size.width * 0.5f + dragTranslationX)
                            ty = change.position.y - (size.height * 0.53f + dragTranslationY)
                            val touchAngle = atan2(ty, tx)
                            var deltaRadians = touchAngle - lastTouchAngle
                            if (deltaRadians > PI) deltaRadians -= 2f * PI.toFloat()
                            if (deltaRadians < -PI) deltaRadians += 2f * PI.toFloat()
                            accumulatedDragRadians += deltaRadians
                            lastTouchAngle = touchAngle
                            dragRotation = startAngle +
                                accumulatedDragRadians * (180f / PI.toFloat())
                            change.consume()
                        },
                        onDragEnd = {
                            val velocity = tracker.calculateVelocity()
                            val omega0Deg = (((tx * velocity.y) - (ty * velocity.x)) /
                                maxOf(1f, tx * tx + ty * ty)) * (180f / PI.toFloat())
                            finishDrag(omega0Deg)
                        },
                        onDragCancel = { finishDrag(0f) }
                    )
                }
            }
            .graphicsLayer {
                translationX = if (isDragging) dragTranslationX else offsetX.value
                translationY = if (isDragging) dragTranslationY else offsetY.value
                rotationZ = if (isDragging) dragRotation else rotation.value
                transformOrigin = TransformOrigin(0.5f, 0.53f)
            }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoreBottomDock(
    s: Float,
    browserMode: Boolean,
    hasTabs: Boolean = true,
    tabCount: Int = 0,
    onOpenTabs: () -> Unit,
    onCloseCurrentTab: () -> Unit = {},
    onNewSearch: () -> Unit,
    onRightAction: () -> Unit,
    onSwipeTab: (Int) -> Unit = {},
    onVoiceSearch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { (72f * s).dp.toPx() }
    val menuSwipeUpPx = with(density) { (48f * s).dp.toPx() }
    val scrubStepPx = with(density) { (44f * s).dp.toPx() }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var dragDistance by remember { mutableFloatStateOf(0f) }
    val tabsNudge = remember { Animatable(0f) }
    val dockTilt by animateFloatAsState(
        targetValue = if (browserMode) (-dragDistance / swipeThresholdPx * 15f).coerceIn(-15f, 12f) else 0f,
        animationSpec = spring(stiffness = 360f, dampingRatio = 0.90f),
        label = "dock-tab-scrub-tilt"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(if (browserMode) Color(0xFF2D2E32) else Color.Transparent)
            .navigationBarsPadding()
            .height((85f * s).dp)
            .then(
                if (browserMode) {
                    Modifier.pointerInput(swipeThresholdPx, menuSwipeUpPx) {
                        var dx = 0f
                        var dy = 0f
                        detectDragGestures(
                            onDragStart = { dx = 0f; dy = 0f },
                            onDragEnd = {
                                dragDistance = 0f
                                if (dy < -menuSwipeUpPx && abs(dy) > abs(dx)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRightAction()
                                } else if (abs(dx) >= swipeThresholdPx && abs(dx) > abs(dy)) {
                                    onSwipeTab(if (dx < 0f) 1 else -1)
                                }
                            },
                            onDragCancel = {
                                dx = 0f
                                dy = 0f
                                dragDistance = 0f
                            }
                        ) { change, drag ->
                            change.consume()
                            dx += drag.x
                            dy += drag.y
                            if (abs(dx) >= abs(dy)) {
                                dragDistance = dx.coerceIn(-swipeThresholdPx * 1.5f, swipeThresholdPx * 1.5f)
                            }
                        }
                    }
                } else Modifier
            )
    ) {
        if (browserMode || hasTabs) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (53f * s).dp)
                    .size((52f * s).dp)
                    .then(
                        if (browserMode) {
                            Modifier.pointerInput(scrubStepPx) {
                                val maxNudge = 14f * s * density.density
                                var acc = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { acc = 0f },
                                    onDragEnd = {
                                        scope.launch { tabsNudge.animateTo(0f, spring(dampingRatio = 0.5f)) }
                                    },
                                    onDragCancel = {
                                        scope.launch { tabsNudge.animateTo(0f, spring(dampingRatio = 0.5f)) }
                                    }
                                ) { change, dx ->
                                    change.consume()
                                    acc += dx
                                    scope.launch {
                                        tabsNudge.snapTo((tabsNudge.value + dx * 0.35f).coerceIn(-maxNudge, maxNudge))
                                    }
                                    if (abs(acc) >= scrubStepPx) {
                                        onSwipeTab(if (acc < 0f) 1 else -1)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        acc = 0f
                                    }
                                }
                            }
                        } else Modifier
                    )
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = onOpenTabs,
                        onLongClick = {
                            if (browserMode) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onCloseCurrentTab()
                            } else {
                                onOpenTabs()
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (browserMode) {
                    Box(
                        Modifier
                            .size((49f * s).dp, (48f * s).dp)
                            .offset { IntOffset(tabsNudge.value.roundToInt(), 0) }
                    ) {
                        Box(
                            Modifier.align(Alignment.Center).offset(x = (-5f * s).dp, y = (1f * s).dp)
                                .size((31f * s).dp, (42f * s).dp)
                                .graphicsLayer(rotationZ = (-9f + dockTilt).coerceIn(-15f, 12f))
                                .background(Color(0xFF2D2E32), RoundedCornerShape((7f * s).dp))
                                .border(1.5.dp, Color.White, RoundedCornerShape((7f * s).dp))
                        )
                        Box(
                            Modifier.align(Alignment.Center).offset(x = (6f * s).dp, y = (1f * s).dp)
                                .size((31f * s).dp, (42f * s).dp)
                                .graphicsLayer(rotationZ = (8f + dockTilt).coerceIn(-15f, 12f))
                                .background(Color(0xFF2D2E32), RoundedCornerShape((7f * s).dp))
                                .border(1.5.dp, Color.White, RoundedCornerShape((7f * s).dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (tabCount > 0) {
                                Text(
                                    text = if (tabCount > 99) "∞" else tabCount.toString(),
                                    color = Color.White,
                                    style = TextStyle(
                                        fontSize = (12f * s).sp,
                                        fontWeight = FontWeight.Bold,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    )
                                )
                            }
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Archive,
                        contentDescription = "Archive",
                        tint = Color.White,
                        modifier = Modifier.size((25f * s).dp)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size((96f * s).dp, (55f * s).dp)
                .clip(RoundedCornerShape((27.5f * s).dp))
                .background(if (browserMode) Color(0xFF4A4E59) else DockPlus)
                .combinedClickable(
                    onClick = onNewSearch,
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onVoiceSearch()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = "New search",
                tint = Color.White,
                modifier = Modifier.size((28f * s).dp)
            )
        }
        IconButton(
            onClick = onRightAction,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = (-53f * s).dp)
                .size((48f * s).dp)
        ) {
            if (browserMode) {
                Text(
                    "^",
                    color = Color.White,
                    fontSize = (27f * s).sp,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = Color.White,
                    modifier = Modifier.size((26f * s).dp)
                )
            }
        }
    }
}