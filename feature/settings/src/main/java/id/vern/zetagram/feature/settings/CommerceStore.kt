package id.vern.zetagram.feature.settings

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.CommerceRow
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PaymentForm
import id.vern.zetagram.core.models.SearchPeer
import id.vern.zetagram.core.models.StarsStatus
import id.vern.zetagram.core.models.ValidatedPaymentInfo
import id.vern.zetagram.network.bridge.MtprotoClient

/**
 * State for the Stars / Gifts / Business screen. Every list here comes from
 * the server (chats, contacts, gifts, quick replies, ...); the UI picks
 * from these lists and never asks the user to type a raw id.
 */
interface CommerceStore : Store<CommerceStore.Intent, CommerceStore.State, Nothing> {
    sealed interface Intent {
        /**
         * Runs one real commerce call under [key]. [apply] folds a
         * successful result into the state; [notice] is the human success
         * message shown afterwards. A second run with the same key while
         * one is in flight is rejected by name instead of racing it.
         */
        class Run(
            val key: String,
            val notice: String? = null,
            val action: suspend (MtprotoClient) -> Outcome<*>,
            val apply: (State, Any?) -> State = { state, _ -> state },
        ) : Intent

        /** Named failure for steps that cannot start (validation, pickers). */
        data class Failed(val key: String, val message: String) : Intent

        data object ClearNotice : Intent

        data object ClearCheckout : Intent
    }

    data class State(
        val busy: Set<String> = emptySet(),
        val errors: Map<String, String> = emptyMap(),
        val notice: String? = null,
        val chats: List<Chat> = emptyList(),
        val contacts: List<SearchPeer> = emptyList(),
        /** Peer whose Stars balance / gifts are shown; 0 is the account. */
        val starsPeerId: Long = 0L,
        val starsPeerTitle: String = "",
        val stars: StarsStatus? = null,
        val ton: StarsStatus? = null,
        val transactions: StarsStatus? = null,
        val subscriptions: StarsStatus? = null,
        val giftCatalog: List<CommerceRow> = emptyList(),
        /** Downloaded gift sticker files by sticker document id. */
        val giftImages: Map<Long, String> = emptyMap(),
        val savedGifts: List<CommerceRow> = emptyList(),
        val collections: List<CommerceRow> = emptyList(),
        val quickReplies: List<CommerceRow> = emptyList(),
        val quickReplyMessages: Map<Int, List<CommerceRow>> = emptyMap(),
        val business: List<CommerceRow> = emptyList(),
        val connectedBots: List<CommerceRow> = emptyList(),
        val premiumPromo: List<CommerceRow> = emptyList(),
        val savedPaymentInfo: CommerceRow? = null,
        val paymentForm: PaymentForm? = null,
        val validatedInfo: ValidatedPaymentInfo? = null,
        /** History of the chat currently picked in a message picker. */
        val pickerChatId: Long = 0L,
        val pickerMessages: List<Message> = emptyList(),
        val openUrl: String? = null,
        val giftCode: CommerceRow? = null,
        val receipt: CommerceRow? = null,
        val revenue: Long? = null,
        val gameScores: List<CommerceRow> = emptyList(),
        val botInfo: CommerceRow? = null,
        val urlAuth: CommerceRow? = null,
    ) {
        /** Gift artwork downloads never block commerce actions. */
        val loading: Boolean get() = busy.any { !it.startsWith("gift-image-") }
        fun isBusy(key: String): Boolean = key in busy
    }
}

internal class CommerceStoreFactory(
    private val factory: StoreFactory,
    private val client: MtprotoClient,
) {
    fun create(): CommerceStore = object : CommerceStore,
        Store<CommerceStore.Intent, CommerceStore.State, Nothing> by factory.create(
            name = "CommerceStore",
            initialState = CommerceStore.State(),
            executorFactory = { Executor() },
            reducer = Reducer<CommerceStore.State, CommerceStore.State> { it },
        ) {}

    private inner class Executor :
        CoroutineExecutor<CommerceStore.Intent, Nothing, CommerceStore.State, CommerceStore.State, Nothing>() {
        private val operationIds = mutableMapOf<String, Long>()
        private var nextOperationId = 0L

        override fun executeIntent(intent: CommerceStore.Intent) {
            when (intent) {
                is CommerceStore.Intent.ClearNotice ->
                    dispatch(state().copy(notice = null, openUrl = null))

                is CommerceStore.Intent.ClearCheckout -> dispatch(
                    state().copy(paymentForm = null, validatedInfo = null),
                )

                is CommerceStore.Intent.Failed -> dispatch(
                    state().copy(errors = state().errors + (intent.key to intent.message)),
                )

                is CommerceStore.Intent.Run -> {
                    if (intent.key in state().busy) {
                        dispatch(
                            state().copy(
                                errors = state().errors + (
                                    intent.key to
                                        "FAILED ${intent.key}: another operation is still running"
                                    ),
                            ),
                        )
                        return
                    }
                    val operationId = ++nextOperationId
                    operationIds[intent.key] = operationId
                    dispatch(
                        state().copy(
                            busy = state().busy + intent.key,
                            errors = state().errors - intent.key,
                            notice = null,
                        ),
                    )
                    scope.launch {
                        when (val result = intent.action(client)) {
                            is Outcome.Ok -> {
                                if (operationIds[intent.key] == operationId) {
                                    val applied = intent.apply(state(), result.value)
                                    dispatch(
                                        applied.copy(
                                            busy = applied.busy - intent.key,
                                            notice = intent.notice ?: applied.notice,
                                        ),
                                    )
                                }
                            }

                            is Outcome.Err -> {
                                if (operationIds[intent.key] == operationId) {
                                    dispatch(
                                        state().copy(
                                            busy = state().busy - intent.key,
                                            errors = state().errors +
                                                (intent.key to result.message),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
