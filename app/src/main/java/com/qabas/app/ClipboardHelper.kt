package com.qabas.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast

/**
 * استُعيد حرفياً من DeveloperDashboardScreen.kt المحذوفة في v1.4.0
 * (commit 483d878، الأسطر 2621–2625) — الدالة العليا التي تستدعيها
 * ScholarDetailScreen.kt في 4 مواضع. نص الـ Toast («السجل») كما كان
 * حرفياً؛ لم يُغيَّر لأنه استعادة لا إعادة كتابة.
 */
fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "📋 تم نسخ السجل إلى الحافظة", Toast.LENGTH_SHORT).show()
}
