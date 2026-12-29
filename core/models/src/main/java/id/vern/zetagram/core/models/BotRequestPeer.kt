package id.vern.zetagram.core.models

/**
 * One `keyboardButtonRequestPeer` recovered from the server copy of the
 * bot message. The reply-markup JSON drops `button_id`/`peer_type`, so
 * this spec comes from a fresh `messages.getMessages` read in native.
 *
 * [kind] is `user`, `chat`, `broadcast`, or `create_bot`. The nullable
 * fields mirror the TL `RequestPeerType` flags: null means the bot did
 * not constrain that property.
 */
data class RequestPeerSpec(
    val buttonId: Int,
    val kind: String,
    val maxQuantity: Int,
    val bot: Boolean? = null,
    val premium: Boolean? = null,
    val creator: Boolean = false,
    val botParticipant: Boolean = false,
    val hasUsername: Boolean? = null,
    val forum: Boolean? = null,
    val suggestedName: String? = null,
    val suggestedUsername: String? = null,
) {
    val multiSelect: Boolean get() = maxQuantity > 1
}

/**
 * Server facts for one request-peer target candidate, used to filter by
 * the `premium`/`creator`/`has_username`/`bot_participant` constraints.
 * Null means the server did not prove the fact either way.
 */
data class RequestPeerTargetFlags(
    val peerId: PeerId,
    val premium: Boolean? = null,
    val creator: Boolean? = null,
    val hasUsername: Boolean? = null,
    val botParticipant: Boolean? = null,
)
