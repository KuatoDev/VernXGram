package id.vern.zetagram.feature.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalingCodecTest {

    @Test
    fun `initial setup round trips`() {
        val message = SignalingMessage.InitialSetup(
            ufrag = "abcd",
            pwd = "secret-password-value",
            fingerprints = listOf(
                SignalingMessage.Fingerprint("sha-256", "actpass", "AA:BB:CC"),
            ),
        )
        val encoded = SignalingCodec.encode(message).decodeToString()
        assertTrue(encoded.contains("\"@type\":\"InitialSetup\""))
        assertEquals(message, SignalingCodec.decode(encoded.toByteArray()))
    }

    @Test
    fun `negotiate channels round trips with ssrc groups`() {
        val message = SignalingMessage.NegotiateChannels(
            exchangeId = "0123456789abcdef",
            contents = listOf(
                SignalingMessage.Content("audio", 1111L),
                SignalingMessage.Content(
                    type = "video",
                    ssrc = 2222L,
                    ssrcGroups = listOf(
                        SignalingMessage.SsrcGroup("FID", listOf(2222L, 3333L)),
                    ),
                ),
            ),
        )
        assertEquals(
            message,
            SignalingCodec.decode(SignalingCodec.encode(message)),
        )
    }

    @Test
    fun `candidates round trip`() {
        val message = SignalingMessage.Candidates(
            listOf("candidate:1 1 udp 2122260223 192.0.2.1 5000 typ host"),
        )
        val encoded = SignalingCodec.encode(message).decodeToString()
        assertTrue(encoded.contains("\"sdpString\""))
        assertEquals(message, SignalingCodec.decode(encoded.toByteArray()))
    }

    @Test
    fun `media state round trips and parses string variants`() {
        val message = SignalingMessage.MediaState(
            muted = true,
            videoState = SignalingMessage.VideoState.ACTIVE,
            videoRotation = 90,
            screencastState = SignalingMessage.VideoState.INACTIVE,
            batteryLow = true,
        )
        assertEquals(message, SignalingCodec.decode(SignalingCodec.encode(message)))

        val variant = SignalingCodec.decode(
            """{"@type":"MediaState","isMuted":true,"videoState":"active"}"""
                .toByteArray(),
        ) as SignalingMessage.MediaState
        assertTrue(variant.muted)
        assertEquals(SignalingMessage.VideoState.ACTIVE, variant.videoState)
    }

    @Test
    fun `unknown and malformed messages decode to null`() {
        assertNull(SignalingCodec.decode("""{"@type":"Nope"}""".toByteArray()))
        assertNull(SignalingCodec.decode("not json".toByteArray()))
        assertNull(SignalingCodec.decode(ByteArray(0)))
    }
}
