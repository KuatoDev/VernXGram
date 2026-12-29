package id.vern.zetagram.core.ui.media

/**
 * Self-destruct countdown deadlines shared by the message bubble and
 * the media viewer, keyed by `chatId:messageId`. A deadline starts
 * only when the media is actually opened or revealed; scrolling it
 * into view or returning to it never starts or resets the countdown.
 */
class MediaTtlCountdown(
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val deadlines = mutableMapOf<String, Long>()

    /** Start the countdown if not started; the first deadline wins. */
    @Synchronized
    fun start(key: String, ttlSeconds: Int?) {
        if (ttlSeconds == null || ttlSeconds == Int.MAX_VALUE || ttlSeconds <= 0) return
        if (key !in deadlines) {
            deadlines[key] = nowMillis() + ttlSeconds * 1_000L
        }
    }

    /** Remaining seconds, or null while the countdown has not started. */
    @Synchronized
    fun remainingSeconds(key: String): Int? {
        val deadline = deadlines[key] ?: return null
        val remaining = deadline - nowMillis()
        if (remaining <= 0) return 0
        return ((remaining + 999) / 1_000).toInt()
    }

    @Synchronized
    fun isExpired(key: String): Boolean {
        val deadline = deadlines[key] ?: return false
        return nowMillis() >= deadline
    }
}

object MediaTtlCountdowns {
    val shared = MediaTtlCountdown()
}
