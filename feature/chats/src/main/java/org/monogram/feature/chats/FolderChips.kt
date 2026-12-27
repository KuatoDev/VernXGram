package org.monogram.feature.chats

import org.monogram.core.models.ARCHIVE_FOLDER_ID
import org.monogram.core.models.Chat
import org.monogram.core.models.Folder
import org.monogram.core.models.PeerId
import org.monogram.core.models.contains
import org.monogram.core.models.isMigratedServicePlaceholder
import org.monogram.core.ui.FolderIcon
import org.monogram.core.ui.components.FolderChipItem

/**
 * Folder filter chips follow [folders] order. `id == 0` (`dialogFilterDefault`) is All chats;
 * if that placeholder is missing, All chats stays first. Badges count unread chats (never totals)
 * and stay off for the all-chats chip and for unread-only filters, whose label already says what
 * they are. [folderIcons] carries each custom folder's locally chosen icon by folder id;
 * folders without one keep the default.
 */
fun folderChipItems(
    chats: List<Chat>,
    folders: List<Folder>,
    allChatsLabel: String,
    showMutedCounter: Boolean,
    showAllChats: Boolean = true,
    folderIcons: Map<Int, FolderIcon> = emptyMap(),
): List<FolderChipItem> =
    folderChipItems(
        FolderBadgeCounter().update(chats, folders),
        folders,
        allChatsLabel,
        showMutedCounter,
        showAllChats,
        folderIcons,
    )

internal fun folderChipItems(
    badges: Map<Int, FolderUnreadBadge>,
    folders: List<Folder>,
    allChatsLabel: String,
    showMutedCounter: Boolean,
    showAllChats: Boolean,
    folderIcons: Map<Int, FolderIcon> = emptyMap(),
): List<FolderChipItem> {
    val all = FolderChipItem(id = null, label = allChatsLabel, isAll = true)

    fun chip(folder: Folder): FolderChipItem {
        val badge = badges[folder.id]
        return FolderChipItem(
            id = folder.id,
            label = folder.title,
            unread = badge?.unmuted ?: 0,
            mutedUnread = if (showMutedCounter) badge?.muted ?: 0 else 0,
            isUnreadFilter = folder.excludeRead,
            icon = folderIcons[folder.id] ?: FolderIcon.Forum,
        )
    }

    val chips =
        folders.mapNotNull { folder ->
            when (folder.id) {
                ARCHIVE_FOLDER_ID -> null
                0 -> if (showAllChats) all else null
                else -> chip(folder)
            }
        }
    return when {
        // Without any folder tab there is nothing to long-press for the
        // folder/archive menu, so the All chats tab stays even when the
        // account hides it next to custom folders.
        chips.isEmpty() -> listOf(all)
        !showAllChats -> chips
        chips.any { it.isAll } -> chips
        else -> listOf(all) + chips
    }
}

internal class FolderBadgeCounter {
    private var unreadChats = emptyMap<PeerId, Chat>()
    private var badges = emptyMap<Folder, FolderUnreadBadge>()

    fun update(
        chats: List<Chat>,
        folders: List<Folder>,
    ): Map<Int, FolderUnreadBadge> {
        val customFolders = chatListTabFolders(folders).map { folder ->
            folder.copy(
                chatIds = folder.chatIds.toList(),
                pinnedChatIds = folder.pinnedChatIds.toList(),
                excludeChatIds = folder.excludeChatIds.toList(),
            )
        }
        if (customFolders.isEmpty()) {
            unreadChats = emptyMap()
            badges = emptyMap()
            return emptyMap()
        }
        val nextChats = buildMap {
            for (chat in chats) {
                if (!chat.left && !chat.isMigratedServicePlaceholder() &&
                    (chat.unreadCount > 0 || chat.unreadMark || chat.unreadMentionsCount > 0 || chat.unreadReactionsCount > 0)
                ) {
                    put(chat.id, chat)
                }
            }
        }
        val added = nextChats.values.filter { unreadChats[it.id] != it }
        val removed = unreadChats.values.filter { nextChats[it.id] != it }
        badges =
            customFolders.associateWith { folder ->
                val previous = badges[folder]
                if (previous == null) {
                    count(folder, nextChats.values)
                } else if (added.isEmpty() && removed.isEmpty()) {
                    previous
                } else {
                    val increments = count(folder, added)
                    val decrements = count(folder, removed)
                    FolderUnreadBadge(
                        unmuted = previous.unmuted + increments.unmuted - decrements.unmuted,
                        muted = previous.muted + increments.muted - decrements.muted,
                    )
                }
            }
        unreadChats = nextChats
        return badges.mapKeys { it.key.id }
    }

    private fun count(
        folder: Folder,
        chats: Collection<Chat>,
    ): FolderUnreadBadge {
        var unmuted = 0
        var muted = 0
        for (chat in chats) {
            if (!folder.allowsInternalChat(chat) || !folder.contains(chat)) continue
            if (chat.muted && chat.unreadMentionsCount <= 0 && chat.unreadReactionsCount <= 0) muted++ else unmuted++
        }
        return FolderUnreadBadge(unmuted, muted)
    }
}

/**
 * The folder tab row always shows while a tab exists: long-pressing a tab
 * opens the folder list with Archived Chats, which must stay reachable with
 * no custom folders and with the archive row hidden.
 */
fun showsFolderChipRow(items: List<FolderChipItem>): Boolean = items.isNotEmpty()

/**
 * More than four folder tabs (every chip shown as a tab, All chats included) collapse the
 * bottom bar into one compact pill that opens a folder picker panel; four or fewer keep the
 * floating tab bar.
 */
fun usesCompactFolderPill(items: List<FolderChipItem>): Boolean = items.size > 4
