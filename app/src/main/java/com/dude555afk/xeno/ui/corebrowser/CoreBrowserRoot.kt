package com.dude555afk.xeno.ui.corebrowser

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dude555afk.xeno.core.browser.CoreTab
import com.dude555afk.xeno.core.browser.PageSnapshot
import com.dude555afk.xeno.core.browser.WebViewPool
import kotlinx.coroutines.launch

private enum class CoreScreen { HOME, BROWSER, TABS }
private data class ClosedTab(val tab: CoreTab, val index: Int)

@Composable
fun CoreBrowserRoot(initialUrl: String? = null) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val s = configuration.screenWidthDp / 462f
    val pool = remember { WebViewPool(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    SideEffect { pool.updateActivityContext(context) }

    val tabs = remember { mutableStateListOf<CoreTab>() }
    var nextId by remember { mutableLongStateOf(1L) }
    var activeTabId by remember { mutableLongStateOf(0L) }
    var screen by remember {
        mutableStateOf(if (initialUrl.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER)
    }
    var lastClosed by remember { mutableStateOf<ClosedTab?>(null) }
    var voiceVisible by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchCreatesNewTab by remember { mutableStateOf(false) }
    var searchInitialQuery by remember { mutableStateOf("") }
    var searchOriginTab by remember { mutableStateOf<CoreTab?>(null) }

    val snapshots by pool.snapshots.collectAsState()
    val tabSnapshots by pool.tabSnapshots.collectAsState()
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    val snapshot = snapshots[activeTabId] ?: PageSnapshot(
        url = activeTab?.url.orEmpty(),
        title = activeTab?.title.orEmpty()
    )

    LaunchedEffect(activeTabId, snapshot.url, snapshot.title) {
        val index = tabs.indexOfFirst { it.id == activeTabId }
        if (index >= 0 && snapshot.url.isNotBlank()) {
            val current = tabs[index]
            val nextTitle = snapshot.title.ifBlank { current.title }
            if (current.url != snapshot.url || current.title != nextTitle) {
                tabs[index] = current.copy(url = snapshot.url, title = nextTitle)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { pool.destroyAll() }
    }

    fun openTabSwitcher() {
        if (tabs.isEmpty()) return
        pool.captureSnapshot(activeTabId.toString())
        screen = CoreScreen.TABS
    }

    fun selectAdjacentTab(direction: Int) {
        if (direction == 0 || tabs.size < 2) return
        pool.captureSnapshot(activeTabId.toString())
        val index = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
        val next = (index + direction.compareTo(0)).coerceIn(0, tabs.lastIndex)
        if (next != index) {
            activeTabId = tabs[next].id
            screen = if (tabs[next].url.isBlank()) CoreScreen.HOME else CoreScreen.BROWSER
        }
    }

    fun undoClose() {
        val closed = lastClosed ?: return
        if (tabs.none { it.id == closed.tab.id }) {
            tabs.add(closed.index.coerceIn(0, tabs.size), closed.tab)
            if (closed.tab.url.isNotBlank()) pool.navigate(closed.tab.id, closed.tab.url)
            activeTabId = closed.tab.id
            screen = if (closed.tab.url.isBlank()) CoreScreen.HOME else CoreScreen.TABS
        }
        lastClosed = null
    }

    fun closeTab(tab: CoreTab, returnToSwitcher: Boolean = true) {
        val index = tabs.indexOfFirst { it.id == tab.id }
        if (index < 0) return
        lastClosed = ClosedTab(tab, index)
        pool.destroy(tab.id)
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            activeTabId = 0L
            screen = CoreScreen.HOME
        } else {
            if (activeTabId == tab.id) {
                activeTabId = tabs[index.coerceAtMost(tabs.lastIndex)].id
            }
            screen = if (returnToSwitcher) CoreScreen.TABS else CoreScreen.BROWSER
        }
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Tab closed",
                actionLabel = "Undo",
                withDismissAction = true
            )
            if (result == SnackbarResult.ActionPerformed) undoClose()
        }
    }

    fun submitSearch(target: String, forceNewTab: Boolean) {
        if (target.isBlank()) return
        if (forceNewTab || tabs.isEmpty() || activeTabId == 0L) {
            val tab = CoreTab(id = nextId++)
            tabs.add(tab)
            activeTabId = tab.id
        }
        val currentIndex = tabs.indexOfFirst { it.id == activeTabId }
        if (currentIndex >= 0) {
            val uri = Uri.parse(target)
            tabs[currentIndex] = tabs[currentIndex].copy(
                url = target,
                title = uri.host?.removePrefix("www.") ?: "Loading..."
            )
        }
        pool.navigate(activeTabId, target)
        screen = CoreScreen.BROWSER
    }

    LaunchedEffect(initialUrl) {
        if (!initialUrl.isNullOrBlank()) {
            submitSearch(resolveSearchTarget(initialUrl), forceNewTab = true)
        }
    }

    BackHandler(enabled = screen != CoreScreen.HOME || searchVisible) {
        if (searchVisible) {
            searchVisible = false
            searchCreatesNewTab = false
            searchInitialQuery = ""
            searchOriginTab = null
        } else {
            when (screen) {
                CoreScreen.TABS -> {
                    screen = if (activeTab?.url.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER
                }
                CoreScreen.BROWSER -> {
                    if (snapshot.canGoBack) pool.goBack(activeTabId) else screen = CoreScreen.HOME
                }
                CoreScreen.HOME -> Unit
            }
        }
    }

    fun openSearchFromHome() {
        searchCreatesNewTab = true
        searchInitialQuery = ""
        searchOriginTab = null
        searchVisible = true
    }

    fun openSearchFromBrowser() {
        pool.captureSnapshot(activeTabId.toString())
        searchCreatesNewTab = true
        searchInitialQuery = ""
        searchOriginTab = activeTab
        searchVisible = true
    }

    fun editCurrentUrl(url: String) {
        pool.captureSnapshot(activeTabId.toString())
        searchCreatesNewTab = false
        searchInitialQuery = url
        searchOriginTab = activeTab
        searchVisible = true
    }

    fun openSearchFromTabs() {
        searchCreatesNewTab = true
        searchInitialQuery = ""
        searchOriginTab = null
        searchVisible = true
    }

    Box(Modifier.fillMaxSize()) {
        Crossfade(
            targetState = if (tabs.isEmpty() || screen == CoreScreen.HOME) "home" else "browser",
            animationSpec = tween(220),
            label = "core-base-screen"
        ) { baseScreen ->
            if (baseScreen == "home") {
                HomeScreen(
                    s = s,
                    hasTabs = tabs.isNotEmpty(),
                    tabCount = tabs.size,
                    onOpenTabs = ::openTabSwitcher,
                    onNewSearch = ::openSearchFromHome,
                    onVoiceSearch = { voiceVisible = true },
                    onSettings = {
                        Toast.makeText(
                            context,
                            "Core browser settings are coming in the next layer.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            } else {
                BrowserScreen(
                    pool = pool,
                    tabId = activeTabId,
                    tabCount = tabs.size,
                    snapshot = snapshot,
                    s = s,
                    onOpenTabs = ::openTabSwitcher,
                    onCloseCurrentTab = { activeTab?.let { closeTab(it, returnToSwitcher = false) } },
                    onNewSearch = ::openSearchFromBrowser,
                    onEditUrl = ::editCurrentUrl,
                    onVoiceSearch = { voiceVisible = true },
                    isPinned = activeTab?.pinned ?: false,
                    onSwipeTab = ::selectAdjacentTab,
                    onTogglePin = { pinned ->
                        val index = tabs.indexOfFirst { it.id == activeTabId }
                        if (index >= 0) tabs[index] = tabs[index].copy(pinned = pinned)
                    }
                )
            }
        }

        TabSwitcherScreen(
            visible = screen == CoreScreen.TABS,
            tabs = tabs.toList(),
            snapshots = tabSnapshots,
            activeTabId = activeTabId,
            s = s,
            onRequestSnapshot = { pool.ensureSnapshotLoaded(it) },
            onSelect = { selected ->
                if (selected.url.isNotBlank() && !pool.contains(selected.id)) {
                    pool.navigate(selected.id, selected.url)
                }
                activeTabId = selected.id
                screen = if (selected.url.isBlank()) CoreScreen.HOME else CoreScreen.BROWSER
            },
            onClose = { closeTab(it, returnToSwitcher = true) },
            onUndoClose = ::undoClose,
            onNewSearch = ::openSearchFromTabs,
            onClearAllTabs = {
                tabs.toList().forEach { pool.destroy(it.id) }
                tabs.clear()
                activeTabId = 0L
                lastClosed = null
                searchVisible = false
                searchCreatesNewTab = false
                searchInitialQuery = ""
                searchOriginTab = null
                screen = CoreScreen.HOME
            },
            onDismiss = {
                screen = if (activeTab?.url.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER
            }
        )

        SearchBottomSheet(
            visible = searchVisible,
            s = s,
            initialQuery = searchInitialQuery,
            peekingTab = searchOriginTab,
            peekingSnapshot = searchOriginTab?.let { tabSnapshots[it.id.toString()] },
            recentTabs = tabs.filter { it.id != searchOriginTab?.id },
            pinnedTabs = tabs.filter { it.pinned && it.url.isNotBlank() },
            onDismiss = {
                searchVisible = false
                searchCreatesNewTab = false
                searchInitialQuery = ""
                searchOriginTab = null
            },
            onVoiceSearch = { voiceVisible = true },
            onSelectRecent = { tab ->
                if (tab.url.isNotBlank() && !pool.contains(tab.id)) {
                    pool.navigate(tab.id, tab.url)
                }
                activeTabId = tab.id
                searchVisible = false
                searchCreatesNewTab = false
                searchInitialQuery = ""
                searchOriginTab = null
                screen = if (tab.url.isBlank()) CoreScreen.HOME else CoreScreen.BROWSER
            },
            onUnpinTab = { pin ->
                val index = tabs.indexOfFirst { it.id == pin.id }
                if (index >= 0) tabs[index] = tabs[index].copy(pinned = false)
            },
            onSubmit = { target ->
                val createNew = searchCreatesNewTab
                searchVisible = false
                searchCreatesNewTab = false
                searchInitialQuery = ""
                searchOriginTab = null
                submitSearch(target, forceNewTab = createNew)
            }
        )

        if (voiceVisible) {
            VoiceSearchOverlay(
                s = s,
                onDismiss = { voiceVisible = false },
                onSubmit = { spokenTarget ->
                    val createNew = searchCreatesNewTab || tabs.isEmpty() || screen == CoreScreen.HOME
                    voiceVisible = false
                    searchVisible = false
                    searchCreatesNewTab = false
                    searchInitialQuery = ""
                    searchOriginTab = null
                    submitSearch(spokenTarget, forceNewTab = createNew)
                }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (92f * s).dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = Color(0xFF2D2E32),
                contentColor = Color.White,
                actionColor = Color(0xFF5988FC),
                dismissActionContentColor = Color.White,
                shape = RoundedCornerShape((16f * s).dp)
            )
        }
    }
}
