package com.qabas.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

/**
 * دقة المواقيت v1.4.2 (217): اختبار وحدة حقيقي (JVM) لا مصدر-ثابت —
 * المسارات المفحوصة هنا (`calculatePrayerTimes` و`timeZoneFor` و
 * `CalculationMethod`) لا تلمس أي API أندرويد، فتعمل على JVM مباشرة.
 *
 * يثبت: (1) زوايا الطرق الخمس الجديدة مطابقة للجداول المنشورة، والست
 * القديمة لم تتغير؛ (2) التوقيت الصيفي مطبَّق فعلاً (لندن/نيويورك:
 * الإزاحة الشتوية ≠ الصيفية) وأن الأوقات متسلسلة في الشتاء والصيف؛
 * (3) تعديل ±دقائق يزيح الصلاة المطلوبة فقط بالمقدار نفسه تماماً؛
 * (4) ربط المفاتيح والمدن الافتراضية وGPS موجود في المصدر (فحص
 * مصدر-ثابت على نمط TranslatorCoverageTest — الربط نفسه يقرأ
 * SharedPreferences فيحتاج Context فلا يُختبَر تنفيذياً هنا).
 */
class PrayerAccuracyTest {

    private fun projectDir(): File {
        var directory: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (directory != null) {
            if (File(directory, "app/src/main/java/com/qabas/app/Translator.kt").isFile) {
                return directory
            }
            directory = directory.parentFile
        }
        throw AssertionError("Project root not found from user.dir")
    }

    private fun mainSource(relativePath: String): String =
        File(projectDir(), relativePath).readText()

    /** تقويم UTC ثابت في ظهر يوم معين — حتمي لا يعتمد على «الآن». */
    private fun utcNoon(year: Int, month: Int, day: Int): Calendar =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(year, month, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

    private fun london() = CityLocation("لندن", "London", "المملكة المتحدة", 51.5074, -0.1278, 0.0, CalculationMethod.ISNA, "Europe/London")
    private fun newYork() = CityLocation("نيويورك", "New York", "الولايات المتحدة", 40.7128, -74.0060, -5.0, CalculationMethod.ISNA, "America/New_York")
    private fun makkah() = CityLocation("مكة المكرمة", "Makkah", "السعودية", 21.4225, 39.8262, 3.0, CalculationMethod.UMM_AL_QURA, "Asia/Riyadh")

    private fun minutesOf(hhmm: String): Int {
        val parts = hhmm.split(":")
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    @Test
    fun `new methods carry the published angles and old methods are untouched`() {
        // الخمس الجديدة (217) — مطابقة لجدولي QiblaFind وMuslimtify وadhan.
        assertEquals(18.0, CalculationMethod.DIYANET.fajrAngle, 0.0)
        assertEquals(17.0, CalculationMethod.DIYANET.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.DIYANET.ishaIntervalMinutes)
        assertEquals(18.0, CalculationMethod.KUWAIT.fajrAngle, 0.0)
        assertEquals(17.5, CalculationMethod.KUWAIT.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.KUWAIT.ishaIntervalMinutes)
        assertEquals(18.0, CalculationMethod.QATAR.fajrAngle, 0.0)
        assertEquals(0.0, CalculationMethod.QATAR.ishaAngle, 0.0)
        assertEquals(90, CalculationMethod.QATAR.ishaIntervalMinutes)
        assertEquals(20.0, CalculationMethod.SINGAPORE.fajrAngle, 0.0)
        assertEquals(18.0, CalculationMethod.SINGAPORE.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.SINGAPORE.ishaIntervalMinutes)
        assertEquals(18.0, CalculationMethod.MOON_SIGHTING.fajrAngle, 0.0)
        assertEquals(18.0, CalculationMethod.MOON_SIGHTING.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.MOON_SIGHTING.ishaIntervalMinutes)
        // الست القديمة — لم تتغير (أي تعديل عرضي هنا يكسر مواقيت قائمة).
        assertEquals(18.5, CalculationMethod.UMM_AL_QURA.fajrAngle, 0.0)
        assertEquals(0.0, CalculationMethod.UMM_AL_QURA.ishaAngle, 0.0)
        assertEquals(90, CalculationMethod.UMM_AL_QURA.ishaIntervalMinutes)
        assertEquals(19.5, CalculationMethod.EGYPTIAN.fajrAngle, 0.0)
        assertEquals(17.5, CalculationMethod.EGYPTIAN.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.EGYPTIAN.ishaIntervalMinutes)
        assertEquals(18.0, CalculationMethod.MUSLIM_WORLD_LEAGUE.fajrAngle, 0.0)
        assertEquals(17.0, CalculationMethod.MUSLIM_WORLD_LEAGUE.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.MUSLIM_WORLD_LEAGUE.ishaIntervalMinutes)
        assertEquals(15.0, CalculationMethod.ISNA.fajrAngle, 0.0)
        assertEquals(15.0, CalculationMethod.ISNA.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.ISNA.ishaIntervalMinutes)
        assertEquals(18.0, CalculationMethod.KARACHI.fajrAngle, 0.0)
        assertEquals(18.0, CalculationMethod.KARACHI.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.KARACHI.ishaIntervalMinutes)
        assertEquals(18.2, CalculationMethod.DUBAI.fajrAngle, 0.0)
        assertEquals(18.2, CalculationMethod.DUBAI.ishaAngle, 0.0)
        assertEquals(0, CalculationMethod.DUBAI.ishaIntervalMinutes)
    }

    @Test
    fun `daylight saving is applied through the IANA zone not the fixed offset`() {
        // لندن: GMT شتاءً (+0) وBST صيفاً (+1) — لو استُبدلت المنطقة
        // بإزاحة ثابتة 0.0 لانهار هذا الاختبار (وهو انحدار التوقيت الصيفي).
        val londonZone = PrayerCalculationHelper.timeZoneFor(london())
        assertEquals(0, londonZone.getOffset(utcNoon(2026, Calendar.JANUARY, 15).timeInMillis))
        assertEquals(3_600_000, londonZone.getOffset(utcNoon(2026, Calendar.JULY, 15).timeInMillis))
        // نيويورك: EST (−5) شتاءً وEDT (−4) صيفاً.
        val yorkZone = PrayerCalculationHelper.timeZoneFor(newYork())
        assertEquals(-5 * 3_600_000, yorkZone.getOffset(utcNoon(2026, Calendar.JANUARY, 15).timeInMillis))
        assertEquals(-4 * 3_600_000, yorkZone.getOffset(utcNoon(2026, Calendar.JULY, 15).timeInMillis))
    }

    @Test
    fun `prayer times stay ordered in winter and in summer daylight saving`() {
        val winter = PrayerCalculationHelper.calculatePrayerTimes(
            utcNoon(2026, Calendar.JANUARY, 15), london(), CalculationMethod.MUSLIM_WORLD_LEAGUE,
            includeNextDayFajr = false
        )
        assertTrue("winter fajr < sunrise", minutesOf(winter.fajr) < minutesOf(winter.sunrise))
        assertTrue("winter sunrise < dhuhr", minutesOf(winter.sunrise) < minutesOf(winter.dhuhr))
        assertTrue("winter dhuhr < asr", minutesOf(winter.dhuhr) < minutesOf(winter.asr))
        assertTrue("winter asr < maghrib", minutesOf(winter.asr) < minutesOf(winter.maghrib))
        assertTrue("winter maghrib < isha", minutesOf(winter.maghrib) < minutesOf(winter.isha))
        // تموز: الفجر بزاوية 18° لا تبلغه الشمس في لندن فيعمل احتياطي
        // خطوط العرض العالية — ويجب أن تبقى الأوقات متسلسلة أيضاً.
        val summer = PrayerCalculationHelper.calculatePrayerTimes(
            utcNoon(2026, Calendar.JULY, 15), london(), CalculationMethod.MUSLIM_WORLD_LEAGUE,
            includeNextDayFajr = false
        )
        assertTrue("summer fajr < sunrise", minutesOf(summer.fajr) < minutesOf(summer.sunrise))
        assertTrue("summer sunrise < dhuhr", minutesOf(summer.sunrise) < minutesOf(summer.dhuhr))
        assertTrue("summer dhuhr < asr", minutesOf(summer.dhuhr) < minutesOf(summer.asr))
        assertTrue("summer asr < maghrib", minutesOf(summer.asr) < minutesOf(summer.maghrib))
        assertTrue("summer maghrib < isha", minutesOf(summer.maghrib) < minutesOf(summer.isha))
    }

    @Test
    fun `per prayer minute adjustment shifts only that prayer by exactly that much`() {
        val day = utcNoon(2026, Calendar.DECEMBER, 4)
        val base = PrayerCalculationHelper.calculatePrayerTimes(
            day, makkah(), CalculationMethod.UMM_AL_QURA, includeNextDayFajr = false
        )
        val shifted = PrayerCalculationHelper.calculatePrayerTimes(
            day, makkah(), CalculationMethod.UMM_AL_QURA, includeNextDayFajr = false,
            adjustments = mapOf("fajr" to 5)
        )
        assertEquals("fajr +5 min", 5, minutesOf(shifted.fajr) - minutesOf(base.fajr))
        assertEquals("dhuhr unchanged", minutesOf(base.dhuhr), minutesOf(shifted.dhuhr))
        assertEquals("asr unchanged", minutesOf(base.asr), minutesOf(shifted.asr))
        assertEquals("maghrib unchanged", minutesOf(base.maghrib), minutesOf(shifted.maghrib))
        assertEquals("isha unchanged", minutesOf(base.isha), minutesOf(shifted.isha))
        assertEquals("sunrise is not a prayer and is never adjusted", minutesOf(base.sunrise), minutesOf(shifted.sunrise))
        val ishaEarly = PrayerCalculationHelper.calculatePrayerTimes(
            day, makkah(), CalculationMethod.UMM_AL_QURA, includeNextDayFajr = false,
            adjustments = mapOf("isha" to -10)
        )
        assertEquals("isha -10 min", -10, minutesOf(ishaEarly.isha) - minutesOf(base.isha))
    }

    @Test
    fun `new method keys city defaults and gps mappings are wired in source`() {
        val helper = mainSource("app/src/main/java/com/qabas/app/PrayerCalculationHelper.kt")
        assertTrue("DIYANET key maps", helper.contains("\"DIYANET\", \"TURKEY\" -> CalculationMethod.DIYANET"))
        assertTrue("KUWAIT key maps", helper.contains("\"KUWAIT\" -> CalculationMethod.KUWAIT"))
        assertTrue("QATAR key maps", helper.contains("\"QATAR\" -> CalculationMethod.QATAR"))
        assertTrue("SINGAPORE key maps", helper.contains("\"SINGAPORE\", \"MUIS\" -> CalculationMethod.SINGAPORE"))
        assertTrue("MOON_SIGHTING key maps", helper.contains("\"MOON_SIGHTING\", \"MOONSIGHTING\", \"MSC\" -> CalculationMethod.MOON_SIGHTING"))
        assertTrue("Istanbul defaults to DIYANET", helper.contains("CalculationMethod.DIYANET, \"Europe/Istanbul\""))
        assertTrue("Kuwait defaults to KUWAIT", helper.contains("CalculationMethod.KUWAIT, \"Asia/Kuwait\""))
        assertTrue("Doha defaults to QATAR", helper.contains("CalculationMethod.QATAR, \"Asia/Qatar\""))
        val provider = mainSource("app/src/main/java/com/qabas/app/PrayerLocationProvider.kt")
        assertTrue("GPS TR maps to DIYANET", provider.contains("\"TR\" -> CalculationMethod.DIYANET"))
        assertTrue("GPS KW maps to KUWAIT", provider.contains("\"KW\" -> CalculationMethod.KUWAIT"))
        assertTrue("GPS QA maps to QATAR", provider.contains("\"QA\" -> CalculationMethod.QATAR"))
        assertTrue("GPS SG/MY/ID map to SINGAPORE", provider.contains("\"SG\", \"MY\", \"ID\" -> CalculationMethod.SINGAPORE"))
        // التعديلات تُمرَّر إلى الأذان والعرض معاً — لا إلى أحدهما فقط.
        val alarms = mainSource("app/src/main/java/com/qabas/app/PrayerAlarmManager.kt")
        assertTrue("alarms pass adjustments", alarms.contains("adjustments = adjustments"))
        assertFalse("alarms still compute unadjusted times", alarms.contains("asrShadowFactor = asrShadowFactor)"))
        val screen = mainSource("app/src/main/java/com/qabas/app/PrayerTimesScreen.kt")
        assertTrue("screen passes adjustments", screen.contains("adjustments = prayerAdjustments"))
    }
}
