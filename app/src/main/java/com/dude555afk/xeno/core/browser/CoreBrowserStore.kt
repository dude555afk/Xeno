package com.dude555afk.xeno.core.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class CoreSearchEngine(val label: String, val queryPrefix: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    GOOGLE("Google", "https://www.google.com/search?q="),
    BRAVE("Brave Search", "https://search.brave.com/search?q="),
    STARTPAGE("Startpage", "https://www.startpage.com/sp/search?query=");

    companion object {
        fun fromName(name: String?): CoreSearchEngine =
            entries.firstOrNull { it.name == name } ?: DUCKDUCKGO
    }
}

data class HistoryEntry(val url: String, val title: String, val visitedAt: Long)
data class BookmarkEntry(val url: String, val title: String, val savedAt: Long)

data class CoreSettings(
    val searchEngine: CoreSearchEngine = CoreSearchEngine.DUCKDUCKGO,
    val restoreSession: Boolean = true,
    val adBlockByDefault: Boolean = true,
    val saveHistory: Boolean = true
)

data class SavedSession(val tabs: List<CoreTab>, val activeTabId: Long, val nextId: Long)

/** Lightweight atomic JSON store for tabs/session persistence, settings, history, and bookmarks. */
class CoreBrowserStore(context: Context) {
    private val dir = File(context.applicationContext.filesDir, "core_browser").apply { mkdirs() }
    private val sessionFile = File(dir, "session.json")
    private val settingsFile = File(dir, "settings.json")
    private val historyFile = File(dir, "history.json")
    private val bookmarksFile = File(dir, "bookmarks.json")

    fun loadSettings(): CoreSettings = runCatching {
        if (!settingsFile.exists()) return CoreSettings()
        val obj = JSONObject(settingsFile.readText())
        CoreSettings(
            searchEngine = CoreSearchEngine.fromName(obj.optString("searchEngine")),
            restoreSession = obj.optBoolean("restoreSession", true),
            adBlockByDefault = obj.optBoolean("adBlockByDefault", true),
            saveHistory = obj.optBoolean("saveHistory", true)
        )
    }.getOrDefault(CoreSettings())

    fun saveSettings(settings: CoreSettings) = writeAtomic(
        settingsFile,
        JSONObject()
            .put("searchEngine", settings.searchEngine.name)
            .put("restoreSession", settings.restoreSession)
            .put("adBlockByDefault", settings.adBlockByDefault)
            .put("saveHistory", settings.saveHistory)
            .toString()
    )

    fun loadSession(): SavedSession = runCatching {
        if (!sessionFile.exists()) return SavedSession(emptyList(), 0L, 1L)
        val obj = JSONObject(sessionFile.readText())
        val arr = obj.optJSONArray("tabs") ?: JSONArray()
        val tabs = buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                add(CoreTab(
                    id = item.optLong("id"),
                    url = item.optString("url"),
                    title = item.optString("title", "New tab"),
                    pinned = item.optBoolean("pinned", false)
                ))
            }
        }
        val activeId = obj.optLong("activeTabId", tabs.firstOrNull()?.id ?: 0L)
        val maxId = tabs.maxOfOrNull { it.id } ?: 0L
        SavedSession(tabs, activeId, maxOf(obj.optLong("nextId", 1L), maxId + 1L))
    }.getOrDefault(SavedSession(emptyList(), 0L, 1L))

    fun saveSession(tabs: List<CoreTab>, activeTabId: Long, nextId: Long) {
        val arr = JSONArray()
        tabs.forEach { tab ->
            arr.put(JSONObject()
                .put("id", tab.id)
                .put("url", tab.url)
                .put("title", tab.title)
                .put("pinned", tab.pinned))
        }
        writeAtomic(sessionFile, JSONObject()
            .put("tabs", arr)
            .put("activeTabId", activeTabId)
            .put("nextId", nextId)
            .toString())
    }

    fun loadHistory(): List<HistoryEntry> = runCatching {
        if (!historyFile.exists()) return emptyList()
        val arr = JSONArray(historyFile.readText())
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                add(HistoryEntry(item.optString("url"), item.optString("title"), item.optLong("visitedAt")))
            }
        }
    }.getOrDefault(emptyList())

    fun saveHistory(entries: List<HistoryEntry>) {
        val arr = JSONArray()
        entries.take(300).forEach { e ->
            arr.put(JSONObject().put("url", e.url).put("title", e.title).put("visitedAt", e.visitedAt))
        }
        writeAtomic(historyFile, arr.toString())
    }

    fun loadBookmarks(): List<BookmarkEntry> = runCatching {
        if (!bookmarksFile.exists()) return emptyList()
        val arr = JSONArray(bookmarksFile.readText())
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                add(BookmarkEntry(item.optString("url"), item.optString("title"), item.optLong("savedAt")))
            }
        }
    }.getOrDefault(emptyList())

    fun saveBookmarks(entries: List<BookmarkEntry>) {
        val arr = JSONArray()
        entries.forEach { b ->
            arr.put(JSONObject().put("url", b.url).put("title", b.title).put("savedAt", b.savedAt))
        }
        writeAtomic(bookmarksFile, arr.toString())
    }

    private fun writeAtomic(target: File, content: String) {
        runCatching {
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeText(content)
            tmp.renameTo(target)
        }
    }
}