package com.qabas.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qabas.app.ui.components.AppleTopBar
import com.qabas.app.ui.theme.CairoFont
import com.qabas.app.ui.theme.CardSurface
import com.qabas.app.ui.theme.DeepSlate
import com.qabas.app.ui.theme.PresetPrimary
import com.qabas.app.ui.theme.QabasTheme
import com.qabas.app.ui.theme.RobotoMonoFont
import com.qabas.app.ui.theme.TextSecondary

/**
 * v1.4.0 — شاشة تحديثات التطبيق النحيفة.
 *
 * مركز التنزيلات (DownloadsHubScreen) حُذف مع كتلة الاستوديو/الاجتماعي،
 * لكن قسم تحديثات التطبيق (AppUpdatesHubSection) هو الواجهة الوحيدة لفحص
 * التحديثات وتثبيتها، فنُقل حرفياً إلى هذه الشاشة على المسار نفسه
 * (AppState.DOWNLOAD_MANAGER) — بلا تبويبات وبلا أجزاء الاستوديو.
 * StrictBadge والأشكال والحوارات منسوخة حرفياً من الملف المحذوف.
 */
@Composable
fun AppUpdatesHubScreen(
    onBack: () -> Unit,
    bottomBar: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val theme = QabasTheme.current
    var showDeleteUpdateDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        DownloadsHubManager.init(context)
    }

    val appUpdateDownload by DownloadsHubManager.appUpdateDownload.collectAsState()
    val isCheckingUpdate by DownloadsHubManager.isCheckingUpdate.collectAsState()

    Scaffold(
        topBar = {
            AppleTopBar(
                title = "تحديثات التطبيق",
                subtitle = "فحص التحديثات وتثبيتها",
                onBack = onBack
            )
        },
        bottomBar = bottomBar,
        containerColor = theme.background
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "app_updates_section") {
                AppUpdatesHubSection(
                    updateItem = appUpdateDownload,
                    isChecking = isCheckingUpdate,
                    onCheckUpdates = {
                        DownloadsHubManager.checkAndStartAutoUpdate(context, force = true)
                        Toast.makeText(context, UpdateChannelFacade.checkingToast(context), Toast.LENGTH_SHORT).show()
                    },
                    onInstall = {
                        val ok = DownloadsHubManager.installDownloadedUpdate(context)
                        if (!ok) Toast.makeText(context, "تعذر فتح ملف التثبيت", Toast.LENGTH_SHORT).show()
                    },
                    onCancel = {
                        DownloadsHubManager.cancelUpdateDownload(context)
                        Toast.makeText(context, "تم إلغاء تنزيل التحديث", Toast.LENGTH_SHORT).show()
                    },
                    onDeleteApk = {
                        showDeleteUpdateDialog = true
                    }
                )
            }
        }
    }

        if (showDeleteUpdateDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteUpdateDialog = false },
                title = {
                    Text("حذف ملف التحديث؟ 🗑️", fontFamily = CairoFont, fontWeight = FontWeight.Bold, color = QabasTheme.current.textPrimary)
                },
                text = {
                    Text(
                        "سيتم حذف ملف التحديث المنزّل لتحرير مساحة الهاتف. يمكنك فحص التحديث وتنزيله مجدداً في أي وقت.",
                        fontFamily = CairoFont,
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            DownloadsHubManager.deleteDownloadedUpdate(context)
                            showDeleteUpdateDialog = false
                            Toast.makeText(context, "تم حذف ملف التحديث وتحرير الذاكرة ✨", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = QabasTheme.current.destructive)
                    ) {
                        Text("حذف الملف", fontFamily = CairoFont, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteUpdateDialog = false }) {
                        Text("إلغاء", fontFamily = CairoFont, color = TextSecondary)
                    }
                },
                containerColor = CardSurface
            )
        }
}

@Composable
fun StrictBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = QabasTheme.current.primary
) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.6.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private val SpatialCardShape = RoundedCornerShape(14.dp)
private val SpatialInsetShape = RoundedCornerShape(10.dp)
private val SpatialButtonShape = RoundedCornerShape(10.dp)

@Composable
private fun AppUpdatesHubSection(
    updateItem: AppUpdateDownloadItem?,
    isChecking: Boolean,
    onCheckUpdates: () -> Unit,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onDeleteApk: () -> Unit
) {
    val context = LocalContext.current
    val currentVersionName = remember { UpdateManager.getCurrentVersionName(context) }
    val currentVersionCode = remember { UpdateManager.getCurrentVersionCode(context) }
    var autoCheckHours by remember {
        mutableIntStateOf(UpdateManager.getAutoCheckIntervalHours(context))
    }
    val lastCheckTime = remember { UpdateManager.getLastCheckTime(context) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. بطاقة معلومات الإصدار الحالي
        Surface(
            color = CardSurface.copy(alpha = 0.85f),
            shape = SpatialCardShape,
            border = BorderStroke(1.dp, PresetPrimary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Android,
                            contentDescription = null,
                            tint = PresetPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "معلومات الإصدار وقناة التحديث",
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = QabasTheme.current.textPrimary
                        )
                    }

                    StrictBadge(
                        text = "المصدر الرسمي",
                        color = QabasTheme.current.primary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = QabasTheme.current.textPrimary.copy(alpha = 0.05f),
                        shape = SpatialInsetShape,
                        border = BorderStroke(0.6.dp, QabasTheme.current.textPrimary.copy(alpha = 0.15f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "الإصدار المثبت حالياً",
                                fontFamily = CairoFont,
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                            Text(
                                text = "v$currentVersionName",
                                fontFamily = RobotoMonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = QabasTheme.current.textPrimary
                            )
                            Text(
                                text = "Build #$currentVersionCode",
                                fontFamily = RobotoMonoFont,
                                fontSize = 9.sp,
                                color = PresetPrimary
                            )
                        }
                    }

                    Surface(
                        color = QabasTheme.current.textPrimary.copy(alpha = 0.05f),
                        shape = SpatialInsetShape,
                        border = BorderStroke(0.6.dp, QabasTheme.current.textPrimary.copy(alpha = 0.15f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = UpdateChannelFacade.channelLabel(context),
                                fontFamily = CairoFont,
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                            Text(
                                // اسم المستودع يظهر للمطور فقط — المستخدم العادي يرى اسم القناة
                                text = if (UpdateChannelFacade.isDeveloper(context)) {
                                    UpdateChannelFacade.effectiveRepo(context)
                                } else {
                                    UpdateChannelFacade.PUBLIC_CHANNEL_NAME
                                },
                                fontFamily = RobotoMonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = QabasTheme.current.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = UpdateChannelFacade.checkSourceLabel(context),
                                fontFamily = CairoFont,
                                fontSize = 9.sp,
                                color = QabasTheme.current.success
                            )
                        }
                    }
                }

                // زر فحص يدوي للتحديثات
                Button(
                    onClick = onCheckUpdates,
                    enabled = !isChecking,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PresetPrimary),
                    shape = SpatialButtonShape
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = DeepSlate,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                                text = UpdateChannelFacade.checkingButtonLabel(context),
                                fontFamily = CairoFont,
                                fontWeight = FontWeight.Bold,
                                color = DeepSlate,
                                fontSize = 12.5.sp
                            )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = DeepSlate,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = UpdateChannelFacade.checkButtonLabel(context),
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.Bold,
                            color = DeepSlate,
                            fontSize = 12.5.sp
                        )
                    }
                }

                HorizontalDivider(color = QabasTheme.current.textPrimary.copy(alpha = 0.08f))

                // الفحص التلقائي: الحد الأدنى ساعتان — المدة المختارة تُحفظ فوراً
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = QabasTheme.current.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "الفحص التلقائي كل $autoCheckHours ساعة",
                                fontFamily = CairoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = QabasTheme.current.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (lastCheckTime > 0L)
                                "آخر فحص: " + android.text.format.DateUtils.getRelativeTimeSpanString(
                                    lastCheckTime,
                                    System.currentTimeMillis(),
                                    android.text.format.DateUtils.MINUTE_IN_MILLIS
                                )
                            else "لم يُفحص بعد",
                            fontFamily = CairoFont,
                            fontSize = 10.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(2, 4, 6, 12, 24).forEach { hours ->
                            val selected = autoCheckHours == hours
                            Surface(
                                color = if (selected) QabasTheme.current.primary.copy(alpha = 0.16f)
                                    else QabasTheme.current.textPrimary.copy(alpha = 0.05f),
                                shape = SpatialInsetShape,
                                border = BorderStroke(
                                    0.7.dp,
                                    if (selected) QabasTheme.current.primary else QabasTheme.current.textPrimary.copy(alpha = 0.15f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(SpatialInsetShape)
                                    .clickable {
                                        autoCheckHours = UpdateManager.setAutoCheckIntervalHours(context, hours)
                                        Toast.makeText(
                                            context,
                                            "سيتم الفحص التلقائي كل $autoCheckHours ساعة",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                            ) {
                                Text(
                                    text = "$hours س",
                                    fontFamily = RobotoMonoFont,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.sp,
                                    color = if (selected) QabasTheme.current.primary else TextSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "الحد الأدنى للفحص التلقائي ساعتان. الفحص اليدوي يعمل فوراً في أي وقت.",
                        fontFamily = CairoFont,
                        fontSize = 9.5.sp,
                        color = TextSecondary
                    )
                }
            }
        }

        // 1.5 لوحة تشخيص التحديث — للمطور فقط (تختفي تماماً عن المستخدم العادي)
        if (UpdateChannelFacade.isDeveloper(context)) {
            UpdateDiagnosticsPanel()
        }

        // 2. بطاقة حالة التحديث (قيد التنزيل أو مكتمل أو لا يوجد)
        if (updateItem != null) {
            Surface(
                color = CardSurface.copy(alpha = 0.9f),
                shape = SpatialCardShape,
                border = BorderStroke(
                    1.dp,
                    if (updateItem.isCompleted) QabasTheme.current.success
                    else if (updateItem.isError) QabasTheme.current.destructive
                    else QabasTheme.current.primary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (updateItem.isCompleted) QabasTheme.current.success.copy(alpha = 0.2f)
                                        else QabasTheme.current.primary.copy(alpha = 0.2f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (updateItem.isCompleted) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    tint = if (updateItem.isCompleted) QabasTheme.current.success else QabasTheme.current.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "إصدار ${updateItem.versionName}",
                                    fontFamily = CairoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = QabasTheme.current.textPrimary
                                )
                                Text(
                                    text = "رقم البناء: ${updateItem.versionCode}",
                                    fontFamily = RobotoMonoFont,
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StrictBadge(
                                text = "تحديث",
                                color = QabasTheme.current.success
                            )
                            StrictBadge(
                                text = when {
                                    updateItem.isCompleted -> "جاهز للتثبيت ✅"
                                    updateItem.phase == "APPLYING_PATCH" -> "معالجة الرقعة ⚡"
                                    updateItem.isDownloading -> "جاري التنزيل تلقائياً 🚀"
                                    updateItem.isError -> "فشل التنزيل ⚠️"
                                    else -> "تحديث متوفر"
                                },
                                color = when {
                                    updateItem.isCompleted -> QabasTheme.current.success
                                    updateItem.phase == "APPLYING_PATCH" -> PresetPrimary
                                    updateItem.isError -> QabasTheme.current.destructive
                                    else -> QabasTheme.current.primary
                                }
                            )
                        }
                    }

                    // شريط التقدم
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { updateItem.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(9.dp)
                                .clip(CutCornerShape(2.dp)),
                            color = if (updateItem.isCompleted) QabasTheme.current.success else QabasTheme.current.primary,
                            trackColor = QabasTheme.current.textPrimary.copy(alpha = 0.1f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when (updateItem.phase) {
                                    "APPLYING_PATCH" -> "جاري تحسين الملف واستخراج التحديث..."
                                    else -> "${updateItem.percentInt}% • تم تنزيل ${updateItem.formattedDownloaded} من ${updateItem.formattedSize}"
                                },
                                fontFamily = RobotoMonoFont,
                                fontSize = 11.sp,
                                color = if (updateItem.phase == "APPLYING_PATCH") PresetPrimary else QabasTheme.current.textPrimary
                            )
                            if (updateItem.isDownloading && updateItem.speedBytesPerSec > 0 && updateItem.phase != "APPLYING_PATCH") {
                                Text(
                                    text = "السرعة: ${updateItem.formattedSpeed}",
                                    fontFamily = RobotoMonoFont,
                                    fontSize = 11.sp,
                                    color = QabasTheme.current.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // ملاحظات الإصدار (Release Notes)
                    if (updateItem.fileExists) {
                        Text(
                            text = "ملف التحديث محفوظ مؤقتاً داخل مساحة خادم المسلم الخاصة، وليس في مجلد التنزيلات.",
                            fontFamily = CairoFont,
                            fontSize = 10.sp,
                            color = TextSecondary
                        )
                    } else if (updateItem.isCompleted) {
                        Text(
                            text = "ملف التحديث غير موجود في المسار المتوقع؛ أعد فحص التحديث لتنزيله مجدداً.",
                            fontFamily = CairoFont,
                            fontSize = 10.sp,
                            color = QabasTheme.current.warning
                        )
                    }

                    // ملاحظات الإصدار (Release Notes)
                    if (updateItem.releaseNotes.isNotBlank()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.3f),
                            shape = SpatialInsetShape,
                            border = BorderStroke(0.6.dp, QabasTheme.current.textPrimary.copy(alpha = 0.1f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "ملاحظات وتغييرات الإصدار:",
                                    fontFamily = CairoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = PresetPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = updateItem.releaseNotes,
                                    fontFamily = CairoFont,
                                    fontSize = 11.sp,
                                    color = QabasTheme.current.textPrimary.copy(alpha = 0.85f),
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    // أزرار الإجراءات
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (updateItem.isCompleted) {
                            Button(
                                onClick = onInstall,
                                colors = ButtonDefaults.buttonColors(containerColor = QabasTheme.current.success),
                                shape = SpatialInsetShape,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SystemUpdate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = QabasTheme.current.onPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "تثبيت التحديث الآن ⚡",
                                    fontFamily = CairoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = QabasTheme.current.textPrimary
                                )
                            }

                            OutlinedButton(
                                onClick = onDeleteApk,
                                border = BorderStroke(0.8.dp, QabasTheme.current.destructive.copy(alpha = 0.6f)),
                                shape = SpatialInsetShape
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = QabasTheme.current.destructive,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else if (updateItem.isDownloading) {
                            OutlinedButton(
                                onClick = onCancel,
                                border = BorderStroke(0.8.dp, QabasTheme.current.destructive),
                                shape = SpatialInsetShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "إلغاء تنزيل التحديث ✖",
                                    fontFamily = CairoFont,
                                    fontSize = 12.sp,
                                    color = QabasTheme.current.destructive
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // حالة: النسخة الحالية محدثة
            Surface(
                color = CardSurface.copy(alpha = 0.8f),
                shape = SpatialCardShape,
                border = BorderStroke(1.dp, QabasTheme.current.success.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(QabasTheme.current.success.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = null,
                            tint = QabasTheme.current.success,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Text(
                        text = "تطبيقك محدّث لأحدث إصدار رسمي ✨",
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = QabasTheme.current.textPrimary
                    )

                    Text(
                        text = UpdateChannelFacade.aboutText(context, currentVersionName),
                        fontFamily = CairoFont,
                        fontSize = 11.5.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // 3. كرت توضيحي لآلية التحديث التلقائي الفضائية
        Surface(
            color = QabasTheme.current.textPrimary.copy(alpha = 0.04f),
            shape = SpatialInsetShape,
            border = BorderStroke(0.6.dp, QabasTheme.current.textPrimary.copy(alpha = 0.1f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = QabasTheme.current.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "كيف يعمل التحديث التلقائي؟",
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = QabasTheme.current.primary
                    )
                }
                Text(
                    text = UpdateChannelFacade.behaviorText(context),
                    fontFamily = CairoFont,
                    fontSize = 11.sp,
                    color = QabasTheme.current.textPrimary.copy(alpha = 0.75f),
                    lineHeight = 16.sp
                )
            }
        }
    }
}
