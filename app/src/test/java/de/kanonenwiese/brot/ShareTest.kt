package de.kanonenwiese.brot

import de.kanonenwiese.brot.bake.Bake
import de.kanonenwiese.brot.bake.BakeShare
import de.kanonenwiese.brot.plan.BakePlan
import de.kanonenwiese.brot.plan.PlanStep
import de.kanonenwiese.brot.plan.Wait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareTest {
    private val plan = BakePlan(
        steps = listOf(
            PlanStep("Hauptteig kneten", 15, Wait("Stockgare", 120, 180, 240)),
            PlanStep("Formen", 10, Wait("Stückgare", 60, 60, 60)),
            PlanStep("Backen", 45),
        ),
    )
    private val bake = Bake(
        id = "a1", recipeSlug = "roggen", recipeName = "Roggenmischbrot – „Ömas“", plan = plan,
        waits = listOf(180, 60, 0), starts = listOf(1_800_000_000_000, 1_800_011_700_000, 1_800_015_900_000), done = 1,
    )

    @Test fun roundTrip() {
        val link = BakeShare.link(bake)
        assertTrue(link.startsWith("https://doenke.github.io/brot/teilen/#"))
        assertTrue("short enough for a message: ${link.length}", link.length < 600)
        val shared = BakeShare.decode(link)!!
        assertEquals("a1", shared.id)
        assertEquals(bake.recipeName, shared.name)
        assertEquals(plan, shared.plan)
        assertEquals(1, shared.done)
        // The app button on the page uses the custom scheme with the same data.
        assertEquals(shared, BakeShare.decode("brot://teilen#" + link.substringAfter('#')))
    }

    @Test fun importNewAndUpdate() {
        val shared = BakeShare.decode(BakeShare.link(bake))!!
        val mine = BakeShare.toBake(shared, null)
        assertNotEquals("a1", mine.id)
        assertEquals("a1", mine.shareId)
        assertEquals(bake.starts, mine.starts)
        // The sender pressed "+15 min" and shares again: the copy here gets the new times, keeps its id.
        val later = bake.snooze(1, 15, 0)
        val updated = BakeShare.toBake(BakeShare.decode(BakeShare.link(later))!!, mine)
        assertEquals(mine.id, updated.id)
        assertEquals(later.starts, updated.starts)
        // Sharing the copy on keeps the original id.
        assertEquals("a1", BakeShare.decode(BakeShare.link(updated))!!.id)
    }

    @Test fun garbage() {
        assertNull(BakeShare.decode("https://example.org/#abc"))
        assertNull(BakeShare.decode("https://doenke.github.io/brot/teilen/#kaputt!!"))
        assertNull(BakeShare.decode("https://doenke.github.io/brot/teilen/"))
    }
}
