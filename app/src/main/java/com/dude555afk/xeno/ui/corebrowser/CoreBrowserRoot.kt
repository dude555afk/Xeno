package com.dude555afk.xeno.ui.corebrowser

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import android.widget.Toast
import com.dude555afk.xeno.core.browser.CoreTab
import com.dude555afk.xeno.core.browser.PageSnapshot
import com.dude555afk.xeno.core.browser.WebViewPool

private enum class CoreScreen { HOME, BROWSER, SEARCH, TABS }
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
    val tabs = remember {
        mutableStateListOf(CoreTab(id = 1L))
    }
    var nextId by remember { mutableLongStateOf(2L) }
    var activeTabId by remember { mutableLongStateOf(1L) }
    var screen by remember {
        mutableStateOf(if (initialUrl.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER)
    }
    var lastClosed by remember { mutableStateOf<ClosedTab?>(null) }
    var voiceVisible by remember { mutableStateOf(false) }
    var searchFromBrowser by remember { mutableStateOf(false) }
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

    fun newTab(openSearch: Boolean) {
        pool.captureSnapshot(activeTabId.toString())
        val tab = CoreTab(id = nextId++)
        tabs.add(tab)
        activeTabId = tab.id
        screen = if (openSearch) CoreScreen.SEARCH else CoreScreen.HOME
    }

    fun openTabSwitcher() {
        if (tabs.isEmpty()) return
        tabs.forEach { pool.captureSnapshot(it.id.toString()) }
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
            screen = CoreScreen.TABS
        }
        lastClosed = null
    }


    fun closeTab(tab: CoreTab) {
        val index = tabs.indexOfFirst { it.id == tab.id }
        if (index < 0) return
        lastClosed = ClosedTab(tab, index)
        pool.destroy(tab.id)
        if (tabs.size == 1) {
            tabs.clear()
            activeTabId = 0L
            screen = CoreScreen.HOME
        } else {
            tabs.removeAt(index)
            if (activeTabId == tab.id) {
                val replacement = tabs[index.coerceAtMost(tabs.lastIndex)]
                activeTabId = replacement.id
            }
            screen = CoreScreen.TABS
        }
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "Tab closed",
                actionLabel = "Undo",
                withDismissAction = true
            )
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) undoClose()
        }
    }

    fun submitSearch(target: String) {
        if (target.isBlank()) return
        if (tabs.isEmpty()) {
            val tab = CoreTab(id = nextId++)
            tabs.add(tab)
            activeTabId = tab.id
        }
        val currentIndex = tabs.indexOfFirst { it.id == activeTabId }
        if (currentIndex >= 0) {
            val uri = android.net.Uri.parse(target)
            tabs[currentIndex] = tabs[currentIndex].copy(
                url = target,
                title = uri.host?.removePrefix("www.") ?: "Loading…"
            )
        }
        pool.navigate(activeTabId, target)
        screen = CoreScreen.BROWSER
    }

    LaunchedEffect(initialUrl) {
        if (!initialUrl.isNullOrBlank()) {
            submitSearch(resolveSearchTarget(initialUrl))
        }
    }

    BackHandler(enabled = screen != CoreScreen.HOME) {
        when (screen) {
            CoreScreen.SEARCH -> {
                searchFromBrowser = false
                searchOriginTab = null
                screen = if (activeTab?.url.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER
            }
            CoreScreen.TABS -> screen = if (activeTab?.url.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER
            CoreScreen.BROWSER -> if (snapshot.canGoBack) pool.goBack(activeTabId) else screen = CoreScreen.HOME
            CoreScreen.HOME -> Unit
        }
    }

    fun openSearchFromHome() {
        searchFromBrowser = false
        searchOriginTab = null
        screen = CoreScreen.SEARCH
    }

    fun openSearchFromBrowser() {
        pool.captureSnapshot(activeTabId.toString())
        searchFromBrowser = true
        searchOriginTab = activeTab
        screen = CoreScreen.SEARCH
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    when (screen) {
        CoreScreen.HOME -> HomeScreen(
            s = s,
            hasTabs = tabs.isNotEmpty(),
            onOpenTabs = ::openTabSwitcher,
            onNewSearch = ::openSearchFromHome,
            onVoiceSearch = { voiceVisible = true },
            onSettings = {
                Toast.makeText(context, "Core browser settings are not part of Layer 1.", Toast.LENGTH_SHORT).show()
            }
        )
        CoreScreen.BROWSER -> BrowserScreen(
            pool = pool,
            tabId = activeTabId,
            snapshot = snapshot,
            s = s,
            onOpenTabs = ::openTabSwitcher,
            onNewSearch = ::openSearchFromBrowser,
            onVoiceSearch = { voiceVisible = true },
            isPinned = activeTab?.pinned ?: false,
            onSwipeTab = ::selectAdjacentTab,
            onTogglePin = { pinned ->
                val index = tabs.indexOfFirst { it.id == activeTabId }
                if (index >= 0) tabs[index] = tabs[index].copy(pinned = pinned)
            }
        )
        CoreScreen.SEARCH -> {
            if (activeTab?.url.isNullOrBlank()) {
                HomeScreen(
                    s = s,
                    hasTabs = tabs.isNotEmpty(),
                    onOpenTabs = ::openTabSwitcher,
                    onNewSearch = ::openSearchFromHome,
                    onVoiceSearch = { voiceVisible = true },
                    onSettings = {
                        Toast.makeText(context, "Core browser settings are not part of Layer 1.", Toast.LENGTH_SHORT).show()
                    }
                )
            } else {
                BrowserScreen(
                    pool = pool,
                    tabId = activeTabId,
                    snapshot = snapshot,
                    s = s,
                    onOpenTabs = ::openTabSwitcher,
                    onNewSearch = ::openSearchFromBrowser,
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
        CoreScreen.TABS -> TabSwitcherScreen(
            tabs = tabs.toList(),
            snapshots = tabSnapshots,
            activeTabId = activeTabId,
            s = s,
            onSelect = { selected ->
                if (selected.url.isNotBlank() && !pool.contains(selected.id)) pool.navigate(selected.id, selected.url)
                activeTabId = selected.id
                screen = if (selected.url.isBlank()) CoreScreen.HOME else CoreScreen.BROWSER
            },
            onClose = ::closeTab,
            onUndoClose = ::undoClose,
            onNewSearch = { newTab(openSearch = true) },
            onClearAllTabs = {
                tabs.toList().forEach { pool.destroy(it.id) }
                tabs.clear()
                activeTabId = 0L
                lastClosed = null
                searchFromBrowser = false
                searchOriginTab = null
                screen = CoreScreen.HOME
            },
            onDismiss = {
                screen = if (activeTab?.url.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER
            }
        )
    }
    SearchBottomSheet(
        visible = screen == CoreScreen.SEARCH,
        s = s,
        peekingTab = searchOriginTab,
        peekingSnapshot = searchOriginTab?.let { tabSnapshots[it.id.toString()] },
        recentTabs = tabs.filter { it.id != searchOriginTab?.id },
        onDismiss = {
            searchFromBrowser = false
            searchOriginTab = null
            screen = if (activeTab?.url.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER
        },
        onVoiceSearch = { voiceVisible = true },
        onSelectRecent = { tab ->
            if (tab.url.isNotBlank() && !pool.contains(tab.id)) pool.navigate(tab.id, tab.url)
            activeTabId = tab.id
            searchFromBrowser = false
            searchOriginTab = null
            screen = if (tab.url.isBlank()) CoreScreen.HOME else CoreScreen.BROWSER
        },
        onSubmit = { target ->
            if (searchFromBrowser) newTab(openSearch = false)
            searchFromBrowser = false
            searchOriginTab = null
            submitSearch(target)
        }
    )
    if (voiceVisible) {
        VoiceSearchOverlay(
            s = s,
            onDismiss = { voiceVisible = false },
            onSubmit = { spokenTarget ->
                voiceVisible = false
                if (searchFromBrowser) newTab(openSearch = false)
                searchFromBrowser = false
                searchOriginTab = null
                submitSearch(spokenTarget)
            }
        )
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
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
