package de.kanonenwiese.brot.data

import de.kanonenwiese.brot.mealie.MealieClient
import de.kanonenwiese.brot.mealie.MealieException
import de.kanonenwiese.brot.mealie.Recipe
import de.kanonenwiese.brot.mealie.RecipeSummary
import de.kanonenwiese.brot.plan.BakePlan
import kotlinx.coroutines.flow.first
import java.util.concurrent.ConcurrentHashMap

/** Mealie access with the current settings and a small in-memory cache (list, recipes, pictures). */
class MealieRepository(private val settings: SettingsRepository) {
    private val recipes = ConcurrentHashMap<String, Recipe>()
    private val images = ConcurrentHashMap<String, ByteArray>()
    var lastList: List<RecipeSummary>? = null
        private set

    private suspend fun client(): Pair<MealieClient, Settings> {
        val s = settings.settings.first()
        if (!s.mealieConfigured) throw MealieException("Mealie ist noch nicht eingerichtet (Einstellungen).")
        return MealieClient(s.mealieUrl, s.mealieToken) to s
    }

    suspend fun breadRecipes(): List<RecipeSummary> {
        val (c, s) = client()
        return c.breadRecipes(s.breadTag).also { lastList = it }
    }

    fun cachedRecipe(slug: String): Recipe? = recipes[slug]

    @Volatile private var group: Pair<String, String?>? = null

    /** Link to the recipe in Mealie; null without Mealie or while it cannot be reached (the group is asked once). */
    suspend fun recipePage(slug: String): String? {
        val s = settings.settings.first()
        if (!s.mealieConfigured) return null
        val c = MealieClient(s.mealieUrl, s.mealieToken)
        val g = group?.takeIf { it.first == s.mealieUrl }
            ?: (s.mealieUrl to (runCatching { c.self() }.getOrNull() ?: return null).groupSlug).also { group = it }
        return c.recipePage(slug, g.second)
    }

    suspend fun recipe(slug: String): Recipe = client().first.recipe(slug).also { recipes[slug] = it }

    suspend fun savePlan(slug: String, plan: BakePlan?): Recipe = client().first.savePlan(slug, plan).also { recipes[slug] = it }

    suspend fun markMade(recipe: Recipe, subject: String, message: String, at: String) =
        client().first.markMade(recipe, subject, message, at)

    suspend fun image(recipeId: String): ByteArray? {
        images[recipeId]?.let { return it }
        return client().first.image(recipeId)?.also { images[recipeId] = it }
    }
}
