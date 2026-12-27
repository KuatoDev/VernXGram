package org.monogram.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchIndexTest {
    private val titles = mapOf(
        R.string.settings_title to "Settings",
        R.string.settings_storage_chats to "Chats",
        R.string.settings_message_text_size to "Message text size",
        R.string.settings_line_spacing to "Line spacing",
        R.string.settings_devices to "Devices",
        R.string.settings_passkeys to "Passkeys",
        R.string.settings_data to "Data and Storage",
        R.string.settings_cache to "Media cache",
        R.string.settings_proxy to "Proxy",
        R.string.settings_notifications to "Notifications and Sounds",
        R.string.settings_notifications_sound to "Sound",
        R.string.settings_premium to "Telegram Premium",
        R.string.settings_archive to "Archive Settings",
    )

    private fun resolved(
        updatesEnabled: Boolean = true,
        debugNotifications: Boolean = true,
        logsEnabled: Boolean = true,
        debugStatsEnabled: Boolean = true,
    ): List<ResolvedSettingsSearchEntry> =
        settingsSearchIndex(
            updatesEnabled = updatesEnabled,
            debugNotifications = debugNotifications,
            logsEnabled = logsEnabled,
            debugStatsEnabled = debugStatsEnabled,
        ).map { entry ->
            ResolvedSettingsSearchEntry(
                entry = entry,
                title = titles[entry.titleRes] ?: "",
                subtitle = entry.subtitleRes?.let { titles[it] ?: "" },
                path = entry.pathRes.map { titles[it] ?: "" },
            )
        }

    @Test
    fun fontFindsTextSizeOnAppearance() {
        val results = filterSettingsSearch(resolved(), "font")
        assertTrue(results.isNotEmpty())
        assertEquals(R.string.settings_message_text_size, results.first().entry.titleRes)
        assertEquals(SettingsPage.Appearance, results.first().entry.page)
    }

    @Test
    fun biometricFindsPasskeys() {
        val results = filterSettingsSearch(resolved(), "biometric")
        assertEquals(R.string.settings_passkeys, results.first().entry.titleRes)
        assertEquals(SettingsPage.Passkeys, results.first().entry.page)
    }

    @Test
    fun backupAndCloudFindDataAndStorage() {
        for (query in listOf("backup", "cloud")) {
            val results = filterSettingsSearch(resolved(), query)
            assertEquals(R.string.settings_data, results.first().entry.titleRes)
            assertEquals(SettingsPage.Data, results.first().entry.page)
        }
    }

    @Test
    fun everyTokenMustMatchAndTitleMatchesRankFirst() {
        val results = filterSettingsSearch(resolved(), "notification sound")
        assertTrue(results.isNotEmpty())
        assertTrue(results.all { it.entry.page != SettingsPage.Proxy })
        val sound = filterSettingsSearch(resolved(), "sound")
        assertEquals(R.string.settings_notifications_sound, sound.first().entry.titleRes)
    }

    @Test
    fun premiumAndArchiveFindTheirPages() {
        val premium = filterSettingsSearch(resolved(), "premium")
        assertEquals(R.string.settings_premium, premium.first().entry.titleRes)
        assertEquals(SettingsPage.Premium, premium.first().entry.page)
        val archive = filterSettingsSearch(resolved(), "archive")
        assertEquals(R.string.settings_archive, archive.first().entry.titleRes)
        assertEquals(SettingsPage.Archive, archive.first().entry.page)
        val keepFolders = filterSettingsSearch(resolved(), "keep archived folders")
        assertEquals(
            R.string.settings_archive_keep_folders,
            keepFolders.first().entry.titleRes,
        )
        assertEquals(SettingsPage.Archive, keepFolders.first().entry.page)
        val unarchive = filterSettingsSearch(resolved(), "unarchive swipe")
        assertEquals(
            R.string.settings_archive_no_unarchive_swipe,
            unarchive.first().entry.titleRes,
        )
    }

    @Test
    fun blankAndUnknownQueriesMatchNothing() {
        assertTrue(filterSettingsSearch(resolved(), "").isEmpty())
        assertTrue(filterSettingsSearch(resolved(), "   ").isEmpty())
        assertTrue(filterSettingsSearch(resolved(), "zzzznope").isEmpty())
    }

    @Test
    fun buildGatedRowsOnlyAppearWhenPresent() {
        val without = resolved(
            updatesEnabled = false,
            debugNotifications = false,
            logsEnabled = false,
            debugStatsEnabled = false,
        ).map { it.entry.titleRes }
        assertTrue(R.string.settings_update_check !in without)
        assertTrue(R.string.settings_notifications_debug !in without)
        assertTrue(R.string.settings_logs !in without)
        assertTrue(R.string.settings_debug_stats !in without)
        val withAll = resolved().map { it.entry.titleRes }
        assertTrue(R.string.settings_update_check in withAll)
        assertTrue(R.string.settings_notifications_debug in withAll)
        assertTrue(R.string.settings_logs in withAll)
        assertTrue(R.string.settings_debug_stats in withAll)
    }

    @Test
    fun everyEntryHasSettingsRootedPathAndUniqueResultKey() {
        val entries = resolved()
        assertTrue(entries.all { it.entry.pathRes.firstOrNull() == R.string.settings_title })
        val keys = entries.map {
            "${it.entry.page}:${it.entry.titleRes}:${it.entry.pathRes.joinToString("/")}"
        }
        assertEquals(keys.size, keys.toSet().size)
    }
}
