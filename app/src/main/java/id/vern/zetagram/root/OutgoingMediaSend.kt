package id.vern.zetagram.root

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.database.StoredPayloadException
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.database.entity.OutgoingMediaSend
import id.vern.zetagram.core.database.entity.OutgoingSendPhase
import id.vern.zetagram.core.models.LinkTrackingCleaner
import id.vern.zetagram.core.models.MessageSendOptions
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.StyledText
import id.vern.zetagram.core.models.TextEntities
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.network.bridge.message.MessageOps
import id.vern.zetagram.network.bridge.secret.SecretOps

private val supportedCaptionEntities = setOf(
    "bold",
    "heading",
    "italic",
    "underline",
    "strike",
    "code",
    "pre",
    "spoiler",
    "blockquote",
    "url",
    "mention",
    "hashtag",
    "bot_command",
    "email",
    "phone",
    "cashtag",
    "bank_card",
    "text_url",
    "custom_emoji",
    "mention_name"
)

internal suspend fun sendRetainedMedia(
    cache: OfflineWarmup, client: MessageOps, row: OutgoingMediaSend,
    removeLinkTracking: Boolean = AppearanceSettings.state.value.removeLinkTracking,
    secretClient: SecretOps? = null,
): Outcome<Unit> {
    val epoch = cache.outgoingAccountEpoch()
    val prepared = prepareOutgoing {
        row.copy(batch = row.batch.copy(phase = OutgoingSendPhase.READY)).requireValid()
        check(cache.outgoingAccountIsCurrent(epoch))
        val files = checkNotNull(cache.outgoingMediaFiles)
        row.items.sortedBy { it.position }.map { item ->
            val message = item.message
            val entities = TextEntities.parse(message.entitiesJson)
            if (!message.entitiesJson.isNullOrBlank() && message.entitiesJson != "[]" &&
                TextEntities.serialize(entities) != message.entitiesJson
            ) throw StoredPayloadException()
            if (entities.any {
                    it.kind !in supportedCaptionEntities || it.offset < 0 || it.length <= 0 ||
                            it.offset.toLong() + it.length > message.text.orEmpty().length
                }) throw StoredPayloadException()
            // Cleaning follows the toggle at dispatch, not at enqueue, so a
            // caption stored with it off is cleaned on retry once it is on.
            val caption = LinkTrackingCleaner.cleanIfEnabled(
                StyledText(message.text.orEmpty(), entities), removeLinkTracking
            )
            val entitiesJson = if (caption.text == message.text.orEmpty() &&
                caption.entities == entities
            ) {
                message.entitiesJson
            } else {
                TextEntities.serialize(caption.entities)
            }
            UploadItem(
                path = files.verifiedFile(item.source).absolutePath,
                kind = message.mediaKind ?: throw StoredPayloadException(),
                mimeType = item.mimeType,
                fileName = message.fileName.orEmpty(),
                caption = caption.text,
                duration = message.mediaDuration ?: 0,
                width = message.mediaWidth ?: 0,
                height = message.mediaHeight ?: 0,
                randomId = item.randomId,
                captionEntities = caption.entities
            ) to entitiesJson
        }
    }
    val items = prepared.map { it.first }
    prepareOutgoing { check(cache.outgoingAccountIsCurrent(epoch)) }
    val first = row.items.minBy { it.position }.message
    val options = MessageSendOptions(
        silent = row.batch.silent,
        scheduleDate = row.batch.scheduleDate,
        mediaSpoiler = row.batch.mediaSpoiler,
        mediaTtlSeconds = row.batch.mediaTtlSeconds,
        sendAsId = row.batch.sendAsId?.let { PeerId(it) },
    )
    if (options.hasSecretMedia && secretClient == null) {
        return Outcome.Err("secret media send unavailable")
    }
    return if (row.batch.album) {
        val result = if (options.mediaSpoiler) {
            secretClient!!.sendUploadedAlbumSpoiler(
                PeerId(row.batch.chatId),
                items,
                options,
                replyToMsgId = first.replyToMsgId ?: 0,
                topMsgId = first.replyToTopId ?: 0
            )
        } else {
            client.sendUploadedAlbumWithOptions(
                PeerId(row.batch.chatId),
                items,
                options,
                replyToMsgId = first.replyToMsgId ?: 0,
                topMsgId = first.replyToTopId ?: 0
            )
        }
        when (result) {
            is Outcome.Ok -> Outcome.Ok(Unit)
            is Outcome.Err -> result
        }
    } else {
        val result = if (options.hasSecretMedia) {
            secretClient!!.sendUploadedMediaSecret(
                PeerId(row.batch.chatId),
                items.single(),
                options,
                replyToMsgId = first.replyToMsgId ?: 0,
                topMsgId = first.replyToTopId ?: 0,
                entitiesJson = prepared.single().second
            )
        } else {
            client.sendUploadedMediaWithOptions(
                PeerId(row.batch.chatId),
                items.single(),
                options,
                replyToMsgId = first.replyToMsgId ?: 0,
                topMsgId = first.replyToTopId ?: 0,
                entitiesJson = prepared.single().second
            )
        }
        when (result) {
            is Outcome.Ok -> Outcome.Ok(Unit)
            is Outcome.Err -> result
        }
    }
}
