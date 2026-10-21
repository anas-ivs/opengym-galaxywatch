package com.anasivs.opengymwatch.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The last state document pulled from the server, kept whole so later pushes merge against it. */
class StateCache(context: Context) {
    private val file = File(context.filesDir, "state.json")
    private val tmp = File(context.filesDir, "state.json.tmp")

    suspend fun read(): String? = withContext(Dispatchers.IO) {
        if (file.exists()) runCatching { file.readText() }.getOrNull() else null
    }

    suspend fun write(json: String) = withContext(Dispatchers.IO) {
        tmp.writeText(json)
        if (!tmp.renameTo(file)) {
            file.writeText(json)
            tmp.delete()
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        file.delete()
        tmp.delete()
    }
}
