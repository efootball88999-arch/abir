package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.AccountRegistrationDetails
import com.example.auth.PendingRegistrationStore
import com.example.auth.signOutUser
import com.example.media.MediaAttachmentHelper
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.example.model.UiState
import com.example.ui.components.BartaAvatar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.ProfileQrCodeDialog
import com.example.ui.components.parseColorSafe
import com.example.ui.theme.AppAccentStyle
import com.example.ui.theme.AppAppearanceStore
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalBartaColors
import com.example.viewmodel.MainEvent
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch

private val AVATAR_COLOR_PALETTE = listOf(
    "#4F46E5",
    "#00B8B0",
    "#7C3AED",
    "#D93678",
    "#2563EB",
    "#0EA5E9",
    "#10B981",
    "#F59E0B"
)

private val BIO_PRESETS = listOf(
    "Hey there! I'm using PipChat.",
    "Busy",
    "Urgent messages only",
    "At work",
    "Free time"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenAccountSwitcher: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LocalBartaColors.current

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val appearance by AppAppearanceStore.settings.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    var nameInput by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var aboutInput by remember(profile?.about) { mutableStateOf(profile?.about.orEmpty()) }
    var selectedColorHex by remember(profile?.avatarColorHex) {
        mutableStateOf(profile?.avatarColorHex?.ifBlank { "#4F46E5" } ?: "#4F46E5")
    }
    var selectedPhotoBase64 by remember(profile?.photoBase64) {
        mutableStateOf(profile?.photoBase64.orEmpty())
    }
    var selectedCoverBase64 by remember(profile?.coverPhotoBase64) {
        mutableStateOf(profile?.coverPhotoBase64.orEmpty())
    }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var isProcessingCover by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }

    val firestoreDb = remember(context) {
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    }
    var accountDetails by remember(profile?.userId) { mutableStateOf(AccountRegistrationDetails()) }
    var firstNameInput by remember { mutableStateOf("") }
    var lastNameInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var emailDetailInput by remember { mutableStateOf("") }
    var dobInput by remember { mutableStateOf("") }
    var genderInput by remember { mutableStateOf("") }
    var showProfileDobPicker by remember { mutableStateOf(false) }

    LaunchedEffect(profile?.userId, profile?.displayName, profile?.email) {
        val uid = profile?.userId.orEmpty()
        if (uid.isBlank()) return@LaunchedEffect
        val loaded = PendingRegistrationStore.loadAccountDetails(firestoreDb, uid)
        if (loaded != null) {
            accountDetails = loaded
            firstNameInput = loaded.firstName.ifBlank { profile?.displayName?.substringBefore(" ").orEmpty() }
            lastNameInput = loaded.lastName.ifBlank { profile?.displayName?.substringAfter(" ", "").orEmpty() }
            phoneInput = loaded.phoneNumber
            emailDetailInput = loaded.emailHint.ifBlank { profile?.email.orEmpty() }
            dobInput = loaded.dateOfBirth
            genderInput = loaded.gender
            if (aboutInput.isBlank() && loaded.about.isNotBlank()) {
                aboutInput = loaded.about
            }
        } else {
            val parts = profile?.displayName.orEmpty().trim().split(" ", limit = 2)
            if (firstNameInput.isBlank()) firstNameInput = parts.firstOrNull().orEmpty()
            if (lastNameInput.isBlank()) lastNameInput = parts.getOrNull(1).orEmpty()
            if (emailDetailInput.isBlank()) emailDetailInput = profile?.email.orEmpty()
        }
    }

    val updatedMsg = stringResource(R.string.profile_updated_toast)
    val copiedMsg = stringResource(R.string.handle_copied_toast)
    val cameraPermMsg = stringResource(R.string.camera_permission_needed)

    fun processPickedPhoto(uri: Uri) {
        scope.launch {
            isProcessingPhoto = true
            MediaAttachmentHelper.prepareProfilePhotoFromUri(context, uri)
                .onSuccess { encoded ->
                    selectedPhotoBase64 = encoded
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to process image")
                }
            isProcessingPhoto = false
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            processPickedPhoto(uri)
        }
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingCover = true
                MediaAttachmentHelper.prepareProfilePhotoFromUri(context, uri)
                    .onSuccess { encoded -> selectedCoverBase64 = encoded }
                    .onFailure { err ->
                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to process cover image")
                    }
                isProcessingCover = false
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            processPickedPhoto(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val outUri = MediaAttachmentHelper.createTempCameraFileUri(context, isVideo = false)
            pendingCameraUri = outUri
            takePictureLauncher.launch(outUri)
        } else {
            scope.launch { snackbarHostState.showSnackbar(cameraPermMsg) }
        }
    }

    fun launchCameraPhoto() {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            val outUri = MediaAttachmentHelper.createTempCameraFileUri(context, isVideo = false)
            pendingCameraUri = outUri
            takePictureLauncher.launch(outUri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is MainEvent.ShowMessage) {
                snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    LiquidGlassBackdrop(isDark = colors.isDark) {
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                title = { Text(stringResource(R.string.profile_title)) },
                actions = {
                    if (!profile?.handle.isNullOrBlank()) {
                        IconButton(
                            onClick = { showQrDialog = true },
                            modifier = Modifier.testTag("profile_qr_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = "Profile QR Code"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.headerContainer,
                    titleContentColor = colors.onHeaderContainer,
                    navigationIconContentColor = colors.onHeaderContainer,
                    actionIconContentColor = colors.onHeaderContainer
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (profileState is UiState.Loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 580.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Cover photo banner
                    val coverBitmap = remember(selectedCoverBase64) {
                        if (selectedCoverBase64.isNotBlank()) MediaAttachmentHelper.decodeBase64Bitmap(selectedCoverBase64)
                        else null
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        parseColorSafe(selectedColorHex).copy(alpha = 0.85f),
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                    )
                                )
                            )
                            .clickable(enabled = !isProcessingCover) {
                                coverPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("profile_cover_photo_box")
                    ) {
                        if (coverBitmap != null) {
                            Image(
                                bitmap = coverBitmap.asImageBitmap(),
                                contentDescription = "Cover photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.22f))
                            )
                        }
                        if (isProcessingCover) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier
                                    .size(28.dp)
                                    .align(Alignment.Center)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.58f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Wallpaper,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (coverBitmap != null) "Change Cover" else "Add Cover",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            if (selectedCoverBase64.isNotBlank()) {
                                Surface(
                                    onClick = { selectedCoverBase64 = "" },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Remove cover photo",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    Box(contentAlignment = Alignment.Center) {
                        BartaAvatar(
                            name = nameInput.ifBlank { profile?.displayName ?: "P" },
                            colorHex = selectedColorHex,
                            size = 96.dp,
                            photoBase64 = selectedPhotoBase64,
                            isOnline = true
                        )
                        if (isProcessingPhoto) {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF10B981).copy(alpha = 0.14f),
                        modifier = Modifier.testTag("profile_online_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981))
                            )
                            Text(
                                text = stringResource(R.string.profile_active_now),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF059669)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isProcessingPhoto,
                            modifier = Modifier.testTag("profile_pick_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.profile_photo_gallery))
                        }
                        OutlinedButton(
                            onClick = ::launchCameraPhoto,
                            enabled = !isProcessingPhoto,
                            modifier = Modifier.testTag("profile_camera_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.profile_photo_camera))
                        }
                    }

                    if (selectedPhotoBase64.isNotBlank()) {
                        TextButton(
                            onClick = { selectedPhotoBase64 = "" },
                            modifier = Modifier.testTag("profile_remove_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(R.string.profile_photo_remove),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    // Avatar color swatches
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.profile_avatar_color_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AVATAR_COLOR_PALETTE.forEach { hex ->
                                val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { selectedColorHex = hex }
                                        .testTag("avatar_color_${hex.removePrefix("#")}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(parseColorSafe(hex))
                                            .border(
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    Color.Transparent
                                                },
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.profile_handle_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "@${profile?.handle.orEmpty()}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(profile?.handle.orEmpty()))
                                    scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = stringResource(R.string.copy_handle_cd)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 60) nameInput = it },
                        label = { Text(stringResource(R.string.profile_name_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input")
                    )

                    OutlinedTextField(
                        value = aboutInput,
                        onValueChange = { if (it.length <= 140) aboutInput = it },
                        label = { Text(stringResource(R.string.profile_about_label)) },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_about_input")
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.profile_bio_presets_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BIO_PRESETS.forEach { preset ->
                                FilterChip(
                                    selected = aboutInput.trim() == preset,
                                    onClick = { aboutInput = preset },
                                    label = { Text(preset) }
                                )
                            }
                        }
                    }

                    // Theme & Accent Appearance Customization
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.profile_theme_section),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                AppThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = appearance.themeMode == mode,
                                        onClick = { AppAppearanceStore.setThemeMode(context, mode) },
                                        label = { Text(mode.labelBn) },
                                        modifier = Modifier.testTag("theme_mode_${mode.raw}")
                                    )
                                }
                            }

                            Text(
                                text = stringResource(R.string.profile_accent_section),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AppAccentStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = appearance.accentStyle == style,
                                        onClick = { AppAppearanceStore.setAccentStyle(context, style) },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(style.primaryLight)
                                            )
                                        },
                                        label = { Text(style.labelBn) },
                                        modifier = Modifier.testTag("accent_style_${style.raw}")
                                    )
                                }
                            }
                        }
                    }

                    // Auto-populated & editable Account Details from registration
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.profile_account_details_section),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = firstNameInput,
                                    onValueChange = { firstNameInput = it.take(30) },
                                    label = { Text(stringResource(R.string.profile_first_name_label)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("profile_first_name_input")
                                )
                                OutlinedTextField(
                                    value = lastNameInput,
                                    onValueChange = { lastNameInput = it.take(30) },
                                    label = { Text(stringResource(R.string.profile_last_name_label)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("profile_last_name_input")
                                )
                            }
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it.take(24) },
                                label = { Text(stringResource(R.string.profile_phone_label)) },
                                leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_phone_input")
                            )
                            OutlinedTextField(
                                value = emailDetailInput,
                                onValueChange = { emailDetailInput = it.trim().take(120) },
                                label = { Text(stringResource(R.string.profile_email_label)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_email_input")
                            )
                            Surface(
                                onClick = { showProfileDobPicker = true },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .testTag("profile_dob_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarToday,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = stringResource(R.string.profile_dob_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = dobInput.ifBlank { stringResource(R.string.auth_dob_placeholder) },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            Text(
                                text = stringResource(R.string.profile_gender_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                GENDER_OPTIONS.forEach { option ->
                                    FilterChip(
                                        selected = genderInput == option,
                                        onClick = { genderInput = option },
                                        label = { Text(option) },
                                        modifier = Modifier.testTag("profile_gender_${option.lowercase().replace(" ", "_")}")
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val combinedName = nameInput.trim()
                                .ifBlank { "${firstNameInput.trim()} ${lastNameInput.trim()}".trim() }
                            viewModel.updateProfile(
                                name = combinedName,
                                about = aboutInput,
                                successMsg = updatedMsg,
                                avatarColorHex = selectedColorHex,
                                photoBase64 = selectedPhotoBase64,
                                coverPhotoBase64 = selectedCoverBase64
                            )
                            val uid = profile?.userId.orEmpty()
                            if (uid.isNotBlank()) {
                                scope.launch {
                                    PendingRegistrationStore.saveAccountDetails(
                                        firestore = firestoreDb,
                                        uid = uid,
                                        details = accountDetails.copy(
                                            firstName = firstNameInput.trim(),
                                            lastName = lastNameInput.trim(),
                                            fullName = combinedName,
                                            phoneNumber = phoneInput.trim(),
                                            emailHint = emailDetailInput.trim(),
                                            dateOfBirth = dobInput.trim(),
                                            gender = genderInput.trim(),
                                            about = aboutInput.trim()
                                        )
                                    )
                                }
                            }
                        },
                        enabled = nameInput.trim().isNotBlank() && !isBusy && !isProcessingPhoto && !isProcessingCover,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_save_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(stringResource(R.string.profile_save_button))
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedButton(
                        onClick = onOpenAccountSwitcher,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("profile_switch_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwitchAccount,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(text = "Switch / Add Account")
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedButton(
                        onClick = { signOutUser(credentialManager, scope) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.action_sign_out),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
    }

    if (showQrDialog && !profile?.handle.isNullOrBlank()) {
        ProfileQrCodeDialog(
            displayName = nameInput.ifBlank { profile?.displayName.orEmpty() },
            handle = profile?.handle.orEmpty(),
            avatarColorHex = selectedColorHex,
            photoBase64 = selectedPhotoBase64,
            onCopied = { scope.launch { snackbarHostState.showSnackbar(copiedMsg) } },
            onDismiss = { showQrDialog = false }
        )
    }

    if (showProfileDobPicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showProfileDobPicker = false },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            confirmButton = {
                TextButton(
                    onClick = {
                        val ms = datePickerState.selectedDateMillis
                        if (ms != null) {
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            dobInput = fmt.format(Date(ms))
                        }
                        showProfileDobPicker = false
                    }
                ) {
                    Text(stringResource(R.string.save_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showProfileDobPicker = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
