package dev.dotp.rx.core.common

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class UuidV7Test {

    private val uuidRegex = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")

    @Test
    fun generatesTenThousandUniqueValidAndSortableIds() {
        val start = Instant.parse("2026-12-10T10:00:00Z")
        val timeProvider = FixedTimeProvider(start)
        val generator = UuidV7Generator(timeProvider = timeProvider, random = Random(12345))

        val ids = ArrayList<String>(10_000)
        repeat(10_000) { i ->
            val id = generator.nextId()
            assertTrue(uuidRegex.matches(id), "Invalid UUIDv7 format at #$i: $id")
            assertEquals('7', id[14], "Version nibble must be 7")
            assertTrue(id[19] in setOf('8', '9', 'a', 'b'), "Variant bits must be 10 (hex 8/9/a/b)")
            ids += id
            if (i % 5 == 0) {
                timeProvider.advanceBy(1.milliseconds)
            }
        }

        assertEquals(10_000, ids.toSet().size)
    }

    @Test
    fun increasingMillisecondsSortLexicographically() {
        val rng = Random(99)
        val baseMs = 1_797_000_000_000L
        val ids = (0 until 500).map { offset ->
            UuidV7Generator.generate(epochMillis = baseMs + offset, random = rng)
        }
        assertEquals(ids, ids.sorted())
    }
}
