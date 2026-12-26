package com.sagar.fluenty.personal

import org.junit.Assert.assertArrayEquals
import org.junit.Test
import kotlin.random.Random

class EchoGuardTest {
    private fun pcm(samples: List<Int>, repeats: Int): ByteArray {
        val buffer = java.nio.ByteBuffer.allocate(samples.size * repeats * 2)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        samples.forEach { value -> repeat(repeats) { buffer.putShort(value.toShort()) } }
        return buffer.array()
    }

    @Test fun rejectsDelayedPlaybackButPassesAnIndependentVoice() {
        val random = Random(7)
        val source = List(500) { random.nextInt(-10000, 10000) }
        val guard = EchoGuard()
        val played = pcm(source, 6)
        guard.played(played, 0, played.size)
        val echo = pcm(source.subList(80, 160).map { it / 4 }, 4)
        guard.suppressEcho(echo)
        assertArrayEquals(ByteArray(echo.size), echo)
        val mixed = pcm(source.subList(80, 160).map { it / 4 + random.nextInt(-8000, 8000) }, 4)
        val original = mixed.copyOf()
        guard.suppressEcho(mixed)
        assertArrayEquals(original, mixed)
    }
}
