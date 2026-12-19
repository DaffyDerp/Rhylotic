package com.daffyderp.rhylotic

import com.daffyderp.rhylotic.core.data.garden.GardenBed
import com.daffyderp.rhylotic.core.data.garden.GardenData
import com.daffyderp.rhylotic.core.data.garden.GardenPlant
import com.daffyderp.rhylotic.core.model.garden.Garden
import com.daffyderp.rhylotic.feature.notes.garden.GardenSky

/** A lived-in garden for screenshots: every species, all stages, buds, seed pods, pots, a meadow and an orchard. */
object SampleGarden {
    private const val NOW = 1797595200000L
    private const val DAY = 86_400_000L

    private data class Seed(val title: String, val folder: String, val words: Int, val ageDays: Int, val editedDaysAgo: Int, val links: Int = 0, val open: Int = 0, val done: Int = 0, val fav: Boolean = false, val daily: Boolean = false, val orchard: Boolean = false)

    private val seeds = listOf(
        Seed("Seed list", "Garden", 820, 300, 2, links = 9, open = 2, done = 4),
        Seed("Paring knife sharpening", "Sotera Works", 640, 120, 1, links = 5, done = 3),
        Seed("Exhibition plan", "Art", 900, 200, 30, links = 7, open = 4),
        Seed("Reading list", "Garden", 300, 90, 3, links = 3, open = 5, fav = true),
        Seed("Shop hours", "Sotera Works", 120, 40, 5, fav = true),
        Seed("Glaze recipes", "Art", 410, 70, 12, links = 2, fav = true),
        Seed("Morning pages", "Journal", 260, 50, 1, links = 1),
        Seed("Watercolour notes", "Art", 520, 150, 4, links = 4, done = 2),
        Seed("Compost ratios", "Garden", 180, 30, 20, links = 1),
        Seed("Sharpening angles", "Sotera Works", 360, 80, 6, links = 3, open = 1),
        Seed("Gallery contacts", "Art", 90, 10, 9, open = 3),
        Seed("Dream log", "Journal", 700, 400, 120, links = 2),
        Seed("Tomato trials", "Garden", 450, 110, 2, links = 6, done = 6),
        Seed("Frame sizes", "Art", 60, 5, 2),
        Seed("Name change steps", "Errands", 330, 60, 8, open = 4, done = 2),
        Seed("Vietnamese phrases", "Learning", 510, 140, 3, links = 2),
        Seed("Kiln schedule", "Art", 150, 25, 15),
        Seed("Old ideas", "Journal", 240, 500, 200),
        Seed("Whetstone grits", "Sotera Works", 210, 20, 3, links = 2),
        Seed("Bulb order", "Garden", 40, 3, 1, open = 2),
        Seed("2026-12-17", "", 120, 1, 1, daily = true),
        Seed("2026-12-18", "", 60, 0, 0, daily = true),
        Seed("2026-12-16", "", 200, 2, 2, daily = true),
        Seed("Dune", "Books", 260, 30, 20, orchard = true),
        Seed("Piranesi", "Books", 180, 60, 3, orchard = true),
        Seed("The Hobbit", "Books", 420, 200, 100, orchard = true, done = 2),
        Seed("Untidy thoughts", "", 30, 1, 1),
        Seed("Grocery list", "", 25, 2, 0, open = 6),
        Seed("Wishlist", "", 140, 45, 10, links = 1),
    )

    fun data(): GardenData {
        val plants = seeds.mapIndexed { i, s ->
            val p = Garden.describe(
                Garden.Input("g$i-${s.title}", createdAt = NOW - s.ageDays * DAY, updatedAt = NOW - s.editedDaysAgo * DAY, words = s.words, links = s.links,
                    openTasks = s.open, doneTasks = s.done, favorite = s.fav, daily = s.daily, inCollection = s.orchard),
                NOW,
            )
            GardenPlant(p, s.title, s.folder.ifEmpty { null }, NOW - s.ageDays * DAY, NOW - s.editedDaysAgo * DAY)
        }
        val pots = plants.filter { it.plant.kind == Garden.Kind.POT }
        val ground = plants.filter { it.plant.kind != Garden.Kind.POT }
        val featured = ground.sortedByDescending { it.plant.growth }.take(3)
        val beds = buildList {
            add(GardenBed("pots", "Pots", GardenBed.Type.POTS, pots))
            add(GardenBed("meadow", "Meadow", GardenBed.Type.MEADOW, plants.filter { it.plant.kind == Garden.Kind.MEADOW }))
            add(GardenBed("books", "Books", GardenBed.Type.ORCHARD, plants.filter { it.plant.kind == Garden.Kind.ORCHARD }))
            plants.filter { it.plant.kind == Garden.Kind.PLANT }.groupBy { it.folderId }.toSortedMap(nullsLast()).forEach { (f, list) ->
                add(if (f == null) GardenBed("field", "Open field", GardenBed.Type.FIELD, list) else GardenBed(f, f, GardenBed.Type.BED, list))
            }
        }
        return GardenData(plants, beds, featured, pots, ground.filter { it !in featured }.sortedByDescending { it.updatedAt }.take(14))
    }

    val day = GardenSky(Garden.TimeOfDay.DAY, Garden.Season.SUMMER, Garden.Weather.CLEAR)
    val winterNight = GardenSky(Garden.TimeOfDay.NIGHT, Garden.Season.WINTER, Garden.Weather.SNOW)
    val autumnEvening = GardenSky(Garden.TimeOfDay.EVENING, Garden.Season.AUTUMN, Garden.Weather.RAIN)
    val springMorning = GardenSky(Garden.TimeOfDay.MORNING, Garden.Season.SPRING, Garden.Weather.CLEAR)
}
