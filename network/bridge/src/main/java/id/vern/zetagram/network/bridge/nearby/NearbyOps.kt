package id.vern.zetagram.network.bridge.nearby

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.NearbyResult
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SponsoredMessages
import id.vern.zetagram.core.models.SponsoredReportResult

interface NearbyOps {
    /**
     * Stable key for the account session behind this client: the same
     * account keeps it across client instances and chats, another
     * account never shares it. Empty when no account identity is bound
     * to the client yet (stubs, pending authorization); sponsored
     * ads-hidden then never applies. Never derived from the session
     * path, which another account can later reuse.
     */
    val accountSessionKey: String
        get() = ""

    /**
     * People Nearby (`contacts.getLocated`) for a real device location.
     * [selfExpiresSeconds] `null` only reads; a value also publishes this
     * account at the location for that many seconds, `0` stops publishing.
     */
    suspend fun getNearbyPeers(
        latitude: Double,
        longitude: Double,
        accuracyRadiusMeters: Int? = null,
        selfExpiresSeconds: Int? = null,
    ): Outcome<NearbyResult> = Outcome.Err("people nearby unavailable")

    /**
     * Sponsored messages for a channel (`messages.getSponsoredMessages`).
     * The server serves them only for eligible public channels; every other
     * peer gets an empty page.
     */
    suspend fun getSponsoredMessages(peerId: PeerId): Outcome<SponsoredMessages> =
        Outcome.Err("sponsored messages unavailable")

    /** Reports a sponsored message as viewed (`messages.viewSponsoredMessage`). */
    suspend fun viewSponsoredMessage(randomId: ByteArray): Outcome<Boolean> =
        Outcome.Err("sponsored messages unavailable")

    /**
     * Reports a sponsored message as clicked
     * (`messages.clickSponsoredMessage`); [media] marks a click on the
     * photo/video itself, [fullscreen] a click in fullscreen video.
     */
    suspend fun clickSponsoredMessage(
        randomId: ByteArray,
        media: Boolean = false,
        fullscreen: Boolean = false,
    ): Outcome<Boolean> = Outcome.Err("sponsored messages unavailable")

    /**
     * Reports a sponsored message (`messages.reportSponsoredMessage`). Call
     * first with an empty [option] to get the report reasons, then again
     * with the chosen option's bytes.
     */
    suspend fun reportSponsoredMessage(
        randomId: ByteArray,
        option: ByteArray,
    ): Outcome<SponsoredReportResult> = Outcome.Err("sponsored messages unavailable")
}
