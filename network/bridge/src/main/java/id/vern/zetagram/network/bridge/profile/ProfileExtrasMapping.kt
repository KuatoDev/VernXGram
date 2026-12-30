package id.vern.zetagram.network.bridge.profile

import id.vern.zetagram.core.models.AccountUsername
import id.vern.zetagram.core.models.EmojiStatusOption
import id.vern.zetagram.core.models.FavoriteSticker
import id.vern.zetagram.core.models.ManagedStickerPack
import id.vern.zetagram.core.models.ProfileMusicTrack
import id.vern.zetagram.core.models.SavedGif
import id.vern.zetagram.core.models.SelfProfileExtras

internal fun uniffi.monogram_mtproto.ManagedStickerPackDto.toModel(): ManagedStickerPack =
    ManagedStickerPack(
        pack = pack.toModel(),
        archived = archived,
        installed = installed,
        premium = premium,
    )

internal fun uniffi.monogram_mtproto.FavoriteStickerDto.toModel(): FavoriteSticker =
    FavoriteSticker(documentId = documentId, alt = alt, premium = premium)

internal fun uniffi.monogram_mtproto.EmojiStatusOptionDto.toModel(): EmojiStatusOption =
    EmojiStatusOption(
        documentId = documentId,
        collectibleId = collectibleId,
        until = until,
    )

internal fun uniffi.monogram_mtproto.ProfileMusicTrackDto.toModel(): ProfileMusicTrack =
    ProfileMusicTrack(
        documentId = documentId,
        title = title,
        performer = performer,
        duration = duration,
    )

internal fun uniffi.monogram_mtproto.SavedGifDto.toSavedGifModel(): SavedGif = SavedGif(
    documentId = documentId,
    cacheKey = cacheKey,
    thumbCacheKey = thumbCacheKey,
    width = width,
    height = height,
    size = size,
)

internal fun uniffi.monogram_mtproto.SelfProfileExtrasDto.toModel(): SelfProfileExtras =
    SelfProfileExtras(
        birthdayDay = birthdayDay,
        birthdayMonth = birthdayMonth,
        birthdayYear = birthdayYear,
        personalChannelId = personalChannelId,
        personalChannelTitle = personalChannelTitle,
        savedMusic = savedMusic?.toModel(),
        emojiStatusDocumentId = emojiStatusDocumentId,
        emojiStatusCollectibleId = emojiStatusCollectibleId,
        nameColor = nameColor,
        nameBackgroundEmojiId = nameBackgroundEmojiId,
        nameCollectibleAccentColor = nameCollectibleAccentColor,
        profileColor = profileColor,
        profileBackgroundEmojiId = profileBackgroundEmojiId,
        profileCollectibleAccentColor = profileCollectibleAccentColor,
        usernames = usernames.map { row ->
            AccountUsername(
                username = row.username,
                active = row.active,
                editable = row.editable,
            )
        },
    )
