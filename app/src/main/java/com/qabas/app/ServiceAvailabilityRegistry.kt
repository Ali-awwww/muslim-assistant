package com.qabas.app

import android.content.Context

/**
 * Central Source of Truth for external API keys, local models, cloud backend, and Play Billing readiness.
 * UI actions that require an external credential/integration query this registry to disable/gate cleanly.
 */
object ServiceAvailabilityRegistry {

    data class ServiceStatus(
        val id: String,
        val displayName: String,
        val isAvailable: Boolean,
        val modeLabel: String,
        val missingReason: String
    )

    fun isSupabaseReady(): Boolean = SupabaseConfig.isConfigured

    fun isUserSignedIn(): Boolean = SupabaseServices.Auth.getCurrentUserId() != null

    fun hasCloudLlmKey(context: Context): Boolean {
        return KeyVault.gemini.isNotBlank() ||
            KeyVault.groq.isNotBlank() ||
            KeyVault.openrouter.isNotBlank()
    }

    fun hasLocalAiModel(context: Context): Boolean = OnDeviceModelManager.hasAnyInstalledModel(context)

    fun hasAnyAiAssistantEngine(context: Context): Boolean {
        return hasCloudLlmKey(context) || hasLocalAiModel(context) || (isSupabaseReady() && isUserSignedIn())
    }

    /** النطق المحلي يعمل دائماً بلا مفتاح سحابي (Kokoro / Edge TTS / نطق النظام). */
    fun hasLocalVoiceEngine(): Boolean = true

    fun hasStockMediaKey(): Boolean {
        return KeyVault.pixabay.isNotBlank()
    }

    fun hasLeonardoKey(context: Context): Boolean = ApiKeyManager.getLeonardoKey(context).isNotBlank()

 && isUserSignedIn()


    fun canPublishDirectlyViaSocialApi(): Boolean {
        // Direct REST upload requires verified per-platform OAuth client credentials & upload endpoints.
        return false
    }

    // v1.4.2 (F1): getAllServiceStatuses() currently has ZERO callers in main
    // (only hasAnyAiAssistantEngine is used, from KnowledgeHubScreen.kt:83),
    // so no badge renders from it today — but its Supabase modeLabel said
    // "متصل" from isSupabaseReady() = SupabaseConfig.isConfigured, a LOCAL
    // format check that never tests reachability, for the DELETED project.
    // Fixed the same way as the visible badges: the label now says the config
    // is present locally WITHOUT claiming a connection. If this list is ever
    // rendered, the Supabase row needs a real reachability probe (e.g. the
    // live Database.ping()) before it may say "متصل" again.
    fun getAllServiceStatuses(context: Context): List<ServiceStatus> {
        return listOf(
            ServiceStatus(
                id = "supabase",
                displayName = "السحابة والمزامنة (Supabase)",
                isAvailable = isSupabaseReady(),
                modeLabel = if (isSupabaseReady()) "مُهيأ محلياً — بلا تحقق من الاتصال" else "يتطلب إعداد",
                missingReason = "مفاتيح SUPABASE_URL و SUPABASE_ANON_KEY غير مضافة."
            ),
            ServiceStatus(
                id = "cloud_llm",
                displayName = "الذكاء الاصطناعي السحابي (LLM)",
                isAvailable = hasCloudLlmKey(context),
                modeLabel = if (hasCloudLlmKey(context)) "مفتاح API نشط" else "غير مفعّل",
                missingReason = "أدخل مفتاح Gemini أو Groq أو OpenRouter."
            ),
            ServiceStatus(
                id = "local_ai",
                displayName = "الذكاء المحلي بدون إنترنت (GGUF)",
                isAvailable = hasLocalAiModel(context),
                modeLabel = if (hasLocalAiModel(context)) "نموذج مثبت" else "غير محمّل",
                missingReason = "قم بتنزيل نموذج محلي من إعدادات الذكاء الأوفلاين للعمل بدون إنترنت."
            ),
            ServiceStatus(
                id = "stock_media",
                displayName = "مكتبات الفيديو والصور (Pixabay)",
                isAvailable = hasStockMediaKey(),
                modeLabel = if (hasStockMediaKey()) "مفعّل" else "يتطلب مفتاح API",
                missingReason = "أدخل مفتاح Pixabay."
            ),
            ServiceStatus(
                id = "leonardo",
                displayName = "توليد الصور (Leonardo AI)",
                isAvailable = hasLeonardoKey(context),
                modeLabel = if (hasLeonardoKey(context)) "مفعّل" else "يتطلب مفتاح API",
                missingReason = "أدخل مفتاح Leonardo AI."
            ),
            ServiceStatus(
                id = "local_tts",
                displayName = "الأصوات المحلية (Kokoro / Edge TTS / نظام Android)",
                isAvailable = hasLocalVoiceEngine(),
                modeLabel = if (hasLocalVoiceEngine()) "متاح دائماً" else "غير متاح",
                missingReason = "النطق المحلي يعمل دائماً دون مفتاح سحابي."
            ),
        )
    }
}
