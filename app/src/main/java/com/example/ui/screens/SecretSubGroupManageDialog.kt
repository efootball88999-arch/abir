package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.media.MediaAttachmentHelper
import com.example.secretsubgroup.CodeAvailabilityResult
import com.example.secretsubgroup.SecretCodeValidator
import com.example.secretsubgroup.SecretGroupJoinRequest
import com.example.secretsubgroup.SecretSubGroup
import com.example.secretsubgroup.SecretSubGroupMessage
import com.example.secretsubgroup.SecretSubGroupRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun SecretSubGroupManageDialog(
    group: SecretSubGroup,
    currentUserId: String,
    memberNamesByUid: Map<String, String>,
    memberPhotosByUid: Map<String, String>,
    pendingRequests: List<SecretGroupJoinRequest>,
    messages: List<SecretSubGroupMessage>,
    repository: SecretSubGroupRepository,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    onGroupExitedOrDeleted: () -> Unit,
    onOpenVaultHub: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val isOwner = group.isOwner(currentUserId)
    val isAdmin = group.isAdmin(currentUserId)

    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Info",
        "Members",
        if (pendingRequests.isNotEmpty() && isAdmin) "Security (${pendingRequests.size})" else "Security",
        "Media"
    )

    // Info edit state
    var editName by remember(group.groupName) { mutableStateOf(group.groupName) }
    var editDesc by remember(group.groupDescription) { mutableStateOf(group.groupDescription) }
    var editRules by remember(group.groupRules) { mutableStateOf(group.groupRules) }
    var editAvatar by remember(group.groupImageBase64) { mutableStateOf(group.groupImageBase64) }
    var isSavingInfo by remember { mutableStateOf(false) }

    // Secret code change state
    var newCode by remember { mutableStateOf("") }
    var isCheckingNewCode by remember { mutableStateOf(false) }
    var newCodeStatus by remember { mutableStateOf<CodeAvailabilityResult?>(null) }
    var isChangingCode by remember { mutableStateOf(false) }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaAttachmentHelper.prepareProfilePhotoFromUri(context, uri)
                    .onSuccess { editAvatar = it }
                    .onFailure { onShowMessage(it.localizedMessage ?: "Failed to load image.") }
            }
        }
    }

    LaunchedEffect(newCode) {
        val raw = newCode.trim()
        if (raw.isEmpty()) {
            newCodeStatus = null
            isCheckingNewCode = false
            return@LaunchedEffect
        }
        val fmt = SecretCodeValidator.validateFormat(raw)
        if (fmt != null) {
            newCodeStatus = CodeAvailabilityResult.Invalid(fmt)
            isCheckingNewCode = false
            return@LaunchedEffect
        }
        isCheckingNewCode = true
        delay(350L)
        newCodeStatus = repository.checkCodeAvailability(raw)
        isCheckingNewCode = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            color = SecretVaultColors.Bg,
            border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.padding(top = 12.dp, bottom = 14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Secret Group Settings",
                        color = SecretVaultColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = SecretVaultColors.TextSecondary)
                    }
                }

                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = SecretVaultColors.Header,
                    contentColor = SecretVaultColors.EmeraldBright,
                    indicator = { positions ->
                        SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(positions[activeTab]),
                            color = SecretVaultColors.EmeraldBright
                        )
                    }
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            text = {
                                Text(
                                    text = title,
                                    fontSize = 12.sp,
                                    fontWeight = if (activeTab == idx) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            selectedContentColor = SecretVaultColors.EmeraldBright,
                            unselectedContentColor = SecretVaultColors.TextSecondary
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (activeTab) {
                        0 -> {
                            // INFO TAB
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clickable(enabled = isAdmin) {
                                            avatarPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    SecretAvatarCircle(editName.ifBlank { "SG" }, editAvatar, sizeDp = 64)
                                    if (isAdmin) {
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
                                                contentDescription = "Edit photo",
                                                tint = Color(0xFF04261B),
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.groupName,
                                        color = SecretVaultColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp
                                    )
                                    Text(
                                        text = "${group.memberIds.size} members • ${group.adminIds.size} admin(s)",
                                        color = SecretVaultColors.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                    if (isAdmin) {
                                        Text(
                                            text = "Tap picture to change avatar",
                                            color = SecretVaultColors.EmeraldBright,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            if (isAdmin) {
                                VaultTextField(value = editName, onValueChange = { editName = it }, label = "Group Name")
                                VaultTextField(value = editDesc, onValueChange = { editDesc = it }, label = "Description", singleLine = false)
                                VaultTextField(value = editRules, onValueChange = { editRules = it }, label = "Rules", singleLine = false)
                                Button(
                                    onClick = {
                                        if (editName.isBlank()) {
                                            onShowMessage("Group name cannot be empty.")
                                            return@Button
                                        }
                                        isSavingInfo = true
                                        scope.launch {
                                            repository.updateGroupInfo(
                                                secretGroupId = group.secretGroupId,
                                                newName = editName,
                                                newDesc = editDesc,
                                                newRules = editRules,
                                                newImageBase64 = editAvatar
                                            ).onSuccess {
                                                onShowMessage("Group info updated.")
                                            }.onFailure {
                                                onShowMessage(it.localizedMessage ?: "Failed to save.")
                                            }
                                            isSavingInfo = false
                                        }
                                    },
                                    enabled = !isSavingInfo,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SecretVaultColors.Emerald,
                                        contentColor = Color(0xFF04261B)
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    if (isSavingInfo) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF04261B))
                                    else Text("Save Group Info", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                InfoReadOnlyBlock("Description", group.groupDescription.ifBlank { "No description set." })
                                InfoReadOnlyBlock("Rules", group.groupRules.ifBlank { "No rules specified." })
                            }

                            Spacer(Modifier.height(4.dp))
                            if (onOpenVaultHub != null) {
                                OutlinedButton(
                                    onClick = onOpenVaultHub,
                                    border = BorderStroke(1.dp, SecretVaultColors.Emerald.copy(alpha = 0.6f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SecretVaultColors.EmeraldBright),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("View All / Create New", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (isOwner) {
                                OutlinedButton(
                                    onClick = { showDeleteConfirm = true },
                                    border = BorderStroke(1.dp, SecretVaultColors.Danger.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SecretVaultColors.Danger),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("delete_secret_group_button")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Delete Secret Group", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showLeaveConfirm = true },
                                    border = BorderStroke(1.dp, SecretVaultColors.Danger.copy(alpha = 0.7f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SecretVaultColors.Danger),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("leave_secret_group_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Leave Secret Group", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        1 -> {
                            // MEMBERS TAB
                            Text(
                                text = "ACTIVE MEMBERS (${group.memberIds.size})",
                                color = SecretVaultColors.EmeraldBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            group.memberIds.forEach { mUid ->
                                val name = memberNamesByUid[mUid] ?: if (mUid == currentUserId) "You" else "Member ${mUid.take(5)}"
                                val photo = memberPhotosByUid[mUid].orEmpty()
                                val mIsOwner = group.isOwner(mUid)
                                val mIsAdmin = group.isAdmin(mUid)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = SecretVaultColors.Card,
                                    border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SecretAvatarCircle(name, photo, sizeDp = 40)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (mUid == currentUserId) "$name (You)" else name,
                                                color = SecretVaultColors.TextPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = when {
                                                    mIsOwner -> "Owner"
                                                    mIsAdmin -> "Admin"
                                                    else -> "Member"
                                                },
                                                color = when {
                                                    mIsOwner -> SecretVaultColors.EmeraldBright
                                                    mIsAdmin -> SecretVaultColors.Amber
                                                    else -> SecretVaultColors.TextSecondary
                                                },
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (isAdmin && !mIsOwner && mUid != currentUserId) {
                                            IconButton(
                                                onClick = {
                                                    val nextAdmins = if (mUid in group.adminIds) {
                                                        group.adminIds - mUid
                                                    } else {
                                                        group.adminIds + mUid
                                                    }
                                                    scope.launch {
                                                        repository.updateMemberRolesOrAccess(
                                                            secretGroupId = group.secretGroupId,
                                                            nextAdmins = nextAdmins
                                                        ).onSuccess {
                                                            onShowMessage(if (mUid in nextAdmins) "$name promoted to Admin." else "$name demoted.")
                                                        }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Filled.AdminPanelSettings,
                                                    contentDescription = if (mIsAdmin) "Demote" else "Promote to Admin",
                                                    tint = if (mIsAdmin) SecretVaultColors.Amber else SecretVaultColors.TextSecondary
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        repository.updateMemberRolesOrAccess(
                                                            secretGroupId = group.secretGroupId,
                                                            nextMembers = group.memberIds - mUid,
                                                            nextAdmins = group.adminIds - mUid
                                                        ).onSuccess { onShowMessage("$name removed.") }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Filled.PersonRemove,
                                                    contentDescription = "Remove member",
                                                    tint = SecretVaultColors.TextSecondary
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        repository.updateMemberRolesOrAccess(
                                                            secretGroupId = group.secretGroupId,
                                                            nextMembers = group.memberIds - mUid,
                                                            nextAdmins = group.adminIds - mUid,
                                                            nextBanned = group.bannedIds + mUid
                                                        ).onSuccess { onShowMessage("$name banned.") }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Filled.Block,
                                                    contentDescription = "Ban member",
                                                    tint = SecretVaultColors.Danger
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (isAdmin && group.bannedIds.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "BANNED (${group.bannedIds.size})",
                                    color = SecretVaultColors.Danger,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                group.bannedIds.forEach { bUid ->
                                    val bName = memberNamesByUid[bUid] ?: "User ${bUid.take(5)}"
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SecretVaultColors.Surface,
                                        border = BorderStroke(1.dp, SecretVaultColors.Danger.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(bName, color = SecretVaultColors.TextPrimary, modifier = Modifier.weight(1f))
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        repository.updateMemberRolesOrAccess(
                                                            secretGroupId = group.secretGroupId,
                                                            nextBanned = group.bannedIds - bUid
                                                        ).onSuccess { onShowMessage("$bName unbanned.") }
                                                    }
                                                }
                                            ) {
                                                Text("Unban", color = SecretVaultColors.EmeraldBright)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // SECURITY & ADMIN CONTROLS TAB
                            if (isAdmin) {
                                Text(
                                    text = "PENDING JOIN REQUESTS (${pendingRequests.size})",
                                    color = SecretVaultColors.Amber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (pendingRequests.isEmpty()) {
                                    Text(
                                        text = "No pending requests right now.",
                                        color = SecretVaultColors.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                } else {
                                    pendingRequests.forEach { req ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = SecretVaultColors.Card,
                                            border = BorderStroke(1.dp, SecretVaultColors.Amber.copy(alpha = 0.5f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(req.requesterName.ifBlank { "Member" }, color = SecretVaultColors.TextPrimary, fontWeight = FontWeight.Bold)
                                                    Text("Verified Secret Code", color = SecretVaultColors.EmeraldBright, fontSize = 11.sp)
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            repository.approveJoinRequest(group.secretGroupId, req)
                                                                .onSuccess { onShowMessage("${req.requesterName} approved.") }
                                                                .onFailure { onShowMessage(it.localizedMessage ?: "Approval failed.") }
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("approve_request_${req.requesterUid}")
                                                ) {
                                                    Icon(Icons.Filled.Check, contentDescription = "Approve", tint = SecretVaultColors.EmeraldBright)
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            repository.rejectJoinRequest(group.secretGroupId, req.requesterUid)
                                                                .onSuccess { onShowMessage("Request rejected.") }
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("reject_request_${req.requesterUid}")
                                                ) {
                                                    Icon(Icons.Filled.Close, contentDescription = "Reject", tint = SecretVaultColors.Danger)
                                                }
                                            }
                                        }
                                    }
                                }

                                // Join Approval ON/OFF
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
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text("Join Approval Required", color = SecretVaultColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (group.joinApprovalRequired) "ON: Admin must approve every code join."
                                                else "OFF: Valid code grants instant access.",
                                                color = SecretVaultColors.TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Switch(
                                            checked = group.joinApprovalRequired,
                                            onCheckedChange = { checked ->
                                                scope.launch {
                                                    repository.toggleJoinApproval(group, checked)
                                                        .onSuccess { onShowMessage(if (checked) "Join Approval turned ON." else "Join Approval turned OFF.") }
                                                }
                                            },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color(0xFF04261B),
                                                checkedTrackColor = SecretVaultColors.Emerald
                                            )
                                        )
                                    }
                                }

                                // Change Secret Code (atomic swap invalidates old code immediately!)
                                Text(
                                    text = "CHANGE SECRET CODE",
                                    color = SecretVaultColors.EmeraldBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Active code key is masked and PBKDF2-hashed. Changing it immediately invalidates the old code.",
                                    color = SecretVaultColors.TextSecondary,
                                    fontSize = 11.sp
                                )
                                VaultTextField(
                                    value = newCode,
                                    onValueChange = { newCode = it.uppercase(Locale.US).replace(" ", "") },
                                    label = "New Unique Secret Code",
                                    testTag = "change_secret_code_input",
                                    trailingIcon = {
                                        if (isCheckingNewCode) {
                                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = SecretVaultColors.EmeraldBright)
                                        }
                                    }
                                )
                                newCodeStatus?.let { st ->
                                    val ok = st is CodeAvailabilityResult.Available
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                            contentDescription = null,
                                            tint = if (ok) SecretVaultColors.EmeraldBright else SecretVaultColors.Danger,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            st.statusMessage(),
                                            color = if (ok) SecretVaultColors.EmeraldBright else SecretVaultColors.Danger,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        isChangingCode = true
                                        scope.launch {
                                            repository.changeSecretCode(group, newCode)
                                                .onSuccess {
                                                    newCode = ""
                                                    newCodeStatus = null
                                                    onShowMessage("Secret Code updated! Old code is now invalid.")
                                                }
                                                .onFailure {
                                                    onShowMessage(it.localizedMessage ?: "Failed to update code.")
                                                }
                                            isChangingCode = false
                                        }
                                    },
                                    enabled = !isChangingCode && newCodeStatus is CodeAvailabilityResult.Available,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SecretVaultColors.Emerald,
                                        contentColor = Color(0xFF04261B)
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text("Update Secret Code", fontWeight = FontWeight.Bold)
                                }

                                // Disappearing timer
                                Text(
                                    text = "DISAPPEARING MESSAGES",
                                    color = SecretVaultColors.EmeraldBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(0 to "Off", 1 to "1h", 24 to "24h", 168 to "7d").forEach { (hrs, lbl) ->
                                        val selected = group.disappearingHours == hrs
                                        Surface(
                                            onClick = {
                                                scope.launch {
                                                    repository.updateDisappearingHours(group.secretGroupId, hrs)
                                                        .onSuccess { onShowMessage("Timer set to $lbl.") }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) SecretVaultColors.Emerald else SecretVaultColors.Surface,
                                            border = BorderStroke(1.dp, if (selected) SecretVaultColors.Emerald else SecretVaultColors.CardBorder),
                                            modifier = Modifier.weight(1f).height(42.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    lbl,
                                                    color = if (selected) Color(0xFF04261B) else SecretVaultColors.TextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }

                                // Invite link generate / copy / revoke
                                Text(
                                    text = "INVITE LINK",
                                    color = SecretVaultColors.EmeraldBright,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = SecretVaultColors.Surface,
                                    border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val link = if (group.inviteToken.isNotBlank() && !group.inviteRevoked) {
                                            "pipvoice://secret-group/${group.inviteToken}"
                                        } else {
                                            "No active invite link"
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Link, contentDescription = null, tint = SecretVaultColors.EmeraldBright, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(link, color = SecretVaultColors.TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (!group.inviteRevoked && group.inviteToken.isNotBlank()) {
                                                IconButton(onClick = {
                                                    clipboard.setText(AnnotatedString(link))
                                                    onShowMessage("Invite link copied.")
                                                }) {
                                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy link", tint = SecretVaultColors.EmeraldBright, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        repository.updateInviteLink(group.secretGroupId, revoked = false)
                                                            .onSuccess { onShowMessage("Invite link generated.") }
                                                    }
                                                },
                                                border = BorderStroke(1.dp, SecretVaultColors.Emerald),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Generate", color = SecretVaultColors.EmeraldBright, fontSize = 12.sp)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        repository.updateInviteLink(group.secretGroupId, revoked = true)
                                                            .onSuccess { onShowMessage("Invite link revoked.") }
                                                    }
                                                },
                                                border = BorderStroke(1.dp, SecretVaultColors.Danger.copy(alpha = 0.6f)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("Revoke", color = SecretVaultColors.Danger, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            } else {
                                InfoReadOnlyBlock(
                                    "Privacy Status",
                                    "This Secret Group is strictly isolated and PBKDF2 code-protected. Only Secret Group Admins can change security settings."
                                )
                                InfoReadOnlyBlock(
                                    "Join Mode",
                                    if (group.joinApprovalRequired) "Admin Approval Required" else "Direct Join via Secret Code"
                                )
                                InfoReadOnlyBlock(
                                    "Disappearing Timer",
                                    if (group.disappearingHours > 0) "${group.disappearingHours} hours" else "Off"
                                )
                            }
                        }

                        3 -> {
                            // MEDIA & PINNED TAB
                            val pinnedMsgs = messages.filter { it.pinnedByUids.isNotEmpty() && !it.deleted }
                            Text(
                                text = "PINNED MESSAGES (${pinnedMsgs.size})",
                                color = SecretVaultColors.EmeraldBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (pinnedMsgs.isEmpty()) {
                                Text("No pinned messages yet.", color = SecretVaultColors.TextSecondary, fontSize = 12.sp)
                            } else {
                                pinnedMsgs.forEach { pm ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SecretVaultColors.Card,
                                        border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.PushPin, contentDescription = null, tint = SecretVaultColors.EmeraldBright, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(pm.senderName, color = SecretVaultColors.EmeraldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                Text(pm.text, color = SecretVaultColors.TextPrimary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }

                            val imageMsgs = messages.filter { it.messageType == "image" && it.mediaBase64.isNotBlank() && !it.deleted }
                            Text(
                                text = "SHARED PHOTOS (${imageMsgs.size})",
                                color = SecretVaultColors.EmeraldBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (imageMsgs.isEmpty()) {
                                Text("No photos shared yet.", color = SecretVaultColors.TextSecondary, fontSize = 12.sp)
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                                ) {
                                    items(imageMsgs, key = { it.id }) { img ->
                                        val bmp = remember(img.id, img.thumbBase64, img.mediaBase64) {
                                            runCatching {
                                                val src = img.thumbBase64.ifBlank { img.mediaBase64 }
                                                val bytes = Base64.decode(src, Base64.DEFAULT)
                                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                            }.getOrNull()
                                        }
                                        Box(
                                            modifier = Modifier
                                                .height(80.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(SecretVaultColors.Surface)
                                        ) {
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = img.fileName.ifBlank { "Photo" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            val fileMsgs = messages.filter { it.messageType in listOf("file", "document", "voice", "video") && !it.deleted }
                            Text(
                                text = "FILES & VOICE (${fileMsgs.size})",
                                color = SecretVaultColors.EmeraldBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (fileMsgs.isEmpty()) {
                                Text("No files or voice notes yet.", color = SecretVaultColors.TextSecondary, fontSize = 12.sp)
                            } else {
                                fileMsgs.forEach { fm ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = SecretVaultColors.Card,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                if (fm.messageType == "voice") Icons.Filled.Mic else Icons.Filled.Description,
                                                contentDescription = null,
                                                tint = SecretVaultColors.EmeraldBright
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    fm.fileName.ifBlank { fm.text },
                                                    color = SecretVaultColors.TextPrimary,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(fm.senderName, color = SecretVaultColors.TextSecondary, fontSize = 11.sp)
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

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            containerColor = SecretVaultColors.Surface,
            title = { Text("Delete Secret Group?", color = SecretVaultColors.TextPrimary) },
            text = {
                Text(
                    "This permanently deletes \"${group.groupName}\" and releases its Secret Code. Members will immediately lose access.",
                    color = SecretVaultColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            repository.deleteSecretSubGroup(group)
                                .onSuccess { onGroupExitedOrDeleted() }
                                .onFailure { onShowMessage(it.localizedMessage ?: "Delete failed.") }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SecretVaultColors.Danger)
                ) { Text("Delete", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = SecretVaultColors.TextSecondary)
                }
            }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            containerColor = SecretVaultColors.Surface,
            title = { Text("Leave Secret Group?", color = SecretVaultColors.TextPrimary) },
            text = {
                Text(
                    "You will immediately lose access to \"${group.groupName}\" and its messages.",
                    color = SecretVaultColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveConfirm = false
                        scope.launch {
                            repository.leaveSecretSubGroup(group)
                                .onSuccess { onGroupExitedOrDeleted() }
                                .onFailure { onShowMessage(it.localizedMessage ?: "Leave failed.") }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SecretVaultColors.Danger)
                ) { Text("Leave", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text("Cancel", color = SecretVaultColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun InfoReadOnlyBlock(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SecretVaultColors.Surface,
        border = BorderStroke(1.dp, SecretVaultColors.CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, color = SecretVaultColors.EmeraldBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(body, color = SecretVaultColors.TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}
