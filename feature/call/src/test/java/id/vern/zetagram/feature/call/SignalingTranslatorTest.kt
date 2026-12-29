package id.vern.zetagram.feature.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.models.CallConnection

class SignalingTranslatorTest {
    private val localSdp = """
        v=0
        o=- 1 2 IN IP4 127.0.0.1
        s=-
        t=0 0
        a=group:BUNDLE 0 1
        m=audio 9 UDP/TLS/RTP/SAVPF 111
        c=IN IP4 0.0.0.0
        a=ice-ufrag:localUfrag
        a=ice-pwd:localPasswordValue123456
        a=fingerprint:sha-256 AA:BB:CC:DD
        a=setup:actpass
        a=mid:0
        a=sendrecv
        a=rtcp-mux
        a=rtpmap:111 opus/48000/2
        a=ssrc:1001 cname:local
        m=video 9 UDP/TLS/RTP/SAVPF 96 97
        c=IN IP4 0.0.0.0
        a=ice-ufrag:localUfrag
        a=ice-pwd:localPasswordValue123456
        a=fingerprint:sha-256 AA:BB:CC:DD
        a=setup:actpass
        a=mid:1
        a=sendrecv
        a=rtcp-mux
        a=rtpmap:96 VP8/90000
        a=rtpmap:97 rtx/90000
        a=fmtp:97 apt=96
        a=ssrc-group:FID 2002 2003
        a=ssrc:2002 cname:local
        a=ssrc:2003 cname:local
    """.trimIndent().replace("\n", "\r\n")

    private val remoteSetup = SignalingMessage.InitialSetup(
        ufrag = "remoteUfrag",
        pwd = "remotePasswordValue12345",
        fingerprints = listOf(
            SignalingMessage.Fingerprint("sha-256", "actpass", "11:22:33:44"),
        ),
    )

    @Test
    fun `protocol advertises only 8_0_0`() {
        val protocol = SignalingTranslator.callProtocol()
        assertEquals(listOf("8.0.0"), protocol.libraryVersions)
        assertEquals(65, protocol.minLayer)
        assertEquals(92, protocol.maxLayer)
        assertTrue(protocol.udpP2p)
        // Reflector relay is not implemented; it must not be advertised.
        assertFalse(protocol.udpReflector)
    }

    @Test
    fun `initial setup and offer come from local sdp`() {
        val translator = SignalingTranslator { "exchange-1" }
        val setup = translator.makeInitialSetup(localSdp)
        assertNotNull(setup)
        assertEquals("localUfrag", setup!!.ufrag)
        assertEquals("AA:BB:CC:DD", setup.fingerprints[0].fingerprint)
        assertEquals("actpass", setup.fingerprints[0].setup)

        val offer = translator.makeOffer(localSdp)
        assertEquals("exchange-1", offer.exchangeId)
        assertEquals(listOf("audio", "video"), offer.contents.map { it.type })
        assertEquals(1001L, offer.contents[0].ssrc)
        assertEquals(2002L, offer.contents[1].ssrc)
        assertEquals("FID", offer.contents[1].ssrcGroups[0].semantics)
        assertEquals(
            SignalingTranslator.MessageKind.ANSWER,
            translator.classify(offer),
        )
    }

    @Test
    fun `remote offer sdp bundles peer contents with setup credentials`() {
        val translator = SignalingTranslator { "exchange-1" }
        val offer = SignalingMessage.NegotiateChannels(
            exchangeId = "peer-exchange",
            contents = listOf(
                SignalingMessage.Content("audio", 9001L),
                SignalingMessage.Content(
                    "video",
                    9002L,
                    listOf(SignalingMessage.SsrcGroup("FID", listOf(9002L, 9003L))),
                ),
            ),
        )
        // No InitialSetup yet: no credentials, no SDP.
        assertNull(translator.buildRemoteOfferSdp(offer, localSdp))

        translator.setRemoteSetup(remoteSetup)
        val sdp = translator.buildRemoteOfferSdp(offer, localSdp)
        assertNotNull(sdp)
        assertTrue(sdp!!.contains("a=group:BUNDLE 0 1"))
        assertTrue(sdp.contains("a=ice-ufrag:remoteUfrag"))
        assertTrue(sdp.contains("a=fingerprint:sha-256 11:22:33:44"))
        assertTrue(sdp.contains("a=setup:actpass"))
        assertTrue(sdp.contains("a=ssrc:9001"))
        assertTrue(sdp.contains("a=ssrc-group:FID 9002 9003"))
        assertTrue(sdp.contains("m=audio 9 UDP/TLS/RTP/SAVPF 111"))
        assertTrue(sdp.contains("m=video 9 UDP/TLS/RTP/SAVPF 96 97"))

        val answer = translator.makeAnswer(offer)
        assertEquals("peer-exchange", answer.exchangeId)
        assertEquals(offer.contents, answer.contents)
    }

    @Test
    fun `remote answer sdp resolves actpass to passive`() {
        val translator = SignalingTranslator { "exchange-1" }
        translator.setRemoteSetup(remoteSetup)
        translator.makeOffer(localSdp)
        val answer = SignalingMessage.NegotiateChannels(
            exchangeId = "exchange-1",
            contents = listOf(SignalingMessage.Content("audio", 1001L)),
        )
        val sdp = translator.buildRemoteAnswerSdp(answer, localSdp)
        assertNotNull(sdp)
        assertTrue(sdp!!.contains("a=setup:passive"))
        assertTrue(!translator.hasPendingOffer)
    }

    @Test
    fun `candidates keep sdpString form`() {
        val translator = SignalingTranslator { "exchange-1" }
        val message = translator.extractCandidates(
            "candidate:1 1 udp 2122260223 192.0.2.1 5000 typ host",
        )
        assertEquals(
            listOf("candidate:1 1 udp 2122260223 192.0.2.1 5000 typ host"),
            translator.parseCandidates(message),
        )
    }

    @Test
    fun `turn and stun become ice servers reflector stays separate`() {
        val connections = listOf(
            connection(id = 1, turn = true, username = "user", password = "pass"),
            connection(id = 2, stun = true),
            connection(id = 3, peerTag = byteArrayOf(1, 2, 3)),
        )
        val (servers, reflectors) = SignalingTranslator.iceServers(connections)
        assertEquals(2, servers.size)
        assertTrue(servers[0].urls[0].startsWith("turn:203.0.113.1:3478"))
        assertEquals("user", servers[0].username)
        assertEquals("pass", servers[0].password)
        assertEquals(listOf("stun:203.0.113.1:3478"), servers[1].urls)
        assertEquals(1, reflectors.size)
        assertEquals(3L, reflectors[0].id)
        assertTrue(reflectors[0].peerTag.contentEquals(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun `ipv6 turn and stun urls are bracketed`() {
        val v6 = CallConnection(
            id = 9,
            ip = "",
            ipv6 = "2001:db8::1",
            port = 3478,
            tcp = false,
            turn = true,
            stun = false,
            peerTag = ByteArray(0),
            username = "user",
            password = "pass",
        )
        val (servers, _) = SignalingTranslator.iceServers(listOf(v6))
        assertEquals(
            listOf(
                "turn:[2001:db8::1]:3478?transport=udp",
                "turn:[2001:db8::1]:3478?transport=tcp",
            ),
            servers[0].urls,
        )
        val stun = CallConnection(
            id = 10, ip = "203.0.113.1", ipv6 = "2001:db8::2", port = 3478,
            tcp = false, turn = false, stun = true, peerTag = ByteArray(0),
            username = "", password = "",
        )
        assertEquals(
            listOf("stun:203.0.113.1:3478", "stun:[2001:db8::2]:3478"),
            SignalingTranslator.iceServers(listOf(stun)).first[0].urls,
        )
    }

    @Test
    fun `only relay candidates pass the p2p-off filter`() {
        assertTrue(
            SignalingTranslator.isRelayCandidate(
                "candidate:1 1 udp 1 203.0.113.1 5000 typ relay raddr 192.0.2.1 rport 9",
            ),
        )
        assertFalse(
            SignalingTranslator.isRelayCandidate(
                "candidate:1 1 udp 1 192.0.2.1 5000 typ host",
            ),
        )
        assertFalse(
            SignalingTranslator.isRelayCandidate(
                "candidate:1 1 udp 1 203.0.113.1 5000 typ srflx raddr 192.0.2.1 rport 9",
            ),
        )
    }

    @Test
    fun `screencast is the second video section in offer answer and remote sdp`() {
        val screenSdp = localSdp + listOf(
            "m=video 9 UDP/TLS/RTP/SAVPF 96 97",
            "c=IN IP4 0.0.0.0",
            "a=mid:2",
            "a=sendrecv",
            "a=rtpmap:96 VP8/90000",
            "a=ssrc:3003 cname:local",
            "",
        ).joinToString("\r\n", prefix = "\r\n")
        val translator = SignalingTranslator { "exchange-screen" }
        translator.setRemoteSetup(remoteSetup)

        val offer = translator.makeOffer(screenSdp)
        assertEquals(
            listOf("audio", "video", "screencast"),
            offer.contents.map { it.type },
        )
        assertEquals(3003L, offer.contents[2].ssrc)

        // Peer offers its own screencast: accepted, and the remote SDP
        // carries it as a third (video) section named for the renderer.
        val peerOffer = SignalingMessage.NegotiateChannels(
            exchangeId = "peer-screen",
            contents = listOf(
                SignalingMessage.Content("audio", 9001L),
                SignalingMessage.Content("video", 9002L),
                SignalingMessage.Content("screencast", 9004L),
            ),
        )
        val remoteSdp = translator.buildRemoteOfferSdp(peerOffer, screenSdp)
        assertNotNull(remoteSdp)
        assertTrue(remoteSdp!!.contains("a=group:BUNDLE 0 1 2"))
        assertTrue(remoteSdp.contains("a=mid:2"))
        assertTrue(remoteSdp.contains("remote-screencast-track"))
        assertTrue(remoteSdp.contains("a=ssrc:9004"))
        assertEquals(
            listOf("audio", "video", "screencast"),
            translator.makeAnswer(peerOffer).contents.map { it.type },
        )

        // Peer rejects our screencast by omitting it from the answer: the
        // synthesized answer keeps the third m-line instead of failing
        // setRemoteDescription on a section-count mismatch.
        val rejectingAnswer = SignalingMessage.NegotiateChannels(
            exchangeId = "exchange-screen",
            contents = listOf(
                SignalingMessage.Content("audio", 1001L),
                SignalingMessage.Content("video", 2002L),
            ),
        )
        val answerSdp = translator.buildRemoteAnswerSdp(rejectingAnswer, screenSdp)
        assertNotNull(answerSdp)
        assertTrue(answerSdp!!.contains("a=group:BUNDLE 0 1 2"))
        assertTrue(answerSdp.contains("a=mid:2"))
    }

    private fun connection(
        id: Long,
        turn: Boolean = false,
        stun: Boolean = false,
        peerTag: ByteArray = ByteArray(0),
        username: String = "",
        password: String = "",
    ): CallConnection = CallConnection(
        id = id,
        ip = "203.0.113.1",
        ipv6 = "",
        port = 3478,
        tcp = false,
        turn = turn,
        stun = stun,
        peerTag = peerTag,
        username = username,
        password = password,
    )
}
