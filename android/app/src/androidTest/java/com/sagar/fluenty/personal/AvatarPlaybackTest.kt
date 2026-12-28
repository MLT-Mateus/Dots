package com.sagar.fluenty.personal

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlin.math.sin

class AvatarPlaybackTest {
    @get:Rule val screen = createAndroidComposeRule<ComponentActivity>()

    @Test fun playbackChangesVisiblePortraitAndInterruptRestoresRest() = runBlocking {
        val ctx = screen.activity
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(ctx.packageName, Manifest.permission.RECORD_AUDIO)
        val level = mutableFloatStateOf(0f)
        screen.setContent { SpriteAvatar(level.floatValue, Modifier.testTag("avatar")) }
        fun portrait() = screen.onNodeWithTag("avatar").captureToImage().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        val resting = portrait()
        PhoneCallAudio(ctx, { level.floatValue = it }) {}.use { device ->
            val capture = launch(Dispatchers.IO) { device.capture {} }
            val play = launch(Dispatchers.IO) { device.play() }
            try {
                val pcm = ByteArray(144000)
                for (i in 0 until pcm.size / 2) {
                    val value = (8000 * sin(i * 0.07)).toInt()
                    pcm[2*i] = value.toByte()
                    pcm[2*i+1] = (value shr 8).toByte()
                }
                device.enqueue(pcm)
                screen.waitUntil(5000) { level.floatValue > 0.1f }
                assertFalse("Speech must visibly change the portrait", resting.sameAs(portrait()))
                device.interrupt()
                screen.waitUntil(5000) { level.floatValue == 0f }
                assertTrue("Interrupt must restore the closed mouth", resting.sameAs(portrait()))
            } finally { capture.cancelAndJoin(); play.cancelAndJoin() }
        }
    }
}
