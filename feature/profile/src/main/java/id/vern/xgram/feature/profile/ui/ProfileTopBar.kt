package id.vern.xgram.feature.profile.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import id.vern.xgram.feature.profile.R
import id.vern.xgram.core.ui.AppAnimatedContent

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
    val enterFade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val enterScale = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val exitFade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val exitScale = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    TopAppBar(
        windowInsets = WindowInsets.statusBars,
        title = {
            AppAnimatedContent(
                targetState = !atTop && !title.isNullOrBlank(),
                transitionSpec = {
                    (fadeIn(enterFade) + scaleIn(initialScale = 0.98f, animationSpec = enterScale))
                        .togetherWith(
                            fadeOut(exitFade) + scaleOut(targetScale = 0.98f, animationSpec = exitScale),
                        )
                },
                label = "profileBarTitle",
            ) { showTitle ->
                if (showTitle) {
                    Text(
                        text = title.orEmpty(),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
                            id.vern.xgram.core.ui.R.string.call_voice_action,
                        ),
                    )
                }
                IconButton(onClick = onVideoCall) {
                    Icon(
                        imageVector = Icons.Outlined.Videocam,
                        contentDescription = stringResource(
                            id.vern.xgram.core.ui.R.string.call_video_action,
                        ),
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}
