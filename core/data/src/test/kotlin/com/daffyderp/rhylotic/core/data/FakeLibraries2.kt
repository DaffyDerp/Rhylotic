package com.daffyderp.rhylotic.core.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Builds files exactly as Libraries 2 wrote them (see buildZip, wv and
 * sealWithPassword in legacy-libraries2:www/app.js): js-yaml front matter,
 * ISO dates, notebooks in meta, STORED attachments, a locked note, an
 * encrypted attachment, and the password-sealed variant.
 */
object FakeLibraries2 {
    val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(300) { (it * 7).toByte() }

    /** js-yaml style: dates and anything that looks special are single-quoted; lists as block items. */
    private fun md(title: String, folder: String?, tags: List<String>, created: String, updated: String, favorite: Boolean = false, extra: String = "", body: String) =
        buildString {
            append("---\n")
            append("title: ").append(if (title.contains(':')) "'$title'" else title).append('\n')
            if (folder != null) append("folder: ").append(folder).append('\n')
            if (tags.isNotEmpty()) { append("tags:\n"); tags.forEach { append("  - ").append(it).append('\n') } }
            append("created: '").append(created).append("'\n")
            append("updated: '").append(updated).append("'\n")
            if (favorite) append("favorite: true\n")
            append(extra)
            append("---\n")
            append(body)
        }

    fun backupJson(northUpdated: String = "2026-10-02T09:30:00.000Z"): JSONObject = JSONObject().apply {
        put("format", "libraries2-backup"); put("version", 1); put("created", "2026-10-21T00:00:00.000Z"); put("app", "2.9.1")
        put("notes", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "k3x9a1"); put("notebookId", "nbP"); put("folderId", "fBeds"); put("trashedAt", JSONObject.NULL); put("trashGroup", JSONObject.NULL)
                put("md", md("North bed", "Garden/Beds", listOf("garden", "spring"), "2026-03-01T10:00:00.000Z", northUpdated, favorite = true,
                    extra = "cover: att:a1\nmood: calm\n",
                    body = "Moved the **foxgloves**. See [[Seed list]] and [[Frost dates|frost]].\n\n![Cover](att:a1)\n\n- [ ] mulch #compost\n"))
            })
            put(JSONObject().apply {
                put("id", "s7q2"); put("notebookId", "nbP"); put("folderId", JSONObject.NULL); put("trashedAt", JSONObject.NULL)
                put("md", md("Seed list", null, emptyList(), "2026-02-11", "2026-02-12T08:00:00.000Z", body = "- Foxglove\n- Sweet pea\n"))
            })
            put(JSONObject().apply {
                put("id", "w1"); put("notebookId", "nbW"); put("folderId", "fProj"); put("trashedAt", JSONObject.NULL)
                put("md", md("Quarter plan: Q1", "Projects", listOf("work"), "2026-01-05T12:00:00.000Z", "2026-01-06T12:00:00.000Z", body = "Ship the thing."))
            })
            put(JSONObject().apply {
                put("id", "old1"); put("notebookId", "nbP"); put("folderId", JSONObject.NULL); put("trashedAt", "2026-09-01T00:00:00.000Z")
                put("md", md("Old idea", null, emptyList(), "2025-12-01T00:00:00.000Z", "2025-12-02T00:00:00.000Z", body = "maybe not"))
            })
            // Locked notes exactly as HE()/zZ() store them: a placeholder md carrying the real title
            // (or "Locked note" when hidden) and props.locked, plus a lock with no title in it.
            put(JSONObject().apply {
                put("id", "lk1"); put("notebookId", "nbP"); put("folderId", JSONObject.NULL); put("trashedAt", JSONObject.NULL); put("trashGroup", JSONObject.NULL)
                put("md", "---\ntitle: Diary\ncreated: '2026-04-01T00:00:00.000Z'\nupdated: '2026-04-02T00:00:00.000Z'\nlocked: true\n---\n")
                put("lock", JSONObject().apply { put("v", 1); put("payload", JSONObject(L2_LOCKED_PAYLOAD)); put("hideTitle", false); put("atts", JSONArray()); put("tasks", JSONArray()); put("renamesSeen", 0) })
            })
            put(JSONObject().apply {
                put("id", "lk2"); put("notebookId", "nbP"); put("folderId", JSONObject.NULL); put("trashedAt", JSONObject.NULL); put("trashGroup", JSONObject.NULL)
                put("md", "---\ntitle: Locked note\ncreated: '2026-04-01T00:00:00.000Z'\nupdated: '2026-04-02T00:00:00.000Z'\nlocked: true\n---\n")
                put("lock", JSONObject().apply { put("v", 1); put("payload", JSONObject()); put("hideTitle", true); put("atts", JSONArray()); put("tasks", JSONArray()); put("renamesSeen", 0) })
            })
            // In a folder that was trashed (the note itself has no trashedAt, as with grouped trash).
            put(JSONObject().apply {
                put("id", "inTrashedFolder"); put("notebookId", "nbP"); put("folderId", "fOld"); put("trashedAt", JSONObject.NULL); put("trashGroup", "tg1")
                put("md", md("Old folder note", "Old stuff", emptyList(), "2025-01-01T00:00:00.000Z", "2025-01-02T00:00:00.000Z", body = "archived"))
            })
            // In a notebook that was deleted.
            put(JSONObject().apply {
                put("id", "inDeletedNotebook"); put("notebookId", "nbX"); put("folderId", JSONObject.NULL); put("trashedAt", JSONObject.NULL); put("trashGroup", "tg2")
                put("md", md("From a deleted notebook", null, emptyList(), "2025-02-01T00:00:00.000Z", "2025-02-02T00:00:00.000Z", body = "gone"))
            })
        })
        put("folders", JSONArray().apply {
            put(JSONObject().apply { put("id", "fGarden"); put("notebookId", "nbP"); put("name", "Garden"); put("parentId", JSONObject.NULL); put("color", 3); put("created", "2026-01-01T00:00:00.000Z"); put("trashedAt", JSONObject.NULL) })
            put(JSONObject().apply { put("id", "fBeds"); put("notebookId", "nbP"); put("name", "Beds"); put("parentId", "fGarden"); put("color", 1); put("created", "2026-01-02T00:00:00.000Z"); put("trashedAt", JSONObject.NULL)
                put("collection", JSONObject(BEDS_COLLECTION)) })
            put(JSONObject().apply { put("id", "fProj"); put("notebookId", "nbW"); put("name", "Projects"); put("parentId", JSONObject.NULL); put("color", 0); put("created", "2026-01-03T00:00:00.000Z"); put("trashedAt", JSONObject.NULL) })
            put(JSONObject().apply { put("id", "fOld"); put("notebookId", "nbP"); put("name", "Old stuff"); put("parentId", JSONObject.NULL); put("color", 0); put("created", "2025-01-01T00:00:00.000Z"); put("trashedAt", "2026-06-01T00:00:00.000Z"); put("trashGroup", "tg1"); put("trashTop", true) })
        })
        put("meta", JSONObject().apply {
            put("vault", JSONObject(L2_VAULT))
            put("notebooks", JSONArray().apply {
                put(JSONObject().apply { put("id", "nbP"); put("name", "Personal"); put("color", 2); put("icon", "book"); put("created", "2026-01-01"); put("deletedAt", JSONObject.NULL) })
                put(JSONObject().apply { put("id", "nbW"); put("name", "Work"); put("color", 4); put("icon", "briefcase"); put("created", "2026-01-01"); put("deletedAt", JSONObject.NULL) })
                put(JSONObject().apply { put("id", "nbX"); put("name", "Old notebook"); put("color", 1); put("icon", "book"); put("created", "2025-01-01"); put("deletedAt", "2026-05-01T00:00:00.000Z"); put("trashGroup", "tg2") })
            })
            put("templates", JSONArray().apply {
                put(JSONObject().apply { put("name", "Daily page"); put("body", "## Today\n\n- [ ] \n"); put("newTitle", "{{date:YYYY-MM-DD}}"); put("description", "One page a day"); put("props", JSONObject().put("mood", "{{ask:Mood}}")) })
            })
        })
        put("attachments", JSONArray().apply {
            put(JSONObject().apply { put("id", "a1"); put("name", "cover photo.png"); put("mime", "image/png"); put("size", PNG.size); put("created", "2026-03-01T10:05:00.000Z"); put("file", "attachments/a1-cover-photo.png") })
            put(JSONObject().apply { put("id", "a2"); put("name", "secret.m4a"); put("mime", "audio/mp4"); put("size", 10); put("created", "2026-03-02T00:00:00.000Z"); put("file", "attachments/a2-secret.m4a"); put("enc", JSONObject().apply { put("iv", "x") }) })
        })
        // Versions as KO() saves them: {id, noteId, at, name, title, size, md}; with encryption on, a lock instead of md.
        put("versions", JSONArray().apply {
            put(JSONObject().apply {
                put("id", "v1"); put("noteId", "k3x9a1"); put("at", 1_759_000_000_000L); put("name", JSONObject.NULL); put("title", "North bed"); put("size", 60)
                put("md", md("North bed", "Garden/Beds", listOf("garden"), "2026-03-01T10:00:00.000Z", "2026-09-27T00:00:00.000Z", body = "Older text about foxgloves."))
            })
            put(JSONObject().apply {
                put("id", "v2"); put("noteId", "k3x9a1"); put("at", 1_759_100_000_000L); put("name", JSONObject.NULL); put("title", ""); put("size", 60)
                put("lock", JSONObject().apply { put("v", 1); put("iv", "x"); put("data", "y") })
            })
        })
    }

    fun backupZip(json: JSONObject = backupJson()): ByteArray = zip(
        "backup/libraries2-backup.json" to json.toString().toByteArray(),
        "attachments/a1-cover-photo.png" to PNG,
        "attachments/a2-secret.m4a" to ByteArray(10),
        "notes/Personal/Garden/Beds/North bed.md" to "readable copy, ignored when the JSON is present".toByteArray(),
    )

    fun markdownExportZip(): ByteArray = zip(
        "notes/Personal/Garden/Beds/North bed.md" to md("North bed", "Garden/Beds", listOf("garden"), "2026-03-01T10:00:00.000Z", "2026-10-02T09:30:00.000Z",
            extra = "cover: \"[[attachments/a1-cover-photo.png]]\"\n",
            body = "See [[Seed list]].\n\n![Cover](../../../../attachments/a1-cover-photo.png)\n").toByteArray(),
        "notes/Personal/Seed list.md" to md("Seed list", null, emptyList(), "2026-02-11", "2026-02-12T08:00:00.000Z", body = "- Foxglove\n").toByteArray(),
        "notes/Personal/Diary.md" to "# Diary\n\nThis note is locked. Its text is kept encrypted in backup/libraries2-backup.json and opens in Libraries 2 with your PIN.\n".toByteArray(),
        "attachments/a1-cover-photo.png" to PNG,
    )

    /** sealWithPassword: header line + AES-GCM(PBKDF2-SHA256(password, salt, 150000)) of the zip. */
    fun seal(zip: ByteArray, password: String): ByteArray {
        val rnd = SecureRandom(); val salt = ByteArray(16).also(rnd::nextBytes); val iv = ByteArray(12).also(rnd::nextBytes)
        val key = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password.toCharArray(), salt, 150_000, 256)).encoded, "AES")
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        val b64 = Base64.getEncoder()
        val header = "{\"format\":\"libraries2-sealed\",\"v\":1,\"salt\":\"${b64.encodeToString(salt)}\",\"iv\":\"${b64.encodeToString(iv)}\",\"iter\":150000}\n"
        return header.toByteArray() + c.doFinal(zip)
    }

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, bytes) in files) {
                val e = ZipEntry(name)
                if (name.startsWith("attachments/")) { // Libraries 2 stored attachments uncompressed
                    e.method = ZipEntry.STORED; e.size = bytes.size.toLong(); e.compressedSize = bytes.size.toLong()
                    e.crc = CRC32().apply { update(bytes) }.value
                }
                z.putNextEntry(e); z.write(bytes); z.closeEntry()
            }
        }
        return out.toByteArray()
    }
}

/** A collection exactly as Libraries 2 stores it on a folder (from its plants starter, trimmed). */
const val BEDS_COLLECTION = """{"v":1,"starter":"plants","icon":"plant","item":"plant","items":"plants","fields":[{"id":"fa1","name":"Light","type":"choice","key":"light","options":[{"name":"Sun","color":2},{"name":"Shade","color":7}]},{"id":"fa2","name":"Last watered","type":"date","key":"last watered"},{"id":"fa3","name":"Days since watering","type":"calc","key":"days since watering","calc":{"kind":"daysSince","a":"last watered"},"format":"days"}],"views":[{"id":"va","name":"By light","type":"board","sort":[],"filters":[],"match":"all","group":null,"visible":["fa2"],"totals":{},"board":"fa1","cover":null},{"id":"vb","name":"Table","type":"table","sort":[{"field":"fa2","dir":-1}],"filters":[],"match":"all","group":null,"visible":null,"totals":{}}],"view":"va","summary":true}"""

/** A real Libraries 2 vault (Argon2id, PIN 2468) and a note sealed with it: tools/l2_vault_vectors.js. */
const val L2_VAULT = "{\"v\": 2, \"kdf\": {\"algorithm\": \"argon2id\", \"params\": {\"memory\": 65536, \"iterations\": 3, \"parallelism\": 1}, \"salt\": \"AyJBYH+evdz7GjlYd5a11A==\"}, \"iv\": \"BSRDYoGgv979HDta\", \"wrapped\": \"xu/y/pnDNPldlf/ZxdhiBTZ59kJx4yZ9qkmZJ2FBniei2H2k8MlFCB6dEV+CpnVT\", \"recovery\": {\"iv\": \"CShHZoWkw+IBID9e\", \"wrapped\": \"Jvl4/dOmRLpH7qO5nHPVcaPuFR9CFriTZmcDpHIVZmyG7O5Vsagl+TEOT/gDLXxP\"}, \"pinLength\": 4}"
const val L2_LOCKED_PAYLOAD = "{\"v\": 1, \"iv\": \"CypJaIemxeQDIkFg\", \"data\": \"8CtrfH+wbpZwRzpZ++O4e5Vo1LRDkS9r27cyfexsHHKiFxzDKA00CCKVQZjlF/c+T5IAvX4IP1PFzULjjcAgRO7tPnDQyCL/9yWUw4pkEiNWsZIxMD/3I+r7v1m47yH1178wf82avQpujfoQh0jh7OjyO+bZqqRLhonVZgGQn216yHq2UlPk0A==\"}"
const val L2_PIN = "2468"
