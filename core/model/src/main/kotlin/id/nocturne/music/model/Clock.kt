package id.nocturne.music.model

import java.time.Instant

interface Clock {
    fun nowEpochMillis(): Long

    fun nowInstant(): Instant

    fun elapsedRealtimeMillis(): Long
}

class SystemClock(
    private val nanoTime: () -> Long = System::nanoTime,
    private val epochMillis: () -> Long = System::currentTimeMillis,
) : Clock {
    override fun nowEpochMillis(): Long = epochMillis()

    override fun nowInstant(): Instant = Instant.ofEpochMilli(nowEpochMillis())

    override fun elapsedRealtimeMillis(): Long = nanoTime() / NANOS_PER_MILLI

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
