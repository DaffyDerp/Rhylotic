package com.daffyderp.rhylotic.core.model

/**
 * Block references, `[[Note#^id]]`: a paragraph (or list item, or heading) ends with ` ^id`, and a
 * link to it shows that block. Ids are short, lower-case and unique within their note.
 */
object BlockRefs {
    private val ID_AT_END = Regex("""\s\^([a-z0-9][a-z0-9-]{0,31})\s*$""")
    private val REF = Regex("""\[\[([^\]|#\n]+)#\^([a-z0-9][a-z0-9-]{0,31})(?:\|([^\]\n]*))?]]""")

    data class Ref(val title: String, val id: String, val alias: String?, val range: IntRange)

    fun refs(text: String): List<Ref> = REF.findAll(text).map { m ->
        Ref(m.groupValues[1].trim(), m.groupValues[2], m.groupValues[3].ifEmpty { null }, m.range)
    }.toList()

    /** The block marked `^id` in [body], without its marker; null if no block has that id. */
    fun block(body: String, id: String): String? {
        for (p in VersionDiff.paragraphs(body)) {
            val m = ID_AT_END.find(p.text) ?: continue
            if (m.groupValues[1] == id) return p.text.substring(0, m.range.first).trimEnd()
        }
        return null
    }

    /** Every id already used in [body]. */
    fun ids(body: String): Set<String> = VersionDiff.paragraphs(body).mapNotNull { ID_AT_END.find(it.text)?.groupValues?.get(1) }.toSet()

    data class Marked(val body: String, val id: String)

    /**
     * The block holding [offset], given an id (its own, if it has one already). The body changes only
     * by ` ^id` at the end of that block. [random] picks new ids (tests pass a fixed one).
     */
    fun ensureId(body: String, offset: Int, random: kotlin.random.Random = kotlin.random.Random): Marked? {
        val p = VersionDiff.paragraphs(body).firstOrNull { offset >= it.start && offset <= it.end } ?: return null
        ID_AT_END.find(p.text)?.let { return Marked(body, it.groupValues[1]) }
        val used = ids(body)
        var id: String
        do { id = (1..6).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("") } while (id in used)
        return Marked(body.substring(0, p.end) + " ^" + id + body.substring(p.end), id)
    }

    private const val ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789"
}
