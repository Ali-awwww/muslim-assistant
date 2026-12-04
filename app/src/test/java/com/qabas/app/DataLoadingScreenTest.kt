package com.qabas.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * شاشة التحميل — لا خطوة سحابة وهمية (v1.4.1 §14).
 *
 * العيب الذي بلّغ عنه علي من هاتفه: شاشة التحميل كانت تعرض خطوة
 * «مزامنة السحابة والتحقق الأمني» وتعلن نجاحها بعلامة خضراء (78%)
 * بينما مشروع Supabase محذوف أصلاً — فالخطوة لم تفعل شيئاً حقيقياً
 * (isSupabaseAvailable فحص إعدادات محلي فقط، وDatabase.ping() يبتلع
 * الفشل). هذا الاختبار يفحص الشجرة المصدرية نفسها (على نمط
 * TranslatorCoverageTest) ويفشل على كود v1.4.0 وينجح على الإصلاح:
 * لا خطوة سحابة في DataLoadingScreen، ولا أي استدعاء Supabase في
 * مسار الإطلاق، ولا باقٍ لأي مستدعٍ لدوال مزامنة الدور المحذوفة،
 * وبطاقة السحابة في الإعدادات وشاشة الدخول لا تدّعيان اتصالاً.
 */
class DataLoadingScreenTest {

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

    private fun mainSource(name: String): String =
        File(projectDir(), "app/src/main/java/com/qabas/app/$name").readText()

    @Test
    fun `loading screen has exactly two honest steps and no cloud step`() {
        val source = mainSource("DataLoadingScreen.kt")
        assertFalse("Cloud sync step title must be gone", source.contains("مزامنة السحابة"))
        assertFalse("No Supabase reference may remain on the loading screen", source.contains("Supabase"))
        assertFalse("CloudDownload icon of the removed step must be gone", source.contains("CloudDownload"))
        assertFalse("Fake 78% progress of the removed step must be gone", source.contains("0.78f"))
        // Call sites pass a string title first; the `data class LoadStep(val …)`
        // declaration itself also contains "LoadStep(", so count `LoadStep("` only.
        val steps = Regex("LoadStep\\(\"").findAll(source).count()
        assertEquals("Only local init + content load remain", 2, steps)
        assertTrue(source.contains("تهيئة الخدمات المحلية والنظام"))
        assertTrue(source.contains("تحميل المحتوى الإسلامي"))
    }

    @Test
    fun `launch path makes no Supabase call`() {
        val source = mainSource("DataLoadingScreen.kt")
        assertFalse(source.contains("syncAdminClaim"))
        assertFalse(source.contains("refreshVerifiedRole"))
        assertFalse(source.contains("Database.ping"))
        assertFalse(source.contains("tryInitFromSavedConfig"))
        assertFalse(source.contains("CloudServices"))
    }

    @Test
    fun `no remaining caller of the deleted role-refresh functions in main or test`() {
        val root = projectDir()
        val forbidden = listOf(
            "syncAdminClaim",
            "refreshVerifiedRole",
            "refreshAuthenticatedRole",
            "tryInitFromSavedConfig"
        )
        val offenders = mutableListOf<String>()
        for (base in listOf("app/src/main", "app/src/test")) {
            File(root, base).walkTopDown()
                .filter { it.isFile && it.name.endsWith(".kt") && it.name != "DataLoadingScreenTest.kt" }
                .forEach { file ->
                    val text = file.readText()
                    for (symbol in forbidden) {
                        if (text.contains(symbol)) {
                            offenders += "${file.relativeTo(root)}: $symbol"
                        }
                    }
                }
        }
        assertTrue("Dead role-refresh callers remain: $offenders", offenders.isEmpty())
    }

    @Test
    fun `settings cloud card never claims a connection`() {
        val source = mainSource("ComprehensiveSettingsSections.kt")
        assertFalse("Settings card must never show the connected badge", source.contains("متصل"))
        assertFalse("CloudDone icon of the fake connected badge must be gone", source.contains("CloudDone"))
        assertTrue("Badge must show the honest local state", source.contains("\"محلي\""))
    }

    @Test
    fun `login screen keeps guest login and drops the fake cloud badge`() {
        val source = mainSource("LoginScreen.kt")
        assertFalse(source.contains("متصل بالسحابة"))
        assertFalse(source.contains("syncAdminClaim"))
        assertTrue("Guest login entry must stay", source.contains("الدخول السريع كضيف للمعاينة"))
        assertTrue("Guest mode must still be emitted", source.contains("emitGuestMode"))
        assertTrue("Email confirmation state check must stay", source.contains("refreshEmailConfirmationState"))
    }
}
