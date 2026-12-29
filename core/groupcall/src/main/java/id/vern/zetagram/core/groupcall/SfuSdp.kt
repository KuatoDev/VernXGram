package id.vern.zetagram.core.groupcall

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One remote participant's published SSRCs, from `phone.getGroupCall`. */
data class GroupCallParticipantSource(
    val audioSource: Int,
    val videoSources: List<Int> = emptyList(),
)

/** The SFU join payload for `phone.joinGroupCall` `params`, plus our SSRC. */
data class GroupCallJoinPayload(
    val paramsJson: String,
    val audioSource: Int,
)

/**
 * Telegram group-call SFU signaling translation. The server never speaks
 * SDP: the client sends its ICE/DTLS parameters and SSRCs as JSON in
 * `phone.joinGroupCall`, and `updateGroupCallConnection` answers with the
 * SFU transport (ufrag/pwd/fingerprints/candidates) as JSON. This object
 * builds the join payload from a local WebRTC offer and synthesizes the
 * remote SDP answer the SFU effectively offered, mirroring the codecs of
 * the local offer and listing every participant SSRC so libwebrtc can
 * demultiplex their media.
 */
object SfuSdp {

    fun joinPayload(offerSdp: String): GroupCallJoinPayload {
        val sections = mediaSections(offerSdp)
        val audio = sections.firstOrNull { it.kind == "audio" }
            ?: throw IllegalStateException("local offer has no audio section")
        val video = sections.firstOrNull { it.kind == "video" }
        val ufrag = firstValue(offerSdp, "a=ice-ufrag:")
            ?: throw IllegalStateException("local offer has no ICE ufrag")
        val pwd = firstValue(offerSdp, "a=ice-pwd:")
            ?: throw IllegalStateException("local offer has no ICE pwd")
        val fingerprintLine = offerSdp.lineSequence()
            .firstOrNull { it.startsWith("a=fingerprint:") }
            ?: throw IllegalStateException("local offer has no DTLS fingerprint")
        val fingerprintParts = fingerprintLine.removePrefix("a=fingerprint:")
            .trim().split(" ", limit = 2)
        require(fingerprintParts.size == 2) { "malformed DTLS fingerprint" }
        val audioSsrc = audio.ssrcs.firstOrNull()
            ?: throw IllegalStateException("local offer has no audio SSRC")
        val videoSsrcs = video?.ssrcs.orEmpty()
        val json = buildString {
            append("{\"ufrag\":\"").append(ufrag)
            append("\",\"pwd\":\"").append(pwd)
            append("\",\"fingerprints\":[{\"hash\":\"").append(fingerprintParts[0])
            append("\",\"setup\":\"active\",\"fingerprint\":\"")
            append(fingerprintParts[1].trim())
            append("\"}],\"ssrc\":").append(audioSsrc.toUInt())
            if (videoSsrcs.isNotEmpty()) {
                append(",\"ssrc-groups\":[{\"semantics\":\"SIM\",\"sources\":[")
                append(videoSsrcs.joinToString(",") { it.toUInt().toString() })
                append("]}]")
            }
            append("}")
        }
        return GroupCallJoinPayload(paramsJson = json, audioSource = audioSsrc)
    }

    /**
     * Builds the remote answer SDP from the server transport JSON.
     * [participants] excludes the local participant; their SSRCs are
     * listed per media section. Throws with the missing field named when
     * the transport payload is not what the TL contract promises.
     */
    fun remoteAnswerSdp(
        offerSdp: String,
        transportJson: String,
        participants: List<GroupCallParticipantSource>,
    ): String {
        val root = Json.parseToJsonElement(transportJson).jsonObject
        val transport = (root["transport"] as? JsonObject) ?: root
        val ufrag = transport.string("ufrag")
            ?: throw IllegalStateException("SFU transport has no ufrag")
        val pwd = transport.string("pwd")
            ?: throw IllegalStateException("SFU transport has no pwd")
        val fingerprint = transport["fingerprints"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?: throw IllegalStateException("SFU transport has no fingerprint")
        val hash = fingerprint.string("hash") ?: "sha-256"
        val fingerprintValue = fingerprint.string("fingerprint")
            ?: throw IllegalStateException("SFU transport fingerprint is empty")
        val candidates = transport["candidates"]?.jsonArray.orEmpty()
            .mapNotNull { element ->
                val candidate = element as? JsonObject ?: return@mapNotNull null
                val ip = candidate.string("ip") ?: return@mapNotNull null
                val port = candidate["port"]?.jsonPrimitive?.intOrNull
                    ?: return@mapNotNull null
                val protocol = candidate.string("protocol") ?: "udp"
                val type = candidate.string("type") ?: "host"
                val foundation = candidate.string("id")
                    ?: candidate.string("foundation")
                    ?: "1"
                val priority = when (type) {
                    "relay" -> 16_777_215L
                    "srflx" -> 1_694_498_815L
                    else -> 2_130_706_431L
                }
                "a=candidate:$foundation 1 $protocol $priority $ip $port typ $type"
            }
        if (candidates.isEmpty()) {
            throw IllegalStateException("SFU transport has no candidates")
        }

        val sections = mediaSections(offerSdp)
        val mids = sections.map { it.mid }
        return buildString {
            append("v=0\r\n")
            append("o=- 0 0 IN IP4 127.0.0.1\r\n")
            append("s=-\r\n")
            append("t=0 0\r\n")
            append("a=group:BUNDLE ").append(mids.joinToString(" ")).append("\r\n")
            append("a=msid-semantic: WMS *\r\n")
            sections.forEach { section ->
                append(section.mLine).append("\r\n")
                append("c=IN IP4 0.0.0.0\r\n")
                append("a=rtcp:9 IN IP4 0.0.0.0\r\n")
                append("a=ice-ufrag:").append(ufrag).append("\r\n")
                append("a=ice-pwd:").append(pwd).append("\r\n")
                append("a=ice-options:trickle\r\n")
                append("a=fingerprint:").append(hash).append(' ')
                    .append(fingerprintValue).append("\r\n")
                // We offered setup:active in the join payload, so the SFU
                // is the DTLS server side of this connection.
                append("a=setup:passive\r\n")
                append("a=mid:").append(section.mid).append("\r\n")
                append("a=sendrecv\r\n")
                append("a=rtcp-mux\r\n")
                section.codecLines.forEach { append(it).append("\r\n") }
                candidates.forEach { append(it).append("\r\n") }
                val sources = when (section.kind) {
                    "audio" -> participants.map { it.audioSource }
                    "video" -> participants.flatMap { it.videoSources }
                    else -> emptyList()
                }.filter { it != 0 }.distinct()
                sources.forEach { source ->
                    val unsigned = source.toUInt()
                    append("a=ssrc:").append(unsigned)
                        .append(" cname:participant").append(unsigned).append("\r\n")
                    append("a=ssrc:").append(unsigned)
                        .append(" msid:stream").append(unsigned)
                        .append(" track").append(unsigned).append("\r\n")
                }
            }
        }
    }

    private class MediaSection(
        val kind: String,
        val mid: String,
        val mLine: String,
        val codecLines: List<String>,
        val ssrcs: List<Int>,
    )

    private fun mediaSections(sdp: String): List<MediaSection> {
        val sections = mutableListOf<MediaSection>()
        var kind: String? = null
        var mid = ""
        var mLine = ""
        var codecLines = mutableListOf<String>()
        var ssrcs = mutableListOf<Int>()
        var rtxSsrcs = mutableSetOf<Int>()
        fun flush() {
            val current = kind ?: return
            sections += MediaSection(
                kind = current,
                mid = mid.ifEmpty { sections.size.toString() },
                mLine = mLine,
                codecLines = codecLines,
                // RTX repair SSRCs ride in FID groups; the SFU payload
                // names only the media SSRCs.
                ssrcs = ssrcs.distinct().filter { it !in rtxSsrcs },
            )
        }
        sdp.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.startsWith("m=") -> {
                    flush()
                    kind = line.removePrefix("m=").substringBefore(' ')
                    mLine = line
                    mid = ""
                    codecLines = mutableListOf()
                    ssrcs = mutableListOf()
                    rtxSsrcs = mutableSetOf()
                }
                kind == null -> Unit
                line.startsWith("a=mid:") -> mid = line.removePrefix("a=mid:").trim()
                line.startsWith("a=rtpmap:") || line.startsWith("a=fmtp:") ||
                    line.startsWith("a=rtcp-fb:") || line.startsWith("a=extmap:") ->
                    codecLines += line
                line.startsWith("a=ssrc-group:FID ") -> {
                    line.removePrefix("a=ssrc-group:FID ").trim()
                        .split(' ').drop(1)
                        .forEach { token ->
                            token.toUIntOrNull()?.let { rtxSsrcs += it.toInt() }
                        }
                }
                line.startsWith("a=ssrc:") -> {
                    // Only the cname line names the SSRC itself; msid and
                    // mslabel lines repeat it.
                    if (line.contains(" cname:")) {
                        line.removePrefix("a=ssrc:").substringBefore(' ')
                            .toUIntOrNull()?.let { ssrcs += it.toInt() }
                    }
                }
            }
        }
        flush()
        return sections
    }

    private fun firstValue(sdp: String, prefix: String): String? =
        sdp.lineSequence().firstOrNull { it.startsWith(prefix) }
            ?.removePrefix(prefix)?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }
}
