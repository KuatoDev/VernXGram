package org.monogram.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderIconSettingsTest {
    @Test
    fun storedIconsResolveOnlyForTheirAccountAndCustomFolders() {
        val entries = mapOf<String, Any>(
            folderIconKey(100L, 7) to FolderIcon.Groups.name,
            folderIconKey(100L, 8) to FolderIcon.Favorite.name,
            folderIconKey(200L, 7) to FolderIcon.Campaign.name,
            folderIconKey(100L, 0) to FolderIcon.Person.name,
            folderIconKey(100L, -1) to FolderIcon.Lock.name,
            folderIconKey(100L, 9) to "NoSuchIcon",
            "unrelated" to FolderIcon.Tag.name,
        )
        assertEquals(
            mapOf(7 to FolderIcon.Groups, 8 to FolderIcon.Favorite),
            parseFolderIcons(entries, 100L),
        )
        assertEquals(mapOf(7 to FolderIcon.Campaign), parseFolderIcons(entries, 200L))
        assertEquals(emptyMap<Int, FolderIcon>(), parseFolderIcons(entries, 300L))
    }

    @Test
    fun defaultIconIsForum() {
        assertEquals(FolderIcon.Forum, FolderIcon.entries.first())
    }
}
