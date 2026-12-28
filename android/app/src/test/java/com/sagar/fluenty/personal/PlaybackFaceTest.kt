package com.sagar.fluenty.personal

import org.junit.Assert.*
import org.junit.Test

class PlaybackFaceTest {
    @Test fun bufferedSpeechDoesNotMoveMouthDuringPlayedSilence() {
        val face = PlaybackFace()
        val silence = ByteArray(4800)
        val voice = ByteArray(4800) { if (it % 2 == 0) 0 else 32 }
        face.append(silence, 0, silence.size)
        face.append(voice, 0, voice.size)
        assertEquals(0f, face.level(0))
        assertEquals(0f, face.level(2399))
        assertTrue(face.level(2400) > 0)
        assertTrue(face.level(4799) > 0)
        assertEquals(0f, face.level(4800))
    }

    @Test fun newResponseAfterInterruptStartsOnNewPlaybackClock() {
        val face = PlaybackFace()
        val voice = ByteArray(480) { if (it % 2 == 0) 0 else -32 }
        face.append(voice, 0, voice.size)
        assertTrue(face.level(0) > 0)
        face.reset()
        assertEquals(0f, face.level(0))
        face.append(ByteArray(480), 0, 480)
        face.append(voice, 0, voice.size)
        assertEquals(0f, face.level(239))
        assertTrue(face.level(240) > 0)
        assertEquals(0f, face.level(480))
    }

    @Test fun followsPlayedPositionAndClosesAtSilenceAndReset() {
        val face = PlaybackFace()
        val voice = ByteArray(480) { if (it % 2 == 0) 0 else 32 }
        face.append(voice, 0, voice.size)
        face.append(ByteArray(480), 0, 480)
        assertTrue(face.level(0) > 0)
        assertTrue(face.level(239) > 0)
        assertEquals(0f, face.level(240))
        assertEquals(0f, face.level(480))
        face.append(voice, 0, voice.size)
        face.reset()
        assertEquals(0f, face.level(0))
    }
}
