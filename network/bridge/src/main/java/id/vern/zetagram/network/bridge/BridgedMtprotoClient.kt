package id.vern.zetagram.network.bridge

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.TelegramCredentials
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.mtproto.MtprotoNative
import id.vern.zetagram.mtproto.MtprotoNativeLoader
import id.vern.zetagram.network.bridge.account.AccountOps
import id.vern.zetagram.network.bridge.bot.BotOps
import id.vern.zetagram.network.bridge.calls.CallOps
import id.vern.zetagram.network.bridge.commerce.CommerceOps
import id.vern.zetagram.network.bridge.groupmanage.GroupManageOps
import id.vern.zetagram.network.bridge.chat.ChatListOps
import id.vern.zetagram.network.bridge.chat.ChatOps
import id.vern.zetagram.network.bridge.media.MediaCreationOps
import id.vern.zetagram.network.bridge.media.MediaOps
import id.vern.zetagram.network.bridge.message.HistoryPage
import id.vern.zetagram.network.bridge.message.MessageOps
import id.vern.zetagram.network.bridge.nearby.NearbyOps
import id.vern.zetagram.network.bridge.notify.NotifyOps
import id.vern.zetagram.network.bridge.profile.ProfileOps
import id.vern.zetagram.network.bridge.secret.SecretOps
import id.vern.zetagram.network.bridge.session.DcTxtBootstrap
import id.vern.zetagram.network.bridge.session.MonotonicClock
import id.vern.zetagram.network.bridge.session.SessionCore
import id.vern.zetagram.network.bridge.session.SessionOps
import id.vern.zetagram.network.bridge.stories.StoriesOps
import id.vern.zetagram.network.bridge.text.TextToolsOps
import id.vern.zetagram.network.bridge.updates.UpdatesOps
import id.vern.zetagram.network.bridge.web.WebOps

class BridgedMtprotoClient internal constructor(
    private val apis: ClientApis,
) : MtprotoClient,
    SessionOps by apis.core, ChatOps by apis.chat, MessageOps by apis.message,
    ProfileOps by apis.profile, MediaOps by apis.media, MediaCreationOps by apis.mediaCreation,
    WebOps by apis.web, NotifyOps by apis.notify, TextToolsOps by apis.textTools,
    UpdatesOps by apis.updates, CallOps by apis.calls, StoriesOps by apis.stories,
    NearbyOps by apis.nearby, CommerceOps by apis.commerce, GroupManageOps by apis.groupManage,
    AccountOps by apis.account, ChatListOps by apis.chatList, SecretOps by apis.secret,
    BotOps by apis.bot {
    constructor(
        credentials: TelegramCredentials,
        sessionPath: String,
        native: MtprotoNative = MtprotoNativeLoader.loadOrStub(),
        historyTimeoutMs: Long = 20_000,
        nativeDispatcher: CoroutineDispatcher = Dispatchers.IO,
        refreshDcSidecar: (String) -> Unit = DcTxtBootstrap::refreshSidecar,
        initConnection: ClientInitInfo? = null,
        providerAccountId: Long? = null,
    ) : this(
        ClientApis(
            SessionCore(
                credentials,
                sessionPath,
                native,
                historyTimeoutMs,
                nativeDispatcher,
                refreshDcSidecar,
                initConnection = initConnection,
                providerAccountId = providerAccountId,
            ),
        ),
    )

    internal constructor(
        credentials: TelegramCredentials,
        sessionPath: String,
        native: MtprotoNative,
        nativeDispatcher: CoroutineDispatcher,
        refreshDcSidecar: (String) -> Unit,
        clock: MonotonicClock,
        historyTimeoutMs: Long = 20_000,
        initConnection: ClientInitInfo? = null,
        providerAccountId: Long? = null,
    ) : this(
        ClientApis(
            SessionCore(
                credentials,
                sessionPath,
                native,
                historyTimeoutMs,
                nativeDispatcher,
                refreshDcSidecar,
                clock,
                initConnection,
                providerAccountId,
            ),
        ),
    )

    override fun observeConnectionStatus(context: Context): Flow<ConnectionStatus> =
        apis.core.connectionStatus.withNetworkAvailability(defaultNetworkAvailable(context.applicationContext))

    /** Binds the authorized account identity once authorization reveals it. */
    fun bindProviderAccountId(accountId: Long) {
        apis.core.providerAccountId = accountId
    }

    override suspend fun isLocallyAuthorized(): Outcome<Boolean> = apis.core.isLocallyAuthorized()

    override suspend fun isAuthorized(): Outcome<Boolean> = apis.core.isAuthorized()

    internal suspend fun consumePreparedDialogHistory(chatId: PeerId, limit: Int): Outcome<HistoryPage> =
        apis.message.getInitialDialogHistoryPage(chatId, limit)

    internal fun cancelPreparedDialogHistory() = apis.message.discardPreparedDialogHistory()
}

suspend fun MtprotoClient.getInitialDialogHistoryPage(chatId: PeerId, limit: Int): Outcome<HistoryPage> =
    if (this is BridgedMtprotoClient) {
        consumePreparedDialogHistory(chatId, limit)
    } else {
        getOlderHistoryPage(chatId, limit, offsetId = 0)
    }

fun MtprotoClient.discardPreparedDialogHistory() {
    (this as? BridgedMtprotoClient)?.cancelPreparedDialogHistory()
}
