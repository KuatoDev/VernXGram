package id.vern.zetagram.feature.dialog.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageId
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.feature.dialog.DialogStore

class MessageMenuActionsTest {
    @Test
    fun chatWideProtectionHidesForward() {
        val actions = messageMenuActions(state(canForward = false), message())
        assertFalse(actions.canForward)
        assertFalse(actions.forwardRestricted)
    }

    @Test
    fun perMessageNoforwardsShowsDisabledForward() {
        val actions = messageMenuActions(state(canForward = true), message(noforwards = true))
        assertFalse(actions.canForward)
        assertTrue(actions.forwardRestricted)
    }

    @Test
    fun pendingAndServiceHideForward() {
        val pending = messageMenuActions(state(), message(pending = true))
        val service = messageMenuActions(state(), message(mediaKind = "service"))
        assertFalse(pending.canForward)
        assertFalse(pending.forwardRestricted)
        assertFalse(service.canForward)
        assertFalse(service.forwardRestricted)
    }

    @Test
    fun ordinaryMessageCanForwardAndSelect() {
        val actions = messageMenuActions(state(), message())
        assertTrue(actions.canForward)
        assertFalse(actions.forwardRestricted)
    }

    @Test
    fun missingCustomProviderKeyOffersSetupForEligibleText() {
        val config =
            id.vern.zetagram.core.common
                .TextToolsProviderConfig(provider = "openai-compatible", apiKey = "")
        val state =
            state().let {
                it.copy(
                    textTools = it.textTools.copy(
                        customProvider = config.isCustom,
                        providerConfigured = config.isConfigured
                    )
                )
            }
        val actions = messageMenuActions(state, message())
        assertTrue(actions.providerRequired)
        assertFalse(actions.canTranslate)
        assertFalse(messageMenuActions(state, message(pending = true)).providerRequired)
    }

    @Test
    fun privateMessageCanPinAndUnpin() {
        val pin = messageMenuActions(state(), message())
        assertTrue(pin.canPin)
        assertFalse(pin.isPinned)
        val pinned = messageMenuActions(
            state().copy(pinnedMessages = listOf(message())),
            message(),
        )
        assertTrue(pinned.canPin)
        assertTrue(pinned.isPinned)
    }

    @Test
    fun groupPinNeedsProvenPinRight() {
        val group = state().copy(chatId = PeerId(-100), isGroup = true)
        assertFalse(messageMenuActions(group, message()).canPin)
        assertTrue(
            messageMenuActions(group.copy(canPinMessages = true), message()).canPin,
        )
        assertFalse(
            messageMenuActions(
                group.copy(canPinMessages = true),
                message(pending = true),
            ).canPin,
        )
    }

    private fun state(canForward: Boolean = true) =
        DialogStore.State(
            chatId = PeerId(1),
            canForward = canForward,
        )

    private fun message(
        pending: Boolean = false,
        mediaKind: String? = null,
        noforwards: Boolean = false,
    ) = Message(
        id = MessageId(PeerId(1), 7),
        senderId = PeerId(1),
        text = "hi",
        date = 0,
        outgoing = false,
        pending = pending,
        mediaKind = mediaKind,
        noforwards = noforwards,
    )
}
