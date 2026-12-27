package com.clipforge.editor

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Audio pattiyon ka engine: awaaz ko PCM banana, waveform, aur sab pattiyon ko ek gaane mein jodna.
// PCM hamesha 44100 Hz, stereo, 16 bit hota hai (1 frame = 4 byte).

private const val RATE = 44100
private const val FRAME = 4
const val WAVE_BARS_PER_SEC = 20

private fun msToFrames(ms: Long): Long = ms * RATE / 1000L

private fun cacheDir(projectDir: File): File = File(File(projectDir, "audio"), "cache").also { it.mkdirs() }

// kisi bhi audio ya video ki awaaz ko raw PCM file banata hai. Background thread par chalana.
fun decodeToPcm(context: Context, source: Uri, out: File): Boolean {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    val part = File(out.path + ".part")
    var stream: OutputStream? = null
    try {
        extractor.setDataSource(context, source, null)
        var track = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                track = i
                format = f
                break
            }
        }
        val input = format ?: return false
        extractor.selectTrack(track)
        val decoder = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME) ?: return false)
        codec = decoder
        decoder.configure(input, null, null, 0)
        decoder.start()

        var rate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var isFloat = false

        val output = BufferedOutputStream(FileOutputStream(part), 1 shl 16)
        stream = output
        val chunk = ByteArray(8192)
        var used = 0

        // sample rate badalne ke liye
        var frameNo = 0L
        var nextPos = 0.0
        var prevL = 0f
        var prevR = 0f

        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var idle = 0

        while (!outputDone && idle < 500) {
            if (!inputDone) {
                val index = decoder.dequeueInputBuffer(10000)
                if (index >= 0) {
                    val buffer = decoder.getInputBuffer(index) ?: return false
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val index = decoder.dequeueOutputBuffer(info, 10000)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val f = decoder.outputFormat
                rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            } else if (index >= 0) {
                idle = 0
                val buffer: ByteBuffer? = decoder.getOutputBuffer(index)
                if (buffer != null && info.size > 0) {
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val data = buffer.slice().order(ByteOrder.nativeOrder())
                    val bytes = if (isFloat) 4 else 2
                    val count = info.size / (bytes * max(1, channels))
                    val step = rate / RATE.toDouble()
                    for (n in 0 until count) {
                        val base = n * bytes * channels
                        val l = if (isFloat) data.getFloat(base) * 32767f else data.getShort(base).toFloat()
                        val r = if (channels < 2) l
                        else if (isFloat) data.getFloat(base + bytes) * 32767f
                        else data.getShort(base + bytes).toFloat()
                        if (frameNo == 0L) {
                            prevL = l
                            prevR = r
                        }
                        while (nextPos <= frameNo) {
                            val t = (nextPos - (frameNo - 1)).toFloat().coerceIn(0f, 1f)
                            val outL = (prevL + (l - prevL) * t).toInt().coerceIn(-32768, 32767)
                            val outR = (prevR + (r - prevR) * t).toInt().coerceIn(-32768, 32767)
                            chunk[used] = outL.toByte()
                            chunk[used + 1] = (outL shr 8).toByte()
                            chunk[used + 2] = outR.toByte()
                            chunk[used + 3] = (outR shr 8).toByte()
                            used += FRAME
                            if (used == chunk.size) {
                                output.write(chunk, 0, used)
                                used = 0
                            }
                            nextPos += step
                        }
                        prevL = l
                        prevR = r
                        frameNo++
                    }
                }
                decoder.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            } else if (inputDone) {
                idle++
            }
        }
        output.write(chunk, 0, used)
        output.close()
        stream = null
        if (part.length() <= 0L) return false
        out.delete()
        return part.renameTo(out)
    } catch (e: Exception) {
        return false
    } finally {
        try {
            stream?.close()
        } catch (e: Exception) {
        }
        try {
            codec?.stop()
        } catch (e: Exception) {
        }
        codec?.release()
        extractor.release()
        part.delete()
    }
}

// projectDir/audio/<fileName> ki PCM, ek baar ban kar yaad rehti hai
fun pcmFor(context: Context, projectDir: File, fileName: String): File? = synchronized(cacheLock) {
    val out = File(cacheDir(projectDir), "$fileName.pcm")
    if (out.exists() && out.length() > 0L) return@synchronized out
    val source = File(File(projectDir, "audio"), fileName)
    if (!source.exists()) return@synchronized null
    if (decodeToPcm(context, Uri.fromFile(source), out)) out else null
}

private val cacheLock = Any()

fun pcmDurationMs(pcm: File): Long = pcm.length() / FRAME * 1000L / RATE

// waveform ke liye: har second mein WAVE_BARS_PER_SEC dande, 0..1
fun audioPeaks(pcm: File): FloatArray {
    val perBar = RATE / WAVE_BARS_PER_SEC * FRAME
    val bars = ((pcm.length() + perBar - 1) / perBar).toInt().coerceAtLeast(0)
    val result = FloatArray(bars)
    pcm.inputStream().buffered(1 shl 16).use { input ->
        val buf = ByteArray(perBar)
        for (i in 0 until bars) {
            var got = 0
            while (got < perBar) {
                val n = input.read(buf, got, perBar - got)
                if (n < 0) break
                got += n
            }
            var top = 0
            var p = 0
            while (p + 1 < got) {
                val v = ((buf[p + 1].toInt() shl 8) or (buf[p].toInt() and 255))
                top = max(top, abs(v))
                p += 8
            }
            result[i] = min(1f, top / 32767f)
        }
    }
    return result
}

private fun wavHeader(dataBytes: Long): ByteArray {
    val b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray())
    b.putInt((36L + dataBytes).toInt())
    b.put("WAVE".toByteArray())
    b.put("fmt ".toByteArray())
    b.putInt(16)
    b.putShort(1)
    b.putShort(2)
    b.putInt(RATE)
    b.putInt(RATE * FRAME)
    b.putShort(FRAME.toShort())
    b.putShort(16)
    b.put("data".toByteArray())
    b.putInt(dataBytes.toInt())
    return b.array()
}

fun mixFileName(clips: List<AudioClip>, totalMs: Long): String =
    "mix_" + Integer.toHexString((clips.toString() + "|" + totalMs).hashCode()) + ".wav"

// sab pattiyan milakar video ki lambai ka ek wav. Background thread par chalana.
fun buildMix(context: Context, projectDir: File, clips: List<AudioClip>, totalMs: Long): File? {
    if (clips.isEmpty() || totalMs <= 0L) return null
    val dir = cacheDir(projectDir)
    val out = File(dir, mixFileName(clips, totalMs))
    if (out.exists() && out.length() > 44L) return out

    val sources = ArrayList<Pair<AudioClip, RandomAccessFile>>()
    val part = File(dir, out.name + ".part")
    try {
        for (clip in clips) {
            val pcm = pcmFor(context, projectDir, clip.file) ?: continue
            sources.add(Pair(clip, RandomAccessFile(pcm, "r")))
        }
        val totalFrames = msToFrames(min(totalMs, 60L * 60L * 1000L))
        val block = RATE
        val mix = IntArray(block * 2)
        val bytes = ByteArray(block * FRAME)
        BufferedOutputStream(FileOutputStream(part), 1 shl 16).use { output ->
            output.write(wavHeader(totalFrames * FRAME))
            var at = 0L
            while (at < totalFrames) {
                val frames = min(block.toLong(), totalFrames - at).toInt()
                mix.fill(0)
                for ((clip, file) in sources) {
                    val start = msToFrames(clip.startMs)
                    val inFrame = msToFrames(clip.inMs)
                    val length = min(msToFrames(clip.lenMs), file.length() / FRAME - inFrame)
                    val from = max(at, start)
                    val to = min(at + frames, start + length)
                    if (to <= from) continue
                    val n = (to - from).toInt()
                    file.seek((inFrame + (from - start)) * FRAME)
                    file.readFully(bytes, 0, n * FRAME)
                    val shift = (from - at).toInt() * 2
                    for (i in 0 until n * 2) {
                        val v = (bytes[i * 2 + 1].toInt() shl 8) or (bytes[i * 2].toInt() and 255)
                        mix[shift + i] += (v * clip.volume).toInt()
                    }
                }
                for (i in 0 until frames * 2) {
                    val v = mix[i].coerceIn(-32768, 32767)
                    bytes[i * 2] = v.toByte()
                    bytes[i * 2 + 1] = (v shr 8).toByte()
                }
                output.write(bytes, 0, frames * FRAME)
                at += frames
            }
        }
        out.delete()
        if (!part.renameTo(out)) return null
        // purane mix hata do
        dir.listFiles()?.forEach { if (it.name.startsWith("mix_") && it.name != out.name) it.delete() }
        return out
    } catch (e: Exception) {
        return null
    } finally {
        sources.forEach {
            try {
                it.second.close()
            } catch (e: Exception) {
            }
        }
        part.delete()
    }
}
