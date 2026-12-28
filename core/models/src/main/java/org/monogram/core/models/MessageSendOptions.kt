package org.monogram.core.models

data class MessageSendOptions(
    val silent: Boolean = false,
    val scheduleDate: Int? = null,
    val noWebpage: Boolean = false,
    /** Photo/video media only: send behind a spoiler blur. */
    val mediaSpoiler: Boolean = false,
    /**
     * Photo/video media only, single item, private chats: self-destruct
     * timer in seconds after the media is opened. [Int.MAX_VALUE] is
     * view-once.
     */
    val mediaTtlSeconds: Int? = null,
) {
    val hasSecretMedia: Boolean get() = mediaSpoiler || mediaTtlSeconds != null
}

sealed interface OutgoingMessageResult {
    data class Sent(val message: Message) : OutgoingMessageResult
    data class Scheduled(val message: ScheduledMessage) : OutgoingMessageResult
}
