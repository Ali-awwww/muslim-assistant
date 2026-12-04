package com.qabas.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * ودجت مواقيت الصلاة v1.4.2 (216): مسبار انحدار على نمط
 * TranslatorCoverageTest — يفحص الشجرة المصدرية عبر projectDir()،
 * لا يشغّل Compose ولا AppWidgetManager. يثبت أن الودجت مسجّل في
 * البيان، وأن ملفاته (التخطيط + معلومات الودجت) موجودة، وأنه يقرأ
 * المواقيت من المصدر المحلي نفسه دون أي سحابة، وأن تحديثه مربوط
 * بموعد الصلاة القادمة لا باستيقاظ دوري من النظام.
 */
class PrayerWidgetTest {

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

    @Test
    fun `widget provider is registered in the manifest`() {
        val manifest = mainSource("app/src/main/AndroidManifest.xml")
        assertTrue("Widget provider receiver missing from manifest", manifest.contains("android:name=\".PrayerWidgetProvider\""))
        assertTrue("Widget provider must receive APPWIDGET_UPDATE", manifest.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue("Widget provider must declare its provider info", manifest.contains("android:name=\"android.appwidget.provider\""))
    }

    @Test
    fun `widget info disables system polling`() {
        val infoFile = File(projectDir(), "app/src/main/res/xml/prayer_widget_info.xml")
        assertTrue("Widget info XML missing", infoFile.isFile)
        val info = infoFile.readText()
        assertTrue("Widget must not use updatePeriodMillis polling", info.contains("android:updatePeriodMillis=\"0\""))
        assertTrue("Widget must be a home-screen widget", info.contains("android:widgetCategory=\"home_screen\""))
    }

    @Test
    fun `widget layout shows next prayer and countdown`() {
        val layoutFile = File(projectDir(), "app/src/main/res/layout/prayer_widget.xml")
        assertTrue("Widget layout missing", layoutFile.isFile)
        val layout = layoutFile.readText()
        assertTrue("Widget layout must have a next-prayer view", layout.contains("prayer_widget_next"))
        assertTrue("Widget layout must have a countdown view", layout.contains("prayer_widget_countdown"))
    }

    @Test
    fun `widget reads prayer times locally with no cloud`() {
        val source = mainSource("app/src/main/java/com/qabas/app/PrayerWidgetProvider.kt")
        assertTrue("Widget must read the same local prayer-times source", source.contains("calculatePrayerTimesForUser"))
        assertFalse("Widget must not call any HTTP endpoint", source.contains("http"))
        assertFalse("Widget must not touch Supabase or Firebase", source.contains("Supabase") || source.contains("Firebase"))
    }

    @Test
    fun `widget refresh is anchored to the next prayer time`() {
        val source = mainSource("app/src/main/java/com/qabas/app/PrayerWidgetProvider.kt")
        assertTrue("Widget boundary refresh must derive from millisUntilNextPrayer", source.contains("millisUntilNextPrayer"))
        assertTrue("Widget must use an idle-tolerant alarm for the boundary", source.contains("setAndAllowWhileIdle"))
    }
}
