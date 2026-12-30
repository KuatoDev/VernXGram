package id.vern.zetagram.feature.profile.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.components.gridItemMotion
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.CHANNEL_PEER_OFFSET
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.EmojiStatusOption
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.components.EmojiStatusMark
import id.vern.zetagram.core.ui.R as CoreR
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.feature.profile.ProfileExtrasStore
import id.vern.zetagram.feature.profile.R
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.MediaRepository
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.AppDatePickerDialog

/**
 * The extras half of Edit profile: one card per category, each editor
 * applying its intent immediately, exactly as the old dialog did. Only the
 * presentation changed.
 */
@Composable
internal fun ProfileExtrasSection(
    state: ProfileExtrasStore.State,
    mediaRepository: MediaRepository?,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    LaunchedEffect(Unit) {
        onIntent(ProfileExtrasStore.Intent.Refresh)
    }
    val download by DownloadSettings.state.collectAsStateWithLifecycle()
    // Emoji status and name/profile colors require Telegram Premium, so a
    // known-free account gets no door to them at all; an unknown status
    // keeps them visible rather than hiding them from a Premium user.
    val premiumExtrasVisible = profilePremiumExtrasVisible(download.premium)
    val extras = state.extras
    Column(modifier = Modifier.fillMaxWidth()) {
        if (state.loading && !state.loaded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        state.error?.let { error ->
            val actionKey = state.errorActionKey
            AppAlertDialog(
                onDismissRequest = {
                    onIntent(ProfileExtrasStore.Intent.ClearError)
                },
                title = {
                    Text(
                        stringResource(
                            if (actionKey == null) {
                                R.string.profile_panel_error
                            } else {
                                R.string.profile_extras_error_action_title
                            },
                        ),
                    )
                },
                text = {
                    Text(
                        editErrorBody(
                            message = error,
                            premiumAction = actionKey?.let { extrasActionLabel(it) },
                        ),
                    )
                },
                confirmButton = {},
                dismissButton = if (actionKey == null) {
                    {
                        TextButton(
                            onClick = {
                                onIntent(ProfileExtrasStore.Intent.Refresh)
                            },
                        ) {
                            Text(stringResource(R.string.profile_extras_retry))
                        }
                    }
                } else {
                    null
                },
            )
        }
        if (premiumExtrasVisible) EmojiStatusEditor(state, mediaRepository, onIntent)
        BirthdayEditor(state, onIntent)
        PersonalChannelEditor(state, mediaRepository, onIntent)
        ProfileMusicEditor(state, onIntent)
        if (premiumExtrasVisible) {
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
        }
        UsernamesEditor(state, onIntent)
        ProfileVideoEditor(state, onIntent)
    }
}

/** The editor category a busyKey belongs to, for naming a failed action. */
@Composable
private fun extrasActionLabel(actionKey: String): String = stringResource(
    when {
        actionKey == "emoji-status" -> R.string.profile_extras_emoji_status
        actionKey == "birthday" -> R.string.profile_extras_birthday
        actionKey == "personal-channel" -> R.string.profile_extras_personal_channel
        actionKey.startsWith("music:") -> R.string.profile_extras_profile_music
        actionKey == "name-color" -> R.string.profile_extras_name_color
        actionKey == "profile-color" -> R.string.profile_extras_profile_color
        actionKey.startsWith("username:") -> R.string.profile_extras_usernames
        actionKey == "profile-video" -> R.string.profile_extras_profile_video
        else -> R.string.profile_edit
    },
)

@Composable
private fun NotSetText() {
    Text(
        stringResource(R.string.profile_extras_not_set),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SelectedCheckBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .border(2.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(11.dp),
        )
    }
}

@Composable
private fun EmojiStatusEditor(
    state: ProfileExtrasStore.State,
    mediaRepository: MediaRepository?,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    EditProfileCard(title = stringResource(R.string.profile_extras_emoji_status)) {
        Column {
            val currentId = state.extras?.emojiStatusDocumentId
            val currentCollectible = state.extras?.emojiStatusCollectibleId
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (currentId != null) {
                    EmojiMark(
                        documentId = currentId,
                        mediaRepository = mediaRepository,
                        size = 32,
                    )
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
                    NotSetText()
                }
            }
            Spacer(Modifier.height(12.dp))
            if (state.loaded && state.emojiStatusOptions.isEmpty()) {
                Text(
                    stringResource(R.string.profile_extras_emoji_status_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val gridState = rememberLazyGridState()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 264.dp).verticalFadingEdges(gridState),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        state.emojiStatusOptions,
                        key = { _, option ->
                            "${option.documentId}:${option.collectibleId ?: 0}"
                        },
                    ) { index, option ->
                        EmojiStatusCell(
                            modifier = gridItemMotion(index = index),
                            option = option,
                            selected = option.documentId == currentId &&
                                option.collectibleId == currentCollectible,
                            enabled = state.busyKey == null,
                            mediaRepository = mediaRepository,
                            onClick = {
                                onIntent(
                                    ProfileExtrasStore.Intent.SetEmojiStatus(option),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiStatusCell(
    modifier: Modifier = Modifier,
    option: EmojiStatusOption,
    selected: Boolean,
    enabled: Boolean,
    mediaRepository: MediaRepository?,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.large)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            )
            .border(
                width = if (selected) 2.dp else 0.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                },
                shape = MaterialTheme.shapes.large,
            )
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        EmojiMark(documentId = option.documentId, mediaRepository = mediaRepository, size = 32)
        if (selected) {
            SelectedCheckBadge(modifier = Modifier.align(Alignment.BottomEnd))
        }
    }
}

/**
 * One custom emoji glyph. While its file is still downloading the cell
 * shows a small spinner, and a glyph that cannot be fetched shows a
 * muted emoji outline, so a cell is never a silent empty box.
 */
@Composable
private fun EmojiMark(documentId: Long, mediaRepository: MediaRepository?, size: Int) {
    var file by remember(mediaRepository, documentId) { mutableStateOf<File?>(null) }
    var settled by remember(mediaRepository, documentId) { mutableStateOf(false) }
    LaunchedEffect(mediaRepository, documentId) {
        val repo = mediaRepository
        if (repo == null) {
            settled = true
            return@LaunchedEffect
        }
        file = withContext(Dispatchers.IO) { repo.cachedFile("emoji:$documentId") }
        if (file == null) {
            val result = repo.ensureCustomEmoji(documentId, MediaPriority.IDLE)
            if (result is Outcome.Ok) file = result.value
        }
        settled = true
    }
    Box(modifier = Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        when {
            file != null -> EmojiStatusMark(file = file, size = size.dp)
            !settled -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )

            else -> Icon(
                imageVector = Icons.Outlined.EmojiEmotions,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size((size * 3 / 4).dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthdayEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    EditProfileCard(title = stringResource(R.string.profile_extras_birthday)) {
        Column {
            val extras = state.extras
            val day = extras?.birthdayDay
            val month = extras?.birthdayMonth
            val year = extras?.birthdayYear
            var showPicker by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(enabled = state.busyKey == null) { showPicker = true }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Cake,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                if (day != null && month != null) {
                    Text(
                        text = birthdayLabel(day, month, year),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Box(modifier = Modifier.weight(1f)) { NotSetText() }
                }
                if (state.busyKey == "birthday") {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                }
            }
            if (day != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedClearButton(
                    enabled = state.busyKey == null,
                    onClick = {
                        onIntent(ProfileExtrasStore.Intent.SetBirthday(0, 0, null))
                    },
                )
            }
            if (showPicker) {
                BirthdayPickerDialog(
                    day = day,
                    month = month,
                    year = year,
                    onDismiss = { showPicker = false },
                    onPick = { pickedDay, pickedMonth, pickedYear ->
                        showPicker = false
                        onIntent(
                            ProfileExtrasStore.Intent.SetBirthday(
                                pickedDay,
                                pickedMonth,
                                pickedYear,
                            ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun OutlinedClearButton(enabled: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.profile_extras_clear))
    }
}

private fun birthdayLabel(day: Int, month: Int, year: Int?): String {
    val date = runCatching { LocalDate.of(year ?: 2000, month, day) }.getOrNull()
        ?: return "$day/$month"
    val formatter = if (year != null) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
    } else {
        DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())
    }
    return date.format(formatter)
}

/**
 * The date the birthday picker opens on. A 29 February birthday saved
 * without a year opens on 29 February of the most recent leap year in a
 * non-leap year, never on today; the year stays unsaved unless the user
 * turns the year switch on.
 */
internal fun birthdayPickerInitialDate(
    day: Int?,
    month: Int?,
    year: Int?,
    today: LocalDate,
): LocalDate {
    if (day == null || month == null) return today
    if (year != null) {
        return runCatching { LocalDate.of(year, month, day) }.getOrDefault(today)
    }
    runCatching { LocalDate.of(today.year, month, day) }
        .getOrNull()
        ?.let { return it }
    var candidateYear = today.year
    while (!java.time.Year.isLeap(candidateYear.toLong())) candidateYear--
    return runCatching { LocalDate.of(candidateYear, month, day) }
        .getOrDefault(today)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthdayPickerDialog(
    day: Int?,
    month: Int?,
    year: Int?,
    onDismiss: () -> Unit,
    onPick: (Int, Int, Int?) -> Unit,
) {
    val initial = remember(day, month, year) {
        birthdayPickerInitialDate(day, month, year, LocalDate.now())
    }
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = initial
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli(),
    )
    var includeYear by remember(year) { mutableStateOf(year != null) }
    AppDatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = dateState.selectedDateMillis ?: return@TextButton
                    val picked = java.time.Instant.ofEpochMilli(millis)
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                    onPick(
                        picked.dayOfMonth,
                        picked.monthValue,
                        picked.year.takeIf { includeYear },
                    )
                },
            ) {
                Text(stringResource(R.string.profile_extras_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.profile_edit_cancel))
            }
        },
    ) {
        // The dialog caps its height at the stock picker height, so the
        // year row below the calendar only fits by scrolling; without it
        // the row is squeezed and its switch draws over the buttons.
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            DatePicker(state = dateState, showModeToggle = false)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.profile_extras_birthday_year),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = includeYear, onCheckedChange = { includeYear = it })
            }
        }
    }
}

@Composable
private fun PersonalChannelEditor(
    state: ProfileExtrasStore.State,
    mediaRepository: MediaRepository?,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    EditProfileCard(title = stringResource(R.string.profile_extras_personal_channel)) {
        Column {
            val currentId = state.extras?.personalChannelId
            val currentPeerId = currentId?.let { -(CHANNEL_PEER_OFFSET + it) }
            val selectedChat = state.channelCandidates.firstOrNull { chat ->
                chat.id.value == currentPeerId
            }
            val unknownChannel = stringResource(R.string.profile_unknown_channel)
            val currentLabel = selectedChat?.title?.takeIf { it.isNotBlank() }
                ?: state.extras?.personalChannelTitle?.takeIf { it.isNotBlank() }
                ?: unknownChannel
            if (currentId == null) {
                NotSetText()
            } else {
                Text(
                    text = currentLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            var query by remember { mutableStateOf("") }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(stringResource(R.string.profile_manage_search))
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(
                                    CoreR.string.search_close,
                                ),
                            )
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.loaded && state.channelCandidates.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.profile_extras_personal_channel_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val listState = rememberLazyListState()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp).verticalFadingEdges(listState),
                state = listState,
            ) {
                if (query.isBlank()) {
                    item(key = "personal-channel-none", contentType = "personal-channel") {
                        PeerPickerRow(
                            modifier = listItemMotion(index = 0),
                            title = stringResource(
                                R.string.profile_extras_personal_channel_none,
                            ),
                            selected = currentId == null,
                            multiSelect = false,
                            enabled = state.busyKey == null,
                            showAvatar = false,
                            onClick = {
                                onIntent(
                                    ProfileExtrasStore.Intent.SetPersonalChannel(0L),
                                )
                            },
                        )
                    }
                }
                if (query.isBlank() && currentPeerId != null && selectedChat == null) {
                    item(key = "personal-channel-current", contentType = "personal-channel") {
                        PeerPickerRow(
                            modifier = listItemMotion(index = 0),
                            title = currentLabel,
                            subtitle = stringResource(R.string.profile_kind_channel),
                            selected = true,
                            multiSelect = false,
                            enabled = state.busyKey == null,
                            onClick = {
                                onIntent(
                                    ProfileExtrasStore.Intent.SetPersonalChannel(
                                        currentPeerId,
                                    ),
                                )
                            },
                        )
                    }
                }
                itemsIndexed(
                    state.channelCandidates.filter { chat ->
                        query.isBlank() || chat.title.contains(query, ignoreCase = true)
                    },
                    key = { _, chat -> chat.id.value },
                    contentType = { _, _ -> "personal-channel" },
                ) { index, chat ->
                    val selected = currentId != null &&
                        chat.id.value == -(CHANNEL_PEER_OFFSET + currentId)
                    val (avatarFile, avatarPreview) =
                        rememberChannelAvatar(chat, mediaRepository)
                    PeerPickerRow(
                        modifier = listItemMotion(index = index),
                        title = chat.title.ifBlank { unknownChannel },
                        subtitle = stringResource(R.string.profile_kind_channel),
                        selected = selected,
                        multiSelect = false,
                        enabled = state.busyKey == null,
                        avatarFile = avatarFile,
                        avatarPreviewBytes = avatarPreview,
                        onClick = {
                            onIntent(
                                ProfileExtrasStore.Intent.SetPersonalChannel(chat.id.value),
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * A channel candidate's avatar, the ForwardPicker way: the cached file
 * when there is one, otherwise the real avatar is downloaded through
 * ensureLocalAvatar, with the stripped preview shown meanwhile.
 */
@Composable
private fun rememberChannelAvatar(
    chat: Chat,
    mediaRepository: MediaRepository?,
): Pair<File?, ByteArray?> {
    val cacheGeneration = mediaRepository?.cacheGeneration?.collectAsState()?.value ?: 0L
    val key = peerAvatarCacheKey(chat.id, chat.photoCacheKey)
    val avatarFile = rememberEnsuredFile(
        generation = cacheGeneration,
        identity = Triple(mediaRepository, chat.id.value, key),
        resolve = {
            mediaRepository?.cachedFile(key)
        },
        ensure = {
            val repo = mediaRepository ?: return@rememberEnsuredFile null
            when (val result = repo.ensureLocalAvatar(chat.id, key)) {
                is Outcome.Ok -> result.value
                is Outcome.Err -> null
            }
        },
    )
    val avatarPreview = rememberStrippedPreview(Triple(mediaRepository, chat.id, key)) {
        mediaRepository?.peerInlineThumbJpeg(chat.id, key)
    }
    return avatarFile to avatarPreview
}

@Composable
private fun ProfileMusicEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    EditProfileCard(title = stringResource(R.string.profile_extras_profile_music)) {
        Column {
            val current = state.extras?.savedMusic
            if (current == null) {
                NotSetText()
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
                Spacer(Modifier.height(8.dp))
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

@OptIn(ExperimentalLayoutApi::class)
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
    EditProfileCard(title = title) {
        Column {
            if (collectibleAccentColor != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(collectibleAccentColor or 0xFF000000.toInt()))
                            .border(
                                width = 3.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (backgroundEmojiId != null) {
                            EmojiMark(
                                documentId = backgroundEmojiId,
                                mediaRepository = mediaRepository,
                                size = 26,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.profile_extras_color_collectible),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = color == null && collectibleAccentColor == null,
                    onClick = { onPick(null, null) },
                    enabled = !busy,
                    label = {
                        Text(stringResource(R.string.profile_extras_color_default))
                    },
                    leadingIcon = if (color == null && collectibleAccentColor == null) {
                        {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.height(44.dp),
                )
                PeerColorPalette.forEach { (id, swatch) ->
                    ColorSwatch(
                        swatch = swatch,
                        selected = color == id,
                        enabled = !busy,
                        onClick = { onPick(id, backgroundEmojiId) },
                    ) {
                        if (color == id && backgroundEmojiId != null) {
                            EmojiMark(
                                documentId = backgroundEmojiId,
                                mediaRepository = mediaRepository,
                                size = 26,
                            )
                        }
                    }
                }
            }
            // A collectible accent is RGB, not a palette id: background changes are
            // only offered for a palette color, never by resending the accent value.
            if (color != null && collectibleAccentColor == null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.profile_extras_color_background),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(8.dp))
                if (backgroundEmojis.isEmpty()) {
                    Text(
                        stringResource(R.string.profile_extras_color_background_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val gridState2 = rememberLazyGridState()
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(6),
                        state = gridState2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 192.dp).verticalFadingEdges(gridState2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(
                            backgroundEmojis,
                            key = { _, emojiId -> emojiId },
                        ) { index, emojiId ->
                            val selected = emojiId == backgroundEmojiId
                            Box(
                                modifier = gridItemMotion(index = index)
                                    .aspectRatio(1f)
                                    .clip(MaterialTheme.shapes.large)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    )
                                    .border(
                                        width = if (selected) 2.dp else 0.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        },
                                        shape = MaterialTheme.shapes.large,
                                    )
                                    .selectable(
                                        selected = selected,
                                        enabled = !busy,
                                        role = Role.RadioButton,
                                        onClick = { onPick(color, emojiId) },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                EmojiMark(
                                    documentId = emojiId,
                                    mediaRepository = mediaRepository,
                                    size = 32,
                                )
                                if (selected) {
                                    SelectedCheckBadge(
                                        modifier = Modifier.align(Alignment.BottomEnd),
                                    )
                                }
                            }
                        }
                    }
                }
                if (backgroundEmojiId != null) {
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.OutlinedButton(
                        onClick = { onPick(color, null) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(
                                R.string.profile_extras_color_background_clear,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    swatch: Color,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    // The badge sits on the unclipped outer box: inside the circle's clip
    // its corner was cut off by the CircleShape.
    Box(modifier = Modifier.size(44.dp)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(swatch)
                .border(
                    width = if (selected) 3.dp else 0.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    shape = CircleShape,
                )
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
        if (selected) {
            SelectedCheckBadge(modifier = Modifier.align(Alignment.BottomEnd))
        }
    }
}

@Composable
private fun UsernamesEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    EditProfileCard(title = stringResource(R.string.profile_extras_usernames)) {
        Column {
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
                                ProfileExtrasStore.Intent.SetUsernameActive(
                                    row.username,
                                    active,
                                ),
                            )
                        },
                        enabled = state.busyKey == null,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileVideoEditor(
    state: ProfileExtrasStore.State,
    onIntent: (ProfileExtrasStore.Intent) -> Unit,
) {
    EditProfileCard(title = stringResource(R.string.profile_extras_profile_video)) {
        Column {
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
                                .query(
                                    uri,
                                    arrayOf(OpenableColumns.DISPLAY_NAME),
                                    null,
                                    null,
                                    null,
                                )
                                ?.use { cursor ->
                                    val index = cursor.getColumnIndex(
                                        OpenableColumns.DISPLAY_NAME,
                                    )
                                    if (index >= 0 && cursor.moveToFirst()) {
                                        cursor.getString(index)
                                    } else {
                                        null
                                    }
                                }?.substringAfterLast('/')?.ifBlank { null }
                                ?: "profile.mp4"
                            val safeName = displayName.replace(
                                Regex("[^A-Za-z0-9._-]"),
                                "_",
                            )
                            val dest = File(
                                context.cacheDir,
                                "profile-video-${System.nanoTime()}-$safeName",
                            )
                            val stream = context.contentResolver.openInputStream(uri)
                                ?: error("Could not open the selected video")
                            stream.use { input ->
                                dest.outputStream().use { output ->
                                    input.copyTo(output)
                                }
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
            Button(
                onClick = {
                    picker.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.VideoOnly,
                        ),
                    )
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(R.string.profile_extras_profile_video_pick))
            }
            copyError?.let { message ->
                AppAlertDialog(
                    onDismissRequest = { copyError = null },
                    title = {
                        Text(
                            stringResource(
                                R.string.profile_extras_error_video_title,
                            ),
                        )
                    },
                    text = {
                        Text(
                            editErrorBody(
                                message = message,
                                premiumAction = stringResource(
                                    R.string.profile_extras_profile_video,
                                ),
                            ),
                        )
                    },
                    confirmButton = {},
                )
            }
        }
    }
}

/** Premium-only profile extras show unless the account is known to be free. */
internal fun profilePremiumExtrasVisible(premium: Boolean?): Boolean = premium != false
