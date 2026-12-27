package com.sonora.music

import com.sonora.music.transcode.AlacConfig
import com.sonora.music.transcode.AlacDecoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * Verifies the pure-Kotlin ALAC decoder against ffmpeg-generated CAF fixtures and ffmpeg-decoded
 * reference PCM. Fixtures cover 16-bit/44.1 kHz and 24-bit/48 kHz + 96 kHz stereo.
 */
class AlacDecoderTest {
    @Test
    fun decodes16Bit44kBitExact() {
        verify("t16.caf", "ref16.raw", expectedBytesPerSample = 2)
    }

    @Test
    fun decodes24Bit48kBitExact() {
        verify("t24_48.caf", "ref24_48.raw", expectedBytesPerSample = 3)
    }

    @Test
    fun decodes24Bit96kBitExact() {
        verify("t24_96.caf", "ref24_96.raw", expectedBytesPerSample = 3)
    }

    private fun verify(cafName: String, refName: String, expectedBytesPerSample: Int) {
        val caf = resource(cafName)
        val reference = resource(refName)
        val packets = CafAlac.parse(caf)
        val config = AlacConfig.parse(packets.cookie)
        assertEquals("bytes per sample", expectedBytesPerSample, config.outputBytes)
        assertEquals(2, config.outputChannels)
        val decoder = AlacDecoder(config)
        val pcm = ByteArrayOutputStream()
        val frameBytes = config.frameLength * config.outputChannels * config.outputBytes
        val out = ByteBuffer.allocate(frameBytes)
        var totalFrames = 0
        for ((offset, size) in packets.packets) {
            out.clear()
            val samples = decoder.decode(caf, offset, size, out)
            totalFrames += samples
            pcm.write(out.array(), 0, out.position())
        }
        assertEquals("decoded frames", packets.validFrames, totalFrames)
        // ffmpeg's CAF/ALAC decoder trims a few tail samples from the final partial frame at
        // 24-bit; every sample it emits must still match our decoder byte for byte.
        val actual = pcm.toByteArray()
        assertTrue("decoded PCM shorter than ffmpeg reference", actual.size >= reference.size)
        assertArrayEquals(reference, actual.copyOfRange(0, reference.size))
    }

    private fun resource(name: String): ByteArray =
        javaClass.classLoader!!.getResourceAsStream("alac/$name")!!.use { it.readBytes() }

    /** Minimal CAF ALAC reader (magic cookie + packet offsets from a pakt chunk). */
    private class CafAlac(val cookie: ByteArray, val packets: List<Pair<Int, Int>>, val validFrames: Int) {
        companion object {
            private fun u64(b: ByteArray, at: Int): Long {
                var v = 0L
                for (i in 0 until 8) v = (v shl 8) or (b[at + i].toLong() and 0xFF)
                return v
            }

            private fun u32(b: ByteArray, at: Int): Long {
                var v = 0L
                for (i in 0 until 4) v = (v shl 8) or (b[at + i].toLong() and 0xFF)
                return v
            }

            private fun varint(b: ByteArray, start: Int, end: Int): Pair<Int, Int> {
                var value = 0
                var at = start
                while (at < end) {
                    val byte = b[at++].toInt() and 0xFF
                    value = (value shl 7) or (byte and 0x7F)
                    if (byte and 0x80 == 0) return value to at
                }
                error("Truncated CAF varint")
            }

            fun parse(bytes: ByteArray): CafAlac {
                require(bytes.size > 8 && String(bytes, 0, 4) == "caff") { "Not a CAF file" }
                var pos = 8
                var cookie: ByteArray? = null
                var dataStart = -1
                var dataSize = -1
                var paktStart = -1
                var paktSize = -1
                var framesPerPacket = 0
                while (pos + 12 <= bytes.size) {
                    val type = String(bytes, pos, 4)
                    val size = u64(bytes, pos + 4)
                    val payload = pos + 12
                    val len = if (size < 0) bytes.size - payload else size.toInt()
                    when (type) {
                        "desc" -> framesPerPacket = u32(bytes, payload + 20).toInt()
                        "kuki" -> cookie = bytes.copyOfRange(payload, payload + len)
                        "data" -> {
                            dataStart = payload + 4
                            dataSize = len - 4
                        }
                        "pakt" -> {
                            paktStart = payload
                            paktSize = len
                        }
                    }
                    if (size < 0) break
                    pos = payload + len
                }
                val cookieBytes = cookie ?: error("Missing kuki chunk")
                val pakt = paktStart
                require(pakt >= 0) { "Missing pakt chunk" }
                val numPackets = u64(bytes, pakt).toInt()
                val validFrames = u64(bytes, pakt + 8).toInt()
                var at = pakt + 24
                val end = pakt + paktSize
                val packets = ArrayList<Pair<Int, Int>>(numPackets)
                var dataAt = dataStart
                for (i in 0 until numPackets) {
                    val (size, next) = varint(bytes, at, end)
                    at = next
                    packets += dataAt to size
                    dataAt += size
                }
                require(dataAt == dataStart + dataSize) { "Packet sizes do not sum to data chunk" }
                require(framesPerPacket > 0) { "Missing frames per packet" }
                return CafAlac(cookieBytes, packets, validFrames)
            }
        }
    }
}
