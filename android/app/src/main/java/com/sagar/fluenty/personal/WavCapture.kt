package com.sagar.fluenty.personal

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.Future

class WavCapture {
    private val rate = 16000
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var active = false
    private var recording: AudioRecord? = null
    private var task: Future<ByteArray>? = null

    @SuppressLint("MissingPermission")
    fun start() {
        check(recording == null)
        val minimum = AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
        require(minimum>0) { "Este microfone não aceita áudio PCM a 16 kHz." }
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT, minimum.coerceAtLeast(4096)*2)
        try {
            check(rec.state==AudioRecord.STATE_INITIALIZED)
            rec.startRecording()
            check(rec.recordingState==AudioRecord.RECORDSTATE_RECORDING)
        } catch(e:Exception) { rec.release(); throw e }
        recording=rec
        active=true
        task=executor.submit<ByteArray> {
            val buffer=ByteArray(4096)
            val data=ByteArrayOutputStream()
            val max=rate*2*45
            while(active && data.size()<max) {
                val count=rec.read(buffer,0,minOf(buffer.size,max-data.size()))
                if(count<0 && active) throw IllegalStateException("A captura de áudio falhou.")
                if(count>0) data.write(buffer,0,count)
            }
            data.toByteArray()
        }
    }
    fun finish(): ByteArray {
        val rec=recording ?: error("Gravação ausente.")
        active=false
        try {
            rec.stop()
            val pcm=task!!.get()
            require(pcm.size>=rate/5) { "Gravação muito curta." }
            val out=ByteBuffer.allocate(44+pcm.size).order(ByteOrder.LITTLE_ENDIAN)
            out.put("RIFF".toByteArray()).putInt(36+pcm.size).put("WAVEfmt ".toByteArray())
            out.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate*2).putShort(2).putShort(16)
            out.put("data".toByteArray()).putInt(pcm.size).put(pcm)
            return out.array()
        } finally { rec.release();recording=null;task=null }
    }
    fun close(){if(recording!=null)runCatching { finish() };executor.shutdownNow()}
}
