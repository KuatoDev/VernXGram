package id.vern.zetagram.feature.chats.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.NearbyPeer
import id.vern.zetagram.core.models.NearbyResult
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.ui.CurrentLocationFix
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.core.ui.currentLocationFix
import id.vern.zetagram.feature.chats.R
import kotlinx.coroutines.launch
import id.vern.zetagram.network.http.MediaRepository
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** How long "make me visible" publishes this account, in seconds. */
private const val NEARBY_VISIBLE_SECONDS = 3600

/**
 * Oldest sheet fix a toggle may reuse when a fresh fix fails: the point
 * this sheet just loaded with, still where the device is.
 */
private const val NEARBY_FIX_REUSE_MS = 90_000L

private sealed interface NearbyLoadState {
    data object NeedPermission : NearbyLoadState
    data object Locating : NearbyLoadState
    data object LocationUnavailable : NearbyLoadState
    data class Failed(val message: String) : NearbyLoadState
    data class Loaded(val result: NearbyResult) : NearbyLoadState
}

/**
 * People Nearby: nearby users and geo groups from `contacts.getLocated`,
 * fed with the device's real location after the user grants permission.
 * Nothing is requested from the server before that grant.
 */
@Composable
internal fun NearbySheet(
    mediaRepository: MediaRepository?,
    loadNearby: suspend (Double, Double, Int?, Int?) -> Outcome<NearbyResult>,
    onDismiss: () -> Unit,
    onOpenChat: (PeerId) -> Unit,
    accountKey: String = "",
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var retryKey by remember { mutableIntStateOf(0) }
    // The confirmed visibility expiry survives the sheet, keyed by
    // account: a read-only load may omit peerSelfLocated, and the
    // switch must still read back what the server last confirmed.
    val visiblePrefs = remember(context) {
        context.getSharedPreferences("people_nearby", Context.MODE_PRIVATE)
    }
    val visiblePrefKey = "self_expires:$accountKey"
    var visible by remember(accountKey) {
        mutableStateOf(
            accountKey.isNotEmpty() &&
                visiblePrefs.getLong(visiblePrefKey, 0L) > System.currentTimeMillis() / 1000,
        )
    }
    var visibleBusy by remember { mutableStateOf(false) }
    var loadState by remember { mutableStateOf<NearbyLoadState>(NearbyLoadState.Locating) }
    var toggleError by remember { mutableStateOf<String?>(null) }
    var toggleLocationUnavailable by remember { mutableStateOf(false) }
    var lastFix by remember { mutableStateOf<Pair<CurrentLocationFix, Long>?>(null) }

    fun persistVisibleExpiry(expiresSeconds: Long) {
        if (accountKey.isEmpty()) return
        visiblePrefs.edit().apply {
            if (expiresSeconds > System.currentTimeMillis() / 1000) {
                putLong(visiblePrefKey, expiresSeconds)
            } else {
                remove(visiblePrefKey)
            }
        }.apply()
    }

    /**
     * Applies a server result. [requested] is the toggle the user asked
     * for, or null for a read-only load. Turning visible on counts only
     * when the server confirms a future expiry; anything else is a
     * named failure, never a silent bounce back to off.
     */
    fun applyResult(result: NearbyResult, requested: Boolean?) {
        val nowSeconds = System.currentTimeMillis() / 1000
        val selfExpires = result.selfExpires?.toLong()
        when {
            selfExpires != null -> {
                visible = selfExpires > nowSeconds
                persistVisibleExpiry(selfExpires)
                if (requested == true && !visible) {
                    toggleError = "nearby_self_not_confirmed"
                } else if (requested == false && visible) {
                    toggleError = "nearby_self_off_not_confirmed"
                }
            }

            requested == true -> {
                visible = false
                persistVisibleExpiry(0L)
                toggleError = "nearby_self_not_confirmed"
            }
            // No peerSelfLocated is not proof the server stopped
            // publishing: OFF counts only when the server reports an
            // expiry at or before now. Until then the switch and the
            // stored expiry stay on and the failure is named.
            requested == false -> {
                toggleError = "nearby_self_off_not_confirmed"
            }
            // Read-only load without peerSelfLocated: keep the stored
            // confirmed state instead of forcing the switch off.
            else -> Unit
        }
        loadState = NearbyLoadState.Loaded(result)
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            retryKey++
        } else {
            loadState = NearbyLoadState.NeedPermission
        }
    }

    LaunchedEffect(retryKey) {
        if (!hasLocationPermission()) {
            loadState = NearbyLoadState.NeedPermission
            return@LaunchedEffect
        }
        loadState = NearbyLoadState.Locating
        toggleError = null
        // Fresh fix only: a stale cached point must not be sent as the
        // device's current location.
        val fix = currentLocationFix(context, allowCached = false)
        if (fix == null) {
            loadState = NearbyLoadState.LocationUnavailable
            return@LaunchedEffect
        }
        lastFix = fix to SystemClock.elapsedRealtime()
        when (
            val result = loadNearby(
                fix.latitude,
                fix.longitude,
                fix.accuracyRadiusMeters,
                null,
            )
        ) {
            // Opening the sheet is read-only: it must not extend the
            // visible window or resurrect a visibility turned off
            // elsewhere. The server answer wins when it reports one;
            // without peerSelfLocated the stored state stands.
            is Outcome.Ok -> applyResult(result.value, requested = null)
            is Outcome.Err -> loadState = NearbyLoadState.Failed(result.message)
        }
    }

    // The caller claims visibleBusy synchronously on tap, so a double
    // tap cannot queue a second toggle before this coroutine starts.
    suspend fun setVisible(next: Boolean) {
        try {
            toggleError = null
            toggleLocationUnavailable = false
            // Turning visibility off must not demand location
            // permission: with permission revoked, the point this
            // sheet already loaded with is enough to ask the server
            // to stop publishing. Turning on still requires it.
            val hasPermission = hasLocationPermission()
            if (!hasPermission && next) {
                loadState = NearbyLoadState.NeedPermission
                return
            }
            // Same fresh, age-bounded fix as the initial load: publishing
            // a stale point would put this account where it no longer is.
            // Only the point this sheet just loaded with may stand in,
            // and only while it is still current. The revoked-permission
            // OFF above is the one exception: it publishes nothing, so
            // the sheet point stands in regardless of age.
            val fix = if (!hasPermission) {
                lastFix?.first
            } else {
                currentLocationFix(context, allowCached = false)
                    ?.also { lastFix = it to SystemClock.elapsedRealtime() }
                    ?: lastFix?.takeIf {
                        SystemClock.elapsedRealtime() - it.second in 0..NEARBY_FIX_REUSE_MS
                    }?.first
            }
            if (fix == null) {
                toggleLocationUnavailable = true
                return
            }
            when (
                val result = loadNearby(
                    fix.latitude,
                    fix.longitude,
                    fix.accuracyRadiusMeters,
                    if (next) NEARBY_VISIBLE_SECONDS else 0,
                )
            ) {
                // The switch reflects what the server confirmed, not the tap.
                is Outcome.Ok -> applyResult(result.value, requested = next)
                // The loaded list and switch stay on screen; only the
                // failure is added, so the user can retry the toggle.
                is Outcome.Err -> toggleError = result.message
            }
        } finally {
            visibleBusy = false
        }
    }

    AppModalSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxHeight(0.92f),
    ) {
        Text(
            text = stringResource(R.string.chats_people_nearby),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        )
        when (val state = loadState) {
            NearbyLoadState.NeedPermission -> Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.chats_nearby_permission),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                ) {
                    Text(text = stringResource(R.string.chats_nearby_allow))
                }
            }

            NearbyLoadState.Locating -> Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
                Text(
                    text = stringResource(R.string.chats_nearby_locating),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            NearbyLoadState.LocationUnavailable -> NearbyFailure(
                message = stringResource(R.string.chats_nearby_location_unavailable),
                detail = null,
                onRetry = { retryKey++ },
            )

            is NearbyLoadState.Failed -> NearbyFailure(
                message = stringResource(R.string.chats_nearby_failed),
                detail = state.message.takeIf { it.isNotBlank() }
                    ?.let { nearbyFailureText(it) },
                onRetry = { retryKey++ },
            )

            is NearbyLoadState.Loaded -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.chats_nearby_visible),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.chats_nearby_visible_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (visibleBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                    }
                    Switch(
                        checked = visible,
                        onCheckedChange = { next ->
                            if (!visibleBusy) {
                                visibleBusy = true
                                scope.launch { setVisible(next) }
                            }
                        },
                        enabled = !visibleBusy,
                    )
                }
                if (toggleLocationUnavailable) {
                    Text(
                        text = stringResource(R.string.chats_nearby_location_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }
                toggleError?.let { failure ->
                    Text(
                        text = stringResource(R.string.chats_nearby_visible_failed) +
                            ": " + nearbyFailureText(failure),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }
                state.result.failures.forEach { failure ->
                    Text(
                        text = stringResource(R.string.chats_nearby_failed) +
                            ": " + nearbyFailureText(failure),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
                    )
                }
                val peers = state.result.peers.distinctBy { it.id.value }
                val people = peers.filter { it.kind == "user" }
                val groups = peers.filter { it.kind != "user" }
                if (people.isEmpty() && groups.isEmpty()) {
                    Text(
                        text = stringResource(R.string.chats_nearby_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                    )
                } else {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f).verticalFadingEdges(listState),
                        state = listState,
                    ) {
                        if (people.isNotEmpty()) {
                            item(key = "people-header", contentType = "header") {
                                NearbySectionHeader(stringResource(R.string.chats_nearby_people))
                            }
                            items(people, key = { it.id.value }, contentType = { "nearby" }) { peer ->
                                NearbyRow(peer, mediaRepository) { onOpenChat(peer.id) }
                            }
                        }
                        if (groups.isNotEmpty()) {
                            item(key = "groups-header", contentType = "header") {
                                NearbySectionHeader(stringResource(R.string.chats_nearby_groups))
                            }
                            items(groups, key = { it.id.value }, contentType = { "nearby" }) { peer ->
                                NearbyRow(peer, mediaRepository) { onOpenChat(peer.id) }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun NearbyFailure(
    message: String,
    detail: String?,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        TextButton(onClick = onRetry, modifier = Modifier.padding(top = 8.dp)) {
            Text(text = stringResource(R.string.chats_search_retry))
        }
    }
}

@Composable
private fun NearbySectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun NearbyRow(
    peer: NearbyPeer,
    mediaRepository: MediaRepository?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val displayTitle = peer.title.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.chats_nearby_unnamed)
        PeerAvatar(
            title = displayTitle,
            size = 48.dp,
            imageFile = mediaRepository?.cachedAvatar(peer.id),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val distance = if (peer.distanceMeters < 1000) {
                stringResource(R.string.chats_nearby_distance_m, peer.distanceMeters)
            } else {
                stringResource(
                    R.string.chats_nearby_distance_km,
                    String.format(Locale.getDefault(), "%.1f", peer.distanceMeters / 1000.0),
                )
            }
            val members = peer.membersCount?.takeIf { it > 0 }?.let {
                pluralStringResource(R.plurals.chats_nearby_members, it, it)
            }
            val username = peer.usernames
                .filter { it.isNotBlank() }
                .ifEmpty { listOfNotNull(peer.username?.takeIf { it.isNotBlank() }) }
                .joinToString(" · ") { "@$it" }
                .takeIf { it.isNotBlank() }
            val expires = peer.expires.takeIf { it > 0 }?.let {
                stringResource(
                    R.string.chats_nearby_expires,
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(it * 1000L)),
                )
            }
            Text(
                text = listOfNotNull(distance, members, username, expires).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Native nearby failure codes rendered in the user's language, without raw ids. */
@Composable
private fun nearbyFailureText(code: String): String = when {
    code == "nearby_peer_no_id" -> stringResource(R.string.chats_nearby_peer_no_id)
    code.startsWith("nearby_user_title_unavailable") ->
        stringResource(R.string.chats_nearby_user_title_unavailable)

    code.startsWith("nearby_group_title_unavailable") ->
        stringResource(R.string.chats_nearby_group_title_unavailable)

    code.startsWith("nearby_channel_title_unavailable") ->
        stringResource(R.string.chats_nearby_channel_title_unavailable)

    code == "nearby_peer_kind_unsupported" ->
        stringResource(R.string.chats_nearby_peer_kind_unsupported)

    code.startsWith("invalid_latitude") ->
        stringResource(R.string.chats_nearby_invalid_latitude)

    code.startsWith("invalid_longitude") ->
        stringResource(R.string.chats_nearby_invalid_longitude)

    code == "nearby_no_peer_list" -> stringResource(R.string.chats_nearby_no_peer_list)
    code == "nearby_self_not_confirmed" ->
        stringResource(R.string.chats_nearby_self_not_confirmed)

    code == "nearby_self_off_not_confirmed" ->
        stringResource(R.string.chats_nearby_self_off_not_confirmed)
    else -> stringResource(R.string.chats_nearby_unknown_failure)
}
