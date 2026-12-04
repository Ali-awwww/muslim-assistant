package com.qabas.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * تغطية الترجمة (ق33): القاموس الإنجليزي كان منفصلاً عن الواجهة —
 * 460 من 540 مدخلاً بلا أي استعمال، و89% من النصوص المستعملة بلا
 * ترجمة، فيظهر الوضع الإنجليزي عربياً في معظمه، وtr() يعيد النص
 * العربي بصمت عند غياب الترجمة فلا يفشل شيء أبداً.
 * هذا الاختبار يفحص الشجرة المصدرية نفسها ويفشل عند أي انحراف جديد:
 * مفتاح مكرر، أو استدعاء tr() بنص فيه استيفاء ${...}/$var (لا يترجم
 * أبداً — مكانه trf() بقالب {0}...)، أو نص ثابت بلا ترجمة.
 * ملاحظة (v1.4.2، البند 202): مدخلات القاموس بلا مستعمل ثابت لم تعد
 * مسموحة بحرية — كل مفتاح يجب أن يظهر حرفياً خارج Translator.kt أو أن
 * يكون في قائمة المفاتيح الديناميكية الموثقة أدناه (9 مفاتيح فقط بعد تقليم
 * 490 مفتاحاً ميتاً: القاموس 1,044 ← 554). مصادر tr(var) الديناميكية
 * الحية كلها قيم حرفية في الكود (عناوين المشكاة، أسماء كتب التفسير،
 * مفاتيح التنقل) فيلتقطها الفحص الحرفي نفسه؛ فلا مفتاح «ديناميكي» بلا
 * مصدر موثق هنا.
 */
class TranslatorCoverageTest {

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

    private fun dictionaryKeys(translatorSource: String): List<String> {
        val block = Regex(
            """private val dictionaryEn = mapOf\((.*?)\)\s*\n\s*fun tr""",
            RegexOption.DOT_MATCHES_ALL
        ).find(translatorSource)?.groupValues?.get(1)
            ?: throw AssertionError("dictionaryEn block not found in Translator.kt")
        return Regex("""^\s*"((?:[^"\\]|\\.)*)" to """, RegexOption.MULTILINE)
            .findAll(block).map { it.groupValues[1] }.toList()
    }

    /** نص الاستدعاء الكامل مع موازنة الأقواس (يحتمل سلاسل وif/else). */
    private fun scanCall(source: String, openParenIndex: Int): String {
        var depth = 1
        var index = openParenIndex
        var inString = false
        var escaped = false
        while (index < source.length && depth > 0) {
            val c = source[index]
            if (inString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') inString = false
            } else {
                if (c == '"') inString = true
                else if (c == '(') depth++
                else if (c == ')') depth--
            }
            index++
        }
        return source.substring(openParenIndex, index - 1)
    }

    private fun stringLiterals(callBody: String): List<String> =
        // سلسلة عادية (لا خام) لتجنّب غموض """" في السلاسل الخام.
        Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(callBody).map { it.groupValues[1] }.toList()

    @Test
    fun `dictionary has no duplicate keys`() {
        val translator = File(
            projectDir(),
            "app/src/main/java/com/qabas/app/Translator.kt"
        ).readText()
        val keys = dictionaryKeys(translator)
        val duplicates = keys.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        assertTrue("Duplicate dictionary keys: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun `every static tr and trf literal is translated and none is interpolated`() {
        val root = File(projectDir(), "app/src/main/java")
        val translator = File(root, "com/qabas/app/Translator.kt").readText()
        val keys = dictionaryKeys(translator).toSet()
        val interpolated = mutableListOf<String>()
        val missing = mutableListOf<String>()
        var checked = 0
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val source = file.readText()
            Regex("""Translator\.(trf?)\(""").findAll(source).forEach { match ->
                val isTemplate = match.groupValues[1] == "trf"
                val body = scanCall(source, match.range.last + 1)
                var literals = stringLiterals(body)
                if (isTemplate) literals = literals.take(1)
                for (literal in literals) {
                    checked++
                    if (literal.contains('$')) {
                        interpolated.add("${file.name}: $literal")
                    } else if (literal !in keys) {
                        missing.add("${file.name}: $literal")
                    }
                }
            }
        }
        assertTrue("Interpolated tr() literals (use trf instead): $interpolated", interpolated.isEmpty())
        assertTrue("Untranslated literals: $missing", missing.isEmpty())
        assertTrue("Expected hundreds of checked literals, got $checked", checked > 300)
    }

    /** تجريد تعليقات // و/ * * / مع احترام السلاسل العادية والخام. */
    private fun stripComments(source: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < source.length) {
            val c = source[i]
            val next = if (i + 1 < source.length) source[i + 1] else '\u0000'
            if (c == '"' && next == '"' && i + 2 < source.length && source[i + 2] == '"') {
                // سلسلة خام: انسخها كما هي حتى الإغلاق.
                val end = source.indexOf("\"\"\"", i + 3)
                val stop = if (end == -1) source.length else end + 3
                out.append(source.substring(i, stop))
                i = stop
            } else if (c == '"') {
                out.append(c)
                i++
                while (i < source.length) {
                    val sc = source[i]
                    out.append(sc)
                    if (sc == '\\' && i + 1 < source.length) {
                        out.append(source[i + 1])
                        i += 2
                    } else if (sc == '"') {
                        i++
                        break
                    } else {
                        i++
                    }
                }
            } else if (c == '/' && next == '/') {
                while (i < source.length && source[i] != '\n') i++
            } else if (c == '/' && next == '*') {
                val end = source.indexOf("*/", i + 2)
                i = if (end == -1) source.length else end + 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    @Test
    fun `every dictionary key has a static use or is a documented dynamic key`() {
        val root = File(projectDir(), "app/src/main/java")
        val translatorFile = File(root, "com/qabas/app/Translator.kt")
        val keys = dictionaryKeys(translatorFile.readText())
        // v1.4.2 (البند 202): المفاتيح التسعة الوحيدة بلا استعمال حرفي في
        // main، وكلها محفوظة عمداً مع سبب موثق — لا يُضاف مفتاح هنا بلا سبب:
        // - حديث «الكلمة الطيبة صدقة»: نص شرعي معياري حُفظ عمداً (v1.4.1 §202).
        // - عبارتا الذكر: نصان معياريان قد يردان كقيم بيانات.
        // - سلاسل إذن الميكروفون الأربع: مجاورة لاختبار الميكروفون الحي (v1.4.1 §202).
        // - «الخيارات المتقدمة»: كلمة واجهة عامة حُفظت عمداً (v1.4.1 §202).
        // - قالب «تم اختيار {0} صور بنجاح ✓»: قالب اختبار trf نفسه في هذا
        //   الملف (يُثبت ترجمته الإنجليزية) — استعماله في test لا main.
        // ملاحظة: القيم هنا بصيغتها الخام كما في Translator.kt (\\n حرفان لا سطر جديد).
        val documentedDynamicKeys = setOf(
            "إن الكلمة الطيبة صدقة، كما علمنا نبينا الكريم ﷺ، وهي مفتاح للقلوب ومغلاق للشرور.\\n",
            "لا إِلَهَ إِلا اللَّهُ",
            "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ",
            "تعذر بدء الميكروفون",
            "يلزم السماح بالميكروفون للتسجيل الصوتي",
            "يلزم إذن الميكروفون لتسجيل الصوت",
            "يلزم إذن الميكروفون للتسجيل الصوتي",
            "الخيارات المتقدمة",
            "تم اختيار {0} صور بنجاح ✓"
        )
        val used = mutableSetOf<String>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "Translator.kt" }.forEach { file ->
            val stripped = stripComments(file.readText())
            for (key in keys) {
                if (key !in used && stripped.contains(key)) used.add(key)
            }
        }
        val unexplained = keys.filter { it !in used && it !in documentedDynamicKeys }
        assertTrue("Dictionary keys with no static use and no documented dynamic source: $unexplained", unexplained.isEmpty())
        val stale = documentedDynamicKeys.filter { it in used }
        assertTrue("Documented-dynamic keys that now have a static use (remove from the allowlist): $stale", stale.isEmpty())
        val unknown = documentedDynamicKeys.filter { it !in keys }
        assertTrue("Documented-dynamic keys missing from the dictionary: $unknown", unknown.isEmpty())
    }

    /**
     * v1.4.2 (203): الرئيسية كاملة بالإنجليزية — كل سلسلة عربية في
     * ملفات الرئيسية الأربعة تمرّ عبر Translator.tr()/trf()، فلا يبقى
     * نص عربي عارٍ إلا المسموح الموثق أدناه (3 حالات فقط):
     * - آية قرآنية: الوحي لا «يُترجم» عبر tr() أبداً — يبقى عربياً.
     * - نمطا التاريخ «EEEE، d MMMM» (الفرع العربي من مبدّل locale
     *   في HomeTodaySections وSpatialCommandHomeScreen) — التاريخ
     *   نفسه يتبع اللغة، والنمط العربي فرعٌ لا نص واجهة.
     * - «ق»: الحرف البديل للصورة الرمزية (الفرع العربي من مبدّل اللغة).
     * العداد: عدد استدعاءات tr()/trf() في الملفات الأربعة يجب أن يبقى
     * فوق 100 — فإن هبط فالفحص نفسه فقد تغطيته (لا أن الواجهة تحسنت).
     */
    @Test
    fun `home screens have no untranslated arabic literals`() {
        val homeFiles = listOf(
            "app/src/main/java/com/qabas/app/HomeTodaySections.kt",
            "app/src/main/java/com/qabas/app/QabasHomeScreen.kt",
            "app/src/main/java/com/qabas/app/SpatialCommandHomeScreen.kt",
            "app/src/main/java/com/qabas/app/HomeScreenStyleManager.kt"
        )
        val allowedBareLiterals = setOf(
            "« ادْعُ إِلَىٰ سَبِيلِ رَبِّكَ بِالْحِكْمَةِ وَالْمَوْعِظَةِ الْحَسَنَةِ »",
            "EEEE، d MMMM",
            "EEEE، d MMMM yyyy",
            "ق"
        )
        val arabic = Regex("[\\u0600-\\u06FF]")
        val remaining = mutableListOf<String>()
        var calls = 0
        for (rel in homeFiles) {
            var source = stripComments(File(projectDir(), rel).readText())
            // أزل استدعاءات Translator.tr()/trf() كاملة (بموازنة الأقواس)
            // فلا تُحسب قوالبها سلاسل عارية.
            val spans = Regex("""Translator\.(trf?)\(""").findAll(source).map { match ->
                val bodyStart = match.range.last + 1
                val body = scanCall(source, bodyStart)
                calls++
                match.range.first to bodyStart + body.length + 1
            }.toList()
            for ((start, end) in spans.sortedByDescending { it.first }) {
                source = source.removeRange(start, end)
            }
            Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(source).forEach { m ->
                val literal = m.groupValues[1]
                if (arabic.containsMatchIn(literal) && literal !in allowedBareLiterals) {
                    remaining.add("${File(rel).name}: $literal")
                }
            }
        }
        assertTrue("Untranslated Arabic literals on Home: $remaining", remaining.isEmpty())
        assertTrue("Expected 100+ tr()/trf() calls on Home, got $calls", calls > 100)
    }

    @Test
    fun `trf substitutes placeholders and falls back to the template`() {
        try {
            Translator.setLanguage("ar")
            assertEquals("تم اختيار 3 صور بنجاح ✓", Translator.trf("تم اختيار {0} صور بنجاح ✓", 3))
            Translator.setLanguage("en")
            assertEquals("3 images selected successfully ✓", Translator.trf("تم اختيار {0} صور بنجاح ✓", 3))
            assertEquals(
                "Source: QuranEnc — Saheeh International",
                Translator.trf("المصدر: QuranEnc — {0}", "Saheeh International")
            )
            // قالب بلا ترجمة يُعاد كما هو مع القيم (لا يُخترع نص ولا يُرمى استثناء).
            assertEquals("قالب غير مترجم 7", Translator.trf("قالب غير مترجم {0}", 7))
        } finally {
            Translator.setLanguage("ar")
        }
    }

    @Test
    fun `dictionary keys resolve to themselves in arabic mode`() {
        try {
            Translator.setLanguage("ar")
            assertEquals("الإعدادات", Translator.tr("الإعدادات"))
            Translator.setLanguage("en")
            assertEquals("Settings", Translator.tr("الإعدادات"))
        } finally {
            Translator.setLanguage("ar")
        }
    }
}
