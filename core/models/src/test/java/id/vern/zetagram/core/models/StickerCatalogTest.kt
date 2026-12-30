package id.vern.zetagram.core.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerCatalogTest {
    @Test
    fun packKeepsAccessHashForSetFetch() {
        val pack = StickerPack(
            id = 9L,
            title = "Cats",
            shortName = "cats",
            count = 3,
            isEmoji = false,
            previewDocumentIds = listOf(42L),
            accessHash = 11L,
        )
        assertEquals(11L, pack.accessHash)
        assertEquals(listOf(42L), pack.previewDocumentIds)
    }

    @Test
    fun premiumPackHidesOnlyForKnownFreeAccount() {
        val premium = StickerPack(
            id = 1L,
            title = "Premium",
            shortName = "premium",
            count = 2,
            isEmoji = false,
            previewDocumentIds = listOf(10L, 11L),
            premiumDocumentIds = listOf(10L, 11L),
        )
        assertTrue(premium.premiumOnly)
        assertTrue(premium.hidesForFree(knownPremium = false))
        assertFalse(premium.hidesForFree(knownPremium = true))
        // Unknown status must not hide the pack from a Premium user.
        assertFalse(premium.hidesForFree(knownPremium = null))
        assertEquals(emptyList<Long>(), premium.sendableDocumentIds(knownPremium = false))
        assertEquals(listOf(10L, 11L), premium.sendableDocumentIds(knownPremium = null))
    }

    @Test
    fun mixedAndUnknownPacksStayVisibleForFreeAccount() {
        val mixed = StickerPack(
            id = 2L,
            title = "Mixed",
            shortName = "mixed",
            count = 2,
            isEmoji = false,
            previewDocumentIds = listOf(20L, 21L),
            premiumDocumentIds = listOf(21L),
        )
        assertFalse(mixed.hidesForFree(knownPremium = false))
        assertEquals(listOf(20L), mixed.sendableDocumentIds(knownPremium = false))
        assertTrue(mixed.isPremiumDocument(21L))
        assertFalse(mixed.isPremiumDocument(20L))

        val catalogRow = mixed.copy(premiumDocumentIds = null)
        assertFalse(catalogRow.premiumOnly)
        assertFalse(catalogRow.hidesForFree(knownPremium = false))
        assertEquals(listOf(20L, 21L), catalogRow.sendableDocumentIds(knownPremium = false))

        val free = mixed.copy(premiumDocumentIds = emptyList())
        assertFalse(free.hidesForFree(knownPremium = false))
        assertEquals(listOf(20L, 21L), free.sendableDocumentIds(knownPremium = false))
    }

    @Test
    fun catalogNotModifiedIsEmpty() {
        val catalog = StickerCatalog(hash = 7L, notModified = true)
        assertTrue(catalog.notModified)
        assertTrue(catalog.sets.isEmpty())
        val list = StickerList(hash = 1L, notModified = false, documentIds = listOf(5L))
        assertFalse(list.notModified)
        assertEquals(1, list.documentIds.size)
    }
}
