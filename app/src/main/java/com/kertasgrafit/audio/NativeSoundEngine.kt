package com.kertasgrafit.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Process
import androidx.annotation.RawRes
import com.kertasgrafit.R
import com.kertasgrafit.model.PencilGrade
import com.kertasgrafit.model.TimeOfDay
import com.kertasgrafit.model.ToolType
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class NativeSoundEngine(context: Context) {
    private val appContext = context.applicationContext
    private val sampleRate = 44100
    private val frameSize = 512

    @Volatile var muted: Boolean = false
        private set
    @Volatile private var ambientEnabled: Boolean = false
    @Volatile private var windowOpen: Boolean = false
    @Volatile private var timeOfDay: TimeOfDay = TimeOfDay.DAY
    @Volatile private var initialized: Boolean = false
    @Volatile private var paused: Boolean = false
    @Volatile private var released: Boolean = false

    @Volatile private var pencilLoopPcm: FloatArray? = null
    @Volatile private var eraserLoopPcm: FloatArray? = null
    @Volatile private var pencilTapPcm: FloatArray? = null
    @Volatile private var pageFlip1Pcm: FloatArray? = null
    @Volatile private var pageFlip2Pcm: FloatArray? = null
    @Volatile private var bookClosePcm: FloatArray? = null
    @Volatile private var bookOpenPcm: FloatArray? = null
    @Volatile private var windowOpenPcm: FloatArray? = null
    @Volatile private var windowClosePcm: FloatArray? = null

    private lateinit var fallbackNoisePcm: FloatArray
    private lateinit var pinkNoisePcm: FloatArray
    private lateinit var brownNoisePcm: FloatArray

    private val lock = Any()
    private val stateExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "KG-AudioState").apply { isDaemon = true }
    }
    private var audioTrack: AudioTrack? = null
    private var mixerThread: Thread? = null

    // Continuous stroke state (read/written under lock or volatile)
    @Volatile private var pencilTargetGain = 0f
    private var pencilCurrentGain = 0f
    private var pencilRate = 1f
    private var pencilCutoffHz = 5200f
    private var pencilPhase = 0.0
    private var pencilLpState = 0f

    @Volatile private var eraserTargetGain = 0f
    private var eraserCurrentGain = 0f
    private var eraserRate = 1f
    private var eraserCutoffHz = 1800f
    private var eraserPhase = 0.0
    private var eraserLpState = 0f

    @Volatile private var lastStrokeUpdateMs = 0L

    // Ambient noise state
    private var pinkIdx = 0
    private var brownIdx = 0
    private var ambLfoPhase = 0.0
    private var ambWindLp = 0f
    private var ambSubLp = 0f
    private var ambWindGainCur = 0f
    private var ambSubGainCur = 0f
    private var nextNatureCallMs = 0L

    private class OneShotVoice {
        var active = false
        var pcm: FloatArray? = null
        var phase = 0.0
        var rate = 1f
        var gain = 1f
        var synthType = 0 // 0=pcm, 1=lampClick, 2=birdChirp, 3=cricketTrill
        var synthSamples = 0
        var synthPos = 0
        var f0 = 0f
        var f1 = 0f
        var lp = 0f
    }

    private val voices = Array(16) { OneShotVoice() }
    private var flipVariant = 0

    @Volatile private var noiseReady: Boolean = false

    fun ensureInit() {
        if (released) return
        synchronized(this) {
            if (initialized) return
            initialized = true
            startMixerThread()
            startAsyncDecode()
        }
    }

    fun onResume() {
        if (released) return
        paused = false
        stateExecutor.execute {
            if (released || paused) return@execute
            synchronized(lock) {
                val track = audioTrack ?: return@synchronized
                if (track.state == AudioTrack.STATE_INITIALIZED && track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    try {
                        track.play()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    fun onPause() {
        paused = true
        stopStroke()
        if (released) return
        stateExecutor.execute {
            if (!paused) return@execute
            synchronized(lock) {
                val track = audioTrack ?: return@synchronized
                if (track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    try {
                        track.pause()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    fun toggleMute(): Boolean {
        muted = !muted
        if (muted) stopStroke()
        return muted
    }

    fun setAmbientEnabled(enabled: Boolean) {
        ambientEnabled = enabled
        if (enabled && !muted) ensureInit()
        nextNatureCallMs = System.currentTimeMillis() + 900L
    }

    fun updateAmbientContext(windowIsOpen: Boolean, mode: TimeOfDay) {
        windowOpen = windowIsOpen
        timeOfDay = mode
    }

    fun playPencilTouch(grade: PencilGrade) {
        if (muted) return
        ensureInit()
        val pcm = pencilTapPcm ?: return
        val gradePitch = when (grade) {
            PencilGrade.G_2H -> 1.12f
            PencilGrade.G_2B -> 0.94f
            PencilGrade.G_4B -> 0.86f
            PencilGrade.HB -> 1.0f
        }
        val gradeGain = when (grade) {
            PencilGrade.G_2H -> 0.16f
            PencilGrade.G_2B -> 0.28f
            PencilGrade.G_4B -> 0.34f
            PencilGrade.HB -> 0.22f
        }
        spawnPcmVoice(pcm, gradePitch * (0.94f + Random.nextFloat() * 0.12f), gradeGain)
    }

    fun setStrokeVelocity(tool: ToolType, velocityPxPerMs: Float, grade: PencilGrade) {
        if (muted) return
        ensureInit()
        val speed = min(1f, max(0f, velocityPxPerMs / 2.0f))
        lastStrokeUpdateMs = System.currentTimeMillis()
        synchronized(lock) {
            if (tool == ToolType.PENCIL) {
                val isReal = pencilLoopPcm != null
                val gradePitch = when (grade) {
                    PencilGrade.G_2H -> 1.09f
                    PencilGrade.G_2B -> 0.93f
                    PencilGrade.G_4B -> 0.86f
                    PencilGrade.HB -> 1.0f
                }
                val gradeGain = when (grade) {
                    PencilGrade.G_2H -> 0.78f
                    PencilGrade.G_2B -> 1.15f
                    PencilGrade.G_4B -> 1.28f
                    PencilGrade.HB -> 1.0f
                }
                pencilRate = (0.84f + speed * 0.42f) * gradePitch
                pencilCutoffHz = 2400f + speed * 5200f
                pencilTargetGain = if (speed > 0.015f) {
                    if (isReal) (0.28f + speed * 0.62f) * gradeGain else 0.025f + speed * 0.06f
                } else 0f
                eraserTargetGain = 0f
            } else if (tool == ToolType.ERASER) {
                val isReal = eraserLoopPcm != null
                eraserRate = 0.86f + speed * 0.36f
                eraserCutoffHz = 1100f + speed * 1400f
                eraserTargetGain = if (speed > 0.015f) {
                    if (isReal) 0.34f + speed * 0.56f else 0.05f + speed * 0.1f
                } else 0f
                pencilTargetGain = 0f
            }
        }
    }

    fun stopStroke() {
        pencilTargetGain = 0f
        eraserTargetGain = 0f
    }

    fun playPageFlip(bookType: com.kertasgrafit.model.BookType, rateScale: Float = 1f, gainScale: Float = 1f) {
        if (muted) return
        ensureInit()
        val pickFirst = (flipVariant++ % 2) == 0
        val pcm = (if (pickFirst) pageFlip1Pcm else pageFlip2Pcm) ?: pageFlip1Pcm ?: return
        val typePitch = when (bookType) {
            com.kertasgrafit.model.BookType.POCKET -> 1.09f
            com.kertasgrafit.model.BookType.SKETCHBOOK -> 0.93f
            com.kertasgrafit.model.BookType.SPIRAL -> 1.04f
            com.kertasgrafit.model.BookType.LEATHER -> 1.0f
        }
        val rate = typePitch * rateScale * (0.96f + Random.nextFloat() * 0.08f)
        spawnPcmVoice(pcm, rate, 0.68f * gainScale)
    }

    fun playBookThud(closing: Boolean, bookType: com.kertasgrafit.model.BookType) {
        if (muted) return
        ensureInit()
        val pcm = if (closing) bookClosePcm else bookOpenPcm
        if (pcm != null) {
            val typePitch = when (bookType) {
                com.kertasgrafit.model.BookType.POCKET -> 1.14f
                com.kertasgrafit.model.BookType.SPIRAL -> 1.06f
                com.kertasgrafit.model.BookType.SKETCHBOOK -> 0.96f
                com.kertasgrafit.model.BookType.LEATHER -> 0.93f
            }
            spawnPcmVoice(pcm, typePitch * (0.97f + Random.nextFloat() * 0.06f), if (closing) 0.72f else 0.65f)
        }
    }

    fun playWindowSound(opening: Boolean) {
        if (muted) return
        ensureInit()
        val pcm = if (opening) windowOpenPcm else windowClosePcm
        if (pcm != null) {
            spawnPcmVoice(pcm, 0.98f + Random.nextFloat() * 0.04f, if (opening) 0.72f else 0.78f)
        }
    }

    fun playLampClick() {
        if (muted) return
        ensureInit()
        synchronized(lock) {
            val v = voices.firstOrNull { !it.active } ?: voices[0]
            v.active = true
            v.pcm = null
            v.synthType = 1
            v.synthSamples = (sampleRate * 0.032f).toInt()
            v.synthPos = 0
            v.phase = 0.0
            v.f0 = 1250f
            v.f1 = 220f
            v.gain = 0.24f
        }
    }

    private fun spawnPcmVoice(pcm: FloatArray, rate: Float, gain: Float) {
        synchronized(lock) {
            val v = voices.firstOrNull { !it.active } ?: voices[0]
            v.active = true
            v.pcm = pcm
            v.phase = 0.0
            v.rate = rate.coerceIn(0.4f, 2.2f)
            v.gain = gain
            v.synthType = 0
        }
    }

    private fun buildNoiseBuffers() {
        val len = sampleRate * 2
        fallbackNoisePcm = FloatArray(len)
        var b0 = 0f
        var b1 = 0f
        var b2 = 0f
        for (i in 0 until len) {
            val w = Random.nextFloat() * 2f - 1f
            b0 = 0.99765f * b0 + w * 0.099046f
            b1 = 0.96300f * b1 + w * 0.2965164f
            b2 = 0.57000f * b2 + w * 1.0526913f
            fallbackNoisePcm[i] = (b0 + b1 + b2 + w * 0.1848f) * 0.18f
        }

        val ambLen = sampleRate * 4
        val fadeSamples = (sampleRate * 0.25f).toInt()
        val pinkRaw = FloatArray(ambLen + fadeSamples)
        var p0 = 0f; var p1 = 0f; var p2 = 0f; var p3 = 0f; var p4 = 0f; var p5 = 0f; var p6 = 0f
        for (i in pinkRaw.indices) {
            val w = Random.nextFloat() * 2f - 1f
            p0 = 0.99886f * p0 + w * 0.0555179f
            p1 = 0.99332f * p1 + w * 0.0750759f
            p2 = 0.96900f * p2 + w * 0.1538520f
            p3 = 0.86650f * p3 + w * 0.3104856f
            p4 = 0.55000f * p4 + w * 0.5329522f
            p5 = -0.7616f * p5 - w * 0.0168980f
            pinkRaw[i] = (p0 + p1 + p2 + p3 + p4 + p5 + p6 + w * 0.5362f) * 0.075f
            p6 = w * 0.115926f
        }
        pinkNoisePcm = FloatArray(ambLen) { i ->
            if (i < fadeSamples) {
                val t = i.toFloat() / fadeSamples
                pinkRaw[i] * t + pinkRaw[ambLen + i] * (1f - t)
            } else pinkRaw[i]
        }

        val brownRaw = FloatArray(ambLen + fadeSamples)
        var lastOut = 0f
        for (i in brownRaw.indices) {
            val w = Random.nextFloat() * 2f - 1f
            lastOut = (lastOut + 0.02f * w) / 1.02f
            brownRaw[i] = lastOut * 2.2f
        }
        brownNoisePcm = FloatArray(ambLen) { i ->
            if (i < fadeSamples) {
                val t = i.toFloat() / fadeSamples
                brownRaw[i] * t + brownRaw[ambLen + i] * (1f - t)
            } else brownRaw[i]
        }
    }

    private fun startAsyncDecode() {
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            if (released) return@Thread
            decodeRawMp3(R.raw.sfx_pencil_loop)?.let {
                pencilLoopPcm = makeSeamlessLoop(it, 0.09f)
            }
            decodeRawMp3(R.raw.sfx_eraser_loop)?.let {
                eraserLoopPcm = makeSeamlessLoop(it, 0.09f)
            }
            pencilTapPcm = decodeRawMp3(R.raw.sfx_pencil_tap)
            pageFlip1Pcm = decodeRawMp3(R.raw.sfx_page_flip_1)
            pageFlip2Pcm = decodeRawMp3(R.raw.sfx_page_flip_2)
            bookClosePcm = decodeRawMp3(R.raw.sfx_book_close)
            bookOpenPcm = decodeRawMp3(R.raw.sfx_book_open)
            windowOpenPcm = decodeRawMp3(R.raw.sfx_window_open)
            windowClosePcm = decodeRawMp3(R.raw.sfx_window_close)
        }, "KG-AudioDecode").apply { isDaemon = true }.start()
    }

    private fun decodeRawMp3(@RawRes resId: Int): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            val afd = appContext.resources.openRawResourceFd(resId) ?: return null
            afd.use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            if (extractor.trackCount == 0) return null
            val format = extractor.getTrackFormat(0)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            extractor.selectTrack(0)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            var srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else sampleRate
            var srcCh = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
            val info = MediaCodec.BufferInfo()
            val outChunks = ArrayList<FloatArray>()
            var totalFloats = 0
            var inputDone = false
            var outputDone = false

            while (!outputDone && !released) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx) ?: continue
                        val sz = extractor.readSampleData(buf, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = codec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) srcRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) srcCh = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frameCount = shortBuf.remaining() / max(1, srcCh)
                        val mono = FloatArray(frameCount)
                        for (i in 0 until frameCount) {
                            var sum = 0f
                            for (c in 0 until srcCh) sum += shortBuf.get().toFloat() / 32768f
                            mono[i] = sum / max(1, srcCh)
                        }
                        outChunks.add(mono)
                        totalFloats += frameCount
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            val joined = FloatArray(totalFloats)
            var offset = 0
            for (chunk in outChunks) {
                chunk.copyInto(joined, offset)
                offset += chunk.size
            }
            if (srcRate == sampleRate || joined.isEmpty()) joined else resampleMono(joined, srcRate, sampleRate)
        } catch (_: Throwable) {
            null
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    private fun resampleMono(src: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLen = max(1, (src.size / ratio).toInt())
        return FloatArray(outLen) { i ->
            val pos = i * ratio
            val idx0 = pos.toInt().coerceIn(0, src.lastIndex)
            val idx1 = min(src.lastIndex, idx0 + 1)
            val frac = (pos - idx0).toFloat()
            src[idx0] * (1f - frac) + src[idx1] * frac
        }
    }

    private fun makeSeamlessLoop(raw: FloatArray, fadeSec: Float): FloatArray {
        var start = 0
        var end = raw.size
        while (start < end - 1 && abs(raw[start]) < 0.0025f) start++
        while (end > start + 1 && abs(raw[end - 1]) < 0.0025f) end--
        val trimmedLen = max((sampleRate * 0.4f).toInt(), end - start).coerceAtMost(raw.size - start)
        val fadeSamples = min((sampleRate * fadeSec).toInt(), (trimmedLen * 0.25f).toInt())
        val loopLen = max((sampleRate * 0.25f).toInt(), trimmedLen - fadeSamples)
        val out = FloatArray(loopLen) { i -> raw[start + i] }
        for (i in 0 until fadeSamples) {
            val t = i.toFloat() / fadeSamples
            val tailIdx = start + loopLen + i
            val tail = if (tailIdx < raw.size) raw[tailIdx] else 0f
            out[i] = out[i] * t + tail * (1f - t)
        }
        return out
    }

    private fun startMixerThread() {
        mixerThread = Thread({
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            } catch (_: Throwable) {
            }
            if (!noiseReady) {
                buildNoiseBuffers()
                noiseReady = true
            }
            val track = createSafeAudioTrack() ?: return@Thread
            synchronized(lock) {
                if (released) {
                    try { track.release() } catch (_: Throwable) {}
                    return@Thread
                }
                audioTrack = track
                if (!paused && track.state == AudioTrack.STATE_INITIALIZED) {
                    try {
                        track.play()
                    } catch (_: Throwable) {
                    }
                }
            }

            val mix = FloatArray(frameSize)
            val pcmOut = ShortArray(frameSize)
            while (!released) {
                if (paused) {
                    try { Thread.sleep(20) } catch (_: InterruptedException) { break }
                    continue
                }
                fillMixBuffer(mix)
                for (i in 0 until frameSize) {
                    pcmOut[i] = (mix[i].coerceIn(-0.98f, 0.98f) * 32767f).toInt().toShort()
                }
                val activeTrack = synchronized(lock) { audioTrack } ?: break
                if (activeTrack.state != AudioTrack.STATE_INITIALIZED) break
                val written = try {
                    activeTrack.write(pcmOut, 0, frameSize)
                } catch (_: Throwable) {
                    -1
                }
                if (written < 0) {
                    try { Thread.sleep(40) } catch (_: InterruptedException) { break }
                }
            }
        }, "KG-AudioMixer").apply {
            isDaemon = true
            start()
        }
    }

    private fun createSafeAudioTrack(): AudioTrack? {
        return try {
            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val safeMin = if (minBufBytes > 0) minBufBytes else frameSize * 2 * 4
            val bufBytes = max(safeMin, frameSize * 2 * 4)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                try { track.release() } catch (_: Throwable) {}
                null
            } else {
                track
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun fillMixBuffer(mix: FloatArray) {
        mix.fill(0f)
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastStrokeUpdateMs > 85L) {
            synchronized(lock) {
                pencilTargetGain = 0f
                eraserTargetGain = 0f
            }
        }
        if (muted) return

        // Ambient nature calls (soft bird chirps in day, cricket trills at night)
        if (ambientEnabled && nowMs >= nextNatureCallMs) {
            nextNatureCallMs = nowMs + 2800L + Random.nextLong(3800L)
            val openBoost = if (windowOpen) 1f else 0.48f
            synchronized(lock) {
                val v = voices.firstOrNull { !it.active }
                if (v != null) {
                    v.active = true
                    v.pcm = null
                    v.synthPos = 0
                    v.phase = 0.0
                    if (timeOfDay == TimeOfDay.DAY) {
                        v.synthType = 2
                        v.synthSamples = (sampleRate * 0.22f).toInt()
                        v.f0 = 2600f + Random.nextFloat() * 1400f
                        v.f1 = 3500f + Random.nextFloat() * 900f
                        v.gain = 0.055f * openBoost
                    } else {
                        v.synthType = 3
                        v.synthSamples = (sampleRate * 0.34f).toInt()
                        v.f0 = 4200f + Random.nextFloat() * 320f
                        v.gain = 0.036f * openBoost
                    }
                }
            }
        }

        val pLoop = pencilLoopPcm ?: fallbackNoisePcm
        val eLoop = eraserLoopPcm ?: fallbackNoisePcm
        val dt = 1f / sampleRate

        synchronized(lock) {
            val pAlpha = (2f * PI.toFloat() * pencilCutoffHz * dt).coerceIn(0.02f, 0.92f)
            val eAlpha = (2f * PI.toFloat() * eraserCutoffHz * dt).coerceIn(0.02f, 0.92f)
            val targetWindG = if (ambientEnabled) (if (windowOpen) 0.20f else 0.095f) else 0f
            val targetSubG = if (ambientEnabled) (if (windowOpen) 0.12f else 0.06f) else 0f
            val windBaseCut = if (windowOpen) 820f else 370f
            val windLfoDepth = if (windowOpen) 130f else 60f

            for (i in 0 until frameSize) {
                var s = 0f

                // Continuous pencil loop
                pencilCurrentGain += (pencilTargetGain - pencilCurrentGain) * 0.004f
                if (pencilCurrentGain > 0.0005f) {
                    val idx0 = pencilPhase.toInt() % pLoop.size
                    val idx1 = (idx0 + 1) % pLoop.size
                    val frac = (pencilPhase - floor(pencilPhase)).toFloat()
                    val raw = pLoop[idx0] * (1f - frac) + pLoop[idx1] * frac
                    pencilLpState += (raw - pencilLpState) * pAlpha
                    s += pencilLpState * pencilCurrentGain
                    pencilPhase += pencilRate
                    if (pencilPhase >= pLoop.size) pencilPhase -= pLoop.size
                }

                // Continuous eraser loop
                eraserCurrentGain += (eraserTargetGain - eraserCurrentGain) * 0.004f
                if (eraserCurrentGain > 0.0005f) {
                    val idx0 = eraserPhase.toInt() % eLoop.size
                    val idx1 = (idx0 + 1) % eLoop.size
                    val frac = (eraserPhase - floor(eraserPhase)).toFloat()
                    val raw = eLoop[idx0] * (1f - frac) + eLoop[idx1] * frac
                    eraserLpState += (raw - eraserLpState) * eAlpha
                    s += eraserLpState * eraserCurrentGain
                    eraserPhase += eraserRate
                    if (eraserPhase >= eLoop.size) eraserPhase -= eLoop.size
                }

                // Ambient nature beds
                ambWindGainCur += (targetWindG - ambWindGainCur) * 0.0008f
                ambSubGainCur += (targetSubG - ambSubGainCur) * 0.0008f
                if (ambWindGainCur > 0.0004f || ambSubGainCur > 0.0004f) {
                    val lfo = sin(ambLfoPhase).toFloat()
                    ambLfoPhase += 2.0 * PI * 0.12 / sampleRate
                    if (ambLfoPhase > 2.0 * PI) ambLfoPhase -= 2.0 * PI
                    val wAlpha = (2f * PI.toFloat() * (windBaseCut + lfo * windLfoDepth) * dt).coerceIn(0.01f, 0.5f)
                    val sAlpha = (2f * PI.toFloat() * 210f * dt).coerceIn(0.005f, 0.3f)
                    ambWindLp += (pinkNoisePcm[pinkIdx] - ambWindLp) * wAlpha
                    ambSubLp += (brownNoisePcm[brownIdx] - ambSubLp) * sAlpha
                    s += ambWindLp * ambWindGainCur + ambSubLp * ambSubGainCur
                    pinkIdx = (pinkIdx + 1) % pinkNoisePcm.size
                    brownIdx = (brownIdx + 1) % brownNoisePcm.size
                }

                // One-shot & synthesized voices
                for (v in voices) {
                    if (!v.active) continue
                    if (v.synthType == 0) {
                        val pcm = v.pcm
                        if (pcm == null || v.phase >= pcm.size - 1) {
                            v.active = false
                            continue
                        }
                        val i0 = v.phase.toInt()
                        val frac = (v.phase - i0).toFloat()
                        s += (pcm[i0] * (1f - frac) + pcm[i0 + 1] * frac) * v.gain
                        v.phase += v.rate
                    } else if (v.synthType == 1) {
                        if (v.synthPos >= v.synthSamples) { v.active = false; continue }
                        val t = v.synthPos.toFloat() / v.synthSamples
                        val freq = v.f0 * (v.f1 / v.f0).pow(t)
                        v.phase += freq / sampleRate
                        val tri = (1f - 4f * abs((v.phase.toFloat() % 1f) - 0.5f))
                        val env = exp(-t * 5.2f)
                        s += tri * env * v.gain
                        v.synthPos++
                    } else if (v.synthType == 2) {
                        if (v.synthPos >= v.synthSamples) { v.active = false; continue }
                        val t = v.synthPos.toFloat() / v.synthSamples
                        val freq = v.f0 + (v.f1 - v.f0) * sin(t * PI.toFloat())
                        v.phase += 2.0 * PI * freq / sampleRate
                        val env = sin(t * PI.toFloat()).pow(1.4f)
                        s += sin(v.phase).toFloat() * env * v.gain
                        v.synthPos++
                    } else if (v.synthType == 3) {
                        if (v.synthPos >= v.synthSamples) { v.active = false; continue }
                        val t = v.synthPos.toFloat() / v.synthSamples
                        v.phase += 2.0 * PI * v.f0 / sampleRate
                        val pulse = max(0f, sin(t * PI.toFloat() * 14f))
                        val env = sin(t * PI.toFloat()) * pulse
                        s += sin(v.phase).toFloat() * env * v.gain
                        v.synthPos++
                    }
                }

                mix[i] = s
            }
        }
    }

    fun release() {
        released = true
        stateExecutor.shutdownNow()
        pencilTargetGain = 0f
        eraserTargetGain = 0f
        synchronized(lock) {
            audioTrack?.let {
                try { it.stop() } catch (_: Throwable) {}
                try { it.release() } catch (_: Throwable) {}
            }
            audioTrack = null
        }
    }
}
