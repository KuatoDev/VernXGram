package id.vern.zetagram.feature.profile.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import id.vern.zetagram.feature.profile.R
import id.vern.zetagram.core.ui.components.AppTopBar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ProfileTopBar(
    atTop: Boolean,
    title: String?,
    onBack: () -> Unit,
    showCallActions: Boolean = false,
    onVoiceCall: () -> Unit = {},
    onVideoCall: () -> Unit = {},
    showEditAction: Boolean = false,
    onEdit: () -> Unit = {},
) {
    // No title animation: the title appears instantly once the header
    // scrolls away, so two titles never overlap in the bar.
    AppTopBar(
        windowInsets = WindowInsets.statusBars,
        title = {
            if (!atTop && !title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.profile_back),
                )
            }
        },
        actions = {
            if (showEditAction) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.profile_edit),
                    )
                }
            }
            if (showCallActions) {
                IconButton(onClick = onVoiceCall) {
                    Icon(
                        imageVector = Icons.Outlined.Call,
                        contentDescription = stringResource(
                            id.vern.zetagram.core.ui.R.string.call_voice_action,
                        ),
                    )
                }
                IconButton(onClick = onVideoCall) {
                    Icon(
                        imageVector = Icons.Outlined.Videocam,
                        contentDescription = stringResource(
                            id.vern.zetagram.core.ui.R.string.call_video_action,
                        ),
                    )
                }
            }
        },
    )
}
