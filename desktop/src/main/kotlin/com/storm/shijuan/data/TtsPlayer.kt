@file:Suppress("UNUSED_PARAMETER")

package com.storm.shijuan.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive as coroutineIsActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

object TtsPlayer {
    var isActive by mutableStateOf(false)
    var isPlaying by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    var isBuffering by mutableStateOf(false)
    var currentIndex by mutableIntStateOf(0)
    var totalCount by mutableIntStateOf(0)
    var currentGender by mutableStateOf("N")
    var currentText by mutableStateOf("")
    var bookTitle by mutableStateOf("")
    var chapterTitle by mutableStateOf("")
    var speed by mutableFloatStateOf(1.0f)
    var sleepRemainingMin by mutableIntStateOf(0)
    var voiceCount by mutableIntStateOf(0)
    var errorMsg by mutableStateOf("")
    var autoNextChapter by mutableStateOf(true)
    var engineMode by mutableStateOf("local_onnx")
    var voiceId by mutableStateOf("default")
    var localSpeakerSid by mutableIntStateOf(-1)
    var segmentList by mutableStateOf<List<TtsSegment>>(emptyList())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var appContext: Context? = null
    private var playJob: Job? = null
    private var sleepJob: Job? = null
    private var onChapterFinished: (() -> Unit)? = null
    private var activeChapterKey: String = ""
    private var currentStore: Store? = null

    @Volatile private var activeAudioLine: SourceDataLine? = null
    @Volatile private var activePlayerProc: Process? = null
    @Volatile private var localOnnxEngine: MobeiLocalOnnxEngine? = null

    fun startChapter(
        context: Context,
        chapterKey: String,
        paragraphs: List<String>,
        store: Store,
        bookTitle: String = "",
        chapterTitle: String = "",
        onFinished: () -> Unit,
    ) {
        val appCtx = context.applicationContext
        appContext = appCtx
        currentStore = store
        activeChapterKey = chapterKey
        onChapterFinished = onFinished

        stopPlaybackOnly()
        isActive = true
        isLoading = true
        isBuffering = false
        isPlaying = false
        errorMsg = ""
        this.bookTitle = bookTitle
        this.chapterTitle = chapterTitle
        speed = store.ttsSpeed()
        engineMode = store.ttsEngineMode()
        localSpeakerSid = store.ttsLocalSpeakerSid()

        val segs = TtsRoleSplitter.splitByRules(paragraphs)
        segmentList = segs
        totalCount = segs.size
        val savedIdx = store.loadTtsProgress(activeChapterKey).coerceIn(0, (segs.size - 1).coerceAtLeast(0))
        currentIndex = savedIdx
        isLoading = false

        if (segs.isEmpty()) {
            errorMsg = "当前章节没有可朗读的文本"
            return
        }
        startPlaybackLoop()
    }

    private fun startPlaybackLoop() {
        playJob?.cancel()
        isPlaying = true
        playJob = scope.launch {
            while (coroutineIsActive && isActive && isPlaying) {
                val idx = currentIndex
                val segs = segmentList
                if (idx !in segs.indices) {
                    isPlaying = false
                    if (autoNextChapter) {
                        onChapterFinished?.invoke()
                    }
                    break
                }
                val seg = segs[idx]
                currentText = seg.text
                currentGender = seg.gender
                currentStore?.saveTtsProgress(activeChapterKey, idx)

                val ok = withContext(Dispatchers.IO) {
                    speakSegment(seg)
                }
                if (!coroutineIsActive || !isActive || !isPlaying) break
                if (!ok && errorMsg.isNotBlank()) {
                    isPlaying = false
                    break
                }
                if (currentIndex == idx) {
                    currentIndex = idx + 1
                }
            }
        }
    }

    private suspend fun speakSegment(seg: TtsSegment): Boolean {
        val ctx = appContext ?: return false
        val text = seg.text.trim()
        if (text.isBlank()) return true

        // 1. Local ONNX engine if selected and installed
        if (engineMode == "local" || engineMode == "local_onnx" || engineMode == "mobei") {
            val played = runCatching {
                val engine = localOnnxEngine ?: MobeiModelManager.getOrLoadEngine(ctx)?.also { localOnnxEngine = it }
                if (engine != null) {
                    val sid = if (localSpeakerSid >= 0) localSpeakerSid else {
                        if (seg.gender == "M") 6 else 0
                    }
                    val pcm = engine.synthesizePcm16(text, sid = sid, speed = speed)
                    playPcm16(pcm.samples, pcm.sampleRate)
                    true
                } else false
            }.getOrDefault(false)
            if (played) return true
        }

        // Fallback to espeak-ng on Linux if installed
        val espeakOk = runCatching {
            val proc = ProcessBuilder("espeak-ng", "-v", "cmn", "-s", (160 * speed).toInt().toString(), text).start()
            activePlayerProc = proc
            val code = proc.waitFor()
            activePlayerProc = null
            code == 0
        }.getOrDefault(false)
        if (!espeakOk) {
            errorMsg = "需要安装 mpv/ffmpeg 或 espeak-ng 以播放语音"
        }
        return espeakOk
    }

    private fun playPcm16(samples: ShortArray, sampleRate: Int) {
        if (samples.isEmpty()) return
        val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        val line = AudioSystem.getLine(info) as SourceDataLine
        activeAudioLine = line
        try {
            line.open(format)
            line.start()
            val bytes = ByteArray(samples.size * 2)
            for (i in samples.indices) {
                val s = samples[i].toInt()
                bytes[i * 2] = (s and 0xFF).toByte()
                bytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
            }
            var offset = 0
            while (offset < bytes.size && isPlaying && isActive) {
                val chunk = minOf(4096, bytes.size - offset)
                line.write(bytes, offset, chunk)
                offset += chunk
            }
            line.drain()
        } finally {
            runCatching { line.stop(); line.close() }
            if (activeAudioLine === line) activeAudioLine = null
        }
    }

    private fun playAudioFile(file: File): Boolean {
        val players = listOf(
            listOf("mpv", "--no-video", "--really-quiet", file.absolutePath),
            listOf("ffplay", "-nodisp", "-autoexit", "-loglevel", "quiet", file.absolutePath),
        )
        for (cmd in players) {
            val ok = runCatching {
                val proc = ProcessBuilder(cmd).start()
                activePlayerProc = proc
                val code = proc.waitFor()
                activePlayerProc = null
                code == 0
            }.getOrNull()
            if (ok != null) return ok
        }
        return false
    }

    private fun stopPlaybackOnly() {
        playJob?.cancel()
        playJob = null
        runCatching { activeAudioLine?.stop(); activeAudioLine?.close() }
        activeAudioLine = null
        runCatching { activePlayerProc?.destroyForcibly() }
        activePlayerProc = null
    }

    fun setEngineMode(mode: String, store: Store) {
        engineMode = mode
        store.setTtsEngineMode(mode)
    }

    fun setNarratorVoice(id: String, store: Store) {
        voiceId = id
    }

    fun setLocalSpeakerSid(sid: Int, store: Store) {
        localSpeakerSid = sid
        store.setTtsLocalSpeakerSid(sid)
    }

    fun togglePause() {
        if (!isActive) return
        if (isPlaying) {
            isPlaying = false
            stopPlaybackOnly()
        } else {
            startPlaybackLoop()
        }
    }

    fun pauseFromMediaSession() {
        if (isPlaying) togglePause()
    }

    fun resumeFromMediaSession() {
        if (!isPlaying && isActive) togglePause()
    }

    fun prevSegment() {
        if (currentIndex > 0) {
            currentIndex -= 1
            if (isPlaying) {
                stopPlaybackOnly()
                startPlaybackLoop()
            }
        }
    }

    fun nextSegment() {
        if (currentIndex + 1 < totalCount) {
            currentIndex += 1
            if (isPlaying) {
                stopPlaybackOnly()
                startPlaybackLoop()
            }
        }
    }

    fun seekTo(index: Int) {
        currentIndex = index.coerceIn(0, (totalCount - 1).coerceAtLeast(0))
        if (isPlaying) {
            stopPlaybackOnly()
            startPlaybackLoop()
        }
    }

    fun cycleSpeed(store: Store) {
        val next = when {
            speed < 0.9f -> 1.0f
            speed < 1.15f -> 1.25f
            speed < 1.4f -> 1.5f
            speed < 1.8f -> 2.0f
            else -> 0.8f
        }
        speed = next
        store.setTtsSpeed(next)
    }

    fun toggleReadOrder() {
        autoNextChapter = !autoNextChapter
    }

    fun cycleSleepTimer() {
        val next = when (sleepRemainingMin) {
            0 -> 15
            15 -> 30
            30 -> 60
            else -> 0
        }
        sleepRemainingMin = next
        sleepJob?.cancel()
        if (next > 0) {
            sleepJob = scope.launch {
                while (sleepRemainingMin > 0) {
                    delay(60_000L)
                    sleepRemainingMin = (sleepRemainingMin - 1).coerceAtLeast(0)
                    if (sleepRemainingMin == 0) {
                        stop()
                        break
                    }
                }
            }
        }
    }

    fun activeVoiceLabel(context: Context): String = when (engineMode) {
        "local", "local_onnx", "mobei" -> "本地语音 (ONNX)"
        else -> "系统语音 (espeak-ng)"
    }

    fun stop() {
        stopPlaybackOnly()
        sleepJob?.cancel()
        sleepJob = null
        sleepRemainingMin = 0
        isPlaying = false
        isActive = false
        errorMsg = ""
    }
}
