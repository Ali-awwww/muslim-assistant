package com.qabas.app

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qabas.app.ui.TestTags
import com.qabas.app.ui.components.AppleCard
import com.qabas.app.ui.components.ApplePrimaryButton
import com.qabas.app.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onViewSettings: () -> Unit,
    onViewProfile: () -> Unit = {},
    onViewNotifications: () -> Unit = {},
    onAiAssistant: () -> Unit = {},
    onKnowledgeHub: () -> Unit = {},
    onMishkatHub: () -> Unit = {},
    onIslamicLibrary: () -> Unit = {},
    onAzkar: () -> Unit = {},
    onPrayerTimes: () -> Unit = {},
    onScholarBiographies: () -> Unit = {},
    onRules: () -> Unit = {},
    onViewDownloads: () -> Unit = {},
    // وجهات نتائج البحث العام — الافتراضي يفتح قسم كل نتيجة.
    // (الدفعة 5 — الجزء C: تُمرَّر دوال حقيقية من AppNavigation؛ واجهة
    // البحث العام نفسها من الدفعة 3، فتُمرَّر هنا إلى HomeGlobalSearch.)
    onOpenQuranVerse: (Int, Int) -> Unit = { _, _ -> onMishkatHub() },
    onOpenHadith: (String) -> Unit = { onIslamicLibrary() },
    onOpenLibraryBook: (String) -> Unit = { onIslamicLibrary() },
    // فتح قارئ المصحف عند موضع محدد (سورة، آية، صفحة) — الدفعة 5 الجزء C.
    onOpenMushaf: (Int, Int, Int?) -> Unit = { _, _, _ -> onMishkatHub() },
    // ق103: فتح قارئ المصحف من الدرج بلا موضع — يستأنف آخر قراءة.
    onMushafReader: () -> Unit = {},
    bottomBar: @Composable () -> Unit = {}
) {
    val homeStyle = HomeScreenStyleManager.currentStyle.collectAsState().value
    if (homeStyle == HomeScreenStyle.SPATIAL_CYBER_HUD) {
        SpatialCommandHomeScreen(
            onViewSettings = onViewSettings,
            onViewProfile = onViewProfile,
            onViewNotifications = onViewNotifications,
            onAiAssistant = onAiAssistant,
            onKnowledgeHub = onKnowledgeHub,
            onMishkatHub = onMishkatHub,
            onIslamicLibrary = onIslamicLibrary,
            onAzkar = onAzkar,
            onPrayerTimes = onPrayerTimes,
            onScholarBiographies = onScholarBiographies,
            onRules = onRules,
            onViewDownloads = onViewDownloads,
            onOpenQuranVerse = onOpenQuranVerse,
            onOpenHadith = onOpenHadith,
            onOpenLibraryBook = onOpenLibraryBook,
            onOpenMushaf = onOpenMushaf,
            onMushafReader = onMushafReader,
            bottomBar = bottomBar
        )
        return
    }

    val theme = QabasTheme.current
    val context = LocalContext.current
    val authState by SupabaseRepository.getInstance().authState.collectAsState()
    val verifiedRole by SupabaseServices.Auth.verifiedRole.collectAsState()
    // ق103: الضيف يصل الرئيسية (is_guest في qabas_prefs — نفس مفتاح
    // AppNavigation) فشارة الدرج يجب ألا تدعي له حساباً نشطاً.
    val isGuest = remember(authState) {
        context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
            .getBoolean("is_guest", false)
    }
    val networkStatus by UserPreferencesManager.networkStatus.collectAsState()
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val currentAudioTrack by AudioPlaybackManager.currentTrack.collectAsState()
    val isAudioPlaying by AudioPlaybackManager.isPlaying.collectAsState()
    // شارة الإشعارات غير المقروءة — كانت في النمط المكاني وحده، فالرئيسية
    // الافتراضية تُخفي عدّاداً يتتبعه التطبيق فعلاً.
    val liveNotifications by AppNotificationService.observeNotifications(context).collectAsState()
    val unreadNotifications = liveNotifications.count { !it.isRead }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }


    // يبدأ المنتج من مساحة المسلم.
    var selectedSector by remember { mutableIntStateOf(1) }
    val activeAiEngine by AiModelLatencyRouter.activeEngine.collectAsState()

    BackHandler(enabled = true) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            showExitDialog = true
        }
    }

    if (showPlaylistSheet) {
        AudioPlaylistBottomSheet(onDismiss = { showPlaylistSheet = false })
    }

    if (showExitDialog) {
        QabasExitConfirmationDialog(
            onDismiss = { showExitDialog = false }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = theme.background,
                drawerContentColor = theme.textPrimary,
                modifier = Modifier.widthIn(max = 330.dp)
            ) {
                QabasNavigationDrawerContent(
                    isGuest = isGuest,
                    isDrawerOpen = drawerState.isOpen,
                    onCloseDrawer = { scope.launch { drawerState.close() } },
                    onNavigateTo = { action ->
                        scope.launch {
                            drawerState.close()
                            action()
                        }
                    },
                    onMishkatHub = onMishkatHub,
                    onMushafReader = onMushafReader,
                    onIslamicLibrary = onIslamicLibrary,
                    onAzkar = onAzkar,
                    onScholarBiographies = onScholarBiographies,
                    onPrayerTimes = onPrayerTimes,
                    onAiAssistant = onAiAssistant,
                    onViewProfile = onViewProfile,
                    onViewSettings = onViewSettings,
                    onNavigateToRules = onRules,
                    onViewDownloads = onViewDownloads
                )
            }
        }
    ) {
        Scaffold(
            modifier = Modifier.testTag(TestTags.HOME_SCREEN),
            containerColor = theme.background,
            bottomBar = {
                Column {
                    AnimatedVisibility(
                        visible = currentAudioTrack != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        currentAudioTrack?.let { track ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .clickable { showPlaylistSheet = true },
                                shape = RoundedCornerShape(16.dp),
                                color = theme.cardSurface,
                                border = BorderStroke(0.5.dp, theme.separator.copy(alpha = 0.5f)),
                                shadowElevation = if (theme.isDark) 0.dp else 4.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(theme.primary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.MusicNote,
                                            contentDescription = null,
                                            tint = theme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            track.title,
                                            color = theme.textPrimary,
                                            fontFamily = CairoFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            track.artist,
                                            color = theme.textSecondary,
                                            fontFamily = NotoSansFont,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val homeAudioPlayTint by animateColorAsState(
                                        targetValue = if (isAudioPlaying) theme.success else theme.primary,
                                        animationSpec = tween(durationMillis = 300),
                                        label = "home_audio_play_tint"
                                    )
                                    IconButton(
                                        onClick = { AudioPlaybackManager.togglePlayState(context) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            if (isAudioPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                            contentDescription = if (isAudioPlaying) Translator.tr("إيقاف مؤقت") else Translator.tr("تشغيل"),
                                            tint = homeAudioPlayTint,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    bottomBar()
                }
            },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(theme.background)
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = Translator.tr("القائمة الجانبية"),
                                    tint = theme.primary
                                )
                            }
                            Text(
                                text = Translator.tr("خادم المسلم"),
                                color = theme.textPrimary,
                                fontFamily = CairoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val (netIcon, netColor) = when (networkStatus) {
                                ConnectivityObserver.Status.Available -> Icons.Default.Wifi to theme.success
                                else -> Icons.Default.WifiOff to theme.destructive
                            }
                            IconButton(
                                onClick = {
                                    Toast.makeText(
                                        context,
                                        if (networkStatus == ConnectivityObserver.Status.Available) Translator.tr("متصل بالإنترنت") else Translator.tr("أنت الآن في وضع عدم الاتصال"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(netIcon, contentDescription = Translator.tr("حالة الاتصال"), tint = netColor, modifier = Modifier.size(20.dp))
                            }

                            IconButton(
                                // أيقونة محرك الذكاء: وصفها «محرك الذكاء: X»؛
                                // كانت تفتح توثيق API لغير المطوّر — وجهة لا
                                // علاقة لها بالمحرك. الآن تفتح مساعد الذكاء
                                // (الواجهة الأمامية للمحرك نفسه).
                                onClick = onAiAssistant,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = Translator.trf("محرك الذكاء: {0}", activeAiEngine),
                                    tint = if (activeAiEngine == "Groq") theme.success else theme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = onViewDownloads,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("home_topbar_downloads_button")
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = Translator.tr("تحديثات التطبيق"), tint = theme.accent, modifier = Modifier.size(20.dp))
                            }

                            IconButton(
                                onClick = onViewNotifications,
                                modifier = Modifier.size(48.dp)
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadNotifications > 0) {
                                            Badge(
                                                containerColor = theme.destructive,
                                                contentColor = Color.White
                                            ) {
                                                Text(
                                                    text = if (unreadNotifications > 99) "99+" else unreadNotifications.toString(),
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.NotificationsNone, contentDescription = Translator.tr("الإشعارات"), tint = theme.textPrimary, modifier = Modifier.size(21.dp))
                                }
                            }

                            IconButton(
                                onClick = onViewProfile,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.AccountCircle, contentDescription = Translator.tr("الملف الشخصي"), tint = theme.primary, modifier = Modifier.size(23.dp))
                            }

                            IconButton(
                                onClick = onViewSettings,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("home_topbar_settings_button")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = Translator.tr("الإعدادات"), tint = theme.textSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = theme.separator.copy(alpha = 0.45f))
                }
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Spacer(modifier = Modifier.height(2.dp))

                QabasSmartTipsBar()

                // بطاقة اليوم + أكمل من حيث توقفت + بحث عام (الدفعة 3).
                val todayState = rememberHomeTodayState()
                HomeTodayCard(
                    state = todayState,
                    onOpenPrayerTimes = onPrayerTimes,
                    onOpenAzkar = onAzkar,
                    onOpenMishkatHub = onMishkatHub,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                HomeContinueRow(
                    state = todayState,
                    onOpenMishkatHub = onMishkatHub,
                    onOpenAzkar = onAzkar,
                    onOpenMushaf = onOpenMushaf,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                HomeGlobalSearch(
                    onOpenQuranVerse = onOpenQuranVerse,
                    onOpenHadith = onOpenHadith,
                    onOpenLibraryBook = onOpenLibraryBook,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                // Hero Studio Card
                AppleCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    cornerRadius = 18.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = theme.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "« ادْعُ إِلَىٰ سَبِيلِ رَبِّكَ بِالْحِكْمَةِ وَالْمَوْعِظَةِ الْحَسَنَةِ »",
                                    color = theme.primary,
                                    fontFamily = AmiriFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Tri-Core Launchpads
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpatialLaunchpadCard(
                                title = Translator.tr("مِشكاة الهُدى"),
                                subtitle = Translator.tr("المصحف والحديث"),
                                icon = Icons.Default.Mosque,
                                accentColor = theme.accent,
                                modifier = Modifier.weight(1f),
                                onClick = onMishkatHub
                            )
                            SpatialLaunchpadCard(
                                title = Translator.tr("الأذكار"),
                                subtitle = Translator.tr("حصن المسلم"),
                                icon = Icons.Default.Favorite,
                                accentColor = theme.success,
                                modifier = Modifier.weight(1f),
                                onClick = onAzkar
                            )
                            SpatialLaunchpadCard(
                                title = Translator.tr("مواقيت الصلاة"),
                                subtitle = Translator.tr("الصلاة والقبلة"),
                                icon = Icons.Default.Explore,
                                accentColor = theme.primary,
                                modifier = Modifier.weight(1f),
                                onClick = onPrayerTimes
                            )
                        }
                    }
                }

                // Sector Tabs Bar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = theme.secondarySurface.copy(alpha = if (theme.isDark) 0.9f else 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SpatialSectorTabButton(
                            title = Translator.tr("مساحة المسلم"),
                            icon = Icons.Default.Mosque,
                            isSelected = selectedSector == 1,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedSector = 1 }
                        )
                        SpatialSectorTabButton(
                            title = Translator.tr("أدوات الذكاء"),
                            icon = Icons.Default.Psychology,
                            isSelected = selectedSector == 2,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedSector = 2 }
                        )
                    }
                }

                // Sector Content
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    when (selectedSector) {
                        1 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SpatialHudCard(
                                    title = Translator.tr("الأذكار وحصن المسلم"),
                                    subtitle = Translator.tr("أذكار الصباح والمساء وعداد التسبيح وسجل الحسنات"),
                                    badge = Translator.tr("حصن المسلم"),
                                    badgeColor = Color(0xFFFF2D55),
                                    icon = Icons.Default.Favorite,
                                    accentColor = Color(0xFFFF2D55),
                                    onClick = onAzkar
                                )
                                SpatialHudCard(
                                    title = Translator.tr("مواقيت الصلاة وبوصلة القبلة"),
                                    subtitle = Translator.tr("حساب دقيق للمواقيت مع تنبيهات الأذان والقبلة"),
                                    badge = Translator.tr("المواقيت"),
                                    badgeColor = Color(0xFF0A84FF),
                                    icon = Icons.Default.Explore,
                                    accentColor = Color(0xFF0A84FF),
                                    onClick = onPrayerTimes
                                )
                                SpatialHudCard(
                                    title = Translator.tr("المكتبة الإسلامية الكبرى"),
                                    subtitle = Translator.tr("أمهات الكتب الإسلامية والتفاسير والعلوم الشرعية"),
                                    badge = Translator.tr("كتب محققة"),
                                    badgeColor = Color(0xFFFF9500),
                                    icon = Icons.Default.LocalLibrary,
                                    accentColor = Color(0xFFFF9500),
                                    onClick = onIslamicLibrary
                                )
                                SpatialHudCard(
                                    title = Translator.tr("سيرة الأكابر وتراجم الأئمة"),
                                    subtitle = Translator.tr("تراجم موثقة لأئمة الهدى والفقهاء والمحدثين"),
                                    badge = Translator.tr("التراجم"),
                                    badgeColor = Color(0xFF5856D6),
                                    icon = Icons.Default.School,
                                    accentColor = Color(0xFF5856D6),
                                    onClick = onScholarBiographies
                                )
                                SpatialHudCard(
                                    title = Translator.tr("منارة المعرفة وتزكية النفس"),
                                    subtitle = Translator.tr("مقالات إيمانية وبناء الوعي الدعوي والتزكية"),
                                    badge = Translator.tr("معرفة"),
                                    badgeColor = Color(0xFF14B8A6),
                                    icon = Icons.Default.Lightbulb,
                                    accentColor = Color(0xFF14B8A6),
                                    onClick = onKnowledgeHub
                                )
                            }
                        }
                        2 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SpatialHudCard(
                                    title = Translator.tr("مستشار الذكاء الاصطناعي"),
                                    subtitle = Translator.tr("توليد سيناريوهات وأفكار إخراجية وصياغة نصوص مؤثرة"),
                                    badge = "AI",
                                    badgeColor = theme.primary,
                                    icon = Icons.Default.Psychology,
                                    accentColor = theme.primary,
                                    onClick = onAiAssistant
                                )
                            }
                        }
                    }
                }

                AppRealVersionFooterBadge(
                    onViewDownloads = onViewDownloads
                )

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

// ==================== Shared Home Component Building Blocks ====================

@Composable
fun SpatialLaunchpadCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val theme = QabasTheme.current
    Surface(
        onClick = {
            AppSoundManager.playClick()
            onClick()
        },
        shape = RoundedCornerShape(14.dp),
        color = theme.secondarySurface.copy(alpha = if (theme.isDark) 0.72f else 0.55f),
        border = BorderStroke(0.5.dp, theme.separator.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                color = theme.textPrimary,
                fontFamily = CairoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = theme.textSecondary,
                fontFamily = NotoSansFont,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SpatialSectorTabButton(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    badgeCount: Int? = null,
    onClick: () -> Unit
) {
    val theme = QabasTheme.current
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) theme.cardSurface else Color.Transparent,
        animationSpec = tween(220),
        label = "sector_bg"
    )
    Surface(
        onClick = {
            AppSoundManager.playClick()
            onClick()
        },
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        shadowElevation = if (isSelected && !theme.isDark) 1.5.dp else 0.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) theme.primary else theme.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = if (isSelected) theme.textPrimary else theme.textSecondary,
                    fontFamily = CairoFont,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (badgeCount != null && badgeCount > 0) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Surface(
                        color = theme.primary,
                        shape = CircleShape
                    ) {
                        Text(
                            text = "$badgeCount",
                            color = theme.onPrimary,
                            fontFamily = NotoSansFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpatialHudCard(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    val theme = QabasTheme.current
    AppleCard(
        onClick = {
            AppSoundManager.playClick()
            onClick()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            color = theme.textPrimary,
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = badgeColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = badge,
                                color = badgeColor,
                                fontFamily = CairoFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.5.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = theme.textSecondary,
                        fontFamily = NotoSansFont,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = theme.textSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}


