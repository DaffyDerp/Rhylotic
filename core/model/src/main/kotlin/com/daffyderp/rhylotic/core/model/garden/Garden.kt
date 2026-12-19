package com.daffyderp.rhylotic.core.model.garden

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The Garden's plant model, ported from Libraries 2 (www/garden/garden.js) so a note imported
 * from there grows into the same plant: same species, leaf, petal count, lean, colour, size,
 * stage, buds and seed pods. Pinned against Libraries 2's own code by tools/l2_garden.js.
 */
object Garden {
    // --- Hashing: FNV-1a 64 over UTF-8, finished with SplitMix64, as Libraries 2 did with BigInt.
    private const val GOLDEN = 0x9e3779b97f4a7c15uL
    private fun mix64(z0: ULong): ULong {
        var z = (z0 xor (z0 shr 30)) * 0xbf58476d1ce4e5b9uL
        z = (z xor (z shr 27)) * 0x94d049bb133111ebuL
        return z xor (z shr 31)
    }

    fun hash64(s: String): ULong {
        var h = 0xcbf29ce484222325uL
        for (b in s.toByteArray(Charsets.UTF_8)) { h = h xor (b.toInt() and 255).toULong(); h *= 0x100000001b3uL }
        return mix64(h + GOLDEN)
    }

    /** Libraries 2's seeded random numbers (SplitMix64). */
    class Rng(seed: ULong) {
        private var s = seed
        fun next64(): ULong { s += GOLDEN; return mix64(s) }
        fun float(): Double = (next64() shr 11).toDouble() / 9007199254740992.0
        fun int(n: Int): Int = floor(float() * n).toInt()
        fun range(a: Double, b: Double): Double = a + float() * (b - a)
        val state: ULong get() = s
    }

    // --- Species, in Libraries 2's order (the hash picks by index).
    data class Species(
        val id: String, val name: String, val petals: IntRange, val leaves: List<String>,
        val bloom: String, val bud: String, val fruit: String, val dormant: String,
    )

    val species: List<Species> = listOf(
        Species("fern", "Fern", 6..9, listOf("frond", "lacy"), "bright new fronds unfurling", "tight fiddlehead curl", "spore dots under the fronds", "fronds folded in"),
        Species("tulip", "Bulb flower", 5..6, listOf("blade", "wide-blade"), "one big open cup", "closed green-tipped bud", "round seed pod", "petals closed"),
        Species("sunflower", "Sunflower", 14..20, listOf("heart", "broad"), "wide head with a ring of rays", "green star-shaped bud", "seed-filled head", "head closed"),
        Species("shrub", "Shrub", 5..5, listOf("round", "oval"), "small five-petal flowers over the leaves", "tiny round buds", "berries", "leaves gathered close"),
        Species("tree", "Small tree", 5..5, listOf("round", "oval", "pointed"), "blossom over the canopy", "pale buds on the canopy", "round fruit", "canopy drawn in"),
        Species("vine", "Climbing vine", 5..5, listOf("heart", "ivy"), "trumpet flowers", "slim closed trumpets", "small grape bunches", "trumpets closed"),
        Species("succulent", "Rosette", 7..10, listOf("thick", "pointed-thick"), "a flower stalk from the middle", "a short closed stalk", "plump offsets", "rosette closed up"),
        Species("grass", "Grass tuft", 7..11, listOf("blade", "fine"), "feathery plumes", "slim closed plume", "seed heads", "blades upright"),
        Species("daisy", "Daisy clump", 10..14, listOf("lobed", "round"), "open rays round a center", "small round bud", "fluffy seed head", "rays folded up"),
        Species("lavender", "Flower spike", 3..5, listOf("broad", "oval"), "tall spikes of bells", "closed spikes", "dry seed capsules", "spikes closed"),
        Species("mushroom", "Mushroom cluster", 3..5, listOf("cap", "flat-cap"), "caps open wide and spotted", "small closed caps", "little puffballs", "caps closed"),
        Species("bellflower", "Bellflower", 5..5, listOf("oval", "pointed"), "open hanging bells", "closed bells", "round capsules", "bells closed"),
    )
    private val meadowSpecies = listOf("daisy", "bellflower", "tulip", "lavender")
    fun speciesById(id: String) = species.first { it.id == id }

    // --- Tuning, as Libraries 2 had it.
    private const val WORDS_FULL = 600.0
    private const val AGE_FULL_DAYS = 60.0
    private const val LINKS_FULL = 6.0
    private const val DONE_FULL = 4.0
    private const val YOUNG = 0.18
    private const val MATURE = 0.5
    private const val LEAN = 6.0
    const val BLOOM_DAYS = 7
    const val DORMANT_DAYS = 90
    const val MAX_BUDS = 6
    const val MAX_FRUIT = 6
    private const val DAY = 86_400_000L

    enum class Kind { PLANT, POT, MEADOW, ORCHARD }
    enum class Stage { SPROUT, YOUNG, MATURE }
    enum class State(val label: String) { BLOOMING("blooming"), RESTING("resting"), SPROUTING("sprouting"), GROWING("growing") }

    /** What a note contributes. [words] defaults to length / 6 as in Libraries 2. */
    data class Input(
        val id: String, val createdAt: Long, val updatedAt: Long, val words: Int? = null, val length: Int = 0,
        val links: Int = 0, val openTasks: Int = 0, val doneTasks: Int = 0,
        val favorite: Boolean = false, val daily: Boolean = false, val inCollection: Boolean = false,
    )

    data class Plant(
        val id: String, val seed: ULong, val kind: Kind, val species: Species, val leaf: String, val petals: Int,
        val lean: Double, val hue: Int, val scale: Double, val growth: Double, val words: Int, val stage: Stage,
        val sturdy: Int, val bloom: Boolean, val dormant: Boolean, val buds: Int, val fruit: Int,
        val openTasks: Int, val doneTasks: Int, val links: Int, val state: State, val layoutState: ULong,
    ) {
        /** Everything that changes the drawing; two plants with the same key look the same. */
        val visualKey: String get() = listOf(seed, kind, species.id, leaf, petals, lean, hue, scale, stage, sturdy, if (bloom) 1 else 0, buds, fruit, if (dormant) 1 else 0).joinToString("|")
        /** One line for the info card. */
        val looks: String get() = when (state) {
            State.BLOOMING -> species.bloom
            State.RESTING -> species.dormant
            State.SPROUTING -> "a new sprout"
            State.GROWING -> if (buds > 0) species.bud else "leafing out"
        }
    }

    private fun clamp(v: Double, lo: Double, hi: Double) = max(lo, min(hi, v))
    private fun round2(v: Double) = Math.round(v * 100) / 100.0

    fun growth(words: Int, ageMs: Long, links: Int, done: Int): Double {
        fun part(a: Double, full: Double) = clamp(a / full, 0.0, 1.0)
        return clamp(
            0.6 * sqrt(part(words.toDouble(), WORDS_FULL)) + 0.15 * part(ageMs.toDouble() / DAY, AGE_FULL_DAYS) +
                0.17 * part(links.toDouble(), LINKS_FULL) + 0.08 * part(done.toDouble(), DONE_FULL),
            0.0, 1.0,
        )
    }

    fun size(g: Double, stage: Stage): Double {
        val (lo, hi) = when (stage) { Stage.SPROUT -> 0.42 to 0.5; Stage.YOUNG -> 0.6 to 0.8; Stage.MATURE -> 0.88 to 1.0 }
        val start = when (stage) { Stage.SPROUT -> 0.0; Stage.YOUNG -> YOUNG; Stage.MATURE -> MATURE }
        val end = when (stage) { Stage.SPROUT -> YOUNG; Stage.YOUNG -> MATURE; Stage.MATURE -> 1.0 }
        return lo + (hi - lo) * clamp((g - start) / max(1e-6, end - start), 0.0, 1.0)
    }

    /**
     * The identity key: Libraries 2's own note id for imported notes (stored as "l2:<id>"),
     * so they keep the plant they had there.
     */
    fun identityKey(noteId: String): String = noteId.removePrefix("l2:")

    fun describe(n: Input, now: Long): Plant {
        val seed = hash64(identityKey(n.id))
        val rng = Rng(seed)
        val family = rng.int(species.size)
        val leafRoll = rng.float(); val petalRoll = rng.float()
        val lean = rng.range(-LEAN, LEAN)
        val hue = rng.int(12)
        val kind = when { n.favorite -> Kind.POT; n.daily -> Kind.MEADOW; n.inCollection -> Kind.ORCHARD; else -> Kind.PLANT }
        val sp = when (kind) {
            Kind.ORCHARD -> speciesById("tree")
            Kind.MEADOW -> speciesById(meadowSpecies[family % meadowSpecies.size])
            else -> species[family]
        }
        val leaf = sp.leaves[floor(leafRoll * sp.leaves.size).toInt()]
        val petals = sp.petals.first + floor(petalRoll * (sp.petals.last - sp.petals.first + 1)).toInt()
        val words = max(0, n.words ?: Math.round(max(0, n.length) / 6.0).toInt())
        val age = max(0L, now - n.createdAt)
        val g = growth(words, age, n.links, max(0, n.doneTasks))
        val stage = if (g < YOUNG) Stage.SPROUT else if (g < MATURE) Stage.YOUNG else Stage.MATURE
        val bloom = now - n.updatedAt <= BLOOM_DAYS * DAY
        val dormant = !bloom && now - n.updatedAt > DORMANT_DAYS * DAY
        val state = when { bloom -> State.BLOOMING; dormant -> State.RESTING; stage == Stage.SPROUT -> State.SPROUTING; else -> State.GROWING }
        return Plant(
            id = n.id, seed = seed, kind = kind, species = sp, leaf = leaf, petals = petals,
            lean = round2(lean), hue = hue, scale = round2(size(g, stage)), growth = round2(g), words = words, stage = stage,
            sturdy = if (n.links >= 8) 2 else if (n.links >= 3) 1 else 0, bloom = bloom, dormant = dormant,
            buds = min(max(0, n.openTasks), MAX_BUDS), fruit = min(max(0, n.doneTasks), MAX_FRUIT),
            openTasks = max(0, n.openTasks), doneTasks = max(0, n.doneTasks), links = n.links, state = state, layoutState = rng.state,
        )
    }

    private fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

    /** TalkBack's reading of a plant, as Libraries 2 worded it. */
    fun label(p: Plant, title: String): String = buildList {
        add(title.ifBlank { "Untitled" }); add(p.state.label); add(count(p.links, "link", "links"))
        if (p.openTasks > 0) add(count(p.openTasks, "bud", "buds"))
        if (p.doneTasks > 0) add(count(p.doneTasks, "seed pod", "seed pods"))
    }.joinToString(", ")

    // --- Text measures, as Libraries 2 counted them.
    private val frontMatter = Regex("^---\n[\\s\\S]*?\n---\n?")
    private val fenceLine = Regex("^(```|~~~).*$", RegexOption.MULTILINE)
    private val image = Regex("!\\[[^\\]]*\\]\\([^)]*\\)")
    private val aliasLink = Regex("\\[\\[([^\\]|]+)\\|([^\\]]+)\\]\\]")
    private val wikiLink = Regex("\\[\\[([^\\]]+)\\]\\]")
    private val mdLink = Regex("\\[([^\\]]*)\\]\\([^)]*\\)")
    private val blockMark = Regex("^\\s*(#{1,6}\\s|>\\s?|[-*+]\\s+(\\[[ xX]\\]\\s*)?|\\d+[.)]\\s+)", RegexOption.MULTILINE)
    private val inlineMark = Regex("[*_~=`]+")
    private val field = Regex("\\[[a-z]+::[^\\]]*\\]", RegexOption.IGNORE_CASE)
    private val word = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}'’-]*")
    private val task = Regex("^\\s*(?:[-*+]|\\d+[.)])\\s+\\[([ xX])\\]")
    private val fence = Regex("^\\s*(```|~~~)")

    fun plainText(body: String): String = body.replaceFirst(frontMatter, "").replace(fenceLine, "").replace(image, "")
        .replace(aliasLink, "$2").replace(wikiLink, "$1").replace(mdLink, "$1").replace(blockMark, "").replace(inlineMark, "").replace(field, "")

    fun wordCount(plain: String): Int = word.findAll(plain).count()

    /** Open and done checkboxes outside code fences. */
    fun taskCounts(body: String): Pair<Int, Int> {
        var open = 0; var done = 0; var inFence = false
        for (line in body.split('\n')) {
            if (fence.containsMatchIn(line)) { inFence = !inFence; continue }
            if (inFence) continue
            task.find(line)?.let { if (it.groupValues[1] == " ") open++ else done++ }
        }
        return open to done
    }

    // --- Sky: time of day, season and weather (the same weather every phone sees on a given day).
    enum class TimeOfDay { MORNING, DAY, EVENING, NIGHT }
    enum class Season { SPRING, SUMMER, AUTUMN, WINTER }
    enum class Weather { CLEAR, RAIN, SNOW }

    fun timeOfDay(hour: Int, minute: Int): TimeOfDay {
        val h = hour + minute / 60.0
        return when { h >= 5 && h < 9 -> TimeOfDay.MORNING; h >= 9 && h < 17 -> TimeOfDay.DAY; h >= 17 && h < 20.5 -> TimeOfDay.EVENING; else -> TimeOfDay.NIGHT }
    }

    /** [month] 1–12. */
    fun season(month: Int, southern: Boolean = false): Season {
        val m = if (southern) (month - 1 + 6) % 12 else month - 1
        return when (m) { in 2..4 -> Season.SPRING; in 5..7 -> Season.SUMMER; in 8..10 -> Season.AUTUMN; else -> Season.WINTER }
    }

    private fun wetChance(s: Season) = when (s) { Season.SPRING -> 0.27; Season.SUMMER -> 0.12; Season.AUTUMN -> 0.27; Season.WINTER -> 0.18 }

    fun weather(year: Int, month: Int, day: Int, southern: Boolean = false): Weather {
        val s = season(month, southern)
        val rng = Rng(hash64("weather:%04d-%02d-%02d".format(year, month, day)))
        return if (rng.float() < wetChance(s)) { if (s == Season.WINTER && rng.float() < 0.45) Weather.SNOW else Weather.RAIN } else Weather.CLEAR
    }
}
