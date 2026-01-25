package info.benjaminhill.pixel4vison

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObjectTrackerTest {

    @Test
    fun testTracking() {
        val tracker = ObjectTracker()

        // Frame 1: Object A appears
        val rectA1 = SimpleRect(0f, 0f, 100f, 100f)
        val detA1 = SimpleDetection("ObjectA", 0.9f, rectA1)

        val tracks1 = tracker.process(listOf(detA1), 1000)
        assertEquals(1, tracks1.size)
        assertEquals("ObjectA", tracks1[0].label)
        assertEquals(0, tracks1[0].staleness)

        val idA = tracks1[0].id

        // Frame 2: Object A moves slightly (high overlap)
        val rectA2 = SimpleRect(10f, 10f, 110f, 110f) // Shifted by 10
        val detA2 = SimpleDetection("ObjectA", 0.85f, rectA2)

        val tracks2 = tracker.process(listOf(detA2), 2000)
        assertEquals(1, tracks2.size)
        assertEquals(idA, tracks2[0].id) // Should be same ID
        assertEquals(0, tracks2[0].staleness)
        assertEquals(rectA2, tracks2[0].rect) // Position updated

        // Frame 3: Object A disappears (Missed detection)
        val tracks3 = tracker.process(emptyList(), 3000)
        assertEquals(1, tracks3.size)
        assertEquals(idA, tracks3[0].id)
        assertEquals(1, tracks3[0].staleness) // Staleness increased
        assertEquals(rectA2, tracks3[0].rect) // Position stale

        // Frame 4-13: Object A remains missing
        var currentTracks = tracks3
        for (i in 1..9) {
            currentTracks = tracker.process(emptyList(), 3000 + i * 1000L)
            assertEquals(1, currentTracks.size)
            assertEquals(1 + i, currentTracks[0].staleness)
        }
        // At this point staleness is 10.

        // Frame 14: Object A still missing -> Should expire
        // Staleness was 10. Next process increments to 11 and removes.
        val tracksExpired = tracker.process(emptyList(), 13000)
        assertEquals(0, tracksExpired.size)
    }

    @Test
    fun testDistinctObjects() {
        val tracker = ObjectTracker()

        // Object A and Object B (non-overlapping)
        val rectA = SimpleRect(0f, 0f, 100f, 100f)
        val rectB = SimpleRect(200f, 200f, 300f, 300f)

        val detA = SimpleDetection("ObjectA", 0.9f, rectA)
        val detB = SimpleDetection("ObjectB", 0.8f, rectB)

        val tracks = tracker.process(listOf(detA, detB), 1000)
        assertEquals(2, tracks.size)
    }

    @Test
    fun testReacquire() {
         val tracker = ObjectTracker()

        // Frame 1: Object A
        val rectA1 = SimpleRect(0f, 0f, 100f, 100f)
        val detA1 = SimpleDetection("ObjectA", 0.9f, rectA1)
        val tracks1 = tracker.process(listOf(detA1), 1000)
        val idA = tracks1[0].id

        // Frame 2: Missed
        val tracks2 = tracker.process(emptyList(), 2000)
        assertEquals(1, tracks2[0].staleness)

        // Frame 3: Reacquired (same location)
        val tracks3 = tracker.process(listOf(detA1), 3000)
        assertEquals(1, tracks3.size)
        assertEquals(idA, tracks3[0].id)
        assertEquals(0, tracks3[0].staleness)
    }
}
