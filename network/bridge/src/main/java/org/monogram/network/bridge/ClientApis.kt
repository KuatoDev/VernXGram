package org.monogram.network.bridge

import org.monogram.network.bridge.account.AccountApi
import org.monogram.network.bridge.calls.CallApi
import org.monogram.network.bridge.commerce.CommerceApi
import org.monogram.network.bridge.chat.ChatApi
import org.monogram.network.bridge.groupmanage.GroupManageApi
import org.monogram.network.bridge.chat.ChatListApi
import org.monogram.network.bridge.media.MediaApi
import org.monogram.network.bridge.media.MediaCreationApi
import org.monogram.network.bridge.message.MessageApi
import org.monogram.network.bridge.nearby.NearbyApi
import org.monogram.network.bridge.notify.NotifyApi
import org.monogram.network.bridge.profile.ProfileApi
import org.monogram.network.bridge.secret.SecretApi
import org.monogram.network.bridge.session.SessionCore
import org.monogram.network.bridge.stories.StoriesApi
import org.monogram.network.bridge.text.TextToolsApi
import org.monogram.network.bridge.updates.UpdatesPump
import org.monogram.network.bridge.web.WebApi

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
}