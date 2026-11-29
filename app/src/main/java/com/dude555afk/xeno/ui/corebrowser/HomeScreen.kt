package com.dude555afk.xeno.ui.corebrowser

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.dude555afk.xeno.R
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import androidx.compose.runtime.withFrameNanos
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight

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
    onOpenTabs: () -> Unit,
    onNewSearch: () -> Unit,
    onSettings: () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        AmbientMeshBackdrop()
        ArcStarburstLogo(s, Modifier.align(Alignment.Center))
        CoreBottomDock(
            s = s,
            browserMode = false,
            hasTabs = hasTabs,
            onOpenTabs = onOpenTabs,
            onNewSearch = onNewSearch,
            onRightAction = onSettings,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
fun ArcStarburstLogo(s: Float, modifier: Modifier = Modifier) {
    val rotation = remember { Animatable(0f) }
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var spinJob by remember { mutableStateOf<Job?>(null) }
    Image(
        painter = painterResource(id = R.drawable.arc_search_logo),
        contentDescription = "Arc Search logo",
        contentScale = ContentScale.Fit,
        modifier = modifier.size((183f * s).dp, (151f * s).dp)
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                val pointerWidth = size.width.toFloat()
                val pointerHeight = size.height.toFloat()
                coroutineScope {
                    var activeSpinJob: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = VelocityTracker()
                        var dragging = false
                        var completed = false
                        var lastPosition = down.position
                        var startAngle = rotation.value
                        var lastTouchAngle = 0f
                        var accumulatedDragRadians = 0f
                        var tx = 0f
                        var ty = 0f

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val current = change.position

                            if (!dragging &&
                                (current - down.position).getDistance() > touchSlop
                            ) {
                                dragging = true
                                activeSpinJob?.cancel()
                                activeSpinJob = null
                                tracker.resetTracking()
                                tracker.addPosition(down.uptimeMillis, down.position)
                                startAngle = rotation.value
                                val downX = down.position.x - pointerWidth * 0.5f
                                val downY = down.position.y - pointerHeight * 0.53f
                                lastTouchAngle = atan2(downY, downX)
                            }

                            if (dragging) {
                                val dragDelta = current - lastPosition
                                offsetX.snapTo(offsetX.value + dragDelta.x)
                                offsetY.snapTo(offsetY.value + dragDelta.y)
                                tracker.addPosition(change.uptimeMillis, current)

                                tx = current.x - pointerWidth * 0.5f
                                ty = current.y - pointerHeight * 0.53f
                                val touchAngle = atan2(ty, tx)
                                var deltaRadians = touchAngle - lastTouchAngle
                                if (deltaRadians > PI) deltaRadians -= 2f * PI.toFloat()
                                if (deltaRadians < -PI) deltaRadians += 2f * PI.toFloat()
                                accumulatedDragRadians += deltaRadians
                                lastTouchAngle = touchAngle
                                val deltaDegrees = accumulatedDragRadians * (180f / PI.toFloat())
                                rotation.snapTo(startAngle + deltaDegrees)
                                change.consume()
                            }

                            lastPosition = current
                            if (!change.pressed) {
                                completed = true
                                break
                            }
                        }

                        if (dragging) {
                            val omega0Deg = if (completed) {
                                val velocity = tracker.calculateVelocity()
                                (((tx * velocity.y) - (ty * velocity.x)) /
                                    maxOf(1f, tx * tx + ty * ty)) * (180f / PI.toFloat())
                            } else {
                                0f
                            }
                            activeSpinJob = launch {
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

                                // Always finish upright, including low-velocity drags.
                                rotation.animateTo(
                                    (rotation.value / 360f).roundToInt() * 360f,
                                    animationSpec = spring(stiffness = 220f, dampingRatio = 0.74f)
                                )
                            }
                        }
                    }
                }
            }
            .graphicsLayer {
                translationX = offsetX.value
                translationY = offsetY.value
                rotationZ = rotation.value
                transformOrigin = TransformOrigin(0.5f, 0.53f)
            }
    )
}

@Composable
fun CoreBottomDock(
    s: Float,
    browserMode: Boolean,
    hasTabs: Boolean = true,
    onOpenTabs: () -> Unit,
    onNewSearch: () -> Unit,
    onRightAction: () -> Unit,
    onSwipeTab: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { (72f * s).dp.toPx() }
    var dragDistance by remember { mutableFloatStateOf(0f) }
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
            .then(if (browserMode) Modifier.pointerInput(swipeThresholdPx) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragDistance = (dragDistance + amount).coerceIn(-swipeThresholdPx * 1.5f, swipeThresholdPx * 1.5f)
                    },
                    onDragEnd = {
                        val distance = dragDistance
                        dragDistance = 0f
                        if (abs(distance) >= swipeThresholdPx) onSwipeTab(if (distance < 0f) 1 else -1)
                    },
                    onDragCancel = { dragDistance = 0f }
                )
            } else Modifier)
    ) {
        if (browserMode || hasTabs) IconButton(
            onClick = onOpenTabs,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = (53f * s).dp)
                .size((48f * s).dp)
        ) {
            if (browserMode) {
                Box(Modifier.size((49f * s).dp, (48f * s).dp)) {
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
                            .border(1.5.dp, Color.White, RoundedCornerShape((7f * s).dp))
                    )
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
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size((96f * s).dp, (55f * s).dp)
                .background(
                    if (browserMode) Color(0xFF4A4E59) else DockPlus,
                    RoundedCornerShape((27.5f * s).dp)
                )
                .clickable(onClick = onNewSearch),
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
                androidx.compose.material3.Text(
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
