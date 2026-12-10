package dev.dotp.rx.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class OutcomeTest {

    @Test
    fun mapFlatMapAndGetOrNullBehaveAsExpected() {
        val success: Outcome<Int> = Outcome.Success(21)
        assertEquals(42, success.map { it * 2 }.getOrNull())
        assertEquals(Outcome.Success("21"), success.flatMap { Outcome.Success(it.toString()) })

        val failure: Outcome<Int> = Outcome.Failure(AppError.Validation("qty", "Must be positive"))
        assertNull(failure.map { it * 2 }.getOrNull())
        assertIs<Outcome.Failure>(failure.flatMap { Outcome.Success(1) })
    }

    @Test
    fun outcomeHelperConvertsThrownAppErrorToFailure() {
        val result = outcome<Int> {
            throw AppError.Conflict("Stale state")
        }
        val failure = assertIs<Outcome.Failure>(result)
        assertIs<AppError.Conflict>(failure.error)
        assertEquals("Stale state", failure.error.message)
    }
}
