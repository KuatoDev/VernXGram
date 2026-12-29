package id.vern.zetagram.feature.call

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * tgcalls 8.0.0 (InstanceV2Impl) signaling JSON messages, carried inside
 * [EncryptedSignaling] packets over phone.sendSignalingData.
 *
 * Interop status: the `@type` names and field names below follow the tgcalls
 * v2 Signaling message shapes. Exact byte-level interop with a stock Telegram
 * client is NOT proven yet (FAILED until a live call against Telegram Android
 * or Desktop connects); the parser therefore accepts the known field-name
 * variants instead of failing on one spelling.
 */
sealed class SignalingMessage {

    data class Fingerprint(
        val hash: String,
        val setup: String,
        val fingerprint: String,
    )

    data class InitialSetup(
        val ufrag: String,
        val pwd: String,
        val fingerprints: List<Fingerprint>,
    ) : SignalingMessage()

    data class SsrcGroup(
        val semantics: String,
        val ssrcs: List<Long>,
    )

    data class Content(
        /** "audio", "video" or "screencast". */
        val type: String,
        val ssrc: Long,
        val ssrcGroups: List<SsrcGroup> = emptyList(),
    )

    /**
     * One-way channel negotiation: each side offers its own outgoing
     * [contents]; an answer echoes the offer's [exchangeId] and lists the
     * offerer's contents it accepted. Offer vs answer is decided by
     * [exchangeId], never by call role.
     */
    data class NegotiateChannels(
        val exchangeId: String,
        val contents: List<Content>,
    ) : SignalingMessage()

    data class Candidates(
        /** Raw `candidate:...` SDP attribute values, without the `a=` prefix. */
        val sdpStrings: List<String>,
    ) : SignalingMessage()

    enum class VideoState(val wireValue: Int) {
        INACTIVE(0),
        SUSPENDED(1),
        ACTIVE(2),
        ;

        companion object {
            fun fromWire(value: Int): VideoState =
                entries.firstOrNull { it.wireValue == value } ?: INACTIVE

            fun fromWire(value: String): VideoState = when (value.lowercase()) {
                "active" -> ACTIVE
                "suspended", "paused" -> SUSPENDED
                else -> INACTIVE
            }
        }
    }

    data class MediaState(
        val muted: Boolean,
        val videoState: VideoState,
        /** 0, 90, 180 or 270 degrees. */
        val videoRotation: Int = 0,
        val screencastState: VideoState = VideoState.INACTIVE,
        val batteryLow: Boolean = false,
    ) : SignalingMessage()
}

object SignalingCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(message: SignalingMessage): ByteArray {
        val obj = when (message) {
            is SignalingMessage.InitialSetup -> buildJsonObject {
                put("@type", "InitialSetup")
                put("ufrag", message.ufrag)
                put("pwd", message.pwd)
                putJsonArray("fingerprints") {
                    message.fingerprints.forEach { fp ->
                        add(
                            buildJsonObject {
                                put("hash", fp.hash)
                                put("setup", fp.setup)
                                put("fingerprint", fp.fingerprint)
                            },
                        )
                    }
                }
            }

            is SignalingMessage.NegotiateChannels -> buildJsonObject {
                put("@type", "NegotiateChannels")
                put("exchangeId", message.exchangeId)
                putJsonArray("contents") {
                    message.contents.forEach { content ->
                        add(
                            buildJsonObject {
                                put("type", content.type)
                                put("ssrc", content.ssrc)
                                putJsonArray("ssrcGroups") {
                                    content.ssrcGroups.forEach { group ->
                                        add(
                                            buildJsonObject {
                                                put("semantics", group.semantics)
                                                putJsonArray("ssrcs") {
                                                    group.ssrcs.forEach { add(JsonPrimitive(it)) }
                                                }
                                            },
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }

            is SignalingMessage.Candidates -> buildJsonObject {
                put("@type", "Candidates")
                putJsonArray("candidates") {
                    message.sdpStrings.forEach { sdp ->
                        add(buildJsonObject { put("sdpString", sdp) })
                    }
                }
            }

            is SignalingMessage.MediaState -> buildJsonObject {
                put("@type", "MediaState")
                put("muted", message.muted)
                put("videoState", message.videoState.wireValue)
                put("videoRotation", rotationToWire(message.videoRotation))
                put("screencastState", message.screencastState.wireValue)
                put("isBatteryLow", message.batteryLow)
            }
        }
        return obj.toString().toByteArray(Charsets.UTF_8)
    }

    /** Returns null for unknown or malformed messages; never throws. */
    fun decode(data: ByteArray): SignalingMessage? {
        val root = runCatching {
            json.parseToJsonElement(data.toString(Charsets.UTF_8)).jsonObject
        }.getOrNull() ?: return null
        return runCatching {
            when (root.string("@type")) {
                "InitialSetup" -> SignalingMessage.InitialSetup(
                    ufrag = root.string("ufrag") ?: return null,
                    pwd = root.string("pwd") ?: return null,
                    fingerprints = root.array("fingerprints").mapNotNull { element ->
                        val fp = element as? JsonObject ?: return@mapNotNull null
                        SignalingMessage.Fingerprint(
                            hash = fp.string("hash") ?: "sha-256",
                            setup = fp.string("setup") ?: "actpass",
                            fingerprint = fp.string("fingerprint") ?: return@mapNotNull null,
                        )
                    },
                )

                "NegotiateChannels" -> SignalingMessage.NegotiateChannels(
                    exchangeId = root.string("exchangeId") ?: return null,
                    contents = root.array("contents").mapNotNull { element ->
                        val content = element as? JsonObject ?: return@mapNotNull null
                        SignalingMessage.Content(
                            type = content.string("type") ?: return@mapNotNull null,
                            ssrc = content.long("ssrc") ?: 0L,
                            ssrcGroups = content.array("ssrcGroups").mapNotNull { groupElement ->
                                val group = groupElement as? JsonObject ?: return@mapNotNull null
                                SignalingMessage.SsrcGroup(
                                    semantics = group.string("semantics") ?: return@mapNotNull null,
                                    ssrcs = group.array("ssrcs").mapNotNull {
                                        (it as? JsonPrimitive)?.longOrNull
                                    },
                                )
                            },
                        )
                    },
                )

                "Candidates" -> SignalingMessage.Candidates(
                    sdpStrings = root.array("candidates").mapNotNull { element ->
                        when (element) {
                            is JsonObject -> element.string("sdpString")
                            is JsonPrimitive -> element.contentOrNull
                            else -> null
                        }
                    },
                )

                "MediaState" -> SignalingMessage.MediaState(
                    muted = root.boolean("muted") ?: root.boolean("isMuted") ?: false,
                    videoState = root.videoState("videoState"),
                    videoRotation = rotationFromWire(root.int("videoRotation") ?: 0),
                    screencastState = root.videoState("screencastState"),
                    batteryLow = root.boolean("isBatteryLow")
                        ?: root.boolean("batteryLow") ?: false,
                )

                else -> null
            }
        }.getOrNull()
    }

    // tgcalls encodes rotation as an enum ordinal (0/1/2/3), not degrees.
    private fun rotationToWire(degrees: Int): Int = when (((degrees % 360) + 360) % 360) {
        90 -> 1
        180 -> 2
        270 -> 3
        else -> 0
    }

    private fun rotationFromWire(value: Int): Int = when (value) {
        1 -> 90
        2 -> 180
        3 -> 270
        else -> if (value in setOf(0, 90, 180, 270)) value else 0
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.boolean(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()

    private fun JsonObject.array(key: String): JsonArray =
        runCatching { this[key]?.jsonArray }.getOrNull() ?: JsonArray(emptyList())

    private fun JsonObject.videoState(key: String): SignalingMessage.VideoState {
        val primitive = this[key] as? JsonPrimitive
            ?: return SignalingMessage.VideoState.INACTIVE
        primitive.intOrNull?.let { return SignalingMessage.VideoState.fromWire(it) }
        return SignalingMessage.VideoState.fromWire(primitive.contentOrNull.orEmpty())
    }
}
