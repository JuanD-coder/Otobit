package com.juandev.otobit.data.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.juandev.otobit.core.audio.chromaprint.FingerprintStream
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteOrder
import javax.inject.Inject

/**
 * Decodes a content URI with MediaExtractor + MediaCodec and streams the PCM of its first [MAX_SECONDS]
 * into a [FingerprintStream]. Handles 16-bit and float PCM output and any channel count.
 */
class MediaCodecFingerprinter @Inject constructor(
    @ApplicationContext private val context: Context,
) : AudioFingerprinter {

    override suspend fun fingerprint(uri: String): String = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track")
            extractor.selectTrack(track)
            val input = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(input, null, null, 0)
            codec.start()
            decode(extractor, codec, input)
        } finally {
            runCatching { codec?.stop() }
            codec?.release()
            extractor.release()
        }
    }

    private suspend fun decode(extractor: MediaExtractor, codec: MediaCodec, input: MediaFormat): String {
        val info = MediaCodec.BufferInfo()
        var stream: FingerprintStream? = null
        var rate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var float = false
        var frames = 0L
        var inputDone = false
        var outputDone = false
        while (!outputDone && frames < MAX_SECONDS * rate) {
            currentCoroutineContext().ensureActive()
            if (!inputDone) {
                val i = codec.dequeueInputBuffer(TIMEOUT_US)
                if (i >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            when {
                o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val f = codec.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    stream = null
                }
                o >= 0 -> {
                    if (info.size > 0) {
                        val s = stream ?: FingerprintStream(rate, channels).also { stream = it }
                        val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                        buf.position(info.offset).limit(info.offset + info.size)
                        val bytesPerFrame = channels * if (float) 4 else 2
                        val n = minOf(info.size / bytesPerFrame.toLong(), MAX_SECONDS * rate - frames).toInt()
                        if (float) {
                            val a = FloatArray(n * channels); buf.asFloatBuffer().get(a); s.addPcmFloat(a, n)
                        } else {
                            val a = ShortArray(n * channels); buf.asShortBuffer().get(a); s.addPcm16(a, n)
                        }
                        frames += n
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
        }
        return stream?.result() ?: throw IOException("Audio too short to fingerprint")
    }

    private companion object {
        const val MAX_SECONDS = 120L
        const val TIMEOUT_US = 10_000L
    }
}
