package id.vern.xgram.core.database

import id.vern.xgram.core.database.entity.MessageEntity
import id.vern.xgram.core.database.entity.OutgoingMediaSend

data class OutgoingMediaUpload(val path: String, val mimeType: String, val message: MessageEntity)
data class OutgoingMediaAdmission(val send: OutgoingMediaSend, val draftConsumed: Boolean)
