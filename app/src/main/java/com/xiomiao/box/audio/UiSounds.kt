package com.xiomiao.box.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.staticCompositionLocalOf
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

interface UiSoundController {

    fun tap()

    fun page()
}

object NoSounds : UiSoundController {
    override fun tap() = Unit
    override fun page() = Unit
}

val LocalUiSounds = staticCompositionLocalOf<UiSoundController> { NoSounds }

class UiSounds(private val context: Context) : UiSoundController {

    @Volatile var enabled: Boolean = true
    @Volatile var volume: Float = 0.6f

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val loaded = ConcurrentHashMap.newKeySet<Int>()
    private var tapId = 0
    private var pageId = 0

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            android.util.Log.i("XioSound", "loaded id=$id status=$status")
            if (status == 0) loaded.add(id)
        }

        tapId = try { pool.load(context, com.xiomiao.box.R.raw.glass_knock, 1) } catch (e: Exception) {
            android.util.Log.e("XioSound", "load failed", e); 0
        }
        pageId = tapId
    }

    override fun tap() = play(tapId, 1f, 1f)

    override fun page() = play(pageId, 0.85f, 0.8f)

    fun release() {
        pool.release()
    }

    private fun play(id: Int, gain: Float, rate: Float) {
        if (!enabled || id == 0 || id !in loaded) {
            android.util.Log.w("XioSound", "skip play: enabled=$enabled id=$id loaded=${id in loaded}")
            return
        }
        val v = (volume * gain).coerceIn(0f, 1f)
        pool.play(id, v, v, 1, 0, rate)
    }

    private fun load(name: String, pcm: ShortArray): Int =
        try {
            val f = File(context.cacheDir, name)
            f.writeBytes(wav(pcm))
            pool.load(f.absolutePath, 1)
        } catch (e: Exception) {
            android.util.Log.e("XioSound", "load failed: $name", e)
            0
        }

    private companion object {
        const val SAMPLE_RATE = 44100

        fun drop(f0: Double, f1: Double, rise: Double, tau: Double, durMs: Int, gain: Double): ShortArray {
            val n = SAMPLE_RATE * durMs / 1000
            val out = ShortArray(n)
            var phase = 0.0
            for (i in 0 until n) {
                val t = i.toDouble() / SAMPLE_RATE
                val f = f0 + (f1 - f0) * (1.0 - exp(-t / rise))
                phase += 2.0 * PI * f / SAMPLE_RATE
                val s = sin(phase) + 0.18 * sin(2.0 * phase)
                val env = exp(-t / tau)
                val attack = min(1.0, t / 0.003)
                val tail = min(1.0, (n - i).toDouble() / (SAMPLE_RATE * 0.010))
                out[i] = (s * env * attack * tail * gain * 0.6 * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
            }
            return out
        }

        fun wav(pcm: ShortArray): ByteArray {
            val dataLen = pcm.size * 2
            val buf = ByteBuffer.allocate(44 + dataLen).order(ByteOrder.LITTLE_ENDIAN)
            buf.put("RIFF".toByteArray())
            buf.putInt(36 + dataLen)
            buf.put("WAVE".toByteArray())
            buf.put("fmt ".toByteArray())
            buf.putInt(16)
            buf.putShort(1)
            buf.putShort(1)
            buf.putInt(SAMPLE_RATE)
            buf.putInt(SAMPLE_RATE * 2)
            buf.putShort(2)
            buf.putShort(16)
            buf.put("data".toByteArray())
            buf.putInt(dataLen)
            for (s in pcm) buf.putShort(s)
            return buf.array()
        }
    }
}
