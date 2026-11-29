package com.bondhunet.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.LinkAnnotation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forward
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.data.Message
import com.bondhunet.app.data.MessagePayloads
import com.bondhunet.app.data.MessageStatus
import com.bondhunet.app.data.MessageType
import com.bondhunet.app.network.FileManifest
import com.bondhunet.app.network.FileTransferService
import com.bondhunet.app.network.MeshProtocol
import com.bondhunet.app.network.MeshService
import com.bondhunet.app.ui.components.InfoCard
import com.bondhunet.app.ui.navigation.Routes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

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
    var notice by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    // Photo / video / file: the picked content is COPIED into the app's
    // own files dir, then the bytes are sent over the mesh by the
    // chunked transfer service — the receiver gets real bytes, not a
    // content-URI that only works on this phone.
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val file = copyPickedFile(context, uri)
                if (file == null) {
                    notice = context.getString(R.string.media_file_too_large)
                    return@launch
                }
                val msg = sendMediaMessage(
                    app, chatId, MessageType.IMAGE, file,
                    context.getString(R.string.attach_image)
                )
                if (msg == null) notice = context.getString(R.string.media_file_too_large)
            }
        }
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val file = copyPickedFile(context, uri)
                if (file == null) {
                    notice = context.getString(R.string.media_file_too_large)
                    return@launch
                }
                val msg = sendMediaMessage(
                    app, chatId, MessageType.VIDEO, file,
                    context.getString(R.string.attach_video)
                )
                if (msg == null) notice = context.getString(R.string.media_file_too_large)
            }
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val file = copyPickedFile(context, uri)
                if (file == null) {
                    notice = context.getString(R.string.media_file_too_large)
                    return@launch
                }
                val msg = sendMediaMessage(
                    app, chatId, MessageType.FILE, file,
                    context.getString(R.string.attach_file)
                )
                if (msg == null) notice = context.getString(R.string.media_file_too_large)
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
        notice?.let {
            InfoCard(it)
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
                    onLongPress = { menuFor = msg },
                    app = app,
                    onLocationClick = { lat, lon ->
                        navController.navigate(Routes.liveMapFocus(lat, lon))
                    }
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
            IconButton(onClick = { pickVideo.launch("video/*") }) {
                Icon(Icons.Filled.Videocam, contentDescription = stringResource(R.string.attach_video))
            }
            IconButton(onClick = { pickFile.launch("*/*") }) {
                Icon(Icons.Filled.AttachFile, contentDescription = stringResource(R.string.attach_file))
            }
            // Share my location as a map-link message (tiny — a normal
            // message, not a file transfer). Works in 1-1 and groups.
            IconButton(onClick = {
                val fix = app.locationTracker.fix.value
                if (fix == null) {
                    notice = context.getString(R.string.no_location)
                    return@IconButton
                }
                notice = null
                scope.launch {
                    val body = MessagePayloads.locationBody(
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        name = context.getString(R.string.chat_share_location)
                    )
                    val msg = app.repository.sendMessage(
                        chatId = chatId,
                        senderId = app.deviceId,
                        senderName = app.displayName,
                        plainBody = context.getString(R.string.chat_location_shared),
                        type = MessageType.LOCATION,
                        storedBody = body
                    )
                    broadcastMessage(app, msg, chatId)
                }
            }) {
                Icon(Icons.Filled.LocationOn, contentDescription = stringResource(R.string.chat_share_location))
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
                                        val body = app.repository.decrypt(msg)
                                        when (MessageType.fromName(msg.type)) {
                                            MessageType.LOCATION -> {
                                                // Forward the same location
                                                // JSON, same message type.
                                                val copy = app.repository.sendMessage(
                                                    chatId = target.id,
                                                    senderId = app.deviceId,
                                                    senderName = app.displayName,
                                                    plainBody = context.getString(R.string.chat_location_shared),
                                                    type = MessageType.LOCATION,
                                                    storedBody = body
                                                )
                                                broadcastMessage(app, copy, target.id)
                                            }
                                            MessageType.IMAGE, MessageType.VIDEO, MessageType.FILE -> {
                                                val local = msg.attachmentPath
                                                    ?.let { File(it) }?.takeIf { it.exists() }
                                                if (local != null) {
                                                    // Re-send the local file
                                                    // as a new transfer.
                                                    sendMediaMessage(
                                                        app, target.id,
                                                        MessageType.fromName(msg.type), local,
                                                        msg.attachmentName
                                                            ?: context.getString(R.string.attach_file)
                                                    )
                                                } else {
                                                    // File not on this phone
                                                    // (yet) — forward the
                                                    // name as plain text.
                                                    val copy = app.repository.sendMessage(
                                                        chatId = target.id,
                                                        senderId = app.deviceId,
                                                        senderName = app.displayName,
                                                        plainBody = msg.attachmentName
                                                            ?: context.getString(R.string.attach_file)
                                                    )
                                                    broadcastMessage(app, copy, target.id)
                                                }
                                            }
                                            else -> {
                                                val copy = app.repository.sendMessage(
                                                    chatId = target.id,
                                                    senderId = app.deviceId,
                                                    senderName = app.displayName,
                                                    plainBody = body
                                                )
                                                broadcastMessage(app, copy, target.id)
                                            }
                                        }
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
    onLongPress: () -> Unit,
    app: BondhuNetApp,
    onLocationClick: (Double, Double) -> Unit
) {
    val type = MessageType.fromName(message.type)
    Card(
        modifier = Modifier
            .fillMaxWidth(0.85f)
            .combinedClickable(onClick = {}, onLongClick = onLongPress)
    ) {
        Column(Modifier.padding(10.dp)) {
            if (!isOutgoing) {
                Text(message.senderName, style = MaterialTheme.typography.labelMedium)
            }
            when (type) {
                MessageType.LOCATION -> {
                    val loc = MessagePayloads.parseLocationBody(plainBody)
                    if (loc != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                Text(
                                    loc.name.ifEmpty {
                                        stringResource(R.string.chat_location_shared)
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "%.5f, %.5f".format(loc.latitude, loc.longitude),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Button(onClick = {
                                onLocationClick(loc.latitude, loc.longitude)
                            }) {
                                Text(stringResource(R.string.chat_location_open_map))
                            }
                        }
                    } else {
                        Text(plainBody, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                MessageType.IMAGE, MessageType.VIDEO, MessageType.FILE -> {
                    val info = MessagePayloads.parseMediaBody(plainBody)
                    if (info != null) {
                        MediaMessageContent(app, message, info)
                    } else {
                        // Old message without a manifest (pre-v1.2): show
                        // the stored text and the file name, if any.
                        Text(
                            message.attachmentName ?: plainBody,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                else -> {
                    // Text with clickable http/https links (opens the
                    // browser when online; offline it just won't load).
                    Text(
                        text = linkifiedText(plainBody),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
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

/**
 * Renders a chat photo / video / file message: the image inline when
 * the file is on this phone, otherwise a tap-to-download card with
 * progress (and a retry when a download failed).
 */
@Composable
private fun MediaMessageContent(
    app: BondhuNetApp,
    message: Message,
    info: MessagePayloads.MediaInfo
) {
    val context = LocalContext.current
    val localFile = message.attachmentPath?.let { File(it) }?.takeIf { it.exists() }
    val progress by app.fileTransferService.progress.collectAsState()
    val failed by app.fileTransferService.failed.collectAsState()
    val active = progress[info.fileId]

    if (localFile != null) {
        when (MessageType.fromName(message.type)) {
            MessageType.IMAGE -> {
                var bitmap by remember(localFile.absolutePath) {
                    mutableStateOf<Bitmap?>(null)
                }
                LaunchedEffect(localFile.absolutePath) {
                    bitmap = withContext(Dispatchers.IO) {
                        val bounds = BitmapFactory.Options().apply {
                            inJustDecodeBounds = true
                        }
                        BitmapFactory.decodeFile(localFile.absolutePath, bounds)
                        val scale = maxOf(
                            1,
                            minOf(bounds.outWidth / 1024, bounds.outHeight / 1024)
                        )
                        BitmapFactory.decodeFile(
                            localFile.absolutePath,
                            BitmapFactory.Options().apply { inSampleSize = scale }
                        )
                    }
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = info.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(220.dp)
                    )
                } else {
                    Text(info.fileName, style = MaterialTheme.typography.bodyMedium)
                }
            }
            else -> {
                FileRow(
                    name = info.fileName,
                    sizeBytes = info.fileSize,
                    onOpen = { openFile(context, localFile) }
                )
            }
        }
        return
    }

    // Not downloaded yet — tap to fetch over the mesh.
    Column {
        Text(info.fileName, style = MaterialTheme.typography.bodyMedium)
        Text(
            formatMediaSize(info.fileSize),
            style = MaterialTheme.typography.bodySmall
        )
        if (active != null) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { active.received.toFloat() / active.total.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                stringResource(R.string.media_downloading) + " " +
                    active.received + "/" + active.total,
                style = MaterialTheme.typography.labelSmall
            )
        } else {
            if (failed[info.fileId] != null) {
                Text(
                    stringResource(R.string.media_download_failed),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Button(onClick = {
                val dir = File(context.filesDir, "media/incoming").apply { mkdirs() }
                val dest = FileTransferService.mediaDestFile(dir, message.id, info.fileName)
                val manifest = FileManifest(
                    fileId = info.fileId,
                    name = info.fileName,
                    sizeBytes = info.fileSize,
                    sha256 = info.sha256,
                    chunkCount = info.chunkCount,
                    kind = FileTransferService.KIND_MEDIA,
                    extra = JSONObject().apply {
                        put("chatId", message.chatId)
                        put("msgType", message.type)
                    }
                )
                app.fileTransferService.startFetch(manifest, dest)
            }) {
                Text(stringResource(R.string.media_tap_to_download))
            }
        }
    }
}

@Composable
private fun FileRow(name: String, sizeBytes: Long, onOpen: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium)
            Text(formatMediaSize(sizeBytes), style = MaterialTheme.typography.bodySmall)
        }
        Button(onClick = onOpen) { Text(stringResource(R.string.media_open_file)) }
    }
}

private fun formatMediaSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}

/** Open a downloaded file with the phone's viewer app (via FileProvider). */
private fun openFile(context: android.content.Context, file: File) {
    val uri = FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(
            uri,
            context.contentResolver.getType(uri) ?: "*/*"
        )
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
}

/** Turn http/https URLs in a message into tappable links. */
@Composable
private fun linkifiedText(text: String): androidx.compose.ui.text.AnnotatedString {
    val urlRegex = Regex("https?://\\S+")
    return buildAnnotatedString {
        var index = 0
        for (match in urlRegex.findAll(text)) {
            if (match.range.first > index) {
                append(text.substring(index, match.range.first))
            }
            withLink(LinkAnnotation.Url(match.value)) {
                pushStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline
                    )
                )
                append(match.value)
                pop()
            }
            index = match.range.last + 1
        }
        if (index < text.length) append(text.substring(index))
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

/**
 * Copy a picked content URI into the app's own files dir
 * (files/media/outgoing/<uuid>_<name>), so the bytes belong to the app
 * and can be served over the mesh. Returns null on any copy error.
 */
private fun copyPickedFile(
    context: android.content.Context,
    uri: Uri
): File? {
    return try {
        val dir = File(context.filesDir, "media/outgoing").apply { mkdirs() }
        val name = (uri.lastPathSegment ?: "file")
            .replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80)
        val dest = File(dir, "${UUID.randomUUID()}_$name")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        dest
    } catch (_: Exception) {
        null
    }
}

/**
 * Send a photo / video / file over the mesh. The manifest (file id,
 * name, size, SHA-256, chunk count) travels inside the chat message
 * body; the bytes follow as 64 KB chunks when a peer asks for them.
 * Returns the message, or null when the file is over the size limit
 * ([FileTransferService.MAX_FILE_BYTES]) or has no bytes.
 */
private suspend fun sendMediaMessage(
    app: BondhuNetApp,
    chatId: String,
    type: MessageType,
    localFile: File,
    displayName: String
): Message? {
    if (!localFile.exists() || localFile.length() == 0L) return null
    if (localFile.length() > FileTransferService.MAX_FILE_BYTES) return null
    val sha256 = withContext(Dispatchers.IO) { FileTransferService.sha256(localFile) }
    val fileId = "msg:${UUID.randomUUID()}"
    val chunkCount = FileTransferService.chunkCountFor(localFile.length())
    val body = MessagePayloads.mediaBody(
        displayText = displayName,
        fileId = fileId,
        fileName = localFile.name,
        fileSize = localFile.length(),
        sha256 = sha256,
        chunkCount = chunkCount
    )
    val msg = app.repository.sendMessage(
        chatId = chatId,
        senderId = app.deviceId,
        senderName = app.displayName,
        plainBody = displayName,
        type = type,
        attachmentPath = localFile.absolutePath,
        attachmentName = localFile.name,
        attachmentSize = localFile.length(),
        storedBody = body
    )
    val manifest = FileManifest(
        fileId = fileId,
        name = localFile.name,
        sizeBytes = localFile.length(),
        sha256 = sha256,
        chunkCount = chunkCount,
        kind = FileTransferService.KIND_MEDIA,
        extra = JSONObject().apply {
            put("chatId", chatId)
            put("msgType", type.name)
        }
    )
    app.fileTransferService.serveFile(manifest, localFile)
    broadcastMessage(app, msg, chatId)
    return msg
}
