package com.daffyderp.rhylotic.feature.notes.dictionary

import android.content.Context
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.Inflater

/**
 * The offline dictionary and thesaurus: definitions, examples, synonyms and antonyms from WordNet
 * 3.0 (Princeton University), in the compact asset `dictionary/wordnet.rhd` that
 * tools/dictionary/build_wordnet.py makes (its format is described there).
 *
 * Opening reads only the file's index; a look-up inflates the one block holding the word, then the
 * blocks holding its senses and their words, each a few dozen kilobytes, keeping the last few. Do
 * every look-up off the main thread. Thread-safe.
 */
class Dictionary internal constructor(private val buf: ByteBuffer) {
    enum class Pos(val label: String) { NOUN("noun"), VERB("verb"), ADJECTIVE("adjective"), ADVERB("adverb") }

    data class Sense(val definition: String, val example: String?, val synonyms: List<String>, val antonyms: List<String>)
    data class Part(val pos: Pos, val senses: List<Sense>)

    /**
     * What a look-up found: the [word] as the dictionary has it (its base form: "run" for
     * "running"), the [asked] form when it differs, and its senses by part of speech. [seeAlso]:
     * other words the asked form may be a form of ("running" is a word, and a form of "run").
     */
    data class Entry(val word: String, val asked: String?, val parts: List<Part>, val seeAlso: List<String> = emptyList())

    private val lemmas: Int
    private val senses: Int
    private val perBlock: Int
    private val lemmaKeys: Array<String>
    private val lemmaFirstNew: IntArray
    private val lemmaOff: IntArray
    private val lemmaLen: IntArray
    private val senseFirst: IntArray
    private val senseOff: IntArray
    private val senseLen: IntArray
    private val vocabOff: Int
    private val vocabLen: Int
    private val excOff: Int
    private val excLen: Int
    private val preset: ByteArray

    init {
        val b = buf.duplicate()
        val magic = ByteArray(4).also { b.get(it) }
        require(String(magic, Charsets.US_ASCII) == "RHD2") { "not a Rhylotic dictionary" }
        lemmas = b.int; senses = b.int; perBlock = b.int
        val lb = b.int; val sb = b.int
        lemmaKeys = Array(lb) { "" }; lemmaFirstNew = IntArray(lb); lemmaOff = IntArray(lb); lemmaLen = IntArray(lb)
        for (i in 0 until lb) {
            val k = ByteArray(b.short.toInt() and 0xFFFF).also { b.get(it) }
            lemmaKeys[i] = String(k, Charsets.UTF_8)
            lemmaFirstNew[i] = b.int; lemmaOff[i] = b.int; lemmaLen[i] = b.int
        }
        senseFirst = IntArray(sb); senseOff = IntArray(sb); senseLen = IntArray(sb)
        for (i in 0 until sb) { senseFirst[i] = b.int; senseOff[i] = b.int; senseLen[i] = b.int }
        vocabOff = b.int; vocabLen = b.int; excOff = b.int; excLen = b.int
        preset = ByteArray(b.int).also { b.get(it) }
    }

    /** How many words the dictionary holds. */
    val size: Int get() = lemmas

    // ------------------------------------------------------------------ blocks

    private class LemmaBlock(val keys: Array<String>, val display: Array<String?>, val parts: Array<IntArray>)
    /** A sense as stored: part of speech, definition and example tokens, its words and antonyms by number. */
    private class RawSense(val pos: Int, val def: IntArray, val ex: IntArray, val words: IntArray, val antonyms: IntArray)

    private val lemmaCache = object : LinkedHashMap<Int, LemmaBlock>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, LemmaBlock>?) = size > 48
    }
    private val senseCache = object : LinkedHashMap<Int, Array<RawSense>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Array<RawSense>>?) = size > 6
    }

    private fun inflate(off: Int, len: Int): ByteArray {
        val input = ByteArray(len + 1)
        val b = buf.duplicate(); b.position(off); b.get(input, 0, len)
        val inf = Inflater(true)
        try {
            inf.setDictionary(preset)
            inf.setInput(input)
            val out = ByteArrayOutputStream(len * 4)
            val chunk = ByteArray(16 * 1024)
            while (!inf.finished()) {
                val n = inf.inflate(chunk)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
                out.write(chunk, 0, n)
            }
            return out.toByteArray()
        } finally { inf.end() }
    }

    private class Reader(val b: ByteArray) {
        var p = 0
        fun byte(): Int = b[p++].toInt() and 0xFF
        fun varint(): Int {
            var r = 0; var shift = 0
            while (true) { val x = byte(); r = r or ((x and 0x7F) shl shift); if (x and 0x80 == 0) return r; shift += 7 }
        }
        fun bytes(n: Int): String = String(b, p, n, Charsets.UTF_8).also { p += n }
        fun string(): String = bytes(varint())
        fun ints(): IntArray = IntArray(varint()) { varint() }
        val more: Boolean get() = p < b.size
    }

    private fun lemmaBlock(i: Int): LemmaBlock = synchronized(lemmaCache) { lemmaCache[i] } ?: run {
        val r = Reader(inflate(lemmaOff[i], lemmaLen[i]))
        val keys = ArrayList<String>(perBlock); val display = ArrayList<String?>(perBlock); val parts = ArrayList<IntArray>(perBlock)
        var next = lemmaFirstNew[i]
        var prev = ByteArray(0)
        while (r.more) {
            val shared = r.byte(); val n = r.varint()
            val kb = ByteArray(shared + n)
            System.arraycopy(prev, 0, kb, 0, shared); System.arraycopy(r.b, r.p, kb, shared, n); r.p += n
            prev = kb
            keys += String(kb, Charsets.UTF_8)
            display += r.string().ifEmpty { null }
            // Flattened: pos, count, then that many sense numbers, for each part of speech.
            val flat = ArrayList<Int>()
            repeat(r.byte()) {
                flat += r.byte()
                val count = r.varint(); flat += count
                repeat(count) { val code = r.varint(); flat += if (code == 0) next++ else code - 1 }
            }
            parts += flat.toIntArray()
        }
        LemmaBlock(keys.toTypedArray(), display.toTypedArray(), parts.toTypedArray()).also { synchronized(lemmaCache) { lemmaCache[i] = it } }
    }

    private fun senseBlock(i: Int): Array<RawSense> = synchronized(senseCache) { senseCache[i] } ?: run {
        val r = Reader(inflate(senseOff[i], senseLen[i]))
        val out = ArrayList<RawSense>(1024)
        var prevMin = 0
        while (r.more) {
            val pos = r.byte()
            val def = r.ints(); val ex = r.ints()
            val n = r.varint()
            val words = IntArray(n)
            var w = 0
            for (k in 0 until n) { w = (if (k == 0) prevMin else w) + r.varint(); words[k] = w }
            if (n > 0) prevMin = words[0]
            out += RawSense(pos, def, ex, words, r.ints())
        }
        out.toTypedArray().also { synchronized(senseCache) { senseCache[i] = it } }
    }

    private fun rawSense(id: Int): RawSense {
        var lo = 0; var hi = senseFirst.size - 1
        while (lo < hi) { val mid = (lo + hi + 1) ushr 1; if (senseFirst[mid] <= id) lo = mid else hi = mid - 1 }
        return senseBlock(lo)[id - senseFirst[lo]]
    }

    @Volatile private var vocab: Array<String>? = null
    private fun vocabulary(): Array<String> = vocab ?: synchronized(this) {
        vocab ?: Reader(inflate(vocabOff, vocabLen)).let { r -> Array(r.varint()) { r.string() } }.also { vocab = it }
    }

    @Volatile private var exceptions: Map<String, List<String>>? = null
    private fun exceptionList(): Map<String, List<String>> = exceptions ?: synchronized(this) {
        exceptions ?: run {
            val r = Reader(inflate(excOff, excLen))
            val m = HashMap<String, MutableList<String>>()
            while (r.more) {
                val inflected = r.string(); r.byte()
                val bases = List(r.varint()) { r.string() }
                m.getOrPut(inflected) { mutableListOf() }.addAll(bases.filter { it !in (m[inflected] ?: emptyList<String>()) })
            }
            m
        }.also { exceptions = it }
    }

    /** The word numbered [id]: as written ("French") or its key. */
    private fun wordAt(id: Int): String = lemmaBlock(id / perBlock).let { it.display[id % perBlock] ?: it.keys[id % perBlock] }

    /** Where [key] is: (block, index in it), or null. */
    private fun find(key: String): Pair<Int, Int>? {
        var lo = 0; var hi = lemmaKeys.size - 1
        if (hi < 0 || key < lemmaKeys[0]) return null
        while (lo < hi) { val mid = (lo + hi + 1) ushr 1; if (lemmaKeys[mid] <= key) lo = mid else hi = mid - 1 }
        val i = lemmaBlock(lo).keys.indexOf(key)
        return if (i < 0) null else lo to i
    }

    fun contains(word: String): Boolean = find(normalise(word)) != null

    // ------------------------------------------------------------------ look-up

    /**
     * Looks [raw] up: as written, then as its base form (an irregular form from WordNet's lists,
     * then regular endings undone, as WordNet's morphy does), then with hyphens as spaces and the
     * other way round. Null when nothing is found.
     */
    fun lookup(raw: String): Entry? {
        val q = normalise(raw)
        if (q.isEmpty()) return null
        val all = candidates(q)
        for (key in all) {
            val (block, i) = find(key) ?: continue
            val lb = lemmaBlock(block)
            val id = block * perBlock + i
            val flat = lb.parts[i]
            val parts = ArrayList<Part>()
            var p = 0
            while (p < flat.size) {
                val pos = Pos.entries[flat[p]]; val n = flat[p + 1]; p += 2
                val list = (0 until n).map { k ->
                    val s = rawSense(flat[p + k])
                    val words = vocabulary()
                    Sense(
                        definition = s.def.joinToString("") { words[it] }.trim(),
                        example = s.ex.takeIf { it.isNotEmpty() }?.joinToString("") { words[it] }?.trim(),
                        synonyms = s.words.filter { it != id }.map(::wordAt),
                        antonyms = s.antonyms.map(::wordAt),
                    )
                }
                p += n
                parts += Part(pos, list)
            }
            val word = lb.display[i] ?: lb.keys[i]
            val also = all.filter { it != key && it.replace('-', ' ') != key.replace('-', ' ') }.mapNotNull { k -> find(k)?.let { (b, j) -> lemmaBlock(b).let { it.display[j] ?: it.keys[j] } } }.distinct().take(3)
            return Entry(word, raw.trim().takeIf { normalise(it) != key }, parts, also)
        }
        return null
    }

    /** Words near [raw] in the dictionary's order (sharing its opening letters), for "nothing found". */
    fun nearby(raw: String, n: Int = 6): List<String> {
        val q = normalise(raw)
        if (q.length < 2) return emptyList()
        var lo = 0; var hi = lemmaKeys.size - 1
        while (lo < hi) { val mid = (lo + hi + 1) ushr 1; if (lemmaKeys[mid] <= q) lo = mid else hi = mid - 1 }
        val keys = (maxOf(0, lo - 1)..minOf(lemmaKeys.size - 1, lo + 1)).flatMap { lemmaBlock(it).keys.asList() }
        val prefix = q.take(maxOf(2, q.length - 2))
        val at = keys.indexOfFirst { it >= q }.let { if (it < 0) keys.size else it }
        return (keys.subList(maxOf(0, at - n), minOf(keys.size, at + n)))
            .filter { it.startsWith(prefix) && ' ' !in it && it != q }
            .sortedBy { kotlin.math.abs(it.length - q.length) }
            .take(n)
    }

    private fun candidates(q: String): List<String> {
        val out = LinkedHashSet<String>()
        out += q
        exceptionList()[q]?.let { out += it }
        for ((suffix, ending) in ENDINGS) if (q.length > suffix.length + 1 && q.endsWith(suffix)) {
            val stem = q.dropLast(suffix.length)
            out += stem + ending
            // A doubled last letter (running, stopped, bigger): the word has one.
            if (ending.isEmpty() && suffix in DOUBLING && stem.length > 2 && stem.last() == stem[stem.length - 2] && stem.last() !in "aeiouls") out += stem.dropLast(1)
        }
        // "Mother-in-law" and "mother in law"; "ice cream" and "ice-cream".
        if ('-' in q) out += q.replace('-', ' ')
        if (' ' in q) out += q.replace(' ', '-')
        return out.toList()
    }

    companion object {
        const val ASSET = "dictionary/wordnet.rhd"

        /** WordNet's own credit, as its licence asks it be kept with the data. */
        const val CREDIT = "Definitions and synonyms from WordNet 3.0, © 2006 Princeton University."

        /** Regular endings undone, longest first (nouns, verbs and adjectives together, as morphy's rules). */
        private val ENDINGS = listOf(
            "ches" to "ch", "shes" to "sh", "sses" to "ss", "ies" to "y", "ses" to "s", "xes" to "x", "zes" to "z", "men" to "man",
            "ing" to "e", "ing" to "", "est" to "e", "est" to "", "ed" to "e", "ed" to "", "er" to "e", "er" to "", "es" to "e", "es" to "", "s" to "",
        )

        private val DOUBLING = setOf("ing", "ed", "er", "est")

        /** Lower case, curly apostrophes made straight, spaces closed up, and the punctuation around a selected word left off. */
        fun normalise(raw: String): String = raw.trim().replace('’', '\'').replace('‘', '\'')
            .trim { !it.isLetterOrDigit() && it != '\'' }.trim('\'')
            .lowercase().replace(Regex("\\s+"), " ").removeSuffix("'s")

        @Volatile private var shared: Dictionary? = null

        /**
         * The app's dictionary, opened once (call off the main thread). The asset is stored
         * uncompressed in the APK, so it is mapped rather than read; where it can't be (a compressed
         * asset, tests), it is read into memory.
         */
        fun get(context: Context): Dictionary = shared ?: synchronized(this) {
            shared ?: open(context.applicationContext).also { shared = it }
        }

        private fun open(context: Context): Dictionary {
            val mapped = runCatching {
                context.assets.openFd(ASSET).use { fd ->
                    java.io.FileInputStream(fd.fileDescriptor).channel.use { ch -> ch.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length) }
                }
            }.getOrNull()
            return Dictionary(mapped ?: ByteBuffer.wrap(context.assets.open(ASSET).use { it.readBytes() }))
        }

        /** For tests: a dictionary from the file's bytes. */
        fun from(bytes: ByteArray): Dictionary = Dictionary(ByteBuffer.wrap(bytes))
    }
}
