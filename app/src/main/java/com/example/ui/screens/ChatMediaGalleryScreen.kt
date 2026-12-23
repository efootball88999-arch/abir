package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.DownloadState
import com.example.media.MediaAttachmentHelper
import com.example.media.MediaDownloadHelper
import com.example.model.ChatMessage
import com.example.model.UiState
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.fileIconForMimeOrName
import com.example.viewmodel.ChatViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

import com.example.group.GroupStores
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.FilterChip

private enum class GalleryTab(val label: String) {
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    FILES("Files"),
    LINKS("Links")
}

private val URL_REGEX = Regex("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", RegexOption.IGNORE_CASE)

private fun isDocumentMessage(msg: ChatMessage): Boolean {
    if (msg.messageType !in listOf("file", "document")) return false
    val m = msg.mediaMimeType.lowercase()
    val n = msg.fileName.lowercase()
    return m.contains("pdf") || m.contains("word") || m.contains("excel") ||
        m.contains("spreadsheet") || m.contains("powerpoint") || m.contains("presentation") ||
        m.startsWith("text/") ||
        n.endsWith(".pdf") || n.endsWith(".doc") || n.endsWith(".docx") ||
        n.endsWith(".xls") || n.endsWith(".xlsx") || n.endsWith(".ppt") ||
        n.endsWith(".pptx") || n.endsWith(".txt") || n.endsWith(".csv")
}

private fun dateHeaderFor(date: Date?): String {
    if (date == null) return "Earlier"
    val cal = Calendar.getInstance().apply { time = date }
    val today = Calendar.getInstance()
    val sameYear = cal.get(Calendar.YEAR) == today.get(Calendar.YEAR)
    val dayDiff = today.get(Calendar.DAY_OF_YEAR) - cal.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Today"
        sameYear && dayDiff == 1 -> "Yesterday"
        else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(date)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatMediaGalleryScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onRequestVideoPip: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val downloadMap by MediaDownloadHelper.downloadStates.collectAsStateWithLifecycle()
    val storeRev by GroupStores.revision.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(GalleryTab.PHOTOS) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var onlyFavourites by remember { mutableStateOf(false) }
    var selectedSender by remember { mutableStateOf<String?>(null) }
    var viewingMedia by remember { mutableStateOf<ChatMessage?>(null) }

    BackHandler(onBack = onBack)

    val chatId = (chatState as? UiState.Success)?.data?.id.orEmpty()
    val favIds = remember(chatId, storeRev) { GroupStores.getFavouriteMedia(context, chatId) }
    val allMessages = (messagesState as? UiState.Success)?.data.orEmpty().filter { !it.deleted }
    val chatTitle = (chatState as? UiState.Success)?.data?.title.orEmpty().ifBlank { "Media Gallery" }
    val totalStorageBytes = remember(allMessages) {
        allMessages.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
    }
    val allSenders = remember(allMessages) {
        allMessages.filter { it.messageType in listOf("image", "video", "voice", "file", "document") }
            .mapNotNull { it.senderName.takeIf(String::isNotBlank) }.distinct().take(8)
    }

    val photos = remember(allMessages) {
        allMessages.filter { it.messageType == "image" }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }
    val videos = remember(allMessages) {
        allMessages.filter { it.messageType == "video" }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }
    val audios = remember(allMessages) {
        allMessages.filter { it.messageType == "voice" }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }
    val documents = remember(allMessages) {
        allMessages.filter { isDocumentMessage(it) }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }
    val otherFiles = remember(allMessages) {
        allMessages.filter { it.messageType in listOf("file", "document") && !isDocumentMessage(it) }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }
    val linkItems = remember(allMessages) {
        allMessages.flatMap { msg ->
            URL_REGEX.findAll(msg.text).map { match -> match.value to msg }.toList()
        }.sortedByDescending { it.second.createdAt?.toDate()?.time ?: 0L }
    }

    val query = searchQuery.trim().lowercase()
    val matchesQuery: (ChatMessage) -> Boolean = { msg ->
        val favOk = !onlyFavourites || msg.id in favIds
        val senderOk = selectedSender == null || msg.senderName == selectedSender
        val textOk = query.isBlank() ||
            msg.fileName.lowercase().contains(query) ||
            msg.text.lowercase().contains(query) ||
            msg.senderName.lowercase().contains(query) ||
            msg.mediaMimeType.lowercase().contains(query)
        favOk && senderOk && textOk
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Media & Files",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = chatTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("gallery_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) searchQuery = ""
                        },
                        modifier = Modifier.testTag("gallery_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Search media"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search filename, caption, sender, or link…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("gallery_search_input")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Storage: ${MediaAttachmentHelper.formatFileSize(totalStorageBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                FilterChip(
                    selected = onlyFavourites,
                    onClick = { onlyFavourites = !onlyFavourites },
                    label = { Text("Favourites") }
                )
                allSenders.forEach { sender ->
                    FilterChip(
                        selected = selectedSender == sender,
                        onClick = { selectedSender = if (selectedSender == sender) null else sender },
                        label = { Text(sender, maxLines = 1) }
                    )
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab.ordinal,
                edgePadding = 12.dp
            ) {
                GalleryTab.entries.forEach { tab ->
                    val count = when (tab) {
                        GalleryTab.PHOTOS -> photos.size
                        GalleryTab.VIDEOS -> videos.size
                        GalleryTab.AUDIO -> audios.size
                        GalleryTab.DOCUMENTS -> documents.size
                        GalleryTab.FILES -> otherFiles.size
                        GalleryTab.LINKS -> linkItems.size
                    }
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = { Text("${tab.label} ($count)") },
                        modifier = Modifier.testTag("gallery_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (selectedTab) {
                GalleryTab.PHOTOS -> {
                    val filtered = photos.filter(matchesQuery)
                    if (filtered.isEmpty()) {
                        EmptyGalleryState("No photos found in this chat.")
                    } else {
                        val grouped = filtered.groupBy { dateHeaderFor(it.createdAt?.toDate()) }
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            grouped.forEach { (header, itemsInDate) ->
                                item(key = "ph_hdr_$header") {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                val rows = itemsInDate.chunked(3)
                                items(rows) { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rowItems.forEach { msg ->
                                            val bmp = remember(msg.id, msg.thumbBase64, msg.mediaBase64) {
                                                val raw = msg.thumbBase64.ifBlank { msg.mediaBase64 }
                                                if (raw.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(raw) else null
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .clickable { viewingMedia = msg }
                                                    .testTag("gallery_photo_${msg.id}")
                                            ) {
                                                if (bmp != null) {
                                                    Image(
                                                        bitmap = bmp.asImageBitmap(),
                                                        contentDescription = msg.fileName.ifBlank { "Photo" },
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                if (msg.isOriginalQuality) {
                                                    Surface(
                                                        color = Color.Black.copy(alpha = 0.65f),
                                                        shape = RoundedCornerShape(4.dp),
                                                        modifier = Modifier
                                                            .align(Alignment.BottomStart)
                                                            .padding(4.dp)
                                                    ) {
                                                        Text(
                                                            text = "HD",
                                                            color = Color(0xFF2CE0D5),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        repeat(3 - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                GalleryTab.VIDEOS -> {
                    val filtered = videos.filter(matchesQuery)
                    if (filtered.isEmpty()) {
                        EmptyGalleryState("No videos found in this chat.")
                    } else {
                        val grouped = filtered.groupBy { dateHeaderFor(it.createdAt?.toDate()) }
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            grouped.forEach { (header, itemsInDate) ->
                                item(key = "vid_hdr_$header") {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                items(itemsInDate, key = { it.id }) { msg ->
                                    val bmp = remember(msg.id, msg.thumbBase64) {
                                        if (msg.thumbBase64.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(msg.thumbBase64) else null
                                    }
                                    val dlState = downloadMap[msg.id] ?: DownloadState.Idle
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewingMedia = msg }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF1F2C34)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (bmp != null) {
                                                    Image(
                                                        bitmap = bmp.asImageBitmap(),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black.copy(alpha = 0.65f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Filled.PlayArrow,
                                                        contentDescription = "Play video",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = msg.fileName.ifBlank { "Video by ${msg.senderName}" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val sub = buildList {
                                                    if (msg.mediaDurationMs > 0L) add(MediaAttachmentHelper.formatDuration(msg.mediaDurationMs))
                                                    if (msg.fileSizeBytes > 0L) add(MediaAttachmentHelper.formatFileSize(msg.fileSizeBytes))
                                                    if (msg.mediaWidth > 0 && msg.mediaHeight > 0) add("${msg.mediaWidth}×${msg.mediaHeight}")
                                                }.joinToString(" • ")
                                                if (sub.isNotBlank()) {
                                                    Text(
                                                        text = sub,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (dlState is DownloadState.Downloading) {
                                                    Text(
                                                        text = "Downloading ${dlState.percent}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                            DownloadActionControls(
                                                dlState = dlState,
                                                onDownload = {
                                                    scope.launch {
                                                        MediaDownloadHelper.saveVideoMessage(
                                                            context = context,
                                                            message = msg,
                                                            onLoadVideoChunks = { m, pct ->
                                                                viewModel.loadVideoChunks(context, m, pct)
                                                            }
                                                        ).onSuccess {
                                                            Toast.makeText(context, "Saved video to $it", Toast.LENGTH_SHORT).show()
                                                        }.onFailure {
                                                            Toast.makeText(context, it.localizedMessage ?: "Download failed", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                onOpen = { done -> MediaDownloadHelper.openDownloadedFile(context, done) },
                                                onShare = { done -> MediaDownloadHelper.shareDownloadedFile(context, done) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                GalleryTab.AUDIO -> {
                    val filtered = audios.filter(matchesQuery)
                    if (filtered.isEmpty()) {
                        EmptyGalleryState("No voice notes or audio shared yet.")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { msg ->
                                val isFav = msg.id in favIds
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Filled.Audiotrack, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(msg.senderName.ifBlank { "Voice Note" }, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                            val dur = MediaAttachmentHelper.formatDuration(msg.mediaDurationMs)
                                            val sizeStr = if (msg.fileSizeBytes > 0L) " • ${MediaAttachmentHelper.formatFileSize(msg.fileSizeBytes)}" else ""
                                            Text("Voice $dur$sizeStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { GroupStores.toggleFavouriteMedia(context, chatId, msg.id) }) {
                                            Icon(
                                                imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                                contentDescription = "Toggle favourite",
                                                tint = if (isFav) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                MediaDownloadHelper.saveVoiceMessage(context, msg)
                                                    .onSuccess { Toast.makeText(context, "Saved audio to $it", Toast.LENGTH_SHORT).show() }
                                                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "Download failed", Toast.LENGTH_SHORT).show() }
                                            }
                                        }) {
                                            Icon(Icons.Filled.Download, contentDescription = "Download audio", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                GalleryTab.DOCUMENTS, GalleryTab.FILES -> {
                    val base = if (selectedTab == GalleryTab.DOCUMENTS) documents else otherFiles
                    val filtered = base.filter(matchesQuery)
                    if (filtered.isEmpty()) {
                        EmptyGalleryState(
                            if (selectedTab == GalleryTab.DOCUMENTS) "No documents shared yet." else "No other files shared yet."
                        )
                    } else {
                        val grouped = filtered.groupBy { dateHeaderFor(it.createdAt?.toDate()) }
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            grouped.forEach { (header, itemsInDate) ->
                                item(key = "doc_hdr_${selectedTab.name}_$header") {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                items(itemsInDate, key = { it.id }) { msg ->
                                    val dlState = downloadMap[msg.id] ?: DownloadState.Idle
                                    GalleryFileRow(
                                        message = msg,
                                        dlState = dlState,
                                        onDownload = {
                                            scope.launch {
                                                MediaDownloadHelper.saveDocumentOrFile(
                                                    context = context,
                                                    message = msg,
                                                    onLoadChunks = { m, pct ->
                                                        viewModel.loadVideoChunks(context, m, pct)
                                                    }
                                                ).onSuccess { done ->
                                                    Toast.makeText(context, "Saved to ${done.savedLocation}", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.localizedMessage ?: "Download failed", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        onOpen = { done -> MediaDownloadHelper.openDownloadedFile(context, done) },
                                        onShare = { done -> MediaDownloadHelper.shareDownloadedFile(context, done) }
                                    )
                                }
                            }
                        }
                    }
                }
                GalleryTab.LINKS -> {
                    val filtered = linkItems.filter { (url, msg) ->
                        query.isBlank() || url.lowercase().contains(query) || matchesQuery(msg)
                    }
                    if (filtered.isEmpty()) {
                        EmptyGalleryState("No links shared in this chat.")
                    } else {
                        val grouped = filtered.groupBy { dateHeaderFor(it.second.createdAt?.toDate()) }
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            grouped.forEach { (header, itemsInDate) ->
                                item(key = "lnk_hdr_$header") {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                items(itemsInDate) { (url, msg) ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                runCatching {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                    context.startActivity(intent)
                                                }.onFailure {
                                                    Toast.makeText(context, "Could not open link", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Filled.Link,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = url,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Shared by ${msg.senderName}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    viewingMedia?.let { mediaMsg ->
        FullScreenMediaViewerDialog(
            message = mediaMsg,
            galleryMessages = if (mediaMsg.messageType == "image") photos else listOf(mediaMsg),
            onLoadVideoChunks = { msg, pct -> viewModel.loadVideoChunks(context, msg, pct) },
            onRequestPip = onRequestVideoPip,
            onDismiss = { viewingMedia = null }
        )
    }
}

@Composable
private fun GalleryFileRow(
    message: ChatMessage,
    dlState: DownloadState,
    onDownload: () -> Unit,
    onOpen: (DownloadState.Complete) -> Unit,
    onShare: (DownloadState.Complete) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = fileIconForMimeOrName(message.mediaMimeType, message.fileName),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = message.fileName.ifBlank { message.text.ifBlank { "File" } },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (message.fileSizeBytes > 0L) add(MediaAttachmentHelper.formatFileSize(message.fileSizeBytes))
                        val ext = message.fileName.substringAfterLast('.', "").uppercase(Locale.getDefault())
                        if (ext.isNotBlank() && ext.length <= 6) add(ext)
                        add(message.senderName)
                    }.joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DownloadActionControls(
                    dlState = dlState,
                    onDownload = onDownload,
                    onOpen = onOpen,
                    onShare = onShare
                )
            }
            if (dlState is DownloadState.Downloading) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Downloading… ${dlState.percent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (dlState is DownloadState.Complete) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { onOpen(dlState) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open")
                    }
                    TextButton(onClick = { onShare(dlState) }) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            } else if (dlState is DownloadState.Failed) {
                Text(
                    text = dlState.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DownloadActionControls(
    dlState: DownloadState,
    onDownload: () -> Unit,
    onOpen: (DownloadState.Complete) -> Unit,
    onShare: (DownloadState.Complete) -> Unit
) {
    when (dlState) {
        is DownloadState.Downloading -> Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                progress = { (dlState.percent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.size(26.dp),
                strokeWidth = 2.5.dp
            )
            Text(
                text = "${dlState.percent}",
                style = MaterialTheme.typography.labelSmall
            )
        }
        is DownloadState.Complete -> Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onOpen(dlState) }) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = "Downloaded - Open",
                    tint = Color(0xFF10B981)
                )
            }
            IconButton(onClick = { onShare(dlState) }) {
                Icon(Icons.Filled.Share, contentDescription = "Share downloaded file")
            }
        }
        else -> IconButton(onClick = onDownload) {
            Icon(
                Icons.Filled.Download,
                contentDescription = "Download file",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun EmptyGalleryState(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
