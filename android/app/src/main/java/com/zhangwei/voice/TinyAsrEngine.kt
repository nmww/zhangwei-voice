package com.zhangwei.voice

import android.content.Context
import org.json.JSONArray
import java.io.File

/**
 * JNI 封装：加载 TinyASR 模型、启动/驱动识别会话、语种检测。
 * 模型文件由调用方先从 assets 解压到 filesDir，这里用路径加载（流式、内存友好）。
 */
object TinyAsrEngine {

    init {
        System.loadLibrary("zhangwei_voice")
    }

    private external fun nativeVersion(): Int
    private external fun nativeLoad(asrPaths: String, vadPath: String, paraPath: String, lidPath: String): Long
    private external fun nativeLangs(handle: Long): String
    private external fun nativeDetect(handle: Long, samples: FloatArray): String?
    private external fun nativeSessionNew(handle: Long, lang: String, beam: Int, lowCpu: Boolean): Long
    private external fun nativeSessionPush(session: Long, samples: FloatArray): String?
    private external fun nativeSessionFinish(session: Long): String?
    private external fun nativeSessionFree(session: Long)
    private external fun nativeFree(handle: Long)

    @Volatile
    private var handle: Long = 0L

    val version: Int get() = nativeVersion()

    /** 内置模型清单（assets/models 下的未压缩文件名）。 */
    val bundledModels = listOf(
        "zh.tzf",
        "en-es-it-pt.tzf",
        "silero_vad.onnx",
        "tinylid.bin",
        "tinypar.tpar"
    )

    /** 把 assets/models 里的模型复制到 filesDir/models，返回该目录。 */
    fun prepareModels(context: Context): File {
        val dir = File(context.filesDir, "models").apply { mkdirs() }
        for (n in bundledModels) {
            val f = File(dir, n)
            if (!f.exists() || f.length() == 0L) {
                context.assets.open("models/$n").use { input ->
                    f.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
        return dir
    }

    /** 加载中文 + 英语（含西/意/葡）两个识别模型、VAD、段落、语种识别。 */
    fun load(dir: File): Boolean {
        val asr = listOf(
            File(dir, "zh.tzf").absolutePath,
            File(dir, "en-es-it-pt.tzf").absolutePath
        ).joinToString(",")
        val vad = File(dir, "silero_vad.onnx").absolutePath
        val para = File(dir, "tinypar.tpar").absolutePath
        val lid = File(dir, "tinylid.bin").absolutePath
        handle = nativeLoad(asr, vad, para, lid)
        return handle != 0L
    }

    /** 所有已加载模型支持的语言代码。 */
    fun langs(): List<String> {
        if (handle == 0L) return emptyList()
        return nativeLangs(handle).split(",").filter { it.isNotBlank() }
    }

    /** 语种识别，返回 "lang|prob"，无语音时为 null。 */
    fun detectLang(samples: FloatArray): String? {
        if (handle == 0L) return null
        return nativeDetect(handle, samples)
    }

    fun newSession(lang: String, beam: Int = 4, lowCpu: Boolean = true): Long {
        if (handle == 0L) return 0L
        return nativeSessionNew(handle, lang, beam, lowCpu)
    }

    fun push(session: Long, samples: FloatArray): List<AsrEvent> {
        if (session == 0L) return emptyList()
        val json = nativeSessionPush(session, samples) ?: return emptyList()
        return parseEvents(json)
    }

    fun finish(session: Long): List<AsrEvent> {
        if (session == 0L) return emptyList()
        val json = nativeSessionFinish(session) ?: return emptyList()
        return parseEvents(json)
    }

    fun freeSession(session: Long) {
        if (session != 0L) nativeSessionFree(session)
    }

    fun release() {
        if (handle != 0L) {
            nativeFree(handle)
            handle = 0L
        }
    }

    private fun parseEvents(json: String): List<AsrEvent> {
        val arr = JSONArray(json)
        val out = ArrayList<AsrEvent>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            when (o.optString("type")) {
                "commit" -> out.add(AsrEvent.Commit(parseWords(o.optJSONArray("words"))))
                "replace" -> out.add(AsrEvent.Replace(parseWords(o.optJSONArray("words"))))
                "partial" -> out.add(
                    AsrEvent.Partial(
                        parseWords(o.optJSONArray("open")),
                        parseWords(o.optJSONArray("tail"))
                    )
                )
                "eou" -> out.add(AsrEvent.Eou(o.optDouble("at").toFloat(), o.optDouble("p").toFloat()))
            }
        }
        return out
    }

    private fun parseWords(a: JSONArray?): List<Word> {
        if (a == null) return emptyList()
        val out = ArrayList<Word>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out.add(
                Word(
                    text = o.getString("text"),
                    start = o.optDouble("start").toFloat(),
                    end = o.optDouble("end").toFloat(),
                    join = o.optBoolean("join", false)
                )
            )
        }
        return out
    }
}

data class Word(val text: String, val start: Float, val end: Float, val join: Boolean)

sealed class AsrEvent {
    data class Commit(val words: List<Word>) : AsrEvent()
    data class Replace(val words: List<Word>) : AsrEvent()
    data class Partial(val open: List<Word>, val tail: List<Word>) : AsrEvent()
    data class Eou(val at: Float, val p: Float) : AsrEvent()
}
