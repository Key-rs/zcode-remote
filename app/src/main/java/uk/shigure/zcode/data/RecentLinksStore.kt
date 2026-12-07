package uk.shigure.zcode.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class RecentLink(
    val url: String,
    val label: String,
)

class RecentLinksStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<RecentLink> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val url = item.optString("url")
                    if (url.isBlank()) continue
                    add(RecentLink(url = url, label = item.optString("label", labelFor(url))))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun add(url: String, label: String = labelFor(url)) {
        val next = (listOf(RecentLink(url, label)) + load().filterNot { it.url == url }).take(MAX_ITEMS)
        save(next)
    }

    fun remove(url: String) {
        save(load().filterNot { it.url == url })
    }

    private fun save(items: List<RecentLink>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("url", item.url).put("label", item.label))
        }
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "zcode_recent_links"
        private const val KEY_ITEMS = "items"
        private const val MAX_ITEMS = 8

        fun labelFor(url: String): String {
            val uri = Uri.parse(url)
            val name = uri.getQueryParameter("name")?.takeIf { it.isNotBlank() }
            return name ?: uri.host ?: "远程会话"
        }
    }
}
