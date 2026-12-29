package id.vern.zetagram.feature.call

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnDestroy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.CallHistoryEntry
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.network.bridge.MtprotoClient

/**
 * Server call log (`messages.search` + `inputMessagesFilterPhoneCalls`)
 * behind the Calls tab. Pages backwards by message id; the missed filter
 * is the server's own flag, not a local filter over the all-calls page.
 */
class CallHistoryComponent(
    componentContext: ComponentContext,
    private val client: MtprotoClient,
    private val onBack: () -> Unit,
    private val onOpenChat: (PeerId) -> Unit,
    private val onStartCall: (PeerId, Boolean) -> Unit,
) : ComponentContext by componentContext {

    data class State(
        val missedOnly: Boolean = false,
        val entries: List<CallHistoryEntry> = emptyList(),
        val loading: Boolean = true,
        val loadingMore: Boolean = false,
        val error: TelegramError? = null,
        val hasMore: Boolean = false,
        /** Named feedback after tapping a vault-locked entry; never names the peer. */
        val lockedNotice: Boolean = false,
    )

    /** Live vault state so rows re-hide the moment the vault relocks. */
    val chatLockState: StateFlow<ChatLock.State> = ChatLock.state

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loadJob: Job? = null

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState.asStateFlow()

    init {
        lifecycle.doOnDestroy { scope.cancel() }
        load(missedOnly = false)
    }

    fun setMissedOnly(missedOnly: Boolean) {
        if (mutableState.value.missedOnly == missedOnly && mutableState.value.error == null) return
        load(missedOnly)
    }

    fun retry() = load(mutableState.value.missedOnly)

    fun loadMore() {
        val current = mutableState.value
        if (current.loading || current.loadingMore || !current.hasMore) return
        val offsetId = current.entries.lastOrNull()?.messageId ?: return
        mutableState.update { it.copy(loadingMore = true, error = null) }
        loadJob?.cancel()
        loadJob = scope.launch {
            when (val result = client.getCallHistory(current.missedOnly, offsetId, PAGE_SIZE)) {
                is Outcome.Ok -> mutableState.update { state ->
                    if (state.missedOnly != current.missedOnly) {
                        state
                    } else {
                        // Message ids repeat across peers in the global
                        // call log; identity is (peerId, messageId).
                        val known = state.entries.mapTo(HashSet()) { entryKey(it) }
                        val merged = sortCallHistoryEntries(
                            state.entries +
                                result.value.entries.filter { entryKey(it) !in known },
                        )
                        state.copy(
                            entries = merged,
                            loadingMore = false,
                            hasMore = hasMore(result.value.entries.size, merged.size, result.value.totalCount),
                        )
                    }
                }

                is Outcome.Err -> mutableState.update {
                    it.copy(loadingMore = false, error = result.telegramError)
                }
            }
        }
    }

    fun back() = onBack()

    fun openChat(entry: CallHistoryEntry) {
        if (ChatLock.blocksOpen(entry.peerId.value)) {
            // Named feedback plus the vault prompt; the peer stays unnamed.
            mutableState.update { it.copy(lockedNotice = true) }
            ChatLock.requestUnlock(entry.peerId.value)
        } else {
            mutableState.update { it.copy(lockedNotice = false) }
            onOpenChat(entry.peerId)
        }
    }

    fun callBack(entry: CallHistoryEntry) {
        if (ChatLock.blocksOpen(entry.peerId.value)) {
            mutableState.update { it.copy(lockedNotice = true) }
        } else {
            mutableState.update { it.copy(lockedNotice = false) }
            onStartCall(entry.peerId, entry.video)
        }
    }

    fun dismissLockedNotice() {
        mutableState.update { it.copy(lockedNotice = false) }
    }

    /** True while this entry's peer is vault-locked and the vault is shut. */
    fun isLocked(entry: CallHistoryEntry): Boolean =
        ChatLock.blocksOpen(entry.peerId.value)

    /** A vault-locked peer stays unnamed in the call log, like the call screen. */
    fun visibleTitle(entry: CallHistoryEntry): String =
        if (isLocked(entry)) "" else entry.peerTitle

    private fun entryKey(entry: CallHistoryEntry): Pair<Long, Int> =
        entry.peerId.value to entry.messageId

    private fun load(missedOnly: Boolean) {
        mutableState.value = State(
            missedOnly = missedOnly,
            loading = true,
            lockedNotice = mutableState.value.lockedNotice,
        )
        loadJob?.cancel()
        loadJob = scope.launch {
            when (val result = client.getCallHistory(missedOnly, offsetId = 0, limit = PAGE_SIZE)) {
                is Outcome.Ok -> mutableState.update { state ->
                    if (state.missedOnly != missedOnly) {
                        state
                    } else {
                        val entries = sortCallHistoryEntries(
                            result.value.entries.distinctBy { entryKey(it) },
                        )
                        state.copy(
                            entries = entries,
                            loading = false,
                            error = null,
                            hasMore = hasMore(
                                result.value.entries.size,
                                entries.size,
                                result.value.totalCount,
                            ),
                        )
                    }
                }

                is Outcome.Err -> mutableState.update { state ->
                    if (state.missedOnly != missedOnly) {
                        state
                    } else {
                        state.copy(loading = false, error = result.telegramError)
                    }
                }
            }
        }
    }

    private fun hasMore(pageSize: Int, loaded: Int, totalCount: Int): Boolean =
        pageSize >= PAGE_SIZE && (totalCount < 0 || loaded < totalCount)

    private companion object {
        const val PAGE_SIZE = 50
    }
}

/**
 * Newest call first, the order Telegram's call log shows. The server search
 * page is not trusted to arrive date-ordered (an Aug 2026 call landed below
 * Mar 2026 rows), so every page and every merge is sorted here; the All and
 * Missed filters share this path and stay in the same order. Same-second
 * calls fall back to message id, then peer id, so the order is stable.
 */
internal fun sortCallHistoryEntries(
    entries: List<CallHistoryEntry>,
): List<CallHistoryEntry> = entries.sortedWith(
    compareByDescending<CallHistoryEntry> { it.date }
        .thenByDescending { it.messageId }
        .thenByDescending { it.peerId.value },
)
