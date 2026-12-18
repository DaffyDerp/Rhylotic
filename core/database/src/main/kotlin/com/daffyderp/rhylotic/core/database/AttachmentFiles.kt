package com.daffyderp.rhylotic.core.database

import android.content.Context
import java.io.File

/** Where attachment bytes are kept: app-private storage, one file per attachment id. */
object AttachmentFiles {
    fun dir(context: Context): File = File(context.filesDir, "attachments").apply { mkdirs() }

    /** Ids are used as file names, so anything outside a safe set is replaced. */
    fun file(context: Context, id: String): File = File(dir(context), id.replace(Regex("[^A-Za-z0-9._-]"), "_"))
}
