package de.kanonenwiese.brot.mealie

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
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
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    }

    suspend fun self(): MealieUser = json.decodeFromString(request("GET", "/api/users/self"))

    private suspend fun request(method: String, path: String, body: String? = null): String = withContext(Dispatchers.IO) {
        val uri = runCatching { URI(base + path) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
            throw MealieException("Die Mealie-Adresse muss mit https:// beginnen.")
        }
        val conn = uri.toURL().openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val text = (if (code < 400) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            when {
                code == 401 -> throw MealieException("Mealie lehnt das API-Token ab.")
                code == 403 -> throw MealieException("Dieses Token darf das in Mealie nicht.")
                code == 404 -> throw MealieException("Unter dieser Adresse antwortet kein Mealie.")
                code >= 400 -> throw MealieException("Mealie antwortet mit Fehler $code.")
            }
            text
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
