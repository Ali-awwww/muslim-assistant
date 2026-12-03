package com.qabas.app

/**
 * AppNavigation.kt
 * v1.4.0: مسار الإنشاء (INPUT → UNDERSTANDING → RESOURCES → PROCESSING → REVIEW)
 * حُذف مع كتلة الاستوديو — بقي التنقل بين شاشات النواة الإسلامية فقط.
 */

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppNavigation(
    state: ProjectState,
    viewModel: ProjectViewModel,
    context: Context,
    bottomNav: @Composable () -> Unit
) {
    val appState = state.appState
    var isLoggingOut by remember { mutableStateOf(false) }
    val authScope = rememberCoroutineScope()
    var isSessionVerificationInProgress by remember { mutableStateOf(false) }

    // موضوع أولي لوكيل الاستوديو — يُضبط عند «إعادة من الوكيل» من مكتبة المشاريع.

    val verifySessionBeforeNavigation: (AppState) -> Unit = { destination ->
        if (!isSessionVerificationInProgress) {
            isSessionVerificationInProgress = true
            authScope.launch {
                try {
                    val userId = SupabaseRepository.getInstance().ensureAuthenticatedSession()
                    val result = if (userId.isNullOrBlank()) {
                        ActiveSessionClaimResult.UNAVAILABLE
                    } else {
                        ActiveSessionManager.claim(context, userId)
                    }

                    when (result) {
                        ActiveSessionClaimResult.CLAIMED -> {
                            SupabaseRepository.getInstance().completeInteractiveAuthFlow(accepted = true)
                            viewModel.updateState { copy(appState = destination) }
                        }
                        ActiveSessionClaimResult.ACTIVE_ELSEWHERE -> {
                            SupabaseRepository.getInstance().blockAuthenticatedNavigation()
                            withContext(Dispatchers.IO) { ActiveSessionManager.endLocalSession(context) }
                            Toast.makeText(context, "هذا الحساب نشط على جهاز آخر. سجّل الخروج منه ثم أعد المحاولة.", Toast.LENGTH_LONG).show()
                            viewModel.updateState { copy(appState = AppState.LOGIN) }
                        }
                        ActiveSessionClaimResult.PROFILE_MISSING -> {
                            SupabaseRepository.getInstance().blockAuthenticatedNavigation()
                            withContext(Dispatchers.IO) { ActiveSessionManager.endLocalSession(context) }
                            Toast.makeText(context, "ملف الحساب غير موجود في السحابة. أعد المحاولة لاحقًا أو تواصل مع الدعم.", Toast.LENGTH_LONG).show()
                            viewModel.updateState { copy(appState = AppState.LOGIN) }
                        }
                        ActiveSessionClaimResult.UNAVAILABLE -> {
                            SupabaseRepository.getInstance().blockAuthenticatedNavigation()
                            withContext(Dispatchers.IO) { ActiveSessionManager.endLocalSession(context) }
                            Toast.makeText(context, "تعذر التحقق من جلستك. تحقق من الاتصال ثم سجّل الدخول مجددًا.", Toast.LENGTH_LONG).show()
                            viewModel.updateState { copy(appState = AppState.LOGIN) }
                        }
                    }
                } finally {
                    isSessionVerificationInProgress = false
                }
            }
        }
    }

    // Reactive Auth state observer broadcasting from SupabaseRepository
    ReactiveAuthNavigationObserver(
        onAuthenticated = { isAdmin ->
            val currentRoute = viewModel.state.value.appState
            if (!PasswordRecoveryManager.isRecoveryInProgress.value &&
                (currentRoute == AppState.LOGIN || currentRoute == AppState.REGISTER || currentRoute == AppState.FORGOT_PASSWORD)
            ) {
                verifySessionBeforeNavigation(AppState.HOME)
            }
        },
        onUnauthenticated = {
            if (appState != AppState.DATA_LOADING && appState != AppState.ONBOARDING && appState != AppState.LOGIN && appState != AppState.REGISTER && appState != AppState.FORGOT_PASSWORD) {
                viewModel.updateState { copy(appState = AppState.LOGIN) }
            }
        },
        onGuest = {
            // Guest mode is an intentional read-only browsing state, not a failed auth session.
            // Preserve the current route instead of redirecting guests back to Login.
        }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppInForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isAppInForeground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isAppInForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // تجديد الحجز فقط أثناء استخدام التطبيق؛ لا نستهلك اتصالاً أو بطارية في الخلفية.
    // يبدأ بفحص فوري عند العودة، ثم يعاود الفحص كل عشر دقائق.
    LaunchedEffect(isAppInForeground) {
        if (!isAppInForeground) return@LaunchedEffect
        var consecutiveUnavailableChecks = 0
        while (isAppInForeground) {
            val prefs = context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("is_logged_in", false)) {
                val userId = ActiveSessionManager.currentUserId(context)
                val result = if (userId.isNullOrBlank()) {
                    ActiveSessionClaimResult.UNAVAILABLE
                } else {
                    ActiveSessionManager.claim(context, userId)
                }

                when (result) {
                    ActiveSessionClaimResult.CLAIMED -> consecutiveUnavailableChecks = 0
                    ActiveSessionClaimResult.ACTIVE_ELSEWHERE -> {
                        consecutiveUnavailableChecks = 0
                        SupabaseRepository.getInstance().blockAuthenticatedNavigation()
                        withContext(Dispatchers.IO) { ActiveSessionManager.endLocalSession(context) }
                        Toast.makeText(context, "تم تسجيل الخروج: الحساب نشط على جهاز آخر.", Toast.LENGTH_LONG).show()
                        viewModel.updateState { copy(appState = AppState.LOGIN) }
                    }
                    ActiveSessionClaimResult.PROFILE_MISSING -> {
                        consecutiveUnavailableChecks = 0
                        SupabaseRepository.getInstance().blockAuthenticatedNavigation()
                        withContext(Dispatchers.IO) { ActiveSessionManager.endLocalSession(context) }
                        Toast.makeText(context, "تم إيقاف الجلسة: ملف الحساب السحابي غير متاح.", Toast.LENGTH_LONG).show()
                        viewModel.updateState { copy(appState = AppState.LOGIN) }
                    }
                    ActiveSessionClaimResult.UNAVAILABLE -> {
                        consecutiveUnavailableChecks += 1
                        if (consecutiveUnavailableChecks >= 3) {
                            SupabaseRepository.getInstance().blockAuthenticatedNavigation()
                            withContext(Dispatchers.IO) { ActiveSessionManager.endLocalSession(context) }
                            Toast.makeText(context, "تعذر تجديد الجلسة بعد عدة محاولات. تحقق من الإنترنت ثم سجّل الدخول مجددًا.", Toast.LENGTH_LONG).show()
                            viewModel.updateState { copy(appState = AppState.LOGIN) }
                            consecutiveUnavailableChecks = 0
                        }
                    }
                }
            } else {
                consecutiveUnavailableChecks = 0
            }
            delay(10 * 60_000L)
        }
    }

    // v1.3.9 cleanup (D2): الشاشة الفرعية التي تُفتح عليها الإعدادات عند
    // دخولها من رابط خارجي (صندوق الإشعارات ← تبويب إعدادات الإشعارات).
    // يُضبط قبل التنقّل إلى SETTINGS (الترتيب مهم: الضبط أولاً ثم التنقّل،
    // حتى يقرأ فرع SETTINGS القيمة في أول تركيب)، ويعيد التأثير أدناه
    // ضبطه إلى MAIN عند مغادرة الإعدادات. لا مسار AppState جديد.
    var settingsInitialSubScreen by remember { mutableStateOf(SettingsSubScreen.MAIN) }
    LaunchedEffect(appState) {
        PerfTracker.onFirstFrame(appState.name)
        CrashBreadcrumbs.screen(appState.name)
        BugReportManager.currentScreen = appState.name
        // v1.3.9 cleanup (D2): يُستهلك رابط «إعدادات الإشعارات» من صندوق
        // الوارد عند مغادرة الإعدادات — حتى لا تفتح الإعدادات لاحقاً من
        // الرئيسية أو الشريط السفلي على تبويب الإشعارات بدل الرئيسية.
        if (appState != AppState.SETTINGS) settingsInitialSubScreen = SettingsSubScreen.MAIN
    }

    var rulesReturnToSettings by remember { mutableStateOf(false) }
    var updateHistoryReturnToSettings by remember { mutableStateOf(false) }

    // معالجة موحّدة لزر الرجوع في النظام: ترجع للشاشة الأب بدل إغلاق التطبيق.
    // الشاشات التي تعرّف BackHandler خاصاً بها تتقدّم تلقائياً لأنها تُسجّل لاحقاً.
    val rootBackStates = remember {
        setOf(
            AppState.DATA_LOADING, AppState.ONBOARDING, AppState.LOGIN,
            AppState.REGISTER, AppState.FORGOT_PASSWORD, AppState.HOME
        )
    }
    val parentBackState = remember {
        mapOf(
            AppState.SCHOLAR_DETAIL to AppState.SCHOLAR_BIOGRAPHIES,
            AppState.SCHOLAR_BIOGRAPHIES to AppState.HASANAT_HUB,
            AppState.AZKAR to AppState.HASANAT_HUB,
            AppState.PRAYER_TIMES to AppState.HASANAT_HUB,
            AppState.ISLAMIC_LIBRARY to AppState.HASANAT_HUB,
            // v1.3.9 cleanup (D2): زال مسار ABOUT_US — «عن التطبيق» شاشة
            // فرعية داخل الإعدادات، فسجل التحديثات يعود إلى الإعدادات.
            AppState.UPDATE_HISTORY to AppState.SETTINGS,
        )
    }
    BackHandler(enabled = appState !in rootBackStates) {
        val target = if (appState == AppState.RULES) {
            val isLoggedIn = context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE).getBoolean("is_logged_in", false)
            if (rulesReturnToSettings) {
                rulesReturnToSettings = false
                AppState.SETTINGS
            } else if (isLoggedIn) {
                AppState.HOME
            } else {
                AppState.LOGIN
            }
        } else if (appState == AppState.UPDATE_HISTORY && updateHistoryReturnToSettings) {
            updateHistoryReturnToSettings = false
            AppState.SETTINGS
        } else {
            parentBackState[appState] ?: AppState.HOME
        }
        viewModel.updateState { copy(appState = target) }
    }

    when (appState) {
        AppState.DATA_LOADING -> {
            DataLoadingScreen(
                onFinished = {
                    val prefs = context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
                    val isLoggedIn = prefs.getBoolean("is_logged_in", false)
                    val isGuest = prefs.getBoolean("is_guest", false)
                    val hasAcceptedCovenant = prefs.getBoolean("has_accepted_covenant", false)
                    when {
                        !hasAcceptedCovenant -> viewModel.updateState { copy(appState = AppState.ONBOARDING) }
                        isLoggedIn -> verifySessionBeforeNavigation(AppState.HOME)
                        isGuest -> viewModel.updateState { copy(appState = AppState.HOME) }
                        else -> viewModel.updateState { copy(appState = AppState.LOGIN) }
                    }
                }
            )
        }
        AppState.ONBOARDING -> {
            OnboardingScreen(
                onFinish = {
                    val prefs = context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
                    val isLoggedIn = prefs.getBoolean("is_logged_in", false)
                    val isGuest = prefs.getBoolean("is_guest", false)
                    when {
                        isLoggedIn -> verifySessionBeforeNavigation(AppState.HOME)
                        isGuest -> viewModel.updateState { copy(appState = AppState.HOME) }
                        else -> viewModel.updateState { copy(appState = AppState.LOGIN) }
                    }
                }
            )
        }
        AppState.LOGIN -> {
            LoginScreen(
                onLoginSuccess = { _ ->
                    viewModel.updateState { copy(appState = AppState.HOME) }
                    // Restore account-scoped settings only after an authenticated UID exists.
                    if (SupabaseServices.Auth.getCurrentUserId() != null &&
                        UserPreferencesManager.cloudSyncEnabled.value
                    ) {
                        viewModel.viewModelScope.launch(Dispatchers.IO) {
                            runCatching { UserPreferencesManager.fetchAndApplyFromSupabase(context.applicationContext) }
                                .onFailure { android.util.Log.e("AppNavigation", "Post-login preferences restore failed: ${it.message}") }
                        }
                    }
                },
                onNavigateToRegister = { viewModel.updateState { copy(appState = AppState.REGISTER) } },
                onNavigateToForgotPassword = { viewModel.updateState { copy(appState = AppState.FORGOT_PASSWORD) } },
                onNavigateToRules = {
                    rulesReturnToSettings = false
                    viewModel.updateState { copy(appState = AppState.RULES) }
                }
            )
        }
        AppState.REGISTER -> {
            RegisterScreen(
                onRegisterSuccess = {
                    viewModel.updateState { copy(appState = AppState.HOME) }
                    // Registration may establish the account session on this device.
                    if (SupabaseServices.Auth.getCurrentUserId() != null &&
                        UserPreferencesManager.cloudSyncEnabled.value
                    ) {
                        viewModel.viewModelScope.launch(Dispatchers.IO) {
                            runCatching { UserPreferencesManager.fetchAndApplyFromSupabase(context.applicationContext) }
                                .onFailure { android.util.Log.e("AppNavigation", "Post-registration preferences restore failed: ${it.message}") }
                        }
                    }
                },
                onNavigateToLogin = { viewModel.updateState { copy(appState = AppState.LOGIN) } },
                onNavigateToRules = {
                    rulesReturnToSettings = false
                    viewModel.updateState { copy(appState = AppState.RULES) }
                }
            )
        }
        AppState.FORGOT_PASSWORD -> {
            ForgotPasswordScreen(
                onNavigateToLogin = { viewModel.updateState { copy(appState = AppState.LOGIN) } }
            )
        }
        AppState.HOME -> {
            HomeScreen(
                onViewSettings = { viewModel.updateState { copy(appState = AppState.SETTINGS) } },
                onViewProfile = { viewModel.updateState { copy(appState = AppState.PROFILE) } },
                onViewNotifications = { viewModel.updateState { copy(appState = AppState.NOTIFICATIONS) } },
                onAiAssistant = { viewModel.updateState { copy(appState = AppState.AI_ASSISTANT) } },
                onKnowledgeHub = { viewModel.updateState { copy(appState = AppState.KNOWLEDGE_HUB) } },
                onMishkatHub = { viewModel.updateState { copy(appState = AppState.HASANAT_HUB) } },
                onIslamicLibrary = { viewModel.updateState { copy(appState = AppState.ISLAMIC_LIBRARY) } },
                onAzkar = { viewModel.updateState { copy(appState = AppState.AZKAR) } },
                onPrayerTimes = { viewModel.updateState { copy(appState = AppState.PRAYER_TIMES) } },
                onScholarBiographies = { viewModel.updateState { copy(appState = AppState.SCHOLAR_BIOGRAPHIES) } },
                // روابط البحث العميقة الحقيقية (الدفعة 5 — الجزء C): كل نتيجة
                // تفتح موضعها لا قسمها فقط — الآية في القارئ، والحديث في
                // قارئ الصحيحين داخل المكتبة، والكتاب في قارئه، والمقطع
                // بقفزة jumpToReel، والصانع في بطاقة ملفه داخل الريلز.
                // (على أساس main الحالي لا واجهة بحث تستدعيها بعد — واجهة
                // البحث العام من الدفعة 3 فُقدت مع فروعها؛ عند استعادتها
                // تُمرَّر هذه الدوال نفسها إلى HomeGlobalSearch.)
                onOpenQuranVerse = { surah, ayah ->
                    viewModel.updateState {
                        copy(
                            appState = AppState.MUSHAF_READER,
                            mushafInitialSurah = surah,
                            mushafInitialAyah = ayah,
                            mushafInitialPage = null
                        )
                    }
                },
                onOpenHadith = { hadithId ->
                    viewModel.updateState {
                        copy(
                            appState = AppState.ISLAMIC_LIBRARY,
                            libraryInitialHadithId = hadithId,
                            libraryInitialBookId = null
                        )
                    }
                },
                onOpenLibraryBook = { bookId ->
                    viewModel.updateState {
                        copy(
                            appState = AppState.ISLAMIC_LIBRARY,
                            libraryInitialBookId = bookId,
                            libraryInitialHadithId = null
                        )
                    }
                },
                onOpenMushaf = { surah, ayah, page ->
                    viewModel.updateState {
                        copy(
                            appState = AppState.MUSHAF_READER,
                            mushafInitialSurah = surah,
                            mushafInitialAyah = ayah,
                            mushafInitialPage = page
                        )
                    }
                },
                onRules = {
                    rulesReturnToSettings = false
                    viewModel.updateState { copy(appState = AppState.RULES) }
                },
                onViewDownloads = { viewModel.updateState { copy(appState = AppState.DOWNLOAD_MANAGER) } },
                bottomBar = bottomNav
            )
        }
        AppState.MUSHAF_READER -> {
            // قارئ المصحف (الدفعة 5 — الجزء C): يفتح عند السورة/الآية/الصفحة
            // المطلوبة من البحث أو من «أكمل»، أو عند آخر قراءة محفوظة.
            MushafReaderScreen(
                initialSurah = state.mushafInitialSurah,
                initialAyah = state.mushafInitialAyah,
                initialPage = state.mushafInitialPage,
                onBack = {
                    viewModel.updateState {
                        copy(
                            appState = AppState.HOME,
                            mushafInitialSurah = null,
                            mushafInitialAyah = null,
                            mushafInitialPage = null
                        )
                    }
                },
                bottomBar = bottomNav
            )
        }
        AppState.HASANAT_HUB -> {
            HasanatHubScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HOME) } },
                onNavigate = { newState -> viewModel.updateState { copy(appState = newState) } },
                bottomBar = bottomNav
            )
        }
        AppState.AZKAR -> {
            AzkarScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HASANAT_HUB) } }
            )
        }
        AppState.PRAYER_TIMES -> {
            PrayerTimesScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HASANAT_HUB) } },
                bottomBar = bottomNav
            )
        }
        AppState.SCHOLAR_BIOGRAPHIES -> {
            ScholarBiographiesScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HASANAT_HUB) } },
                onScholarClick = { scholar ->
                    viewModel.updateState { copy(selectedScholar = scholar, appState = AppState.SCHOLAR_DETAIL) }
                }
            )
        }
        AppState.SCHOLAR_DETAIL -> {
            state.selectedScholar?.let { scholar ->
                ScholarDetailScreen(
                    scholar = scholar,
                    onBack = { viewModel.updateState { copy(appState = AppState.SCHOLAR_BIOGRAPHIES) } }
                )
            } ?: run {
                viewModel.updateState { copy(appState = AppState.SCHOLAR_BIOGRAPHIES) }
            }
        }
        AppState.SETTINGS -> {
            SettingsScreen(
                onLogout = {
                    // Both logout controls share one guarded, sequential logout operation.
                    if (!isLoggingOut) {
                        isLoggingOut = true
                        viewModel.viewModelScope.launch {
                            try {
                                ActiveSessionManager.endLocalSession(context)
                            } finally {
                                isLoggingOut = false
                            }
                            viewModel.updateState { copy(appState = AppState.LOGIN) }
                        }
                    }
                },
                onBack = { viewModel.updateState { copy(appState = AppState.HOME) } },
                onNavigateToRules = {
                    rulesReturnToSettings = true
                    viewModel.updateState { copy(appState = AppState.RULES) }
                },
                onNavigateToHistory = {
                    updateHistoryReturnToSettings = true
                    viewModel.updateState { copy(appState = AppState.UPDATE_HISTORY) }
                },
                // Batch 6 Priority 3 — guest upgrade entry point in Settings.
                onNavigateToRegister = { viewModel.updateState { copy(appState = AppState.REGISTER) } },
                bottomBar = bottomNav,
                // v1.3.9 cleanup (D2): يدخل من صندوق الإشعارات على تبويب
                // إعدادات الإشعارات (settingsInitialSubScreen)؛ ومن كل
                // مدخل آخر على MAIN (التأثير أعلاه يعيد ضبطه عند المغادرة).
                initialSubScreen = settingsInitialSubScreen
            )
        }
        AppState.UPDATE_HISTORY -> {
            UpdateHistoryScreen(
                onBack = {
                    // v1.3.9 cleanup (D2): زال مسار ABOUT_US — الرجوع من
                    // سجل التحديثات دائماً إلى الإعدادات (كان يعود إلى
                    // «عن التطبيق» عند فتحه منها؛ الآن يعود إلى رئيسية
                    // الإعدادات — نقرة إضافية واحدة مقابل بيت واحد،
                    // بالمقايضة نفسها المقبولة في C1 للأذونات).
                    updateHistoryReturnToSettings = false
                    viewModel.updateState { copy(appState = AppState.SETTINGS) }
                }
            )
        }
        AppState.RULES -> {
            val isLoggedIn = context.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE).getBoolean("is_logged_in", false)
            QabasRulesScreen(
                onBack = {
                    val destination = when {
                        rulesReturnToSettings -> AppState.SETTINGS
                        isLoggedIn -> AppState.HOME
                        else -> AppState.LOGIN
                    }
                    rulesReturnToSettings = false
                    viewModel.updateState { copy(appState = destination) }
                }
            )
        }
        AppState.AI_ASSISTANT -> {
            AIAssistantScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HOME) } },
            )
        }
        AppState.NOTIFICATIONS -> {
            NotificationsScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HOME) } },
                // v1.3.9 cleanup (D2): رابط إعدادات الإشعارات من صندوق الوارد
                // يفتح الإعدادات على تبويبها — الضبط قبل التنقّل (انظر التعليق
                // عند تعريف settingsInitialSubScreen أعلاه).
                onOpenNotificationSettings = {
                    settingsInitialSubScreen = SettingsSubScreen.NOTIFICATION_SETTINGS
                    viewModel.updateState { copy(appState = AppState.SETTINGS) }
                }
            )
        }
        AppState.PROFILE -> {
            ProfileScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HOME) } },
                onNavigate = { newState -> viewModel.updateState { copy(appState = newState) } }
            )
        }
        AppState.SAVED_ITEMS -> {
            val savedItemsViewModel = remember {
                SavedItemsViewModel(SavedItemsRepository())
            }
            SavedItemsScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.PROFILE) } },
                viewModel = savedItemsViewModel
            )
        }
        AppState.DOWNLOAD_MANAGER -> {
            // v1.4.0: مركز التنزيلات حُذف مع الكتلة؛ بقي قسم التحديثات وحده
            // في شاشة نحيفة (AppUpdatesHubScreen) على المسار نفسه.
            AppUpdatesHubScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HOME) } },
                bottomBar = bottomNav
            )
        }
        // شاشات ما قبل الإنتاج موحّدة في غرفة التوجيه — كل حالة تدخل على تبويبها الصحيح
        AppState.KNOWLEDGE_HUB -> {
            KnowledgeHubScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HOME) } },
            )
        }
        AppState.ISLAMIC_LIBRARY -> {
            IslamicLibraryScreen(
                onBack = { viewModel.updateState { copy(appState = AppState.HASANAT_HUB) } },
                // روابط البحث العميقة (الدفعة 5 — الجزء C): كتاب أو حديث محدد.
                initialBookId = state.libraryInitialBookId,
                initialHadithId = state.libraryInitialHadithId
            )
            // لقطة واحدة: تُمسح بعد أول تركيب حتى لا يُعاد فتح الكتاب/
            // الحديث عند دخول المكتبة لاحقاً.
            if (state.libraryInitialBookId != null || state.libraryInitialHadithId != null) {
                LaunchedEffect(state.libraryInitialBookId, state.libraryInitialHadithId) {
                    viewModel.updateState {
                        copy(libraryInitialBookId = null, libraryInitialHadithId = null)
                    }
                }
            }
        }
        // v1.3.9 cleanup (C1): مركز الأذونات له سطح واحد — داخل الإعدادات.
        // كان هذا الفرع يصيّر AppPermissionsHubScreen مباشرةً، بينما الإعدادات
        // تصيّرها هي الأخرى كشاشة فرعية (SettingsScreen.kt). الآن يفتح الفرع
        // الإعدادات نفسها على تبويب الأذونات، بنفس وسائط فرع SETTINGS.
        AppState.PERMISSIONS_HUB -> {
            SettingsScreen(
                onLogout = {
                    // Both logout controls share one guarded, sequential logout operation.
                    if (!isLoggingOut) {
                        isLoggingOut = true
                        viewModel.viewModelScope.launch {
                            try {
                                ActiveSessionManager.endLocalSession(context)
                            } finally {
                                isLoggingOut = false
                            }
                            viewModel.updateState { copy(appState = AppState.LOGIN) }
                        }
                    }
                },
                onBack = { viewModel.updateState { copy(appState = AppState.HOME) } },
                onNavigateToRules = {
                    rulesReturnToSettings = true
                    viewModel.updateState { copy(appState = AppState.RULES) }
                },
                onNavigateToHistory = {
                    updateHistoryReturnToSettings = true
                    viewModel.updateState { copy(appState = AppState.UPDATE_HISTORY) }
                },
                // Batch 6 Priority 3 — guest upgrade entry point in Settings.
                onNavigateToRegister = { viewModel.updateState { copy(appState = AppState.REGISTER) } },
                bottomBar = bottomNav,
                initialSubScreen = SettingsSubScreen.PERMISSIONS_HUB
            )
        }
        else -> {
            HomeScreen(
                onViewSettings = { viewModel.updateState { copy(appState = AppState.SETTINGS) } },
                onViewProfile = { viewModel.updateState { copy(appState = AppState.PROFILE) } },
                onViewNotifications = { viewModel.updateState { copy(appState = AppState.NOTIFICATIONS) } },
                onAiAssistant = { viewModel.updateState { copy(appState = AppState.AI_ASSISTANT) } },
                onKnowledgeHub = { viewModel.updateState { copy(appState = AppState.KNOWLEDGE_HUB) } },
                onMishkatHub = { viewModel.updateState { copy(appState = AppState.HASANAT_HUB) } },
                onIslamicLibrary = { viewModel.updateState { copy(appState = AppState.ISLAMIC_LIBRARY) } },
                onAzkar = { viewModel.updateState { copy(appState = AppState.AZKAR) } },
                onPrayerTimes = { viewModel.updateState { copy(appState = AppState.PRAYER_TIMES) } },
                onScholarBiographies = { viewModel.updateState { copy(appState = AppState.SCHOLAR_BIOGRAPHIES) } },
                // روابط البحث العميقة الحقيقية (الدفعة 5 — الجزء C) — كما في
                // فرع HOME أعلاه؛ فرع الاحتياط هذا يعرض الرئيسية أيضاً.
                onOpenQuranVerse = { surah, ayah ->
                    viewModel.updateState {
                        copy(
                            appState = AppState.MUSHAF_READER,
                            mushafInitialSurah = surah,
                            mushafInitialAyah = ayah,
                            mushafInitialPage = null
                        )
                    }
                },
                onOpenHadith = { hadithId ->
                    viewModel.updateState {
                        copy(
                            appState = AppState.ISLAMIC_LIBRARY,
                            libraryInitialHadithId = hadithId,
                            libraryInitialBookId = null
                        )
                    }
                },
                onOpenLibraryBook = { bookId ->
                    viewModel.updateState {
                        copy(
                            appState = AppState.ISLAMIC_LIBRARY,
                            libraryInitialBookId = bookId,
                            libraryInitialHadithId = null
                        )
                    }
                },
                onOpenMushaf = { surah, ayah, page ->
                    viewModel.updateState {
                        copy(
                            appState = AppState.MUSHAF_READER,
                            mushafInitialSurah = surah,
                            mushafInitialAyah = ayah,
                            mushafInitialPage = page
                        )
                    }
                },
                onRules = {
                    rulesReturnToSettings = false
                    viewModel.updateState { copy(appState = AppState.RULES) }
                },
                bottomBar = bottomNav
            )
        }
    }
}
