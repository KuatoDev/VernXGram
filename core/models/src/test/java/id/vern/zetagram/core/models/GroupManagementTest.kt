package id.vern.zetagram.core.models

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupManagementTest {
    private fun state(
        kind: String,
        creator: Boolean = false,
        left: Boolean = false,
        isAdmin: Boolean = false,
        rights: GroupAdminRights = GroupAdminRights(),
        banned: GroupBannedRights = GroupBannedRights(),
        defaultBanned: GroupBannedRights = GroupBannedRights(),
    ) = GroupManagementState(
        kind = kind,
        selfId = PeerId(1),
        creator = creator,
        left = left,
        isAdmin = isAdmin,
        adminRights = rights,
        bannedRights = banned,
        defaultBannedRights = defaultBanned,
    )

    @Test
    fun plainMegagroupMemberFollowsDefaultPermissionsBothWays() {
        val member = state("group")
        assertTrue(member.canAddMembers)
        assertTrue(member.canChangeInfo)
        assertTrue(member.canChangeAbout)
        assertFalse(member.canRemoveMembers)
        assertFalse(member.canAddAdmins)
        assertFalse(member.canEditDefaultRestrictions)
        assertFalse(member.canToggleForum)
        assertFalse(member.canTransferOwnership)
        val closed = state(
            "group",
            defaultBanned = GroupBannedRights(changeInfo = true, inviteUsers = true),
        )
        assertFalse(closed.canAddMembers)
        assertFalse(closed.canChangeInfo)
        assertFalse(closed.canChangeAbout)
        assertFalse(closed.hasAnyManagement)
        val restricted = state(
            "group",
            banned = GroupBannedRights(changeInfo = true, inviteUsers = true),
        )
        assertFalse(restricted.canAddMembers)
        assertFalse(restricted.canChangeInfo)
        assertFalse(restricted.canChangeAbout)
    }

    @Test
    fun broadcastMemberHasNoManagement() {
        assertFalse(state("channel").hasAnyManagement)
    }

    @Test
    fun basicGroupMemberFollowsDefaultPermissionsBothWays() {
        val member = state("chat")
        assertTrue(member.canChangeInfo)
        assertTrue(member.canChangeAbout)
        assertTrue(member.canAddMembers)
        assertFalse(member.canRemoveMembers)
        assertFalse(member.canAddAdmins)
        assertFalse(member.canEditDefaultRestrictions)
        val closed = state(
            "chat",
            defaultBanned = GroupBannedRights(changeInfo = true, inviteUsers = true),
        )
        assertFalse(closed.canChangeInfo)
        assertFalse(closed.canChangeAbout)
        assertFalse(closed.canAddMembers)
        val restricted = state(
            "chat",
            banned = GroupBannedRights(changeInfo = true, inviteUsers = true),
        )
        assertFalse(restricted.canChangeInfo)
        assertFalse(restricted.canAddMembers)
        val admin = state(
            "chat",
            isAdmin = true,
            rights = GroupAdminRights(changeInfo = true, inviteUsers = true),
            defaultBanned = GroupBannedRights(changeInfo = true, inviteUsers = true),
        )
        assertTrue(admin.canChangeInfo)
        assertTrue(admin.canChangeAbout)
        assertTrue(admin.canAddMembers)
        assertTrue(admin.canRemoveMembers)
        assertFalse(admin.canAddAdmins)
        assertFalse(admin.canRestrictMembers)
    }

    @Test
    fun adminRightsGateEachOption() {
        val admin = state(
            "group",
            isAdmin = true,
            rights = GroupAdminRights(changeInfo = true, banUsers = true),
        )
        assertTrue(admin.canChangeInfo)
        assertTrue(admin.canChangeAbout)
        assertTrue(admin.canRemoveMembers)
        assertTrue(admin.canRestrictMembers)
        assertTrue(admin.canEditDefaultRestrictions)
        assertFalse(admin.canAddAdmins)
        assertFalse(admin.canSetPublicUsername)
        assertFalse(admin.canToggleForum)
    }

    @Test
    fun creatorHasEveryOptionForKind() {
        val mega = state("group", creator = true)
        assertTrue(mega.hasAnyManagement)
        assertTrue(mega.canToggleForum)
        assertTrue(mega.canTransferOwnership)
        assertTrue(mega.canSetPublicUsername)
        val basic = state("chat", creator = true)
        assertTrue(basic.canAddAdmins)
        assertFalse(basic.canToggleForum)
        assertFalse(basic.canSetPublicUsername)
        assertTrue(basic.canEditDefaultRestrictions)
    }

    @Test
    fun leftMemberHasNoManagement() {
        assertFalse(state("group", creator = true, left = true).hasAnyManagement)
    }
}
