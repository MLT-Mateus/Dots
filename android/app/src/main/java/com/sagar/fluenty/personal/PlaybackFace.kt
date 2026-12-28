package com.sagar.fluenty.personal

/** PCM windows indexed by AudioTrack playback frames, independent of network timing. */
internal class PlaybackFace {
    private data class Window(val end: Long, val level: Float)
    private val windows = java.util.ArrayDeque<Window>()
    private var written = 0L
    private var lastPosition = -1L
    private var filtered = 0f
    @Synchronized fun append(pcm: ByteArray, offset: Int, count: Int) {
        var start = offset
        while (start + 1 < offset + count) {
            val end = minOf(start + 480, offset + count)
            var power = 0.0
            var i = start
            while (i + 1 < end) {
                val sample = ((pcm[i].toInt() and 255) or (pcm[i + 1].toInt() shl 8)).toDouble()
                power += sample * sample
                i += 2
            }
            written += (end - start) / 2
            val rms = kotlin.math.sqrt(power / ((end - start) / 2)).toFloat() / 32768f
            windows.add(Window(written, if (rms < .008f) 0f else (rms * 5f).coerceAtMost(1f)))
            start = end
        }
    }
    @Synchronized fun level(position: Long): Float {
        while (windows.isNotEmpty() && windows.first.end <= position) windows.removeFirst()
        val target = windows.peekFirst()?.level ?: 0f
        // Smooth voiced changes using played time. Silence is immediate, with no animated tail.
        if (target == 0f) filtered = 0f
        else if (lastPosition < 0 || position < lastPosition) filtered = target
        else {
            val elapsedMs = (position - lastPosition) / 24f
            val timeConstant = if (target > filtered) 25f else 45f
            val blend = 1f - kotlin.math.exp(-elapsedMs / timeConstant)
            filtered += (target - filtered) * blend
        }
        lastPosition = position
        return filtered
    }
    @Synchronized fun reset() { windows.clear(); written = 0; lastPosition = -1; filtered = 0f }
}
