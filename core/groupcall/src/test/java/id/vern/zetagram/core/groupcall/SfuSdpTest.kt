package id.vern.zetagram.core.groupcall

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SfuSdpTest {

    private val offer = """
        v=0
        o=- 4611731400430051336 2 IN IP4 127.0.0.1
        s=-
        t=0 0
        a=group:BUNDLE 0 1
        a=msid-semantic: WMS stream1
        m=audio 9 UDP/TLS/RTP/SAVPF 111 63
        c=IN IP4 0.0.0.0
        a=rtcp:9 IN IP4 0.0.0.0
        a=ice-ufrag:abcd
        a=ice-pwd:0123456789abcdefghijkl
        a=ice-options:trickle
        a=fingerprint:sha-256 AA:BB:CC:DD
        a=setup:actpass
        a=mid:0
        a=sendrecv
        a=rtcp-mux
        a=rtpmap:111 opus/48000/2
        a=fmtp:111 minptime=10;useinbandfec=1
        a=ssrc:111111 cname:localcname
        a=ssrc:111111 msid:stream1 audio0
        m=video 9 UDP/TLS/RTP/SAVPF 96 97
        c=IN IP4 0.0.0.0
        a=rtcp:9 IN IP4 0.0.0.0
        a=ice-ufrag:abcd
        a=ice-pwd:0123456789abcdefghijkl
        a=ice-options:trickle
        a=fingerprint:sha-256 AA:BB:CC:DD
        a=setup:actpass
        a=mid:1
        a=sendrecv
        a=rtcp-mux
        a=rtpmap:96 VP8/90000
        a=rtcp-fb:96 nack pli
        a=rtpmap:97 rtx/90000
        a=fmtp:97 apt=96
        a=ssrc-group:FID 222222 333333
        a=ssrc:222222 cname:localcname
        a=ssrc:222222 msid:stream1 video0
        a=ssrc:333333 cname:localcname
        a=ssrc:333333 msid:stream1 video0
    """.trimIndent().replace("\n", "\r\n")

    private val transport = """
        {"transport":{"ufrag":"sfuUfrag","pwd":"sfuPassword0123456789",
        "fingerprints":[{"hash":"sha-256","setup":"passive","fingerprint":"11:22:33:44"}],
        "candidates":[{"generation":0,"component":1,"protocol":"udp","port":19302,
        "ip":"203.0.113.7","type":"host","network":0,"id":"1"}]}}
    """.trimIndent()

    @Test
    fun joinPayloadCarriesIceDtlsAndSsrcs() {
        val payload = SfuSdp.joinPayload(offer)
        assertEquals(111111, payload.audioSource)
        assertTrue(payload.paramsJson.contains("\"ufrag\":\"abcd\""))
        assertTrue(payload.paramsJson.contains("\"pwd\":\"0123456789abcdefghijkl\""))
        assertTrue(payload.paramsJson.contains("\"setup\":\"active\""))
        assertTrue(payload.paramsJson.contains("\"fingerprint\":\"AA:BB:CC:DD\""))
        assertTrue(payload.paramsJson.contains("\"ssrc\":111111"))
        // Video media SSRC only; the RTX repair SSRC stays out of SIM.
        assertTrue(payload.paramsJson.contains("\"sources\":[222222]"))
    }

    @Test
    fun remoteAnswerMirrorsCodecsAndListsParticipantSsrcs() {
        val answer = SfuSdp.remoteAnswerSdp(
            offer,
            transport,
            listOf(
                GroupCallParticipantSource(
                    audioSource = 444444,
                    videoSources = listOf(555555),
                ),
            ),
        )
        assertTrue(answer.contains("a=group:BUNDLE 0 1"))
        assertTrue(answer.contains("a=ice-ufrag:sfuUfrag"))
        assertTrue(answer.contains("a=fingerprint:sha-256 11:22:33:44"))
        assertTrue(answer.contains("a=setup:passive"))
        assertTrue(answer.contains("a=candidate:1 1 udp"))
        assertTrue(answer.contains("203.0.113.7 19302 typ host"))
        assertTrue(answer.contains("a=rtpmap:111 opus/48000/2"))
        assertTrue(answer.contains("a=rtpmap:96 VP8/90000"))
        assertTrue(answer.contains("a=ssrc:444444 cname:"))
        assertTrue(answer.contains("a=ssrc:555555 cname:"))
    }

    @Test(expected = IllegalStateException::class)
    fun remoteAnswerRejectsTransportWithoutCandidates() {
        SfuSdp.remoteAnswerSdp(
            offer,
            """{"transport":{"ufrag":"u","pwd":"p","fingerprints":[
                {"hash":"sha-256","fingerprint":"11:22"}],"candidates":[]}}""",
            emptyList(),
        )
    }
}
