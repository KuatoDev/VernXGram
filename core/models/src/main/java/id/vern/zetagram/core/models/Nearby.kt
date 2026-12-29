package id.vern.zetagram.core.models

/** One nearby user or geo group from `contacts.getLocated`. */
data class NearbyPeer(
    val id: PeerId,
    val title: String,
    val username: String? = null,
    /** Active entries from the `usernames` vector, in server order. */
    val usernames: List<String> = emptyList(),
    /** `user`, `group`, or `channel`. */
    val kind: String,
    /** Server-reported distance in metres. */
    val distanceMeters: Int,
    val membersCount: Int? = null,
    /** Unix time until which the peer stays discoverable. */
    val expires: Int = 0,
) {
    val isGroup: Boolean get() = kind == "group"
    val isChannel: Boolean get() = kind == "channel"
}

/**
 * `contacts.getLocated` result. [selfExpires] is the unix time until which
 * this account stays discoverable nearby, when the server reported one.
 */
data class NearbyResult(
    val peers: List<NearbyPeer> = emptyList(),
    val selfExpires: Int? = null,
    /** Named parts sent by the server that could not be shown as-is. */
    val failures: List<String> = emptyList(),
)

/** One sponsored message served for a public channel. */
data class SponsoredMessage(
    /** Opaque id echoed back to view/click reporting. */
    val randomId: ByteArray,
    val url: String,
    val title: String,
    val message: String,
    val buttonText: String,
    val sponsorInfo: String? = null,
    val additionalInfo: String? = null,
    val recommended: Boolean = false,
    val canReport: Boolean = false,
    val minDisplayDurationSeconds: Int? = null,
    val maxDisplayDurationSeconds: Int? = null,
    /** `entities` in the same JSON shape as message entities. */
    val entitiesJson: String? = null,
    /** `photo.id` when the sponsored message carries a photo. */
    val photoId: Long? = null,
    /** Inline JPEG bytes from the photo's stripped/cached size, when sent. */
    val photoThumb: ByteArray? = null,
    /** `media` kind: `photo`, `video`, `document`, or the TL variant name. */
    val mediaKind: String? = null,
    /** Inline JPEG bytes from the media's stripped/cached thumb, when sent. */
    val mediaThumb: ByteArray? = null,
    /**
     * Media-index key of the sponsored photo for the existing
     * download-message-media path with the channel peer id.
     */
    val photoKey: Int? = null,
    /** Media-index key of the sponsored media, same download path. */
    val mediaKey: Int? = null,
    /** Original document file name, when the server sent one. */
    val mediaFileName: String? = null,
    /** Original media MIME type, when the server sent one. */
    val mediaMimeType: String? = null,
    /** `color` PeerColor id, when the server sent a plain peer color. */
    val colorId: Int? = null,
    /** Resolved accent RGB, when color resolution succeeded. */
    val accentColor: Int? = null,
    val accentDarkColor: Int? = null,
    /** Full gradient color set when the peer color carries one. */
    val accentColors: List<Int> = emptyList(),
    val accentDarkColors: List<Int> = emptyList(),
    val backgroundEmojiId: Long? = null,
    /** Named failure resolving `color`, when it could not be used. */
    val colorError: String? = null,
    /** The `photo` field was present, including `photoEmpty`. */
    val photoPresent: Boolean = false,
    /** The `media` field was present, including empty variants. */
    val mediaPresent: Boolean = false,
    val mediaSpoiler: Boolean = false,
    val mediaVideoNosound: Boolean = false,
    val webpageTitle: String? = null,
    val webpageDescription: String? = null,
    val webpageUrl: String? = null,
    val webpageDisplayUrl: String? = null,
    val webpageSiteName: String? = null,
    val webpageAuthor: String? = null,
    val webpageType: String? = null,
    val webpageEmbedUrl: String? = null,
    val webpageEmbedType: String? = null,
    val webpageEmbedWidth: Int? = null,
    val webpageEmbedHeight: Int? = null,
    val webpageDuration: Int? = null,
    /** Webpage cover photo present alongside a webpage document. */
    val webpagePhotoPresent: Boolean = false,
    val webpagePhotoKey: Int? = null,
    val webpagePhotoThumb: ByteArray? = null,
    /** Named media parts present but not renderable here. */
    val unsupported: List<String> = emptyList(),
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is SponsoredMessage && randomId.contentEquals(other.randomId))

    override fun hashCode(): Int = randomId.contentHashCode()
}

/** One report reason from `messages.reportSponsoredMessage`. */
data class SponsoredReportOption(
    val text: String,
    val option: ByteArray,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is SponsoredReportOption && text == other.text &&
            option.contentEquals(other.option))

    override fun hashCode(): Int = 31 * text.hashCode() + option.contentHashCode()
}

/** `channels.SponsoredMessageReportResult` from a sponsored report. */
data class SponsoredReportResult(
    /** `choose_option`, `ads_hidden`, or `reported`. */
    val kind: String,
    val title: String? = null,
    val options: List<SponsoredReportOption> = emptyList(),
)

/** Sponsored messages for one channel, with the server's display cadence. */
data class SponsoredMessages(
    val postsBetween: Int? = null,
    val startDelay: Int? = null,
    val betweenDelay: Int? = null,
    val messages: List<SponsoredMessage> = emptyList(),
)
