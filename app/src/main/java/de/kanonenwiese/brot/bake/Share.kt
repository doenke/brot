package de.kanonenwiese.brot.bake

import de.kanonenwiese.brot.plan.BakePlan
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.Inflater

/** What travels in a share link: the plan copy and the times, nothing else. */
@Serializable
data class SharedBake(
    @SerialName("v") val version: Int = 1,
    val id: String,
    val slug: String,
    val name: String,
    val plan: BakePlan,
    val waits: List<Int>,
    /** Start of each step in epoch minutes. */
    val starts: List<Long>,
    val done: Int = 0,
    /** Side tasks (done ones keep their done time). */
    val sides: List<BakeSide> = emptyList(),
)

/**
 * Share links: `https://brot.kanonenwiese.de/teilen/#<data>` (the page shows the plan in the browser and
 * opens the app) or `brot://teilen#<data>`. Data = JSON, raw deflate, base64url – only in the fragment,
 * so it never reaches a server.
 */
object BakeShare {
    const val PAGE = "https://brot.kanonenwiese.de/teilen/"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun link(bake: Bake): String = PAGE + "#" + encode(
        SharedBake(
            id = bake.shareId,
            slug = bake.recipeSlug,
            name = bake.recipeName,
            plan = bake.plan,
            waits = bake.waits,
            starts = bake.starts.map { it / 60_000L },
            done = bake.done,
            sides = bake.sides,
        ),
    )

    fun encode(shared: SharedBake): String {
        val raw = json.encodeToString(SharedBake.serializer(), shared).toByteArray()
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        deflater.setInput(raw)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf))
        deflater.end()
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    /** The bake in a share link (either form), or null if it is not one or cannot be read. */
    fun decode(link: String): SharedBake? = runCatching {
        val isShare = link.startsWith("https://brot.kanonenwiese.de/teilen") || link.startsWith("brot://teilen")
        if (!isShare) return null
        val data = link.substringAfter('#', "").trim()
        if (data.isEmpty()) return null
        val bytes = Base64.getUrlDecoder().decode(data)
        val inflater = Inflater(true)
        inflater.setInput(bytes)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!inflater.finished()) {
            val n = inflater.inflate(buf)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            out.write(buf, 0, n)
        }
        inflater.end()
        json.decodeFromString(SharedBake.serializer(), out.toString(Charsets.UTF_8.name()))
            .takeIf { it.plan.steps.isNotEmpty() && it.starts.size == it.plan.steps.size && it.waits.size == it.plan.steps.size }
    }.getOrNull()

    /** The bake to store: [existing] (same shared bake already on this phone) with the new times, or a new one. */
    fun toBake(shared: SharedBake, existing: Bake?): Bake {
        val starts = shared.starts.map { it * 60_000L }
        val done = shared.done.coerceIn(0, shared.plan.steps.size)
        return (existing ?: Bake(
            id = UUID.randomUUID().toString(),
            recipeSlug = shared.slug,
            recipeName = shared.name,
            plan = shared.plan,
            waits = shared.waits,
            starts = starts,
            origin = shared.id,
        )).copy(
            // Side tasks done on either phone stay done.
            sides = shared.sides.mapIndexed { k, s ->
                val here = existing?.sides?.getOrNull(k)
                if (s.doneAt == null && here?.doneAt != null && here.name == s.name) s.copy(doneAt = here.doneAt) else s
            }.filter { it.before in shared.plan.steps.indices },
            plan = shared.plan,
            waits = shared.waits,
            starts = starts,
            done = done,
            finished = done >= shared.plan.steps.size,
        )
    }
}
