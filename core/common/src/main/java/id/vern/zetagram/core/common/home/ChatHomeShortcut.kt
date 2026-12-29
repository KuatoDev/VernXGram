package id.vern.zetagram.core.common.home

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import id.vern.zetagram.core.common.ChatLock
import java.io.File
import kotlin.math.abs
import kotlin.math.min

/** One chat as the home screen needs it: identity, label, unread badge, cached avatar. */
data class HomeShortcutChat(
    val accountUserId: Long,
    val chatId: Long,
    val title: String,
    val unreadCount: Int,
    val avatarFile: File?,
)

/**
 * Pinned single-chat shortcuts and widget refresh, shared by the chat list (which owns the
 * live chat data) and the app module (which owns the widget receivers). Opening a chat reuses
 * the notification deep link, so account switching and the signed-out guard in the main
 * activity apply to home-screen entries exactly as they do to notifications.
 */
object ChatHomeShortcut {
    const val ACTION_OPEN_CHAT = "id.vern.zetagram.push.OPEN_CHAT"
    const val EXTRA_CHAT_ID = "chat_id"
    const val EXTRA_ACCOUNT_USER_ID = "account_user_id"

    private const val SINGLE_WIDGET_PROVIDER = "id.vern.zetagram.widget.SingleChatWidgetProvider"
    private const val LIST_WIDGET_PROVIDER = "id.vern.zetagram.widget.ChatListWidgetProvider"
    private const val ICON_PX = 192

    // Same palette as the in-app avatar placeholders (core/ui ColorUtils).
    private val avatarColors = intArrayOf(
        0xFFE57373.toInt(), 0xFFF06292.toInt(), 0xFFBA68C8.toInt(),
        0xFF9575CD.toInt(), 0xFF7986CB.toInt(), 0xFF64B5F6.toInt(),
        0xFF4FC3F7.toInt(), 0xFF4DD0E1.toInt(), 0xFF4DB6AC.toInt(),
        0xFF81C784.toInt(), 0xFFAED581.toInt(), 0xFFFFD54F.toInt(),
        0xFFFFB74D.toInt(), 0xFFFF8A65.toInt(),
    )

    private val pushedSignatures = mutableMapOf<String, String>()

    fun shortcutId(
        accountUserId: Long,
        chatId: Long,
    ): String = "home-chat:$accountUserId:$chatId"

    /** Deep link into one chat of one account; null only if the launcher entry is missing. */
    fun openChatIntent(
        context: Context,
        accountUserId: Long,
        chatId: Long,
    ): Intent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return null
        return Intent(launch)
            .setAction(ACTION_OPEN_CHAT)
            .putExtra(EXTRA_CHAT_ID, chatId)
            .putExtra(EXTRA_ACCOUNT_USER_ID, accountUserId)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
    }

    /**
     * Asks the launcher to pin this chat. Returns false when pinning is unsupported
     * (pre-API 26 or an OEM launcher without it); the 1x1 widget covers those devices.
     * A true result means the request was handed to the launcher, which may still show
     * its own confirmation and let the user decline.
     */
    fun requestPin(
        context: Context,
        chat: HomeShortcutChat,
    ): Boolean {
        if (ChatLock.isLocked(context, chat.chatId)) return false
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val info = buildShortcut(context, chat) ?: return false
        val accepted = runCatching {
            ShortcutManagerCompat.requestPinShortcut(context, info, null)
        }.getOrDefault(false)
        if (accepted) {
            synchronized(pushedSignatures) { pushedSignatures[info.id] = signature(chat) }
        }
        return accepted
    }

    /** Refreshes label, avatar and unread badge of already pinned chats whose data changed. */
    fun refreshPinned(
        context: Context,
        chats: List<HomeShortcutChat>,
    ) {
        val pinnedIds = runCatching {
            ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_PINNED,
            ).map { it.id }.toSet()
        }.getOrDefault(emptySet())
        if (pinnedIds.isEmpty()) return
        val changed = chats.filter { !ChatLock.isLocked(context, it.chatId) }.filter { chat ->
            val id = shortcutId(chat.accountUserId, chat.chatId)
            id in pinnedIds &&
                synchronized(pushedSignatures) { pushedSignatures[id] } != signature(chat)
        }
        if (changed.isEmpty()) return
        val infos = changed.mapNotNull { buildShortcut(context, it) }
        if (infos.isEmpty()) return
        val updated = runCatching {
            ShortcutManagerCompat.updateShortcuts(context, infos)
        }.getOrDefault(false)
        if (updated) {
            synchronized(pushedSignatures) {
                pushedSignatures.keys.retainAll(pinnedIds)
                changed.forEach {
                    pushedSignatures[shortcutId(it.accountUserId, it.chatId)] = signature(it)
                }
            }
        }
    }

    /**
     * Retires pinned home shortcuts of chats that were locked after the
     * shortcut was created, so the launcher stops naming them, and
     * refreshes widgets so they drop the locked chats too.
     */
    fun disableLockedChats(
        context: Context,
        chatIds: Set<Long>,
        disabledMessage: String?,
    ) {
        if (chatIds.isEmpty()) return
        val ids = runCatching {
            ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_PINNED or
                    ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or
                    ShortcutManagerCompat.FLAG_MATCH_CACHED,
            ).map { it.id }
                .filter { id ->
                    id.startsWith("home-chat:") &&
                        id.substringAfterLast(':').toLongOrNull() in chatIds
                }
                .distinct()
        }.getOrDefault(emptyList())
        if (ids.isNotEmpty()) {
            runCatching {
                ShortcutManagerCompat.disableShortcuts(context, ids, disabledMessage)
            }
            if (Build.VERSION.SDK_INT >= 30) {
                runCatching { ShortcutManagerCompat.removeLongLivedShortcuts(context, ids) }
            }
            synchronized(pushedSignatures) { pushedSignatures.keys.removeAll(ids.toSet()) }
        }
        requestWidgetRefresh(context)
    }

    internal fun belongsToAccount(
        shortcutId: String,
        accountUserId: Long?,
    ): Boolean = if (accountUserId == null) {
        shortcutId.startsWith("home-chat:")
    } else {
        shortcutId.startsWith("home-chat:$accountUserId:")
    }

    /**
     * Disables this account's pinned chat shortcuts on logout/account removal and forces a
     * widget refresh, so home-screen entries stop opening that account's chats.
     * A null account clears every home-chat shortcut, mirroring NotificationPresenter.clear.
     * Callers clear the widget selection first; the refresh then renders the placeholder.
     */
    fun clearAccount(
        context: Context,
        accountUserId: Long?,
    ) {
        val ids = runCatching {
            ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_PINNED or
                    ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or
                    ShortcutManagerCompat.FLAG_MATCH_CACHED,
            ).map { it.id }
                .filter { belongsToAccount(it, accountUserId) }
                .distinct()
        }.getOrDefault(emptyList())
        if (ids.isNotEmpty()) {
            runCatching { ShortcutManagerCompat.disableShortcuts(context, ids, null) }
            if (Build.VERSION.SDK_INT >= 30) {
                runCatching { ShortcutManagerCompat.removeLongLivedShortcuts(context, ids) }
            }
        }
        synchronized(pushedSignatures) {
            pushedSignatures.keys.removeAll { belongsToAccount(it, accountUserId) }
        }
        requestWidgetRefresh(context)
    }

    /** Asks both widget providers to re-read the cached chats; no-op without widgets. */
    fun requestWidgetRefresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for (provider in listOf(SINGLE_WIDGET_PROVIDER, LIST_WIDGET_PROVIDER)) {
            val component = ComponentName(context.packageName, provider)
            val ids = runCatching { manager.getAppWidgetIds(component) }
                .getOrDefault(IntArray(0))
            if (ids.isEmpty()) continue
            context.sendBroadcast(
                Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .setComponent(component)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }

    private fun signature(chat: HomeShortcutChat): String =
        "${chat.title}|${chat.unreadCount}|${chat.avatarFile?.lastModified()}|${chat.avatarFile?.length()}"

    private fun buildShortcut(
        context: Context,
        chat: HomeShortcutChat,
    ): ShortcutInfoCompat? {
        val intent = openChatIntent(context, chat.accountUserId, chat.chatId) ?: return null
        val appLabel = context.applicationInfo.loadLabel(context.packageManager).toString()
        val title = chat.title.trim().ifBlank { appLabel }
        return ShortcutInfoCompat.Builder(
            context,
            shortcutId(chat.accountUserId, chat.chatId),
        )
            .setShortLabel(title.take(25))
            .setLongLabel(title)
            .setIcon(IconCompat.createWithBitmap(chatIconBitmap(chat, ICON_PX)))
            .setIntent(intent)
            .setLongLived(true)
            .build()
    }

    /**
     * Square chat icon: the cached avatar center-cropped, or the same initials placeholder
     * the chat list draws, with the unread count as a badge in the corner.
     */
    fun chatIconBitmap(
        chat: HomeShortcutChat,
        sizePx: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val avatar = decodeAvatar(chat.avatarFile, sizePx)
        if (avatar != null) {
            val side = min(avatar.width, avatar.height)
            val left = (avatar.width - side) / 2
            val top = (avatar.height - side) / 2
            canvas.drawBitmap(
                avatar,
                Rect(left, top, left + side, top + side),
                Rect(0, 0, sizePx, sizePx),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
            avatar.recycle()
        } else {
            val color = avatarColors[abs(chat.title.hashCode()) % avatarColors.size]
            canvas.drawColor(color)
            val initials = chat.title.trim().split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .ifBlank { "?" }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.WHITE
                textAlign = Paint.Align.CENTER
                textSize = sizePx * if (initials.length > 1) 0.36f else 0.44f
                isFakeBoldText = true
            }
            val baseline = sizePx / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(initials, sizePx / 2f, baseline, paint)
        }
        if (chat.unreadCount > 0) drawUnreadBadge(canvas, sizePx, chat.unreadCount)
        return bitmap
    }

    private fun drawUnreadBadge(
        canvas: Canvas,
        sizePx: Int,
        unreadCount: Int,
    ) {
        val label = if (unreadCount > 99) "99+" else unreadCount.toString()
        val radius = sizePx * if (label.length > 2) 0.21f else 0.17f
        val centerX = sizePx - radius - sizePx * 0.03f
        val centerY = sizePx - radius - sizePx * 0.03f
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(centerX, centerY, radius + sizePx * 0.02f, ring)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE53935.toInt() }
        canvas.drawCircle(centerX, centerY, radius, fill)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = radius * if (label.length > 2) 0.78f else 1.05f
            isFakeBoldText = true
        }
        val baseline = centerY - (text.descent() + text.ascent()) / 2f
        canvas.drawText(label, centerX, baseline, text)
    }

    private fun decodeAvatar(
        file: File?,
        sizePx: Int,
    ): Bitmap? {
        if (file == null || !file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= sizePx &&
            bounds.outHeight / (sample * 2) >= sizePx
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return runCatching { BitmapFactory.decodeFile(file.path, options) }.getOrNull()
    }

    /** Rounded-corner variant for widget rows, where the launcher does not mask the icon. */
    fun chatIconBitmapRounded(
        chat: HomeShortcutChat,
        sizePx: Int,
        cornerPx: Float,
    ): Bitmap {
        val source = chatIconBitmap(chat, sizePx)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val path = android.graphics.Path().apply {
            addRoundRect(
                RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
                cornerPx,
                cornerPx,
                android.graphics.Path.Direction.CW,
            )
        }
        canvas.clipPath(path)
        canvas.drawBitmap(source, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        source.recycle()
        return bitmap
    }
}
