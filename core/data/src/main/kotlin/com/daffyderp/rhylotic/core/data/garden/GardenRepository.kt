package com.daffyderp.rhylotic.core.data.garden

import com.daffyderp.rhylotic.core.data.TemplatesRepository
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.garden.Garden
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A note as a plant, with what the screen shows next to it. */
data class GardenPlant(val plant: Garden.Plant, val title: String, val folderId: String?, val createdAt: Long, val updatedAt: Long) {
    val id: String get() = plant.id
    val label: String get() = Garden.label(plant, title)
}

/** A row of the garden: a folder's bed, the meadow of daily pages, a collection's orchard, or the open field. */
data class GardenBed(val key: String, val label: String, val type: Type, val plants: List<GardenPlant>) {
    enum class Type { BED, MEADOW, ORCHARD, FIELD, POTS }
}

data class GardenData(
    val plants: List<GardenPlant>,
    val beds: List<GardenBed>,
    /** The few biggest plants, given the floor. */
    val featured: List<GardenPlant>,
    /** Favourites in pots on the shelf. */
    val shelf: List<GardenPlant>,
    /** The busy corner: recently tended plants crowded together. */
    val corner: List<GardenPlant>,
) {
    val blooming: Int get() = plants.count { it.plant.bloom }
    val isEmpty: Boolean get() = plants.isEmpty()
    companion object { val EMPTY = GardenData(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()) }
}

class GardenRepository(private val db: RhyloticDatabase) {
    companion object {
        const val FEATURED = 3
        /** Libraries 2's shelf held four pots. */
        const val SHELF = 4
        /** Enough to feel crowded on a small phone without plants turning into noise. */
        const val CORNER = 14
        private val DAILY_TITLE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    }

    suspend fun load(now: Long = System.currentTimeMillis()): GardenData = withContext(Dispatchers.Default) {
        val rows = db.notes().gardenRows().filter { it.folderId != TemplatesRepository.FOLDER_ID }
        val folders = db.folders().allActive().associateBy { it.id }
        // Links count both ways and only between live notes, as in Libraries 2.
        val byTitle = HashMap<String, String>(rows.size * 2)
        rows.forEach { if (it.title.isNotBlank()) byTitle.putIfAbsent(it.title.trim().lowercase(), it.id) }
        val live = rows.mapTo(HashSet(rows.size * 2)) { it.id }
        val linked = HashMap<String, MutableSet<String>>()
        for (l in db.notes().allLinks()) {
            val to = byTitle[l.toTitleKey] ?: continue
            if (to == l.fromId || l.fromId !in live) continue
            linked.getOrPut(l.fromId) { HashSet() } += to
            linked.getOrPut(to) { HashSet() } += l.fromId
        }
        fun topFolder(id: String?): String? {
            var cur = id?.let(folders::get) ?: return null
            var guard = 0
            while (cur.parentId != null && guard++ < 64) cur = folders[cur.parentId] ?: break
            return cur.id
        }
        fun collectionOf(id: String?): String? {
            var cur = id?.let(folders::get); var guard = 0
            while (cur != null && guard++ < 64) { if (cur.collection != null) return cur.id; cur = cur.parentId?.let(folders::get) }
            return null
        }
        val plants = rows.map { r ->
            val plain = Garden.plainText(r.body)
            val (open, done) = Garden.taskCounts(r.body)
            val p = Garden.describe(
                Garden.Input(
                    id = r.id, createdAt = r.createdAt, updatedAt = r.updatedAt, words = Garden.wordCount(plain), length = plain.length,
                    links = linked[r.id]?.size ?: 0, openTasks = open, doneTasks = done, favorite = r.favorite,
                    daily = DAILY_TITLE.matches(r.title.trim()), inCollection = collectionOf(r.folderId) != null,
                ),
                now,
            )
            GardenPlant(p, r.title, r.folderId, r.createdAt, r.updatedAt)
        }
        val byPlanting = compareBy<GardenPlant>({ it.createdAt }, { it.id })
        val beds = buildList {
            plants.filter { it.plant.kind == Garden.Kind.POT }.takeIf { it.isNotEmpty() }?.let { add(GardenBed("pots", "Pots", GardenBed.Type.POTS, it.sortedWith(byPlanting))) }
            plants.filter { it.plant.kind == Garden.Kind.MEADOW }.takeIf { it.isNotEmpty() }?.let { add(GardenBed("meadow", "Meadow", GardenBed.Type.MEADOW, it.sortedBy { p -> p.title })) }
            plants.filter { it.plant.kind == Garden.Kind.ORCHARD }.groupBy { collectionOf(it.folderId) }.forEach { (cid, list) ->
                add(GardenBed(cid ?: "orchard", folders[cid]?.name ?: "Orchard", GardenBed.Type.ORCHARD, list.sortedWith(byPlanting)))
            }
            val inGround = plants.filter { it.plant.kind == Garden.Kind.PLANT }
            inGround.groupBy { topFolder(it.folderId) }.entries
                .sortedWith(compareBy({ it.key == null }, { folders[it.key]?.name?.lowercase() ?: "" }))
                .forEach { (fid, list) ->
                    if (fid == null) add(GardenBed("field", "Open field", GardenBed.Type.FIELD, list.sortedWith(byPlanting)))
                    else add(GardenBed(fid, folders[fid]?.name ?: "Bed", GardenBed.Type.BED, list.sortedWith(byPlanting)))
                }
        }
        val pots = plants.filter { it.plant.kind == Garden.Kind.POT }
        val ground = plants.filter { it.plant.kind != Garden.Kind.POT }
        val featured = ground.sortedWith(compareByDescending<GardenPlant> { it.plant.growth }.thenByDescending { it.updatedAt }.thenBy { it.id }).take(FEATURED)
        val featuredIds = featured.mapTo(HashSet()) { it.id }
        GardenData(
            plants = plants,
            beds = beds,
            featured = featured,
            shelf = pots.sortedByDescending { it.updatedAt }.take(SHELF),
            corner = ground.filter { it.id !in featuredIds }.sortedWith(compareByDescending<GardenPlant> { it.updatedAt }.thenBy { it.id }).take(CORNER),
        )
    }
}
