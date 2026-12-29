package id.vern.zetagram.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import id.vern.zetagram.AccountRecord
import id.vern.zetagram.AccountRegistry
import id.vern.zetagram.R
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.home.ChatHomeShortcut
import id.vern.zetagram.core.common.home.HomeShortcutChat
import id.vern.zetagram.core.database.DatabaseProvider
import id.vern.zetagram.core.database.entity.ChatEntity
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.components.formatChatTime
import id.vern.zetagram.network.http.FileCache

/** Chats chosen for one widget instance: one account, chat ids in display order. */
data class ChatWidgetSelection(
    val accountUserId: Long,
    val chatIds: List<Long>,
)

object ChatWidgetStore {
    private const val PREFS = "chat_widgets"

    fun read(
        context: Context,
        widgetId: Int,
    ): ChatWidgetSelection? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(key(widgetId), null) ?: return null
        val parts = raw.split(":")
        if (parts.size != 2) return null
        val accountUserId = parts[0].toLongOrNull()?.takeIf { it > 0 } ?: return null
        val chatIds = parts[1].split(",").mapNotNull { it.toLongOrNull() }
            .filter { it != 0L }
        if (chatIds.isEmpty()) return null
        return ChatWidgetSelection(accountUserId, chatIds)
    }

    fun write(
        context: Context,
        widgetId: Int,
        selection: ChatWidgetSelection,
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(
                key(widgetId),
                "${selection.accountUserId}:${selection.chatIds.joinToString(",")}",
            )
            .apply()
    }

    fun clear(
        context: Context,
        widgetIds: IntArray,
    ) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        widgetIds.forEach { editor.remove(key(it)) }
        editor.apply()
    }

    /** Drops every selection of one account; a null account drops all selections. */
    fun clearAccount(
        context: Context,
        accountUserId: Long?,
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for (key in prefs.all.keys) {
            val widgetId = key.removePrefix("widget_").toIntOrNull() ?: continue
            if (accountUserId == null || read(context, widgetId)?.accountUserId == accountUserId) {
                editor.remove(key)
            }
        }
        editor.apply()
    }

    private fun key(widgetId: Int): String = "widget_$widgetId"
}

/**
 * Logout/account-removal cleanup for home-screen entries: the widget selection goes first,
 * then pinned shortcuts are disabled and widgets refresh onto the placeholder.
 */
fun clearChatHomeEntries(
    context: Context,
    accountUserId: Long?,
) {
    ChatWidgetStore.clearAccount(context, accountUserId)
    ChatHomeShortcut.clearAccount(context, accountUserId)
}

/** 1x1 single-chat widget: the fallback where pinned shortcuts are unsupported. */
class SingleChatWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) = updateAsync(context, manager, ids, single = true)

    override fun onDeleted(
        context: Context,
        ids: IntArray,
    ) = ChatWidgetStore.clear(context, ids)
}

/** Chat list widget over the chats chosen in the config picker. */
class ChatListWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) = updateAsync(context, manager, ids, single = false)

    override fun onDeleted(
        context: Context,
        ids: IntArray,
    ) = ChatWidgetStore.clear(context, ids)
}

private fun AppWidgetProvider.updateAsync(
    context: Context,
    manager: AppWidgetManager,
    ids: IntArray,
    single: Boolean,
) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            ChatWidgetRenderer.update(context, manager, ids, single)
        } finally {
            pending.finish()
        }
    }
}

/**
 * Renders widgets from the Room chat cache of the chosen account. That cache is the same
 * snapshot the chat list opens with; it refreshes when the app syncs, when the chat list
 * asks for a widget update, and on the widget update period. No network session is opened
 * from the widget.
 */
internal object ChatWidgetRenderer {
    private const val MAX_LIST_ROWS = 8

    suspend fun update(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        single: Boolean,
    ) {
        val registry = runCatching {
            AccountRegistry(context.filesDir).also { it.load() }
        }.getOrNull()
        for (id in ids) {
            val views = runCatching { build(context, registry, id, single) }
                .getOrElse { placeholder(context, single) }
            manager.updateAppWidget(id, views)
        }
    }

    private suspend fun build(
        context: Context,
        registry: AccountRegistry?,
        widgetId: Int,
        single: Boolean,
    ): RemoteViews {
        val selection = ChatWidgetStore.read(context, widgetId)
            ?: return placeholder(context, single)
        val account = registry?.get(selection.accountUserId)
            ?: return placeholder(context, single)
        val chats = loadChats(context, account, selection.chatIds)
        if (chats.isEmpty()) return placeholder(context, single)
        return if (single) {
            singleViews(context, account, chats.first())
        } else {
            listViews(context, account, chats.take(MAX_LIST_ROWS))
        }
    }

    private suspend fun loadChats(
        context: Context,
        account: AccountRecord,
        chatIds: List<Long>,
    ): List<ChatEntity> {
        val dao = DatabaseProvider.get(context, account.userId).chatDao()
        val byId = dao.getByIds(chatIds).associateBy { it.id }
        // Widgets live outside the vault: a locked chat never renders,
        // even if it was chosen before it was locked.
        return chatIds.mapNotNull { byId[it] }
            .filter { !ChatLock.isLocked(context, it.id) }
    }

    private fun singleViews(
        context: Context,
        account: AccountRecord,
        chat: ChatEntity,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_single_chat)
        views.setImageViewBitmap(
            R.id.widget_avatar,
            ChatHomeShortcut.chatIconBitmapRounded(
                homeChat(account, chat),
                sizePx = 192,
                cornerPx = 42f,
            ),
        )
        views.setTextViewText(R.id.widget_title, chat.title)
        views.setViewVisibility(R.id.widget_subtitle, View.GONE)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            openChatPendingIntent(context, account.userId, chat.id),
        )
        return views
    }

    private fun listViews(
        context: Context,
        account: AccountRecord,
        chats: List<ChatEntity>,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_chat_list)
        views.setTextViewText(R.id.widget_header, context.getString(R.string.home_tab_chats))
        views.removeAllViews(R.id.widget_rows)
        for (chat in chats) {
            val row = RemoteViews(context.packageName, R.layout.widget_chat_row)
            row.setImageViewBitmap(
                R.id.widget_row_avatar,
                ChatHomeShortcut.chatIconBitmapRounded(
                    homeChat(account, chat).copy(unreadCount = 0),
                    sizePx = 144,
                    cornerPx = 36f,
                ),
            )
            row.setTextViewText(R.id.widget_row_title, chat.title)
            val preview = chat.lastMessagePreview.orEmpty()
            row.setTextViewText(R.id.widget_row_preview, preview)
            row.setViewVisibility(
                R.id.widget_row_preview,
                if (preview.isBlank()) View.GONE else View.VISIBLE,
            )
            row.setTextViewText(
                R.id.widget_row_time,
                formatChatTime(
                    chat.lastMessageDate,
                    yesterdayLabel = context.getString(R.string.widget_yesterday),
                ),
            )
            if (chat.unreadCount > 0) {
                row.setViewVisibility(R.id.widget_row_unread, View.VISIBLE)
                row.setTextViewText(
                    R.id.widget_row_unread,
                    if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                )
            } else {
                row.setViewVisibility(R.id.widget_row_unread, View.GONE)
            }
            row.setOnClickPendingIntent(
                R.id.widget_row_root,
                openChatPendingIntent(context, account.userId, chat.id),
            )
            views.addView(R.id.widget_rows, row)
        }
        return views
    }

    /** Shown before a chat is chosen, after sign-out, or when the chat left the cache. */
    private fun placeholder(
        context: Context,
        single: Boolean,
    ): RemoteViews {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val openApp = launch?.let {
            PendingIntent.getActivity(
                context,
                0,
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        return if (single) {
            RemoteViews(context.packageName, R.layout.widget_single_chat).apply {
                setImageViewResource(R.id.widget_avatar, R.mipmap.ic_launcher)
                setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
                setViewVisibility(R.id.widget_subtitle, View.VISIBLE)
                setTextViewText(
                    R.id.widget_subtitle,
                    context.getString(R.string.widget_open_app),
                )
                openApp?.let { setOnClickPendingIntent(R.id.widget_root, it) }
            }
        } else {
            RemoteViews(context.packageName, R.layout.widget_chat_list).apply {
                setTextViewText(
                    R.id.widget_header,
                    context.getString(R.string.home_tab_chats),
                )
                removeAllViews(R.id.widget_rows)
                val row = RemoteViews(context.packageName, R.layout.widget_chat_row)
                row.setImageViewResource(R.id.widget_row_avatar, R.mipmap.ic_launcher)
                row.setTextViewText(
                    R.id.widget_row_title,
                    context.getString(R.string.widget_no_chats),
                )
                row.setViewVisibility(R.id.widget_row_preview, View.GONE)
                row.setTextViewText(R.id.widget_row_time, "")
                row.setViewVisibility(R.id.widget_row_unread, View.GONE)
                openApp?.let { row.setOnClickPendingIntent(R.id.widget_row_root, it) }
                addView(R.id.widget_rows, row)
            }
        }
    }

    private fun homeChat(
        account: AccountRecord,
        chat: ChatEntity,
    ): HomeShortcutChat = HomeShortcutChat(
        accountUserId = account.userId,
        chatId = chat.id,
        title = chat.title,
        unreadCount = chat.unreadCount,
        avatarFile = if (chat.photoKnown && chat.photoCacheKey == null) {
            null
        } else {
            FileCache(account.mediaPath, maintainOnInit = false)
                .get(peerAvatarCacheKey(PeerId(chat.id), chat.photoCacheKey), touchDisk = false)
        },
    )

    private fun openChatPendingIntent(
        context: Context,
        accountUserId: Long,
        chatId: Long,
    ): PendingIntent? {
        val intent = ChatHomeShortcut.openChatIntent(context, accountUserId, chatId)
            ?: return null
        return PendingIntent.getActivity(
            context,
            (accountUserId.hashCode() * 31 + chatId.hashCode()),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
