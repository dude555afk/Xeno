package com.dude555afk.xeno.ui.corebrowser

import android.net.Uri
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dude555afk.xeno.core.browser.CoreTab
import kotlinx.coroutines.delay

private val SheetColor = Color(0xFF2D2E32)
private val SearchPillColor = Color(0xFF4F5052)

@Composable
fun SearchBottomSheet(
    visible: Boolean,
    s: Float,
    initialQuery: String = "",
    peekingTab: CoreTab?,
    peekingSnapshot: ImageBitmap?,
    recentTabs: List<CoreTab>,
    onDismiss: () -> Unit,
    onVoiceSearch: () -> Unit,
    onSelectRecent: (CoreTab) -> Unit,
    onSubmit: (String) -> Unit
) {
    var query by remember { mutableStateOf(TextFieldValue("")) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val backdropInteractionSource = remember { MutableInteractionSource() }
    val filteredRecentTabs = recentTabs.filter { it.url.isNotBlank() }.reversed()

    LaunchedEffect(visible, initialQuery) {
        if (visible) {
            query = TextFieldValue(initialQuery, TextRange(0, initialQuery.length))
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
                            onValueChange = { query = it },
                            modifier = Modifier.weight(1f).focusRequester(focusRequester),
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = (17f * s).sp
                            ),
                            cursorBrush = SolidColor(Color(0xFF4E66F8)),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                imeAction = ImeAction.Search
                            ),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    val value = query.text.trim()
                                    if (value.isNotEmpty()) {
                                        keyboard?.hide()
                                        onSubmit(resolveSearchTarget(value))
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
                            IconButton(onClick = { query = TextFieldValue("") }) {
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

                    if (query.text.isBlank() && filteredRecentTabs.isEmpty()) {
                        Text(
                            "Your recent pages will appear here",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = (14f * s).sp,
                            modifier = Modifier.padding(
                                horizontal = (28f * s).dp,
                                vertical = (24f * s).dp
                            )
                        )
                    } else if (query.text.isBlank()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = (22f * s).dp)
                        ) {
                            items(filteredRecentTabs, key = { it.id }) { tab ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((68f * s).dp)
                                        .clickable {
                                            keyboard?.hide()
                                            onSelectRecent(tab)
                                        }
                                        .padding(horizontal = (8f * s).dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width((42f * s).dp)
                                            .height((42f * s).dp)
                                            .background(
                                                Color(0xFF414247),
                                                CircleShape
                                            ),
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
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((68f * s).dp)
                                .clickable {
                                    keyboard?.hide()
                                    onSubmit(resolveSearchTarget(query.text))
                                }
                                .padding(horizontal = (30f * s).dp),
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
                                modifier = Modifier.padding(start = (16f * s).dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

fun resolveSearchTarget(input: String): String {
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
        "https://duckduckgo.com/?q=" + Uri.encode(text)
    }
}