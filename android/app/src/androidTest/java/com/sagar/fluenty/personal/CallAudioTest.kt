package com.sagar.fluenty.personal

import android.Manifest
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAudioTest {
    @Test fun microphoneAndPlaybackCanRestartAfterInterruption() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        repeat(2) {
            PhoneCallAudio(context) {}.use { device ->
                val firstChunk = CompletableDeferred<Int>()
                val mic = launch(Dispatchers.IO) { device.capture { firstChunk.complete(it.size) } }
                val speaker = launch(Dispatchers.IO) { device.play() }
                try {
                    assertTrue(withTimeout(5000) { firstChunk.await() } > 0)
                    device.enqueue(ByteArray(4800))
                    delay(120)
                    device.interrupt()
                    device.enqueue(ByteArray(2400))
                    delay(80)
                } finally { mic.cancelAndJoin(); speaker.cancelAndJoin() }
            }
        }
    }
}
