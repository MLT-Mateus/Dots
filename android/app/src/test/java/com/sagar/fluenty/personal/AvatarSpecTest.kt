package com.sagar.fluenty.personal

import org.junit.Assert.*
import org.junit.Test

class AvatarSpecTest {
    private val spec = AvatarSpec(2, true, "avatar_default_atlas", 10, 10, "row", 25,
        listOf(2, 5, 8, 9, 8, 5, 2, 0))

    @Test fun rejectsUnreviewedAndInvalidAtlases() {
        assertTrue(spec.valid())
        assertFalse(spec.copy(reviewed = false).valid())
        assertFalse(spec.copy(blink = listOf(10, 0)).valid())
        assertFalse(spec.copy(mouthAxis = "unknown").valid())
        assertFalse(spec.copy(blink = listOf(2, 5)).valid())
    }

    @Test fun blinkNeverOpensMouthDuringSilence() {
        for (eye in spec.blink) assertEquals(eye to 0, spec.cell(0f, eye))
        assertEquals(0 to 9, spec.cell(1f, 0))
        assertEquals(0 to 9, spec.cell(20f, 0))
        assertEquals(0 to 0, spec.cell(Float.NaN, 0))
        assertEquals(0 to 0, spec.cell(-1f, 0))
    }
}
