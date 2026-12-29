package id.vern.zetagram.core.models

/**
 * Server archive behaviour (`account.getGlobalPrivacySettings` /
 * `account.setGlobalPrivacySettings`). The remaining global privacy fields are
 * preserved by the native layer when these three change.
 */
data class ArchiveSettings(
    val keepArchivedUnmuted: Boolean = false,
    val keepArchivedFolders: Boolean = false,
    val archiveAndMuteNewNoncontactPeers: Boolean = false,
)
