package com.zhangwei.voice

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder

/** 16kHz 单声道录音，回调 float32 样本（-1..1）。 */
class AudioRecorder(
    private val onSamples: (FloatArray) -> Unit,
    private val onError: (String) -> Unit = {}
) {

    @Volatile
    private var running = false
    private var record: AudioRecord? = null
    private var thread: Thread? = null

    val isRecording: Boolean get() = running

    fun start() {
        if (running) return
        val sampleRate = 16000
        val bufSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize * 2
            )
        } catch (e: Exception) {
            onError(e.message ?: "录音初始化失败")
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            onError("录音初始化失败")
            return
        }
        record = rec
        running = true
        try {
            rec.startRecording()
        } catch (e: Exception) {
            running = false
            rec.release()
            onError(e.message ?: "无法开始录音")
            return
        }

        thread = Thread {
            val buf = ShortArray(1600) // 100ms @16k
            while (running) {
                val n = try {
                    rec.read(buf, 0, buf.size)
                } catch (e: Exception) {
                    running = false
                    onError(e.message ?: "录音读取失败")
                    break
                }
                if (n > 0) {
                    val f = FloatArray(n)
                    for (i in 0 until n) f[i] = buf[i] / 32768f
                    onSamples(f)
                } else if (n == AudioRecord.ERROR_INVALID_OPERATION || n == AudioRecord.ERROR_BAD_VALUE) {
                    running = false
                    onError("录音出错")
                    break
                }
            }
        }
        thread?.start()
    }

    fun stop() {
        running = false
        try { thread?.join(600) } catch (_: InterruptedException) {}
        thread = null
        try { record?.stop() } catch (_: Exception) {}
        try { record?.release() } catch (_: Exception) {}
        record = null
    }
}
