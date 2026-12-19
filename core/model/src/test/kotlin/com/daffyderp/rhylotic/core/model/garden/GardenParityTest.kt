package com.daffyderp.rhylotic.core.model.garden

import org.junit.Assert.assertEquals
import org.junit.Test

/** Vectors from Libraries 2's own garden code (node tools/l2_garden.js garden.js). */
class GardenParityTest {
    private val now = 1797595200000L // 2026-12-18 12:00 UTC

    @Test fun hashesMatchLibraries2() {
        assertEquals("14087677454934409008", Garden.hash64("").toString())
        assertEquals("6857225946766476583", Garden.hash64("a").toString())
        assertEquals("6606165266220292521", Garden.hash64("n1").toString())
        assertEquals("14331886121106346900", Garden.hash64("l2-note-7").toString())
        assertEquals("10662455616277862549", Garden.hash64("Ünïcode ✿").toString())
        assertEquals("295472058912458567", Garden.hash64("weather:2026-12-18").toString())
    }

    @Test fun plantsMatchLibraries2() {
        Garden.describe(Garden.Input(id = "n1", createdAt = 1797595200000L, updatedAt = 1797595200000L, words = 0), now).let { p ->
            assertEquals("plant bellflower oval 5 -1.99 4 0.42 0.0 sprout 0 true false 0 0 blooming", listOf(p.kind.name.lowercase(), p.species.id, p.leaf, p.petals, p.lean, p.hue, p.scale, p.growth, p.stage.name.lowercase(), p.sturdy, p.bloom, p.dormant, p.buds, p.fruit, p.state.label).joinToString(" "))
            assertEquals("Title, blooming, 0 links", Garden.label(p, "Title"))
        }
        Garden.describe(Garden.Input(id = "n2", createdAt = 1795867200000L, updatedAt = 1795003200000L, words = 120, links = 2, openTasks = 3), now).let { p ->
            assertEquals("plant bellflower oval 5 4.16 0 0.72 0.37 young 0 false false 3 0 growing", listOf(p.kind.name.lowercase(), p.species.id, p.leaf, p.petals, p.lean, p.hue, p.scale, p.growth, p.stage.name.lowercase(), p.sturdy, p.bloom, p.dormant, p.buds, p.fruit, p.state.label).joinToString(" "))
            assertEquals("Title, growing, 2 links, 3 buds", Garden.label(p, "Title"))
        }
        Garden.describe(Garden.Input(id = "n3", createdAt = 1763035200000L, updatedAt = 1780315200000L, words = 900, links = 9, openTasks = 1, doneTasks = 7), now).let { p ->
            assertEquals("plant fern lacy 6 5.87 5 1.0 1.0 mature 2 false true 1 6 resting", listOf(p.kind.name.lowercase(), p.species.id, p.leaf, p.petals, p.lean, p.hue, p.scale, p.growth, p.stage.name.lowercase(), p.sturdy, p.bloom, p.dormant, p.buds, p.fruit, p.state.label).joinToString(" "))
            assertEquals("Title, resting, 9 links, 1 bud, 7 seed pods", Garden.label(p, "Title"))
        }
        Garden.describe(Garden.Input(id = "n4", createdAt = 1791547200000L, updatedAt = 1797422400000L, words = 300, links = 4, favorite = true), now).let { p ->
            assertEquals("pot succulent thick 9 3.45 7 0.93 0.69 mature 1 true false 0 0 blooming", listOf(p.kind.name.lowercase(), p.species.id, p.leaf, p.petals, p.lean, p.hue, p.scale, p.growth, p.stage.name.lowercase(), p.sturdy, p.bloom, p.dormant, p.buds, p.fruit, p.state.label).joinToString(" "))
            assertEquals("Title, blooming, 4 links", Garden.label(p, "Title"))
        }
        Garden.describe(Garden.Input(id = "n5", createdAt = 1797163200000L, updatedAt = 1797163200000L, words = 50, daily = true), now).let { p ->
            assertEquals("meadow daisy round 10 -3.98 0 0.6 0.19 young 0 true false 0 0 blooming", listOf(p.kind.name.lowercase(), p.species.id, p.leaf, p.petals, p.lean, p.hue, p.scale, p.growth, p.stage.name.lowercase(), p.sturdy, p.bloom, p.dormant, p.buds, p.fruit, p.state.label).joinToString(" "))
            assertEquals("Title, blooming, 0 links", Garden.label(p, "Title"))
        }
        Garden.describe(Garden.Input(id = "n6", createdAt = 1796817600000L, updatedAt = 1796817600000L, words = 80, inCollection = true), now).let { p ->
            assertEquals("orchard tree round 5 -2.95 4 0.64 0.24 young 0 false false 0 0 growing", listOf(p.kind.name.lowercase(), p.species.id, p.leaf, p.petals, p.lean, p.hue, p.scale, p.growth, p.stage.name.lowercase(), p.sturdy, p.bloom, p.dormant, p.buds, p.fruit, p.state.label).joinToString(" "))
            assertEquals("Title, growing, 0 links", Garden.label(p, "Title"))
        }
        Garden.describe(Garden.Input(id = "abc-123", createdAt = 1792324800000L, updatedAt = 1788955200000L, words = 640, links = 3), now).let { p ->
            assertEquals("plant succulent thick 9 1.13 9 0.96 0.84 mature 1 false true 0 0 resting", listOf(p.kind.name.lowercase(), p.species.id, p.leaf, p.petals, p.lean, p.hue, p.scale, p.growth, p.stage.name.lowercase(), p.sturdy, p.bloom, p.dormant, p.buds, p.fruit, p.state.label).joinToString(" "))
            assertEquals("Title, resting, 3 links", Garden.label(p, "Title"))
        }
    }

    @Test fun seasonsAndWeatherMatchLibraries2() {
        assertEquals("winter summer clear clear", listOf(Garden.season(1).name, Garden.season(1, true).name, Garden.weather(2026, 1, 1).name, Garden.weather(2026, 1, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("winter summer clear clear", listOf(Garden.season(1).name, Garden.season(1, true).name, Garden.weather(2026, 1, 15).name, Garden.weather(2026, 1, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("winter summer snow rain", listOf(Garden.season(2).name, Garden.season(2, true).name, Garden.weather(2026, 2, 1).name, Garden.weather(2026, 2, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("winter summer clear clear", listOf(Garden.season(2).name, Garden.season(2, true).name, Garden.weather(2026, 2, 15).name, Garden.weather(2026, 2, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("spring autumn rain rain", listOf(Garden.season(3).name, Garden.season(3, true).name, Garden.weather(2026, 3, 1).name, Garden.weather(2026, 3, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("spring autumn clear clear", listOf(Garden.season(3).name, Garden.season(3, true).name, Garden.weather(2026, 3, 15).name, Garden.weather(2026, 3, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("spring autumn clear clear", listOf(Garden.season(4).name, Garden.season(4, true).name, Garden.weather(2026, 4, 1).name, Garden.weather(2026, 4, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("spring autumn clear clear", listOf(Garden.season(4).name, Garden.season(4, true).name, Garden.weather(2026, 4, 15).name, Garden.weather(2026, 4, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("spring autumn clear clear", listOf(Garden.season(5).name, Garden.season(5, true).name, Garden.weather(2026, 5, 1).name, Garden.weather(2026, 5, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("spring autumn clear clear", listOf(Garden.season(5).name, Garden.season(5, true).name, Garden.weather(2026, 5, 15).name, Garden.weather(2026, 5, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("summer winter clear clear", listOf(Garden.season(6).name, Garden.season(6, true).name, Garden.weather(2026, 6, 1).name, Garden.weather(2026, 6, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("summer winter clear clear", listOf(Garden.season(6).name, Garden.season(6, true).name, Garden.weather(2026, 6, 15).name, Garden.weather(2026, 6, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("summer winter rain rain", listOf(Garden.season(7).name, Garden.season(7, true).name, Garden.weather(2026, 7, 1).name, Garden.weather(2026, 7, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("summer winter clear clear", listOf(Garden.season(7).name, Garden.season(7, true).name, Garden.weather(2026, 7, 15).name, Garden.weather(2026, 7, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("summer winter rain rain", listOf(Garden.season(8).name, Garden.season(8, true).name, Garden.weather(2026, 8, 1).name, Garden.weather(2026, 8, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("summer winter clear clear", listOf(Garden.season(8).name, Garden.season(8, true).name, Garden.weather(2026, 8, 15).name, Garden.weather(2026, 8, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("autumn spring clear clear", listOf(Garden.season(9).name, Garden.season(9, true).name, Garden.weather(2026, 9, 1).name, Garden.weather(2026, 9, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("autumn spring rain rain", listOf(Garden.season(9).name, Garden.season(9, true).name, Garden.weather(2026, 9, 15).name, Garden.weather(2026, 9, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("autumn spring clear clear", listOf(Garden.season(10).name, Garden.season(10, true).name, Garden.weather(2026, 10, 1).name, Garden.weather(2026, 10, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("autumn spring clear clear", listOf(Garden.season(10).name, Garden.season(10, true).name, Garden.weather(2026, 10, 15).name, Garden.weather(2026, 10, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("autumn spring clear clear", listOf(Garden.season(11).name, Garden.season(11, true).name, Garden.weather(2026, 11, 1).name, Garden.weather(2026, 11, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("autumn spring clear clear", listOf(Garden.season(11).name, Garden.season(11, true).name, Garden.weather(2026, 11, 15).name, Garden.weather(2026, 11, 15, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("winter summer clear clear", listOf(Garden.season(12).name, Garden.season(12, true).name, Garden.weather(2026, 12, 1).name, Garden.weather(2026, 12, 1, true).name).joinToString(" ") { it.lowercase() })
        assertEquals("winter summer clear clear", listOf(Garden.season(12).name, Garden.season(12, true).name, Garden.weather(2026, 12, 15).name, Garden.weather(2026, 12, 15, true).name).joinToString(" ") { it.lowercase() })
    }

    @Test fun textMeasuresMatchLibraries2() {
        Garden.plainText("# Head\n\nSome *words* and [[Link|shown]] here.\n- [ ] open\n- [x] done\n```\n- [ ] in code\n```\n![pic](x.png) [site](http://x) it’s fine").let { assertEquals(67, it.length); assertEquals(13, Garden.wordCount(it)) }
        assertEquals(1 to 1, Garden.taskCounts("# Head\n\nSome *words* and [[Link|shown]] here.\n- [ ] open\n- [x] done\n```\n- [ ] in code\n```\n![pic](x.png) [site](http://x) it’s fine"))
        Garden.plainText("---\nk: v\n---\nBody only").let { assertEquals(9, it.length); assertEquals(2, Garden.wordCount(it)) }
        assertEquals(0 to 0, Garden.taskCounts("---\nk: v\n---\nBody only"))
    }

    @Test fun importedNotesKeepTheirLibraries2Plant() {
        val a = Garden.describe(Garden.Input(id = "l2:abc-123", createdAt = now, updatedAt = now), now)
        val b = Garden.describe(Garden.Input(id = "abc-123", createdAt = now, updatedAt = now), now)
        assertEquals(b.visualKey, a.visualKey)
        assertEquals(Garden.TimeOfDay.EVENING, Garden.timeOfDay(20, 29)); assertEquals(Garden.TimeOfDay.NIGHT, Garden.timeOfDay(20, 30)); assertEquals(Garden.TimeOfDay.MORNING, Garden.timeOfDay(5, 0))
    }
}
