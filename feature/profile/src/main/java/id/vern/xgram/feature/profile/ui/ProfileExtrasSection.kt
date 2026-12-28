package id.vern.xgram.feature.profile.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.xgram.core.common.Outcome
import id.vern.xgram.core.models.CHANNEL_PEER_OFFSET
import id.vern.xgram.core.models.EmojiStatusOption
import id.vern.xgram.core.models.UploadItem
import id.vern.xgram.core.ui.components.EmojiStatusMark
import id.vern.xgram.core.ui.R as CoreR
import id.vern.xgram.core.ui.components.PeerPickerRow
import id.vern.xgram.core.ui.components.SearchField
import id.vern.xgram.feature.profile.ProfileExtrasStore
import id.vern.xgram.feature.profile.R
import id.vern.xgram.network.http.MediaPriority
import id.vern.xgram.network.http.MediaRepository
import java.io.File

@Composable
internal fun ProfileExtrasSection(
    state: ProfileExtrasStore.State,
    mediaRepository: MediaRepository?,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    LaunchedEffect(Unit) {
        onIntent(ProfileExtrasStore.Intent.Refresh)
    }
    val extras = state.extras
    Column(modifier = Modifier.fillMaxWidth()) {
        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        state.error?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = { onIntent(ProfileExtrasStore.Intent.Refresh) }) {
                Text(stringResource(R.string.profile_extras_retry))
            }
        }
        EmojiStatusEditor(state, mediaRepository, onIntent)
        BirthdayEditor(state, onIntent)
        PersonalChannelEditor(state, onIntent)
        ProfileMusicEditor(state, onIntent)
        ColorEditor(
            title = stringResource(R.string.profile_extras_name_color),
            color = extras?.nameColor,
            backgroundEmojiId = extras?.nameBackgroundEmojiId,
            collectibleAccentColor = extras?.nameCollectibleAccentColor,
            backgroundEmojis = state.backgroundEmojis,
            busy = state.busyKey == "name-color",
            mediaRepository = mediaRepository,
            onPick = { color, background ->
                onIntent(
                    ProfileExtrasStore.Intent.SetProfileColor(
                        forProfile = false,
                        color = color,
                        backgroundEmojiId = background,
                    ),
                )
            },
        )
        ColorEditor(
            title = stringResource(R.string.profile_extras_profile_color),
            color = extras?.profileColor,
            backgroundEmojiId = extras?.profileBackgroundEmojiId,
            collectibleAccentColor = extras?.profileCollectibleAccentColor,
            backgroundEmojis = state.backgroundEmojis,
            busy = state.busyKey == "profile-color",
            mediaRepository = mediaRepository,
            onPick = { color, background ->
                onIntent(
                    ProfileExtrasStore.Intent.SetProfileColor(
                        forProfile = true,
                        color = color,
                        backgroundEmojiId = background,
                    ),
                )
            },
        )
        UsernamesEditor(state, onIntent)
        ProfileVideoEditor(state, onIntent)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(20.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun EmojiStatusEditor(
    state: ProfileExtrasStore.State,
    mediaRepository: MediaRepository?,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    SectionTitle(stringResource(R.string.profile_extras_emoji_status))
    val currentId = state.extras?.emojiStatusDocumentId
    val currentCollectible = state.extras?.emojiStatusCollectibleId
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (currentId != null) {
            EmojiMark(documentId = currentId, mediaRepository = mediaRepository, size = 32)
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    onIntent(ProfileExtrasStore.Intent.SetEmojiStatus(null))
                },
                enabled = state.busyKey == null,
            ) {
                Text(stringResource(R.string.profile_extras_clear))
            }
        } else {
            Text(
                stringResource(R.string.profile_extras_not_set),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (state.loaded && state.emojiStatusOptions.isEmpty()) {
        Text(
            stringResource(R.string.profile_extras_emoji_status_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 48.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                state.emojiStatusOptions,
                key = { "${it.documentId}:${it.collectibleId ?: 0}" },
            ) { option ->
                EmojiStatusCell(
                    option = option,
                    selected = option.documentId == currentId &&
                        option.collectibleId == currentCollectible,
                    enabled = state.busyKey == null,
                    mediaRepository = mediaRepository,
                    onClick = {
                        onIntent(ProfileExtrasStore.Intent.SetEmojiStatus(option))
                    },
                )
            }
        }
    }
}

@Composable
private fun EmojiStatusCell(
    option: EmojiStatusOption,
    selected: Boolean,
    enabled: Boolean,
    mediaRepository: MediaRepository?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            )
            .border(
                width = if (selected) 2.dp else 0.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                },
                shape = MaterialTheme.shapes.medium,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        EmojiMark(documentId = option.documentId, mediaRepository = mediaRepository, size = 36)
    }
}

@Composable
private fun EmojiMark(documentId: Long, mediaRepository: MediaRepository?, size: Int) {
    var file by remember(mediaRepository, documentId) { mutableStateOf<File?>(null) }
    LaunchedEffect(mediaRepository, documentId) {
        val repo = mediaRepository ?: return@LaunchedEffect
        file = repo.cachedFile("emoji:$documentId")
        if (file == null) {
            val result = repo.ensureCustomEmoji(documentId, MediaPriority.IDLE)
            if (result is Outcome.Ok) file = result.value
        }
    }
    EmojiStatusMark(file = file, size = size.dp)
}

@Composable
private fun BirthdayEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    SectionTitle(stringResource(R.string.profile_extras_birthday))
    val extras = state.extras
    var day by remember(extras?.birthdayDay) {
        mutableStateOf(extras?.birthdayDay?.toString().orEmpty())
    }
    var month by remember(extras?.birthdayMonth) {
        mutableStateOf(extras?.birthdayMonth?.toString().orEmpty())
    }
    var year by remember(extras?.birthdayYear) {
        mutableStateOf(extras?.birthdayYear?.toString().orEmpty())
    }
    var invalid by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = day,
            onValueChange = { day = it.filter(Char::isDigit).take(2) },
            label = { Text(stringResource(R.string.profile_extras_birthday_day)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = month,
            onValueChange = { month = it.filter(Char::isDigit).take(2) },
            label = { Text(stringResource(R.string.profile_extras_birthday_month)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = year,
            onValueChange = { year = it.filter(Char::isDigit).take(4) },
            label = { Text(stringResource(R.string.profile_extras_birthday_year)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1.4f),
        )
    }
    if (invalid) {
        Text(
            stringResource(R.string.profile_extras_birthday_invalid),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
        if (extras?.birthdayDay != null) {
            TextButton(
                onClick = {
                    onIntent(ProfileExtrasStore.Intent.SetBirthday(0, 0, null))
                },
                enabled = state.busyKey == null,
            ) {
                Text(stringResource(R.string.profile_extras_clear))
            }
        }
        TextButton(
            onClick = {
                val dayValue = day.toIntOrNull()
                val monthValue = month.toIntOrNull()
                val yearValue = year.takeIf { it.isNotBlank() }?.toIntOrNull()
                val yearValid = year.isBlank() || (yearValue != null && yearValue in 1900..2100)
                if (dayValue == null || dayValue !in 1..31 ||
                    monthValue == null || monthValue !in 1..12 || !yearValid
                ) {
                    invalid = true
                } else {
                    invalid = false
                    onIntent(
                        ProfileExtrasStore.Intent.SetBirthday(dayValue, monthValue, yearValue),
                    )
                }
            },
            enabled = state.busyKey == null,
        ) {
            if (state.busyKey == "birthday") {
                CircularProgressIndicator(modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(R.string.profile_extras_save))
        }
    }
}

@Composable
private fun PersonalChannelEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    SectionTitle(stringResource(R.string.profile_extras_personal_channel))
    val currentId = state.extras?.personalChannelId
    val currentPeerId = currentId?.let { -(CHANNEL_PEER_OFFSET + it) }
    val selectedChat = state.channelCandidates.firstOrNull { chat ->
        chat.id.value == currentPeerId
    }
    val unknownChannel = stringResource(R.string.profile_unknown_channel)
    val currentLabel = selectedChat?.title?.takeIf { it.isNotBlank() }
        ?: state.extras?.personalChannelTitle?.takeIf { it.isNotBlank() }
        ?: unknownChannel
    Text(
        text = if (currentId == null) {
            stringResource(R.string.profile_extras_not_set)
        } else {
            currentLabel
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    var query by remember { mutableStateOf("") }
    SearchField(
        query = query,
        onQueryChanged = { query = it },
        placeholder = stringResource(R.string.profile_manage_search),
        closeLabel = stringResource(CoreR.string.search_close),
    )
    if (state.loaded && state.channelCandidates.isEmpty()) {
        Text(
            stringResource(R.string.profile_extras_personal_channel_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 384.dp),
    ) {
        if (query.isBlank()) {
            item(key = "personal-channel-none", contentType = "personal-channel") {
                PeerPickerRow(
                    title = stringResource(
                        R.string.profile_extras_personal_channel_none,
                    ),
                    selected = currentId == null,
                    multiSelect = false,
                    enabled = state.busyKey == null,
                    showAvatar = false,
                    onClick = {
                        onIntent(ProfileExtrasStore.Intent.SetPersonalChannel(0L))
                    },
                )
            }
        }
        if (query.isBlank() && currentPeerId != null && selectedChat == null) {
            item(key = "personal-channel-current", contentType = "personal-channel") {
                PeerPickerRow(
                    title = currentLabel,
                    subtitle = stringResource(R.string.profile_kind_channel),
                    selected = true,
                    multiSelect = false,
                    enabled = state.busyKey == null,
                    onClick = {
                        onIntent(
                            ProfileExtrasStore.Intent.SetPersonalChannel(currentPeerId),
                        )
                    },
                )
            }
        }
        items(
            state.channelCandidates.filter { chat ->
                query.isBlank() || chat.title.contains(query, ignoreCase = true)
            },
            key = { it.id.value },
            contentType = { "personal-channel" },
        ) { chat ->
            val selected = currentId != null &&
                chat.id.value == -(CHANNEL_PEER_OFFSET + currentId)
            PeerPickerRow(
                title = chat.title.ifBlank { unknownChannel },
                subtitle = stringResource(R.string.profile_kind_channel),
                selected = selected,
                multiSelect = false,
                enabled = state.busyKey == null,
                onClick = {
                    onIntent(ProfileExtrasStore.Intent.SetPersonalChannel(chat.id.value))
                },
            )
        }
    }
}

@Composable
private fun ProfileMusicEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    SectionTitle(stringResource(R.string.profile_extras_profile_music))
    val current = state.extras?.savedMusic
    if (current == null) {
        Text(
            stringResource(R.string.profile_extras_not_set),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.MusicNote, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    current.title.ifBlank {
                        stringResource(R.string.profile_extras_music_untitled)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (current.performer.isNotBlank()) {
                    Text(
                        current.performer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = {
                    onIntent(
                        ProfileExtrasStore.Intent.SetProfileMusic(
                            current.documentId,
                            unsave = true,
                        ),
                    )
                },
                enabled = state.busyKey == null,
            ) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = stringResource(
                        R.string.profile_extras_profile_music_remove,
                    ),
                )
            }
        }
    }
    if (state.loaded && state.musicCandidates.isEmpty()) {
        Text(
            stringResource(R.string.profile_extras_profile_music_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    state.musicCandidates.forEach { track ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            Icon(Icons.Outlined.MusicNote, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title.ifBlank {
                        stringResource(R.string.profile_extras_music_untitled)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (track.performer.isNotBlank()) {
                    Text(
                        track.performer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = {
                    onIntent(
                        ProfileExtrasStore.Intent.SetProfileMusic(
                            track.documentId,
                            unsave = false,
                        ),
                    )
                },
                enabled = state.busyKey == null,
            ) {
                if (state.busyKey == "music:${track.documentId}") {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                } else {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = stringResource(
                            R.string.profile_extras_profile_music_add,
                        ),
                    )
                }
            }
        }
    }
}

private val PeerColorPalette = listOf(
    0 to Color(0xFFE17076),
    1 to Color(0xFFFAA774),
    2 to Color(0xFFA695E7),
    3 to Color(0xFF7BC862),
    4 to Color(0xFF6EC9CB),
    5 to Color(0xFF65AADD),
    6 to Color(0xFFEE7AAE),
)

@Composable
private fun ColorEditor(
    title: String,
    color: Int?,
    backgroundEmojiId: Long?,
    collectibleAccentColor: Int?,
    backgroundEmojis: List<Long>,
    busy: Boolean,
    mediaRepository: MediaRepository?,
    onPick: (Int?, Long?) -> Unit,
) {
    SectionTitle(title)
    if (collectibleAccentColor != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(Color(collectibleAccentColor or 0xFF000000.toInt()))
                    .border(
                        width = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.small,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (backgroundEmojiId != null) {
                    EmojiMark(
                        documentId = backgroundEmojiId,
                        mediaRepository = mediaRepository,
                        size = 24,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.profile_extras_color_collectible),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = color == null && collectibleAccentColor == null,
            onClick = { onPick(null, null) },
            enabled = !busy,
            label = { Text(stringResource(R.string.profile_extras_color_default)) },
        )
        PeerColorPalette.forEach { (id, swatch) ->
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(swatch)
                    .border(
                        width = if (color == id) 3.dp else 0.dp,
                        color = if (color == id) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Transparent
                        },
                        shape = MaterialTheme.shapes.small,
                    )
                    .clickable(enabled = !busy) { onPick(id, backgroundEmojiId) },
                contentAlignment = Alignment.Center,
            ) {
                if (color == id && backgroundEmojiId != null) {
                    EmojiMark(
                        documentId = backgroundEmojiId,
                        mediaRepository = mediaRepository,
                        size = 24,
                    )
                }
            }
        }
    }
    // A collectible accent is RGB, not a palette id: background changes are
    // only offered for a palette color, never by resending the accent value.
    if (color != null && collectibleAccentColor == null) {
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.profile_extras_color_background),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (backgroundEmojis.isEmpty()) {
            Text(
                stringResource(R.string.profile_extras_color_background_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 48.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 192.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(backgroundEmojis, key = { it }) { emojiId ->
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                if (emojiId == backgroundEmojiId) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            )
                            .border(
                                width = if (emojiId == backgroundEmojiId) 2.dp else 0.dp,
                                color = if (emojiId == backgroundEmojiId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                },
                                shape = MaterialTheme.shapes.medium,
                            )
                            .clickable(enabled = !busy) { onPick(color, emojiId) },
                        contentAlignment = Alignment.Center,
                    ) {
                        EmojiMark(
                            documentId = emojiId,
                            mediaRepository = mediaRepository,
                            size = 36,
                        )
                    }
                }
            }
        }
        if (backgroundEmojiId != null) {
            TextButton(
                onClick = { onPick(color, null) },
                enabled = !busy,
            ) {
                Text(stringResource(R.string.profile_extras_color_background_clear))
            }
        }
    }
}

@Composable
private fun UsernamesEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    SectionTitle(stringResource(R.string.profile_extras_usernames))
    val usernames = state.extras?.usernames.orEmpty()
    if (state.loaded && usernames.isEmpty()) {
        Text(
            stringResource(R.string.profile_extras_usernames_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    usernames.forEachIndexed { index, row ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("@${row.username}", style = MaterialTheme.typography.bodyLarge)
                if (!row.editable) {
                    Text(
                        stringResource(R.string.profile_extras_username_collectible),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = {
                    onIntent(
                        ProfileExtrasStore.Intent.MoveUsername(row.username, up = true),
                    )
                },
                enabled = state.busyKey == null && index > 0,
            ) {
                Icon(
                    Icons.Outlined.ArrowUpward,
                    contentDescription = stringResource(
                        R.string.profile_extras_username_move_up,
                    ),
                )
            }
            IconButton(
                onClick = {
                    onIntent(
                        ProfileExtrasStore.Intent.MoveUsername(row.username, up = false),
                    )
                },
                enabled = state.busyKey == null && index < usernames.lastIndex,
            ) {
                Icon(
                    Icons.Outlined.ArrowDownward,
                    contentDescription = stringResource(
                        R.string.profile_extras_username_move_down,
                    ),
                )
            }
            Switch(
                checked = row.active,
                onCheckedChange = { active ->
                    onIntent(
                        ProfileExtrasStore.Intent.SetUsernameActive(row.username, active),
                    )
                },
                enabled = state.busyKey == null,
            )
        }
    }
}

@Composable
private fun ProfileVideoEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    SectionTitle(stringResource(R.string.profile_extras_profile_video))
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var copying by remember { mutableStateOf(false) }
    var copyError by remember { mutableStateOf<String?>(null) }
    val busy = copying || state.busyKey == "profile-video"
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        copying = true
        copyError = null
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = context.contentResolver.getType(uri).orEmpty()
                        .ifBlank { "video/mp4" }
                    val displayName = context.contentResolver
                        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (index >= 0 && cursor.moveToFirst()) {
                                cursor.getString(index)
                            } else {
                                null
                            }
                        }?.substringAfterLast('/')?.ifBlank { null } ?: "profile.mp4"
                    val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val dest = File(context.cacheDir, "profile-video-${System.nanoTime()}-$safeName")
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: error("Could not open the selected video")
                    stream.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (!dest.exists() || dest.length() <= 0L) {
                        dest.delete()
                        error("Could not open the selected video")
                    }
                    UploadItem(
                        path = dest.absolutePath,
                        kind = "video",
                        mimeType = mime,
                        fileName = displayName,
                    )
                }
            }
            copying = false
            picked.onSuccess { item ->
                onIntent(ProfileExtrasStore.Intent.UploadProfileVideo(item))
            }.onFailure { copyError = it.message ?: it.toString() }
        }
    }
    OutlinedButton(
        onClick = {
            picker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
            )
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(stringResource(R.string.profile_extras_profile_video_pick))
    }
    copyError?.let { message ->
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
