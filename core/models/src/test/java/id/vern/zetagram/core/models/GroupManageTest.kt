package id.vern.zetagram.core.models

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupManageTest {
    private fun management(
        kind: String,
        creator: Boolean = false,
        left: Boolean = false,
        isAdmin: Boolean = false,
        rights: GroupAdminRights = GroupAdminRights(),
    ) = GroupManagementState(
        kind = kind,
        selfId = PeerId(1),
        creator = creator,
        left = left,
        isAdmin = isAdmin,
        adminRights = rights,
    )

    @Test
    fun plainMemberGetsNoAdminOptions() {
        val caps = groupManageCapabilities(
            management("group"),
            GroupManageSettings(kind = "group"),
        )
        assertFalse(caps.slowMode)
        assertFalse(caps.antiSpam)
        assertFalse(caps.adminLog)
        assertFalse(caps.bannedLists)
        assertFalse(caps.deleteChat)
        assertTrue(caps.groupCall)
        assertFalse(caps.manageGroupCall)
    }

    @Test
    fun banUsersAdminGetsSlowModeAntiSpamAndBannedLists() {
        val caps = groupManageCapabilities(
            management(
                "group",
                isAdmin = true,
                rights = GroupAdminRights(banUsers = true),
            ),
            GroupManageSettings(kind = "group"),
        )
        assertTrue(caps.slowMode)
        assertTrue(caps.antiSpam)
        assertTrue(caps.bannedLists)
        assertTrue(caps.adminLog)
        assertFalse(caps.contentProtection)
        assertFalse(caps.deleteChat)
    }

    @Test
    fun broadcastCreatorGetsChannelOptions() {
        val caps = groupManageCapabilities(
            management("channel", creator = true, isAdmin = true),
            GroupManageSettings(
                kind = "channel",
                canViewStats = true,
                canViewStarsRevenue = true,
                canDelete = true,
                linkedMonoforumId = PeerId(-1001),
            ),
        )
        assertTrue(caps.signatures)
        assertTrue(caps.linkedDiscussion)
        assertTrue(caps.directMessages)
        assertTrue(caps.contentProtection)
        assertTrue(caps.emojiStatus)
        assertTrue(caps.channelColor)
        assertTrue(caps.statistics)
        assertTrue(caps.stars)
        assertTrue(caps.affiliate)
        assertTrue(caps.giveaway)
        assertTrue(caps.suggestedPosts)
        assertTrue(caps.deleteChat)
        assertFalse(caps.slowMode)
        assertFalse(caps.welcomeMessages)
    }

    @Test
    fun leftMemberGetsNothing() {
        val caps = groupManageCapabilities(
            management("channel", creator = true, left = true),
            GroupManageSettings(kind = "channel", canViewStats = true),
        )
        assertFalse(caps.any)
    }

    @Test
    fun manageLinkedPeersOpensLinkedDiscussionAndDirectMessages() {
        val caps = groupManageCapabilities(
            management(
                "channel",
                isAdmin = true,
                rights = GroupAdminRights(manageLinkedPeers = true),
            ),
            GroupManageSettings(kind = "channel"),
        )
        assertTrue(caps.linkedDiscussion)
        assertTrue(caps.directMessages)
        assertFalse(caps.signatures)
    }

    @Test
    fun defaultMemberChangeInfoOpensHistoryTtlAndReactions() {
        val caps = groupManageCapabilities(
            management("group").copy(
                defaultBannedRights = GroupBannedRights(changeInfo = false),
            ),
            GroupManageSettings(kind = "group"),
        )
        assertTrue(caps.historyTtl)
        assertTrue(caps.availableReactions)
    }

    @Test
    fun bannedFromViewingGetsNothing() {
        val caps = groupManageCapabilities(
            management("channel", creator = true).copy(
                bannedRights = GroupBannedRights(viewMessages = true),
            ),
            GroupManageSettings(kind = "channel"),
        )
        assertFalse(caps.any)
        assertFalse(caps.similarChannels)
        assertFalse(caps.boosts)
    }

    @Test
    fun welcomeNeedsItsOwnRight() {
        val without = groupManageCapabilities(
            management("group", isAdmin = true, rights = GroupAdminRights(banUsers = true)),
            GroupManageSettings(kind = "group"),
        )
        assertFalse(without.welcomeMessages)
        val with = groupManageCapabilities(
            management(
                "group",
                isAdmin = true,
                rights = GroupAdminRights(manageWelcomeMessages = true),
            ),
            GroupManageSettings(kind = "group"),
        )
        assertTrue(with.welcomeMessages)
    }
}
