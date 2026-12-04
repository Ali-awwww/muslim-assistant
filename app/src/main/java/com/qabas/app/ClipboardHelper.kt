package com.qabas.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast

/**
 * استُعيد حرفياً من DeveloperDashboardScreen.kt المحذوفة في v1.4.0
 * (commit 483d878، الأسطر 2621–2625) — الدالة العليا التي تستدعيها
 * ScholarDetailScreen.kt في 4 مواضع.
 *
 * v1.4.1 (F5): صياغة الـ Toast صارت صادقة — كانت «تم نسخ السجل» حتى
 * عند نسخ سير العلماء. الافتراضي الآن يسمّي المنسوخ نفسه عبر label
 * (مثلاً «تم نسخ سيرة الإمام أحمد إلى الحافظة») بقالب trf مترجم؛
 * ويمكن لأي مستدعٍ تمرير toastMessage مخصص إن احتاج صياغة أخرى.
 * المستدعون الأربعة الحاليون بلا أي تعديل (الوسيط اختياري).
 */
fun copyToClipboard(context: Context, label: String, text: String, toastMessage: String? = null) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toastMessage ?: Translator.trf("تم نسخ {0} إلى الحافظة", label), Toast.LENGTH_SHORT).show()
}
