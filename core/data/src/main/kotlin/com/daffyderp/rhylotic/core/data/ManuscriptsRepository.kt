package com.daffyderp.rhylotic.core.data

import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Manuscripts
import com.daffyderp.rhylotic.core.model.ManuscriptPlan
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.PlanFolder
import com.daffyderp.rhylotic.core.model.PlanNote
import com.daffyderp.rhylotic.core.model.PlannedManuscript
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * A research note as the editor's research pane lists it (a locked one is listed, its text never
 * shown). [updatedAt] tells the pane when the note it shows has been changed since it was read.
 */
data class ResearchNote(val id: String, val title: String, val locked: Boolean = false, val updatedAt: Long = 0)

/** A manuscript as the binder shows it: its folder, its plan, and the plan applied. */
data class ManuscriptState(val folder: Folder, val plan: ManuscriptPlan, val planned: PlannedManuscript, val bodies: Map<String, String>)

/**
 * Manuscripts: folders laid out as books (see [ManuscriptPlan]). Making one changes nothing about
 * its folders or notes; it only adds the plan, so it can be undone without losing a word.
 */
class ManuscriptsRepository(private val db: RhyloticDatabase, private val notes: NotesRepository) {
    val manuscripts: Flow<List<Folder>> = db.folders().observeManuscripts().map { rows -> rows.map { Folder(it.id, it.name, it.parentId, it.color, it.createdAt) } }

    /**
     * Makes the folder a manuscript; one that was a manuscript before gets its old plan back (its
     * order, research, settings). False, and nothing changes, for a folder that is already part of
     * a manuscript (a chapter or its research folder): a book can't hold a book.
     */
    suspend fun make(folderId: String, author: String = ""): Boolean {
        val folder = db.folders().get(folderId) ?: return false
        if (partOfManuscript(folder.parentId)) return false
        val old = folder.manuscript
        when {
            old == null || ManuscriptJson.parseAny(old) == null -> db.folders().setManuscript(folderId, ManuscriptJson.encode(ManuscriptPlan(author = author.trim())))
            ManuscriptJson.retired(old) -> db.folders().setManuscript(folderId, ManuscriptJson.revived(old))
        }
        return true
    }

    /** Whether folder [parentId] is a manuscript, so its subfolders are its chapters or research. */
    private suspend fun partOfManuscript(parentId: String?): Boolean =
        parentId != null && db.folders().get(parentId)?.let { it.trashedAt == null && ManuscriptJson.parse(it.manuscript) != null } == true

    /**
     * Back to an ordinary folder; every chapter and scene stays where it is. The plan (chapter and
     * scene order, research folder, settings) is kept, switched off, so making it a manuscript
     * again brings the order back: arranging a book is work, and one tap must not throw it away.
     */
    suspend fun unmake(folderId: String) {
        val old = db.folders().get(folderId)?.manuscript ?: return
        db.folders().setManuscript(folderId, ManuscriptJson.retiredCopy(old))
    }

    suspend fun plan(folderId: String): ManuscriptPlan? = db.folders().get(folderId)?.manuscript?.let(ManuscriptJson::parse)

    suspend fun savePlan(folderId: String, plan: ManuscriptPlan) = db.folders().setManuscript(folderId, ManuscriptJson.encode(plan))

    /** The author and word target (0: none), from the binder's slip; the rest of the plan stays. */
    suspend fun setAuthorAndTarget(folderId: String, author: String, target: Int) {
        val plan = plan(folderId) ?: return
        savePlan(folderId, plan.copy(author = author.trim(), target = target.coerceIn(0, Manuscripts.MAX_TARGET)))
    }

    /** The compile sheet's choices, kept so the sheet opens with them next time. */
    suspend fun saveCompileChoices(folderId: String, format: String, titlePage: Boolean, sceneTitles: Boolean, sceneBreak: String) {
        val plan = plan(folderId) ?: return
        val next = plan.copy(compileFormat = format, titlePage = titlePage, sceneTitles = sceneTitles, sceneBreak = sceneBreak.ifEmpty { ManuscriptPlan().sceneBreak })
        if (next != plan) savePlan(folderId, next)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun state(folderId: String): Flow<ManuscriptState?> =
        db.folders().observeActive().map { folders ->
            val f = folders.firstOrNull { it.id == folderId } ?: return@map null
            val plan = f.manuscript?.let(ManuscriptJson::parse) ?: return@map null
            Triple(f, plan, folders.filter { it.parentId == folderId })
        }.distinctUntilChanged().flatMapLatest { t ->
            if (t == null) return@flatMapLatest flowOf(null)
            val (f, plan, children) = t
            db.notes().observeInFolders(listOf(folderId) + children.map { it.id }).map { rows ->
                val bodies = rows.associate { it.note.id to it.note.body }
                val byFolder: Map<String, List<PlanNote>> = rows.filter { it.note.folderId != null }.groupBy { it.note.folderId!! }.mapValues { (_, rs) ->
                    rs.map { r -> PlanNote(r.note.id, r.note.title, if (r.note.lockPayload != null) 0 else Markdown.wordCount(r.note.body), r.note.createdAt, locked = r.note.lockPayload != null) }
                }
                ManuscriptState(
                    Folder(f.id, f.name, f.parentId, f.color, f.createdAt), plan,
                    Manuscripts.arrange(plan, children.map { PlanFolder(it.id, it.name, it.createdAt) }, byFolder[folderId].orEmpty(), byFolder),
                    bodies,
                )
            }
        // Word counts and the arrangement read the whole manuscript: never on the main thread (the
        // binder collects this on Main, and each move reads it again).
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)

    /**
     * The research notes beside a note in folder [folderId], oldest first: when that folder is a
     * manuscript, one of its chapters or its research folder, and the manuscript has a research
     * folder. Null for any other note (no manuscript, or no research folder).
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun research(folderId: String?): Flow<List<ResearchNote>?> {
        if (folderId == null) return flowOf(null)
        return db.folders().observeActive().map { folders ->
            val byId = folders.associateBy { it.id }
            val here = byId[folderId] ?: return@map null
            fun isBook(f: com.daffyderp.rhylotic.core.database.FolderEntity) = ManuscriptJson.parse(f.manuscript) != null
            val book = if (isBook(here)) here else here.parentId?.let(byId::get)?.takeIf(::isBook) ?: return@map null
            ManuscriptJson.parse(book.manuscript)?.research?.takeIf { byId[it]?.parentId == book.id }
        }.distinctUntilChanged().flatMapLatest { research ->
            if (research == null) flowOf(null)
            else db.notes().observeInFolders(listOf(research)).map { rows ->
                rows.sortedBy { it.note.createdAt }.map { ResearchNote(it.note.id, it.note.title, it.note.lockPayload != null, it.note.updatedAt) }
            }
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)
    }

    suspend fun moveChapter(folderId: String, chapterId: String, to: Int) {
        val s = state(folderId).first() ?: return
        savePlan(folderId, Manuscripts.moveChapter(s.plan, s.planned, chapterId, to))
    }

    suspend fun moveScene(folderId: String, chapterId: String, sceneId: String, to: Int) {
        val s = state(folderId).first() ?: return
        savePlan(folderId, Manuscripts.moveScene(s.plan, s.planned, chapterId, sceneId, to))
    }

    /**
     * Scene [sceneId] from chapter folder [from] to position [to] of chapter folder [into]: the note
     * moves into that folder and both chapters' orders are saved, in one transaction, so the binder
     * never shows the scene in two places or none.
     */
    suspend fun moveSceneTo(folderId: String, from: String, sceneId: String, into: String, to: Int) {
        val s = state(folderId).first() ?: return
        val plan = Manuscripts.moveSceneAcross(s.plan, s.planned, from, into, sceneId, to)
        if (plan == s.plan) return
        db.withTransaction {
            if (from != into) notes.moveToFolder(sceneId, into)
            savePlan(folderId, plan)
        }
    }

    /** A new chapter folder at the end. */
    suspend fun newChapter(folderId: String, title: String): String {
        val id = notes.createFolder(title.ifBlank { "New chapter" }, folderId)
        val s = state(folderId).first()
        if (s != null) savePlan(folderId, s.plan.copy(order = s.planned.chapters.map { it.id }.filter { it != id } + id))
        return id
    }

    /**
     * Renames a chapter from the binder: a chapter folder gets the new name; a chapter that is one
     * note gets the new title, and links to it follow (as any rename does). False if it's gone.
     */
    suspend fun renameChapter(folderId: String, chapterId: String, name: String): Boolean {
        val n = name.trim().ifEmpty { return false }
        val s = state(folderId).first() ?: return false
        val chapter = s.planned.chapters.firstOrNull { it.id == chapterId } ?: return false
        if (chapter.isFolder) { notes.renameFolder(chapterId, n); return true }
        val note = notes.getNote(chapterId)?.takeIf { !it.locked } ?: return false
        if (note.title != n) notes.renameNote(note.copy(title = n), note.title)
        return true
    }

    /**
     * The notes of [folderId] in their manuscript order, when it has one: a chapter folder's scenes,
     * or a manuscript's own single-note chapters. Null for a folder outside any manuscript.
     */
    suspend fun noteOrder(folderId: String): List<String>? {
        val folder = db.folders().get(folderId) ?: return null
        if (ManuscriptJson.parse(folder.manuscript) != null) return state(folderId).first()?.planned?.chapters?.filter { !it.isFolder }?.map { it.id }
        val book = folder.parentId?.let { db.folders().get(it) }?.takeIf { ManuscriptJson.parse(it.manuscript) != null } ?: return null
        val s = state(book.id).first() ?: return null
        return s.planned.chapters.firstOrNull { it.id == folderId && it.isFolder }?.scenes?.map { it.id }
            ?: s.planned.researchNotes.takeIf { s.planned.research?.id == folderId }?.map { it.id }
    }

    /** A new scene at the end of chapter folder [chapterId] (any chapter: a scene the plan doesn't list yet follows the listed ones). */
    suspend fun newScene(chapterId: String, title: String): String = notes.createNote(folderId = chapterId, title = title)

    /** Uses [researchId] (a subfolder) as the research folder, or makes one called Research; null turns research off. */
    suspend fun setResearch(folderId: String, researchId: String?, make: Boolean = false): String? {
        val plan = plan(folderId) ?: return null
        val id = researchId ?: if (make) notes.createFolder("Research", folderId) else null
        savePlan(folderId, plan.copy(research = id))
        return id
    }
}

/** The plan as JSON in the folder's `manuscript` column (and in backups). */
object ManuscriptJson {
    fun encode(p: ManuscriptPlan): String = JSONObject().apply {
        put("v", 1)
        if (p.author.isNotEmpty()) put("author", p.author)
        put("order", JSONArray(p.order))
        put("scenes", JSONObject().apply { p.scenes.forEach { (k, v) -> put(k, JSONArray(v)) } })
        p.research?.let { put("research", it) }
        if (p.target > 0) put("target", p.target)
        if (p.sceneTitles) put("sceneTitles", true)
        if (p.sceneBreak != ManuscriptPlan().sceneBreak) put("sceneBreak", p.sceneBreak)
        if (!p.titlePage) put("titlePage", false)
        if (p.compileFormat.isNotEmpty()) put("format", p.compileFormat)
    }.toString()

    /** The field marking a plan kept for a folder that stopped being a manuscript. */
    const val RETIRED = "off"

    /** Whether [json] is a plan kept for a folder that is no longer a manuscript. */
    fun retired(json: String?): Boolean = runCatching { JSONObject(json ?: return false).optBoolean(RETIRED) }.getOrDefault(false)

    /** [json] kept, switched off. */
    fun retiredCopy(json: String): String = runCatching { JSONObject(json).put(RETIRED, true).toString() }.getOrDefault(json)

    /** [json] switched back on. */
    fun revived(json: String): String = runCatching { JSONObject(json).apply { remove(RETIRED) }.toString() }.getOrDefault(json)

    /** Null when [json] isn't a plan or is one kept for a folder no longer a manuscript; unknown fields are ignored, missing ones take defaults. */
    fun parse(json: String?): ManuscriptPlan? = if (retired(json)) null else parseAny(json)

    /** The plan in [json], switched on or not. */
    fun parseAny(json: String?): ManuscriptPlan? {
        val o = runCatching { JSONObject(json ?: return null) }.getOrNull() ?: return null
        fun strings(a: JSONArray?) = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optString(it).takeIf(String::isNotEmpty) }
        val scenes = o.optJSONObject("scenes")?.let { s -> s.keys().asSequence().associateWith { strings(s.optJSONArray(it)) } } ?: emptyMap()
        val d = ManuscriptPlan()
        return ManuscriptPlan(
            author = o.optString("author"), order = strings(o.optJSONArray("order")), scenes = scenes,
            research = o.optString("research").takeIf { it.isNotEmpty() }, target = o.optInt("target"),
            sceneTitles = o.optBoolean("sceneTitles"), sceneBreak = o.optString("sceneBreak").ifEmpty { d.sceneBreak },
            titlePage = o.optBoolean("titlePage", d.titlePage), compileFormat = o.optString("format"),
        )
    }
}
