package id.vern.xgram.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import id.vern.xgram.core.database.dao.ChatDao
import id.vern.xgram.core.database.dao.FolderDao
import id.vern.xgram.core.database.dao.MessageDao
import id.vern.xgram.core.database.dao.MessageHoleDao
import id.vern.xgram.core.database.dao.MessageTombstoneDao
import id.vern.xgram.core.database.dao.MetaDao
import id.vern.xgram.core.database.dao.OutgoingMediaSendDao
import id.vern.xgram.core.database.dao.OutgoingTextSendDao
import id.vern.xgram.core.database.dao.PeerDao
import id.vern.xgram.core.database.dao.ProfileCommonDao
import id.vern.xgram.core.database.dao.ProfileMediaDao
import id.vern.xgram.core.database.dao.ProfileMembersDao
import id.vern.xgram.core.database.dao.ProfileTabsDao
import id.vern.xgram.core.database.dao.ScheduledMessageDao
import id.vern.xgram.core.database.dao.SponsorDao
import id.vern.xgram.core.database.dao.UpdateCursorDao
import id.vern.xgram.core.database.entity.ChatEntity
import id.vern.xgram.core.database.entity.FolderEntity
import id.vern.xgram.core.database.entity.MessageEntity
import id.vern.xgram.core.database.entity.MessageHoleEntity
import id.vern.xgram.core.database.entity.MessageTombstoneEntity
import id.vern.xgram.core.database.entity.MetaEntity
import id.vern.xgram.core.database.entity.OutgoingMediaBatchEntity
import id.vern.xgram.core.database.entity.OutgoingMediaItemEntity
import id.vern.xgram.core.database.entity.OutgoingTextSendEntity
import id.vern.xgram.core.database.entity.PeerEntity
import id.vern.xgram.core.database.entity.ProfileCommonEntity
import id.vern.xgram.core.database.entity.ProfileMediaEntity
import id.vern.xgram.core.database.entity.ProfileMemberEntity
import id.vern.xgram.core.database.entity.ProfileTabsEntity
import id.vern.xgram.core.database.entity.ScheduledMessageEntity
import id.vern.xgram.core.database.entity.ScheduledQueueRevisionEntity
import id.vern.xgram.core.database.entity.SponsorEntity
import id.vern.xgram.core.database.entity.UpdateBatchReceiptEntity
import id.vern.xgram.core.database.entity.UpdateCursorEntity

@Database(
    entities = [
        MetaEntity::class,
        ChatEntity::class,
        FolderEntity::class,
        OutgoingMediaBatchEntity::class,
        OutgoingMediaItemEntity::class,
        OutgoingTextSendEntity::class,
        ScheduledMessageEntity::class,
        ScheduledQueueRevisionEntity::class,
        MessageEntity::class,
        MessageTombstoneEntity::class,
        MessageHoleEntity::class,
        UpdateCursorEntity::class,
        UpdateBatchReceiptEntity::class,
        PeerEntity::class,
        ProfileTabsEntity::class,
        ProfileMemberEntity::class,
        ProfileMediaEntity::class,
        ProfileCommonEntity::class,
        SponsorEntity::class,
    ],
    version = DatabaseProvider.SCHEMA_VERSION,
    exportSchema = true,
)
abstract class MonogramDatabase : RoomDatabase() {
    abstract fun metaDao(): MetaDao

    abstract fun chatDao(): ChatDao

    abstract fun folderDao(): FolderDao

    abstract fun outgoingMediaSendDao(): OutgoingMediaSendDao

    abstract fun outgoingTextSendDao(): OutgoingTextSendDao

    abstract fun scheduledMessageDao(): ScheduledMessageDao

    abstract fun messageDao(): MessageDao

    abstract fun messageTombstoneDao(): MessageTombstoneDao

    abstract fun messageHoleDao(): MessageHoleDao

    abstract fun updateCursorDao(): UpdateCursorDao

    abstract fun peerDao(): PeerDao

    abstract fun profileTabsDao(): ProfileTabsDao

    abstract fun profileMembersDao(): ProfileMembersDao

    abstract fun profileMediaDao(): ProfileMediaDao

    abstract fun profileCommonDao(): ProfileCommonDao

    abstract fun sponsorDao(): SponsorDao
}
