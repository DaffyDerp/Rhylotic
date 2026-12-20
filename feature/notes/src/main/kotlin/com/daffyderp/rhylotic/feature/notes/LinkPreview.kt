package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.scan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A link card's preview: the page's title and description, read from its `og:` tags or its
 * `<title>` and description meta. Fetched once when the card is made (never again: a note opened
 * offline shows what was saved), within a few seconds, reading only the page's head.
 *
 * The card is Markdown that other apps read as a callout with a link in it:
 *
 *     > [!link] [The page's title](https://example.com/page)
 *     > Its description.
 */
object LinkPreview {
    data class Preview(val title: String, val description: String?)

    /** How long the page may take, in all. */
    var timeoutMs = 6_000

    /** Reads the page's title and description, or null if it can't be had (offline, not a web page, too slow). */
    suspend fun fetch(url: String): Preview? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = timeoutMs; readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Rhylotic link card")
                setRequestProperty("Accept", "text/html")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                if (conn.contentType?.contains("html", ignoreCase = true) == false) return@runCatching null
                // The head is enough: at most 256 KB.
                val bytes = conn.inputStream.use { input ->
                    val buf = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    while (buf.size() < 256 * 1024) { val n = input.read(chunk); if (n < 0) break; buf.write(chunk, 0, n) }
                    buf.toByteArray()
                }
                parse(String(bytes, Charsets.UTF_8))
            } finally { conn.disconnect() }
        }.getOrNull()
    }

    private val metaRe = Regex("""<meta\s+[^>]*>""", RegexOption.IGNORE_CASE)
    private val attrRe = Regex("""(\w[\w:-]*)\s*=\s*("([^"]*)"|'([^']*)')""")
    private val titleRe = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)

    /** The title and description in a page's HTML, or null when it has no title. */
    fun parse(html: String): Preview? {
        val metas = metaRe.scan(html).map { m ->
            attrRe.scan(m.value).associate { a -> a.groupValues[1].lowercase() to (a.groupValues[3].ifEmpty { a.groupValues[4] }) }
        }.toList()
        fun meta(vararg keys: String): String? = keys.firstNotNullOfOrNull { k ->
            metas.firstOrNull { (it["property"] ?: it["name"])?.lowercase() == k }?.get("content")?.let(::clean)?.takeIf { it.isNotBlank() }
        }
        val title = meta("og:title", "twitter:title") ?: titleRe.find(html)?.groupValues?.get(1)?.let(::clean)?.takeIf { it.isNotBlank() } ?: return null
        val description = meta("og:description", "twitter:description", "description")
        return Preview(title.take(200), description?.take(300))
    }

    private fun clean(s: String): String = s.replace(Regex("\\s+"), " ").trim()
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")

    /** The card's Markdown for [url]: with the preview's title and description, or titled from the address alone. */
    fun card(url: String, preview: Preview?): String {
        val title = (preview?.title ?: MarkdownEditing.linkLabel(url)).replace("[", "(").replace("]", ")")
        val desc = preview?.description?.takeIf { it.isNotBlank() }
        return "> [!link] [$title]($url)" + (desc?.let { "\n> $it" } ?: "")
    }

    /** A web address as typed: `example.com` gets https:// before it; anything else that isn't an address is null. */
    fun normalise(typed: String): String? {
        val t = typed.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        val withScheme = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(t)) t else "https://$t"
        val host = runCatching { java.net.URI(withScheme).host }.getOrNull() ?: return null
        if (!withScheme.startsWith("http://") && !withScheme.startsWith("https://")) return null
        return if (host.contains('.')) withScheme else null
    }
}
