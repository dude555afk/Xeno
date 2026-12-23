package com.dude555afk.xeno.ui.corebrowser

import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.background
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dude555afk.xeno.core.browser.CoreTab
import com.dude555afk.xeno.core.browser.CoreBrowserStore
import com.dude555afk.xeno.core.browser.CoreSettings
import com.dude555afk.xeno.core.browser.HistoryEntry
import com.dude555afk.xeno.core.browser.BookmarkEntry
import com.dude555afk.xeno.core.browser.PageSnapshot
import com.dude555afk.xeno.core.browser.WebViewPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CoreScreen { HOME, BROWSER, TABS }
private data class ClosedTab(val tab: CoreTab, val index: Int)

@Composable
fun CoreBrowserRoot(initialUrl: String? = null) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val s = configuration.screenWidthDp / 462f
    val pool = remember { WebViewPool(context) }
    val store = remember { CoreBrowserStore(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    SideEffect { pool.updateActivityContext(context) }

    var settings by remember { mutableStateOf(store.loadSettings()) }

    LaunchedEffect(settings.adBlockByDefault) {
        pool.setDefaultAdBlockEnabled(settings.adBlockByDefault)
    }
    val history = remember { mutableStateListOf<HistoryEntry>().apply { addAll(store.loadHistory()) } }
    val bookmarks = remember { mutableStateListOf<BookmarkEntry>().apply { addAll(store.loadBookmarks()) } }
    var settingsVisible by remember { mutableStateOf(false) }
    val restored = remember {
        if (settings.restoreSession && initialUrl.isNullOrBlank()) store.loadSession() else null
    }
    val restoredTabs = restored?.tabs.orEmpty()
    val tabs = remember { mutableStateListOf<CoreTab>().apply { addAll(restoredTabs) } }
    var nextId by remember { mutableLongStateOf(restored?.nextId ?: 1L) }
    var activeTabId by remember {
        mutableLongStateOf(restored?.activeTabId?.takeIf { id -> restoredTabs.any { it.id == id } }
            ?: restoredTabs.firstOrNull()?.id ?: 0L)
    }
    var screen by remember {
        mutableStateOf(if (initialUrl.isNullOrBlank()) CoreScreen.HOME else CoreScreen.BROWSER)
    }
    var lastClosed by remember { mutableStateOf<ClosedTab?>(null) }
    var voiceVisible by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchCreatesNewTab by remember { mutableStateOf(false) }
    var searchInitialQuery by remember { mutableStateOf("") }
    var searchOriginTab by remember { mutableStateOf<CoreTab?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pendingFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileChooserLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callback = pendingFileChooserCallback
        pendingFileChooserCallback = null
        val uris = if (result.resultCode == android.app.Activity.RESULT_OK)
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data) else null
        callback?.onReceiveValue(uris)
    }
    SideEffect {
        pool.onShowFileChooser = { callback, params ->
            pendingFileChooserCallback?.onReceiveValue(null)
            pendingFileChooserCallback = callback
            val intent = runCatching {
                params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "*/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }
            }.getOrNull()
            if (intent == null) {
                pendingFileChooserCallback = null
                callback.onReceiveValue(null)
                false
            } else runCatching { fileChooserLauncher.launch(intent) }.isSuccess.also { launched ->
                if (!launched) {
                    pendingFileChooserCallback = null
                    callback.onReceiveValue(null)
                }
            }
        }
        pool.onShowCustomView = { view, callback ->
            customViewCallback?.onCustomViewHidden()
            customFullscreenView = view
            customViewCallback = callback
        }
        pool.onHideCustomView = {
            customFullscreenView = null
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
        }
    }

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

    LaunchedEffect(tabs.toList(), activeTabId, nextId, settings.restoreSession) {
        if (settings.restoreSession) {
            val snapTabs = tabs.toList()
            val aid = activeTabId
            val nid = nextId
            withContext(Dispatchers.IO) { store.saveSession(snapTabs, aid, nid) }
        }
    }

    LaunchedEffect(activeTabId, snapshot.url, snapshot.loading, snapshot.title, settings.saveHistory) {
        if (!snapshot.loading && snapshot.url.startsWith("http") && settings.saveHistory) {
            val url = snapshot.url
            val host = runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull().orEmpty()
            val title = snapshot.title.ifBlank { host.ifBlank { url } }
            val top = history.firstOrNull()
            val topHost = top?.let { runCatching { Uri.parse(it.url).host?.removePrefix("www.") }.getOrNull().orEmpty() }
            val sameAsTop = top != null && (top.url == url || (host.isNotBlank() && topHost == host && top.title == title))
            if (!sameAsTop) {
                history.removeAll { it.url == url || (host.isNotBlank() && runCatching { Uri.parse(it.url).host?.removePrefix("www.") }.getOrNull() == host && it.title == title) }
                history.add(0, HistoryEntry(url, title, System.currentTimeMillis()))
                while (history.size > 300) history.removeAt(history.lastIndex)
                val copy = history.toList()
                withContext(Dispatchers.IO) { store.saveHistory(copy) }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileChooserCallback?.onReceiveValue(null)
            pendingFileChooserCallback = null
            pool.onShowFileChooser = null
            pool.onShowCustomView = null
            pool.onHideCustomView = null
            pool.destroyAll()
        }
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
        val targetUri = Uri.parse(target)
        val isDefaultEngineQuery = targetUri.host == "duckduckgo.com" &&
            targetUri.path == "/" && targetUri.getQueryParameter("q") != null
        val resolvedTarget = if (isDefaultEngineQuery) {
            settings.searchEngine.queryPrefix + Uri.encode(targetUri.getQueryParameter("q").orEmpty())
        } else {
            resolveSearchTarget(target, settings.searchEngine.queryPrefix)
        }
        if (forceNewTab || tabs.isEmpty() || activeTabId == 0L) {
            val tab = CoreTab(id = nextId++)
            tabs.add(tab)
            activeTabId = tab.id
        }
        val currentIndex = tabs.indexOfFirst { it.id == activeTabId }
        if (currentIndex >= 0) {
            val uri = Uri.parse(resolvedTarget)
            tabs[currentIndex] = tabs[currentIndex].copy(
                url = resolvedTarget,
                title = uri.host?.removePrefix("www.") ?: "Loading..."
            )
        }
        pool.navigate(activeTabId, resolvedTarget)
        screen = CoreScreen.BROWSER
    }

    LaunchedEffect(initialUrl) {
        if (!initialUrl.isNullOrBlank()) {
            submitSearch(resolveSearchTarget(initialUrl, settings.searchEngine.queryPrefix), forceNewTab = true)
        }
    }

    BackHandler(enabled = screen != CoreScreen.HOME || searchVisible || settingsVisible) {
        when {
            settingsVisible -> settingsVisible = false
            searchVisible -> {
                searchVisible = false
                searchCreatesNewTab = false
                searchInitialQuery = ""
                searchOriginTab = null
            }
            else -> when (screen) {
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

    BackHandler(enabled = customFullscreenView != null) { pool.onHideCustomView?.invoke() }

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
                    onSettings = { settingsVisible = true }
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
            searchEnginePrefix = settings.searchEngine.queryPrefix,
            history = history.toList(),
            bookmarks = bookmarks.toList(),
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
                searchEnginePrefix = settings.searchEngine.queryPrefix,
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

        CoreSettingsSheet(
            visible = settingsVisible,
            s = s,
            settings = settings,
            history = history.toList(),
            bookmarks = bookmarks.toList(),
            activeUrl = activeTab?.url.orEmpty(),
            activeTitle = activeTab?.title.orEmpty(),
            onDismiss = { settingsVisible = false },
            onUpdateSettings = { updated ->
                settings = updated
                pool.setDefaultAdBlockEnabled(updated.adBlockByDefault)
                scope.launch(Dispatchers.IO) { store.saveSettings(updated) }
            },
            onOpenUrl = { url ->
                settingsVisible = false
                submitSearch(url, forceNewTab = true)
            },
            onRemoveHistory = { entry ->
                history.removeAll { it.url == entry.url && it.visitedAt == entry.visitedAt }
                val copy = history.toList()
                scope.launch(Dispatchers.IO) { store.saveHistory(copy) }
            },
            onClearHistory = {
                history.clear()
                scope.launch(Dispatchers.IO) { store.saveHistory(emptyList()) }
            },
            onClearBrowsingData = {
                pool.clearBrowsingData()
                history.clear()
                scope.launch(Dispatchers.IO) { store.saveHistory(emptyList()) }
                Toast.makeText(context, "Cleared cookies, cache & history", Toast.LENGTH_SHORT).show()
            },
            onToggleBookmark = { url, title ->
                val idx = bookmarks.indexOfFirst { it.url == url }
                if (idx >= 0) bookmarks.removeAt(idx)
                else bookmarks.add(0, BookmarkEntry(url, title.ifBlank { url }, System.currentTimeMillis()))
                val copy = bookmarks.toList()
                scope.launch(Dispatchers.IO) { store.saveBookmarks(copy) }
            }
        )

        customFullscreenView?.let { fullscreenView ->
            AndroidView(factory = { fullscreenView }, modifier = Modifier.fillMaxSize().background(Color.Black))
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
