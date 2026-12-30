package com.zhangwei.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.sqrt

private val C_BG_TOP = Color(0xFF141A2E)
private val C_BG_BOTTOM = Color(0xFF0D1117)
private val C_ACCENT = Color(0xFF4A5CF5)
private val C_ACCENT_2 = Color(0xFF7C8CFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { VoiceScreen() }
            }
        }
    }
}

/** 识别控制器：管理录音、会话与 UI 状态（含语音遥控小球）。 */
class VoiceController {
    var committedText by mutableStateOf("")
        private set
    var partialText by mutableStateOf("")
        private set
    var amplitude by mutableStateOf(0f)
        private set
    var recording by mutableStateOf(false)
        private set
    var detecting by mutableStateOf(false)
        private set
    var detectedLang by mutableStateOf<String?>(null)
        private set
    var errorMsg by mutableStateOf<String?>(null)
        private set
    var selectedLang by mutableStateOf("auto")
        private set
    val segments = mutableStateListOf<String>()
    var ball by mutableStateOf(Offset.Zero)
        private set

    private var session = 0L
    private var recorder: AudioRecorder? = null
    private val buffer = ArrayList<Float>()

    fun setLang(lang: String) { selectedLang = lang }

    fun toggle() { if (recording) stop() else start() }

    fun start() {
        errorMsg = null
        committedText = ""
        partialText = ""
        segments.clear()
        buffer.clear()
        session = 0L
        detectedLang = null
        ball = Offset.Zero
        recording = true
        detecting = selectedLang == "auto"
        recorder = AudioRecorder(
            onSamples = { handleSamples(it) },
            onError = { errorMsg = it; recording = false }
        )
        recorder?.start()
    }

    fun stop() {
        recorder?.stop()
        recorder = null
        recording = false
        detecting = false
        if (session != 0L) {
            for (e in TinyAsrEngine.finish(session)) applyEvent(e)
            TinyAsrEngine.freeSession(session)
            session = 0L
        }
    }

    private fun handleSamples(samples: FloatArray) {
        var sum = 0f
        for (s in samples) sum += s * s
        amplitude = (sqrt(sum / samples.size) * 8f).coerceIn(0f, 1f)

        if (detecting) {
            buffer.addAll(samples.asList())
            if (buffer.size >= 16000 * 3) {
                detecting = false
                val lang = TinyAsrEngine.detectLang(buffer.toFloatArray())
                val code = lang?.substringBefore('|')?.trim()
                detectedLang = code
                val use = code ?: "zh"
                session = TinyAsrEngine.newSession(use, beam = 4, lowCpu = true)
                if (session != 0L && buffer.isNotEmpty()) {
                    for (e in TinyAsrEngine.push(session, buffer.toFloatArray())) applyEvent(e)
                }
                buffer.clear()
            }
        } else if (session != 0L) {
            for (e in TinyAsrEngine.push(session, samples)) applyEvent(e)
        } else {
            session = TinyAsrEngine.newSession(selectedLang, beam = 4, lowCpu = true)
            if (session != 0L) {
                for (e in TinyAsrEngine.push(session, samples)) applyEvent(e)
            }
        }
    }

    private fun applyEvent(e: AsrEvent) {
        when (e) {
            is AsrEvent.Commit -> {
                val text = e.words.joinToString("") { it.text }
                committedText += text
                val start = e.words.firstOrNull()?.start ?: 0f
                segments.add(fmt(start) + "  " + text)
                handleCommand(text)
            }
            is AsrEvent.Replace -> {
                committedText = e.words.joinToString("") { it.text }
                segments.clear()
                segments.add(fmt(e.words.firstOrNull()?.start ?: 0f) + "  " + committedText)
            }
            is AsrEvent.Partial -> {
                partialText = (e.open + e.tail).joinToString("") { it.text }
            }
            is AsrEvent.Eou -> {}
        }
    }

    private fun handleCommand(text: String) {
        val t = text.lowercase()
        var dx = 0
        var dy = 0
        when {
            t.contains("右") || t.contains("right") -> dx = 1
            t.contains("左") || t.contains("left") -> dx = -1
            t.contains("上") || t.contains("前") || t.contains("up") || t.contains("forward") -> dy = -1
            t.contains("下") || t.contains("后") || t.contains("down") || t.contains("back") -> dy = 1
        }
        if (dx != 0 || dy != 0) {
            ball = Offset(
                (ball.x + dx * 44).coerceIn(-140f, 140f),
                (ball.y + dy * 44).coerceIn(-52f, 52f)
            )
        }
    }

    private fun fmt(t: Float): String {
        val s = t.toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }
}

@Composable
private fun langLabel(code: String): String = when (code.lowercase()) {
    "auto" -> stringResource(R.string.lang_auto)
    "zh", "zh-hans", "zh-cn", "zh-hant" -> stringResource(R.string.lang_zh)
    "en" -> "English"
    "es" -> "Español"
    "it" -> "Italiano"
    "pt" -> "Português"
    else -> code
}

@Composable
fun VoiceScreen() {
    val context = LocalContext.current
    val controller = remember { VoiceController() }
    var showFeedback by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var engineVersion by remember { mutableStateOf(0) }
    var langOptions by remember { mutableStateOf(listOf("auto")) }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val dir = TinyAsrEngine.prepareModels(context)
                if (TinyAsrEngine.load(dir)) {
                    engineVersion = TinyAsrEngine.version
                    langOptions = listOf("auto") + TinyAsrEngine.langs().distinct()
                } else {
                    loadError = context.getString(R.string.model_load_failed)
                }
            } catch (e: Exception) {
                loadError = e.message ?: context.getString(R.string.load_failed)
            }
            loading = false
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(C_BG_TOP, C_BG_BOTTOM)))
    ) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            // 顶栏
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("TinyASR", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.app_subtitle),
                        color = Color(0xFF8B93B0),
                        fontSize = 12.sp
                    )
                }
                if (!loading && loadError == null) {
                    Text("v$engineVersion", color = Color(0xFF8B93B0), fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(16.dp))

            when {
                loading -> {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = C_ACCENT)
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(R.string.loading_models), color = Color(0xFF8B93B0))
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    RecordButton(controller, enabled = false)
                }

                loadError != null -> {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(loadError!!, color = Color(0xFFFF7B7B), textAlign = TextAlign.Center)
                    }
                }

                else -> {
                    // 语言选择
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        langOptions.forEach { code ->
                            FilterChip(
                                selected = controller.selectedLang == code,
                                onClick = { controller.setLang(code) },
                                label = { Text(langLabel(code), fontSize = 13.sp) },
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    BallCanvas(controller.ball, controller.amplitude)

                    Spacer(Modifier.height(14.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF1B2237)
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                        ) {
                            if (controller.detectedLang != null) {
                                Text(
                                    stringResource(R.string.detected_lang, langLabel(controller.detectedLang!!)),
                                    color = C_ACCENT_2,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            if (controller.segments.isEmpty() && controller.partialText.isEmpty()) {
                                Text(
                                    if (controller.recording) stringResource(R.string.hint_speaking)
                                    else stringResource(R.string.hint_idle),
                                    color = Color(0xFF8B93B0),
                                    fontSize = 15.sp
                                )
                            } else {
                                controller.segments.forEach { seg ->
                                    Text(seg, color = Color(0xFFE6E9F5), fontSize = 17.sp, lineHeight = 26.sp)
                                    Spacer(Modifier.height(6.dp))
                                }
                                if (controller.partialText.isNotEmpty()) {
                                    Text(controller.partialText, color = C_ACCENT_2, fontSize = 17.sp, lineHeight = 26.sp)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    WaveBar(controller.amplitude, controller.recording)

                    Spacer(Modifier.height(16.dp))

                    RecordButton(
                        controller,
                        enabled = hasPermission,
                        onRequestPermission = { permLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    )

                    Spacer(Modifier.height(8.dp))
                    controller.errorMsg?.let {
                        Text(it, color = Color(0xFFFF7B7B), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }

                    TextButton(
                        onClick = { showFeedback = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.registry_link), color = C_ACCENT_2, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showFeedback) {
        FeedbackDialog(onDismiss = { showFeedback = false }, controller = controller)
    }
}

@Composable
fun FeedbackDialog(onDismiss: () -> Unit, controller: VoiceController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rating by remember { mutableStateOf(5) }
    var feedback by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val langText = langLabel(controller.detectedLang ?: controller.selectedLang)

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text(stringResource(R.string.feedback_title)) },
        text = {
            Column {
                Text(stringResource(R.string.feedback_rating), color = Color(0xFF8B93B0), fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row {
                    for (i in 1..5) {
                        Text(
                            if (i <= rating) "★" else "☆",
                            color = if (i <= rating) Color(0xFFFFC94D) else Color(0xFF8B93B0),
                            fontSize = 30.sp,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clickable { rating = i }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = feedback,
                    onValueChange = { feedback = it },
                    placeholder = { Text(stringResource(R.string.feedback_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = Color(0xFFFF7B7B), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !submitting,
                onClick = {
                    submitting = true
                    error = null
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            submitFeedback(context, rating, feedback, langText)
                        }
                        submitting = false
                        if (ok) onDismiss() else error = context.getString(R.string.feedback_failed)
                    }
                }
            ) {
                Text(if (submitting) stringResource(R.string.feedback_sending) else stringResource(R.string.feedback_submit))
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}

/** 提交反馈：用户只填评分和感受，设备/系统/语言/App 版本自动带上。 */
private fun submitFeedback(context: Context, rating: Int, feedback: String, langText: String): Boolean {
    return try {
        val versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
        val device = (Build.MANUFACTURER + " " + Build.MODEL).trim()
        val os = "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") · TinyASR " + versionName
        val payload = JSONObject()
            .put("评分/Rating", rating.toString())
            .put("使用感受/Feedback", feedback.trim())
            .put("手机型号/Device", device)
            .put("系统版本/Android", os)
            .put("使用语言/Language", langText)
            .put("昵称/Nickname", "Android 用户")
        val conn = URL("https://modeai-quickform.ms.show/api/QCtyZxqV4GD").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("User-Agent", "TinyASR-Android/" + versionName)
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            conn.responseCode in 200..299
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        false
    }
}

@Composable
fun BallCanvas(ball: Offset, amplitude: Float) {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF151C33), Color(0xFF0F1322))))
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val r = 22.dp.toPx()
        val pulse = (1f + amplitude * 0.5f)
        drawCircle(Color(0x224A5CF5), radius = r * 1.7f, center = center)
        val pos = center + Offset(ball.x * density, ball.y * density)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF8E9BFF), C_ACCENT),
                center = pos,
                radius = r * 1.4f
            ),
            radius = r * pulse,
            center = pos
        )
        drawCircle(Color.White.copy(alpha = 0.9f), radius = r * 0.18f, center = pos + Offset(-r * 0.3f, -r * 0.3f))
    }
}

@Composable
fun WaveBar(amplitude: Float, active: Boolean) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
    ) {
        val n = 24
        val gap = size.width / n
        for (i in 0 until n) {
            val mid = amplitude * (1f - kotlin.math.abs(i - n / 2) / (n / 2f))
            val h = (4f + mid * 20f).coerceAtLeast(3f).dp.toPx()
            val x = i * gap + gap / 2f
            val color = if (active) C_ACCENT_2 else Color(0xFF3A4258)
            drawCircle(color, radius = h, center = Offset(x, size.height / 2f))
        }
    }
}

@Composable
fun RecordButton(controller: VoiceController, enabled: Boolean, onRequestPermission: (() -> Unit)? = null) {
    val bg = if (controller.recording)
        Brush.radialGradient(listOf(Color(0xFFFF6B6B), Color(0xFFE03E3E)))
    else
        Brush.radialGradient(listOf(C_ACCENT_2, C_ACCENT))

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(bg)
                .clickable {
                    if (enabled) controller.toggle()
                    else onRequestPermission?.invoke()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (controller.recording) stringResource(R.string.btn_stop) else stringResource(R.string.btn_start),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
