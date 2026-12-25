package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.media.MediaAttachmentHelper
import com.example.model.UserHandle
import com.example.secretsubgroup.CodeAvailabilityResult
import com.example.secretsubgroup.SecretCodeValidator
import com.example.secretsubgroup.SecretGroupJoinOutcome
import com.example.secretsubgroup.SecretSubGroup
import com.example.secretsubgroup.SecretSubGroupRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object SecretVaultColors {
    val Bg = Color(0xFF0A1412)
    val Header = Color(0xFF0E1D19)
    val Surface = Color(0xFF132621)
    val Card = Color(0xFF17302A)
    val CardBorder = Color(0xFF23493F)
    val Emerald = Color(0xFF10B981)
    val EmeraldBright = Color(0xFF34D399)
    val EmeraldSoft = Color(0xFF064E3B)
    val TextPrimary = Color(0xFFECFDF5)
    val TextSecondary = Color(0xFF9FB8B0)
    val Amber = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)
    val MyBubble = Color(0xFF0D5C46)
    val OtherBubble = Color(0xFF172C27)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretSubGroupsScreen(
    mainGroupId: String,
    mainGroupTitle: String,
    mainGroupMemberUids: List<String>,
    peerHandlesByUid: Map<String, UserHandle>,
    currentUserId: String,
    currentUserName: String,
    repository: SecretSubGroupRepository,
    initialCreateCode: String = "",
    onBack: () -> Unit,
    onOpenSecretSubGroup: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val myGroups by remember(mainGroupId, currentUserId) {
        repository.observeMySecretSubGroups(mainGroupId, currentUserId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var showCreateDialog by remember(initialCreateCode) { mutableStateOf(initialCreateCode.isNotBlank()) }
    var showJoinDialog by remember { mutableStateOf(false) }

    val selectableMembers = remember(mainGroupMemberUids, peerHandlesByUid, currentUserId) {
        mainGroupMemberUids
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
            .map { uid ->
                val handle = peerHandlesByUid[uid]
                SecretMemberChoice(
                    uid = uid,
                    name = handle?.displayName?.ifBlank { handle.handle } ?: "Member ${uid.take(5)}",
                    photoBase64 = handle?.photoBase64.orEmpty()
                )
            }
    }

    Scaffold(
        containerColor = SecretVaultColors.Bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("secret_groups_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = SecretVaultColors.TextPrimary
                        )
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(SecretVaultColors.EmeraldSoft)
                                .border(1.dp, SecretVaultColors.Emerald.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = null,
                                tint = SecretVaultColors.EmeraldBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Private Rooms",
                                color = SecretVaultColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = mainGroupTitle.ifBlank { "Group" },
                                color = SecretVaultColors.EmeraldBright.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SecretVaultColors.Header
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(
                        listOf(SecretVaultColors.Header, SecretVaultColors.Bg)
                    )
                )
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))

            // Primary actions: Create & Join
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SecretVaultColors.Emerald,
                        contentColor = Color(0xFF04261B)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("create_secret_group_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Secret", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showJoinDialog = true },
                    border = BorderStroke(1.dp, SecretVaultColors.Emerald.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = SecretVaultColors.EmeraldBright
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("join_secret_group_button")
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Join with Code", fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }

            Spacer(Modifier.height(14.dp))

            // Strict privacy banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SecretVaultColors.Surface,
                border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = null,
                        tint = SecretVaultColors.EmeraldBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Each Secret Group is strictly isolated. Only approved members can view its name, members, media, or messages.",
                        color = SecretVaultColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MY SECRET GROUPS",
                    color = SecretVaultColors.EmeraldBright,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "${myGroups.size} active",
                    color = SecretVaultColors.TextSecondary,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(10.dp))

            if (myGroups.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SecretVaultColors.Surface,
                    border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(SecretVaultColors.EmeraldSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = null,
                                tint = SecretVaultColors.EmeraldBright,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "No Secret Groups yet",
                            color = SecretVaultColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Create a private sub-group with a unique Secret Code, or enter a code you received to join.",
                            color = SecretVaultColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(myGroups, key = { it.secretGroupId.ifBlank { it.id } }) { sg ->
                        SecretSubGroupCard(
                            group = sg,
                            currentUserId = currentUserId,
                            onClick = { onOpenSecretSubGroup(sg.secretGroupId.ifBlank { sg.id }) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateSecretSubGroupDialog(
            mainGroupId = mainGroupId,
            members = selectableMembers,
            repository = repository,
            initialCode = initialCreateCode,
            onDismiss = { showCreateDialog = false },
            onCreated = { created ->
                showCreateDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar("Private room \"${created.groupName}\" created.")
                }
                onOpenSecretSubGroup(created.secretGroupId)
            }
        )
    }

    if (showJoinDialog) {
        JoinSecretSubGroupDialog(
            parentMainGroupId = mainGroupId,
            requesterDisplayName = currentUserName,
            repository = repository,
            onDismiss = { showJoinDialog = false },
            onOutcome = { outcome ->
                when (outcome) {
                    is SecretGroupJoinOutcome.AlreadyMember -> {
                        showJoinDialog = false
                        onOpenSecretSubGroup(outcome.secretGroupId)
                    }
                    is SecretGroupJoinOutcome.JoinedDirectly -> {
                        showJoinDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar("Joined Secret Group!")
                        }
                        onOpenSecretSubGroup(outcome.secretGroupId)
                    }
                    is SecretGroupJoinOutcome.ApprovalRequested -> {
                        showJoinDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Join request sent to the Secret Group Admin. Group details remain hidden until approved."
                            )
                        }
                    }
                    else -> Unit
                }
            }
        )
    }
}

private data class SecretMemberChoice(
    val uid: String,
    val name: String,
    val photoBase64: String
)

@Composable
private fun SecretSubGroupCard(
    group: SecretSubGroup,
    currentUserId: String,
    onClick: () -> Unit
) {
    val isAdmin = group.isAdmin(currentUserId)
    val isOwner = group.isOwner(currentUserId)
    val timeText = remember(group.lastMessageAt) {
        val d = group.lastMessageAt?.toDate() ?: return@remember ""
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(d)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = SecretVaultColors.Card,
        border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("secret_group_card_${group.secretGroupId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SecretAvatarCircle(
                name = group.groupName,
                imageBase64 = group.groupImageBase64,
                sizeDp = 50
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = "Locked",
                        tint = SecretVaultColors.EmeraldBright,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = group.groupName.ifBlank { "Secret Group" },
                        color = SecretVaultColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isOwner || isAdmin) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SecretVaultColors.EmeraldSoft
                        ) {
                            Text(
                                text = if (isOwner) "OWNER" else "ADMIN",
                                color = SecretVaultColors.EmeraldBright,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = group.lastMessageText.ifBlank { "Encrypted private space" },
                    color = SecretVaultColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Group,
                            contentDescription = null,
                            tint = SecretVaultColors.TextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "${group.memberIds.size} members",
                            color = SecretVaultColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    if (group.joinApprovalRequired) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                tint = SecretVaultColors.Amber,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Approval On",
                                color = SecretVaultColors.Amber,
                                fontSize = 11.sp
                            )
                        }
                    }
                    if (group.disappearingHours > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Timer,
                                contentDescription = null,
                                tint = SecretVaultColors.EmeraldBright,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "${group.disappearingHours}h",
                                color = SecretVaultColors.EmeraldBright,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
            if (timeText.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timeText,
                    color = SecretVaultColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
internal fun SecretAvatarCircle(
    name: String,
    imageBase64: String,
    sizeDp: Int = 44
) {
    val cachedBmp = remember(imageBase64) {
        if (imageBase64.isBlank()) null
        else com.example.media.MediaAttachmentHelper.getCachedBase64Bitmap(imageBase64)
    }
    val bmp by androidx.compose.runtime.produceState(initialValue = cachedBmp, key1 = imageBase64) {
        if (cachedBmp != null) {
            value = cachedBmp
        } else if (imageBase64.isNotBlank()) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.example.media.MediaAttachmentHelper.decodeBase64Bitmap(imageBase64, maxDim = 256)
            }
        } else {
            value = null
        }
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(SecretVaultColors.EmeraldSoft)
            .border(1.5.dp, SecretVaultColors.Emerald.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val avatarBmp = bmp
        if (avatarBmp != null) {
            Image(
                bitmap = avatarBmp.asImageBitmap(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = name.trim().take(2).uppercase(Locale.US).ifBlank { "SG" },
                color = SecretVaultColors.EmeraldBright,
                fontWeight = FontWeight.Bold,
                fontSize = (sizeDp * 0.34f).sp
            )
        }
    }
}

@Composable
private fun CreateSecretSubGroupDialog(
    mainGroupId: String,
    members: List<SecretMemberChoice>,
    repository: SecretSubGroupRepository,
    initialCode: String = "",
    onDismiss: () -> Unit,
    onCreated: (SecretSubGroup) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var groupName by remember { mutableStateOf("") }
    var groupDesc by remember { mutableStateOf("") }
    var groupRules by remember { mutableStateOf("") }
    var secretCode by remember(initialCode) { mutableStateOf(initialCode.uppercase(Locale.US)) }
    var joinApprovalRequired by remember { mutableStateOf(true) }
    var avatarBase64 by remember { mutableStateOf("") }

    val selectedMemberIds = remember { mutableStateListOf<String>() }
    val selectedAdminIds = remember { mutableStateListOf<String>() }

    var isCheckingCode by remember { mutableStateOf(false) }
    var codeStatus by remember { mutableStateOf<CodeAvailabilityResult?>(null) }
    var isCreating by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaAttachmentHelper.prepareProfilePhotoFromUri(context, uri)
                    .onSuccess { b64 -> avatarBase64 = b64 }
                    .onFailure { submitError = it.localizedMessage ?: "Failed to load image." }
            }
        }
    }

    // Live debounced case-insensitive Secret Code uniqueness check
    LaunchedEffect(secretCode) {
        val raw = secretCode.trim()
        if (raw.isEmpty()) {
            codeStatus = null
            isCheckingCode = false
            return@LaunchedEffect
        }
        val fmtErr = SecretCodeValidator.validateFormat(raw)
        if (fmtErr != null) {
            codeStatus = CodeAvailabilityResult.Invalid(fmtErr)
            isCheckingCode = false
            return@LaunchedEffect
        }
        isCheckingCode = true
        delay(380L)
        codeStatus = repository.checkCodeAvailability(raw)
        isCheckingCode = false
    }

    Dialog(
        onDismissRequest = { if (!isCreating) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            color = SecretVaultColors.Bg,
            border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = SecretVaultColors.EmeraldBright)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Create Secret Group",
                            color = SecretVaultColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                    IconButton(onClick = { if (!isCreating) onDismiss() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = SecretVaultColors.TextSecondary)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Optional group avatar picker (zero-permission Photo Picker)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            SecretAvatarCircle(
                                name = groupName.ifBlank { "SG" },
                                imageBase64 = avatarBase64,
                                sizeDp = 62
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(SecretVaultColors.Emerald),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.CameraAlt,
                                    contentDescription = "Choose Photo",
                                    tint = Color(0xFF04261B),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Text(
                            text = "Tap avatar to choose a Secret Group picture (optional).",
                            color = SecretVaultColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    VaultTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = "Secret Group Name *",
                        testTag = "create_secret_name_input"
                    )
                    VaultTextField(
                        value = groupDesc,
                        onValueChange = { groupDesc = it },
                        label = "Description",
                        singleLine = false,
                        testTag = "create_secret_desc_input"
                    )
                    VaultTextField(
                        value = groupRules,
                        onValueChange = { groupRules = it },
                        label = "Group Rules (optional)",
                        singleLine = false,
                        testTag = "create_secret_rules_input"
                    )

                    // Unique Secret Code input + real-time availability feedback
                    Column {
                        VaultTextField(
                            value = secretCode,
                            onValueChange = { secretCode = it.uppercase(Locale.US).replace(" ", "") },
                            label = "Unique Secret Code * (e.g. VIP258)",
                            testTag = "create_secret_code_input",
                            trailingIcon = {
                                if (isCheckingCode) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = SecretVaultColors.EmeraldBright
                                    )
                                } else {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                isCheckingCode = true
                                                codeStatus = repository.checkCodeAvailability(secretCode)
                                                isCheckingCode = false
                                            }
                                        }
                                    ) {
                                        Text("Check", color = SecretVaultColors.EmeraldBright, fontSize = 12.sp)
                                    }
                                }
                            }
                        )
                        codeStatus?.let { st ->
                            val isOk = st is CodeAvailabilityResult.Available
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isOk) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (isOk) SecretVaultColors.EmeraldBright else SecretVaultColors.Danger,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = st.statusMessage(),
                                    color = if (isOk) SecretVaultColors.EmeraldBright else SecretVaultColors.Danger,
                                    fontSize = 12.sp,
                                    modifier = Modifier.testTag("secret_code_status_text")
                                )
                            }
                        }
                    }

                    // Join Approval switch
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SecretVaultColors.Surface,
                        border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Join Approval Required",
                                    color = SecretVaultColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (joinApprovalRequired)
                                        "Code sends a private request to admins before joining."
                                    else
                                        "Valid Secret Code lets Main Group members join directly.",
                                    color = SecretVaultColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = joinApprovalRequired,
                                onCheckedChange = { joinApprovalRequired = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF04261B),
                                    checkedTrackColor = SecretVaultColors.Emerald
                                ),
                                modifier = Modifier.testTag("create_secret_approval_switch")
                            )
                        }
                    }

                    // Member & Admin selection from Main Group
                    Text(
                        text = "SELECT MEMBERS FROM MAIN GROUP (${selectedMemberIds.size} selected)",
                        color = SecretVaultColors.EmeraldBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )

                    if (selectedMemberIds.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            selectedMemberIds.forEach { uid ->
                                val m = members.firstOrNull { it.uid == uid } ?: return@forEach
                                val isAdm = uid in selectedAdminIds
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isAdm) SecretVaultColors.Amber.copy(alpha = 0.2f) else SecretVaultColors.EmeraldSoft,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isAdm) SecretVaultColors.Amber.copy(alpha = 0.6f) else SecretVaultColors.Emerald.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Text(
                                        text = if (isAdm) "${m.name} • Admin" else m.name,
                                        color = if (isAdm) SecretVaultColors.Amber else SecretVaultColors.EmeraldBright,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (members.isEmpty()) {
                        Text(
                            text = "You can create this Secret Group now and let Main Group members join using the Secret Code.",
                            color = SecretVaultColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    } else {
                        members.forEach { member ->
                            val isSelected = member.uid in selectedMemberIds
                            val isAdmin = member.uid in selectedAdminIds
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) SecretVaultColors.Card else SecretVaultColors.Surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) SecretVaultColors.Emerald.copy(alpha = 0.5f) else SecretVaultColors.CardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isSelected) {
                                            selectedMemberIds.remove(member.uid)
                                            selectedAdminIds.remove(member.uid)
                                        } else {
                                            selectedMemberIds.add(member.uid)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            if (checked && member.uid !in selectedMemberIds) {
                                                selectedMemberIds.add(member.uid)
                                            } else if (!checked) {
                                                selectedMemberIds.remove(member.uid)
                                                selectedAdminIds.remove(member.uid)
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = SecretVaultColors.Emerald,
                                            checkmarkColor = Color(0xFF04261B),
                                            uncheckedColor = SecretVaultColors.TextSecondary
                                        )
                                    )
                                    SecretAvatarCircle(member.name, member.photoBase64, sizeDp = 34)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = member.name,
                                        color = SecretVaultColors.TextPrimary,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isSelected) {
                                        TextButton(
                                            onClick = {
                                                if (isAdmin) selectedAdminIds.remove(member.uid)
                                                else selectedAdminIds.add(member.uid)
                                            }
                                        ) {
                                            Text(
                                                text = if (isAdmin) "Admin ✓" else "+ Admin",
                                                color = if (isAdmin) SecretVaultColors.Amber else SecretVaultColors.TextSecondary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    submitError?.let { err ->
                        Text(
                            text = err,
                            color = SecretVaultColors.Danger,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isCreating,
                        border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Cancel", color = SecretVaultColors.TextSecondary)
                    }
                    Button(
                        onClick = {
                            submitError = null
                            if (groupName.isBlank()) {
                                submitError = "Please enter a Secret Group Name."
                                return@Button
                            }
                            if (codeStatus !is CodeAvailabilityResult.Available) {
                                submitError = codeStatus?.statusMessage()
                                    ?: "Please enter an available Secret Code."
                                return@Button
                            }
                            isCreating = true
                            scope.launch {
                                repository.createSecretSubGroup(
                                    parentMainGroupId = mainGroupId,
                                    groupName = groupName,
                                    groupDescription = groupDesc,
                                    groupImageBase64 = avatarBase64,
                                    rawSecretCode = secretCode,
                                    selectedMemberIds = selectedMemberIds.toList(),
                                    selectedAdminIds = selectedAdminIds.toList(),
                                    joinApprovalRequired = joinApprovalRequired,
                                    groupRules = groupRules
                                ).onSuccess { created ->
                                    isCreating = false
                                    onCreated(created)
                                }.onFailure { err ->
                                    isCreating = false
                                    submitError = err.localizedMessage ?: "Failed to create Secret Group."
                                }
                            }
                        },
                        enabled = !isCreating && !isCheckingCode && codeStatus is CodeAvailabilityResult.Available && groupName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SecretVaultColors.Emerald,
                            contentColor = Color(0xFF04261B)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("confirm_create_secret_group_button")
                    ) {
                        if (isCreating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF04261B)
                            )
                        } else {
                            Text("Create (${selectedMemberIds.size + 1})", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JoinSecretSubGroupDialog(
    parentMainGroupId: String,
    requesterDisplayName: String,
    repository: SecretSubGroupRepository,
    onDismiss: () -> Unit,
    onOutcome: (SecretGroupJoinOutcome) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var isJoining by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = { if (!isJoining) onDismiss() }) {
        Surface(
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            color = SecretVaultColors.Bg,
            border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = SecretVaultColors.EmeraldBright)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Join Secret Group",
                        color = SecretVaultColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                Text(
                    text = "Enter the Secret Code shared with you. Group details stay completely hidden until authorized.",
                    color = SecretVaultColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                VaultTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase(Locale.US).replace(" ", "")
                        errorMsg = null
                    },
                    label = "Secret Code",
                    testTag = "join_secret_code_input"
                )
                errorMsg?.let { err ->
                    Text(text = err, color = SecretVaultColors.Danger, fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isJoining,
                        border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Cancel", color = SecretVaultColors.TextSecondary)
                    }
                    Button(
                        onClick = {
                            if (code.isBlank()) {
                                errorMsg = "Please enter a Secret Code."
                                return@Button
                            }
                            isJoining = true
                            errorMsg = null
                            scope.launch {
                                val res = repository.joinBySecretCode(
                                    context = context,
                                    parentMainGroupId = parentMainGroupId,
                                    rawCode = code,
                                    requesterDisplayName = requesterDisplayName,
                                    probeOnly = false
                                )
                                isJoining = false
                                when (res) {
                                    is SecretGroupJoinOutcome.AlreadyMember,
                                    is SecretGroupJoinOutcome.JoinedDirectly,
                                    is SecretGroupJoinOutcome.ApprovalRequested -> onOutcome(res)
                                    SecretGroupJoinOutcome.NotFound ->
                                        errorMsg = "No Secret Group found for this code in this Main Group."
                                    SecretGroupJoinOutcome.WrongCode ->
                                        errorMsg = "Incorrect Secret Code. Please try again."
                                    SecretGroupJoinOutcome.Banned ->
                                        errorMsg = "You have been banned from this Secret Group."
                                    is SecretGroupJoinOutcome.LockedOut ->
                                        errorMsg = "Too many attempts. Locked for ${res.remainingSeconds}s."
                                    is SecretGroupJoinOutcome.Error ->
                                        errorMsg = res.message
                                }
                            }
                        },
                        enabled = !isJoining && code.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SecretVaultColors.Emerald,
                            contentColor = Color(0xFF04261B)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("confirm_join_secret_group_button")
                    ) {
                        if (isJoining) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF04261B)
                            )
                        } else {
                            Text("Join", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VaultTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    singleLine: Boolean = true,
    testTag: String = "",
    trailingIcon: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = SecretVaultColors.TextSecondary) },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 3,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SecretVaultColors.Emerald,
            unfocusedBorderColor = SecretVaultColors.CardBorder,
            focusedTextColor = SecretVaultColors.TextPrimary,
            unfocusedTextColor = SecretVaultColors.TextPrimary,
            focusedContainerColor = SecretVaultColors.Surface,
            unfocusedContainerColor = SecretVaultColors.Surface,
            cursorColor = SecretVaultColors.EmeraldBright
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    )
}
