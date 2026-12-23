package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.PendingAccountRegistration
import com.example.media.MediaAttachmentHelper
import com.example.ui.components.BartaAvatar
import com.example.ui.components.LiquidGlass
import com.example.ui.components.LiquidGlassPillButton
import com.example.ui.components.liquidGlassSurface
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal data class CountryDialCode(val code: String, val label: String)

internal val DIAL_CODES = listOf(
    CountryDialCode("+880", "BD +880"),
    CountryDialCode("+91", "IN +91"),
    CountryDialCode("+92", "PK +92"),
    CountryDialCode("+1", "US/CA +1"),
    CountryDialCode("+44", "UK +44"),
    CountryDialCode("+971", "UAE +971"),
    CountryDialCode("+966", "KSA +966"),
    CountryDialCode("+60", "MY +60"),
    CountryDialCode("+65", "SG +65")
)

internal val GENDER_OPTIONS = listOf("Male", "Female", "Other", "Prefer not to say")
private const val TOTAL_STEPS = 7

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateAccountForm(
    isDark: Boolean,
    isLoading: Boolean,
    onCreateWithPhonePassword: (PendingAccountRegistration, String) -> Unit,
    onCreateWithGoogle: (PendingAccountRegistration?) -> Unit,
    onSwitchToSignIn: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    var firstName by rememberSaveable { mutableStateOf("") }
    var lastName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var usernameEdited by rememberSaveable { mutableStateOf(false) }
    var selectedDialCode by rememberSaveable { mutableStateOf(DIAL_CODES.first().code) }
    var showDialMenu by remember { mutableStateOf(false) }
    var phoneNumber by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var dateOfBirth by rememberSaveable { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }
    var gender by rememberSaveable { mutableStateOf("") }
    var bio by rememberSaveable { mutableStateOf("") }
    var photoBase64 by rememberSaveable { mutableStateOf<String?>(null) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var acceptedTerms by rememberSaveable { mutableStateOf(false) }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    val errFirstName = stringResource(R.string.auth_err_first_name)
    val errLastName = stringResource(R.string.auth_err_last_name)
    val errPhone = stringResource(R.string.auth_err_phone)
    val errEmail = stringResource(R.string.auth_err_email)
    val errDob = stringResource(R.string.auth_err_dob)
    val errGender = stringResource(R.string.auth_err_gender)
    val errUsername = stringResource(R.string.auth_err_username)
    val errPassword = stringResource(R.string.auth_err_password)
    val errConfirmPassword = stringResource(R.string.auth_err_confirm_password)
    val errTerms = stringResource(R.string.auth_err_terms)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingPhoto = true
                MediaAttachmentHelper.prepareProfilePhotoFromUri(context, uri)
                    .onSuccess { encoded -> photoBase64 = encoded }
                    .onFailure { validationError = it.localizedMessage ?: "Failed to load image." }
                isProcessingPhoto = false
            }
        }
    }

    val goBackStep: () -> Unit = {
        dismissKeyboard()
        validationError = null
        if (currentStep > 0) currentStep -= 1 else onSwitchToSignIn()
    }

    BackHandler(enabled = !isLoading && currentStep > 0) {
        goBackStep()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = LiquidGlass.Aqua,
        unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.24f) else Color(0xFF94A3B8).copy(alpha = 0.55f),
        focusedLabelColor = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep,
        cursorColor = LiquidGlass.Aqua
    )

    val progress by animateFloatAsState(
        targetValue = (currentStep + 1).toFloat() / TOTAL_STEPS.toFloat(),
        label = "signup_step_progress"
    )

    fun buildDraft(): PendingAccountRegistration {
        val cleanFirst = firstName.trim()
        val cleanLast = lastName.trim()
        return PendingAccountRegistration(
            firstName = cleanFirst,
            lastName = cleanLast,
            fullName = "$cleanFirst $cleanLast".trim().take(60),
            requestedHandle = username.trim().lowercase().take(24),
            countryCode = selectedDialCode,
            phoneNumber = phoneNumber.filter { it.isDigit() },
            emailHint = email.trim(),
            dateOfBirth = dateOfBirth,
            gender = gender,
            about = bio.trim(),
            photoBase64 = photoBase64,
            acceptedTerms = acceptedTerms
        )
    }

    fun suggestHandle(): String {
        val base = "${firstName.trim()}_${lastName.trim()}"
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(18)
        return if (base.length >= 3) base else "user_${(100..999).random()}"
    }

    val stepTitle = when (currentStep) {
        0 -> stringResource(R.string.auth_step1_title)
        1 -> stringResource(R.string.auth_step2_title)
        2 -> stringResource(R.string.auth_step3_title)
        3 -> stringResource(R.string.auth_step4_title)
        4 -> stringResource(R.string.auth_step5_title)
        5 -> stringResource(R.string.auth_step6_title)
        else -> stringResource(R.string.auth_step7_title)
    }
    val stepSubtitle = when (currentStep) {
        0 -> stringResource(R.string.auth_step1_subtitle)
        1 -> stringResource(R.string.auth_step2_subtitle)
        2 -> stringResource(R.string.auth_step3_subtitle)
        3 -> stringResource(R.string.auth_step4_subtitle)
        4 -> stringResource(R.string.auth_step5_subtitle)
        5 -> stringResource(R.string.auth_step6_subtitle)
        else -> stringResource(R.string.auth_step7_subtitle)
    }

    val advanceStep: () -> Unit = {
        dismissKeyboard()
        val error = when (currentStep) {
            0 -> when {
                firstName.trim().isEmpty() -> errFirstName
                lastName.trim().isEmpty() -> errLastName
                else -> null
            }
            1 -> {
                val digits = phoneNumber.filter { it.isDigit() }
                val emailTrim = email.trim()
                val emailValid = emailTrim.isBlank() ||
                    android.util.Patterns.EMAIL_ADDRESS.matcher(emailTrim).matches()
                when {
                    digits.length !in 7..15 -> errPhone
                    !emailValid -> errEmail
                    else -> null
                }
            }
            2 -> if (dateOfBirth.isBlank()) errDob else null
            3 -> if (gender.isBlank()) errGender else null
            4 -> {
                val h = username.trim().lowercase()
                if (h.length !in 3..24 || !h.matches(Regex("^[a-z0-9_]+$"))) errUsername else null
            }
            5 -> null
            else -> {
                when {
                    password.length < 6 -> errPassword
                    password != confirmPassword -> errConfirmPassword
                    !acceptedTerms -> errTerms
                    else -> null
                }
            }
        }
        if (error != null) {
            validationError = error
        } else {
            validationError = null
            if (currentStep < TOTAL_STEPS - 1) {
                if (currentStep == 3 && !usernameEdited && username.isBlank()) {
                    username = suggestHandle()
                }
                currentStep += 1
            } else {
                onCreateWithPhonePassword(buildDraft(), password)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = LiquidGlass.CardShape,
                isDark = isDark,
                borderWidth = 1.3.dp,
                shadowElevation = 12.dp,
                causticColor = LiquidGlass.Aqua,
                iridescentBorder = true
            )
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Step header + back arrow + progress bar
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = goBackStep,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("signup_step_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                    )
                }
                Text(
                    text = stringResource(R.string.auth_step_counter, currentStep + 1, TOTAL_STEPS),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            LinearProgressIndicator(
                progress = { progress },
                color = LiquidGlass.Aqua,
                trackColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFCBD5E1).copy(alpha = 0.6f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }

        AnimatedContent(
            targetState = currentStep,
            transitionSpec = {
                val forward = targetState >= initialState
                (slideInHorizontally { w -> if (forward) w / 2 else -w / 2 } + fadeIn())
                    .togetherWith(slideOutHorizontally { w -> if (forward) -w / 2 else w / 2 } + fadeOut())
            },
            label = "signup_wizard_step"
        ) { step ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stepTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stepSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = if (isDark) LiquidGlass.DarkMuted else Color(0xFF475569),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(2.dp))

                when (step) {
                    0 -> {
                        OutlinedTextField(
                            value = firstName,
                            onValueChange = {
                                firstName = it.take(30)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.auth_first_name_label)) },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_first_name_input")
                        )
                        OutlinedTextField(
                            value = lastName,
                            onValueChange = {
                                lastName = it.take(30)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.auth_last_name_label)) },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_last_name_input")
                        )
                    }
                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Surface(
                                    onClick = {
                                        if (!isLoading) {
                                            dismissKeyboard()
                                            showDialMenu = true
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .height(56.dp)
                                        .border(
                                            1.dp,
                                            if (isDark) Color.White.copy(alpha = 0.24f) else Color(0xFF94A3B8).copy(alpha = 0.55f),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .testTag("signup_country_code_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = selectedDialCode,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = "Select country code",
                                            tint = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showDialMenu,
                                    onDismissRequest = { showDialMenu = false },
                                    shape = com.example.ui.theme.AppPopupShape.Menu
                                ) {
                                    DIAL_CODES.forEach { item ->
                                        DropdownMenuItem(
                                            text = { Text(item.label) },
                                            onClick = {
                                                selectedDialCode = item.code
                                                showDialMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = phoneNumber,
                                onValueChange = { raw ->
                                    phoneNumber = raw.filter { it.isDigit() }.take(15)
                                    validationError = null
                                },
                                label = { Text(stringResource(R.string.auth_phone_label)) },
                                leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                                singleLine = true,
                                enabled = !isLoading,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("signup_phone_input")
                            )
                        }
                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it.trim().take(120)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.auth_email_label)) },
                            leadingIcon = { Icon(Icons.Filled.MailOutline, contentDescription = null) },
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_email_input")
                        )
                    }
                    2 -> {
                        val ageYears = remember(dateOfBirth) { calculateAgeYears(dateOfBirth) }
                        Surface(
                            onClick = {
                                if (!isLoading) {
                                    dismissKeyboard()
                                    showDatePicker = true
                                }
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .border(
                                    1.3.dp,
                                    if (dateOfBirth.isNotBlank()) LiquidGlass.Aqua
                                    else if (isDark) Color.White.copy(alpha = 0.24f)
                                    else Color(0xFF94A3B8).copy(alpha = 0.55f),
                                    RoundedCornerShape(18.dp)
                                )
                                .testTag("signup_dob_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarToday,
                                    contentDescription = null,
                                    tint = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.auth_dob_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted
                                    )
                                    Text(
                                        text = dateOfBirth.ifBlank { stringResource(R.string.auth_dob_placeholder) },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (dateOfBirth.isNotBlank()) {
                                            if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                                        } else {
                                            if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted
                                        }
                                    )
                                }
                                if (ageYears != null && ageYears >= 0) {
                                    Surface(
                                        color = LiquidGlass.Aqua.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "$ageYears yrs",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    3 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GENDER_OPTIONS.forEach { option ->
                                val selected = gender == option
                                Surface(
                                    onClick = {
                                        if (!isLoading) {
                                            gender = option
                                            validationError = null
                                        }
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (selected) {
                                        LiquidGlass.Aqua.copy(alpha = 0.22f)
                                    } else if (isDark) {
                                        Color.White.copy(alpha = 0.06f)
                                    } else {
                                        Color.White.copy(alpha = 0.7f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .border(
                                            width = if (selected) 1.6.dp else 1.dp,
                                            color = if (selected) LiquidGlass.Aqua
                                            else if (isDark) Color.White.copy(alpha = 0.2f)
                                            else Color(0xFF94A3B8).copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .testTag("signup_gender_${option.lowercase().replace(" ", "_")}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = option,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep
                                            } else if (isDark) {
                                                LiquidGlass.DarkInk
                                            } else {
                                                LiquidGlass.Graphite
                                            }
                                        )
                                        Icon(
                                            imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (selected) LiquidGlass.Aqua else if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                    4 -> {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { raw ->
                                usernameEdited = true
                                username = raw.lowercase()
                                    .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
                                    .take(24)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.auth_username_label)) },
                            placeholder = { Text(stringResource(R.string.auth_username_hint)) },
                            leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                            singleLine = true,
                            enabled = !isLoading,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_username_input")
                        )
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it.take(140) },
                            label = { Text(stringResource(R.string.auth_bio_label)) },
                            maxLines = 3,
                            enabled = !isLoading,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_bio_input")
                        )
                    }
                    5 -> {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            contentAlignment = Alignment.BottomEnd,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = !isLoading && !isProcessingPhoto) {
                                    dismissKeyboard()
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("signup_photo_picker")
                        ) {
                            BartaAvatar(
                                name = "${firstName.trim()} ${lastName.trim()}".trim().ifBlank { "P" },
                                colorHex = "#4F46E5",
                                size = 124.dp,
                                photoBase64 = photoBase64.orEmpty()
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(LiquidGlass.AquaDeep)
                                    .border(2.dp, Color.White, CircleShape)
                            ) {
                                if (isProcessingPhoto) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = stringResource(R.string.auth_add_photo),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        TextButton(
                            onClick = {
                                dismissKeyboard()
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isLoading && !isProcessingPhoto
                        ) {
                            Text(
                                text = if (photoBase64.isNullOrBlank()) {
                                    stringResource(R.string.auth_add_photo)
                                } else {
                                    stringResource(R.string.auth_change_photo)
                                },
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep
                            )
                        }
                    }
                    else -> {
                        // Compact profile summary before creating account
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDark) LiquidGlass.Aqua.copy(alpha = 0.12f) else LiquidGlass.Aqua.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BartaAvatar(
                                    name = "${firstName.trim()} ${lastName.trim()}".trim().ifBlank { "P" },
                                    colorHex = "#4F46E5",
                                    size = 42.dp,
                                    photoBase64 = photoBase64.orEmpty()
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${firstName.trim()} ${lastName.trim()}".trim(),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                                    )
                                    Text(
                                        text = "@${username.trim()} • $selectedDialCode$phoneNumber • $dateOfBirth • $gender",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDark) LiquidGlass.DarkMuted else Color(0xFF475569)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it.take(64)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.auth_password_label)) },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = stringResource(
                                            if (showPassword) R.string.auth_hide_password_cd else R.string.auth_show_password_cd
                                        )
                                    )
                                }
                            },
                            singleLine = true,
                            enabled = !isLoading,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_password_input")
                        )
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it.take(64)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.auth_confirm_password_label)) },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                                    Icon(
                                        imageVector = if (showConfirmPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = stringResource(
                                            if (showConfirmPassword) R.string.auth_hide_password_cd else R.string.auth_show_password_cd
                                        )
                                    )
                                }
                            },
                            singleLine = true,
                            enabled = !isLoading,
                            visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_confirm_password_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isLoading) {
                                    acceptedTerms = !acceptedTerms
                                    validationError = null
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = acceptedTerms,
                                onCheckedChange = { checked ->
                                    if (!isLoading) {
                                        acceptedTerms = checked
                                        validationError = null
                                    }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = LiquidGlass.AquaDeep),
                                modifier = Modifier.testTag("signup_terms_checkbox")
                            )
                            Text(
                                text = stringResource(R.string.auth_terms_text),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (validationError != null) {
            Text(
                text = validationError.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (isLoading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = LiquidGlass.Violet,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auth_signing_in),
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) LiquidGlass.DarkInk else LiquidGlass.Graphite
                )
            }
        } else {
            val ctaText = when {
                currentStep == TOTAL_STEPS - 1 -> stringResource(R.string.auth_create_account_button)
                currentStep == 5 && photoBase64.isNullOrBlank() -> stringResource(R.string.auth_skip_button)
                else -> stringResource(R.string.auth_next_button)
            }
            LiquidGlassPillButton(
                text = ctaText,
                isPrimary = true,
                onClick = advanceStep,
                testTag = if (currentStep == TOTAL_STEPS - 1) "signup_submit_button" else "signup_next_button",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            )

            if (currentStep == 0 || currentStep == TOTAL_STEPS - 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = if (isDark) Color.White.copy(alpha = 0.2f) else Color(0xFF94A3B8).copy(alpha = 0.45f)
                    )
                    Text(
                        text = stringResource(R.string.auth_or_divider),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) LiquidGlass.DarkMuted else LiquidGlass.SlateMuted
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = if (isDark) Color.White.copy(alpha = 0.2f) else Color(0xFF94A3B8).copy(alpha = 0.45f)
                    )
                }
                LiquidGlassPillButton(
                    text = stringResource(R.string.auth_google_sign_in_button),
                    isPrimary = false,
                    onClick = {
                        dismissKeyboard()
                        val draft = if (firstName.trim().isNotEmpty() || lastName.trim().isNotEmpty()) {
                            buildDraft()
                        } else null
                        onCreateWithGoogle(draft)
                    },
                    testTag = "signup_google_button",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                )
            }
        }

        TextButton(
            onClick = {
                dismissKeyboard()
                onSwitchToSignIn()
            },
            enabled = !isLoading,
            modifier = Modifier.testTag("switch_to_sign_in_button")
        ) {
            Text(
                text = stringResource(R.string.auth_switch_to_sign_in),
                color = if (isDark) LiquidGlass.AquaSoft else LiquidGlass.AquaDeep,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = {
                dismissKeyboard()
                showDatePicker = false
            },
            shape = com.example.ui.theme.AppPopupShape.Dialog,
            modifier = Modifier.testTag("signup_dob_dialog"),
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMs = datePickerState.selectedDateMillis
                        if (selectedMs != null) {
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            dateOfBirth = fmt.format(Date(selectedMs))
                            validationError = null
                        }
                        dismissKeyboard()
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.save_button))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        dismissKeyboard()
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun calculateAgeYears(dob: String): Int? {
    if (dob.length != 10) return null
    return runCatching {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val birthDate = fmt.parse(dob) ?: return null
        val birth = Calendar.getInstance().apply { time = birthDate }
        val today = Calendar.getInstance()
        var age = today.get(Calendar.YEAR) - birth.get(Calendar.YEAR)
        if (today.get(Calendar.DAY_OF_YEAR) < birth.get(Calendar.DAY_OF_YEAR)) {
            age -= 1
        }
        age
    }.getOrNull()
}
