package com.qabas.app

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.qabas.app.ui.components.AppleCard
import com.qabas.app.ui.components.AppleGroupedSection
import com.qabas.app.ui.components.AppleInsetDivider
import com.qabas.app.ui.components.AppleListRow
import com.qabas.app.ui.components.ApplePrimaryButton
import com.qabas.app.ui.components.AppleSecondaryButton
import com.qabas.app.ui.components.AppleTopBar
import com.qabas.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

private fun accountProfilePreferences(context: Context, email: String) =
    AccountScopedPreferences.forEmail(context, email)


@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onNavigate: (AppState) -> Unit = {}
) {
    val context = LocalContext.current
    val theme = QabasTheme.current
    val prefs = context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
    var userEmail by remember {
        mutableStateOf(
            SupabaseServices.Auth.getCurrentUserEmail()?.takeIf { it.isNotBlank() }
                ?: prefs.getString("user_email", "")
                ?: ""
        )
    }
    val profilePrefs = remember(userEmail) { accountProfilePreferences(context, userEmail) }
    val authenticatedUser by SupabaseServices.Auth.currentUser.collectAsState()
    val authenticatedUid = authenticatedUser?.id?.takeIf { it.isNotBlank() }
        ?: SupabaseServices.Auth.getCurrentUserId()

    var displayName by remember {
        val savedName = profilePrefs.getString("user_name", "")?.takeIf { it.isNotBlank() }
            ?: prefs.getString("user_name", "")?.takeIf {
                prefs.getString("user_email", "")?.equals(userEmail, ignoreCase = true) == true && it.isNotBlank()
            }
            ?: "مستخدم خادم المسلم"
        mutableStateOf(savedName)
    }
    var userBio by remember {
        mutableStateOf(profilePrefs.getString("user_bio", "") ?: "نشر الخير والقرآن الكريم عبر خادم المسلم")
    }
    var userCustomTag by remember {
        val cid = UserIdentifierManager.getCustomId(context, userEmail)
        mutableStateOf(if (cid.isNotBlank()) UserIdentifierManager.formatDisplay(cid) else "@qabas_user")
    }
    var userAccountNumber by remember {
        mutableStateOf(UserIdentifierManager.getAccountNumber(context, userEmail))
    }
    var avatarUriString by remember {
        mutableStateOf(profilePrefs.getString("user_avatar_uri", "") ?: "")
    }
    var selectedPresetAvatar by remember {
        mutableIntStateOf(profilePrefs.getInt("user_avatar_preset", 0))
    }




    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showSwitchAccountDialog by remember { mutableStateOf(false) }
    var showAvatarPickerSheet by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()


    LaunchedEffect(authenticatedUid) {

        try {
            val sbEmail = SupabaseServices.Auth.getCurrentUserEmail()?.takeIf { it.isNotBlank() }
            val sbName = SupabaseServices.Auth.getCurrentUserMeta("full_name")
                ?: SupabaseServices.Auth.getCurrentUserMeta("name")
            val sbAvatar = SupabaseServices.Auth.getCurrentUserMeta("avatar_url")
                ?: SupabaseServices.Auth.getCurrentUserMeta("picture")

            val expectedUid = authenticatedUid?.takeIf { it.isNotBlank() }
            val realEmail = sbEmail
            val identityChanged = !realEmail.isNullOrBlank() && !realEmail.equals(userEmail, ignoreCase = true)
            val activeEmail = realEmail.orEmpty()
            val activeProfilePrefs = accountProfilePreferences(context, activeEmail)

            displayName = activeProfilePrefs.getString("user_name", null)?.takeIf { it.isNotBlank() }
                ?: sbName?.takeIf { expectedUid != null }
                ?: "مستخدم خادم المسلم"
            userBio = activeProfilePrefs.getString("user_bio", "") ?: "نشر الخير والقرآن الكريم عبر خادم المسلم"
            userCustomTag = UserIdentifierManager.getCustomId(context, activeEmail)
                .let { if (it.isNotBlank()) UserIdentifierManager.formatDisplay(it) else "@qabas_user" }
            avatarUriString = activeProfilePrefs.getString("user_avatar_uri", "") ?: ""
            userAccountNumber = UserIdentifierManager.getAccountNumber(context, activeEmail)
            selectedPresetAvatar = activeProfilePrefs.getInt("user_avatar_preset", 0)
            if (activeEmail.isBlank() && userEmail.isNotEmpty()) userEmail = ""

            val fetchedSnapshot = expectedUid?.let {
                SupabaseServices.Profiles.getCurrentProfileSnapshot(it)
            }
            val activeSnapshot = fetchedSnapshot?.takeIf {
                SupabaseServices.Auth.getCurrentUserId() == expectedUid
            }
            if (SupabaseServices.Auth.getCurrentUserId() != expectedUid) return@LaunchedEffect

            val cloudUser = activeSnapshot?.user
            val cloudProfileMirror = activeSnapshot?.profile
            val cloudDisplayName = cloudUser?.name?.takeIf { it.isNotBlank() }
                ?: cloudProfileMirror?.fullName?.takeIf { it.isNotBlank() }
            val savedAccountName = activeProfilePrefs.getString("user_name", null)?.takeIf { it.isNotBlank() }
            val globalIdentityMatches = prefs.getString("user_email", null)?.equals(activeEmail, ignoreCase = true) == true
            val nameSnapshot = savedAccountName ?: if (globalIdentityMatches) {
                prefs.getString("user_name", null)?.takeIf { it.isNotBlank() }
                    ?: prefs.getString("user_display_name", null)?.takeIf { it.isNotBlank() }
            } else null

            if (identityChanged) {
                userEmail = activeEmail
                prefs.edit().putString("user_email", activeEmail).apply()
            }

            val effectiveName = if (!cloudDisplayName.isNullOrBlank()) {
                cloudDisplayName.trim()
            } else {
                // بلا قائمة سوداء لاسم بعينه: الاسم المحفوظ اسم حقيقي
                // يُعرض كما هو (كان «علي وليد» يُسقَط فيُعرض «مستخدم
                // خادم المسلم» بدل اسم صاحب الحساب نفسه).
                val baseName = nameSnapshot
                baseName ?: sbName ?: "مستخدم خادم المسلم"
            }
            displayName = effectiveName
            activeProfilePrefs.edit().putString("user_name", effectiveName).apply()
            if (identityChanged || globalIdentityMatches) {
                prefs.edit().putString("user_display_name", effectiveName).putString("user_name", effectiveName).apply()
            }

            val cloudBio = activeSnapshot?.bio
            if (activeSnapshot != null && cloudBio != null) {
                userBio = cloudBio
                activeProfilePrefs.edit().putString("user_bio", cloudBio).apply()
            } else {
                userBio = activeProfilePrefs.getString("user_bio", "") ?: "نشر الخير والقرآن الكريم عبر خادم المسلم"
            }

            if (!cloudUser?.customId.isNullOrBlank()) {
                userCustomTag = UserIdentifierManager.formatDisplay(cloudUser.customId!!)
                UserIdentifierManager.saveCustomId(context, cloudUser.customId, activeEmail)
            } else {
                userCustomTag = UserIdentifierManager.getCustomId(context, realEmail ?: userEmail)
                    .let { if (it.isNotBlank()) UserIdentifierManager.formatDisplay(it) else "@qabas_user" }
            }

            val savedAvatarUri = activeProfilePrefs.getString("user_avatar_uri", "") ?: ""
            val cloudAvatarUrl = cloudProfileMirror?.avatarUrl?.trim()
                ?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
            avatarUriString = cloudAvatarUrl ?: savedAvatarUri.ifBlank { sbAvatar ?: "" }
            selectedPresetAvatar = activeProfilePrefs.getInt("user_avatar_preset", 0)

            if (!cloudAvatarUrl.isNullOrBlank()) {
                activeProfilePrefs.edit().putString("user_avatar_uri", cloudAvatarUrl).putInt("user_avatar_preset", -1).apply()
                selectedPresetAvatar = -1
            } else if (avatarUriString.isBlank() && sbAvatar != null) {
                avatarUriString = sbAvatar
                activeProfilePrefs.edit().putString("user_avatar_uri", sbAvatar).apply()
            }

            userAccountNumber = cloudUser?.accountNumber?.takeIf { it.isNotBlank() }
                ?: UserIdentifierManager.getAccountNumber(context, realEmail ?: userEmail)



            val targetEmail = activeEmail
            if (cloudUser?.accountNumber.isNullOrBlank() && targetEmail.isNotBlank() && !targetEmail.contains("guest")) {
                val cloudAcc = UserIdentifierManager.ensureCloudAccountNumber(context, targetEmail, displayName)
                if (SupabaseServices.Auth.getCurrentUserId() != expectedUid) return@LaunchedEffect
                if (cloudAcc.isNotBlank()) {
                    userAccountNumber = cloudAcc
                    prefs.edit().putString("user_account_number", cloudAcc).apply()
                }
            }
        } catch (_: Exception) {
            // Keep the locally loaded identity on failure.
        }
    }

    // Zero-permission Android Photo Picker per Google Play Policy
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()
                }
                if (bytes == null) {
                    Toast.makeText(context, "تعذر قراءة الصورة المختارة", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: "image/jpeg"
                val localFile = withContext(Dispatchers.IO) {
                    runCatching {
                        val accountKey = MessageDigest.getInstance("SHA-256")
                            .digest(userEmail.trim().lowercase(Locale.ROOT).toByteArray())
                            .joinToString("") { "%02x".format(it) }
                        val f = File.createTempFile("user_avatar_${accountKey}_", ".jpg", context.cacheDir)
                        FileOutputStream(f).use { it.write(bytes) }
                        f
                    }.getOrNull()
                }
                val cloudUrl = if (SupabaseServices.isSupabaseAvailable && localFile != null) {
                    val uploaderId = SupabaseServices.Auth.getCurrentUserId()
                    if (uploaderId.isNullOrBlank()) null else {
                        withContext(Dispatchers.IO) {
                            SupabaseServices.Storage.uploadFileWithProgress(
                                bucketName = "avatars",
                                path = "user_avatars/$uploaderId/avatar.jpg",
                                file = localFile,
                                contentType = if (mime.startsWith("image/")) "image/jpeg" else mime
                            )
                        }
                    }
                } else null

                localFile?.delete()

                if (cloudUrl.isNullOrBlank()) {
                    Toast.makeText(context, "تعذر رفع الصورة إلى السحابة. لم يتم تغيير الأفاتار.", Toast.LENGTH_LONG).show()
                    return@launch
                }

                val profileMirrorSynced = SupabaseServices.Auth.getCurrentUserId()?.takeIf { it.isNotBlank() }?.let { activeUid ->
                    withContext(Dispatchers.IO) {
                        SupabaseServices.Profiles.syncUserProfile(
                            userId = activeUid,
                            displayName = displayName,
                            email = userEmail,
                            avatarUrl = cloudUrl
                        )
                    }
                } ?: false

                avatarUriString = cloudUrl
                selectedPresetAvatar = -1
                profilePrefs.edit().putString("user_avatar_uri", cloudUrl).putInt("user_avatar_preset", -1).apply()
                AccountIdentityManager.refresh(context)
                if (profileMirrorSynced) {
                    Toast.makeText(context, "تم رفع الصورة وحفظ رابطها في الملف السحابي", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "رُفعت الصورة، لكن تعذر مزامنة رابطها مع الملف السحابي", Toast.LENGTH_LONG).show()
                }
            }
        }
    }







    Scaffold(
        topBar = {
            AppleTopBar(
                title = Translator.tr("الملف الشخصي"),
                subtitle = userCustomTag,
                onBack = onBack,
                backTestTag = "profile_back_btn",
                actions = {
                    IconButton(
                        onClick = { onNavigate(AppState.SETTINGS) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("profile_settings_btn")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "إعدادات التطبيق", tint = theme.primary)
                    }
                    IconButton(
                        onClick = { showEditProfileDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("profile_edit_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "تعديل الملف الشخصي", tint = theme.primary)
                    }
                }
            )
        },
        containerColor = theme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // 1. Apple Profile Identity Header Card
            AppleCard(cornerRadius = 18.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .clickable { showAvatarPickerSheet = true }
                            .testTag("profile_avatar_btn"),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Surface(
                            modifier = Modifier.size(92.dp),
                            shape = CircleShape,
                            color = theme.secondarySurface,
                            border = BorderStroke(2.5.dp, theme.primary)
                        ) {
                            if (avatarUriString.isNotBlank()) {
                                AsyncImage(
                                    model = avatarUriString,
                                    contentDescription = "الصورة الشخصية",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(theme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when (selectedPresetAvatar) {
                                            1 -> Icons.Default.AutoAwesome
                                            2 -> Icons.Default.MovieFilter
                                            3 -> Icons.Default.MenuBook
                                            4 -> Icons.Default.Psychology
                                            else -> Icons.Default.Person
                                        },
                                        contentDescription = null,
                                        tint = theme.primary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.size(30.dp),
                            shape = CircleShape,
                            color = theme.primary,
                            border = BorderStroke(2.dp, theme.cardSurface)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.PhotoCamera,
                                    contentDescription = "تغيير الصورة",
                                    tint = theme.onPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = displayName,
                        color = theme.textPrimary,
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    val effectiveAccountNumber = userAccountNumber.takeIf { it.isNotBlank() }
                        ?: UserIdentifierManager.getAccountNumber(context, userEmail).takeIf { it.isNotBlank() }
                        ?: "بانتظار المزامنة..."

                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = theme.primary.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { UserIdentifierManager.copyToClipboard(context, userCustomTag) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = userCustomTag,
                                    color = theme.primary,
                                    fontFamily = RobotoMonoFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "نسخ المعرّف",
                                    tint = theme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Surface(
                            color = theme.warning.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    UserIdentifierManager.copyAccountNumberToClipboard(context, effectiveAccountNumber)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = theme.warning,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = UserIdentifierManager.formatAccountNumber(effectiveAccountNumber),
                                    color = theme.warning,
                                    fontFamily = RobotoMonoFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "نسخ رقم الحساب",
                                    tint = theme.warning,
                                    modifier = Modifier.size(12.dp)
                                )
                                if (UserIdentifierManager.isFirstAccount(effectiveAccountNumber)) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = "👑", fontSize = 11.sp)
                                }
                            }
                        }

                    }

                    Text(
                        text = userBio,
                        color = theme.textSecondary,
                        fontFamily = CairoFont,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }

            // 2. Supabase Cloud Sync Status
            // v1.4.2 (F1): the badge used to read SupabaseServices.isSupabaseAvailable,
            // which is only SupabaseConfig.isConfigured — a LOCAL format check (URL +
            // key present) that never tests reachability — and showed CloudDone +
            // "متصل" for the DELETED Supabase project. Same §3 violation class as
            // the v1.4.1 loading-screen step. The badge is now always local
            // (CloudOff + "محلي"), the same treatment as the Settings/Login badges
            // in v1.4.1 §14. If Supabase is ever revived this badge needs a real
            // reachability probe first — the config check must not be reintroduced
            // as a "connected" signal. Supabase config/keys themselves are NOT
            // deleted here (constitution §4).
            AppleCard(cornerRadius = 14.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(theme.textSecondary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = theme.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "المزامنة السحابية عبر Supabase",
                            color = theme.textPrimary,
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "التخزين محلي حالياً — المزامنة السحابية غير متاحة",
                            color = theme.textSecondary,
                            fontFamily = NotoSansFont,
                            fontSize = 11.5.sp
                        )
                    }
                    Surface(
                        color = theme.textSecondary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "محلي",
                            color = theme.textSecondary,
                            fontFamily = CairoFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 3. Account & Security Settings
            AppleGroupedSection(header = "إعدادات الحساب والأمان") {
                AppleListRow(
                    title = "تعديل بيانات الملف الشخصي",
                    subtitle = "الاسم، المعرّف الفريد، والنبذة التعريفية",
                    icon = Icons.Default.Edit,
                    iconBackground = theme.primary,
                    onClick = { showEditProfileDialog = true },
                    modifier = Modifier.testTag("profile_row_edit")
                )
                AppleInsetDivider()
                AppleListRow(
                    title = "تغيير كلمة المرور",
                    subtitle = "تحديث كلمة المرور عبر Supabase",
                    icon = Icons.Default.LockReset,
                    iconBackground = PresetAccent,
                    onClick = { showChangePasswordDialog = true },
                    modifier = Modifier.testTag("profile_row_password")
                )
                AppleInsetDivider()
                AppleListRow(
                    title = "تبديل الحساب",
                    subtitle = userEmail.ifBlank { "إدارة الجلسات والحسابات" },
                    icon = Icons.Default.SwitchAccount,
                    iconBackground = theme.warning,
                    onClick = { showSwitchAccountDialog = true },
                    modifier = Modifier.testTag("profile_row_switch")
                )
            }

            // 5. Supabase Cloud Saved Items Card (Fixed badge from Firestore HUD -> Supabase)
            AppleCard(
                cornerRadius = 16.dp,
                onClick = { onNavigate(AppState.SAVED_ITEMS) },
                modifier = Modifier.testTag("profile_saved_items_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(theme.success.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Bookmarks,
                            contentDescription = null,
                            tint = theme.success,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "المحفوظات السحابية",
                                color = theme.textPrimary,
                                fontFamily = CairoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = theme.success.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Supabase",
                                    color = theme.success,
                                    fontFamily = RobotoMonoFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "مزامنة الآيات القرآنية والأذكار والمفضلات سحابياً",
                            color = theme.textSecondary,
                            fontFamily = NotoSansFont,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Default.ChevronLeft,
                        contentDescription = "فتح المحفوظات",
                        tint = theme.textSecondary
                    )
                }
            }


            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Dialogs & Sheets delegated to ProfileDialogsAndCards.kt
    if (showChangePasswordDialog) {
        ProfileChangePasswordDialog(
            userEmail = userEmail,
            onDismiss = { showChangePasswordDialog = false }
        )
    }

    if (showSwitchAccountDialog) {
        ProfileSwitchAccountDialog(
            displayName = displayName,
            userEmail = userEmail,
            onDismiss = { showSwitchAccountDialog = false },
            onNavigateToLogin = { onNavigate(AppState.LOGIN) }
        )
    }

    if (showEditProfileDialog) {
        ProfileEditDialog(
            userEmail = userEmail,
            currentName = displayName,
            currentTag = userCustomTag,
            currentBio = userBio,
            currentAccountNumber = userAccountNumber,
            onDismiss = { showEditProfileDialog = false },
            onProfileUpdated = { newName, newTag, newBio, accNum ->
                displayName = newName
                userCustomTag = newTag
                userBio = newBio
                userAccountNumber = accNum
                showEditProfileDialog = false
            }
        )
    }

    if (showAvatarPickerSheet) {
        ProfileAvatarPickerDialog(
            selectedPresetAvatar = selectedPresetAvatar,
            hasCustomUri = avatarUriString.isNotBlank(),
            onPickFromGallery = {
                showAvatarPickerSheet = false
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onSelectPreset = { index ->
                selectedPresetAvatar = index
                avatarUriString = ""
                profilePrefs.edit().putString("user_avatar_uri", "").putInt("user_avatar_preset", index).apply()
                showAvatarPickerSheet = false
                SupabaseServices.Auth.getCurrentUserId()?.takeIf { it.isNotBlank() }?.let { userId ->
                    coroutineScope.launch(Dispatchers.IO) {
                        SupabaseServices.Profiles.syncUserProfile(
                            userId = userId,
                            displayName = displayName,
                            email = userEmail,
                            avatarUrl = ""
                        )
                        AccountIdentityManager.refresh(context)
                    }
                }
                Toast.makeText(context, "تم تعيين الرمز الشخصي", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showAvatarPickerSheet = false }
        )
    }





}

