package com.qabas.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * صدق السحابة v1.4.2 (F1/F2/F3/F6/F7 + 224/225/242/214): مسبار انحدار
 * على نمط TranslatorCoverageTest — يفحص الشجرة المصدرية عبر
 * projectDir()، لا يشغّل Compose. يثبت أن بطاقات «متصل» الزائفة
 * المتبقية صارت «محلي»، وأن رابط لوحة Supabase المحذوفة أُزيل من دليل
 * Google، وأن سير العمل لم يعد يحاول الوصول إلى المشروع المحذوف، وأن
 * اسم الإصدار صار عربياً — وأن Toastَي النشر (225) صارا محليين
 * صادقين، وأن حوار مساعدة SQL الميت (242) حُذف، وأن مثال تسجيل
 * الدخول (214) صار محايداً.
 *
 * ملاحظة منهجية: بعض السلاسل الزائفة مقتبسة حرفياً في تعليقات التوضيح
 * داخل الملفات المُصلحة نفسها، لذا تأخذ كل تأكيدات الغياب هنا مقاطع
 * كودية دقيقة (سطر كامل أو استدعاء) لا السلسلة العارية — فالتعليق وحده
 * لا يعرض شيئاً للمستخدم ولا يُحسب استعمالاً.
 */
class CloudHonestyTest {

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

    private fun workflow(relativePath: String): String =
        File(projectDir(), relativePath).readText()

    @Test
    fun `profile screen badge never claims a cloud connection`() {
        val source = mainSource("app/src/main/java/com/qabas/app/ProfileScreen.kt")
        assertFalse("Profile still claims a synced cloud account", source.contains("حسابك متصل ومزامن مع السحابة"))
        assertFalse("Profile still uses the CloudDone icon", source.contains("Icons.Default.CloudDone"))
        assertFalse("Profile still reads the local-config check for the badge", source.contains("isSupabaseActive"))
        assertTrue("Profile badge must say محلي", source.contains("\"محلي\""))
        assertTrue("Profile badge must use the CloudOff icon", source.contains("Icons.Default.CloudOff"))
    }

    @Test
    fun `scholar lectures sheet is always local and toasts the real sync outcome`() {
        val source = mainSource("app/src/main/java/com/qabas/app/ScholarLecturesSheet.kt")
        assertFalse(
            "Lectures sheet still claims a connected Supabase cloud",
            source.contains("if (SupabaseServices.isSupabaseAvailable) \"سحابة Supabase متصلة للجميع\"")
        )
        assertFalse("Lectures sheet still promises cloud publishing", source.contains("أي إضافة تنشر سحابياً ليراها الجميع"))
        assertTrue("Lectures sheet must show the local mode", source.contains("الوضع المحلي (Offline)"))
        assertTrue("Lectures sheet must say additions stay on-device", source.contains("الإضافات تُحفظ على جهازك"))
        assertTrue("Lectures sheet must toast the honest failure outcome", source.contains("تعذرت المزامنة بالسحابة — تم الحفظ محلياً"))
        assertTrue("Lectures sheet keeps the success toast for a real sync", source.contains("تمت المزامنة مع سحابة Supabase بنجاح"))
    }

    @Test
    fun `scholar sync reports whether the cloud was really reached`() {
        val source = mainSource("app/src/main/java/com/qabas/app/ScholarPreferences.kt")
        assertTrue("syncLecturesFromCloud must return Pair(data, cloudReached)", source.contains("Pair<List<ScholarLecture>, Boolean>"))
        assertTrue("syncProposalsFromCloud must return Pair(data, cloudReached)", source.contains("Pair<List<LectureProposal>, Boolean>"))
        assertTrue("sync must be gated on the live Database.ping() probe", source.contains("Database.ping()"))
    }

    @Test
    fun `service availability registry never labels Supabase as connected`() {
        val source = mainSource("app/src/main/java/com/qabas/app/ServiceAvailabilityRegistry.kt")
        assertFalse("Registry still labels Supabase متصل from a config check", source.contains("modeLabel = if (isSupabaseReady()) \"متصل\""))
        assertTrue("Registry must say the config is local-only", source.contains("مُهيأ محلياً — بلا تحقق من الاتصال"))
    }

    @Test
    fun `google setup guide has no dead supabase dashboard link and points at firebase`() {
        val source = mainSource("app/src/main/java/com/qabas/app/GoogleAuthComponents.kt")
        assertFalse("Guide still links the deleted Supabase dashboard", source.contains("Uri.parse(\"https://supabase.com/dashboard"))
        assertFalse("Guide still builds the dead-project callback URL", source.contains("val callbackUrl"))
        assertFalse("Guide still offers the dead dashboard button", source.contains("فتح Supabase Dashboard"))
        assertFalse("Guide still carries the Supabase auth protocol tag", source.contains("SUPABASE_AUTH_V2"))
        assertTrue("Guide must name Firebase Auth as the direction", source.contains("الاتجاه المعتمد هو Firebase Auth"))
        assertTrue("Guide must not claim Auth is enabled", source.contains("لم تُفعَّل المصادقة"))
    }

    @Test
    fun `workflow no longer attempts the deleted supabase project and titles the release in arabic`() {
        val source = workflow(".github/workflows/android-ci.yml")
        assertFalse("Workflow still signs in to the deleted Supabase publisher", source.contains("      - name: Sign in Supabase publisher"))
        assertFalse("Workflow still publishes release metadata to Supabase", source.contains("      - name: Publish release metadata to Supabase"))
        assertFalse("Workflow still calls the Supabase auth endpoint", source.contains("/auth/v1/token"))
        assertFalse("Workflow still calls the Supabase publish RPC", source.contains("/rest/v1/rpc/publish_qabas_app_update"))
        assertTrue("Release title must be the Arabic app name", source.contains("--title \"مساعد المسلم v\${VERSION_NAME}\""))
        assertFalse("Release title must not say Qabas Studio", source.contains("--title \"Qabas Studio"))
    }

    @Test
    fun `codeql setup-gradle is upgraded and the deprecated cleanup flag is gone`() {
        val source = workflow(".github/workflows/codeql.yml")
        assertTrue("codeql must use setup-gradle@v5", source.contains("setup-gradle@v5"))
        assertFalse("codeql must not use the deprecated gradle-home-cache-cleanup flag", source.contains("gradle-home-cache-cleanup: true"))
    }

    @Test
    fun `permissions hub no longer promises a camera or a production studio`() {
        val source = mainSource("app/src/main/java/com/qabas/app/AppPermissionsHubScreen.kt")
        assertFalse("Hub privacy text still promises the camera in a production studio", source.contains("داخل استوديو الإنتاج"))
        assertFalse("Hub readiness text still promises camera operation", source.contains("تشغيل الكاميرا، وميكروفون الاستوديو"))
    }

    @Test
    fun `lecture save toasts never claim a cloud publish`() {
        val source = mainSource("app/src/main/java/com/qabas/app/ScholarLecturesSheet.kt")
        assertFalse("Dev-add toast still claims a cloud publish", source.contains("Toast.makeText(context, \"تم نشر الدرس المعتمد بنجاح\""))
        assertFalse("Proposal toast still promises a cloud save", source.contains("Toast.makeText(context, \"بارك الله فيك، تم إرسال مقترح الدرس بنجاح وسيحفظ سحابياً\""))
        assertTrue("Dev-add toast must say the lecture was saved on-device", source.contains("Toast.makeText(context, \"تم حفظ الدرس المعتمد على جهازك\""))
        assertTrue("Proposal toast must say the proposal was saved on-device", source.contains("Toast.makeText(context, \"بارك الله فيك، حُفظ مقترح الدرس على جهازك\""))
    }

    @Test
    fun `dead scholar sql help dialog is gone`() {
        val source = mainSource("app/src/main/java/com/qabas/app/ScholarLecturesSheet.kt")
        assertFalse("SQL help dialog function still exists", source.contains("fun SupabaseSqlHelpDialog("))
        assertFalse("SQL help dialog state still exists", source.contains("showSqlHelpDialog"))
        assertFalse("Scholar SQL schema constant still exists", source.contains("const val SUPABASE_SCHOLAR_SQL"))
        assertFalse("Sheet still links supabase.com anywhere", source.contains("supabase.com"))
    }

    @Test
    fun `login placeholder uses neutral examples only`() {
        val source = mainSource("app/src/main/java/com/qabas/app/LoginScreen.kt")
        assertFalse("Login placeholder still shows fake-looking account numbers", source.contains("\"example@example.com أو 000001 أو USR-8291\""))
        assertTrue("Login placeholder must use the neutral examples", source.contains("\"example@example.com أو qbs_user\""))
    }

    @Test
    fun `version fallback is 1_4_2`() {
        val source = mainSource("app/build.gradle.kts")
        assertTrue("versionName fallback must be 1.4.2", source.contains("?: \"1.4.2\""))
        assertFalse("versionName fallback must not still be 1.4.1", source.contains("?: \"1.4.1\""))
    }
}
