package id.vern.xgram

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.vern.xgram.core.ui.ExpressiveDefaults
import id.vern.xgram.core.ui.components.verticalFadingEdges

internal const val ONBOARDING_VERSION = 1

/**
 * First-run gate. An already authorized install never sees onboarding: the
 * caller marks it completed instead, so updating the app cannot put a
 * welcome screen in front of a working session.
 */
internal fun onboardingShouldShow(completedVersion: Int, startOnHome: Boolean): Boolean =
    !startOnHome && completedVersion < ONBOARDING_VERSION

internal object OnboardingStore {
    private const val PREFS = "monogram_onboarding"
    private const val KEY_COMPLETED_VERSION = "completed_version"

    fun isCompleted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_COMPLETED_VERSION, 0) >= ONBOARDING_VERSION

    fun shouldShow(context: Context, startOnHome: Boolean): Boolean =
        onboardingShouldShow(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_COMPLETED_VERSION, 0),
            startOnHome,
        )

    fun markCompleted(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_COMPLETED_VERSION, ONBOARDING_VERSION)
            .apply()
    }
}

private fun mediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun permissionGranted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun notificationsGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        permissionGranted(context, Manifest.permission.POST_NOTIFICATIONS)

private fun mediaGranted(context: Context): Boolean {
    if (mediaPermissions().all { permissionGranted(context, it) }) return true
    // Android 14+ partial grant: the attach gallery already works with it.
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        permissionGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun OnboardingScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    // Bumped after every system permission answer so rows re-read grant state.
    var permissionRefresh by remember { mutableIntStateOf(0) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissionRefresh++ }

    BackHandler(enabled = step > 0) { step = 0 }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step > 0) {
                    val back = stringResource(R.string.onboarding_cd_back)
                    IconButton(onClick = { step = 0 }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = back)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onFinished) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .verticalFadingEdges().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(24.dp))
                if (step == 0) {
                    WelcomeStep()
                } else {
                    PermissionsStep(
                        notificationsGranted = remember(permissionRefresh) {
                            notificationsGranted(context)
                        },
                        mediaGranted = remember(permissionRefresh) { mediaGranted(context) },
                        onAllowNotifications = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            )
                        },
                        onAllowMedia = { permissionLauncher.launch(mediaPermissions()) },
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
            Button(
                onClick = { if (step == 0) step = 1 else onFinished() },
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .height(56.dp),
                shapes = ExpressiveDefaults.largeButtonShapes(),
            ) {
                Text(
                    stringResource(
                        if (step == 0) {
                            R.string.onboarding_continue
                        } else {
                            R.string.onboarding_get_started
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.Forum,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
    Spacer(modifier = Modifier.height(28.dp))
    Text(
        stringResource(R.string.onboarding_welcome_title),
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        stringResource(R.string.onboarding_welcome_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(32.dp))
    InfoRow(
        icon = Icons.Outlined.VpnKey,
        title = stringResource(R.string.onboarding_welcome_sign_in_title),
        body = stringResource(R.string.onboarding_welcome_sign_in_body),
    )
    Spacer(modifier = Modifier.height(20.dp))
    InfoRow(
        icon = Icons.Outlined.Tune,
        title = stringResource(R.string.onboarding_welcome_optional_title),
        body = stringResource(R.string.onboarding_welcome_optional_body),
    )
}

@Composable
private fun PermissionsStep(
    notificationsGranted: Boolean,
    mediaGranted: Boolean,
    onAllowNotifications: () -> Unit,
    onAllowMedia: () -> Unit,
) {
    Text(
        stringResource(R.string.onboarding_permissions_title),
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        stringResource(R.string.onboarding_permissions_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(32.dp))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PermissionRow(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.onboarding_notifications_title),
            body = stringResource(R.string.onboarding_notifications_body),
            granted = notificationsGranted,
            onAllow = onAllowNotifications,
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
    PermissionRow(
        icon = Icons.Outlined.PhotoLibrary,
        title = stringResource(R.string.onboarding_media_title),
        body = stringResource(R.string.onboarding_media_body),
        granted = mediaGranted,
        onAllow = onAllowMedia,
    )
    Spacer(modifier = Modifier.height(24.dp))
    Text(
        stringResource(R.string.onboarding_permissions_note),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, body: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(28.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    body: String,
    granted: Boolean,
    onAllow: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (granted) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.onboarding_allowed),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                TextButton(onClick = onAllow) {
                    Text(stringResource(R.string.onboarding_allow))
                }
            }
        }
    }
}
