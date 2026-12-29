package id.vern.zetagram.core.ui

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import id.vern.zetagram.core.models.ForumTopicsView

/** Per-chat forum topics view chosen by the user on this device. */
object ForumTopicsViewSettings {
    private var preferences: SharedPreferences? = null
    private val mutableRevision = MutableStateFlow(0)

    /** Bumped on every change so open dialogs re-read [viewFor]. */
    val revision: StateFlow<Int> = mutableRevision.asStateFlow()

    fun install(context: Context) {
        if (preferences == null) {
            preferences = context.applicationContext
                .getSharedPreferences("forum_topics_view", Context.MODE_PRIVATE)
            mutableRevision.update { it + 1 }
        }
    }

    fun viewFor(chatId: Long): ForumTopicsView =
        ForumTopicsView.entries.firstOrNull {
            it.name == preferences?.getString(chatId.toString(), null)
        } ?: ForumTopicsView.List

    fun setView(chatId: Long, view: ForumTopicsView) {
        if (viewFor(chatId) == view) return
        preferences?.edit()?.putString(chatId.toString(), view.name)?.apply()
        mutableRevision.update { it + 1 }
    }
}
