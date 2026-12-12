package id.nocturne.music.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AppResultTest {
    @Test
    fun `success exposes its value`() {
        val result = AppResult.Success("value")

        assertEquals("value", result.getOrNull())
        assertNull(result.errorOrNull())
    }

    @Test
    fun `failure exposes its error`() {
        val result = AppResult.Failure(DomainError.NotFound)

        assertNull(result.getOrNull())
        assertSame(DomainError.NotFound, result.errorOrNull())
    }

    @Test
    fun `map transforms success and preserves failure`() {
        val mapped = AppResult.Success(2).map { it * 3 }
        val failed: AppResult<Int> = AppResult.Failure(DomainError.Timeout)

        assertEquals(AppResult.Success(6), mapped)
        assertEquals(AppResult.Failure(DomainError.Timeout), failed.map { it * 3 })
    }

    @Test
    fun `fold selects the matching branch`() {
        val text = AppResult.Success(4).fold(
            onSuccess = { "ok:$it" },
            onFailure = { "error" },
        )

        assertEquals("ok:4", text)
    }
}
