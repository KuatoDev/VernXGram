package id.vern.zetagram.core.models

/** One `messageActionPhoneCall` service message from the server call log. */
data class CallHistoryEntry(
    val messageId: Int,
    val peerId: PeerId,
    /** Display name from the search response's user list; blank when absent. */
    val peerTitle: String,
    /** Unix seconds. */
    val date: Int,
    val outgoing: Boolean,
    val video: Boolean,
    val callId: Long,
    /** `missed` | `disconnect` | `hangup` | `busy`, blank when the server sent none. */
    val discardReason: String,
    val durationSeconds: Int?,
) {
    /** Incoming call that never connected. */
    val missed: Boolean
        get() = !outgoing && discardReason == "missed"
}

data class CallHistoryPage(
    val entries: List<CallHistoryEntry>,
    /** Server-side total for the filter; -1 when the response carried no count. */
    val totalCount: Int,
)
