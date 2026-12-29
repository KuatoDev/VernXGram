package id.vern.zetagram.network.bridge

import id.vern.zetagram.network.bridge.account.AccountApi
import id.vern.zetagram.network.bridge.bot.BotApi
import id.vern.zetagram.network.bridge.calls.CallApi
import id.vern.zetagram.network.bridge.commerce.CommerceApi
import id.vern.zetagram.network.bridge.chat.ChatApi
import id.vern.zetagram.network.bridge.groupmanage.GroupManageApi
import id.vern.zetagram.network.bridge.chat.ChatListApi
import id.vern.zetagram.network.bridge.media.MediaApi
import id.vern.zetagram.network.bridge.media.MediaCreationApi
import id.vern.zetagram.network.bridge.message.MessageApi
import id.vern.zetagram.network.bridge.nearby.NearbyApi
import id.vern.zetagram.network.bridge.notify.NotifyApi
import id.vern.zetagram.network.bridge.profile.ProfileApi
import id.vern.zetagram.network.bridge.secret.SecretApi
import id.vern.zetagram.network.bridge.session.SessionCore
import id.vern.zetagram.network.bridge.stories.StoriesApi
import id.vern.zetagram.network.bridge.text.TextToolsApi
import id.vern.zetagram.network.bridge.updates.UpdatesPump
import id.vern.zetagram.network.bridge.web.WebApi

internal class ClientApis(
    core: SessionCore,
) {
    internal val core: SessionCore = core
    internal val profile = ProfileApi(core)
    internal val chat = ChatApi(core)
    internal val chatList = ChatListApi(core)
    internal val message = MessageApi(core, profile)
    internal val media = MediaApi(core)
    internal val mediaCreation = MediaCreationApi(core)
    internal val web = WebApi(core)
    internal val notify = NotifyApi(core)
    internal val textTools = TextToolsApi(core)
    internal val updates = UpdatesPump(core)
    internal val calls = CallApi(core)
    internal val stories = StoriesApi(core)
    internal val nearby = NearbyApi(core)
    internal val commerce = CommerceApi(core)
    internal val groupManage = GroupManageApi(core)
    internal val account = AccountApi(core)
    internal val secret = SecretApi(core)
    internal val bot = BotApi(core)
}