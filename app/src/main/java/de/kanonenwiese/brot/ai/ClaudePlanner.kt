package de.kanonenwiese.brot.ai

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaJsonOutputFormat
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.plan.BakePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** German message for the user when Claude could not make a plan. */
class ClaudeException(message: String) : Exception(message)

/** Asks Claude for a bake plan from a Mealie recipe (only when the user stored an API key). */
object ClaudePlanner {
    const val MODEL = "claude-opus-5-6"

    /** [baseUrl] only for tests (a local fake server). */
    suspend fun plan(apiKey: String, recipe: Recipe, baseUrl: String? = null): BakePlan = withContext(Dispatchers.IO) {
        val client = AnthropicOkHttpClient.builder().apiKey(apiKey).apply { baseUrl?.let { baseUrl(it) } }.maxRetries(1).build()
        try {
            val params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(16000L)
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .system(PlanPrompt.SYSTEM)
                .outputConfig(
                    BetaOutputConfig.builder()
                        .effort(BetaOutputConfig.Effort.MEDIUM)
                        .format(
                            BetaJsonOutputFormat.builder()
                                .schema(BetaJsonOutputFormat.Schema.builder().apply {
                                    PlanPrompt.schema.forEach { (k, v) -> putAdditionalProperty(k, JsonValue.from(v)) }
                                }.build())
                                .build(),
                        )
                        .build(),
                )
                .addUserMessage(PlanPrompt.recipeText(recipe))
                .build()
            val response = client.beta().messages().create(params)
            when (response.stopReason().orElse(null)) {
                BetaStopReason.END_TURN -> Unit
                BetaStopReason.REFUSAL -> throw ClaudeException("Claude hat die Anfrage abgelehnt. Leg den Plan bitte von Hand an.")
                BetaStopReason.MAX_TOKENS -> throw ClaudeException("Claudes Antwort war zu lang. Bitte noch einmal versuchen.")
                else -> throw ClaudeException("Claude hat keinen Plan geliefert. Bitte noch einmal versuchen.")
            }
            val text = response.content().mapNotNull { it.text().orElse(null)?.text() }.lastOrNull()
                ?: throw ClaudeException("Claude hat keinen Plan geliefert. Bitte noch einmal versuchen.")
            PlanPrompt.parse(text, recipe.ingredientLines) ?: throw ClaudeException("Claudes Plan konnte ich nicht lesen. Bitte noch einmal versuchen.")
        } catch (e: UnauthorizedException) {
            throw ClaudeException("Der Anthropic-Schlüssel stimmt nicht. Bitte in den Einstellungen prüfen.")
        } catch (e: PermissionDeniedException) {
            throw ClaudeException("Dieser Anthropic-Schlüssel darf das Modell nicht nutzen.")
        } catch (e: RateLimitException) {
            throw ClaudeException("Claude ist gerade ausgelastet oder das Guthaben ist aufgebraucht. Bitte später noch einmal.")
        } catch (e: AnthropicServiceException) {
            throw ClaudeException("Claude antwortet mit einem Fehler (${e.statusCode()}). Bitte später noch einmal.")
        } catch (e: AnthropicIoException) {
            throw ClaudeException("Claude ist nicht erreichbar. Bist du online?")
        } finally {
            client.close()
        }
    }
}
