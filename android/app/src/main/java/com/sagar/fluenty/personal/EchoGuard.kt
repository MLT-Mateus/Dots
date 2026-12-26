package com.sagar.fluenty.personal

import kotlin.math.sqrt

/** Compare microphone frames to recently submitted speaker PCM on a common 4 kHz grid. */
internal class EchoGuard {
    private val reference = IntArray(2400)
    private var written = 0L
    private var skip = 0
    private var lastPlayback = 0L

    private fun sample(bytes: ByteArray, i: Int) =
        (bytes[i].toInt() and 255) or (bytes[i + 1].toInt() shl 8)

    @Synchronized fun played(bytes: ByteArray, offset: Int, length: Int) {
        var i = skip
        while (i + 1 < length) {
            reference[(written++ % reference.size).toInt()] = sample(bytes, offset + i)
            i += 12
        }
        skip = i - length
        lastPlayback = System.nanoTime()
    }

    @Synchronized fun suppressEcho(frame: ByteArray) {
        if (System.nanoTime() - lastPlayback > 600_000_000L) return
        val count = frame.size / 8
        if (count < 48) return
        val mic = IntArray(count) { sample(frame, it * 8) }
        val energy = mic.sumOf { it.toDouble() * it }
        if (energy == 0.0) return
        for (start in maxOf(0L, written - reference.size)..(written - count)) {
            var cross = 0.0
            var power = 0.0
            var index = (start % reference.size).toInt()
            for (v in mic) {
                val r = reference[index].toDouble()
                if (++index == reference.size) index = 0
                cross += v * r
                power += r * r
            }
            if (power > 0 && kotlin.math.abs(cross) > 0.90 * sqrt(power * energy)) {
                frame.fill(0)
                return
            }
        }
    }
}
