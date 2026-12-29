package id.vern.zetagram.core.ui

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Preference key for the stories row choice of one account. */
internal fun showStoriesKey(accountId: Long): String = "show_stories_$accountId"

/**
 * The stored stories row choice of [accountId] out of raw preference entries.
 * Entries of other accounts never resolve, and a missing entry is the default:
 * the stories row stays hidden until the user turns it on for that account.
 */
internal fun parseShowStories(entries: Map<String, *>, accountId: Long): Boolean =
    entries[showStoriesKey(accountId)] as? Boolean ?: false

/**
 * Whether the stories row shows above the chat list, chosen by the user on
 * this device and stored per account. Off by default for every account.
 */
object StoriesVisibilitySettings {
    private var preferences: SharedPreferences? = null
    private val mutableRevision = MutableStateFlow(0)

    /** Bumped on every change so the chat list and settings re-read [showStories]. */
    val revision: StateFlow<Int> = mutableRevision.asStateFlow()

    fun install(context: Context) {
        if (preferences == null) {
            preferences = context.applicationContext
                .getSharedPreferences("stories_visibility", Context.MODE_PRIVATE)
            mutableRevision.update { it + 1 }
        }
    }

    fun showStories(accountId: Long): Boolean =
        accountId > 0L && preferences?.let { parseShowStories(it.all, accountId) } == true

    fun setShowStories(accountId: Long, show: Boolean) {
        if (accountId <= 0L || showStories(accountId) == show) return
        val editor = preferences?.edit() ?: return
        editor.putBoolean(showStoriesKey(accountId), show)
        editor.apply()
        mutableRevision.update { it + 1 }
    }
}
