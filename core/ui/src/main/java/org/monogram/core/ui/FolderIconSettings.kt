package org.monogram.core.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Interests
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shop
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Icons a chat folder can carry, picked locally per folder. There is no icon pack in the
 * app; these are Material icons from the extended set the app already depends on, limited
 * to icons the app already draws elsewhere. [Forum] is the default every folder starts
 * with. This is a local display choice only: nothing is sent to the server for it, and it
 * is not the removed server folder emoji.
 */
enum class FolderIcon {
    Forum,
    Chat,
    ChatBubble,
    Groups,
    Person,
    Contacts,
    Favorite,
    Bookmark,
    PushPin,
    Campaign,
    SmartToy,
    Emoji,
    Interests,
    Sparkles,
    Palette,
    Music,
    Photos,
    Video,
    Mic,
    Poll,
    Tag,
    Folder,
    Notifications,
    Schedule,
    Place,
    Public,
    Language,
    Code,
    Science,
    Casino,
    Checklist,
    Article,
    Link,
    Lock,
    Chart,
    Quiz,
    Shop,
    Map,
    Premium,
    Email,
    Gif,
    ;

    val imageVector: ImageVector
        get() = when (this) {
            Forum -> Icons.Outlined.Forum
            Chat -> Icons.AutoMirrored.Outlined.Chat
            ChatBubble -> Icons.Outlined.ChatBubbleOutline
            Groups -> Icons.Outlined.Groups
            Person -> Icons.Outlined.Person
            Contacts -> Icons.Outlined.Contacts
            Favorite -> Icons.Outlined.Favorite
            Bookmark -> Icons.Outlined.Bookmark
            PushPin -> Icons.Outlined.PushPin
            Campaign -> Icons.Outlined.Campaign
            SmartToy -> Icons.Outlined.SmartToy
            Emoji -> Icons.Outlined.EmojiEmotions
            Interests -> Icons.Outlined.Interests
            Sparkles -> Icons.Outlined.AutoAwesome
            Palette -> Icons.Outlined.Palette
            Music -> Icons.Outlined.MusicNote
            Photos -> Icons.Outlined.PhotoLibrary
            Video -> Icons.Outlined.Videocam
            Mic -> Icons.Outlined.Mic
            Poll -> Icons.Outlined.Poll
            Tag -> Icons.Outlined.Tag
            Folder -> Icons.Outlined.Folder
            Notifications -> Icons.Outlined.Notifications
            Schedule -> Icons.Outlined.Schedule
            Place -> Icons.Outlined.Place
            Public -> Icons.Outlined.Public
            Language -> Icons.Outlined.Language
            Code -> Icons.Outlined.Code
            Science -> Icons.Outlined.Science
            Casino -> Icons.Outlined.Casino
            Checklist -> Icons.Outlined.Checklist
            Article -> Icons.AutoMirrored.Outlined.Article
            Link -> Icons.Outlined.Link
            Lock -> Icons.Outlined.Lock
            Chart -> Icons.Outlined.BarChart
            Quiz -> Icons.Outlined.Quiz
            Shop -> Icons.Outlined.Shop
            Map -> Icons.Outlined.Map
            Premium -> Icons.Outlined.WorkspacePremium
            Email -> Icons.Outlined.AlternateEmail
            Gif -> Icons.Outlined.GifBox
        }
}

/** Preference key for one folder of one account; folder ids repeat across accounts. */
internal fun folderIconKey(accountId: Long, folderId: Int): String = "$accountId:$folderId"

/**
 * The stored icons of [accountId] out of raw preference entries. Entries of other
 * accounts, unknown icon names, and non-custom folder ids (`0` is All chats, `-1` the
 * archive) never resolve to an icon, so those folders keep the default.
 */
internal fun parseFolderIcons(entries: Map<String, *>, accountId: Long): Map<Int, FolderIcon> =
    buildMap {
        val prefix = "$accountId:"
        for ((key, value) in entries) {
            if (!key.startsWith(prefix)) continue
            val folderId = key.removePrefix(prefix).toIntOrNull() ?: continue
            if (folderId <= 0) continue
            val icon = FolderIcon.entries.firstOrNull { it.name == value } ?: continue
            put(folderId, icon)
        }
    }

/**
 * Per-folder icon chosen by the user on this device, stored per account because folder
 * ids are only unique inside one account. Only custom folders (id above zero) can carry
 * one; All chats and the archive keep their fixed icons.
 */
object FolderIconSettings {
    private var preferences: SharedPreferences? = null
    private val mutableRevision = MutableStateFlow(0)

    /** Bumped on every change so the folder tabs re-read [iconsFor]. */
    val revision: StateFlow<Int> = mutableRevision.asStateFlow()

    fun install(context: Context) {
        if (preferences == null) {
            preferences = context.applicationContext
                .getSharedPreferences("folder_icons", Context.MODE_PRIVATE)
            mutableRevision.update { it + 1 }
        }
    }

    fun iconsFor(accountId: Long): Map<Int, FolderIcon> =
        preferences?.let { parseFolderIcons(it.all, accountId) } ?: emptyMap()

    fun iconFor(accountId: Long, folderId: Int): FolderIcon =
        if (folderId <= 0) {
            FolderIcon.Forum
        } else {
            FolderIcon.entries.firstOrNull {
                it.name == preferences?.getString(folderIconKey(accountId, folderId), null)
            } ?: FolderIcon.Forum
        }

    fun setIcon(accountId: Long, folderId: Int, icon: FolderIcon) {
        if (folderId <= 0 || iconFor(accountId, folderId) == icon) return
        val editor = preferences?.edit() ?: return
        // The default is stored as no entry, so a folder reset to it stays default
        // even if the default icon ever changes.
        if (icon == FolderIcon.Forum) {
            editor.remove(folderIconKey(accountId, folderId))
        } else {
            editor.putString(folderIconKey(accountId, folderId), icon.name)
        }
        editor.apply()
        mutableRevision.update { it + 1 }
    }
}
