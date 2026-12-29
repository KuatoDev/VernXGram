package id.vern.zetagram.network.bridge.nearby

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.NearbyPeer
import id.vern.zetagram.core.models.NearbyResult
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SponsoredMessage
import id.vern.zetagram.core.models.SponsoredMessages
import id.vern.zetagram.core.models.SponsoredReportOption
import id.vern.zetagram.core.models.SponsoredReportResult
import id.vern.zetagram.network.bridge.session.SessionCore

internal class NearbyApi(
    private val core: SessionCore,
) : NearbyOps {
    override val accountSessionKey: String
        get() = core.providerAccountId?.let { "account:$it" }.orEmpty()

    override suspend fun getNearbyPeers(
        latitude: Double,
        longitude: Double,
        accuracyRadiusMeters: Int?,
        selfExpiresSeconds: Int?,
    ): Outcome<NearbyResult> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getNearbyPeers failed") { handle ->
            val dto = core.native.getNearbyPeers(
                handle,
                latitude,
                longitude,
                accuracyRadiusMeters,
                selfExpiresSeconds,
            )
            NearbyResult(
                peers = dto.peers.map { peer ->
                    NearbyPeer(
                        id = PeerId(peer.peerId),
                        title = peer.title,
                        username = peer.username,
                        usernames = peer.usernames,
                        kind = peer.kind,
                        distanceMeters = peer.distanceM,
                        membersCount = peer.membersCount,
                        expires = peer.expires,
                    )
                },
                selfExpires = dto.selfExpires,
                failures = dto.failures,
            )
        }
    }

    override suspend fun getSponsoredMessages(peerId: PeerId): Outcome<SponsoredMessages> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("getSponsoredMessages failed") { handle ->
            val dto = core.native.getSponsoredMessages(handle, peerId.value)
            SponsoredMessages(
                postsBetween = dto.postsBetween,
                startDelay = dto.startDelay,
                betweenDelay = dto.betweenDelay,
                messages = dto.messages.map { message ->
                    SponsoredMessage(
                        randomId = message.randomId,
                        url = message.url,
                        title = message.title,
                        message = message.message,
                        buttonText = message.buttonText,
                        sponsorInfo = message.sponsorInfo,
                        additionalInfo = message.additionalInfo,
                        recommended = message.recommended,
                        canReport = message.canReport,
                        minDisplayDurationSeconds = message.minDisplayDuration,
                        maxDisplayDurationSeconds = message.maxDisplayDuration,
                        entitiesJson = message.entitiesJson,
                        photoId = message.photoId,
                        photoThumb = message.photoThumb,
                        mediaKind = message.mediaKind,
                        mediaThumb = message.mediaThumb,
                        photoKey = message.photoKey,
                        mediaKey = message.mediaKey,
                        mediaFileName = message.mediaFileName,
                        mediaMimeType = message.mediaMimeType,
                        colorId = message.colorId,
                        accentColor = message.accentColor,
                        accentDarkColor = message.accentDarkColor,
                        accentColors = message.accentColors,
                        accentDarkColors = message.accentDarkColors,
                        backgroundEmojiId = message.backgroundEmojiId,
                        colorError = message.colorError,
                        photoPresent = message.photoPresent,
                        mediaPresent = message.mediaPresent,
                        mediaSpoiler = message.mediaSpoiler,
                        mediaVideoNosound = message.mediaVideoNosound,
                        webpageTitle = message.webpageTitle,
                        webpageDescription = message.webpageDescription,
                        webpageUrl = message.webpageUrl,
                        webpageDisplayUrl = message.webpageDisplayUrl,
                        webpageSiteName = message.webpageSiteName,
                        webpageAuthor = message.webpageAuthor,
                        webpageType = message.webpageType,
                        webpageEmbedUrl = message.webpageEmbedUrl,
                        webpageEmbedType = message.webpageEmbedType,
                        webpageEmbedWidth = message.webpageEmbedWidth,
                        webpageEmbedHeight = message.webpageEmbedHeight,
                        webpageDuration = message.webpageDuration,
                        webpagePhotoPresent = message.webpagePhotoPresent,
                        webpagePhotoKey = message.webpagePhotoKey,
                        webpagePhotoThumb = message.webpagePhotoThumb,
                        unsupported = message.unsupported,
                    )
                },
            )
        }
    }

    override suspend fun viewSponsoredMessage(randomId: ByteArray): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("viewSponsoredMessage failed") { handle ->
            core.native.viewSponsoredMessage(handle, randomId)
        }
    }

    override suspend fun clickSponsoredMessage(
        randomId: ByteArray,
        media: Boolean,
        fullscreen: Boolean,
    ): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("clickSponsoredMessage failed") { handle ->
            core.native.clickSponsoredMessage(handle, randomId, media, fullscreen)
        }
    }

    override suspend fun reportSponsoredMessage(
        randomId: ByteArray,
        option: ByteArray,
    ): Outcome<SponsoredReportResult> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcBackground("reportSponsoredMessage failed") { handle ->
            val dto = core.native.reportSponsoredMessage(handle, randomId, option)
            SponsoredReportResult(
                kind = dto.kind,
                title = dto.title,
                options = dto.options.map { reportOption ->
                    SponsoredReportOption(
                        text = reportOption.text,
                        option = reportOption.option,
                    )
                },
            )
        }
    }
}
