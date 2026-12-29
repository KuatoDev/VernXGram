package id.vern.zetagram.network.bridge.message

import id.vern.zetagram.core.models.ScheduledMessage
import uniffi.monogram_mtproto.ScheduledMessageDto

internal fun ScheduledMessageDto.toModel(): ScheduledMessage =
    ScheduledMessage(message.toModel(), hasUnsupportedContent)
