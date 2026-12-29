package id.vern.zetagram.feature.call

import id.vern.zetagram.core.models.CallConnection
import id.vern.zetagram.core.models.CallProtocol
import java.security.SecureRandom

/**
 * Translates between tgcalls 8.0.0 channel negotiation
 * (InitialSetup / NegotiateChannels / Candidates) and the SDP an
 * org.webrtc PeerConnection speaks.
 *
 * Media is one-way channels: each side offers its own outgoing contents
 * (sendonly), an answer echoes the offer's exchangeId and lists the
 * offerer's contents it accepted. The synthesized remote description
 * therefore carries the peer's contents as sendonly sections bundled on one
 * transport, with the peer's ICE credentials and DTLS fingerprint/setup from
 * InitialSetup; our own sendonly transceivers pair with the recvonly side
 * of the same sections (sendrecv in the synthesized description so a single
 * PeerConnection can both send and receive per media type).
 *
 * Interop with a stock tgcalls peer is NOT proven yet (FAILED until a live
 * call connects). In particular Telegram reflector endpoints
 * (peer_tag, neither TURN nor STUN) speak a custom relay protocol that a
 * stock PeerConnection cannot use; they are surfaced separately instead of
 * being faked as ICE candidates.
 */
class SignalingTranslator(
    private val exchangeIdFactory: () -> String = { randomExchangeId() },
) {
    enum class MessageKind { OFFER, ANSWER, STALE }

    data class IceServerSpec(
        val urls: List<String>,
        val username: String = "",
        val password: String = "",
    )

    /** Telegram reflector endpoint; not usable by a stock PeerConnection. */
    class ReflectorEndpoint(
        val id: Long,
        val ip: String,
        val ipv6: String,
        val port: Int,
        val peerTag: ByteArray,
    )

    var remoteSetup: SignalingMessage.InitialSetup? = null
        private set

    private var pendingOfferExchangeId: String? = null
    private val abandonedExchangeIds = HashSet<String>()
    private var peerContents: List<SignalingMessage.Content> = emptyList()

    val hasPendingOffer: Boolean
        get() = pendingOfferExchangeId != null

    fun setRemoteSetup(setup: SignalingMessage.InitialSetup) {
        remoteSetup = setup
    }

    /** Drops all per-call negotiation state; the engine is reused per account. */
    fun reset() {
        remoteSetup = null
        pendingOfferExchangeId = null
        abandonedExchangeIds.clear()
        peerContents = emptyList()
    }

    fun classify(message: SignalingMessage.NegotiateChannels): MessageKind = when {
        message.exchangeId in abandonedExchangeIds -> MessageKind.STALE
        message.exchangeId == pendingOfferExchangeId -> MessageKind.ANSWER
        else -> MessageKind.OFFER
    }

    fun abandonPendingOffer() {
        pendingOfferExchangeId?.let { abandonedExchangeIds += it }
        pendingOfferExchangeId = null
    }

    /** Extracts InitialSetup (ICE credentials + DTLS fingerprint) from a local SDP. */
    fun makeInitialSetup(localSdp: String): SignalingMessage.InitialSetup? {
        val ufrag = sdpValue(localSdp, "a=ice-ufrag:") ?: return null
        val pwd = sdpValue(localSdp, "a=ice-pwd:") ?: return null
        val fingerprintLine = sdpValue(localSdp, "a=fingerprint:") ?: return null
        val parts = fingerprintLine.split(" ", limit = 2)
        if (parts.size != 2) return null
        return SignalingMessage.InitialSetup(
            ufrag = ufrag,
            pwd = pwd,
            fingerprints = listOf(
                SignalingMessage.Fingerprint(
                    hash = parts[0],
                    setup = sdpValue(localSdp, "a=setup:") ?: "actpass",
                    fingerprint = parts[1],
                ),
            ),
        )
    }

    /** Builds an offer from the local SDP's outgoing SSRCs. */
    fun makeOffer(localSdp: String): SignalingMessage.NegotiateChannels {
        val exchangeId = exchangeIdFactory()
        pendingOfferExchangeId = exchangeId
        return SignalingMessage.NegotiateChannels(
            exchangeId = exchangeId,
            contents = localContents(localSdp),
        )
    }

    /**
     * Builds the answer to a peer offer: same exchangeId, listing the
     * offerer's audio/video/screencast contents we accept.
     */
    fun makeAnswer(
        offer: SignalingMessage.NegotiateChannels,
    ): SignalingMessage.NegotiateChannels {
        peerContents = offer.contents
        return SignalingMessage.NegotiateChannels(
            exchangeId = offer.exchangeId,
            contents = offer.contents.filter { it.type in CONTENT_TYPES },
        )
    }

    /**
     * Synthesizes the remote SDP for a peer offer. Returns null until
     * InitialSetup arrived, because ICE credentials and the DTLS
     * fingerprint live there, not in NegotiateChannels.
     */
    fun buildRemoteOfferSdp(
        offer: SignalingMessage.NegotiateChannels,
        localSdp: String?,
    ): String? {
        val setup = remoteSetup ?: return null
        peerContents = offer.contents
        return buildRemoteSdp(
            contents = offer.contents,
            setup = setup,
            localSdp = localSdp,
            // Remote description of an offer: actpass stays actpass so the
            // PeerConnection picks the DTLS role in its answer; a peer that
            // pinned active/passive keeps its choice.
            setupRole = setup.fingerprints.firstOrNull()?.setup ?: "actpass",
        )
    }

    /**
     * Synthesizes the remote SDP for the answer to our offer. The answer
     * contents echo our own channels, so SSRCs come from the peer's earlier
     * offer (by media type); direction and transport come from InitialSetup.
     */
    fun buildRemoteAnswerSdp(
        answer: SignalingMessage.NegotiateChannels,
        localSdp: String?,
    ): String? {
        val setup = remoteSetup ?: return null
        if (answer.exchangeId == pendingOfferExchangeId) {
            pendingOfferExchangeId = null
        }
        val contents = answer.contents.map { content ->
            peerContents.firstOrNull { it.type == content.type } ?: content.copy(ssrc = 0)
        }.toMutableList()
        // A peer that rejects our screencast channel omits it from the
        // answer; the synthesized answer still needs its m-line or
        // setRemoteDescription rejects the section-count mismatch.
        if (contents.none { it.type == "screencast" } &&
            localSdp != null && mediaSection(localSdp, "screencast") != null
        ) {
            contents += SignalingMessage.Content(type = "screencast", ssrc = 0)
        }
        val peerSetup = setup.fingerprints.firstOrNull()?.setup ?: "actpass"
        return buildRemoteSdp(
            contents = contents,
            setup = setup,
            localSdp = localSdp,
            // An answer must not contain actpass: if the peer offered actpass
            // in InitialSetup, it takes the passive role against our offer.
            setupRole = if (peerSetup == "actpass") "passive" else peerSetup,
        )
    }

    fun extractCandidates(iceCandidateSdp: String): SignalingMessage.Candidates =
        SignalingMessage.Candidates(listOf(iceCandidateSdp.removePrefix("a=")))

    fun parseCandidates(message: SignalingMessage.Candidates): List<String> =
        message.sdpStrings.map { it.removePrefix("a=") }.filter { it.startsWith("candidate:") }

    companion object {
        /** True only for relay candidates, the sole type allowed when p2p is off. */
        fun isRelayCandidate(sdp: String): Boolean =
            sdp.removePrefix("a=").split(" ").zipWithNext()
                .any { (key, value) -> key == "typ" && value == "relay" }

        /** tgcalls content types, in local transceiver (mid) order. */
        val CONTENT_TYPES = listOf("audio", "video", "screencast")

        /** The only protocol this build advertises: tgcalls 8.0.0. */
        fun callProtocol(): CallProtocol = CallProtocol(
            udpP2p = true,
            // Reflector endpoints are not implemented (custom peer_tag
            // protocol, see iceServers); never advertise support we lack.
            udpReflector = false,
            minLayer = 65,
            maxLayer = 92,
            libraryVersions = listOf("8.0.0"),
        )

        /**
         * Splits server-provided connections into PeerConnection ICE servers
         * (STUN/TURN) and reflector endpoints (peer_tag, custom protocol,
         * not usable by a stock PeerConnection).
         */
        fun iceServers(
            connections: List<CallConnection>,
        ): Pair<List<IceServerSpec>, List<ReflectorEndpoint>> {
            val servers = mutableListOf<IceServerSpec>()
            val reflectors = mutableListOf<ReflectorEndpoint>()
            for (connection in connections) {
                // IPv6 literals must be bracketed in TURN/STUN URLs.
                val hosts = listOf(connection.ip, connection.ipv6)
                    .filter { it.isNotBlank() }
                    .map { if (":" in it && !it.startsWith("[")) "[$it]" else it }
                when {
                    connection.turn && hosts.isNotEmpty() -> servers += IceServerSpec(
                        urls = hosts.flatMap { host ->
                            listOf(
                                "turn:$host:${connection.port}?transport=udp",
                                "turn:$host:${connection.port}?transport=tcp",
                            )
                        },
                        username = connection.username,
                        password = connection.password,
                    )

                    connection.stun && hosts.isNotEmpty() -> servers += IceServerSpec(
                        urls = hosts.map { host -> "stun:$host:${connection.port}" },
                    )

                    else -> reflectors += ReflectorEndpoint(
                        id = connection.id,
                        ip = connection.ip,
                        ipv6 = connection.ipv6,
                        port = connection.port,
                        peerTag = connection.peerTag.copyOf(),
                    )
                }
            }
            return servers to reflectors
        }

        private fun randomExchangeId(): String {
            val bytes = ByteArray(8)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }

    private fun buildRemoteSdp(
        contents: List<SignalingMessage.Content>,
        setup: SignalingMessage.InitialSetup,
        localSdp: String?,
        setupRole: String,
    ): String? {
        // Mid order must match the local transceiver order
        // (audio, video, screencast) or the answer pairs sections wrongly.
        val media = contents
            .filter { it.type in CONTENT_TYPES }
            .sortedBy { CONTENT_TYPES.indexOf(it.type) }
        if (media.isEmpty()) return null
        val fingerprint = setup.fingerprints.firstOrNull() ?: return null
        val mids = media.indices.map { it.toString() }
        val out = StringBuilder()
        out.append("v=0\r\n")
        out.append("o=- 0 0 IN IP4 127.0.0.1\r\n")
        out.append("s=-\r\n")
        out.append("t=0 0\r\n")
        out.append("a=group:BUNDLE ${mids.joinToString(" ")}\r\n")
        out.append("a=msid-semantic: WMS *\r\n")
        media.forEachIndexed { index, content ->
            // Screencast rides a video m-line; its codec template is the
            // second local video section when we send one ourselves.
            val template = localSdp?.let {
                mediaSection(it, content.type, templateFallback = true)
            }
            val payloads = template?.let { payloadTypes(it) }
                ?: if (content.type == "audio") listOf("111") else listOf("96", "97")
            val mediaType = if (content.type == "audio") "audio" else "video"
            out.append(
                "m=$mediaType 9 UDP/TLS/RTP/SAVPF ${payloads.joinToString(" ")}\r\n",
            )
            out.append("c=IN IP4 0.0.0.0\r\n")
            out.append("a=rtcp:9 IN IP4 0.0.0.0\r\n")
            out.append("a=ice-ufrag:${setup.ufrag}\r\n")
            out.append("a=ice-pwd:${setup.pwd}\r\n")
            out.append("a=ice-options:trickle\r\n")
            out.append("a=fingerprint:${fingerprint.hash} ${fingerprint.fingerprint}\r\n")
            out.append("a=setup:$setupRole\r\n")
            out.append("a=mid:$index\r\n")
            // Peer sends on this channel, we send ours back on the same
            // section: sendrecv lets one PeerConnection do both. The
            // sendonly/recvonly channel split lives in NegotiateChannels.
            out.append("a=sendrecv\r\n")
            out.append("a=rtcp-mux\r\n")
            out.append("a=rtcp-rsize\r\n")
            codecLines(template, content.type).forEach { out.append(it).append("\r\n") }
            if (content.ssrc != 0L) {
                out.append("a=msid:remote-${content.type} remote-${content.type}-track\r\n")
                out.append("a=ssrc:${content.ssrc} cname:remote\r\n")
                out.append(
                    "a=ssrc:${content.ssrc} msid:remote-${content.type} " +
                        "remote-${content.type}-track\r\n",
                )
                content.ssrcGroups.forEach { group ->
                    if (group.ssrcs.isNotEmpty()) {
                        out.append(
                            "a=ssrc-group:${group.semantics} " +
                                "${group.ssrcs.joinToString(" ")}\r\n",
                        )
                    }
                }
            }
        }
        return out.toString()
    }

    private fun localContents(localSdp: String): List<SignalingMessage.Content> {
        val contents = mutableListOf<SignalingMessage.Content>()
        for (type in CONTENT_TYPES) {
            val section = mediaSection(localSdp, type) ?: continue
            val ssrcs = section.lines()
                .mapNotNull { line ->
                    SSRC_REGEX.matchEntire(line.trim())?.groupValues?.get(1)?.toLongOrNull()
                }
                .distinct()
            val groups = section.lines().mapNotNull { line ->
                val match = SSRC_GROUP_REGEX.matchEntire(line.trim()) ?: return@mapNotNull null
                SignalingMessage.SsrcGroup(
                    semantics = match.groupValues[1],
                    ssrcs = match.groupValues[2].split(" ").mapNotNull { it.toLongOrNull() },
                )
            }
            contents += SignalingMessage.Content(
                type = type,
                ssrc = ssrcs.firstOrNull() ?: 0L,
                ssrcGroups = groups,
            )
        }
        return contents
    }

    /**
     * The camera is the first video section, the screencast the second;
     * both are `m=video` in SDP and split only by tgcalls content type.
     * [templateFallback] is for codec templates only: a local offer must
     * never advertise a screencast channel it does not have.
     */
    private fun mediaSection(
        sdp: String,
        type: String,
        templateFallback: Boolean = false,
    ): String? {
        val sections = sdp.split(Regex("(?m)^m=")).drop(1)
        val section = when (type) {
            "screencast" -> sections.filter { it.startsWith("video ") }.getOrNull(1)
                ?: sections.firstOrNull { it.startsWith("video ") }
                    .takeIf { templateFallback }

            else -> sections.firstOrNull { it.startsWith("$type ") }
        }
        return section?.let { "m=$it" }
    }

    private fun payloadTypes(section: String): List<String> {
        val firstLine = section.lines().firstOrNull().orEmpty()
        val parts = firstLine.trim().split(" ")
        return parts.drop(3).filter { it.all(Char::isDigit) }
            .ifEmpty { listOf("111") }
    }

    private fun codecLines(template: String?, type: String): List<String> {
        if (template != null) {
            val lines = template.lines().map { it.trim() }.filter { line ->
                line.startsWith("a=rtpmap:") || line.startsWith("a=fmtp:") ||
                    line.startsWith("a=rtcp-fb:")
            }
            if (lines.isNotEmpty()) return lines
        }
        return if (type == "audio") {
            listOf(
                "a=rtpmap:111 opus/48000/2",
                "a=fmtp:111 minptime=10;useinbandfec=1",
            )
        } else {
            listOf(
                "a=rtpmap:96 VP8/90000",
                "a=rtcp-fb:96 goog-remb",
                "a=rtcp-fb:96 nack",
                "a=rtcp-fb:96 nack pli",
                "a=rtpmap:97 rtx/90000",
                "a=fmtp:97 apt=96",
            )
        }
    }

    private fun sdpValue(sdp: String, prefix: String): String? =
        sdp.lines().firstOrNull { it.trim().startsWith(prefix) }
            ?.trim()?.removePrefix(prefix)?.trim()

}

private val SSRC_REGEX = Regex("""a=ssrc:(\d+) .*""")
private val SSRC_GROUP_REGEX = Regex("""a=ssrc-group:(\S+) (.+)""")
