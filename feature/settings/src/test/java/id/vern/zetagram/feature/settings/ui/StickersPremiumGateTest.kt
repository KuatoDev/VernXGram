package id.vern.zetagram.feature.settings.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import id.vern.zetagram.core.models.FavoriteSticker
import id.vern.zetagram.core.models.ManagedStickerPack
import id.vern.zetagram.core.models.StickerPack

class StickersPremiumGateTest {
    private fun pack(id: Long, premium: Boolean) = ManagedStickerPack(
        pack = StickerPack(
            id = id,
            title = "Pack $id",
            shortName = "pack$id",
            count = 1,
            isEmoji = false,
        ),
        premium = premium,
    )

    @Test
    fun premiumPacksHideOnlyForKnownFreeAccount() {
        val packs = listOf(pack(1L, premium = false), pack(2L, premium = true))
        assertEquals(listOf(1L), packs.visibleFor(isPremium = false).map { it.pack.id })
        assertEquals(listOf(1L, 2L), packs.visibleFor(isPremium = true).map { it.pack.id })
        // Unknown status must not hide the pack from a Premium user.
        assertEquals(listOf(1L, 2L), packs.visibleFor(isPremium = null).map { it.pack.id })
    }

    @Test
    fun premiumFavoritesHideOnlyForKnownFreeAccount() {
        val stickers = listOf(
            FavoriteSticker(documentId = 1L),
            FavoriteSticker(documentId = 2L, premium = true),
        )
        assertEquals(listOf(1L), stickers.visibleStickersFor(isPremium = false).map { it.documentId })
        assertEquals(listOf(1L, 2L), stickers.visibleStickersFor(isPremium = null).map { it.documentId })
    }
}
