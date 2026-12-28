package com.sagar.fluenty.personal

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.media.audiofx.AcousticEchoCanceler
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.IOException

@Suppress("DEPRECATION")
internal class PhoneCallAudio(context: Context, private val mouth: (Float) -> Unit = {}, lostFocus: () -> Unit) : CallAudio {
    private val face = PlaybackFace()
    private val manager = context.getSystemService(AudioManager::class.java)
    private val focus = AudioManager.OnAudioFocusChangeListener { change ->
        if (change < 0) lostFocus()
    }
    private var previousMode: Int? = null
    private lateinit var mic: AudioRecord
    private lateinit var speaker: AudioTrack
    private var echo: AcousticEchoCanceler? = null
    private data class Chunk(val generation: Int, val pcm: ByteArray)
    private val queue = Channel<Chunk>(512)
    private var generation = 0
    private val echoGuard = EchoGuard()

    init {
        try { open() } catch (e: Exception) { close(); throw e }
    }

    @SuppressLint("MissingPermission")
    private fun open() {
        val input = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val output = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(input > 0 && output > 0) { "O aparelho não disponibilizou o formato de áudio da chamada." }
        check(manager.requestAudioFocus(focus, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { "Outro aplicativo está usando o áudio do aparelho." }
        previousMode = manager.mode
        manager.mode = AudioManager.MODE_IN_COMMUNICATION
        mic = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(input * 2, 3200))
        check(mic.state == AudioRecord.STATE_INITIALIZED) { "Não foi possível abrir o microfone." }
        if (AcousticEchoCanceler.isAvailable()) {
            echo = runCatching { AcousticEchoCanceler.create(mic.audioSessionId) }.getOrNull()
            runCatching { echo?.enabled = true }
        }
        speaker = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(output, 4800)).setTransferMode(AudioTrack.MODE_STREAM).build()
        speaker.play()
        mic.startRecording()
        check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "O microfone não iniciou." }
    }

    override suspend fun capture(send: (ByteArray) -> Unit) {
        val buffer = ByteArray(1280)
        while (currentCoroutineContext().isActive) {
            synchronized(this) {
                mouth(face.level(speaker.playbackHeadPosition.toLong() and 0xffffffffL))
            }
            val count = mic.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING)
            if (count < 0) throw IOException("A captura do microfone foi interrompida.")
            if (count > 0) send(buffer.copyOf(count).also(echoGuard::suppressEcho))
            delay(20)
        }
    }

    @Synchronized override fun enqueue(pcm: ByteArray) {
        if (!queue.trySend(Chunk(generation, pcm)).isSuccess) {
            queue.tryReceive()
            queue.trySend(Chunk(generation, pcm))
        }
    }

    override suspend fun play() {
        for (chunk in queue) {
            var offset = 0
            while (offset < chunk.pcm.size) {
                currentCoroutineContext().ensureActive()
                val count = synchronized(this) {
                    if (generation != chunk.generation) return@synchronized null
                    speaker.write(chunk.pcm, offset, chunk.pcm.size - offset, AudioTrack.WRITE_NON_BLOCKING).also {
                        if (it > 0) {
                            echoGuard.played(chunk.pcm, offset, it)
                            face.append(chunk.pcm, offset, it)
                        }
                    }
                } ?: break
                if (count < 0) throw IOException("Falha na saída de voz do aparelho.")
                offset += count
                if (count == 0) delay(8)
            }
        }
    }

    @Synchronized override fun interrupt() {
        generation++
        while (queue.tryReceive().isSuccess) { /* Discard the interrupted response. */ }
        speaker.pause()
        speaker.flush()
        face.reset()
        mouth(0f)
        speaker.play()
    }

    override fun close() {
        mouth(0f)
        queue.cancel()
        if (::mic.isInitialized) { runCatching { mic.stop() }; mic.release() }
        echo?.release()
        if (::speaker.isInitialized) { runCatching { speaker.pause(); speaker.flush() }; speaker.release() }
        previousMode?.let { if (manager.mode == AudioManager.MODE_IN_COMMUNICATION) manager.mode = it }
        manager.abandonAudioFocus(focus)
    }
}
