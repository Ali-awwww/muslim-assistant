package com.qabas.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qabas.app.ui.components.AppleCard
import com.qabas.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * بطاقة اليوم + «أكمل من حيث توقفت» + البحث العام في الرئيسية (الدفعة 3).
 *
 * قواعد صريحة:
 * - لا رقم صفحة قرآن مختلق: آخر موضع قراءة يأتي فقط مما سجّله قارئ
 *   المصحف (UserPreferencesManager.getLastReadQuran)؛ وبدونه تعرض البطاقة
 *   حالة ورد اليوم (daily_wird_*) لا رقم صفحة.
 * - تأكيد أداء الصلاة إدخال مستخدم فقط (مفتاح daily_prayer_done_* في
 *   qabas_prefs)؛ لا تعبئة تلقائية أبداً.
 * - كل جزء غير متاح يُحذف من الواجهة لا يُختلق بديله.
 */

private fun todayKey(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

/** حديث اليوم: مصدر حقيقة واحد — DailyHadithRepository نفسه الذي
 * يقرؤه إشعار حديث اليوم والمولّد (انظر تعليق generateBatch) — فلا
 * يختلف حديث البطاقة عن حديث الإشعار في اليوم نفسه. */
data class HomeHadithOfDay(
    val title: String,
    val text: String,
    val source: String,
    val benefit: String = ""
)

/** حالة بطاقة اليوم؛ تُحدَّث من التفضيلات المحلية والسحابة. */
class HomeTodayState(private val appContext: Context) {
    var nextPrayerName by mutableStateOf("")
        private set
    var nextPrayerTime by mutableStateOf("")
        private set
    var nextPrayerCountdown by mutableStateOf("")
        private set
    var verseOfDay by mutableStateOf<QuranVerseDetail?>(null)
        private set
    var hadithOfDay by mutableStateOf<HomeHadithOfDay?>(null)
        private set
    var prayedToday by mutableStateOf(false)
        private set
    var morningAzkarDone by mutableStateOf(false)
        private set
    var eveningAzkarDone by mutableStateOf(false)
        private set
    var wirdDone by mutableStateOf(false)
        private set
    var tasbeehCount by mutableStateOf(0)
        private set
    /** آخر موضع قراءة في المصحف (الدفعة 5 — الجزء C)؛ null إن لم يُسجَّل قط. */
    var lastRead by mutableStateOf<UserPreferencesManager.LastReadQuran?>(null)
        private set

    val azkarDone: Boolean get() = morningAzkarDone && eveningAzkarDone
    val goalDoneCount: Int
        get() = listOf(prayedToday, azkarDone, wirdDone).count { it }
    val goalProgress: Float get() = goalDoneCount / 3f

    /** تسمية ورد اليوم (تُعرض عند غياب آخر قراءة مسجلة). */
    val wirdLabel: String
        get() = if (wirdDone) Translator.tr("ورد اليوم مكتمل") else Translator.tr("ورد اليوم بانتظارك")

    /** تسمية آخر قراءة مسجلة، أو null لعرض حالة الورد بدلها. */
    val lastReadLabel: String?
        get() = lastRead?.let { read ->
            val surahName = QuranDataProvider.surahNameOf(read.surah)
            if (read.page != null) Translator.trf("المصحف — سورة {0}، صفحة {1}", surahName, read.page)
            else Translator.trf("المصحف — سورة {0}، آية {1}", surahName, read.ayah)
        }

    fun updatePrayerCountdown() {
        runCatching {
            val city = PrayerCalculationHelper.getSavedCity(appContext)
            val cal = Calendar.getInstance()
            val times = PrayerCalculationHelper.calculatePrayerTimesForUser(
                appContext, cal, city
            )
            nextPrayerName = times.nextPrayerName
            nextPrayerTime = times.nextPrayerTimeFormatted
            val totalSec = (times.millisUntilNextPrayer / 1000L).coerceAtLeast(0L)
            val h = totalSec / 3600L
            val m = (totalSec % 3600L) / 60L
            val s = totalSec % 60L
            nextPrayerCountdown = String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        }
    }

    /** قراءة أعلام اليوم من qabas_prefs (نفس مفاتيح المشكاة والأذكار). */
    fun refreshFlags() {
        val prefs = appContext.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
        val key = todayKey()
        prayedToday = prefs.getBoolean("daily_prayer_done_$key", false)
        morningAzkarDone = prefs.getBoolean("daily_morning_azkar_$key", false)
        eveningAzkarDone = prefs.getBoolean("daily_evening_azkar_$key", false)
        wirdDone = prefs.getBoolean("daily_wird_$key", false)
        lastRead = UserPreferencesManager.getLastReadQuran(appContext)
        tasbeehCount = if (prefs.getString("mishkat_tasbeeh_date", key) != key) {
            prefs.edit().putInt("mishkat_tasbeeh_count", 0)
                .putString("mishkat_tasbeeh_date", key).apply()
            0
        } else {
            prefs.getInt("mishkat_tasbeeh_count", 0)
        }
        updatePrayerCountdown()
    }

    /** تأكيد أداء الصلاة (إدخال مستخدم فقط). */
    fun confirmPrayerDone() {
        val prefs = appContext.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("daily_prayer_done_${todayKey()}", true).apply()
        prayedToday = true
    }

    /** التراجع عن تأكيد أداء الصلاة (ضغطة خاطئة لا تُحبس ليوم كامل). */
    fun unconfirmPrayerDone() {
        val prefs = appContext.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
        prefs.edit().remove("daily_prayer_done_${todayKey()}").apply()
        prayedToday = false
    }

    /** زيادة عدّاد التسبيح (مفاتيح المشكاة نفسها). */
    fun incrementTasbeeh() {
        val prefs = appContext.getSharedPreferences("qabas_prefs", Context.MODE_PRIVATE)
        val key = todayKey()
        if (prefs.getString("mishkat_tasbeeh_date", key) != key) {
            prefs.edit().putInt("mishkat_tasbeeh_count", 1)
                .putString("mishkat_tasbeeh_date", key).apply()
            tasbeehCount = 1
        } else {
            val next = (prefs.getInt("mishkat_tasbeeh_count", 0) + 1)
            prefs.edit().putInt("mishkat_tasbeeh_count", next).apply()
            tasbeehCount = next
        }
        // نقرة حقيقية واحدة تدخل إجمالي التسبيح التراكمي (إحصائيات العبادة).
        MuslimToolsEngine(appContext).recordExternalTasbeehTap()
    }

    /** تحميل آية اليوم وحديث اليوم (آية من uthmani.json، وحديث من مستودع
     * الحديث اليومي الموحّد) — ق116: كان للبطاقة محددان آخران
     * (hadith_presets السحابية ثم getRandomDailyHadith بصيغة سنة×366)
     * فيختلف حديثها عن حديث إشعار اليوم نفسه؛ والآن المصدر واحد. */
    suspend fun loadDailyContent() {
        val (verse, hadith) = withContext(Dispatchers.IO) {
            runCatching { QuranDataProvider.ensureQuranLoaded(appContext) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            val loadedVerse = runCatching { QuranDataProvider.getVerseOfDay() }.getOrNull()
            val loadedHadith = runCatching {
                val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
                DailyHadithRepository.getHadithForDay(appContext, dayOfYear)?.let { daily ->
                    HomeHadithOfDay(
                        title = daily.title.ifBlank { daily.book },
                        text = daily.text,
                        source = "${daily.narrator} (${daily.book})",
                        benefit = daily.benefit
                    )
                }
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
            loadedVerse to loadedHadith
        }
        verseOfDay = verse
        hadithOfDay = hadith
    }
}

@Composable
fun rememberHomeTodayState(): HomeTodayState {
    val context = LocalContext.current
    val state = remember(context) { HomeTodayState(context.applicationContext) }
    LaunchedEffect(state) {
        state.refreshFlags()
        state.loadDailyContent()
        // review-r13: العدّاد وحده كان يتحدث كل ثانية، أما أعلام اليوم
        // (صلاة/أذكار/ورد/تسبيح) وآية اليوم وحديث اليوم فكانت تتجمد على يوم
        // أمس إن بقي التطبيق مفتوحاً بعد منتصف الليل. الآن يُكتشف تبدّل
        // التاريخ في الحلقة نفسها فتُحدَّث الأعلام والمحتوى اليومي معاً.
        var currentDayKey = todayKey()
        while (true) {
            delay(1000L)
            state.updatePrayerCountdown()
            val newDayKey = todayKey()
            if (newDayKey != currentDayKey) {
                currentDayKey = newDayKey
                state.refreshFlags()
                state.loadDailyContent()
            }
        }
    }
    return state
}

/** بطاقة اليوم: الصلاة القادمة بعدّادها + آية اليوم + حديث اليوم + هدف اليوم. */
@Composable
fun HomeTodayCard(
    state: HomeTodayState,
    onOpenPrayerTimes: () -> Unit = {},
    onOpenAzkar: () -> Unit = {},
    onOpenMishkatHub: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val theme = QabasTheme.current
    AppleCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = Translator.tr("بطاقة اليوم"),
                    color = theme.textPrimary,
                    fontFamily = CairoFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                Text(
                    // v1.4.2 (203): التاريخ يتبع لغة الواجهة — النمط
                    // والـ locale عربيان في الوضع العربي، إنجليزيان
                    // في الوضع الإنجليزي (قراءة currentLanguage في
                    // التكوين تُعيد التركيب عند تبديل اللغة).
                    text = SimpleDateFormat(
                        if (Translator.currentLanguage == "en") "EEEE, d MMMM" else "EEEE، d MMMM",
                        if (Translator.currentLanguage == "en") Locale.US else Locale("ar")
                    ).format(Date()),
                    color = theme.textSecondary,
                    fontFamily = CairoFont,
                    fontSize = 12.sp
                )
            }

            // الصلاة القادمة بعدّادها الحالي (حساب فلكي محلي).
            if (state.nextPrayerName.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPrayerTimes() }
                        .background(
                            color = theme.primary.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = theme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = PrayerCalculationHelper.nextEventTitle(state.nextPrayerName),
                            color = theme.textPrimary,
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = PrayerCalculationHelper.nextEventTimeLabel(state.nextPrayerName, state.nextPrayerTime),
                            color = theme.textSecondary,
                            fontFamily = CairoFont,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = state.nextPrayerCountdown,
                        color = theme.primary,
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }

            // آية اليوم (من uthmani.json نفسه عبر QuranDataProvider).
            state.verseOfDay?.let { verse ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = Translator.tr("آية اليوم"),
                        color = theme.primary,
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = verse.verseText,
                        color = theme.textPrimary,
                        fontFamily = AmiriFont,
                        fontSize = 19.sp,
                        lineHeight = 32.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = Translator.trf("سورة {0} • الآية {1}", verse.surahName, verse.verseNumber),
                        color = theme.textSecondary,
                        fontFamily = CairoFont,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // حديث اليوم (من مستودع الحديث اليومي الموحّد — نفسه الذي
            // يقرؤه إشعار اليوم، فلا حديثان مختلفان بذات التسمية).
            state.hadithOfDay?.let { hadith ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = Translator.tr("حديث اليوم"),
                        color = theme.primary,
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = hadith.title,
                        color = theme.textPrimary,
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = hadith.text,
                        color = theme.textPrimary,
                        fontFamily = AmiriFont,
                        fontSize = 16.sp,
                        lineHeight = 28.sp
                    )
                    Text(
                        text = hadith.source,
                        color = theme.textSecondary,
                        fontFamily = CairoFont,
                        fontSize = 12.sp
                    )
                    // ومضة الفائدة نفسها التي يحملها إشعار اليوم.
                    if (hadith.benefit.isNotBlank()) {
                        Text(
                            text = Translator.trf("ومضة: {0}", hadith.benefit),
                            color = theme.textSecondary,
                            fontFamily = CairoFont,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }

            // هدف اليوم: صلاة + أذكار + ورد، مع زر تأكيد أداء الصلاة.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Translator.tr("هدف اليوم"),
                        color = theme.textPrimary,
                        fontFamily = CairoFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = Translator.trf("{0} من 3", state.goalDoneCount),
                        color = theme.textSecondary,
                        fontFamily = CairoFont,
                        fontSize = 12.sp
                    )
                }
                LinearProgressIndicator(
                    progress = { state.goalProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = theme.primary,
                    trackColor = theme.primary.copy(alpha = 0.15f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeGoalChip(
                        label = Translator.tr("الصلاة"),
                        done = state.prayedToday,
                        modifier = Modifier.weight(1f),
                        // review-r13: كان الشريحة الوحيدة بلا نقر بين أخواتها
                        // (الأذكار والورد يفتحان قسميهما) — الآن تفتح المواقيت.
                        onClick = onOpenPrayerTimes
                    )
                    HomeGoalChip(
                        label = Translator.tr("الأذكار"),
                        done = state.azkarDone,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenAzkar
                    )
                    HomeGoalChip(
                        label = Translator.tr("الورد"),
                        done = state.wirdDone,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenMishkatHub
                    )
                }
                if (!state.prayedToday) {
                    OutlinedButton(
                        onClick = { state.confirmPrayerDone() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(Translator.tr("تأكيد أداء الصلاة"), fontFamily = CairoFont, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    // review-r13: التأكيد كان بلا تراجع — ضغطة خاطئة تُحبس
                    // ليوم كامل. الآن النص نفسه زر تراجع.
                    TextButton(
                        onClick = { state.unconfirmPrayerDone() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF86D6A6))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = Translator.tr("تم تأكيد أداء الصلاة لهذا اليوم — اضغط للتراجع"),
                            color = Color(0xFF86D6A6),
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeGoalChip(
    label: String,
    done: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val theme = QabasTheme.current
    val chipModifier = if (onClick != null) modifier.clickable { onClick() } else modifier
    Row(
        modifier = chipModifier
            .background(
                color = if (done) Color(0xFF86D6A6).copy(alpha = 0.18f)
                else theme.primary.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) Color(0xFF86D6A6) else theme.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = theme.textPrimary,
            fontFamily = CairoFont,
            fontSize = 13.sp,
            fontWeight = if (done) FontWeight.Bold else FontWeight.Medium
        )
    }
}

/** صف «أكمل من حيث توقفت»: آخر مشروع + أذكار اليوم + تسبيح + آخر قراءة. */
@Composable
fun HomeContinueRow(
    state: HomeTodayState,
    onOpenMishkatHub: () -> Unit = {},
    onOpenAzkar: () -> Unit = {},
    onOpenMushaf: (Int, Int, Int?) -> Unit = { _, _, _ -> onOpenMishkatHub() },
    modifier: Modifier = Modifier
) {
    val theme = QabasTheme.current
    val lastRead = state.lastRead
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = Translator.tr("أكمل من حيث توقفت"),
            color = theme.textPrimary,
            fontFamily = CairoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            item {
                if (lastRead != null) {
                    HomeContinueChip(
                        icon = Icons.Default.MenuBook,
                        title = state.lastReadLabel ?: state.wirdLabel,
                        subtitle = Translator.tr("أكمل من حيث توقفت"),
                        onClick = { onOpenMushaf(lastRead.surah, lastRead.ayah, lastRead.page) }
                    )
                } else {
                    HomeContinueChip(
                        icon = Icons.Default.MenuBook,
                        title = state.wirdLabel,
                        subtitle = Translator.tr("القرآن الكريم"),
                        onClick = onOpenMishkatHub
                    )
                }
            }
            item {
                HomeContinueChip(
                    icon = Icons.Default.AutoStories,
                    title = if (state.azkarDone) Translator.tr("أذكار اليوم مكتملة")
                    else if (state.morningAzkarDone || state.eveningAzkarDone) Translator.tr("أذكار اليوم جزئياً")
                    else Translator.tr("أذكار اليوم"),
                    subtitle = Translator.tr("الصباح والمساء"),
                    onClick = onOpenAzkar
                )
            }
            // العدّاد التراكمي المشترك بلا سقف (مشكاة/حسنات)؛ المقام 33 هدف
            // الدورة الواحدة لا المجموع الكلي — بعد 33 نقرة كان العرض
            // «127 / 33» كاذباً. الآن يُعرض موضع النقرة داخل دورتها الحالية
            // وعدد الدورات المكتملة، دون تغيير العدّاد نفسه.
            val tasbeehCycles = state.tasbeehCount / 33
            val tasbeehInCycle = state.tasbeehCount % 33
            val tasbeehTitle = when {
                tasbeehCycles == 0 -> Translator.trf("التسبيح: {0} / 33", state.tasbeehCount)
                tasbeehInCycle == 0 -> Translator.tr("التسبيح: 33 / 33")
                else -> Translator.trf("التسبيح: {0} / 33", tasbeehInCycle)
            }
            val tasbeehSubtitle = if (tasbeehCycles > 0) {
                Translator.trf("دورة مكتملة {0} — اضغط للزيادة", tasbeehCycles)
            } else {
                Translator.tr("اضغط للزيادة")
            }
            item {
                HomeContinueChip(
                    icon = Icons.Default.Fingerprint,
                    title = tasbeehTitle,
                    subtitle = tasbeehSubtitle,
                    onClick = { state.incrementTasbeeh() }
                )
            }
        }
    }
}

@Composable
private fun HomeContinueChip(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val theme = QabasTheme.current
    AppleCard(modifier = Modifier.width(220.dp).clickable { onClick() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = theme.primary, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontFamily = CairoFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = theme.textSecondary,
                    fontFamily = CairoFont,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ==========================================================================
// البحث العام
// ==========================================================================

private data class HomeSearchResults(
    val quran: List<QuranVerseDetail> = emptyList(),
    val hadith: List<SahihHadithItem> = emptyList(),
    val library: List<IslamicLibraryRepository.LibrarySearchResult> = emptyList()
) {
    val isEmpty: Boolean
        get() = quran.isEmpty() && hadith.isEmpty() && library.isEmpty()
}

/**
 * بحث عام حقيقي: تأخير 350ms، حد أدنى حرفان، نتائج مجمّعة (حد 4 لكل مجموعة).
 * - قرآن عبر QuranDataProvider.searchVerses (يحتاج 3 أحرف فأكثر حسب المزوّد)،
 *   بعد ضمان تحميل النص العثماني أولاً — وإلا وجد البحث السريع الفهرس
 *   فارغاً فأعاد صفر نتائج قرآنية صامتاً.
 * - حديث عبر SahihHadithsRepository (القائمة المنقّاة المحلية، مطابقة مطبَّعة).
 * - مكتبة عبر IslamicLibraryRepository.searchBooks — بحث نصي كامل مطبَّع
 *   (لا مرشّح خام مكرر على 4 حقول فقط كان يفوّت المطابقات داخل المقاطع
 *   والمطابقات مع اختلاف التشكيل/الهمزة).
 * الروابط العميقة 3 دوال اختيارية افتراضها فتح القسم المالك؛ الربط الحقيقي
 * لصفحة محددة عمل في AppNavigation (خارج نطاق ملفات الرئيسية).
 */
@Composable
fun HomeGlobalSearch(
    onOpenQuranVerse: (Int, Int) -> Unit = { _, _ -> },
    onOpenHadith: (String) -> Unit = {},
    onOpenLibraryBook: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val theme = QabasTheme.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(HomeSearchResults()) }
    var hasSearched by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            results = HomeSearchResults()
            hasSearched = false
            isSearching = false
            return@LaunchedEffect
        }
        delay(350L)
        isSearching = true
        val found = withContext(Dispatchers.IO) {
            runCatching { searchHomeContent(context, trimmed) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
                ?: HomeSearchResults()
        }
        results = found
        hasSearched = true
        isSearching = false
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(Translator.tr("ابحث في القرآن والحديث والمكتبة…"), fontFamily = CairoFont) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = Translator.tr("مسح البحث"))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        // استعلام من حرفين لا يبحث في القرآن أبداً (المزوّد يشترط 3) —
        // يُقال ذلك صراحة بدل غياب المجموعة صامتاً.
        if (query.trim().length == 2) {
            Text(
                Translator.tr("البحث في القرآن يحتاج 3 أحرف فأكثر."),
                color = theme.textSecondary,
                fontFamily = CairoFont,
                fontSize = 11.sp
            )
        }

        if (isSearching) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(Translator.tr("جارٍ البحث…"), color = theme.textSecondary, fontFamily = CairoFont, fontSize = 12.sp)
            }
        } else if (hasSearched && results.isEmpty) {
            Text(
                text = Translator.trf("لا توجد نتائج مطابقة لـ «{0}»", query.trim()),
                color = theme.textSecondary,
                fontFamily = CairoFont,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        } else if (hasSearched) {
            if (results.quran.isNotEmpty()) {
                HomeSearchGroup(title = Translator.trf("القرآن الكريم ({0})", results.quran.size)) {
                    results.quran.forEach { verse ->
                        HomeSearchRow(
                            title = verse.verseText,
                            subtitle = Translator.trf("سورة {0} • الآية {1}", verse.surahName, verse.verseNumber),
                            onClick = { onOpenQuranVerse(verse.surahNumber, verse.verseNumber) }
                        )
                    }
                }
            }
            if (results.hadith.isNotEmpty()) {
                HomeSearchGroup(title = Translator.trf("الحديث ({0})", results.hadith.size)) {
                    results.hadith.forEach { hadith ->
                        HomeSearchRow(
                            title = hadith.title,
                            subtitle = hadith.reference,
                            onClick = { onOpenHadith(hadith.id) }
                        )
                    }
                }
            }
            if (results.library.isNotEmpty()) {
                HomeSearchGroup(title = Translator.trf("المكتبة ({0})", results.library.size)) {
                    results.library.forEach { result ->
                        HomeSearchRow(
                            title = result.book.title,
                            subtitle = result.matchPreview.ifBlank { result.book.authorName },
                            onClick = { onOpenLibraryBook(result.book.id) }
                        )
                    }
                }
            }
        }
    }
}

private suspend fun searchHomeContent(context: Context, query: String): HomeSearchResults {
    // قرآن: المزوّد يحتاج 3 أحرف فأكثر؛ دونها تبقى المجموعة فارغة.
    // يُضمَن تحميل النص أولاً: بحث سريع بعد فتح الرئيسية كان يجد
    // versesMap فارغاً فيعيد صفر نتائج قرآنية دون أي تفسير.
    val quranResults = if (query.length >= 3) {
        runCatching { QuranDataProvider.ensureQuranLoaded(context) }.getOrNull()
        runCatching { QuranDataProvider.searchVerses(query, limit = 4) }.getOrNull().orEmpty()
    } else {
        emptyList()
    }
    val hadithResults = runCatching {
        SahihHadithsRepository.searchHadiths(null, null, query).take(4)
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull().orEmpty()
    // مكتبة: بحث نصي كامل مطبَّع من المستودع نفسه — لا مرشّح خام مكرر.
    // نتيجة واحدة لكل مقطع مطابق؛ تُميَّز الكتب وتُؤخذ 4.
    val libraryResults = runCatching {
        IslamicLibraryRepository.searchBooks(query, limit = 20)
            .distinctBy { it.book.id }
            .take(4)
    }.getOrNull().orEmpty()

    return HomeSearchResults(
        quran = quranResults,
        hadith = hadithResults,
        library = libraryResults,
    )
}


@Composable
private fun HomeSearchGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = QabasTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = theme.primary,
            fontFamily = CairoFont,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        AppleCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun HomeSearchRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val theme = QabasTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = theme.textPrimary,
                fontFamily = CairoFont,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = theme.textSecondary,
                    fontFamily = CairoFont,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
