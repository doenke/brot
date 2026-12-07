package de.kanonenwiese.brot.mealie

import de.kanonenwiese.brot.plan.BakePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Error with a German message for the user. */
class MealieException(message: String) : Exception(message)

@Serializable
data class MealieUser(val fullName: String? = null, val username: String? = null, val email: String? = null) {
    val displayName get() = fullName ?: username ?: email ?: "Unbekannt"
}

/** Talks to the Mealie REST API with the user's own API token. */
class MealieClient(baseUrl: String, private val token: String) {
    private val base = baseUrl.trim().trimEnd('/')

    companion object {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
        private const val PER_PAGE = 100
    }

    suspend fun self(): MealieUser = json.decodeFromString(request("GET", "/api/users/self"))

    /** Bread recipes: everything with the tag **or** the category (slug), sorted by name. */
    suspend fun breadRecipes(slug: String): List<RecipeSummary> {
        val byTag = allPages("tags", slug)
        val byCategory = allPages("categories", slug)
        return (byTag + byCategory).distinctBy { it.slug }.sortedBy { it.name.lowercase() }
    }

    private suspend fun allPages(filter: String, slug: String): List<RecipeSummary> {
        val result = mutableListOf<RecipeSummary>()
        var page = 1
        while (true) {
            val q = "page=$page&perPage=$PER_PAGE&orderBy=name&orderDirection=asc&$filter=${enc(slug)}"
            val p = json.decodeFromString<RecipePage>(request("GET", "/api/recipes?$q"))
            result += p.items
            if (p.page >= p.totalPages || p.items.isEmpty()) return result
            page++
        }
    }

    suspend fun recipe(slug: String): Recipe = json.decodeFromString(request("GET", "/api/recipes/${enc(slug)}"))

    /**
     * Stores the plan in the recipe's extras (null removes it). Reads the recipe right before writing,
     * so other extras – and changes someone else made meanwhile – are kept. Returns the updated recipe.
     */
    suspend fun savePlan(slug: String, plan: BakePlan?): Recipe {
        val fresh = recipe(slug)
        val extras = fresh.extrasWithPlan(plan)
        val body = buildJsonObject {
            put("extras", JsonObject(extras.mapValues { JsonPrimitive(it.value) }))
        }
        request("PATCH", "/api/recipes/${enc(slug)}", body.toString())
        return recipe(slug)
    }

    /** Small picture of a recipe (JPEG/WebP bytes), null if there is none. */
    suspend fun image(recipeId: String): ByteArray? = runCatching {
        requestBytes("/api/media/recipes/${enc(recipeId)}/images/min-original.webp")
    }.getOrNull()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private suspend fun request(method: String, path: String, body: String? = null): String =
        String(send(method, path, body), Charsets.UTF_8)

    private suspend fun requestBytes(path: String): ByteArray = send("GET", path, null)

    private suspend fun send(method: String, path: String, body: String?): ByteArray = withContext(Dispatchers.IO) {
        val uri = runCatching { URI(base + path) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
            throw MealieException("Die Mealie-Adresse muss mit https:// beginnen.")
        }
        val conn = uri.toURL().openConnection() as HttpURLConnection
        try {
            // Android's HttpURLConnection (OkHttp inside) supports PATCH, unlike the plain JVM one.
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val data = (if (code < 400) conn.inputStream else conn.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
            when {
                code == 401 -> throw MealieException("Mealie lehnt das API-Token ab.")
                code == 403 -> throw MealieException("Dein Mealie-Benutzer darf das nicht (z. B. Rezepte ändern).")
                code == 404 -> throw MealieException("In Mealie nicht gefunden.")
                code == 405 -> throw MealieException("Mealie nimmt die Änderung so nicht an (HTTP 405).")
                code >= 400 -> throw MealieException("Mealie antwortet mit Fehler $code.")
            }
            data
        } catch (e: UnknownHostException) {
            throw MealieException("Mealie-Server nicht gefunden – Adresse oder Internetverbindung prüfen.")
        } catch (e: SSLException) {
            throw MealieException("Keine sichere Verbindung zu Mealie möglich (Zertifikat).")
        } catch (e: IOException) {
            throw MealieException("Mealie ist nicht erreichbar: ${e.message}")
        } finally {
            conn.disconnect()
        }
    }
}
