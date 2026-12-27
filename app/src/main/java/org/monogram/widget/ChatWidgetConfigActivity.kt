package org.monogram.widget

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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.monogram.AccountRegistry
import org.monogram.R
import org.monogram.core.common.ChatLock
import org.monogram.core.common.home.ChatHomeShortcut
import org.monogram.core.database.DatabaseProvider
import org.monogram.core.database.entity.ChatEntity
import org.monogram.core.ui.theme.MonogramTheme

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
    Scaffold(
        topBar = {
            TopAppBar(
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
                LazyColumn(modifier = Modifier.padding(padding)) {
                    items(chats, key = { it.id }) { chat ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (single) {
                                        loaded?.first?.let { onDone(it, listOf(chat.id)) }
                                    } else {
                                        selected = if (chat.id in selected) {
                                            selected - chat.id
                                        } else {
                                            selected + chat.id
                                        }
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            if (!single) {
                                Checkbox(
                                    checked = chat.id in selected,
                                    onCheckedChange = { checked ->
                                        selected = if (checked) {
                                            selected + chat.id
                                        } else {
                                            selected - chat.id
                                        }
                                    },
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chat.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val preview = chat.lastMessagePreview.orEmpty()
                                if (preview.isNotBlank()) {
                                    Text(
                                        text = preview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (chat.unreadCount > 0) {
                                Text(
                                    text = chat.unreadCount.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
