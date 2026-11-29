package com.bondhunet.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forward
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.data.Message
import com.bondhunet.app.data.MessageStatus
import com.bondhunet.app.data.MessageType
import com.bondhunet.app.network.MeshProtocol
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.ui.components.InfoCard
import com.bondhunet.app.ui.navigation.Routes
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun MessengerScreen(app: BondhuNetApp, navController: NavController) {
    val chats by app.repository.chats.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.new_chat))
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.message_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            )
            if (chats.isEmpty()) {
                InfoCard(stringResource(R.string.chat_list_empty))
            } else {
                LazyColumn {
                    items(chats.filter { it.name.contains(query, ignoreCase = true) }) { chat ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable {
                                    scope.launch { app.repository.markChatRead(chat.id) }
                                    navController.navigate(Routes.chat(chat.id))
                                }
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(chat.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        chat.lastMessagePreview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (chat.unreadCount > 0) {
                                    Text(
                                        "${chat.unreadCount}",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(stringResource(R.string.new_chat)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.chat_name_hint)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newName.isNotBlank()) {
                        scope.launch {
                            val chat = app.repository.createChat(
                                peerId = "peer-${newName.hashCode()}",
                                peerName = newName.trim()
                            )
                            showCreate = false
                            navController.navigate(Routes.chat(chat.id))
                        }
                    }
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = {
                Button(onClick = { showCreate = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
fun ChatScreen(app: BondhuNetApp, chatId: String, navController: NavController) {
    val messages by app.repository.messages(chatId).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Message?>(null) }
    var editTarget by remember { mutableStateOf<Message?>(null) }
    var editText by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<Message?>(null) }
    var forwardMessage by remember { mutableStateOf<Message?>(null) }
    val listState = rememberLazyListState()

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val msg = app.repository.sendMessage(
                    chatId = chatId,
                    senderId = app.deviceId,
                    senderName = app.displayName,
                    plainBody = context.getString(R.string.attach_image),
                    type = MessageType.IMAGE,
                    attachmentPath = uri.toString(),
                    attachmentName = uri.lastPathSegment ?: "image"
                )
                broadcastMessage(app, msg, chatId)
            }
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val msg = app.repository.sendMessage(
                    chatId = chatId,
                    senderId = app.deviceId,
                    senderName = app.displayName,
                    plainBody = context.getString(R.string.attach_file),
                    type = MessageType.FILE,
                    attachmentPath = uri.toString(),
                    attachmentName = uri.lastPathSegment ?: "file"
                )
                broadcastMessage(app, msg, chatId)
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Column(Modifier.fillMaxSize()) {
        if (!MeshService.isConnectedStatic()) {
            InfoCard(stringResource(R.string.queued_offline))
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val plain = remember(msg.bodyCipher) { app.repository.decrypt(msg) }
                MessageBubble(
                    message = msg,
                    plainBody = plain,
                    isOutgoing = msg.isOutgoing,
                    onLongPress = { menuFor = msg }
                )
            }
        }
        if (replyTo != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.reply) + ": " +
                        app.repository.decrypt(replyTo!!).take(40),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { replyTo = null }) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cancel))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { pickImage.launch("image/*") }) {
                Icon(Icons.Filled.Image, contentDescription = stringResource(R.string.attach_image))
            }
            IconButton(onClick = { pickFile.launch("*/*") }) {
                Icon(Icons.Filled.AttachFile, contentDescription = stringResource(R.string.attach_file))
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(R.string.type_message)) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = {
                if (input.isBlank()) return@IconButton
                val body = input
                input = ""
                val replyId = replyTo?.id
                replyTo = null
                scope.launch {
                    val msg = app.repository.sendMessage(
                        chatId = chatId,
                        senderId = app.deviceId,
                        senderName = app.displayName,
                        plainBody = body,
                        replyToId = replyId
                    )
                    broadcastMessage(app, msg, chatId)
                }
            }) {
                Icon(Icons.Filled.Send, contentDescription = stringResource(R.string.send))
            }
        }
    }

    // Long-press menu: reply / forward / edit (own) / delete.
    menuFor?.let { msg ->
        DropdownMenu(
            expanded = true,
            onDismissRequest = { menuFor = null }
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.reply)) },
                leadingIcon = { Icon(Icons.Filled.Reply, contentDescription = null) },
                onClick = { replyTo = msg; menuFor = null }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.forward)) },
                leadingIcon = { Icon(Icons.Filled.Forward, contentDescription = null) },
                onClick = { forwardMessage = msg; menuFor = null }
            )
            if (msg.isOutgoing) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.edit_message)) },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = {
                        editTarget = msg
                        editText = app.repository.decrypt(msg)
                        menuFor = null
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete_message)) },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                onClick = {
                    menuFor = null
                    scope.launch { app.repository.deleteMessage(msg.id) }
                }
            )
        }
    }

    // Forward picker: choose a chat to forward the message to.
    forwardMessage?.let { msg ->
        val chats by app.repository.chats.collectAsState(initial = emptyList())
        AlertDialog(
            onDismissRequest = { forwardMessage = null },
            title = { Text(stringResource(R.string.forward)) },
            text = {
                LazyColumn {
                    items(chats.filter { it.id != chatId }) { target ->
                        Text(
                            target.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        val copy = app.repository.sendMessage(
                                            chatId = target.id,
                                            senderId = app.deviceId,
                                            senderName = app.displayName,
                                            plainBody = app.repository.decrypt(msg)
                                        )
                                        broadcastMessage(app, copy, target.id)
                                    }
                                    forwardMessage = null
                                }
                                .padding(vertical = 10.dp)
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                Button(onClick = { forwardMessage = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    editTarget?.let { msg ->
        AlertDialog(
            onDismissRequest = { editTarget = null },
            title = { Text(stringResource(R.string.edit_message)) },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    singleLine = false
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch { app.repository.editMessage(msg.id, editText) }
                    editTarget = null
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                Button(onClick = { editTarget = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: Message,
    plainBody: String,
    isOutgoing: Boolean,
    onLongPress: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth(0.85f)
            .combinedClickable(onClick = {}, onLongClick = onLongPress)
    ) {
        Column(Modifier.padding(10.dp)) {
            if (!isOutgoing) {
                Text(message.senderName, style = MaterialTheme.typography.labelMedium)
            }
            Text(plainBody, style = MaterialTheme.typography.bodyLarge)
            if (message.edited) {
                Text(stringResource(R.string.message_edited), style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    statusText(message.status),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                when (message.status) {
                    MessageStatus.READ.name -> Icon(Icons.Filled.DoneAll, contentDescription = stringResource(R.string.read))
                    MessageStatus.DELIVERED.name, MessageStatus.SENT.name ->
                        Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.delivered))
                    else -> Text(stringResource(R.string.queued_offline), style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onLongPress) {
                    Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit_message))
                }
            }
        }
    }
}

@Composable
private fun statusText(status: String): String {
    return when (status) {
        MessageStatus.QUEUED.name -> stringResource(R.string.queued_offline)
        MessageStatus.SENT.name -> stringResource(R.string.sent)
        MessageStatus.DELIVERED.name -> stringResource(R.string.delivered)
        MessageStatus.READ.name -> stringResource(R.string.read)
        else -> status
    }
}

/** Broadcast a message frame over the mesh (relayed, TTL-limited). */
private fun broadcastMessage(app: BondhuNetApp, msg: Message, chatId: String) {
    if (!MeshService.isConnectedStatic()) return // stays QUEUED in Room; retried on reconnect
    val payload = JSONObject().apply {
        put("type", "TEXT")
        put("msgId", msg.id)
        put("chatId", chatId)
        put("senderId", msg.senderId)
        put("senderName", msg.senderName)
        put("body", app.repository.decrypt(msg))
        put("msgType", msg.type)
    }
    val relay = MeshProtocol.wrapRelay(payload, MeshProtocol.newSeenId())
    MeshService.broadcastStatic(relay)
    // Mark sent; delivery/read receipts arrive as frames in a later version.
    app.appScope.launch {
        app.repository.markMessageStatus(msg.id, MessageStatus.SENT)
    }
}
