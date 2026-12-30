package id.vern.zetagram.feature.dialog.ui

import android.content.ClipData
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import id.vern.zetagram.core.ui.components.AppScaffold
import id.vern.zetagram.core.ui.components.AppTopBarScrollLayout
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges
import kotlinx.coroutines.launch
import id.vern.zetagram.core.models.ForumTopicsView
import id.vern.zetagram.core.models.GeoPlace
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.TextEntity
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.models.poll
import id.vern.zetagram.core.models.remapTextEntities
import id.vern.zetagram.core.ui.ForumTopicsViewSettings
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.ifAnimations
import id.vern.zetagram.core.ui.TextToolsSettings
import id.vern.zetagram.core.ui.components.AppSyncProgress
import id.vern.zetagram.core.ui.components.AppSyncStatus
import id.vern.zetagram.core.ui.components.SearchField
import id.vern.zetagram.core.ui.currentLocation
import id.vern.zetagram.core.ui.lastKnownLocation
import id.vern.zetagram.feature.dialog.ArchiveSource
import id.vern.zetagram.feature.dialog.BotPaymentConfirmation
import id.vern.zetagram.feature.dialog.ComposerPanels
import id.vern.zetagram.feature.dialog.DialogComponent
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.feature.dialog.archiveFileName
import id.vern.zetagram.feature.dialog.createArchiveZip
import id.vern.zetagram.feature.dialog.TextToolsAction
import id.vern.zetagram.feature.dialog.canUseTextTools
import id.vern.zetagram.feature.dialog.dialogSyncStatus
import id.vern.zetagram.feature.dialog.sheetScrimKeepsComposerClear
import id.vern.zetagram.feature.dialog.store.DialogTextLanguage
import kotlin.math.roundToInt
import id.vern.zetagram.core.ui.AppAnimatedVisibility

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DialogScreen(
    component: DialogComponent,
    modifier: Modifier,
) {
    val state by component.state.collectAsStateWithLifecycle()
    val topicsViewRevision by ForumTopicsViewSettings.revision.collectAsStateWithLifecycle()
    val topicsView = remember(topicsViewRevision, state.chatId.value) {
        ForumTopicsViewSettings.viewFor(state.chatId.value)
    }
    LaunchedEffect(topicsView, state.isForum, state.threadTopId) {
        if (topicsView == ForumTopicsView.Tabs && state.inForumTopic) {
            component.onLoadTopics()
        }
    }
    val mediaTitleHolder = LocalChatTitleHolder.current
    SideEffect { mediaTitleHolder?.value = state.title }
    val receiptHolder = LocalReadReceiptHolder.current
    val resources = LocalResources.current
    SideEffect {
        receiptHolder?.label = { message ->
            seenByLabelFor(
                viewers = state.messageViewers[message.id.id],
                nobody = null,
                seenBy = { count -> resources.getString(R.string.dialog_seen_by_count, count) },
                playedBy = { count -> resources.getString(R.string.dialog_played_by_count, count) },
            )
        }
        receiptHolder?.viewers = { message -> state.messageViewers[message.id.id] }
        receiptHolder?.avatar = { viewer ->
            viewer.avatarCacheKey?.let { component.mediaRepository?.cachedFile(it) }
                ?: component.mediaRepository?.cachedAvatar(
                    PeerId(viewer.peerId.value),
                )
        }
    }
    if (state.showTopicList) {
        TopicsContent(component = component, state = state, modifier = modifier)
        return
    }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val peerListId = rememberSaveable { mutableStateOf<Int?>(null) }
    val peerListKind = rememberSaveable { mutableStateOf<String?>(null) }
    val peerListFilter = rememberSaveable { mutableStateOf<String?>(null) }
    val openedPack = rememberSaveable(stateSaver = OpenedPackSaver) {
        mutableStateOf<OpenedPack?>(null)
    }
    val selectingMessageId = rememberSaveable { mutableStateOf<Int?>(null) }
    val selectedMessageIds =
        rememberSaveable(state.chatId.value) { mutableStateOf<List<Int>>(emptyList()) }
    val taskDraftFor = remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var checklistCreation by rememberSaveable { mutableStateOf(false) }
    var pollCreation by rememberSaveable { mutableStateOf(false) }
    var contactCreation by rememberSaveable { mutableStateOf(false) }
    val taskDraft = remember { mutableStateOf("") }
    LaunchedEffect(state.messages) {
        val pruned = pruneForwardSelection(selectedMessageIds.value, state.messages)
        if (pruned != selectedMessageIds.value) selectedMessageIds.value = pruned
    }
    val forwardableSelectedMessages = remember(
        state.messages,
        selectedMessageIds.value,
        state.canForward,
    ) {
        selectedForwardableMessages(
            messages = state.messages,
            selectedIds = selectedMessageIds.value,
            canForward = { message -> messageMenuActions(state, message).canForward },
        )
    }
    BackHandler(
        enabled = selectedMessageIds.value.isNotEmpty() || selectingMessageId.value != null,
    ) {
        val effect = backOutMessageSelection(
            selectedMessageIds.value,
            selectingMessageId.value,
            menuOpen = false,
        )
        selectedMessageIds.value = effect.selectedIds
        selectingMessageId.value = effect.textSelectionId
    }
    val composer = rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(state.draft))
    }
    val composerChrome = remember { ComposerChromeHeight() }
    val context = LocalContext.current
    LaunchedEffect(component, context) {
        TextToolsSettings.install(context)
        DialogTextLanguage.install(context)
        component.onTextTools(TextToolsAction.Initialize)
    }
    val attachScope = rememberCoroutineScope()
    var replacementId by rememberSaveable { mutableIntStateOf(0) }
    var replacementKey by rememberSaveable { mutableStateOf("") }
    var replacementKind by rememberSaveable { mutableStateOf("") }
    val receiveReplacement: (android.net.Uri?) -> Unit = { uri ->
        val id = replacementId
        val key = replacementKey
        val kind = replacementKind
        replacementId = 0
        if (uri != null && id > 0 && component.state.value.editing?.let {
                it.id.id == id && it.mediaCacheKey == key && it.mediaKind == kind
            } == true) {
            attachScope.launch {
                val picked = copyPickedMedia(
                    context,
                    uri,
                    kind,
                    when (kind) {
                        "photo" -> {
                            "jpg"
                        }
                        "video" -> {
                            "mp4"
                        }
                        else -> {
                            "bin"
                        }
                    },
                )
                if (picked != null) component.onReplaceAttachment(id, key, picked.toUploadItem())
            }
        }
    }
    val replacementVisualPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
        receiveReplacement,
    )
    val replacementFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
        receiveReplacement,
    )
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        attachScope.launch {
            val picked = uris.mapNotNull { copyPickedMedia(context, it, "photo", "jpg") }
            sendPickedMedia(component, composer, picked, attachSingle = true)
        }
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        attachScope.launch {
            val picked = uris.mapNotNull { copyPickedMedia(context, it, "video", "mp4") }
            sendPickedMedia(component, composer, picked, attachSingle = false)
        }
    }
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        attachScope.launch {
            val picked = uris.mapNotNull { copyPickedMedia(context, it, "document", "bin") }
            sendPickedMedia(component, composer, picked, attachSingle = false)
        }
    }
    var galleryAccess by remember { mutableStateOf(AttachGalleryAccess.granted(context)) }
    var galleryAccessDenied by remember { mutableStateOf(false) }
    var deviceMedia by remember { mutableStateOf<List<DeviceMediaItem>>(emptyList()) }
    var deviceMediaFailed by remember { mutableStateOf(false) }
    var deviceMediaWanted by remember { mutableIntStateOf(0) }
    var deviceMediaComplete by remember { mutableStateOf(false) }

    fun reloadGallery() {
        deviceMedia = emptyList()
        deviceMediaComplete = false
        deviceMediaFailed = false
        deviceMediaWanted = AttachMediaStore.FirstPage
    }

    val galleryAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        galleryAccess = AttachGalleryAccess.granted(context)
        galleryAccessDenied = !galleryAccess
        if (galleryAccess) reloadGallery()
    }
    val pendingDeleteIds = remember { mutableStateOf<List<Int>>(emptyList()) }
    val instantViewUrl = rememberSaveable { mutableStateOf<String?>(null) }
    val instantViewHash = rememberSaveable { mutableIntStateOf(0) }
    val clipboard = LocalClipboard.current
    val attachOpen = state.composerPanel == ComposerPanels.ATTACH
    val attachHide = remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(attachOpen) {
        if (!attachOpen) return@LaunchedEffect
        galleryAccess = AttachGalleryAccess.granted(context)
        if (galleryAccess) reloadGallery()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!attachOpen) return@LifecycleEventEffect
        galleryAccess = AttachGalleryAccess.granted(context)
        if (galleryAccess) reloadGallery()
    }
    LaunchedEffect(attachOpen, galleryAccess, deviceMediaWanted) {
        if (!attachOpen || !galleryAccess) return@LaunchedEffect
        while (deviceMedia.size < deviceMediaWanted) {
            val limit =
                (deviceMediaWanted - deviceMedia.size).coerceAtMost(AttachMediaStore.PageSize)
            val page = AttachMediaStore.page(context, deviceMedia.size, limit).getOrElse {
                deviceMediaFailed = true
                return@LaunchedEffect
            }
            if (page.isEmpty()) {
                deviceMediaComplete = true
                break
            }
            if (page.size < limit) deviceMediaComplete = true
            val seen = deviceMedia.mapTo(mutableSetOf()) { it.uri }
            deviceMedia = deviceMedia + page.filter { it.uri !in seen }
            deviceMediaFailed = false
        }
    }
    LaunchedEffect(state.pendingChatId) {
        if (state.pendingChatId != null) component.openPendingChatIfAny()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var archiving by remember { mutableStateOf(false) }
    val archivePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty() || archiving) return@rememberLauncherForActivityResult
        attachScope.launch {
            archiving = true
            val picked = mutableListOf<PickedMedia>()
            try {
                for (uri in uris) {
                    copyPickedMedia(context, uri, "document", "bin")?.let(picked::add)
                }
                val archiveName = archiveFileName(java.util.Date())
                val archive = if (picked.size == uris.size) {
                    createArchiveZip(
                        context.cacheDir,
                        archiveName,
                        picked.map { ArchiveSource(it.fileName, java.io.File(it.path)) },
                    )
                } else {
                    null
                }
                if (archive == null) {
                    archiving = false
                    picked.forEach { java.io.File(it.path).delete() }
                    picked.clear()
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.dialog_attach_archive_failed),
                    )
                    return@launch
                }
                component.onCloseAttachSheet()
                component.onAttachMedia(
                    listOf(
                        UploadItem(
                            path = archive.absolutePath,
                            kind = "document",
                            mimeType = "application/zip",
                            fileName = archiveName,
                        )
                    )
                )
            } finally {
                picked.forEach { java.io.File(it.path).delete() }
                archiving = false
            }
        }
    }
    var locationPicker by remember { mutableStateOf(false) }
    var locationDraft by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locating by remember { mutableStateOf(false) }
    var pendingLocationPreview by remember { mutableStateOf(false) }
    var liveLocationJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var liveLocationGeneration by remember { mutableStateOf(0L) }
    var liveLocating by remember { mutableStateOf(false) }

    fun cancelLiveFix() {
        liveLocationGeneration++
        liveLocationJob?.cancel()
        liveLocationJob = null
        liveLocating = false
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { cancelLiveFix() }
    var pendingResumeId by rememberSaveable { mutableIntStateOf(0) }
    var pendingResumeKey by rememberSaveable { mutableStateOf("") }
    val resumePermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
            val id = pendingResumeId
            pendingResumeId = 0
            if (id > 0 && pendingResumeKey == component.liveLocationControlKey) {
                if (grants.values.any { it }) {
                    component.onResumeLiveLocation(id)
                } else {
                    attachScope.launch { snackbarHostState.showSnackbar(context.getString(R.string.dialog_location_permission_needed)) }
                }
            }
        }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            pendingLocationPreview = true
        } else {
            attachScope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.dialog_location_permission_needed),
                )
            }
        }
    }
    val sendLocation: () -> Unit = {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION,
        )
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED) {
            pendingLocationPreview = true
        } else {
            locationPermission.launch(
                arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }
    LaunchedEffect(attachOpen, pendingLocationPreview) {
        if (!pendingLocationPreview || attachOpen) return@LaunchedEffect
        pendingLocationPreview = false
        locationDraft = null
        locationPicker = true
        locating = true
        lastKnownLocation(context)?.let {
            locationDraft = it
            locating = false
        }
        val fix = currentLocation(context)
        locating = false
        if (fix != null) {
            locationDraft = fix
        } else if (locationDraft == null) {
            snackbarHostState.showSnackbar(
                context.getString(R.string.dialog_location_unavailable),
            )
        }
    }
    val forwardedMessage = state.forwardHint?.let {
        stringResource(R.string.dialog_forwarded, it)
    }
    LaunchedEffect(forwardedMessage) {
        val text = forwardedMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        component.onClearForwardHint()
    }
    val botToast = when (state.botNotice) {
        null -> null
        "inline-switch" -> stringResource(R.string.dialog_bot_switch_inline)
        "callback-password" -> stringResource(R.string.dialog_bot_callback_password)
        "requestcontact" -> stringResource(R.string.dialog_bot_request_contact_failed)
        else -> state.botNotice.takeIf { !state.botAlert }
    }
    LaunchedEffect(botToast) {
        val text = botToast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        component.onClearBotNotice()
    }
    state.botPayment?.let { payment ->
        BotPaymentDialog(
            payment = payment,
            onCancel = component::onCancelBotPayment,
            onConfirmStars = component::onConfirmBotPayment,
            onValidate = component::onValidateBotPayment,
            onPayCard = component::onPayBotCard,
            onOpenProvider = component::onOpenBotPaymentProvider,
        )
    }
    state.botLogin?.let { login ->
        var writeAllowed by remember(login) { mutableStateOf(false) }
        var sharePhone by remember(login) { mutableStateOf(false) }
        AppAlertDialog(
            onDismissRequest = component::onCancelBotLogin,
            title = { Text(stringResource(R.string.dialog_bot_login_confirm)) },
            text = {
                Column {
                    Text(stringResource(R.string.dialog_bot_login_domain, login.domain))
                    if (login.requestWriteAccess) {
                        Row {
                            Text(
                                stringResource(R.string.dialog_bot_login_write),
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = writeAllowed,
                                onCheckedChange = { writeAllowed = it },
                            )
                        }
                    }
                    if (login.requestWallet) {
                        Text(stringResource(R.string.dialog_bot_login_wallet))
                    }
                    if (login.requestPhoneNumber) {
                        Row {
                            Text(
                                stringResource(R.string.dialog_bot_login_phone),
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = sharePhone,
                                onCheckedChange = { sharePhone = it },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { component.onConfirmBotLogin(writeAllowed, sharePhone) },
                ) {
                    Text(stringResource(R.string.dialog_bot_login))
                }
            },
            dismissButton = {
                TextButton(onClick = component::onCancelBotLogin) {
                    Text(stringResource(R.string.dialog_bot_cancel))
                }
            },
        )
    }
    LaunchedEffect(state.botKeyboardRequest) {
        when (state.botKeyboardRequest) {
            "location" -> {
                component.onClearBotKeyboardRequest()
                sendLocation()
            }

            "poll" -> {
                component.onClearBotKeyboardRequest()
                pollCreation = true
            }
        }
    }
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val openUrlFailedTemplate = stringResource(R.string.dialog_sponsored_open_url_failed)
    val emptyUrlFailedMessage = stringResource(R.string.dialog_bot_empty_url_failed)
    LaunchedEffect(state.botUrl) {
        val url = state.botUrl ?: return@LaunchedEffect
        component.onClearBotUrl()
        if (url.isBlank()) {
            attachScope.launch {
                snackbarHostState.showSnackbar(emptyUrlFailedMessage)
            }
        } else {
            runCatching { uriHandler.openUri(url) }.onFailure { error ->
                attachScope.launch {
                    snackbarHostState.showSnackbar(
                        openUrlFailedTemplate.format(
                            error.message ?: error.javaClass.simpleName,
                        ),
                    )
                }
            }
        }
    }
    LaunchedEffect(state.copyText) {
        val text = state.copyText ?: return@LaunchedEffect
        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("text", text)))
        component.onClearCopyText()
    }
    val title = when {
        state.isCommentThread -> stringResource(R.string.dialog_comments_title)
        state.isSelf -> stringResource(R.string.dialog_saved_messages)
        state.title.isNotBlank() -> state.title
        else -> stringResource(R.string.dialog_title, state.chatId.value)
    }
    val syncStatus = dialogSyncStatus(
        loading = state.loading,
        searching = state.searching,
        messagesEmpty = state.messages.isEmpty(),
        loadingOlder = state.loadingOlder,
        loadingNewer = state.loadingNewer,
        prefetchingOlder = state.prefetchingOlder,
    )
    AppScaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val selectedSet = remember(selectedMessageIds.value) { selectedMessageIds.value.toSet() }
            val selectedCount = selectedMessageIds.value.size
            val canDeleteSelected = remember(
                state.messages,
                selectedSet,
                state.canDeleteOthers,
                state.isChannel,
                state.isGroup,
                state.isSelf,
            ) {
                if (selectedSet.isEmpty()) {
                    false
                } else {
                    deleteOffer(
                        state,
                        state.messages.filter { it.id.id in selectedSet },
                        System.currentTimeMillis() / 1000,
                    ).visible
                }
            }
            DialogTopBar(
                component = component,
                state = state,
                title = title,
                syncStatus = syncStatus,
                showSearch = showSearch,
                onToggleSearch = {
                    if (showSearch) {
                        component.onClearSearch()
                        showSearch = false
                    } else {
                        showSearch = true
                    }
                },
                onOpenEmojiStatus = {
                    openedPack.value = OpenedPack(it, emojiPack = true)
                },
                selectedMessageCount = selectedCount,
                onTranslateSelected = selectedMessageIds.value.singleOrNull()?.takeIf { id ->
                    state.textTools.canTranslateManually && state.messages.firstOrNull { it.id.id == id }
                        ?.canUseTextTools(
                            chatCanForward = state.canForward,
                            externalProvider = state.textTools.externalTranslationProvider,
                        ) == true
                }?.let { id ->
                    {
                        selectedMessageIds.value = emptyList()
                        component.onTextTools(
                            TextToolsAction.MessageTool(
                                id, manual = true
                            )
                        )
                    }
                },
                canForwardSelected = forwardableSelectedMessages.isNotEmpty() && forwardableSelectedMessages.size == selectedCount,
                canDeleteSelected = canDeleteSelected,
                onClearSelectedMessages = { selectedMessageIds.value = emptyList() },
                onForwardSelectedMessages = {
                    component.onForwardMessages(forwardableSelectedMessages)
                    selectedMessageIds.value = emptyList()
                },
                onDeleteSelectedMessages = { pendingDeleteIds.value = selectedMessageIds.value },
            )
        },
    ) { inner ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val composerFillsScreen = sheetScrimKeepsComposerClear(
                maxWidth.value.roundToInt(),
                LocalConfiguration.current.screenWidthDp,
            )
            CompositionLocalProvider(
                LocalComposerChrome provides composerChrome,
                LocalComposerFillsScreen provides composerFillsScreen,
            ) {
                val sponsoredState = rememberSponsoredState(
                    client = component.client,
                    chatId = state.chatId,
                    isChannel = state.isChannel,
                )
                // The history viewport fills the screen and scrolls
                // behind the frosted top bar; the pinned rows stay in
                // the header, whose measured height is the history's
                // top content padding, so the resting layout and the
                // composer flow are unchanged.
                AppTopBarScrollLayout(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                    header = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = inner.calculateTopPadding()),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface),
                            ) {
                                if (topicsView == ForumTopicsView.Tabs && state.inForumTopic) {
                                    TopicTabStrip(
                                        topics = state.topics,
                                        currentTopicId = state.threadTopId,
                                        hasMore = state.hasMoreTopics,
                                        onSelect = component::onSwitchTopic,
                                        onLoadMore = component::onLoadMoreTopics,
                                    )
                                }
                                val selectedActions = selectedMessageIds.value.singleOrNull()?.let { id ->
                                    state.messages.firstOrNull { it.id.id == id }
                                        ?.let { messageMenuActions(state, it) }
                                }
                                if (selectedActions?.providerRequired == true) TextToolsProviderHint()
                                AppAnimatedVisibility(
                                    visible = showSearch,
                                    enter = (fadeIn() + expandVertically())
                                        .ifAnimations(animationsEnabled()),
                                    exit = (fadeOut() + shrinkVertically())
                                        .ifAnimations(animationsEnabled()),
                                ) {
                                    SearchField(
                                        query = state.searchQuery,
                                        onQueryChanged = component::onSearch,
                                        placeholder = stringResource(R.string.dialog_search),
                                        closeLabel = stringResource(R.string.dialog_search_clear),
                                        focusRequester = searchFocus,
                                        autoFocus = showSearch,
                                        busy = state.searching,
                                        busyLabel = stringResource(R.string.dialog_inline_loading),
                                    )
                                }
                                val translationFailures = chatTranslationFailures(
                                    state.textTools,
                                    chatBarVisible = !showSearch,
                                    selectedError = selectedActions?.translationError,
                                    onAction = component::onTextTools,
                                )
                                val failures = buildList {
                                    state.historyError?.let { add(DialogRequestFailure("history", it, component::onRefresh)) }
                                    state.error?.let { add(DialogRequestFailure("chat", it)) }
                                    addAll(translationFailures)
                                }
                                val translationRetrying = state.textTools.chatRetrying ||
                                    (state.textTools.availabilityRetrying &&
                                        ((!showSearch && state.textTools.hasChatTranslationRequestContext) ||
                                            (selectedActions != null && state.textTools.manualEnabled)))
                                val retrying = state.historyRetrying || translationRetrying
                                if (failures.isNotEmpty() || retrying) {
                                    DialogRequestNotice(failures, retrying)
                                } else {
                                    AppSyncProgress(
                                        sync = if (state.messages.isEmpty() && state.loading) AppSyncStatus.Hidden else syncStatus,
                                    )
                                }
                                if (archiving) LinearProgressIndicator(Modifier.fillMaxWidth())
                                SponsoredNotice(sponsoredState)
                            }
                        }
                    },
                ) { headerHeight ->
                    Column(modifier = Modifier.fillMaxSize()) {
                        val sharedOnline = rememberDisplayUpgradeOnline()
                        CompositionLocalProvider(
                            LocalDialogMedia provides component.mediaRepository,
                            LocalDisplayUpgradeOnline provides sharedOnline,
                        ) {
                            if (state.composerPanel == ComposerPanels.ATTACH) {
                                AttachSheet(
                                    hasGalleryAccess = galleryAccess,
                                    accessDenied = galleryAccessDenied,
                                    canSendPhotos = state.canSendPhotos,
                                    canSendFiles = state.canSendPlain || state.canSendPhotos,
                                    media = deviceMedia,
                                    mediaLoading = deviceMedia.isEmpty() && !deviceMediaFailed,
                                    mediaFailed = deviceMediaFailed,
                                    pickers = AttachSheetPickers(
                                        gifs = state.savedGifs,
                                        gifsLoaded = state.savedGifsLoaded,
                                        gifsError = state.savedGifsError,
                                        stickerSets = state.stickerSets,
                                        loadedStickerPacks = state.loadedStickerPacks,
                                        stickersLoaded = state.stickerSetsLoaded,
                                        stickersError = state.stickerSetsError,
                                        mediaRepository = component.mediaRepository,
                                    ),
                                    onRequestAccess = { galleryAccessLauncher.launch(AttachGalleryAccess.required()) },
                                    onRetryMedia = {
                                        deviceMediaFailed = false
                                        deviceMediaWanted = deviceMedia.size + AttachMediaStore.PageSize
                                    },
                                    onReloadPickers = component::onReloadPickerContent,
                                    onLoadMoreMedia = {
                                        if (!deviceMediaComplete) {
                                            deviceMediaFailed = false
                                            deviceMediaWanted =
                                                deviceMedia.size + AttachMediaStore.PageSize
                                        }
                                    },
                                    onSendMedia = { items ->
                                        attachScope.launch {
                                            val picked = items.mapNotNull { item ->
                                                copyPickedMedia(
                                                    context,
                                                    item.uri,
                                                    item.kind,
                                                    if (item.kind == "video") "mp4" else "jpg",
                                                )
                                            }
                                            sendPickedMedia(
                                                component,
                                                composer,
                                                picked,
                                                attachSingle = true,
                                            )
                                        }
                                    },
                                    onPickPhoto = {
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                        )
                                    },
                                    onPickVideo = {
                                        videoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                        )
                                    },
                                    onPickFile = {
                                        filePicker.launch(arrayOf("*/*"))
                                    },
                                    onPickArchive = if (state.canSendPlain) {
                                        { archivePicker.launch(arrayOf("*/*")) }
                                    } else {
                                        null
                                    },
                                    onSendLocation = sendLocation,
                                    canSendLocation = state.canView && state.canSendPlain,
                                    onCreatePoll = if (state.canCreatePoll && !state.sending && state.editing == null && state.pendingAttach.isEmpty() && state.forwardMessage == null) {
                                        { pollCreation = true }
                                    } else {
                                        null
                                    },
                                    onCreateChecklist = if (component.premiumAvailable != false && state.canCreateChecklist && !state.sending && state.editing == null && state.pendingAttach.isEmpty() && state.forwardMessage == null) {
                                        { checklistCreation = true }
                                    } else {
                                        null
                                    },
                                    onSendContact = if (state.canView && state.canSendPlain && !state.sending && state.editing == null && state.pendingAttach.isEmpty() && state.forwardMessage == null) {
                                        { contactCreation = true }
                                    } else {
                                        null
                                    },
                                    onToggleRich = if ((component.premiumAvailable != false || state.richComposer) && state.canView && state.canSendPlain && !state.sending && state.pendingAttach.isEmpty() && state.forwardMessage == null) {
                                        { component.onSetRichComposer(!state.richComposer) }
                                    } else {
                                        null
                                    },
                                    richSelected = state.richComposer,
                                    onOpenCamera = if (state.canSendPhotos) {
                                        {
                                            component.onMediaCreation(
                                                id.vern.zetagram.feature.dialog.MediaCreationAction.Open(
                                                    id.vern.zetagram.feature.dialog.MediaCreationSurface.Camera,
                                                ),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onRecord = if (state.canSendPlain) {
                                        {
                                            component.onMediaCreation(
                                                id.vern.zetagram.feature.dialog.MediaCreationAction.Open(
                                                    id.vern.zetagram.feature.dialog.MediaCreationSurface.Recorder,
                                                ),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onCreateSticker = {
                                        component.onMediaCreation(
                                            id.vern.zetagram.feature.dialog.MediaCreationAction.Open(
                                                id.vern.zetagram.feature.dialog.MediaCreationSurface.StickerCreate,
                                            ),
                                        )
                                    },
                                    // The sheet closes itself exactly once; a toggle here would double-dismiss it.
                                    onDismiss = component::onCloseAttachSheet,
                                    requestHide = attachHide,
                                )
                            }
                            if (locationPicker) {
                                LocationPickerSheet(
                                    place = locationDraft?.let { GeoPlace(it.first, it.second) },
                                    locating = locating || liveLocating,
                                    mapTiles = component.mediaRepository?.mapTiles,
                                    onSend = {
                                        val draft = locationDraft ?: return@LocationPickerSheet
                                        cancelLiveFix()
                                        component.onSendLocation(draft.first, draft.second)
                                        locationPicker = false
                                        locating = false
                                    },
                                    onShareLive = if (component.liveLocationControlsAvailable) {
                                        ({ period ->
                                            cancelLiveFix()
                                            val generation = liveLocationGeneration
                                            liveLocating = true
                                            liveLocationJob = attachScope.launch {
                                                try {
                                                    val fix = currentLocation(
                                                        context, allowCached = false
                                                    )
                                                    val permitted = ContextCompat.checkSelfPermission(
                                                        context,
                                                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                                                    ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                                                        context,
                                                        android.Manifest.permission.ACCESS_COARSE_LOCATION,
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (generation == liveLocationGeneration && locationPicker) {
                                                        if (fix != null && permitted) {
                                                            component.onSendLocation(
                                                                fix.first,
                                                                fix.second,
                                                                period,
                                                            )
                                                            locationPicker = false
                                                        } else {
                                                            snackbarHostState.showSnackbar(
                                                                context.getString(
                                                                    if (permitted) R.string.dialog_location_unavailable else R.string.dialog_location_permission_needed,
                                                                ),
                                                            )
                                                        }
                                                    }
                                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                                    throw cancelled
                                                } catch (_: Exception) {
                                                    if (generation == liveLocationGeneration && locationPicker) {
                                                        snackbarHostState.showSnackbar(
                                                            context.getString(R.string.dialog_location_unavailable),
                                                        )
                                                    }
                                                } finally {
                                                    if (generation == liveLocationGeneration) {
                                                        liveLocating = false
                                                    }
                                                }
                                            }
                                        })
                                    } else {
                                        null
                                    },
                                    onDismiss = {
                                        cancelLiveFix()
                                        locationPicker = false
                                        locating = false
                                    },
                                )
                            }
                            EmojiStickerGifPanel(
                                visible = state.composerPanel == ComposerPanels.EMOJI,
                                tab = state.emojiTab,
                                gifs = state.savedGifs,
                                stickerSets = state.stickerSets,
                                // Custom emoji need Premium outside Saved Messages (isSelf).
                                emojiSets = if (component.premiumAvailable != false || state.isSelf) state.emojiSets else emptyList(),
                                openPack = state.openStickerPack,
                                loadedPacks = state.loadedStickerPacks,
                                loadingPackIds = state.loadingStickerPackIds,
                                failedPackIds = state.failedStickerPackIds,
                                mediaRepository = component.mediaRepository,
                                stickerLoaded = state.stickerSetsLoaded,
                                stickerError = state.stickerSetsError,
                                emojiLoaded = state.emojiSetsLoaded,
                                gifsLoaded = state.savedGifsLoaded,
                                gifsError = state.savedGifsError,
                                onTab = component::onSetEmojiTab,
                                onInsertEmoji = { glyph ->
                                    composer.value = insertComposerText(composer.value, glyph)
                                    component.onDraftChanged(composer.value.text)
                                },
                                onInsertCustomEmoji = { documentId ->
                                    val before = composer.value
                                    val offset = before.selection.min
                                    val glyph = "🙂"
                                    composer.value = insertComposerText(before, glyph)
                                    val entities = remapTextEntities(
                                        before.text,
                                        composer.value.text,
                                        state.draftEntities,
                                    ) + TextEntity(
                                        "custom_emoji",
                                        offset,
                                        glyph.length,
                                        documentId.toString(),
                                    )
                                    component.onDraftChanged(composer.value.text)
                                    component.onDraftEntities(entities)
                                },
                                onOpenPack = { pack ->
                                    component.onOpenStickerPack(
                                        pack.id,
                                        pack.accessHash,
                                    )
                                },
                                onSendSticker = component::onSendSticker,
                                knownPremium = component.premiumAvailable,
                                stickerSuggestionsEmoticon = state.stickerSuggestionsEmoticon,
                                stickerSuggestionIds = state.stickerSuggestionIds,
                                stickerSuggestionPremiumIds = state.stickerSuggestionPremiumIds,
                                stickerSuggestionsLoading = state.stickerSuggestionsLoading,
                                stickerSuggestionsError = state.stickerSuggestionsError,
                                onLoadStickerSuggestions = component::onLoadStickerSuggestions,
                                onSendSuggestedSticker = component::onSendSuggestedSticker,
                                onSendSavedGif = component::onSendSavedGif,
                                gifSearchQuery = state.gifSearchQuery,
                                gifSearchResults = state.gifSearchResults,
                                gifSearchLoading = state.gifSearchLoading,
                                gifSearchError = state.gifSearchError,
                                onGifSearch = component::onSearchGifs,
                                onGifSearchMore = component::onLoadMoreGifSearch,
                                onSendGifSearchResult = component::onSendGifSearchResult,
                                onDismiss = component::onToggleEmojiPanel,
                                onPickerDocumentsVisible = component::onPickerDocumentsVisible,
                                onPickerGifsVisible = component::onPickerGifsVisible,
                                onPickerClosed = component::onPickerClosed,
                            )
                        }
                        if (state.pinnedListOpen) {
                            PinnedMessagesSheet(
                                messages = state.pinnedMessages,
                                pinnedIndex = state.pinnedIndex,
                                senders = state.senders,
                                mediaRepository = component.mediaRepository,
                                textTools = state.textTools,
                                onVisible = { component.onTextTools(TextToolsAction.VisiblePreviews(it, pinnedList = true)) },
                                onJump = component::onJumpToPinned,
                                onDismiss = component::onClosePinnedList,
                            )
                        }
                        val listId = peerListId.value
                        if (listId != null) {
                            val users = if (peerListKind.value == "poll") {
                                state.pollVoters[listId]
                            } else {
                                state.reactionUsers[listId]
                            }
                            val viewerPage =
                                (if (peerListKind.value == "poll") state.pollVoterPages else state.reactionPages)[listId]
                            LaunchedEffect(listId, peerListKind.value) {
                                val initialKey = peerListFilter.value
                                if (peerListKind.value != "poll" && !initialKey.isNullOrBlank() &&
                                    initialKey != id.vern.zetagram.core.models.PEER_LIST_FILTER_ALL
                                ) {
                                    val (emoticon, documentId) = peerListChipChoice(initialKey)
                                    component.onLoadFilteredReactionUsers(listId, emoticon, documentId)
                                }
                                if (viewerPage == null) {
                                    if (peerListKind.value == "poll") {
                                        component.onLoadPollVoters(listId)
                                    } else {
                                        component.onLoadReactionUsers(listId)
                                    }
                                }
                            }
                            PeerListSheet(
                                kind = peerListKind.value,
                                users = users,
                                poll = if (peerListKind.value == "poll") {
                                    state.messages.firstOrNull { it.id.id == listId }?.poll
                                } else {
                                    null
                                },
                                initialFilter = peerListFilter.value,
                                page = viewerPage,
                                onLoadMore = {
                                    if (peerListKind.value == "poll") {
                                        component.onLoadPollVoters(listId)
                                    } else {
                                        component.onLoadReactionUsers(listId)
                                    }
                                },
                                filteredUsers = if (peerListKind.value == "poll") {
                                    null
                                } else {
                                    { key ->
                                        val (emoticon, documentId) = peerListChipChoice(key)
                                        state.filteredReactionUsers[
                                            id.vern.zetagram.feature.dialog.store.filteredReactionKey(
                                                listId,
                                                emoticon,
                                                documentId,
                                            ),
                                        ]
                                    }
                                },
                                filteredPage = if (peerListKind.value == "poll") {
                                    null
                                } else {
                                    { key ->
                                        val (emoticon, documentId) = peerListChipChoice(key)
                                        state.filteredReactionPages[
                                            id.vern.zetagram.feature.dialog.store.filteredReactionKey(
                                                listId,
                                                emoticon,
                                                documentId,
                                            ),
                                        ]
                                    }
                                },
                                onFilterSelected = if (peerListKind.value == "poll") {
                                    null
                                } else {
                                    { key ->
                                        val (emoticon, documentId) = peerListChipChoice(key)
                                        component.onLoadFilteredReactionUsers(
                                            listId,
                                            emoticon,
                                            documentId,
                                        )
                                    }
                                },
                                onLoadMoreFiltered = if (peerListKind.value == "poll") {
                                    null
                                } else {
                                    { key ->
                                        val (emoticon, documentId) = peerListChipChoice(key)
                                        component.onLoadFilteredReactionUsers(
                                            listId,
                                            emoticon,
                                            documentId,
                                        )
                                    }
                                },
                                mediaRepository = component.mediaRepository,
                                viewerAvatar = { viewer ->
                                    viewer.avatarCacheKey?.let {
                                        component.mediaRepository?.cachedFile(
                                            it,
                                        )
                                    } ?: component.mediaRepository?.cachedAvatar(
                                        PeerId(viewer.peerId.value),
                                    )
                                },
                                onOpenProfile = { id ->
                                    peerListId.value = null
                                    peerListKind.value = null
                                    peerListFilter.value = null
                                    component.onOpenPeer(PeerId(id))
                                },
                                onDismiss = {
                                    peerListId.value = null
                                    peerListKind.value = null
                                    peerListFilter.value = null
                                },
                            )
                        }
                        DialogHistoryPane(
                                component = component,
                                state = state,
                                composer = composer,
                                selectingMessageId = selectingMessageId,
                                selectedMessageIds = selectedMessageIds,
                                openedPack = openedPack,
                                instantViewUrl = instantViewUrl,
                                instantViewHash = instantViewHash,
                                pendingDeleteIds = pendingDeleteIds,
                                taskDraftFor = taskDraftFor,
                                peerListId = peerListId,
                                peerListKind = peerListKind,
                                peerListFilter = peerListFilter,
                                clipboard = clipboard,
                                attachScope = attachScope,
                                sponsoredState = sponsoredState,
                                modifier = Modifier.weight(1f),
                                topContentPadding = headerHeight,
                            )
                            if (pollCreation || checklistCreation) {
                                MessageCreationSheet(
                                    if (checklistCreation) MessageCreationKind.Checklist else MessageCreationKind.Poll,
                                    if (checklistCreation) state.checklistAdmissionId else state.pollAdmissionId,
                                    state.sending,
                                    state.error,
                                    component::onSendPoll,
                                    component::onSendChecklist,
                                    onDismiss = {
                                        pollCreation = false
                                        checklistCreation = false
                                    },
                                    allowed = (if (checklistCreation) state.canCreateChecklist else state.canCreatePoll) && !state.draftUnsupported && state.editing == null && state.pendingAttach.isEmpty() && state.forwardMessage == null,
                                )
                            }
                            if (contactCreation) {
                                ContactSendSheet(
                                    admissionId = state.contactAdmissionId,
                                    busy = state.sending,
                                    error = state.error,
                                    onSend = component::onSendContacts,
                                    onDismiss = { contactCreation = false },
                                    allowed = state.canView && state.canSendPlain && !state.draftUnsupported && state.editing == null && state.pendingAttach.isEmpty() && state.forwardMessage == null,
                                )
                            }
                            MediaCreationHost(
                                component = component,
                                state = state,
                                composer = composer,
                            )
                            DialogScreenDialogs(
                                component = component,
                                state = state,
                                composer = composer,
                                openedPack = openedPack,
                                instantViewUrl = instantViewUrl,
                                instantViewHash = instantViewHash,
                                pendingDeleteIds = pendingDeleteIds,
                                taskDraftFor = taskDraftFor,
                                taskDraft = taskDraft,
                                onPhotos = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                    )
                                },
                                onResumeLiveLocation = { id ->
                                    val permitted = ContextCompat.checkSelfPermission(
                                        context,
                                        android.Manifest.permission.ACCESS_FINE_LOCATION,
                                    ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                                        context,
                                        android.Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (permitted) {
                                        component.onResumeLiveLocation(id)
                                    } else {
                                        pendingResumeId = id
                                        pendingResumeKey = component.liveLocationControlKey
                                        resumePermission.launch(
                                            arrayOf(
                                                android.Manifest.permission.ACCESS_FINE_LOCATION,
                                                android.Manifest.permission.ACCESS_COARSE_LOCATION,
                                            ),
                                        )
                                    }
                                },
                                onReplaceAttachment = if (state.editing?.let {
                                        it.outgoing && !it.pending && it.id.id > 0 && !it.mediaCacheKey.isNullOrBlank() && (it.mediaKind in setOf(
                                            "photo",
                                            "video",
                                        ) && state.canSendPhotos || it.mediaKind == "document" && state.canSendPlain)
                                    } == true) {
                                    ({
                                        val target = component.state.value.editing
                                        if (target != null && !component.state.value.sending) {
                                            replacementId = target.id.id
                                            replacementKey = target.mediaCacheKey.orEmpty()
                                            replacementKind = target.mediaKind.orEmpty()
                                            if (replacementKind == "document") {
                                                replacementFilePicker.launch(
                                                    arrayOf("*/*"),
                                                )
                                            } else {
                                                replacementVisualPicker.launch(
                                                    PickVisualMediaRequest(
                                                        if (replacementKind == "video") {
                                                            ActivityResultContracts.PickVisualMedia.VideoOnly
                                                        } else {
                                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                                        },
                                                    ),
                                                )
                                            }
                                        }
                                    })
                                } else {
                                    null
                                },
                                onFile = { filePicker.launch(arrayOf("*/*")) },
                                onLocation = sendLocation,
                                onCloseAttachAnimated = {
                                    attachHide.value?.invoke() ?: component.onCloseAttachSheet()
                                },
                            )
                    }
                }
            }
        }
    }
}

/** Minor-unit amount as a human price, e.g. 12345 USD -> "123.45 USD". */
private fun botPaymentMoney(amount: Long, currency: String): String {
    if (currency == "XTR") return "$amount Stars"
    if (currency == "TON") return "$amount TON"
    val sign = if (amount < 0) "-" else ""
    val absolute = kotlin.math.abs(amount)
    return "$sign${absolute / 100}.${(absolute % 100).toString().padStart(2, '0')} $currency"
}

/**
 * Invoice checkout in chat: Stars invoices confirm and pay with Stars;
 * provider invoices collect the requested info the form asks for, pick a
 * shipping option, and pay with a saved card (Two-Step Verification
 * password when the server demands it) or on the provider page.
 */
@Composable
private fun BotPaymentDialog(
    payment: BotPaymentConfirmation,
    onCancel: () -> Unit,
    onConfirmStars: () -> Unit,
    onValidate: (
        Boolean, String, String, String, String,
        String, String, String, String, String,
    ) -> Unit,
    onPayCard: (String, String, String?) -> Unit,
    onOpenProvider: () -> Unit,
) {
    var name by remember(payment.formId) { mutableStateOf("") }
    var phone by remember(payment.formId) { mutableStateOf("") }
    var email by remember(payment.formId) { mutableStateOf("") }
    var street by remember(payment.formId) { mutableStateOf("") }
    var streetLine2 by remember(payment.formId) { mutableStateOf("") }
    var city by remember(payment.formId) { mutableStateOf("") }
    var region by remember(payment.formId) { mutableStateOf("") }
    var country by remember(payment.formId) { mutableStateOf("") }
    var postCode by remember(payment.formId) { mutableStateOf("") }
    var saveInfo by remember(payment.formId) { mutableStateOf(false) }
    var cardId by remember(payment.formId) {
        mutableStateOf(payment.savedCredentials.firstOrNull()?.id.orEmpty())
    }
    var password by remember(payment.formId) { mutableStateOf("") }
    var shippingId by remember(payment.formId, payment.validatedInfo?.id) {
        mutableStateOf(payment.validatedInfo?.shippingOptions?.firstOrNull()?.id)
    }
    val needsInfo = payment.needsName || payment.needsPhone ||
        payment.needsEmail || payment.needsShipping || payment.flexible
    val infoReady = payment.validatedInfo != null || !needsInfo
    val shippingReady =
        payment.validatedInfo?.shippingOptions.isNullOrEmpty() || shippingId != null
    val cardReady = cardId.isNotBlank() &&
        (!payment.passwordMissing || password.isNotEmpty())
    AppAlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                payment.title.ifBlank {
                    stringResource(R.string.dialog_bot_pay_confirm)
                },
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScrollWithFadingEdges(),
            ) {
                if (payment.description.isNotBlank()) Text(payment.description)
                payment.prices.forEach { price ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(price.title, modifier = Modifier.weight(1f))
                        Text(botPaymentMoney(price.amount, payment.currency))
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.dialog_bot_pay_total),
                        modifier = Modifier.weight(1f),
                    )
                    Text(botPaymentMoney(payment.total, payment.currency))
                }
                if (payment.kind != "stars") {
                    if (payment.needsName) {
                        OutlinedTextField(
                            value = name, onValueChange = { name = it },
                            label = { Text(stringResource(R.string.dialog_bot_pay_name)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    if (payment.needsPhone) {
                        OutlinedTextField(
                            value = phone, onValueChange = { phone = it },
                            label = { Text(stringResource(R.string.dialog_bot_pay_phone)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Phone,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    if (payment.needsEmail) {
                        OutlinedTextField(
                            value = email, onValueChange = { email = it },
                            label = { Text(stringResource(R.string.dialog_bot_pay_email)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    if (payment.needsShipping) {
                        OutlinedTextField(
                            value = street, onValueChange = { street = it },
                            label = { Text(stringResource(R.string.dialog_bot_pay_street)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        OutlinedTextField(
                            value = streetLine2, onValueChange = { streetLine2 = it },
                            label = {
                                Text(stringResource(R.string.dialog_bot_pay_street2))
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        OutlinedTextField(
                            value = city, onValueChange = { city = it },
                            label = { Text(stringResource(R.string.dialog_bot_pay_city)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        OutlinedTextField(
                            value = region, onValueChange = { region = it },
                            label = { Text(stringResource(R.string.dialog_bot_pay_region)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        OutlinedTextField(
                            value = country, onValueChange = { country = it },
                            label = { Text(stringResource(R.string.dialog_bot_pay_country)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        OutlinedTextField(
                            value = postCode, onValueChange = { postCode = it },
                            label = {
                                Text(stringResource(R.string.dialog_bot_pay_postcode))
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    if (needsInfo) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Text(
                                stringResource(R.string.dialog_bot_pay_save_info),
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = saveInfo,
                                onCheckedChange = { saveInfo = it },
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onValidate(
                                    saveInfo, name.trim(), phone.trim(), email.trim(),
                                    street.trim(), streetLine2.trim(), city.trim(),
                                    region.trim(), country.trim().uppercase(),
                                    postCode.trim(),
                                )
                            },
                            enabled = !payment.busy,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Text(stringResource(R.string.dialog_bot_pay_check_info))
                        }
                    }
                    val shippingOptions = payment.validatedInfo?.shippingOptions.orEmpty()
                    if (shippingOptions.isNotEmpty()) {
                        val shippingLabels = shippingOptions.map { option ->
                            "${option.title} \u00b7 " +
                                botPaymentMoney(option.amount, payment.currency)
                        }
                        val shippingIndex = shippingOptions.indexOfFirst {
                            it.id == shippingId
                        }
                        ChoiceDropdown(
                            selectedLabel = shippingLabels.getOrElse(shippingIndex) {
                                shippingLabels.first()
                            },
                            options = shippingLabels,
                            selectedIndex = shippingIndex,
                            onSelect = { index ->
                                shippingId = shippingOptions[index].id
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    if (payment.savedCredentials.isEmpty()) {
                        Text(
                            stringResource(R.string.dialog_bot_pay_no_saved_card),
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        if (payment.providerUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = onOpenProvider,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            ) {
                                Text(
                                    stringResource(
                                        R.string.dialog_bot_pay_provider_page,
                                    ),
                                )
                            }
                        }
                    } else {
                        Text(
                            stringResource(R.string.dialog_bot_pay_saved_card),
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        val savedCardLabel =
                            stringResource(R.string.dialog_bot_pay_saved_card)
                        val cardLabels = payment.savedCredentials.map { card ->
                            card.title.ifBlank { card.subtitle }
                                .ifBlank { savedCardLabel }
                        }
                        val cardIndex = payment.savedCredentials.indexOfFirst {
                            it.id == cardId
                        }
                        ChoiceDropdown(
                            selectedLabel = cardLabels.getOrElse(cardIndex) {
                                cardLabels.first()
                            },
                            options = cardLabels,
                            selectedIndex = cardIndex,
                            onSelect = { index ->
                                cardId = payment.savedCredentials[index].id
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        if (payment.passwordMissing) {
                            OutlinedTextField(
                                value = password, onValueChange = { password = it },
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.dialog_bot_pay_2fa_password,
                                        ),
                                    )
                                },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                ),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            )
                        }
                        Button(
                            onClick = { onPayCard(cardId, password, shippingId) },
                            enabled = !payment.busy && infoReady &&
                                shippingReady && cardReady,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        ) {
                            Text(
                                stringResource(
                                    R.string.dialog_bot_pay_amount,
                                    botPaymentMoney(payment.total, payment.currency),
                                ),
                            )
                        }
                    }
                }
                if (payment.busy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            if (payment.kind == "stars") {
                TextButton(onClick = onConfirmStars, enabled = !payment.busy) {
                    Text(
                        stringResource(
                            R.string.dialog_bot_pay_amount,
                            botPaymentMoney(payment.total, payment.currency),
                        ),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.dialog_bot_cancel))
            }
        },
    )
}
