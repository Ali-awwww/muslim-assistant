package com.qabas.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * القرّاء v1.4.2 (222): مسبار مصدر-ثابت — كل قارئ في القائمة مجلد
 * EveryAyah تحقق منه برأس HTTP حي (001001.mp3 + 002255.mp3 → 200)
 * وتأكيد GET جزئي (206 + audio/mpeg) قبل إضافته. هذا الاختبار يمنع
 * إضافة مجلد غير موثّق أو حذف قارئ بصمت: العدد 24 والهويات فريدة
 * ولا مجلد من قائمة 404 المعروفة حاضر. (الأساس 14 لا 15 — «15» في
 * التكليف عدّت إعلان data class نفسه؛ العدّ هنا باستدعاءات
 * QuranReciterInfo("…") فقط.)
 */
class QuranReciterTest {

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

    @Test
    fun `reciter list has 24 entries with unique ids and no known dead folder`() {
        val source = File(
            projectDir(),
            "app/src/main/java/com/qabas/app/QuranAudioService.kt"
        ).readText()
        val entries = Regex("""QuranReciterInfo\("([^"]+)",\s*"[^"]+",\s*"([^"]+)"\)""")
            .findAll(source).toList()
        assertEquals("reciter count must be 24 (14 + 10 verified in v1.4.2)", 24, entries.size)
        val ids = entries.map { it.groupValues[1] }
        assertEquals("reciter ids must be unique", ids.size, ids.toSet().size)
        val folders = entries.map { it.groupValues[2] }
        assertEquals("reciter folders must be unique", folders.size, folders.toSet().size)
        // مجلدات أعادت 404 حياً في 2026-12-04 — يجب ألا تظهر أبداً.
        val knownDead = listOf(
            "Ahmed_ibn_Ali_al-Ajamy_128kbps", "Ahmed_ibn_Ali_al-Ajamy_64kbps",
            "Abdul_Basit_Mujawwad_192kbps", "MaherAlMuaiqly64kbps",
            "Maher_Al_Muaiqly_64kbps", "Abdullah_Awad_al-Juhani_128kbps",
            "Abdullah_Awad_al-Juhani_64kbps", "Nasser_Al_Qatami_128kbps",
            "Nasser_Al_Qatami_64kbps", "Hani_ar-Rifai_192kbps",
            "Hani_ar-Rifai_64kbps", "Khalifa_Al_Tunaiji_64kbps",
            "Ahmad_Saud_64kbps", "AbdulWadood_Haneef_64kbps",
            "Muhammad_Luhaidan_64kbps"
        )
        for (dead in knownDead) {
            assertFalse("dead folder must not be listed: $dead", folders.contains(dead))
        }
        // القراء العشرة الجدد (222) حاضرون بهوياتهم.
        val newIds = listOf(
            "husary_mujawwad", "minshawy_mujawwad", "ali_jaber",
            "yasser_dussary", "abdul_kareem", "aziz_alili", "fares_abbad",
            "ali_suesy", "sahl_yassin", "basfar64"
        )
        for (id in newIds) {
            assertTrue("new reciter missing: $id", ids.contains(id))
        }
    }
}
