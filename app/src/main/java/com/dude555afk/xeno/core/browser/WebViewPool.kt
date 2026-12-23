package com.dude555afk.xeno.core.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Environment
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.app.DownloadManager
import android.widget.Toast
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import com.dude555afk.xeno.XenoApplication
import com.dude555afk.xeno.core.blocking.ResourceType
import com.dude555afk.xeno.core.engine.XenoInjector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class CoreTab(
    val id: Long,
    val url: String = "",
    val title: String = "New tab",
    val pinned: Boolean = false
)

data class PageSnapshot(
    val url: String = "",
    val title: String = "",
    val progress: Float = 0f,
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val favicon: Bitmap? = null,
    val desktopSite: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val blockedCount: Int = 0
)

/** Owns WebViews independently from Compose chrome and overlay state. */
@Stable
class WebViewPool(context: Context) {
    private var activityContext = context
    private val appContext = context.applicationContext
    private val filters = (appContext as? XenoApplication)?.filters
    private val thumbDir = File(appContext.cacheDir, "tab_thumbs").apply { mkdirs() }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val webContexts = HashMap<Long, MutableContextWrapper>()
    private val views = LinkedHashMap<Long, WebView>()
    private val zoomLevels = HashMap<Long, Int>()
    private val snapshotCache = LruCache<String, ImageBitmap>(6)
    private val _tabSnapshots = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val tabSnapshots: StateFlow<Map<String, ImageBitmap>> = _tabSnapshots.asStateFlow()
    private val desktopSites = HashMap<Long, Boolean>()
    private val currentDocUrls = ConcurrentHashMap<Long, String>()
    private val blockedCounts = ConcurrentHashMap<Long, AtomicInteger>()
    @Volatile
    private var adBlockEnabled = true
    private val _snapshots = MutableStateFlow<Map<Long, PageSnapshot>>(emptyMap())
    val snapshots: StateFlow<Map<Long, PageSnapshot>> = _snapshots.asStateFlow()
    var onScrollDelta: ((tabId: Long, dy: Int) -> Unit)? = null
    var onShowCustomView: ((View, WebChromeClient.CustomViewCallback) -> Unit)? = null
    var onHideCustomView: (() -> Unit)? = null
    var onShowFileChooser: ((android.webkit.ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean)? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun obtain(tabId: Long): WebView {
        views[tabId]?.let { return it }
        val viewContext = MutableContextWrapper(activityContext)
        webContexts[tabId] = viewContext
        val view = WebView(viewContext).apply {
            settings.textZoom = zoomLevels[tabId] ?: 100
            if (desktopSites[tabId] == true) settings.userAgentString = DESKTOP_USER_AGENT
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.mediaPlaybackRequiresUserGesture = true
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                onScrollDelta?.invoke(tabId, scrollY - oldScrollY)
            }
            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                runCatching {
                    val uri = Uri.parse(url)
                    require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true))
                    val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                    val request = DownloadManager.Request(uri).apply {
                        setTitle(fileName)
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                        if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                        CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }?.let {
                            addRequestHeader("Cookie", it)
                        }
                    }
                    val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    manager.enqueue(request)
                    Toast.makeText(activityContext, "Downloading $fileName", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    runCatching { Toast.makeText(activityContext, "Download failed", Toast.LENGTH_SHORT).show() }
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    return when (uri.scheme?.lowercase()) {
                        "http", "https", "about", "data", "blob" -> false
                        else -> {
                            runCatching {
                                val target = if (uri.scheme.equals("intent", true)) {
                                    Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                                } else {
                                    Intent(Intent.ACTION_VIEW, uri)
                                }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                view.context.startActivity(target)
                            }
                            true
                        }
                    }
                }

                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest): WebResourceResponse? {
                    if (!adBlockEnabled || filters == null) return null
                    val docUrl = currentDocUrls[tabId].orEmpty()
                    if (docUrl.isBlank()) return null
                    val reqUri = request.url ?: return null
                    val reqUrl = reqUri.toString()
                    if (reqUrl.isBlank()) return null
                    val docHost = runCatching {
                        Uri.parse(docUrl).host?.lowercase()?.removePrefix("www.") ?: ""
                    }.getOrDefault("")
                    val reqHost = reqUri.host?.lowercase()?.removePrefix("www.") ?: ""
                    val thirdParty = docHost.isNotEmpty() && reqHost.isNotEmpty() &&
                        reqHost != docHost && !reqHost.endsWith(".$docHost") && !docHost.endsWith(".$reqHost")
                    val type = ResourceType.fromRequest(request)
                    if (filters.shouldBlock(reqUrl, docUrl, type, thirdParty)) {
                        val count = blockedCounts.getOrPut(tabId) { AtomicInteger(0) }.incrementAndGet()
                        _snapshots.update { current ->
                            val old = current[tabId] ?: PageSnapshot()
                            current + (tabId to old.copy(blockedCount = count, adBlockEnabled = adBlockEnabled))
                        }
                        return WebResourceResponse(
                            "text/plain",
                            "utf-8",
                            ByteArrayInputStream(ByteArray(0))
                        ).apply { setStatusCodeAndReasonPhrase(200, "OK") }
                    }
                    return null
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    clearSnapshot(tabId.toString())
                    currentDocUrls[tabId] = url
                    blockedCounts[tabId] = AtomicInteger(0)
                    publish(tabId, view) {
                        copy(
                            url = url,
                            title = view.title.orEmpty(),
                            progress = 0f,
                            loading = true,
                            favicon = favicon,
                            blockedCount = 0
                        )
                    }
                    injectCosmeticAndPopups(view, url)
                }

                override fun onPageFinished(view: WebView, url: String) {
                    currentDocUrls[tabId] = url
                    injectCosmeticAndPopups(view, url)
                    publish(tabId, view) {
                        copy(url = url, title = view.title.orEmpty(), progress = 1f, loading = false)
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    onShowCustomView?.invoke(view, callback)
                }
                override fun onHideCustomView() {
                    onHideCustomView?.invoke()
                }
                override fun onShowFileChooser(
                    webView: WebView,
                    filePathCallback: android.webkit.ValueCallback<Array<Uri>>,
                    fileChooserParams: FileChooserParams
                ): Boolean = onShowFileChooser?.invoke(filePathCallback, fileChooserParams) ?: false
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    publish(tabId, view) {
                        copy(
                            url = view.url.orEmpty(),
                            title = view.title.orEmpty(),
                            progress = newProgress / 100f,
                            loading = newProgress < 100
                        )
                    }
                }

                override fun onReceivedTitle(view: WebView, title: String) {
                    publish(tabId, view) { copy(title = title) }
                }

                override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
                    publish(tabId, view) { copy(favicon = icon) }
                }
            }
        }
        views[tabId] = view
        publish(tabId, view) { copy(url = view.url.orEmpty(), title = view.title.orEmpty()) }
        return view
    }

    private fun injectCosmeticAndPopups(view: WebView, url: String) {
        if (!adBlockEnabled || filters == null || url.isBlank()) return
        val script = XenoInjector.script(
            documentUrl = url,
            cosmeticSelectors = filters.cosmeticFor(url),
            redirectPopups = true
        )
        if (script != null) {
            runCatching { view.evaluateJavascript(script, null) }
        }
    }

    private fun publish(tabId: Long, view: WebView, transform: PageSnapshot.() -> PageSnapshot) {
        val count = blockedCounts[tabId]?.get() ?: 0
        _snapshots.update { current ->
            val old = current[tabId] ?: PageSnapshot()
            current + (tabId to transform(old).copy(
                canGoBack = view.canGoBack(),
                canGoForward = view.canGoForward(),
                desktopSite = desktopSites[tabId] == true,
                adBlockEnabled = adBlockEnabled,
                blockedCount = count
            ))
        }
    }

    fun setDefaultAdBlockEnabled(enabled: Boolean) {
        adBlockEnabled = enabled
        _snapshots.update { current ->
            current.mapValues { (id, snap) ->
                snap.copy(
                    adBlockEnabled = enabled,
                    blockedCount = if (enabled) (blockedCounts[id]?.get() ?: snap.blockedCount) else 0
                )
            }
        }
    }

    fun setAdBlockEnabled(tabId: Long, enabled: Boolean) {
        setDefaultAdBlockEnabled(enabled)
        views[tabId]?.reload()
    }

    fun clearBrowsingData() {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        views.values.forEach { view ->
            runCatching {
                view.clearCache(true)
                view.clearHistory()
            }
        }
    }

    fun updateActivityContext(context: Context) {
        activityContext = context
        webContexts.values.forEach { it.baseContext = context }
    }

    fun contains(tabId: Long): Boolean = views.containsKey(tabId)

    fun navigate(tabId: Long, url: String) {
        clearSnapshot(tabId.toString())
        currentDocUrls[tabId] = url
        blockedCounts[tabId] = AtomicInteger(0)
        obtain(tabId).loadUrl(url)
    }

    /** Capture only on explicit tab-switcher/new-tab intent, never on scroll. */
    fun captureSnapshot(tabId: String): ImageBitmap? {
        val id = tabId.toLongOrNull() ?: return null
        val view = views[id] ?: return null
        val width = view.width
        val height = view.height
        if (width <= 0 || height <= 0) return null
        return runCatching {
            val scale = 0.4f
            val bitmap = Bitmap.createBitmap(
                (width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.RGB_565
            )
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            view.draw(canvas)
            val image = bitmap.asImageBitmap()
            snapshotCache.put(tabId, image)
            publishSnapshotMap()
            ioScope.launch {
                runCatching {
                    val tmp = File(thumbDir, "$tabId.tmp")
                    tmp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 72, it) }
                    tmp.renameTo(File(thumbDir, "$tabId.jpg"))
                }
            }
            image
        }.getOrNull()
    }

    /** Restores a disk-cached thumbnail into the 6-slot LRU cache when a card comes into view. */
    fun ensureSnapshotLoaded(tabId: String) {
        if (snapshotCache.get(tabId) != null) return
        ioScope.launch {
            val file = File(thumbDir, "$tabId.jpg")
            if (!file.exists()) return@launch
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            val decoded = runCatching { BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap() }.getOrNull()
                ?: return@launch
            snapshotCache.put(tabId, decoded)
            publishSnapshotMap()
        }
    }

    private fun publishSnapshotMap() {
        _tabSnapshots.value = snapshotCache.snapshot()
    }

    private fun clearSnapshot(tabId: String) {
        snapshotCache.remove(tabId)
        publishSnapshotMap()
        ioScope.launch { runCatching { File(thumbDir, "$tabId.jpg").delete() } }
    }

    fun goBack(tabId: Long) { views[tabId]?.takeIf { it.canGoBack() }?.goBack() }
    fun goForward(tabId: Long) { views[tabId]?.takeIf { it.canGoForward() }?.goForward() }
    fun reload(tabId: Long) { views[tabId]?.reload() }
    fun find(tabId: Long, query: String) { views[tabId]?.findAllAsync(query) }
    fun clearFind(tabId: Long) { views[tabId]?.clearMatches() }
    fun findNext(tabId: Long, forward: Boolean) { views[tabId]?.findNext(forward) }
    fun zoomLevel(tabId: Long): Int = zoomLevels[tabId] ?: 100

    fun zoom(tabId: Long, percent: Int) {
        val view = views[tabId] ?: return
        val next = percent.coerceIn(50, 200)
        view.settings.textZoom = next
        zoomLevels[tabId] = next
    }

    fun setDesktopSite(tabId: Long, enabled: Boolean) {
        desktopSites[tabId] = enabled
        _snapshots.update { current -> current + (tabId to (current[tabId] ?: PageSnapshot()).copy(desktopSite = enabled)) }
        views[tabId]?.let { view ->
            view.settings.userAgentString = if (enabled) {
                DESKTOP_USER_AGENT
            } else {
                WebSettings.getDefaultUserAgent(webContexts[tabId] ?: activityContext)
            }
            view.settings.useWideViewPort = true
            view.settings.loadWithOverviewMode = true
            view.reload()
        }
    }

    fun destroy(tabId: Long) {
        views.remove(tabId)?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            runCatching {
                view.stopLoading()
                view.webChromeClient = null
                view.webViewClient = WebViewClient()
                view.loadUrl("about:blank")
                view.removeAllViews()
                view.destroy()
            }
        }
        clearSnapshot(tabId.toString())
        zoomLevels.remove(tabId)
        desktopSites.remove(tabId)
        currentDocUrls.remove(tabId)
        blockedCounts.remove(tabId)
        webContexts.remove(tabId)
        _snapshots.update { it - tabId }
    }

    fun destroyAll() {
        views.keys.toList().forEach(::destroy)
        snapshotCache.evictAll()
        publishSnapshotMap()
        ioScope.launch { thumbDir.listFiles()?.forEach { it.delete() } }
    }

    companion object {
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}

/**
 * Stable leaf node: it observes no chrome state and has no pointer interceptors.
 * The AndroidView update block is deliberately empty.
 */
@Composable
fun WebViewHost(
    pool: WebViewPool,
    tabId: Long,
    modifier: Modifier = Modifier
) {
    key(tabId) {
        AndroidView(
            factory = { pool.obtain(tabId) },
            modifier = modifier,
            update = { }
        )
    }
}
