package com.example.video

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.model.StoryboardScene
import com.example.model.VoiceLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "TtsAudioSynthesizer"
const val TARGET_SAMPLE_RATE = 44100

/**
 * Best-effort on-device TTS voiceover synthesizer that builds a single 44.1kHz mono 16-bit PCM
 * buffer aligned to each scene's duration. Returns null gracefully if device TTS is unavailable.
 */
class TtsAudioSynthesizer(private val context: Context) {

    suspend fun synthesizeNarrationTrack(
        scenes: List<StoryboardScene>,
        language: VoiceLanguage
    ): ShortArray? = withContext(Dispatchers.IO) {
        var tts: TextToSpeech? = null
        val tempFiles = mutableListOf<File>()
        try {
            val initializedTts = withTimeoutOrNull(4_500L) {
                initTts()
            } ?: return@withContext null
            tts = initializedTts

            val locale = Locale.forLanguageTag(language.localeTag)
            val langResult = tts.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "Requested TTS locale $locale unavailable, falling back to US English.")
                val fallback = tts.setLanguage(Locale.US)
                if (fallback == TextToSpeech.LANG_MISSING_DATA || fallback == TextToSpeech.LANG_NOT_SUPPORTED) {
                    return@withContext null
                }
            }

            val totalSamples = scenes.sumOf { it.durationSeconds * TARGET_SAMPLE_RATE }
            if (totalSamples <= 0) return@withContext null
            val fullTrack = ShortArray(totalSamples)

            var cursorSample = 0
            var anySpeechSynthesized = false

            for (scene in scenes) {
                val sceneSampleCount = scene.durationSeconds * TARGET_SAMPLE_RATE
                val text = scene.narration.trim()
                if (text.isNotEmpty()) {
                    val wavFile = File(context.cacheDir, "tts_${UUID.randomUUID()}.wav")
                    tempFiles.add(wavFile)
                    val ok = withTimeoutOrNull(8_000L) {
                        synthesizeToWav(tts, text, wavFile)
                    } ?: false

                    if (ok && wavFile.exists() && wavFile.length() > 44L) {
                        val pcm = readWavAsMono44k(wavFile)
                        if (pcm != null && pcm.isNotEmpty()) {
                            anySpeechSynthesized = true
                            val copyCount = minOf(pcm.size, sceneSampleCount)
                            System.arraycopy(pcm, 0, fullTrack, cursorSample, copyCount)
                            // Apply short fade-out on last 2200 samples (~50ms) if clipped
                            if (pcm.size > sceneSampleCount) {
                                val fadeLen = minOf(2200, copyCount)
                                val fadeStart = cursorSample + copyCount - fadeLen
                                for (i in 0 until fadeLen) {
                                    val factor = 1f - (i.toFloat() / fadeLen)
                                    fullTrack[fadeStart + i] = (fullTrack[fadeStart + i] * factor).toInt().toShort()
                                }
                            }
                        }
                    }
                }
                cursorSample += sceneSampleCount
            }

            if (anySpeechSynthesized) fullTrack else null
        } catch (e: Exception) {
            Log.w(TAG, "TTS narration skipped: ${e.localizedMessage}")
            null
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
        }
    }

    private suspend fun initTts(): TextToSpeech? = suspendCancellableCoroutine { cont ->
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context.applicationContext) { status ->
            if (cont.isActive) {
                if (status == TextToSpeech.SUCCESS) {
                    cont.resume(instance)
                } else {
                    runCatching { instance?.shutdown() }
                    cont.resume(null)
                }
            }
        }
        cont.invokeOnCancellation {
            runCatching { instance?.shutdown() }
        }
    }

    private suspend fun synthesizeToWav(
        tts: TextToSpeech,
        text: String,
        outputFile: File
    ): Boolean = suspendCancellableCoroutine { cont ->
        val utteranceId = UUID.randomUUID().toString()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit

            override fun onDone(id: String?) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(true)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(false)
                }
            }

            override fun onError(id: String?, errorCode: Int) {
                if (id == utteranceId && cont.isActive) {
                    cont.resume(false)
                }
            }
        })
        val params = Bundle()
        val result = tts.synthesizeToFile(text, params, outputFile, utteranceId)
        if (result != TextToSpeech.SUCCESS && cont.isActive) {
            cont.resume(false)
        }
    }

    private fun readWavAsMono44k(wavFile: File): ShortArray? {
        return runCatching {
            RandomAccessFile(wavFile, "r").use { raf ->
                val bytes = ByteArray(raf.length().toInt())
                raf.readFully(bytes)
                if (bytes.size < 44) return null

                val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                // Check RIFF & WAVE
                if (bytes[0].toInt().toChar() != 'R' || bytes[1].toInt().toChar() != 'I' ||
                    bytes[2].toInt().toChar() != 'F' || bytes[3].toInt().toChar() != 'F'
                ) return null

                var pos = 12
                var channels = 1
                var sampleRate = 22050
                var bitsPerSample = 16
                var dataOffset = -1
                var dataSize = 0

                while (pos + 8 <= bytes.size) {
                    val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
                    val chunkSize = buf.getInt(pos + 4)
                    val chunkDataStart = pos + 8
                    if (chunkId == "fmt " && chunkDataStart + 16 <= bytes.size) {
                        channels = buf.getShort(chunkDataStart + 2).toInt()
                        sampleRate = buf.getInt(chunkDataStart + 4)
                        bitsPerSample = buf.getShort(chunkDataStart + 14).toInt()
                    } else if (chunkId == "data") {
                        dataOffset = chunkDataStart
                        dataSize = minOf(chunkSize, bytes.size - chunkDataStart)
                        break
                    }
                    val step = if (chunkSize % 2 == 1) chunkSize + 1 else chunkSize
                    pos = chunkDataStart + step.coerceAtLeast(0)
                }

                if (dataOffset < 0 || dataSize <= 0 || channels <= 0) return null

                val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
                val frameCount = dataSize / (bytesPerSample * channels)
                if (frameCount <= 0) return null

                val monoSource = ShortArray(frameCount)
                for (i in 0 until frameCount) {
                    var sum = 0L
                    for (ch in 0 until channels) {
                        val offset = dataOffset + (i * channels + ch) * bytesPerSample
                        val sample = when (bitsPerSample) {
                            16 -> buf.getShort(offset).toInt()
                            8 -> ((bytes[offset].toInt() and 0xFF) - 128) shl 8
                            else -> 0
                        }
                        sum += sample
                    }
                    monoSource[i] = (sum / channels).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }

                if (sampleRate == TARGET_SAMPLE_RATE) {
                    monoSource
                } else {
                    resampleLinear(monoSource, sampleRate, TARGET_SAMPLE_RATE)
                }
            }
        }.getOrNull()
    }

    private fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0) return input
        val outLength = ((input.size.toLong() * dstRate) / srcRate).toInt().coerceAtLeast(1)
        val output = ShortArray(outLength)
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        for (i in 0 until outLength) {
            val srcPos = i * ratio
            val idx = srcPos.toInt().coerceIn(0, input.lastIndex)
            val nextIdx = (idx + 1).coerceAtMost(input.lastIndex)
            val frac = srcPos - idx
            val interpolated = input[idx] * (1.0 - frac) + input[nextIdx] * frac
            output[i] = interpolated.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return output
    }
}
