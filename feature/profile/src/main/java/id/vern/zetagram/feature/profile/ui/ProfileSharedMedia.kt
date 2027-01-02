package id.vern.zetagram.feature.profile.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.ProfileTab
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.MediaPreviewViewer
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.loading.MonogramLoading
import id.vern.zetagram.core.ui.loading.MonogramLoadingInlineSize
import id.vern.zetagram.core.ui.rememberCacheGeneration
import id.vern.zetagram.feature.profile.ProfileComponent
import id.vern.zetagram.feature.profile.ProfilePanel
import id.vern.zetagram.feature.profile.ProfileStore
import id.vern.zetagram.feature.profile.R
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.network.http.legacyPhotoDisplayCacheKey
import id.vern.zetagram.network.http.photoDisplayCacheKey

internal fun LazyListScope.sharedMediaPanel(
    tab: ProfileTab,
    state: ProfileStore.State,
    component: ProfileComponent,
    onOpenMedia: (Message) -> Unit,
) {
    val messages = state.sharedMedia[tab].orEmpty()
    val loading = tab in state.sharedMediaLoading
    if (messages.isEmpty() && loading) {
        item(key = "media-loading") {
            Box(listItemMotion(index = 0)) { PanelLoading() }
        }
        return
    }
    if (messages.isEmpty()) {
        val empty = state.sharedMediaError != null
        item(key = "media-empty") {
            Box(listItemMotion(index = 0)) {
                if (empty) {
                    PanelError(
                        onRetry = { component.onLoadMore(ProfilePanel.SharedMedia(tab)) },
                    )
                } else {
                    PanelEmpty(stringResource(R.string.profile_panel_empty))
                }
            }
        }
        return
    }
    when (tab) {
        ProfileTab.MEDIA, ProfileTab.GIFS -> {
            val rowCount = (messages.size + 2) / 3
            items(
                count = rowCount,
                key = { rowIndex -> "media-row:${messages[rowIndex * 3].id.id}" },
                contentType = { "media-row" },
            ) { rowIndex ->
                val start = rowIndex * 3
                val end = minOf(start + 3, messages.size)
                val countInRow = end - start
                Row(
                    modifier = listItemMotion(index = rowIndex)
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (idx in start until end) {
                        val message = messages[idx]
                        MediaGridCell(
                            message = message,
                            repository = component.mediaRepository,
                            onClick = { onOpenMedia(message) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(3 - countInRow) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        else -> {
            itemsIndexed(
                items = messages,
                key = { _, message -> "media:${message.id.id}" },
                contentType = { _, _ -> "media-file-row" },
            ) { index, message ->
                SettingsTile(
                    modifier = listItemMotion(index = index),
                    icon = panelIcon(ProfilePanel.SharedMedia(tab)) ?: Icons.Outlined.Description,
                    title = message.fileName ?: message.text?.lines()?.firstOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: java.text.DateFormat.getDateInstance(
                            java.text.DateFormat.MEDIUM,
                        ).format(java.util.Date(message.date * 1000L)),
                    subtitle = messageSubtitle(message),
                    iconColor = MaterialTheme.colorScheme.primary,
                    position = itemPosition(index, messages.size),
                    onClick = { onOpenMedia(message) },
                )
            }
        }
    }
    item(key = "media-more") {
        Box(listItemMotion(index = 0)) {
            PanelLoadMore(
                loading = loading,
                end = tab in state.sharedMediaEnd,
                onLoadMore = { component.onLoadMore(ProfilePanel.SharedMedia(tab)) },
            )
        }
    }
}

@Composable
private fun MediaGridCell(
    message: Message,
    repository: MediaRepository?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayKey = message.mediaCacheKey?.let(::photoDisplayCacheKey)
    val legacyKey = message.mediaCacheKey?.let(::legacyPhotoDisplayCacheKey)
    val cacheGeneration = rememberCacheGeneration(
        remember(repository, displayKey, message.thumbCacheKey, message.mediaCacheKey) {
            repository?.cacheGeneration(
                listOfNotNull(
                    displayKey, legacyKey, message.thumbCacheKey, message.mediaCacheKey
                ),
            )
        },
    )
    var file by remember(message.id.id, message.mediaCacheKey, repository) {
        mutableStateOf<java.io.File?>(null)
    }
    LaunchedEffect(message.id.id, message.mediaCacheKey, cacheGeneration, repository) {
        val repo = repository ?: return@LaunchedEffect
        val cachedDisplay = withContext(Dispatchers.IO) {
            displayKey?.let { repo.cachedFile(it) }
                ?: legacyKey?.let { repo.cachedFile(it) }
        }
        if (cachedDisplay != null) {
            file = cachedDisplay
            return@LaunchedEffect
        }
        val cachedThumb = withContext(Dispatchers.IO) {
            message.thumbCacheKey?.let { repo.cachedFile(it) }
                ?: message.mediaCacheKey?.let { repo.cachedFile(it) }
        }
        if (cachedThumb != null) file = cachedThumb
        val next = withContext(Dispatchers.IO) {
            when (val display = repo.ensureLocalMessageDisplay(message, MediaPriority.VISIBLE)) {
                is Outcome.Ok -> {
                    display.value
                }

                is Outcome.Err -> {
                    when (val thumb = repo.ensureLocalMessageThumb(message, MediaPriority.THUMB)) {
                        is Outcome.Ok -> thumb.value
                        is Outcome.Err -> null
                    }
                }
            }
        }
        if (next != null) file = next
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val resolved = file
        if (resolved != null) {
            AsyncImage(
                model = resolved,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            MonogramLoading(size = MonogramLoadingInlineSize)
        }
    }
}

@Composable
private fun messageSubtitle(message: Message): String? {
    val size = message.fileSize?.takeIf { it > 0 }?.let { formatFileSize(it) }
    val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
        .format(java.util.Date(message.date * 1000L))
    return listOfNotNull(size, date).joinToString(" · ").ifBlank { null }
}

private fun formatFileSize(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (unit == 0) "${value.toLong()} ${units[unit]}" else String.format(
        "%.1f %s", value, units[unit]
    )
}

/** Full-screen viewer for a shared-media row, reusing the app-wide preview surface. */
@Composable
internal fun ProfileMediaViewer(
    message: Message,
    repository: MediaRepository?,
    onDismiss: () -> Unit,
) {
    val cacheKey = message.mediaCacheKey.orEmpty()
    val video = message.mediaKind == "video"
    var fullFile by remember(cacheKey, repository) { mutableStateOf<java.io.File?>(null) }
    var preview by remember(cacheKey, repository) { mutableStateOf<java.io.File?>(null) }
    var loading by remember(cacheKey, video) { mutableStateOf(!video) }
    var failed by remember(cacheKey) { mutableStateOf(false) }
    var attempt by remember(cacheKey) { mutableIntStateOf(0) }
    LaunchedEffect(cacheKey, repository, attempt) {
        val repo = repository ?: return@LaunchedEffect
        val (cachedFull, cachedPreview) = withContext(Dispatchers.IO) {
            repo.cachedFile(cacheKey) to (
                repo.cachedFile(photoDisplayCacheKey(cacheKey))
                    ?: repo.cachedFile(legacyPhotoDisplayCacheKey(cacheKey))
                    ?: message.thumbCacheKey?.let { repo.cachedFile(it) }
                )
        }
        if (cachedPreview != null && preview == null) preview = cachedPreview
        if (cachedFull != null) {
            fullFile = cachedFull
            loading = false
            return@LaunchedEffect
        }
        if (video) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        failed = false
        when (
            val result = repo.ensureLocalMessageMedia(
                message,
                MediaPriority.USER,
                explicitDownload = message.mediaKind == "document",
            )
        ) {
            is Outcome.Ok -> fullFile = result.value
            else -> failed = true
        }
        loading = false
    }
    val stream = remember(cacheKey, repository, fullFile) {
        if (video && fullFile == null) repository?.createMessageDataSourceFactory(message) else null
    }
    MediaPreviewViewer(
        file = fullFile ?: preview,
        uri = if (video && fullFile == null) {
            Uri.parse("telegram://media/${message.id.chatId.value}/${message.id.id}")
        } else {
            null
        },
        forceVideo = video,
        videoDataSourceFactory = stream,
        contentDescription = stringResource(
            if (video) R.string.profile_media_video else R.string.profile_media_photo,
        ),
        caption = message.text,
        loading = loading,
        failed = failed,
        onRetry = { attempt++ },
        stateKey = "${message.id.chatId.value}:${message.id.id}",
        onDismiss = onDismiss,
        sourceChatId = message.id.chatId.value,
    )
}

private fun itemPosition(
    index: Int,
    size: Int,
): ItemPosition = when {
    size <= 1 -> ItemPosition.STANDALONE
    index == 0 -> ItemPosition.TOP
    index == size - 1 -> ItemPosition.BOTTOM
    else -> ItemPosition.MIDDLE
}
