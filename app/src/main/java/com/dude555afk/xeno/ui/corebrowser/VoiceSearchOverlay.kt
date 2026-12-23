package com.dude555afk.xeno.ui.corebrowser

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import androidx.compose.ui.util.lerp

private val DomeInnerStops = listOf(
    Color(0xFFC45576),
    Color(0xFF8A477D),
    Color(0xFF543482),
    Color(0xFF261083)
)

private val DomeHaloStops = listOf(
    Color(0xFFDBAED2),
    Color(0xFFC7ACDC),
    Color(0xFF6570E4),
    Color(0xFFA7ABF3)
)

private const val InitialVoicePrompt = "Hi! How can I help?"
private const val VoiceNoMatch = "Didn't catch that. Try again."

@Composable
fun VoiceSearchOverlay(
    s: Float,
    searchEnginePrefix: String = "https://duckduckgo.com/?q=",
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    val currentOnSubmit = rememberUpdatedState(onSubmit)
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var transcription by remember { mutableStateOf(InitialVoicePrompt) }
    var partialText by remember { mutableStateOf("") }
    var rms by remember { mutableFloatStateOf(0f) }
    var listening by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var lastWordCount by remember { mutableIntStateOf(0) }

    fun startListening() {
        transcription = InitialVoicePrompt
        partialText = ""
        lastWordCount = 0
        rms = 0f
        val activeRecognizer = recognizer
        if (activeRecognizer == null) {
            transcription = VoiceNoMatch
            listening = false
            return
        }
        listening = true
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        runCatching { activeRecognizer.startListening(intent) }
            .onFailure {
                listening = false
                transcription = VoiceNoMatch
            }
    }

    fun dismissAndCancel() {
        closing = true
        listening = false
        recognizer?.cancel()
        currentOnDismiss.value.invoke()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!closing) {
            if (granted) startListening() else transcription = "Microphone permission needed"
        }
    }

    DisposableEffect(Unit) {
        val speech = runCatching {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                SpeechRecognizer.createSpeechRecognizer(context)
            } else null
        }.getOrNull()
        recognizer = speech
        speech?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listening = true
            }

            override fun onBeginningOfSpeech() {
                listening = true
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (closing) return
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                rms = lerp(rms, normalized, 0.24f)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                if (closing) return
                listening = false
            }

            override fun onError(error: Int) {
                if (closing) return
                listening = false
                rms = 0f
                transcription = VoiceNoMatch
            }

            override fun onResults(results: Bundle?) {
                if (closing) return
                listening = false
                rms = 0f
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (spoken.isNotBlank()) {
                    closing = true
                    currentOnSubmit.value.invoke(resolveSearchTarget(spoken, searchEnginePrefix))
                } else {
                    transcription = VoiceNoMatch
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (closing) return
                val value = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (value.isNotBlank()) {
                    partialText = value
                    transcription = value
                    val wordCount = value.split(Regex("\\s+")).size
                    repeat((wordCount - lastWordCount).coerceAtLeast(0).coerceAtMost(5)) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    lastWordCount = maxOf(lastWordCount, wordCount)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        onDispose {
            closing = true
            listening = false
            runCatching { speech?.cancel() }
            runCatching { speech?.destroy() }
            recognizer = null
        }
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startListening()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BackHandler(enabled = true) { dismissAndCancel() }

    val entryScale = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        entryScale.animateTo(1f, spring(stiffness = 320f, dampingRatio = 0.67f))
    }
    val scrimAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { scrimAlpha.animateTo(1f, tween(220)) }
    val motion = rememberInfiniteTransition(label = "voice-dome-motion")
    val huePosition by motion.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing))
    )
    val orbit by motion.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(tween(4800, easing = LinearEasing))
    )
    val faceTilt by motion.animateFloat(
        initialValue = -4.5f,
        targetValue = 4.5f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse)
    )
    val blinkScale by motion.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 3200
                1f at 0
                1f at 1520
                0.08f at 1600
                1f at 1680
                1f at 3200
            }
        )
    )
    val stopIndex = floor(huePosition).toInt().coerceIn(0, 3)
    val stopFraction = huePosition - floor(huePosition)
    val nextIndex = (stopIndex + 1) % 4
    val innerColor = androidx.compose.ui.graphics.lerp(
        DomeInnerStops[stopIndex], DomeInnerStops[nextIndex], stopFraction
    )
    val haloColor = androidx.compose.ui.graphics.lerp(
        DomeHaloStops[stopIndex], DomeHaloStops[nextIndex], stopFraction
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenHeight = maxHeight
        val faceHeight = (73f * s).dp
        val faceWidth = (70f * s).dp

        Box(
            Modifier.fillMaxSize()
                .alpha(scrimAlpha.value)
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0x8C161326), Color(0x99352025)),
                        start = Offset.Zero,
                        end = Offset(with(density) { maxWidth.toPx() }, with(density) { maxHeight.toPx() })
                    )
                )
                .clickable(onClick = ::dismissAndCancel)
        )

        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val scale = entryScale.value
            val source = Offset(w * 0.5f, h * 0.9555f)
            val outerBase = Offset(w * 0.5002f, h * 0.9301f)
            val innerBase = Offset(w * 0.5056f, h * 0.9658f)
            val outerCenter = Offset(
                lerp(source.x, outerBase.x, scale) +
                    (8f * s).dp.toPx() * sin(2f * orbit),
                lerp(source.y, outerBase.y, scale) +
                    (6f * s).dp.toPx() * cos(4f * orbit) -
                    (14f * s).dp.toPx() * rms
            )
            val innerCenter = Offset(
                lerp(source.x, innerBase.x, scale),
                lerp(source.y, innerBase.y, scale)
            )
            val outerRadius = w * 0.6041f * scale + (36f * s).dp.toPx() * rms
            val innerRadius = w * 0.6394f * scale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(haloColor.copy(alpha = 0.96f), haloColor.copy(alpha = 0.84f)),
                    center = outerCenter,
                    radius = outerRadius.coerceAtLeast(1f)
                ),
                radius = outerRadius.coerceAtLeast(0f),
                center = outerCenter
            )
            drawCircle(
                color = innerColor,
                radius = innerRadius.coerceAtLeast(0f),
                center = innerCenter
            )
        }

        Canvas(
            Modifier.offset(
                x = (maxWidth - faceWidth) / 2f,
                y = screenHeight * 0.726f - faceHeight / 2f
            ).size(faceWidth, faceHeight)
                .graphicsLayerCompat(faceTilt)
        ) {
            val white = Color.White.copy(alpha = 0.68f)
            val eyeWidth = (14f * s).dp.toPx()
            val eyeHeight = (38f * s).dp.toPx()
            val eyeTop = size.height * 0.12f
            val leftEye = Offset(size.width * 0.18f, eyeTop)
            val rightEye = Offset(size.width * 0.82f - eyeWidth, eyeTop)
            withTransform({
                scale(1f, blinkScale, Offset(leftEye.x + eyeWidth / 2f, eyeTop + eyeHeight / 2f))
            }) {
                drawRoundRect(
                    white,
                    topLeft = leftEye,
                    size = androidx.compose.ui.geometry.Size(eyeWidth, eyeHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(eyeWidth / 2f)
                )
            }
            withTransform({
                scale(1f, blinkScale, Offset(rightEye.x + eyeWidth / 2f, eyeTop + eyeHeight / 2f))
            }) {
                drawRoundRect(
                    white,
                    topLeft = rightEye,
                    size = androidx.compose.ui.geometry.Size(eyeWidth, eyeHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(eyeWidth / 2f)
                )
            }
            val smile = Path().apply {
                moveTo(size.width * 0.26f, size.height * 0.70f)
                quadraticTo(size.width * 0.50f, size.height * 1.02f, size.width * 0.74f, size.height * 0.70f)
            }
            drawPath(smile, white, style = Stroke(width = (3f * s).dp.toPx()))
        }

        Text(
            text = transcription,
            modifier = Modifier.offset(y = screenHeight * 0.857f - (26f * s).dp)
                .size(width = (390f * s).dp, height = (52f * s).dp)
                .align(Alignment.TopCenter),
            color = Color.White.copy(alpha = 0.90f),
            fontSize = 19.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Box(
            modifier = Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .size((97f * s).dp, (54f * s).dp)
                .clip(RoundedCornerShape((27f * s).dp))
                .background(Color.White.copy(alpha = 0.18f))
                .clickable {
                    if (closing) return@clickable
                    if (partialText.isNotBlank()) {
                        recognizer?.stopListening()
                        closing = true
                        currentOnSubmit.value.invoke(resolveSearchTarget(partialText, searchEnginePrefix))
                    } else if (!listening) {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        ) startListening() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size((17f * s).dp, (24f * s).dp)) {
                val stroke = (2f * s).dp.toPx()
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(size.width * 0.32f, 0f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.36f, size.height * 0.66f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.18f),
                    style = Stroke(width = stroke)
                )
                drawArc(
                    Color.White,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.12f, size.height * 0.25f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.62f),
                    style = Stroke(width = stroke)
                )
                drawLine(
                    Color.White,
                    Offset(size.width * 0.5f, size.height * 0.86f),
                    Offset(size.width * 0.5f, size.height),
                    strokeWidth = stroke
                )
                drawLine(
                    Color.White,
                    Offset(size.width * 0.27f, size.height - stroke / 2f),
                    Offset(size.width * 0.73f, size.height - stroke / 2f),
                    strokeWidth = stroke
                )
            }
        }
    }
}

private fun Modifier.graphicsLayerCompat(rotation: Float): Modifier =
    this.then(Modifier.graphicsLayer { rotationZ = rotation })
