package id.vern.zetagram.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import id.vern.zetagram.core.ui.components.AppScaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import id.vern.zetagram.AccountRegistry
import id.vern.zetagram.R
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.home.ChatHomeShortcut
import id.vern.zetagram.core.database.DatabaseProvider
import id.vern.zetagram.core.database.entity.ChatEntity
import id.vern.zetagram.core.ui.R as CoreR
import id.vern.zetagram.core.ui.components.PeerPickerRow
import id.vern.zetagram.core.ui.components.SearchField
import id.vern.zetagram.core.ui.theme.MonogramTheme
import id.vern.zetagram.core.ui.components.AppTopBar

/**
 * Chat picker for both widgets, reading the active account's cached chat list.
 * The single-chat widget finishes on tap; the list widget keeps the checked chats
 * in chat-list order.
 */
class ChatWidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var single = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val provider = AppWidgetManager.getInstance(this)
            .getAppWidgetInfo(widgetId)?.provider
        if (provider == null || provider.packageName != packageName ||
            (provider.className != SingleChatWidgetProvider::class.java.name &&
                provider.className != ChatListWidgetProvider::class.java.name)
        ) {
            finish()
            return
        }
        single = provider.className == SingleChatWidgetProvider::class.java.name
        enableEdgeToEdge()
        setContent {
            MonogramTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    ChatWidgetPicker(
                        single = single,
                        loadChats = { loadChats() },
                        preselected = {
                            ChatWidgetStore.read(this, widgetId)?.chatIds?.toSet().orEmpty()
                        },
                        onDone = { accountUserId, chatIds ->
                            ChatWidgetStore.write(
                                this,
                                widgetId,
                                ChatWidgetSelection(
                                    accountUserId,
                                    chatIds.filter { !ChatLock.isLocked(this, it) },
                                ),
                            )
                            ChatHomeShortcut.requestWidgetRefresh(this)
                            setResult(
                                Activity.RESULT_OK,
                                Intent().putExtra(
                                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                                    widgetId,
                                ),
                            )
                            finish()
                        },
                    )
                }
            }
        }
    }

    private suspend fun loadChats(): Pair<Long, List<ChatEntity>>? =
        withContext(Dispatchers.IO) {
            val registry = runCatching {
                AccountRegistry(filesDir).also { it.load() }
            }.getOrNull() ?: return@withContext null
            val account = registry.activeUserId?.let { registry.get(it) }
                ?: registry.all().firstOrNull()
                ?: return@withContext null
            val chats = DatabaseProvider.get(this@ChatWidgetConfigActivity, account.userId)
                .chatDao()
                .mainListPage(limit = 100, offset = 0)
                .filter { !ChatLock.isLocked(this@ChatWidgetConfigActivity, it.id) }
            account.userId to chats
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatWidgetPicker(
    single: Boolean,
    loadChats: suspend () -> Pair<Long, List<ChatEntity>>?,
    preselected: () -> Set<Long>,
    onDone: (Long, List<Long>) -> Unit,
) {
    var loaded by remember { mutableStateOf<Pair<Long, List<ChatEntity>>?>(null) }
    var loadFinished by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(preselected()) }
    LaunchedEffect(Unit) {
        loaded = loadChats()
        loadFinished = true
    }
    AppScaffold(
        topBar = {
            AppTopBar(
                title = {
                    Text(
                        stringResource(
                            if (single) R.string.widget_pick_chat else R.string.widget_pick_chats,
                        ),
                    )
                },
            )
        },
        bottomBar = {
            if (!single) {
                Button(
                    onClick = {
                        val accountUserId = loaded?.first ?: return@Button
                        val ordered = loaded?.second.orEmpty()
                            .map { it.id }
                            .filter { it in selected }
                        if (ordered.isNotEmpty()) onDone(accountUserId, ordered)
                    },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                ) {
                    Text(stringResource(R.string.widget_done))
                }
            }
        },
    ) { padding ->
        val chats = loaded?.second.orEmpty()
        when {
            !loadFinished -> Unit
            chats.isEmpty() -> {
                Text(
                    text = stringResource(R.string.widget_sign_in_first),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(padding).padding(24.dp),
                )
            }

            else -> {
                var query by remember { mutableStateOf("") }
                Column(modifier = Modifier.padding(padding)) {
                    SearchField(
                        query = query,
                        onQueryChanged = { query = it },
                        placeholder = stringResource(CoreR.string.search_open),
                        closeLabel = stringResource(CoreR.string.search_close),
                    )
                    val listState = rememberLazyListState()
                    LazyColumn(modifier = Modifier.fillMaxWidth().verticalFadingEdges(listState), state = listState) {
                        items(
                            chats.filter { chat ->
                                query.isBlank() ||
                                    chat.title.contains(query, ignoreCase = true)
                            },
                            key = { it.id },
                        ) { chat ->
                            PeerPickerRow(
                                title = chat.title,
                                subtitle = chat.lastMessagePreview
                                    ?.takeIf { it.isNotBlank() },
                                selected = if (single) null else chat.id in selected,
                                onClick = {
                                    if (single) {
                                        loaded?.first?.let { onDone(it, listOf(chat.id)) }
                                    } else {
                                        selected = if (chat.id in selected) {
                                            selected - chat.id
                                        } else {
                                            selected + chat.id
                                        }
                                    }
                                },
                                trailing = if (chat.unreadCount > 0) {
                                    {
                                        Text(
                                            text = chat.unreadCount.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
