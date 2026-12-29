package id.vern.zetagram.root

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduledQueueNavigationTest {
    @Test
    fun queueDestinationRetainsItsPeerAndDialogBackStackAcrossSerialization() {
        val dialog = RootComponent.Config.Dialog(7, threadTopMsgId = 99, isForum = true)
        val queue = RootComponent.Config.ScheduledQueue(7)
        val stack = listOf(RootComponent.Config.Home, dialog, queue)
        val serializer = ListSerializer(RootComponent.Config.serializer())
        val restored = Json.decodeFromString(serializer, Json.encodeToString(serializer, stack))
        assertEquals(stack, restored)
        assertEquals(dialog, restored.dropLast(1).last())
        assertEquals(stack, uniqueStack(restored, queue))
    }

    @Test
    fun lockedScreensLeaveTheRestoredStack() {
        val stack = listOf(
            RootComponent.Config.Home,
            RootComponent.Config.Dialog(7),
            RootComponent.Config.Profile(7),
            RootComponent.Config.ScheduledQueue(7),
            RootComponent.Config.Profile(8),
            RootComponent.Config.Settings(),
        )
        assertEquals(
            listOf(
                RootComponent.Config.Home,
                RootComponent.Config.Profile(8),
                RootComponent.Config.Settings(),
            ),
            withoutLockedConfigs(stack) { it == 7L },
        )
        assertEquals(
            listOf(RootComponent.Config.Home),
            withoutLockedConfigs(listOf(RootComponent.Config.Dialog(7))) { it == 7L },
        )
    }

    @Test
    fun forwardPickerFromLockedChatLeavesTheStackButIncomingShareStays() {
        val forward = RootComponent.Config.Recipients(
            RecipientRequest(fromChatId = 7L, messageIds = listOf(11)),
        )
        val share = RootComponent.Config.Recipients(RecipientRequest())
        assertEquals(
            listOf(RootComponent.Config.Home, share),
            withoutLockedConfigs(
                listOf(RootComponent.Config.Home, forward, share),
            ) { it == 7L },
        )
    }
}
