package com.dude555afk.xeno.ui.corebrowser

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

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
        ArcStarburstLogo(s = s, onTap = onNewSearch)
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

private class LogoBody {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var angle by mutableFloatStateOf(0f)
    var scale by mutableFloatStateOf(1f)
    var vx = 0f
    var vy = 0f
    var spin = 0f
    var loose by mutableStateOf(false)
    @Volatile var ax = 0f
    @Volatile var ay = 0f
}

/**
 * Interactive Arc starburst logo toy: grab anywhere to pivot around your finger,
 * throw it to bounce off screen edges with spin transfer, shake the phone while
 * loose to rattle it around, or double-tap to spring back home. Tapping opens search.
 */
@Composable
fun BoxScope.ArcStarburstLogo(
    s: Float,
    onTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val body = remember { LogoBody() }
    val haptics = remember(view) { ToyHaptics(view) }
    val scope = rememberCoroutineScope()
    val sim = remember { arrayOfNulls<Job>(1) }
    val radius = with(density) { (64f * s).dp.toPx() }
    val grabRadius = with(density) { (88f * s).dp.toPx() }
    val pinRadius = with(density) { (28f * s).dp.toPx() }
    val area = remember { floatArrayOf(0f, 0f) }
    val pendingTap = remember { arrayOfNulls<Job>(1) }
    val lastLogoTap = remember { longArrayOf(0L) }

    fun launchFly() {
        if (area[0] <= 0f || sim[0]?.isActive == true) return
        sim[0] = scope.launch {
            flyLogo(body, haptics, radius, area[0], area[1])
            if (hypot(body.x, body.y) < pinRadius) {
                body.loose = false
                settleLogo(body, haptics)
            }
        }
    }

    fun pinHome() {
        sim[0]?.cancel()
        body.loose = false
        sim[0] = scope.launch { settleLogo(body, haptics) }
    }

    if (body.loose) {
        val ctx = LocalContext.current
        val pxPerMeter = with(density) { 2600.dp.toPx() }
        DisposableEffect(Unit) {
            val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val linear = sm?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            val sensor = linear ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val gravity = FloatArray(3)
            var primed = linear != null
            val listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    val v = e.values
                    if (!primed) {
                        v.copyInto(gravity, 0, 0, 3)
                        primed = true
                        return
                    }
                    if (linear == null) {
                        for (i in 0..2) gravity[i] = gravity[i] * 0.94f + v[i] * 0.06f
                    }
                    var lx = v[0] - gravity[0]
                    var ly = v[1] - gravity[1]
                    val mag = hypot(lx, ly)
                    if (mag < 1.5f) {
                        body.ax = 0f
                        body.ay = 0f
                        return
                    }
                    val k = (mag - 1.5f) / mag
                    lx *= k
                    ly *= k
                    val rot = view.display?.rotation ?: Surface.ROTATION_0
                    val (sx, sUp) = when (rot) {
                        Surface.ROTATION_90 -> ly to -lx
                        Surface.ROTATION_180 -> -lx to -ly
                        Surface.ROTATION_270 -> -ly to lx
                        else -> lx to ly
                    }
                    body.ax = -sx * pxPerMeter
                    body.ay = sUp * pxPerMeter
                    view.post { launchFly() }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            if (sensor != null) sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            onDispose {
                sm?.unregisterListener(listener)
                body.ax = 0f
                body.ay = 0f
            }
        }
    }

    Box(
        Modifier
            .matchParentSize()
            .onSizeChanged {
                area[0] = it.width.toFloat()
                area[1] = it.height.toFloat()
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val centre = Offset(size.width / 2f + body.x, size.height / 2f + body.y)
                    var r = down.position - centre
                    val onLogo = r.getDistance() < grabRadius
                    if (onLogo) {
                        sim[0]?.cancel()
                        pendingTap[0]?.cancel()
                        body.vx = 0f
                        body.vy = 0f
                        body.spin = 0f
                        haptics.grab()
                        scope.launch {
                            animate(
                                body.scale,
                                1.08f,
                                animationSpec = spring(0.5f, Spring.StiffnessMedium)
                            ) { v, _ -> body.scale = v }
                        }
                    }
                    val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                    val angles = ArrayDeque<Pair<Long, Float>>().apply { add(down.uptimeMillis to body.angle) }
                    var moved = false
                    var lastTick = body.angle
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        if (!moved && (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            moved = true
                        }
                        if (!moved || !onLogo) continue
                        ch.consume()
                        body.loose = true
                        val d = ch.positionChange()
                        val inertia = radius * radius * 0.8f
                        val dTheta = (r.x * d.y - r.y * d.x) / (r.getDistanceSquared() + inertia)
                        r = rotateOffset(r, dTheta)
                        body.angle += (dTheta * 180f / PI).toFloat()
                        val c = ch.position - r
                        body.x = c.x - size.width / 2f
                        body.y = c.y - size.height / 2f
                        tracker.addPosition(ch.uptimeMillis, ch.position)
                        angles.addLast(ch.uptimeMillis to body.angle)
                        while (angles.size > 2 && ch.uptimeMillis - angles.first().first > 90) {
                            angles.removeFirst()
                        }
                        if (abs(body.angle - lastTick) >= 45f) {
                            haptics.spinTick(0.35f)
                            lastTick = body.angle
                        }
                    }
                    if (!onLogo) {
                        if (!moved) onTap()
                        return@awaitEachGesture
                    }
                    scope.launch {
                        animate(
                            body.scale,
                            1f,
                            animationSpec = spring(0.45f, Spring.StiffnessMedium)
                        ) { v, _ -> body.scale = v }
                    }
                    if (!moved) {
                        haptics.release(0.2f)
                        if (!body.loose) {
                            onTap()
                            pinHome()
                            return@awaitEachGesture
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastLogoTap[0] < viewConfiguration.doubleTapTimeoutMillis) {
                            lastLogoTap[0] = 0L
                            pinHome()
                        } else {
                            lastLogoTap[0] = now
                            launchFly()
                            pendingTap[0] = scope.launch {
                                delay(viewConfiguration.doubleTapTimeoutMillis)
                                onTap()
                            }
                        }
                        return@awaitEachGesture
                    }
                    val v = tracker.calculateVelocity()
                    val maxV = 9000f
                    body.vx = v.x.coerceIn(-maxV, maxV)
                    body.vy = v.y.coerceIn(-maxV, maxV)
                    val (t0, a0) = angles.first()
                    val (t1, a1) = angles.last()
                    body.spin = if (t1 > t0) ((a1 - a0) / ((t1 - t0) / 1000f)).coerceIn(-2400f, 2400f) else 0f
                    haptics.release((hypot(body.vx, body.vy) / 6000f).coerceIn(0.15f, 0.8f))
                    launchFly()
                }
            }
    )

    Image(
        painter = painterResource(id = R.drawable.arc_search_logo),
        contentDescription = "Arc Search logo",
        contentScale = ContentScale.Fit,
        modifier = modifier
            .align(Alignment.Center)
            .requiredSize((183f * s).dp, (151f * s).dp)
            .graphicsLayer {
                translationX = body.x
                translationY = body.y
                rotationZ = body.angle
                scaleX = body.scale
                scaleY = body.scale
                transformOrigin = TransformOrigin(0.5f, 0.53f)
            }
    )
}

private fun rotateOffset(p: Offset, theta: Float): Offset {
    val c = cos(theta)
    val s = sin(theta)
    return Offset(p.x * c - p.y * s, p.x * s + p.y * c)
}

private suspend fun flyLogo(b: LogoBody, haptics: ToyHaptics, radius: Float, w: Float, h: Float) {
    val maxX = (w / 2f - radius).coerceAtLeast(0f)
    val maxY = (h / 2f - radius).coerceAtLeast(0f)
    val restitution = 0.72f
    val grip = 0.35f
    var last = withFrameNanos { it }
    var resting = 0f
    var lastTick = b.angle
    while (true) {
        val now = withFrameNanos { it }
        val dt = ((now - last) / 1e9f).coerceIn(0f, 1f / 30f)
        last = now
        b.vx = (b.vx + b.ax * dt).coerceIn(-12000f, 12000f)
        b.vy = (b.vy + b.ay * dt).coerceIn(-12000f, 12000f)
        b.x += b.vx * dt
        b.y += b.vy * dt
        b.angle += b.spin * dt
        val drag = exp(-1.1f * dt)
        b.vx *= drag
        b.vy *= drag
        b.spin *= exp(-1.4f * dt)

        val toDeg = (180f / PI).toFloat()
        if (b.x > maxX && b.vx > 0f) {
            b.x = maxX; haptics.bounce(b.vx); b.vx *= -restitution; b.spin += (-b.vy / radius * toDeg - b.spin) * grip
        }
        if (b.x < -maxX && b.vx < 0f) {
            b.x = -maxX; haptics.bounce(b.vx); b.vx *= -restitution; b.spin += (b.vy / radius * toDeg - b.spin) * grip
        }
        if (b.y > maxY && b.vy > 0f) {
            b.y = maxY; haptics.bounce(b.vy); b.vy *= -restitution; b.spin += (b.vx / radius * toDeg - b.spin) * grip
        }
        if (b.y < -maxY && b.vy < 0f) {
            b.y = -maxY; haptics.bounce(b.vy); b.vy *= -restitution; b.spin += (-b.vx / radius * toDeg - b.spin) * grip
        }

        if (abs(b.angle - lastTick) >= 60f) {
            if (abs(b.spin) > 240f) haptics.spinTick((abs(b.spin) / 2400f).coerceIn(0.08f, 0.4f))
            lastTick = b.angle
        }

        val slow = hypot(b.vx, b.vy) < 40f && abs(b.spin) < 30f && b.ax == 0f && b.ay == 0f
        resting = if (slow) resting + dt else 0f
        if (resting > 0.25f) break
    }
}

private suspend fun settleLogo(b: LogoBody, haptics: ToyHaptics) = coroutineScope {
    val spec = spring<Float>(dampingRatio = 0.62f, stiffness = Spring.StiffnessVeryLow)
    val home = floor((b.angle + 180f) / 360f) * 360f
    val far = hypot(b.x, b.y) > 4f || abs(b.angle - home) > 2f
    launch { animate(b.x, 0f, b.vx, spec) { v, vel -> b.x = v; b.vx = vel } }
    launch { animate(b.y, 0f, b.vy, spec) { v, vel -> b.y = v; b.vy = vel } }
    launch { animate(b.angle, home, b.spin, spring(0.55f, Spring.StiffnessVeryLow)) { v, vel -> b.angle = v; b.spin = vel } }
    if (far) launch { delay(650); haptics.release(0.12f) }
}

private class ToyHaptics(private val view: View) {
    private val vibrator: Vibrator? = runCatching {
        val ctx = view.context
        if (Build.VERSION.SDK_INT >= 31) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }.getOrNull()
    private val primitives = Build.VERSION.SDK_INT >= 30 && vibrator?.hasVibrator() == true &&
        vibrator.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        )
    private val thud = primitives && Build.VERSION.SDK_INT >= 31 &&
        vibrator!!.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD)
    private var lastAt = 0L

    private fun play(primitive: Int, scale: Float, fallback: Int, minGapMs: Long = 0) {
        val now = System.currentTimeMillis()
        if (now - lastAt < minGapMs) return
        lastAt = now
        if (primitives && Build.VERSION.SDK_INT >= 30) {
            val effect = VibrationEffect.startComposition().addPrimitive(primitive, scale.coerceIn(0f, 1f)).compose()
            runCatching {
                if (Build.VERSION.SDK_INT >= 33) {
                    vibrator!!.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
                } else {
                    vibrator!!.vibrate(effect)
                }
            }
        } else {
            view.performHapticFeedback(fallback)
        }
    }

    fun grab() = play(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.55f, HapticFeedbackConstants.LONG_PRESS)
    fun release(strength: Float) = play(VibrationEffect.Composition.PRIMITIVE_CLICK, strength, HapticFeedbackConstants.CLOCK_TICK)
    fun spinTick(strength: Float) = play(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, strength, HapticFeedbackConstants.CLOCK_TICK, minGapMs = 35)
    fun bounce(speed: Float) {
        val strength = (abs(speed) / 5000f).coerceIn(0.12f, 1f)
        if (abs(speed) < 120f) return
        play(
            if (thud) VibrationEffect.Composition.PRIMITIVE_THUD else VibrationEffect.Composition.PRIMITIVE_CLICK,
            strength,
            if (strength > 0.5f) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY
        )
    }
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
