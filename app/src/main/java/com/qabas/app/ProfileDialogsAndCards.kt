package com.qabas.app

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qabas.app.ui.components.AppleCard
import com.qabas.app.ui.components.ApplePrimaryButton
import com.qabas.app.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun ProfileChangePasswordDialog(
    userEmail: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val theme = QabasTheme.current
    val coroutineScope = rememberCoroutineScope()
    var newPw by remember { mutableStateOf("") }
    var confirmNewPw by remember { mutableStateOf("") }
    var isUpdatingPw by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isUpdatingPw) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LockReset, contentDescription = null, tint = theme.primary, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("تغيير كلمة المرور", color = theme.textPrimary, fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("الحساب الحالي: $userEmail", color = theme.textSecondary, fontFamily = NotoSansFont, fontSize = 12.sp)

                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it },
                    label = { Text("كلمة المرور الجديدة", fontFamily = CairoFont) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )

                OutlinedTextField(
                    value = confirmNewPw,
                    onValueChange = { confirmNewPw = it },
                    label = { Text("تأكيد كلمة المرور الجديدة", fontFamily = CairoFont) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newPw.length < 6) {
                        Toast.makeText(context, "كلمة المرور يجب ألا تقل عن 6 أحرف", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (newPw != confirmNewPw) {
                        Toast.makeText(context, "كلمتا المرور غير متطابقتين", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    isUpdatingPw = true
                    coroutineScope.launch {
                        val success = runCatching {
                            SupabaseServices.isSupabaseAvailable &&
                                SupabaseServices.Auth.updatePassword(newPw.trim())
                        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(false)
                        isUpdatingPw = false
                        if (success) {
                            onDismiss()
                            Toast.makeText(context, "تم تحديث كلمة المرور في Supabase بنجاح", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(context, "تعذر تحديث كلمة المرور. تحقق من اتصال Supabase ومن تسجيل الدخول.", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                enabled = !isUpdatingPw,
                colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = theme.onPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                if (isUpdatingPw) {
                    CircularProgressIndicator(color = theme.onPrimary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("تحديث كلمة السر", fontFamily = CairoFont, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isUpdatingPw) {
                Text("إلغاء", color = theme.textSecondary, fontFamily = CairoFont)
            }
        },
        containerColor = theme.cardSurface
    )
}

@Composable
internal fun ProfileSwitchAccountDialog(
    displayName: String,
    userEmail: String,
    onDismiss: () -> Unit,
    onNavigateToLogin: () -> Unit
) {
    val context = LocalContext.current
    val theme = QabasTheme.current
    val prefs = context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
    val coroutineScope = rememberCoroutineScope()
    val registeredAccounts = remember { LocalAccountRegistry.getAllAccounts(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SwitchAccount, contentDescription = null, tint = theme.primary, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("تبديل الحساب", color = theme.textPrimary, fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الحساب النشط حالياً:", color = theme.textSecondary, fontFamily = CairoFont, fontSize = 12.sp)
                Surface(
                    color = theme.secondarySurface.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, theme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(displayName, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontFamily = CairoFont, fontSize = 14.sp)
                            Text(userEmail, color = theme.primary, fontFamily = RobotoMonoFont, fontSize = 11.sp)
                        }
                        Surface(color = theme.primary.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                            Text("نشط", color = theme.primary, fontSize = 11.sp, fontFamily = CairoFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                }

                if (registeredAccounts.size > 1) {
                    Text(
                        "الحسابات المسجلة (${registeredAccounts.size - 1}):",
                        color = theme.textSecondary,
                        fontFamily = CairoFont,
                        fontSize = 12.sp
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .heightIn(max = 220.dp)
                    ) {
                        registeredAccounts.filter { !it.email.equals(userEmail, ignoreCase = true) }.forEach { otherAcc ->
                            Surface(
                                onClick = {
                                    onDismiss()
                                    coroutineScope.launch {
                                        ActiveSessionManager.endLocalSession(context)
                                        prefs.edit().putString("saved_login_email", otherAcc.email).apply()
                                        Toast.makeText(context, "يرجى تسجيل الدخول للحساب: ${otherAcc.email}", Toast.LENGTH_LONG).show()
                                        onNavigateToLogin()
                                    }
                                },
                                color = theme.secondarySurface.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(otherAcc.name, color = theme.textPrimary, fontFamily = CairoFont, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(otherAcc.email, color = theme.textSecondary, fontFamily = RobotoMonoFont, fontSize = 10.5.sp)
                                    }
                                    Text("تبديل", color = theme.primary, fontSize = 12.sp, fontFamily = CairoFont, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Text(
                    "أو يمكنك تسجيل الخروج للدخول بحساب آخر:",
                    color = theme.textSecondary,
                    fontFamily = NotoSansFont,
                    fontSize = 11.5.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    coroutineScope.launch {
                        ActiveSessionManager.endLocalSession(context)
                        onNavigateToLogin()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = theme.destructive, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("تسجيل الخروج", fontFamily = CairoFont, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = theme.textSecondary, fontFamily = CairoFont)
            }
        },
        containerColor = theme.cardSurface
    )
}

@Composable
internal fun ProfileEditDialog(
    userEmail: String,
    currentName: String,
    currentTag: String,
    currentBio: String,
    currentAccountNumber: String,
    onDismiss: () -> Unit,
    onProfileUpdated: (name: String, tag: String, bio: String, accNum: String) -> Unit
) {
    val context = LocalContext.current
    val theme = QabasTheme.current
    val prefs = context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
    val profilePrefs = remember(userEmail) { AccountScopedPreferences.forEmail(context, userEmail) }
    val coroutineScope = rememberCoroutineScope()

    var tempName by remember { mutableStateOf(currentName) }
    var tempTag by remember { mutableStateOf(currentTag) }
    var tempBio by remember { mutableStateOf(currentBio) }
    var tagError by remember { mutableStateOf<String?>(null) }
    var isCheckingTag by remember { mutableStateOf(false) }

    val activeAccountNumber = currentAccountNumber.takeIf { it.isNotBlank() }
        ?: UserIdentifierManager.getAccountNumber(context, userEmail).takeIf { it.isNotBlank() }
        ?: ""

    AlertDialog(
        onDismissRequest = { if (!isCheckingTag) onDismiss() },
        title = {
            Text("تعديل الملف الشخصي", color = theme.textPrimary, fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "رقم الحساب المعتمد (ثابت وموثق سحابياً):",
                    color = theme.textSecondary,
                    fontFamily = NotoSansFont,
                    fontSize = 12.sp
                )
                Surface(
                    color = theme.secondarySurface.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = theme.warning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                // بلا رقم بعد: يُعرض «بانتظار المزامنة...» بلا
                                // شارة توثيق — كان العنوان النائب «يُنشأ بعد
                                // التسجيل» يُعرض مع شارة «موثق» كأنه رقم موثق.
                                if (activeAccountNumber.isBlank()) "بانتظار المزامنة..." else UserIdentifierManager.formatAccountNumber(activeAccountNumber),
                                color = theme.warning,
                                fontFamily = RobotoMonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        if (activeAccountNumber.isNotBlank()) {
                            Surface(color = theme.success.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                Text("موثق", color = theme.success, fontSize = 10.sp, fontFamily = CairoFont, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = tempName,
                    onValueChange = { tempName = it },
                    label = { Text("اسم الحساب", fontFamily = CairoFont) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )

                OutlinedTextField(
                    value = tempTag,
                    onValueChange = {
                        tempTag = it
                        tagError = null
                    },
                    label = { Text("المعرف الرقمي الفريد (@username)", fontFamily = CairoFont) },
                    modifier = Modifier.fillMaxWidth(),
                    isError = tagError != null,
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )
                if (tagError != null) {
                    Text(
                        text = tagError!!,
                        color = theme.destructive,
                        fontFamily = CairoFont,
                        fontSize = 11.5.sp
                    )
                }

                OutlinedTextField(
                    value = tempBio,
                    onValueChange = { tempBio = it },
                    label = { Text("النبذة التعريفية", fontFamily = CairoFont) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isCheckingTag,
                onClick = {
                    val cleanId = UserIdentifierManager.normalize(tempTag)
                    if (cleanId.isBlank()) {
                        tagError = "يرجى إدخال معرّف صحيح"
                        return@Button
                    }
                    isCheckingTag = true
                    coroutineScope.launch {
                        val checkResult = UserIdentifierManager.checkCustomIdAvailability(
                            context = context,
                            customId = cleanId,
                            currentEmail = userEmail
                        )
                        when (checkResult) {
                            is UserIdentifierManager.CustomIdAvailabilityResult.Taken -> {
                                isCheckingTag = false
                                tagError = checkResult.reason
                            }
                            is UserIdentifierManager.CustomIdAvailabilityResult.Invalid -> {
                                isCheckingTag = false
                                tagError = checkResult.reason
                            }
                            is UserIdentifierManager.CustomIdAvailabilityResult.Available,
                            is UserIdentifierManager.CustomIdAvailabilityResult.CurrentUserOwnsIt -> {
                                val authUid = SupabaseServices.Auth.getCurrentUserId()
                                if (authUid.isNullOrBlank()) {
                                    isCheckingTag = false
                                    tagError = "يجب تسجيل الدخول إلى السحابة لتعديل ملفك الشخصي."
                                    return@launch
                                }
                                val sessionEmail = SupabaseServices.Auth.getCurrentUserEmail()?.trim()?.lowercase(Locale.ROOT)
                                val activeEmail = sessionEmail ?: userEmail
                                val normalizedCleanId = UserIdentifierManager.normalize(cleanId)
                                val nextDisplayName = tempName.ifBlank { "مستخدم خادم المسلم" }
                                val profileSaveResult = SupabaseServices.Database.saveOwnProfile(
                                    id = authUid,
                                    name = nextDisplayName,
                                    email = activeEmail,
                                    customId = normalizedCleanId
                                )
                                if (profileSaveResult.isFailure) {
                                    val errorText = profileSaveResult.exceptionOrNull()?.message.orEmpty()
                                    val normalizedError = errorText.lowercase(Locale.ROOT)
                                    tagError = when {
                                        "users_custom_id_lower_unique" in normalizedError ||
                                            "duplicate key" in normalizedError ||
                                            "23505" in normalizedError ->
                                            "هذا المعرّف مستخدم بالفعل. اختر معرّفاً آخر."
                                        "requested username is invalid" in normalizedError ||
                                            "22023" in normalizedError ->
                                            "صيغة المعرّف غير مقبولة. استخدم أحرفاً إنجليزية وأرقاماً أو _ أو -."
                                        "42501" in normalizedError ||
                                            "permission denied" in normalizedError ->
                                            "رفضت صلاحيات الحساب التحديث. أعد تسجيل الدخول."
                                        "انتهت جلسة الدخول" in errorText ->
                                            "انتهت جلسة الدخول. سجّل الدخول مجدداً."
                                        else -> "تعذر حفظ بيانات الملف في السحابة. تحقق من الاتصال."
                                    }
                                    isCheckingTag = false
                                    return@launch
                                }

                                val cloudUser = profileSaveResult.getOrNull()
                                if (cloudUser == null || cloudUser.id != authUid) {
                                    isCheckingTag = false
                                    tagError = "لم تؤكد السحابة حفظ البيانات."
                                    return@launch
                                }

                                val profileMirrorSynced = SupabaseServices.Profiles.syncUserProfile(
                                    userId = authUid,
                                    displayName = cloudUser.name?.takeIf { it.isNotBlank() } ?: nextDisplayName,
                                    email = activeEmail,
                                    avatarUrl = SupabaseServices.Auth.getCurrentUserMeta("avatar_url")
                                        ?: SupabaseServices.Auth.getCurrentUserMeta("picture")
                                )
                                val bioSaved = SupabaseServices.UserSettings.saveUserBio(authUid, tempBio)
                                val resolvedAccNumber = cloudUser.accountNumber?.takeIf { it.isNotBlank() }
                                    ?: UserIdentifierManager.getAccountNumber(context, activeEmail)
                                    ?: ""
                                // بلا رقم سحابي ولا محلي: يُترك فارغاً — لا
                                // يُسند رقم أول حساب (QBS-0001) لمستخدم آخر
                                // فيُحفظ له ويُعرض مع شارة «أول حساب مسجل».

                                val finalName = cloudUser.name?.takeIf { it.isNotBlank() } ?: nextDisplayName
                                val finalTag = UserIdentifierManager.formatDisplay(cloudUser.customId!!)
                                UserIdentifierManager.saveCustomId(context, cloudUser.customId, activeEmail)
                                UserIdentifierManager.saveAccountNumber(context, activeEmail, resolvedAccNumber)

                                profilePrefs.edit().putString("user_name", finalName).putString("user_bio", tempBio).apply()
                                prefs.edit()
                                    .putString("user_display_name", finalName)
                                    .putString("user_name", finalName)
                                    .putString("user_custom_id", cloudUser.customId)
                                    .putString("user_account_number", cloudUser.accountNumber)
                                    .apply()
                                AccountIdentityManager.refresh(context)

                                isCheckingTag = false
                                Toast.makeText(
                                    context,
                                    when {
                                        !profileMirrorSynced -> "تم حفظ الاسم في الحساب، لكن تعذرت مزامنة ملف العرض السحابي."
                                        bioSaved -> "تم حفظ الملف الشخصي بنجاح"
                                        else -> "تم حفظ الاسم والمعرّف، لكن تعذرت مزامنة النبذة."
                                    },
                                    Toast.LENGTH_LONG
                                ).show()
                                onProfileUpdated(finalName, finalTag, tempBio, resolvedAccNumber)
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = theme.onPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                if (isCheckingTag) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = theme.onPrimary, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("جاري الحفظ...", fontFamily = CairoFont, fontWeight = FontWeight.Bold)
                } else {
                    Text("حفظ التغييرات", fontFamily = CairoFont, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (!isCheckingTag) onDismiss() }) {
                Text("إلغاء", color = theme.textSecondary, fontFamily = CairoFont)
            }
        },
        containerColor = theme.cardSurface
    )
}

@Composable
internal fun ProfileAvatarPickerDialog(
    selectedPresetAvatar: Int,
    hasCustomUri: Boolean,
    onPickFromGallery: () -> Unit,
    onSelectPreset: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = QabasTheme.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("تغيير الصورة الشخصية", color = theme.textPrimary, fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ApplePrimaryButton(
                    text = "اختيار صورة من المعرض",
                    icon = Icons.Default.PhotoLibrary,
                    onClick = onPickFromGallery
                )
                HorizontalDivider(color = theme.separator.copy(alpha = 0.45f))
                Text("أو اختر رمزاً دعوياً:", color = theme.textSecondary, fontFamily = CairoFont, fontSize = 12.5.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val presets = listOf(
                        0 to Icons.Default.Person,
                        1 to Icons.Default.AutoAwesome,
                        2 to Icons.Default.MovieFilter,
                        3 to Icons.Default.MenuBook,
                        4 to Icons.Default.Psychology
                    )
                    presets.forEach { (index, icon) ->
                        val isSelected = selectedPresetAvatar == index && !hasCustomUri
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) theme.primary else theme.secondarySurface)
                                .border(1.dp, if (isSelected) theme.primary else theme.separator, CircleShape)
                                .clickable { onSelectPreset(index) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                icon,
                                contentDescription = "رمز $index",
                                tint = if (isSelected) theme.onPrimary else theme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق", color = theme.textSecondary, fontFamily = CairoFont)
            }
        },
        containerColor = theme.cardSurface
    )
}









@Composable
fun HudCornerDecor(modifier: Modifier = Modifier) {
    // Kept as no-op signature compatibility helper for Apple minimal style
    Spacer(modifier = modifier.size(0.dp))
}

@Composable
fun StatCard(modifier: Modifier = Modifier, title: String, value: String, icon: ImageVector, color: Color) {
    val theme = QabasTheme.current
    AppleCard(modifier = modifier, cornerRadius = 14.dp) {
        Column(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 14.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(value, color = theme.textPrimary, fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(modifier = Modifier.height(2.dp))
            Text(title, color = theme.textSecondary, fontFamily = CairoFont, fontSize = 12.sp)
        }
    }
}

@Composable
fun ProfileSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = QabasTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 10.dp, start = 4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = theme.primary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                title,
                color = theme.textSecondary,
                fontFamily = CairoFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp
            )
        }
        content()
    }
}
