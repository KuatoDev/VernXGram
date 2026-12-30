package id.vern.zetagram.feature.folders

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.feature.folders.ui.showFolderTags

class FolderTagsPremiumGateTest {
    @Test
    fun folderTagsHideOnlyForKnownFreeAccount() {
        assertFalse(showFolderTags(premium = false, tagsEnabled = false))
        assertTrue(showFolderTags(premium = true, tagsEnabled = false))
        // Unknown status must not hide the door from a Premium user.
        assertTrue(showFolderTags(premium = null, tagsEnabled = false))
        // An already-enabled value stays visible so it can be turned off.
        assertTrue(showFolderTags(premium = false, tagsEnabled = true))
    }
}
