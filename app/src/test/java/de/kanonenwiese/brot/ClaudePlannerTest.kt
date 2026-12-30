package de.kanonenwiese.brot

import com.sun.net.httpserver.HttpServer
import de.kanonenwiese.brot.ai.ClaudeException
import de.kanonenwiese.brot.ai.ClaudePlanner
import de.kanonenwiese.brot.ai.PlanPrompt
import de.kanonenwiese.brot.mealie.Ingredient
import de.kanonenwiese.brot.mealie.Instruction
import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.plan.Folds
import de.kanonenwiese.brot.plan.Wait
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetSocketAddress

class ClaudePlannerTest {
    private val recipe = Recipe(
        id = "1", slug = "landbrot", name = "Landbrot",
        recipeIngredient = listOf(Ingredient(display = "500 g Weizenmehl 1050")),
        recipeInstructions = listOf(
            Instruction(text = "Alles 8 Minuten kneten.", durationSeconds = 480),
            Instruction(text = "2 Stunden Stockgare, dabei 2x dehnen und falten."),
            Instruction(text = "Formen und 1 Stunde in den Gärkorb."),
            Instruction(text = "45 Minuten bei 230 °C backen."),
        ),
    )

    private val answer = """{"steps":[
        {"name":"Teig kneten","active":10,"waitName":"Stockgare","waitMin":90,"waitIdeal":120,"waitMax":150,"waitStep":15,
         "foldCount":2,"foldName":"Dehnen und Falten","foldEvery":0,"foldActive":2,"ingredients":["500 g  weizenmehl 1050"]},
        {"name":"Formen","active":10,"waitName":"Stückgare","waitMin":60,"waitIdeal":60,"waitMax":60,"waitStep":15,
         "foldCount":0,"foldName":"","foldEvery":0,"foldActive":0},
        {"name":"Backen","active":45,"waitName":"","waitMin":0,"waitIdeal":0,"waitMax":0,"waitStep":0,
         "foldCount":0,"foldName":"","foldEvery":0,"foldActive":0}],
        "sideTasks":[{"name":"Ofen vorheizen","active":2,"beforeStep":2,"waitName":"Ofen heizt vor","waitMin":45,
         "waitIdeal":50,"waitMax":60,"waitStep":5,"ingredients":[]}]}"""

    @Test fun parsesFlatAnswer() {
        val plan = PlanPrompt.parse(answer)!!
        assertEquals(listOf("Teig kneten", "Formen", "Backen"), plan.steps.map { it.name })
        assertEquals(Folds(2, "Dehnen und Falten", 0, 2), plan.steps[0].wait?.folds)
        assertNull(plan.steps[2].wait)
        // Side tasks hang on the step they are needed for.
        assertEquals(listOf("Ofen vorheizen"), plan.steps[2].before.map { it.name })
        assertEquals(Wait("Ofen heizt vor", 45, 50, 60, 5), plan.steps[2].before[0].wait)
        // Matched to the recipe's own wording when a line differs only in case and spaces.
        assertEquals(listOf("500 g Weizenmehl 1050"), PlanPrompt.parse(answer, listOf("500 g Weizenmehl 1050"))!!.steps[0].ingredients)
        assertEquals(listOf("500 g  weizenmehl 1050"), plan.steps[0].ingredients)
        assertTrue(plan.problems().isEmpty())
        assertNull(PlanPrompt.parse("kein json"))
        assertNull(PlanPrompt.parse("""{"steps":[]}"""))
    }

    @Test fun recipeTextHasEverything() {
        val t = PlanPrompt.recipeText(recipe)
        assertTrue("500 g Weizenmehl 1050" in t)
        assertTrue("1. Alles 8 Minuten kneten. (in Mealie: 8 min)" in t)
        assertTrue("dabei 2x dehnen und falten" in t)
    }

    /** Runs the real SDK request against a local fake API and checks what is sent and how the answer is read. */
    @Test fun requestAndResponseThroughSdk() = withServer(200, response(answer)) { url, seen ->
        val plan = runBlocking { ClaudePlanner.plan("sk-ant-test", recipe, url) }
        assertEquals(3, plan.steps.size)
        val body = Json.parseToJsonElement(seen.single()).jsonObject
        assertEquals(ClaudePlanner.MODEL, body["model"]!!.jsonPrimitive.content)
        assertEquals("default", body["fallbacks"]!!.jsonPrimitive.content)
        val format = body["output_config"]!!.jsonObject["format"]!!.jsonObject
        assertEquals("json_schema", format["type"]!!.jsonPrimitive.content)
        assertEquals("medium", body["output_config"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        val schemaSteps = format["schema"]!!.jsonObject["properties"]!!.jsonObject["steps"]!!.jsonObject
        assertEquals(12, schemaSteps["items"]!!.jsonObject["required"]!!.jsonArray.size)
        assertTrue("Landbrot" in body["messages"].toString())
        // The prompt asks for 45–60 minutes of preheating as a side task.
        val system = body["system"].toString()
        assertTrue("Ofen vorheizen" in system && "45 to 60 minutes" in system && "sideTasks" in system)
        // Baking with steam: an extra step to let the steam out after 10 minutes.
        assertTrue("Dampf ablassen" in system && "after 10 minutes" in system)
        val sides = format["schema"]!!.jsonObject["properties"]!!.jsonObject["sideTasks"]!!.jsonObject
        assertEquals(9, sides["items"]!!.jsonObject["required"]!!.jsonArray.size)
    }

    @Test fun wrongKeyGivesGermanMessage() = withServer(401, """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""") { url, _ ->
        try {
            runBlocking { ClaudePlanner.plan("sk-ant-wrong", recipe, url) }
            fail("expected an error")
        } catch (e: ClaudeException) {
            assertTrue(e.message!!.contains("Schlüssel stimmt nicht"))
        }
    }

    @Test fun refusalGivesGermanMessage() = withServer(200, response("", stop = "refusal")) { url, _ ->
        try {
            runBlocking { ClaudePlanner.plan("sk-ant-test", recipe, url) }
            fail("expected an error")
        } catch (e: ClaudeException) {
            assertTrue(e.message!!.contains("abgelehnt"))
        }
    }

    private fun response(text: String, stop: String = "end_turn"): String = buildJsonObject {
        put("id", "msg_test")
        put("type", "message")
        put("role", "assistant")
        put("model", ClaudePlanner.MODEL)
        put("content", kotlinx.serialization.json.buildJsonArray {
            add(buildJsonObject { put("type", "text"); put("text", text) })
        })
        put("stop_reason", stop)
        put("stop_sequence", kotlinx.serialization.json.JsonNull)
        put("usage", buildJsonObject { put("input_tokens", 100); put("output_tokens", 200) })
    }.toString()

    private fun withServer(status: Int, reply: String, block: (String, List<String>) -> Unit) {
        val seen = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            seen += ex.requestBody.readBytes().decodeToString()
            val bytes = reply.toByteArray()
            ex.responseHeaders.add("content-type", "application/json")
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}", seen)
        } finally {
            server.stop(0)
        }
    }

}
