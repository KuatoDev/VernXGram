package id.vern.xgram.network.bridge.message

import id.vern.xgram.core.models.ScheduledMessage
import uniffi.monogram_mtproto.ScheduledMessageDto

internal fun ScheduledMessageDto.toModel(): ScheduledMessage =
    ScheduledMessage(message.toModel(), hasUnsupportedContent)
