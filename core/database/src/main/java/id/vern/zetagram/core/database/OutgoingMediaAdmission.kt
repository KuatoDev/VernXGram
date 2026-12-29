package id.vern.zetagram.core.database

import id.vern.zetagram.core.database.entity.MessageEntity
import id.vern.zetagram.core.database.entity.OutgoingMediaSend

data class OutgoingMediaUpload(val path: String, val mimeType: String, val message: MessageEntity)
data class OutgoingMediaAdmission(val send: OutgoingMediaSend, val draftConsumed: Boolean)
