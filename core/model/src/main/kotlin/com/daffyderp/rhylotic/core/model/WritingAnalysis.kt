package com.daffyderp.rhylotic.core.model

/**
 * The Writing tools sheet's numbers for a note: how readable its prose is (Flesch reading ease,
 * Flesch–Kincaid grade, sentence and word lengths), which sentences run long (with where they are
 * in the text, to highlight them), and which words it leans on most (leaving out common words).
 *
 * Only prose counts: front matter, code, maths, tables, headings, picture lines, link addresses,
 * HTML tags, tags and Markdown's own marks are left out, but every offset is still the raw text's,
 * so a sentence found here can be marked in the editor as it stands. Each list item, quote line and
 * paragraph ends a sentence even without a full stop (a list of short items reads as short
 * sentences, not as one long one). Pure work on a string: run it off the main thread.
 */
object WritingAnalysis {
    /** A sentence: where it is in the raw text (end exclusive) and its words. */
    data class Sentence(val start: Int, val end: Int, val words: Int)

    /** A word and how often it stands; [word] as written (lower case, unless it is never written so: "Ada"). */
    data class WordCount(val word: String, val count: Int)

    data class Result(
        val sentences: List<Sentence>,
        val words: Int,
        val syllables: Int,
        val letters: Int,
        /** Every word counted, common words left out, most used first (then alphabetical). */
        val frequent: List<WordCount>,
    ) {
        val averageSentence: Double get() = if (sentences.isEmpty()) 0.0 else words.toDouble() / sentences.size
        val averageWordLetters: Double get() = if (words == 0) 0.0 else letters.toDouble() / words
        val syllablesPerWord: Double get() = if (words == 0) 0.0 else syllables.toDouble() / words
        /** Flesch reading ease: 206.835 − 1.015 × words per sentence − 84.6 × syllables per word (higher is easier). Null with no words. */
        val readingEase: Double? get() = if (words == 0 || sentences.isEmpty()) null else 206.835 - 1.015 * averageSentence - 84.6 * syllablesPerWord
        /** Flesch–Kincaid grade level: 0.39 × words per sentence + 11.8 × syllables per word − 15.59. */
        val grade: Double? get() = if (words == 0 || sentences.isEmpty()) null else 0.39 * averageSentence + 11.8 * syllablesPerWord - 15.59
        val longest: Sentence? get() = sentences.maxByOrNull { it.words }
        fun longSentences(over: Int): List<Sentence> = sentences.filter { it.words > over }
    }

    /** The plain-language name of a reading-ease score, as Flesch's own table bands it. */
    fun band(ease: Double): String = when {
        ease >= 90 -> "Very easy"
        ease >= 80 -> "Easy"
        ease >= 70 -> "Fairly easy"
        ease >= 60 -> "Plain English"
        ease >= 50 -> "Fairly difficult"
        ease >= 30 -> "Difficult"
        else -> "Very difficult"
    }

    /** The default line between an ordinary sentence and a long one, in words. */
    const val LONG_SENTENCE = 25

    fun analyse(md: String): Result {
        val prose = proseOf(md)
        val sentences = ArrayList<Sentence>()
        var words = 0; var syllables = 0; var letters = 0
        val counts = HashMap<String, Int>()
        /** How a word is shown: its capitalised form only while it has never been seen in lower case. */
        val shown = HashMap<String, String>()
        for (block in blocks(prose)) {
            var sStart = -1; var sWords = 0; var lastWordEnd = -1
            var i = block.first
            fun endSentence() {
                if (sWords > 0 && sStart >= 0) sentences += Sentence(sStart, lastWordEnd, sWords)
                sStart = -1; sWords = 0
            }
            while (i < block.last) {
                val c = prose[i]
                if (isWordChar(c)) {
                    val a = i
                    while (i < block.last && (isWordChar(prose[i]) || (isApostrophe(prose[i]) && i + 1 < block.last && isWordChar(prose[i + 1])) ||
                            (prose[i] == '-' && i + 1 < block.last && prose[i + 1].isLetter() && i > a && prose[i - 1].isLetter()))) i++
                    // A hyphenated word ("well-known") is one word here.
                    val w = prose.substring(a, i)
                    if (sStart < 0) {
                        // An opening quote or bracket just before belongs to the sentence.
                        var b = a
                        while (b > block.first && prose[b - 1] in OPENERS) b--
                        sStart = b
                    }
                    sWords++; words++
                    lastWordEnd = i
                    val lettersOnly = w.count { it.isLetter() }
                    letters += lettersOnly
                    syllables += syllablesIn(w)
                    if (lettersOnly >= 3 && !w.any { it.isDigit() }) {
                        val key = w.lowercase().replace('’', '\'').removeSuffix("'s").removeSuffix("'")
                        if (key.length >= 3 && key !in STOP) {
                            counts[key] = (counts[key] ?: 0) + 1
                            val form = w.replace('’', '\'').removeSuffix("'s").removeSuffix("'")
                            if (form == key) shown[key] = key else shown.putIfAbsent(key, form)
                        }
                    }
                    continue
                }
                if (c == '.' || c == '!' || c == '?' || c == '…') {
                    // Runs of marks ("?!", "...") end once; a full stop inside a number or after an abbreviation doesn't end.
                    var j = i
                    while (j < block.last && (prose[j] == '.' || prose[j] == '!' || prose[j] == '?' || prose[j] == '…')) j++
                    val next = if (j < block.last) prose[j] else ' '
                    val ends = sWords > 0 && (next.isWhitespace() || next in CLOSERS) && !(c == '.' && j == i + 1 && abbreviationBefore(prose, i))
                    if (ends) {
                        var k = j
                        while (k < block.last && prose[k] in CLOSERS) k++
                        lastWordEnd = k
                        endSentence()
                    }
                    i = j
                    continue
                }
                i++
            }
            endSentence()
        }
        val frequent = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { WordCount(shown[it.key] ?: it.key, it.value) }
        return Result(sentences, words, syllables, letters, frequent)
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit()
    private fun isApostrophe(c: Char) = c == '\'' || c == '’'
    private val OPENERS = setOf('"', '“', '‘', '\'', '(', '[', '«')
    private val CLOSERS = setOf('"', '”', '’', '\'', ')', ']', '»', '*', '_')

    private val ABBREVIATIONS = setOf("mr", "mrs", "ms", "dr", "st", "prof", "sr", "jr", "vs", "etc", "eg", "ie", "no", "vol", "fig", "approx", "mt", "ft", "lt", "col", "gen", "rev", "co", "inc", "ltd")

    /** Whether the full stop at [i] closes an abbreviation (Mr. Dr. e.g.) or a single initial (J. R.). */
    private fun abbreviationBefore(t: String, i: Int): Boolean {
        var a = i
        while (a > 0 && (t[a - 1].isLetter() || t[a - 1] == '.')) a--
        val w = t.substring(a, i).replace(".", "").lowercase()
        if (w.isEmpty()) return false
        if (w in ABBREVIATIONS) return true
        // A single capital initial ("J. R. R. Tolkien"), not the word "I" ending a sentence.
        return w.length == 1 && t[i - 1].isUpperCase() && t[i - 1] != 'I'
    }

    /**
     * Syllables in [word], by the usual English rules of thumb: groups of vowels (y counting), less a
     * silent final e (but not -le after a consonant), -ed after anything but t or d, and -es after
     * anything but a hissing sound. At least one. Figures count as one.
     */
    fun syllablesIn(word: String): Int {
        val w = word.lowercase().filter { it in 'a'..'z' }
        if (w.isEmpty()) return 1
        if (w.length <= 3) return 1
        var n = 0
        var prevVowel = false
        for (c in w) {
            val v = c in "aeiouy"
            if (v && !prevVowel) n++
            prevVowel = v
        }
        if (w.endsWith("e") && !w.endsWith("le") && !w.endsWith("ee") && !w.endsWith("ye") && n > 1) n--
        else if (w.endsWith("le") && w.length > 2 && w[w.length - 3] in "aeiouy" && n > 1) n--
        if (w.endsWith("ed") && w.length > 3 && w[w.length - 3] !in "td" && w[w.length - 3] !in "aeiouy" && n > 1) n--
        if (w.endsWith("es") && w.length > 3 && !w.endsWith("ses") && !w.endsWith("zes") && !w.endsWith("ches") && !w.endsWith("shes") && !w.endsWith("xes") &&
            !w.endsWith("ges") && !w.endsWith("ces") && w[w.length - 3] !in "aeiouy" && n > 1) n--
        return n.coerceAtLeast(1)
    }

    /**
     * The note with everything but prose blanked to spaces (newlines kept), so every offset is the
     * note's own. A heading, table or picture line goes whole; list, quote and task markers, link
     * addresses, HTML tags, footnote marks, tags and emphasis marks go, their words staying.
     */
    fun proseOf(md: String): String {
        val c = md.toCharArray()
        fun blank(a: Int, b: Int) { for (k in a until minOf(b, c.size)) if (c[k] != '\n') c[k] = ' ' }
        val fm = Markdown.frontMatterBlock(md)
        if (fm.isNotEmpty()) blank(0, fm.length)
        var lineStart = fm.length
        var inFence: String? = null
        var inMath = false
        while (lineStart <= md.length) {
            val lineEnd = md.indexOf('\n', lineStart).let { if (it < 0) md.length else it }
            val line = md.substring(lineStart, lineEnd)
            val t = line.trimStart()
            val fence = when { t.startsWith("```") -> "```"; t.startsWith("~~~") -> "~~~"; else -> null }
            when {
                inFence != null -> { blank(lineStart, lineEnd); if (fence == inFence) inFence = null }
                fence != null -> { blank(lineStart, lineEnd); inFence = fence }
                inMath -> { blank(lineStart, lineEnd); if (t.trimEnd().endsWith("$$")) inMath = false }
                t.startsWith("$$") -> { blank(lineStart, lineEnd); if (!(t.length > 2 && t.trimEnd().endsWith("$$") && t.trimEnd().length >= 4)) inMath = true }
                t.startsWith("#") && HEADING.matches(t) -> blank(lineStart, lineEnd)
                t.startsWith("|") -> blank(lineStart, lineEnd)
                t.startsWith("![") || t.startsWith("<!--") -> blank(lineStart, lineEnd)
                t == "---" || t == "***" || t == "___" -> blank(lineStart, lineEnd)
                else -> {
                    // Block markers at the line's start: quotes, callout heads, list bullets, numbers, task boxes.
                    var k = lineStart + (line.length - t.length)
                    while (true) {
                        val rest = md.substring(k, lineEnd)
                        val m = BLOCK_MARK.find(rest)?.takeIf { it.range.first == 0 && it.value.isNotEmpty() } ?: break
                        blank(k, k + m.value.length); k += m.value.length
                    }
                    val callout = CALLOUT.find(md.substring(k.coerceAtMost(lineEnd), lineEnd))
                    if (callout != null && callout.range.first == 0) blank(k, k + callout.value.length)
                }
            }
            if (lineEnd >= md.length) break
            lineStart = lineEnd + 1
        }
        val s = String(c)
        // Inline: code and maths go whole; links keep their words; marks and tags go.
        for (m in INLINE_CODE.scan(s)) blank(m.range.first, m.range.last + 1)
        for (m in IMAGE.scan(s)) blank(m.range.first, m.range.last + 1)
        for (m in LINK.scan(s)) {
            val g = m.groups[1]!!
            blank(m.range.first, g.range.first); blank(g.range.last + 1, m.range.last + 1)
        }
        for (m in WIKI.scan(s)) {
            val shown = m.groups[2] ?: m.groups[1]!!
            blank(m.range.first, shown.range.first); blank(shown.range.last + 1, m.range.last + 1)
        }
        for (m in BARE_URL.scan(s)) blank(m.range.first, m.range.last + 1)
        for (m in HTML_TAG.scan(s)) blank(m.range.first, m.range.last + 1)
        for (m in FOOTNOTE.scan(s)) blank(m.range.first, m.range.last + 1)
        for (m in TAG.scan(s)) blank(m.range.first, m.range.last + 1)
        for (m in BLOCK_ID.scan(s)) blank(m.range.first, m.range.last + 1)
        for (k in c.indices) if (c[k] == '*' || c[k] == '=' && (k + 1 < c.size && c[k + 1] == '=' || k > 0 && c[k - 1] == '=') || c[k] == '~' && (k + 1 < c.size && c[k + 1] == '~' || k > 0 && c[k - 1] == '~')) c[k] = ' '
        // Underscores as emphasis (not inside words, as snake_case would have them).
        for (k in c.indices) if (c[k] == '_' && (k == 0 || !c[k - 1].isLetterOrDigit() || k + 1 >= c.size || !c[k + 1].isLetterOrDigit())) c[k] = ' '
        return String(c)
    }

    /**
     * Where sentences can't run on: each paragraph, and each list item or quote line on its own.
     * As ranges of [prose] (first inclusive, last exclusive).
     */
    private fun blocks(prose: String): List<IntRange> {
        val out = ArrayList<IntRange>()
        var start = -1
        var lineStart = 0
        var prevBlank = true
        while (lineStart <= prose.length) {
            val lineEnd = prose.indexOf('\n', lineStart).let { if (it < 0) prose.length else it }
            val blankLine = prose.substring(lineStart, lineEnd).isBlank()
            // A line whose marker was blanked (its text starts later than the raw line's indent) starts its own block.
            val itemStart = !blankLine && lineStart < prose.length && prose[lineStart] == ' ' && isItemLine(prose, lineStart, lineEnd)
            if (blankLine) {
                if (start >= 0) { out += start until lineStart; start = -1 }
            } else if (start < 0 || prevBlank || itemStart) {
                if (start >= 0) out += start until lineStart
                start = lineStart
            }
            prevBlank = blankLine
            if (lineEnd >= prose.length) break
            lineStart = lineEnd + 1
        }
        if (start >= 0) out += start until prose.length
        return out.map { it.first..(it.last + 1) }
    }

    /** A line that began with a list, quote or task marker, now blanked by [proseOf]. */
    private fun isItemLine(prose: String, a: Int, b: Int): Boolean {
        // Two or more leading blanks where a marker stood ("- ", "> ", "1. "): treat as its own item.
        var k = a
        while (k < b && prose[k] == ' ') k++
        return k - a >= 2
    }

    private val HEADING = Regex("^#{1,6}(\\s.*)?$")
    private val BLOCK_MARK = Regex("^(>\\s?|[-*+]\\s+\\[[ xX]]\\s+|[-*+]\\s+|\\d{1,9}[.)]\\s+)")
    private val CALLOUT = Regex("^\\[![A-Za-z-]+][+-]?")
    private val INLINE_CODE = Regex("`[^`\\n]*`|\\$[^$\\n]+\\$")
    private val IMAGE = Regex("!\\[[^\\]\\n]*]\\([^)\\n]*\\)")
    private val LINK = Regex("\\[([^\\]\\n]+)]\\([^)\\n]*\\)")
    private val WIKI = Regex("!?\\[\\[([^\\]|#^\\n]+)(?:[#^][^\\]|\\n]*)?(?:\\|([^\\]\\n]*))?]]")
    private val BARE_URL = Regex("\\bhttps?://\\S+")
    private val HTML_TAG = Regex("</?[A-Za-z][^>\\n]*>")
    private val FOOTNOTE = Regex("\\[\\^[^\\]\\n]*]:?")
    private val TAG = Regex("(?<![\\w/&#])#[\\p{L}\\p{N}_][\\p{L}\\p{N}_/-]*")
    private val BLOCK_ID = Regex("\\s\\^[A-Za-z0-9-]+$", RegexOption.MULTILINE)

    /** Common English words, left out of the frequency list (articles, pronouns, auxiliaries, prepositions, conjunctions). */
    val STOP: Set<String> = """
        a about above after again against all also am an and any are aren't as at be because been before being below between both but by
        can can't cannot could couldn't did didn't do does doesn't doing don't down during each few for from further get got had hadn't has hasn't
        have haven't having he he'd he'll he's her here here's hers herself him himself his how how's i i'd i'll i'm i've if in into is isn't it
        it's its itself just let's like me more most mustn't my myself no nor not now of off on once one only or other ought our ours ourselves out
        over own same shan't she she'd she'll she's should shouldn't so some such than that that's the their theirs them themselves then there
        there's these they they'd they'll they're they've this those through to too under until up upon us very was wasn't we we'd we'll we're
        we've were weren't what what's when when's where where's which while who who's whom why why's will with won't would wouldn't yet you
        you'd you'll you're you've your yours yourself yourselves said says say back even still well much many may might must shall into onto
        than though although whether either neither every went go goes going come came make made
    """.trim().split(Regex("\\s+")).toSet()
}
