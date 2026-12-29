package id.vern.zetagram.network.bridge.notify

import id.vern.zetagram.core.models.NotifyException
import id.vern.zetagram.core.models.NotifySettings
import id.vern.zetagram.core.models.PeerId
import uniffi.monogram_mtproto.NotifyExceptionDto
import uniffi.monogram_mtproto.NotifySettingsDto

internal fun NotifySettingsDto.toModel(): NotifySettings = NotifySettings(
    showPreviews = showPreviews ?: true,
    previewInherited = showPreviews == null,
    silent = silent,
    muteUntil = muteUntil,
    storiesMuted = storiesMuted,
    storiesHideSender = storiesHideSender,
    sound = sound.ifBlank { "default" },
)

internal fun NotifyExceptionDto.toModel(): NotifyException = NotifyException(
    peerKind = peerKind,
    chatId = PeerId(chatId),
    topicId = topicId,
    settings = NotifySettings(
        showPreviews = showPreviews ?: true,
        previewInherited = showPreviews == null,
        silent = silent,
        muteUntil = muteUntil,
        storiesMuted = storiesMuted,
        storiesHideSender = storiesHideSender,
        sound = sound.ifBlank { "default" },
    ),
)
