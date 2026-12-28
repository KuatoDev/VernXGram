package org.monogram.core.models

data class BlockedPeer(
    val id: PeerId,
    val title: String,
    val username: String? = null,
    val canUnblock: Boolean = false,
)

data class BlockedPeersPage(
    val peers: List<BlockedPeer>,
    val nextOffset: Int? = null,
)

enum class RichPostingMode {
    Disabled,
    Premium,
    Enabled,
}

data class RichMessagePolicy(
    val posting: RichPostingMode,
    val maxTextLength: Int,
    val maxBlocks: Int,
    val maxDepth: Int,
    val maxMedia: Int,
    val maxTableColumns: Int,
) {
    fun allowsPosting(isPremium: Boolean): Boolean = when (posting) {
        RichPostingMode.Disabled -> false
        RichPostingMode.Premium -> isPremium
        RichPostingMode.Enabled -> true
    }
}
