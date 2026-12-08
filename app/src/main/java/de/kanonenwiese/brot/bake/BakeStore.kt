package de.kanonenwiese.brot.bake

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Running bakes, kept as JSON in the app's files (only on this device). */
class BakeStore(context: Context) {
    private val file = File(context.filesDir, "bakes.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(Bake.serializer())
    private val lock = Mutex()
    private val state = MutableStateFlow(read())

    val bakes: StateFlow<List<Bake>> = state.asStateFlow()

    fun get(id: String): Bake? = state.value.firstOrNull { it.id == id }

    private fun read(): List<Bake> =
        runCatching { if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList() }.getOrDefault(emptyList())

    /** Changes the bake with [id] (null from [change] removes it) and returns the new value. */
    suspend fun update(id: String, change: (Bake) -> Bake?): Bake? = lock.withLock {
        val old = state.value
        val current = old.firstOrNull { it.id == id } ?: return@withLock null
        val new = change(current)
        val list = if (new == null) old.filter { it.id != id } else old.map { if (it.id == id) new else it }
        write(list)
        new
    }

    suspend fun add(bake: Bake) = lock.withLock { write(state.value + bake) }

    private suspend fun write(list: List<Bake>) {
        state.value = list
        withContext(Dispatchers.IO) {
            val tmp = File(file.parentFile, "bakes.json.tmp")
            tmp.writeText(json.encodeToString(serializer, list))
            tmp.renameTo(file)
        }
    }
}
