@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.qabas.app

import android.os.Build
import android.util.Log
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import io.ktor.client.call.body
import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes

object SupabaseServices {
    private const val TAG = "SupabaseServices"

    val isSupabaseAvailable: Boolean
        get() = SupabaseConfig.isConfigured

    val client: SupabaseClient?
        get() = if (SupabaseConfig.isConfigured) SupabaseConfig.client else null

    var lastInteractionError: String? = null

    // ==========================================
    // Database Operations
    // ==========================================
    object Database {
        suspend fun ping(): Boolean = runCatching {
            if (!isSupabaseAvailable) return false
            val client = client ?: return false
            client.postgrest.from("app_updates").select {
                limit(1)
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(false)

        /** Read the single cloud-managed Mishkat reminder record. */
        suspend fun getMishkatReminderContent(): MishkatReminderContent? = runCatching {
            val client = client ?: return null
            client.postgrest.from("mishkat_reminder_content").select {
                filter { eq("id", "global") }
                limit(1)
            }.decodeSingleOrNull<MishkatReminderContent>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getMishkatReminderContent failed: ${it.message}") }.getOrNull()

        // ════════════════════════════════════════════════════════════════
        // حالة قراءة المكتبة الإسلامية (Batch 6 — الأولوية 2)
        // جدول `library_reading_state`: آخر موضع + نسبة تقدم + إشارة مرجعية
        // لكل (مستخدم، كتاب)، بملكية صارمة (RLS owner-only). غياب الجدول
        // أو الجلسة أو الشبكة يعيد فراغاً لا خطأ — القراءة المحلية تستمر.
        // ════════════════════════════════════════════════════════════════

        @Serializable
        data class LibraryReadingStateRow(
            @SerialName("user_id") val userId: String,
            @SerialName("book_id") val bookId: String,
            @SerialName("last_chapter") val lastChapter: Int = 0,
            @SerialName("last_section") val lastSection: Int = 0,
            val progress: Int = 0,
            val bookmarked: Boolean = false,
            @SerialName("updated_at") val updatedAt: String? = null
        )

        /** كل حالات قراءة المستخدم الحالي؛ قائمة فارغة عند غياب الجدول/الجلسة. */
        suspend fun getLibraryReadingState(): List<LibraryReadingStateRow> = runCatching {
            val client = client ?: return emptyList()
            val userId = Auth.getCurrentUserId() ?: return emptyList()
            client.postgrest.from("library_reading_state").select {
                filter { eq("user_id", userId) }
            }.decodeList<LibraryReadingStateRow>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getLibraryReadingState failed: ${it.message}") }
            .getOrDefault(emptyList())

        /** يحفظ/يحدّث حالة كتاب واحد للمستخدم الحالي فقط (upsert على المفتاح). */
        suspend fun upsertLibraryReadingState(row: LibraryReadingStateRow): Boolean = runCatching {
            val client = client ?: return false
            val userId = Auth.getCurrentUserId() ?: return false
            if (row.userId != userId) return false
            client.postgrest.from("library_reading_state").upsert(row) {
                onConflict = "user_id,book_id"
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "upsertLibraryReadingState failed: ${it.message}") }
            .getOrDefault(false)

        /** Save the reminder only through the authenticated developer RLS policy. */
        suspend fun saveMishkatReminderContent(
            quoteText: String,
            attribution: String,
            videoUrl: String?,
            lessonUrl: String?,
            isEnabled: Boolean
        ): Boolean = runCatching {
            val client = client ?: return false
            val userId = Auth.getCurrentUserId() ?: return false
            val cleanVideoUrl = videoUrl?.trim()?.takeIf { it.isNotBlank() }
            val cleanLessonUrl = lessonUrl?.trim()?.takeIf { it.isNotBlank() }
            val payload = buildJsonObject {
                put("id", "global")
                put("quote_text", quoteText.trim())
                put("attribution", attribution.trim())
                put("video_url", cleanVideoUrl?.let { JsonPrimitive(it) } ?: JsonNull)
                put("lesson_url", cleanLessonUrl?.let { JsonPrimitive(it) } ?: JsonNull)
                put("is_enabled", isEnabled)
                put("updated_by", userId)
                put("updated_at", java.time.Instant.now().toString())
            }
            client.postgrest.from("mishkat_reminder_content").upsert(payload) {
                onConflict = "id"
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "saveMishkatReminderContent failed: ${it.message}") }.getOrDefault(false)

        /**
         * تذكير مشكاة يوم محدد (1–30) من جدول mishkat_daily.
         * يفشل بلطف إلى null عند غياب الجدول (لم يُطبَّق الترحيل بعد) أو انقطاع
         * الشبكة — والمستدعي يرجع حينها للسجل العام الواحد.
         */
        suspend fun getMishkatDaily(dayNumber: Int): MishkatDailyRow? = runCatching {
            val client = client ?: return null
            client.postgrest.from("mishkat_daily").select {
                filter {
                    eq("day_number", dayNumber)
                    eq("is_active", true)
                }
                limit(1)
            }.decodeSingleOrNull<MishkatDailyRow>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getMishkatDaily failed: ${it.message}") }.getOrNull()

        /** كل تذكيرات مشكاة اليومية النشطة مرتبة برقم اليوم؛ فارغة عند غياب الجدول. */
        suspend fun getAllActiveMishkatDaily(): List<MishkatDailyRow> = runCatching {
            val client = client ?: return emptyList()
            client.postgrest.from("mishkat_daily").select {
                filter { eq("is_active", true) }
                order("day_number", Order.ASCENDING)
            }.decodeList<MishkatDailyRow>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getAllActiveMishkatDaily failed: ${it.message}") }.getOrDefault(emptyList())

        
        /** تسجيل مهمة فيديو منتهية (التنفيذ متزامن في الأداة؛ الطابور يسجّل النتيجة فقط). */
        suspend fun insertStudioJob(job: StudioJobRow): Boolean = runCatching {
            val client = client ?: return false
            val userId = Auth.getCurrentUserId() ?: return false
            val row = job.copy(
                userId = job.userId.ifBlank { userId },
                createdAt = job.createdAt ?: java.time.Instant.now().toString()
            )
            client.postgrest.from("studio_jobs").insert(row)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "insertStudioJob failed: ${it.message}") }.getOrDefault(false)

        
        /**
         * تسجيل توليد واحد. التكلفة الفعلية تُسجَّل 0 حتى تُقاس من المزود
         * (خارج نطاق الدفعة 4 — انظر ApiUsageTracker).
         */
        suspend fun insertAiGeneration(generation: AiGenerationRow): Boolean = runCatching {
            val client = client ?: return false
            val userId = Auth.getCurrentUserId() ?: return false
            val row = generation.copy(
                userId = generation.userId.ifBlank { userId },
                createdAt = generation.createdAt ?: java.time.Instant.now().toString()
            )
            client.postgrest.from("ai_generations").insert(row)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "insertAiGeneration failed: ${it.message}") }.getOrDefault(false)

        suspend fun getLatestActiveUpdateOrThrow(): ActiveUpdate? {
            val client = client ?: throw IllegalStateException("Supabase is not configured")
            return client.postgrest.from("app_updates")
                .select {
                    filter { eq("is_active", true) }
                    order("version_code", Order.DESCENDING)
                    limit(1)
                }
                .decodeSingleOrNull<ActiveUpdate>()
        }


        @Serializable
        data class OnDemandDeltaJob(
            val id: String = "",
            val status: String = "",
            @SerialName("base_version_code") val baseVersionCode: Int = 0,
            @SerialName("target_version_code") val targetVersionCode: Int = 0,
            @SerialName("delta_url") val deltaUrl: String? = null,
            @SerialName("delta_size_bytes") val deltaSizeBytes: Long? = null,
            @SerialName("delta_sha256_hash") val deltaSha256Hash: String? = null,
            @SerialName("error_code") val errorCode: String? = null,
            @SerialName("expires_at") val expiresAt: String? = null
        )

        @Serializable
        data class OnDemandDeltaEnvelope(val job: OnDemandDeltaJob)

        suspend fun requestOnDemandDelta(baseVersionCode: Int, baseSha256: String): OnDemandDeltaJob {
            val client = client ?: throw IllegalStateException("Supabase is not configured")
            val response = client.functions.invoke(
                function = "qabas-xdelta-request",
                body = buildJsonObject {
                    put("base_version_code", baseVersionCode)
                    put("base_sha256_hash", baseSha256)
                }
            )
            return response.body<OnDemandDeltaEnvelope>().job
        }

        suspend fun getOnDemandDeltaStatus(jobId: String): OnDemandDeltaJob {
            val client = client ?: throw IllegalStateException("Supabase is not configured")
            val response = client.functions.invoke(
                function = "qabas-xdelta-status",
                body = buildJsonObject { put("job_id", jobId) }
            )
            return response.body<OnDemandDeltaEnvelope>().job
        }

        @Serializable
        data class GitHubTokenAdminResponse(val configured: Boolean = false)

        
        
        @Serializable
        data class AdminDeltaDispatchResponse(val accepted: Boolean = false)



        suspend fun getAppUpdateHistoryOrThrow(): List<ActiveUpdate> {
            val client = client ?: throw IllegalStateException("Supabase is not configured")
            return client.postgrest.from("app_updates")
                .select { order("version_code", Order.DESCENDING) }
                .decodeList<ActiveUpdate>()
        }



        /**
         * Checks if the email or custom_id is already taken in the cloud database.
         * Authorized for anonymous access.
         */
        suspend fun checkAccountAvailability(email: String?, customId: String?): Result<AccountAvailabilityResponse> = withContext(Dispatchers.IO) {
            runCatching {
                val client = client ?: throw IllegalStateException("Supabase is not configured")
                val params = buildJsonObject {
                    put("p_email", email ?: "")
                    put("p_custom_id", customId ?: "")
                }
                client.postgrest.rpc("check_account_availability", params).decodeAs<AccountAvailabilityResponse>()
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }

        suspend fun ensureUser(
            externalId: String,
            email: String?,
            name: String? = null,
            customId: String? = null,
            accountNumber: String? = null
        ): UserRow? = runCatching {
            val client = client ?: return null
            val authUser = client.auth.currentUserOrNull()
            val authUid = authUser?.id
                ?: client.auth.currentSessionOrNull()?.user?.id
                ?: return null

            // Auth UID is the only accepted profile key; never fall back to email,
            // an old external_id, or a local identifier.
            if (externalId != authUid) {
                Log.w(TAG, "ensureUser: rejected non-canonical profile identifier")
                return null
            }

            val authEmail = authUser?.email?.trim()?.lowercase(java.util.Locale.ROOT)
                ?: email?.trim()?.lowercase(java.util.Locale.ROOT)
                ?: return null
            if (!email.isNullOrBlank() && !email.trim().equals(authEmail, ignoreCase = true)) {
                Log.w(TAG, "ensureUser: session email does not match requested profile")
                return null
            }


            suspend fun readCanonical(): UserRow? =
                client.postgrest.from("users").select {
                    filter { eq("id", authUid) }
                    limit(1)
                }.decodeSingleOrNull<UserRow>()

            val normalizedInputId = customId?.let { UserIdentifierManager.normalize(it) }?.takeIf { it.isNotBlank() }

            var existing = readCanonical()
            if (existing == null) {
                val payload = UserProfileInsert(
                    id = authUid,
                    email = authEmail,
                    name = name?.trim()?.takeIf { it.isNotBlank() },
                    customId = normalizedInputId ?: UserIdentifierManager.generateUniqueId(name ?: authEmail)
                )
                runCatching {
                    client.postgrest.from("users").insert(payload) {
                        select()
                    }.decodeSingleOrNull<UserRow>()
                }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure {
                    // Concurrent devices may race to create the same UID row.
                    Log.w(TAG, "ensureUser insert raced or failed: ${it.message}")
                }
                existing = readCanonical()
            } else {
                val shouldUpdateEmail = !existing.email.equals(authEmail, ignoreCase = true)
                val shouldUpdateName = !name.isNullOrBlank() &&
                    !name.trim().equals(existing.name?.trim(), ignoreCase = false)
                val targetCustomId = when {
                    !normalizedInputId.isNullOrBlank() &&
                        !normalizedInputId.equals(
                            UserIdentifierManager.normalize(existing.customId ?: ""),
                            ignoreCase = true
                        ) -> normalizedInputId
                    existing.customId.isNullOrBlank() ->
                        UserIdentifierManager.generateUniqueId(existing.name ?: authEmail)
                    else -> null
                }

                if (shouldUpdateEmail || shouldUpdateName || !targetCustomId.isNullOrBlank()) {
                    val updated = client.postgrest.from("users").update({
                        if (shouldUpdateEmail) set("email", authEmail)
                        if (shouldUpdateName) set("name", name!!.trim())
                        if (!targetCustomId.isNullOrBlank()) set("custom_id", targetCustomId)
                    }) {
                        filter { eq("id", authUid) }
                        select()
                    }.decodeSingleOrNull<UserRow>()
                    existing = updated ?: readCanonical()
                }
            }

            if (existing != null && existing.accountNumber.isNullOrBlank()) {
                val newAcc = "QBS-" + String.format(java.util.Locale.ROOT, "%04d", (1000..9999).random())
                runCatching {
                    client.postgrest.from("users").update(mapOf("account_number" to newAcc)) {
                        filter { eq("id", authUid) }
                    }
                    existing = readCanonical()
                }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            }

            existing?.takeIf {
                it.id == authUid &&
                    !it.customId.isNullOrBlank()
            } ?: run {
                Log.e(TAG, "ensureUser: canonical cloud profile is missing identity fields")
                null
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "ensureUser failed: ${it.message}") }.getOrNull()


        suspend fun getUserByCustomId(customId: String): UserRow? = runCatching {
            val client = client ?: return null
            val cleanId = customId.trim().removePrefix("@").lowercase(java.util.Locale.ROOT)
            if (cleanId.isBlank()) return null
            client.postgrest.from("users").select {
                filter {
                    eq("custom_id", cleanId)
                }
                limit(1)
            }.decodeSingleOrNull<UserRow>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getUserByCustomId failed: ${it.message}") }.getOrNull()



        /**
         * Atomically updates the signed-in user's editable profile fields and
         * returns the database row only after PostgREST confirms the update.
         * Account number, UID and role remain server-owned.
         */
        suspend fun saveOwnProfile(
            id: String,
            name: String,
            email: String,
            customId: String
        ): Result<UserRow> = withContext(Dispatchers.IO) {
            try {
                val client = client ?: throw IllegalStateException("خدمة السحابة غير متاحة")
                val authUid = SupabaseServices.Auth.getCurrentUserId()
                    ?: throw IllegalStateException("حالة الحساب غير متاحة")
                if (id != authUid) {
                    throw SecurityException("جلسة الحساب لا تطابق الحساب المطلوب تحديثه")
                }

                val authEmail = SupabaseServices.Auth.getCurrentUserEmail()
                    ?.trim()?.lowercase(java.util.Locale.ROOT)
                    ?: throw IllegalStateException("تعذر قراءة بريد الحساب من حالة المصادقة")
                if (!authEmail.equals(email.trim(), ignoreCase = true)) {
                    throw SecurityException("بريد الحساب لا يطابق جلسة المصادقة")
                }

                val cleanName = name.trim()
                val cleanCustomId = UserIdentifierManager.normalize(customId)
                if (cleanName.isBlank()) {
                    throw IllegalArgumentException("اسم الحساب لا يمكن أن يكون فارغاً")
                }
                if (cleanCustomId.length !in 3..25 ||
                    !cleanCustomId.matches(Regex("^[a-z0-9][a-z0-9_-]{2,24}$"))
                ) {
                    throw IllegalArgumentException("صيغة اليوزر غير صحيحة")
                }

                val updated = client.postgrest.from("users").update({
                    set("name", cleanName)
                    set("custom_id", cleanCustomId)
                }) {
                    filter { eq("id", authUid) }
                    select()
                }.decodeSingleOrNull<UserRow>()
                    ?: throw IllegalStateException("لم تُرجع السحابة سجل الحساب بعد التحديث")

                if (updated.id != authUid) {
                    throw SecurityException("رفضت السحابة تحديث سجل الحساب الحالي")
                }
                // Verify the returned cloud row confirms the requested display name too.
                // A successful HTTP response alone is not enough if the row is stale.
                if (updated.name?.trim() != cleanName) {
                    throw IllegalStateException("لم تؤكد السحابة حفظ اسم الحساب المطلوب")
                }
                if (UserIdentifierManager.normalize(updated.customId.orEmpty()) != cleanCustomId) {
                    throw IllegalStateException("لم تؤكد السحابة حفظ اليوزر المطلوب")
                }

                Result.success(updated)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "saveOwnProfile failed: ${error.message}", error)
                Result.failure(error)
            }
        }


        /** حجز/نبضة ذرّية من الخادم؛ تميّز صراحةً بين التعارض والملف المفقود وتعذر التحقق. */
        suspend fun claimActiveSession(
            userId: String,
            sessionId: String
        ): ActiveSessionClaimResult {
            if (!isSupabaseAvailable || userId.isBlank() || sessionId.isBlank()) {
                return ActiveSessionClaimResult.UNAVAILABLE
            }
            val client = client ?: return ActiveSessionClaimResult.UNAVAILABLE

            return runCatching {
                val params = buildJsonObject {
                    put("p_session_id", sessionId)
                }
                val status = client.postgrest
                    .rpc("claim_active_session", params)
                    .decodeAs<String>()
                parseActiveSessionClaimStatus(status)
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure {
                Log.w(TAG, "claimActiveSession RPC failed (${it.javaClass.simpleName})")
            }.getOrDefault(ActiveSessionClaimResult.UNAVAILABLE)
        }

        /** تحرير الجلسة عند تسجيل الخروج (فقط إذا كانت الجلسة الحالية هي صاحبتها). */
        suspend fun releaseActiveSession(userId: String, sessionId: String): Boolean {
            if (!isSupabaseAvailable || userId.isBlank() || sessionId.isBlank()) return false
            val client = client ?: return false

            return runCatching {
                val params = buildJsonObject {
                    put("p_session_id", sessionId)
                }
                client.postgrest
                    .rpc("release_active_session", params)
                    .decodeAs<Boolean>()
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure {
                Log.w(TAG, "releaseActiveSession RPC failed (${it.javaClass.simpleName})")
            }.getOrDefault(false)
        }

        suspend fun getAllUsers(): List<UserRow> = runCatching {
            val client = client ?: return emptyList()
            client.postgrest.from("users").select().decodeList<UserRow>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getAllUsers failed: ${it.message}") }.getOrDefault(emptyList())

        
        /** Role changes must pass the server-authorized RPC; never fall back to direct profile writes. */
        suspend fun updateUserRole(userId: String, newType: String): Boolean = runCatching {
            val client = client ?: return false
            val params = buildJsonObject {
                put("p_target_user_id", userId)
                put("p_new_type", newType)
            }
            client.postgrest.rpc("promote_user_role", params)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "updateUserRole RPC failed: ${it.message}") }.getOrDefault(false)


        suspend fun saveProject(
            title: String,
            description: String?,
            status: String = "draft",
            cost: Double = 0.0,
            tags: List<String> = emptyList(),
            metadata: Map<String, String>? = emptyMap()
	        ): ProjectRow? = runCatching {
	            val client = client ?: return null
	            val currentUserId = Auth.getCurrentUserId() ?: return null
	            val row = ProjectRow(
	                id = UUID.randomUUID().toString(),
	                userId = currentUserId,
	                externalId = currentUserId,
                title = title,
                description = description,
                status = status,
                cost = cost,
                tags = tags,
                metadata = metadata ?: emptyMap(),
                createdAt = java.time.Instant.now().toString()
            )
            client.postgrest.from("projects").insert(row)
            row
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "saveProject failed: ${it.message}") }.getOrNull()

        suspend fun saveFullProject(
            id: String,
            title: String,
            description: String?,
            cost: Double = 0.0,
            status: String = "draft",
            tags: List<String> = emptyList(),
            metadata: Map<String, String> = emptyMap(),
            createdAt: String = java.time.Instant.now().toString(),
            updatedAt: String = java.time.Instant.now().toString()
        ): Boolean = runCatching {
            val client = client ?: return false
            val currentUserId = Auth.getCurrentUserId() ?: return false
            val row = ProjectRow(
                id = id,
                userId = currentUserId,
                externalId = currentUserId,
                title = title,
                description = description,
                status = status,
                cost = cost,
                tags = tags,
                metadata = metadata,
                createdAt = createdAt,
                updatedAt = updatedAt
            )
            client.postgrest.from("projects").upsert(row)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "saveFullProject failed: ${it.message}") }.getOrDefault(false)

        suspend fun getUserProjects(userId: String? = null): List<ProjectRow> = runCatching {
            val client = client ?: return emptyList()
            val targetId = userId ?: Auth.getCurrentUserId()
            if (targetId.isNullOrBlank()) {
                return@runCatching emptyList()
            } else {
                client.postgrest.from("projects").select {
                    filter {
                        eq("user_id", targetId)
                    }
                }.decodeList<ProjectRow>()
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getUserProjects failed: ${it.message}") }.getOrDefault(emptyList())

        suspend fun getFeed(): List<ProjectRow> = runCatching {
            val client = client ?: return emptyList()
            client.postgrest.from("projects").select {
                order("created_at", Order.DESCENDING)
                limit(20)
            }.decodeList<ProjectRow>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getFeed failed: ${it.message}") }.getOrDefault(emptyList())

        suspend fun deleteProject(id: String): Boolean = runCatching {
            val client = client ?: return false
            val currentUserId = Auth.getCurrentUserId() ?: return false
            client.postgrest.from("projects").delete {
                filter {
                    eq("id", id)
                    eq("user_id", currentUserId)
                }
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "deleteProject failed: ${it.message}") }.getOrDefault(false)






        suspend fun getScholarLectures(scholarId: String): List<ScholarLectureRow> = runCatching {
            val client = client ?: return emptyList()
            client.postgrest.from("scholar_lectures").select {
                filter {
                    eq("scholar_id", scholarId)
                }
            }.decodeList<ScholarLectureRow>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getScholarLectures failed: ${it.message}") }.getOrDefault(emptyList())

        suspend fun saveScholarLecture(row: ScholarLectureRow): Boolean = runCatching {
            val client = client ?: return false
            client.postgrest.from("scholar_lectures").upsert(row)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "saveScholarLecture failed: ${it.message}") }.getOrDefault(false)

        suspend fun deleteScholarLecture(lectureId: String): Boolean = runCatching {
            val client = client ?: return false
            client.postgrest.from("scholar_lectures").delete {
                filter {
                    eq("id", lectureId)
                }
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "deleteScholarLecture failed: ${it.message}") }.getOrDefault(false)

        suspend fun getScholarProposals(scholarId: String): List<ScholarProposalRow> = runCatching {
            val client = client ?: return emptyList()
            client.postgrest.from("scholar_proposals").select {
                filter {
                    eq("scholar_id", scholarId)
                }
            }.decodeList<ScholarProposalRow>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getScholarProposals failed: ${it.message}") }.getOrDefault(emptyList())

        suspend fun saveScholarProposal(row: ScholarProposalRow): Boolean = runCatching {
            val client = client ?: return false
            val uid = Auth.getCurrentUserId()
            val enriched = if (row.userId.isNullOrBlank() && !uid.isNullOrBlank()) {
                row.copy(userId = uid)
            } else {
                row
            }
            client.postgrest.from("scholar_proposals").upsert(enriched)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "saveScholarProposal failed: ${it.message}") }.getOrDefault(false)

        suspend fun deleteScholarProposal(proposalId: String): Boolean = runCatching {
            val client = client ?: return false
            client.postgrest.from("scholar_proposals").delete {
                filter {
                    eq("id", proposalId)
                }
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "deleteScholarProposal failed: ${it.message}") }.getOrDefault(false)

        suspend fun upvoteScholarProposal(id: String, newCount: Int): Boolean = runCatching {
            val client = client ?: return false
            client.postgrest.from("scholar_proposals").update(mapOf("upvotes_count" to newCount)) {
                filter {
                    eq("id", id)
                }
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "upvoteScholarProposal failed: ${it.message}") }.getOrDefault(false)

        // ════════════════════════════════════════════════════════════════
        // نقاط المجتمع (Batch 6 — الأولوية 5)
        // مصدر الحقيقة هو جدولا `user_points` و`points_ledger` (الترحيل
        // 20261122140000_community_points.sql). كل منح نقطة هو صف في سجل
        // التدقيق، وليس كتابة فوق قيمة؛ وعمود `strikes` القديم في جدول
        // `users` لا يُقرأ ولا يُكتب هنا إطلاقاً. غياب الجدولين أو الجلسة
        // أو الشبكة يعيد فراغاً لا خطأ — نمط `getMishkatReminderContent`.
        // النقاط هنا نقاط مجتمع مكتسبة (إنشاء فيديو، اختبار، دخول يومي)
        // كما يعرّفها PointsManager، وليست منافسة عبادة: لا ترتيب على
        // الصلاة ولا منافسة على الحسنات (§6 من تقرير التدقيق).
        // ════════════════════════════════════════════════════════════════

        @Serializable
        data class UserPointsRow(
            @SerialName("user_id") val userId: String = "",
            val points: Long = 0L,
            @SerialName("weekly_points") val weeklyPoints: Long = 0L,
            @SerialName("updated_at") val updatedAt: String? = null
        )

        @Serializable
        data class PointsLedgerRow(
            val id: String = "",
            @SerialName("user_id") val userId: String = "",
            @SerialName("points_delta") val pointsDelta: Int = 0,
            val reason: String = "",
            @SerialName("created_at") val createdAt: String? = null
        )

        /** إجماليات نقاط مستخدم واحد: هذا الأسبوع، هذا الشهر، كل الأوقات. */
        data class MyPointsTotals(
            val week: Long = 0L,
            val month: Long = 0L,
            val allTime: Long = 0L
        )

        @Serializable
        data class UserNameRow(
            val id: String = "",
            val name: String? = null
        )

        
        
        
        
        


        
        
        
        
        /**
         * يسجّل منح نقاط كصف تدقيق في `points_ledger` ثم يحدّث إجمالي
         * `user_points` (النقاط الكلية + نقاط الأسبوع الحالي من السجل).
         * ق26: الإجمالي الكلي صار مجموع السجل نفسه لا قراءة-ثم-كتابة
         * (اقرأ الإجمالي ثم أضف): منحان متزامنان كانا يقرآن الإجمالي
         * نفسه فيكتبان القيمة نفسها فيفقد أحدهما من الإجمالي إلى الأبد
         * رغم وجود صفيه في السجل؛ والمجموع من السجل يشفي نفسه عند كل
         * منح لاحق. أفضل جهد: يفشل بصمت (false) عند غياب الجدولين أو
         * الجلسة، فتبقى النقاط محلية فقط في SharedPreferences حتى
         * يُطبَّق الترحيل.
         */
/** بداية أسبوع ISO الحالي (الاثنين 00:00 UTC) وبداية الأسبوع الذي قبله. */
        private fun isoWeekBoundsUtc(weeksAgo: Int): Pair<String, String> {
            val monday = java.time.LocalDate.now(java.time.ZoneOffset.UTC)
                .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                .minusWeeks(weeksAgo.toLong())
            val start = monday.atStartOfDay(java.time.ZoneOffset.UTC)
                .format(java.time.format.DateTimeFormatter.ISO_INSTANT)
            val end = monday.plusWeeks(1).atStartOfDay(java.time.ZoneOffset.UTC)
                .format(java.time.format.DateTimeFormatter.ISO_INSTANT)
            return start to end
        }

/** مجموع نقاط كل مستخدم من سجل التدقيق داخل نافذة [start, end). */
        private suspend fun ledgerSumsInWindow(
            client: io.github.jan.supabase.SupabaseClient,
            start: String,
            end: String
        ): Map<String, Long> {
            val rows = client.postgrest.from("points_ledger").select(
                columns = io.github.jan.supabase.postgrest.query.Columns.list("user_id, points_delta")
            ) {
                filter {
                    gte("created_at", start)
                    lt("created_at", end)
                }
                limit(10_000)
            }.decodeList<PointsLedgerRow>()
            return rows.groupBy { it.userId }
                .mapValues { (_, group) -> group.sumOf { it.pointsDelta.toLong() } }
                .filterValues { it != 0L }
        }

        suspend fun recordPointsAward(
            userId: String,
            pointsDelta: Int,
            reason: String
        ): Boolean = runCatching {
            val client = client ?: return false
            if (userId.isBlank() || pointsDelta <= 0) return false
            val now = java.time.Instant.now().toString()
            client.postgrest.from("points_ledger").insert(
                kotlinx.serialization.json.buildJsonObject {
                    put("user_id", userId)
                    put("points_delta", pointsDelta)
                    put("reason", reason.take(200))
                    put("created_at", now)
                }
            )
            val (weekStart, weekEnd) = isoWeekBoundsUtc(0)
            val weekSum = ledgerSumsInWindow(client, weekStart, weekEnd)[userId] ?: 0L
            // الإجمالي الكلي = مجموع السجل كاملاً (نافذة منذ 1970) لا
            // الإجمالي المقروء + الدلتا — انظر تعليق الدالة.
            val totalSum = ledgerSumsInWindow(
                client,
                "1970-01-01T00:00:00Z",
                java.time.Instant.now().plusSeconds(3600).toString()
            )[userId] ?: 0L
            client.postgrest.from("user_points").upsert(
                kotlinx.serialization.json.buildJsonObject {
                    put("user_id", userId)
                    put("points", totalSum)
                    put("weekly_points", weekSum)
                    put("updated_at", now)
                }
            ) {
                onConflict = "user_id"
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "recordPointsAward failed: ${it.message}") }
            .getOrDefault(false)



        // ── Promo Codes Operations ──




        // ── Transactions & Guards Operations ──



        // ── Bug Reports Operations ──
        private suspend fun withSignedBugReportImage(row: BugReportRow): BugReportRow {
            val path = Storage.normalizeObjectPath("bug_reports", row.imageUrl) ?: return row
            val signedUrl = Storage.createSignedUrl(
                bucketName = "bug_reports",
                path = path
            )
            return if (signedUrl.isNullOrBlank()) row else row.copy(imageUrl = signedUrl)
        }

        suspend fun getAllBugReports(): List<BugReportRow> = runCatching {
            val client = client ?: return emptyList()
            val rows = client.postgrest.from("dev_bug_reports").select {
                order("created_at", Order.DESCENDING)
            }.decodeList<BugReportRow>()
            rows.map { withSignedBugReportImage(it) }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getAllBugReports failed: ${it.message}") }.getOrDefault(emptyList())


        

        suspend fun recordBugReport(
            userEmail: String,
            screenName: String,
            description: String,
            imageUrl: String,
            reportType: String,
            appVersion: String,
            deviceModel: String,
            id: String = UUID.randomUUID().toString(),
            status: String = "open",
            developerReply: String? = null,
            accountNumber: String? = null,
            userId: String? = Auth.getCurrentUserId()
        ): Boolean = runCatching {
            val client = client ?: return false
            val activeUserId = Auth.getCurrentUserId()
            if (userId != activeUserId) {
                Log.w(TAG, "recordBugReport skipped: report belongs to a different authentication session")
                return false
            }
            val uid = userId
            val payload = mutableMapOf<String, Any>(
                "id" to id,
                "user_email" to userEmail,
                "screen_name" to screenName,
                "description" to description,
                "image_url" to imageUrl,
                "report_type" to reportType,
                "status" to status,
                "app_version" to appVersion,
                "device_info" to deviceModel,
                "developer_reply" to (developerReply ?: "")
            )
            if (!uid.isNullOrBlank()) {
                payload["user_id"] = uid
            }
            client.postgrest.from("dev_bug_reports").insert(payload)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "recordBugReport failed: ${it.message}") }.getOrDefault(false)



        // ── Chat Messages Operations ──








        suspend fun upsertPushToken(userId: String, token: String): Boolean = runCatching {
            val client = client ?: return false
            if (userId.isBlank() || token.isBlank()) return false
            client.postgrest.from("user_push_tokens").upsert(
                PushTokenRow(
                    userId = userId,
                    token = token,
                    platform = "android",
                    updatedAt = java.time.Instant.now().toString()
                )
            )
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "upsertPushToken failed: ${it.message}") }.getOrDefault(false)

        // ── Styles Operations ──
        suspend fun getStyleObjects(userId: String? = null): List<StyleRow> = runCatching {
            val client = client ?: return emptyList()
            if (userId.isNullOrBlank()) {
                client.postgrest.from("styles").select().decodeList<StyleRow>()
            } else {
                client.postgrest.from("styles").select {
                    filter {
                        eq("user_id", userId)
                    }
                }.decodeList<StyleRow>()
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getStyleObjects failed: ${it.message}") }.getOrDefault(emptyList())

        suspend fun saveStyleObject(
            id: String,
            name: String,
            userId: String,
            sourceVideo: String?,
            score: Int,
            tags: List<String>,
            payloadJson: String
        ): Boolean = runCatching {
            val client = client ?: return false
            val parsedPayload = runCatching {
                Json.decodeFromString<JsonObject>(payloadJson)
            }.getOrDefault(JsonObject(emptyMap()))
            val row = StyleRow(
                id = id,
                name = name,
                userId = userId,
                sourceVideo = sourceVideo,
                score = score,
                tags = tags,
                payload = parsedPayload,
                createdAt = java.time.Instant.now().toString()
            )
            client.postgrest.from("styles").upsert(row)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "saveStyleObject failed: ${it.message}") }.getOrDefault(false)




    }

    // ==========================================
    // Auth Operations
    // ==========================================
    object Auth {
        val currentUser: StateFlow<UserRow?>
            get() = SupabaseRepository.getInstance().currentUser

        private val _verifiedRole = MutableStateFlow("user")
        val verifiedRole: StateFlow<String> = _verifiedRole

        /** Reads only the canonical AuthState; feature screens must not restore sessions. */
        fun getCurrentUserId(): String? =
            SupabaseRepository.getInstance().getCurrentUserId()

        fun getCurrentUserEmail(): String? =
            SupabaseRepository.getInstance().authState.value.authenticatedSessionSnapshot()?.email

        fun getCurrentUserMeta(key: String): String? = runCatching {
            if (!isSupabaseAvailable) null
            else client?.auth?.currentUserOrNull()?.userMetadata
                ?.get(key)?.toString()?.trim('"')
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        }.getOrNull()

        /**
         * قراءة الرتبة الرسمية الموثقة سحابياً من app_metadata في جلسة Supabase Auth
         * (حيث يتم حقن role: "developer" عند ترقية الحساب من لوحة التحكم أو SQL).
         */
        fun getCurrentUserAppRole(): String? =
            SupabaseRepository.getInstance().authState.value.authenticatedSessionSnapshot()?.role

        fun isDeveloperRole(role: String?): Boolean {
            if (role.isNullOrBlank()) return false
            val clean = role.trim().lowercase(java.util.Locale.ROOT)
            return clean in setOf("developer", "admin", "owner", "مطور", "مكور")
        }

        /** Account-level admin role, separate from developer-console authorization. */
        fun isAdminRole(role: String?): Boolean {
            if (role.isNullOrBlank()) return false
            val clean = role.trim().lowercase(java.util.Locale.ROOT)
            return isDeveloperRole(clean) || clean in setOf("special", "خاص")
        }

        /**
         * Authorization roles must come exclusively from server-managed app_metadata.
         * Database profile fields and user_metadata are not trusted role sources.
         */
        fun getUserRoleFromMetadata(): String {
            val role = SupabaseRepository.getInstance().authState.value
                .authenticatedSessionSnapshot()?.role ?: "user"
            _verifiedRole.value = role
            return role
        }

        internal fun publishVerifiedRole(role: String) {
            _verifiedRole.value = role
        }

        fun clearVerifiedRole() {
            _verifiedRole.value = "user"
        }

        suspend fun refreshVerifiedRole(): String =
            SupabaseRepository.getInstance().refreshAuthenticatedRole()

        suspend fun isAuthAdmin(): Boolean = runCatching {
            // "special" is an account category, not an authorization role for admin APIs.
            isDeveloperRole(getUserRoleFromMetadata())
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(false)

        suspend fun register(email: String, pass: String, customId: String? = null, displayName: String? = null): Boolean = runCatching {
            val res = SupabaseRepository.getInstance().register(email, pass, customId, displayName)
            res.isSuccess
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(false)


        suspend fun resetPassword(email: String): Boolean = runCatching {
            if (!isSupabaseAvailable) return false
            val client = client ?: return false
            client.auth.resetPasswordForEmail(
                email = email,
                redirectUrl = SupabaseConfig.PASSWORD_RESET_REDIRECT_URL
            )
            // ق85: سجّل نية الاستعادة قبل وصول الرابط — بها يميّز
            // معالج qabas://auth هذا الرابط عن رابط تأكيد البريد.
            PasswordRecoveryManager.markRequested(AppServices.appContext)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "resetPassword failed: ${it.message}") }.getOrDefault(false)

        suspend fun loginWithGoogle(idToken: String): Boolean = runCatching {
            if (!isSupabaseAvailable) return false
            val client = client ?: return false
            client.auth.signInWith(IDToken) {
                this.idToken = idToken
                this.provider = Google
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "loginWithGoogle failed: ${it.message}") }.getOrDefault(false)

        // ── Batch 6 Priority 3: email verification (real Supabase Auth state) ──
        //
        // The confirmation state is read from the Auth user object itself
        // (`emailConfirmedAt`): null means the address was never confirmed.
        // The client cannot read the project-side "Confirm email" switch, so
        // there is no "verification disabled on the server" state to show:
        // if the owner disabled confirmation server-side, Supabase confirms
        // every new address immediately and this simply always reports true —
        // the UI never shows a verification prompt it cannot verify.
        // Google sign-ins are confirmed by Google itself (emailConfirmedAt is
        // set by the provider), so Google users never hit the banner.

        /** True when the current Auth user's email is confirmed, false when it is not, null when unknown (no session / Supabase unavailable). */
        fun isEmailConfirmed(): Boolean? = runCatching {
            if (!isSupabaseAvailable) return null
            val user = client?.auth?.currentUserOrNull() ?: return null
            user.emailConfirmedAt != null
        }.getOrNull()

        /**
         * Refreshes the Auth user from the server and records the confirmation
         * state in `qabas_prefs` (`email_confirmed`). The cloud-sync gate in
         * [UserPreferencesManager] reads that flag: it blocks sync only when
         * the flag is explicitly false. Absent flag (older installs, no session)
         * means "unknown" and sync stays allowed, so nothing changes for
         * existing users until a login/registration records a real state.
         */
        suspend fun refreshEmailConfirmationState(): Boolean? = runCatching {
            if (!isSupabaseAvailable) return null
            val client = client ?: return null
            runCatching { client.auth.retrieveUserForCurrentSession(updateSession = true) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            val confirmed = client.auth.currentUserOrNull()?.emailConfirmedAt != null
            runCatching {
                AppServices.appContext
                    .getSharedPreferences("qabas_prefs", android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("email_confirmed", confirmed).apply()
            }
            confirmed
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()

        /** Re-sends the signup confirmation email via Supabase Auth (`resend`, type signup). Returns false when the server refuses (e.g. rate-limited: one request per 60s). */
        suspend fun resendSignupConfirmation(email: String): Boolean = runCatching {
            if (!isSupabaseAvailable) return false
            val client = client ?: return false
            client.auth.resendEmail(OtpType.Email.SIGNUP, email.trim())
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "resendSignupConfirmation failed: ${it.message}") }.getOrDefault(false)

        // ── Batch 6 Priority 3: real account deletion ──

        /**
         * Asks the server-side `delete-account` Edge Function to delete the
         * caller's Auth user (service_role) together with their user-owned
         * rows. The function is authoritative: the anon key cannot delete its
         * own Auth user, so a client-only delete can never be complete.
         * Returns true only when the function reports `ok: true`.
         */
        suspend fun invokeDeleteAccountFunction(): Boolean = runCatching {
            if (!isSupabaseAvailable) return false
            val client = client ?: return false
            val response = client.functions.invoke(
                function = "delete-account",
                body = buildJsonObject { put("confirm", true) }
            )
            val body = response.body<JsonObject>()
            body["ok"]?.jsonPrimitive?.booleanOrNull == true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "invokeDeleteAccountFunction failed: ${it.message}") }.getOrDefault(false)

        /**
         * Best-effort client-side deletion of the caller's own rows, used as a
         * fallback when the `delete-account` function is not deployed yet and
         * as defence-in-depth after it runs. Each table is attempted
         * independently and reported separately — RLS may legitimately deny
         * some deletes, so a false here never means "deletion is complete".
         * The caller must check [invokeDeleteAccountFunction] for the real
         * Auth-user deletion and must never claim completion from this alone.
         */
        suspend fun deleteOwnAccountRows(userId: String): Map<String, Boolean> {
            val client = client ?: return emptyMap()
            val byUserId = listOf(
                "user_settings",
                "user_api_keys",
                "user_push_tokens",
                "saved_items",
                "library_reading_state",
                "reel_likes",
                "reel_bookmarks",
                "reel_history",
                "reel_comments",
                // ق156: جداول مملوكة للمستخدم كانت تُترك بعد الحذف —
                // نقاطه وسجله (user_points/points_ledger)، وأصواته
                // (review_helpful_votes)، وأحداثه (analytics_events)،
                // ومهامه وتوليداته (studio_jobs/ai_generations)،
                // ومراجعاته (app_reviews)، ومشاريعه (projects).
                "user_points",
                "points_ledger",
                "review_helpful_votes",
                "analytics_events",
                "studio_jobs",
                "ai_generations",
                "app_reviews",
                "projects"
            )
            val results = linkedMapOf<String, Boolean>()
            for (table in byUserId) {
                results[table] = runCatching {
                    client.postgrest.from(table).delete { filter { eq("user_id", userId) } }
                    true
                }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.w(TAG, "deleteOwnAccountRows: $table failed: ${it.message}") }
                    .getOrDefault(false)
            }
            results["users"] = runCatching {
                client.postgrest.from("users").delete { filter { eq("id", userId) } }
                true
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.w(TAG, "deleteOwnAccountRows: users failed: ${it.message}") }
                .getOrDefault(false)
            // ق156: صفوف بمفاتيح أخرى — المرآة العامة (profiles) وصف
            // التوثيق (verified_creators) بمفتاح id، والمتابعات
            // (creator_follows) بمفتاحي follower_id وcreator_id معاً:
            // متابعاته هو، ومتابعو ملفه هو (وإلا بقيت قوائم متابعين
            // تشير لحساب محذوف).
            results["profiles"] = runCatching {
                client.postgrest.from("profiles").delete { filter { eq("id", userId) } }
                true
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.w(TAG, "deleteOwnAccountRows: profiles failed: ${it.message}") }
                .getOrDefault(false)
            results["verified_creators"] = runCatching {
                client.postgrest.from("verified_creators").delete { filter { eq("id", userId) } }
                true
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.w(TAG, "deleteOwnAccountRows: verified_creators failed: ${it.message}") }
                .getOrDefault(false)
            results["creator_follows_as_follower"] = runCatching {
                client.postgrest.from("creator_follows").delete { filter { eq("follower_id", userId) } }
                true
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.w(TAG, "deleteOwnAccountRows: creator_follows(follower) failed: ${it.message}") }
                .getOrDefault(false)
            results["creator_follows_as_creator"] = runCatching {
                client.postgrest.from("creator_follows").delete { filter { eq("creator_id", userId) } }
                true
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.w(TAG, "deleteOwnAccountRows: creator_follows(creator) failed: ${it.message}") }
                .getOrDefault(false)
            return results
        }

        suspend fun updatePassword(newPassword: String): Boolean = runCatching {
            val client = client ?: return false
            client.auth.updateUser {
                password = newPassword
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "updatePassword failed: ${it.message}") }.getOrDefault(false)

        /**
         * Password changes originating from the recovery screen must be backed
         * by a verified Supabase recovery deep-link session.
         */
        suspend fun updateRecoveredPassword(newPassword: String): Boolean = runCatching {
            if (!PasswordRecoveryManager.isRecoveryVerified.value) return false
            val client = client ?: return false
            if (client.auth.currentSessionOrNull() == null) return false
            client.auth.updateUser {
                password = newPassword
            }
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "updateRecoveredPassword failed: ${it.message}") }.getOrDefault(false)

        /** Route every application logout path through the repository cleanup. */
        suspend fun logout(): Boolean =
            SupabaseRepository.getInstance().logout().isSuccess

        suspend fun diagnoseSignInAttempt(email: String, pass: String): AuthDiagnosticsResult {
            if (!isSupabaseAvailable) {
                return AuthDiagnosticsResult(
                    isSuccess = false,
                    hasSession = false,
                    rawErrorMessage = "سحابة Supabase غير مهيأة",
                    friendlyErrorMessage = "الخدمات السحابية غير مهيأة في هذه النسخة. تواصل مع الدعم."
                )
            }
            return try {
                client?.auth?.signInWith(Email) {
                    this.email = email
                    this.password = pass
                }
                val currentSession = client?.auth?.currentSessionOrNull()
                val uid = currentSession?.user?.id ?: client?.auth?.currentUserOrNull()?.id
                AuthDiagnosticsResult(
                    isSuccess = uid != null,
                    hasSession = currentSession != null,
                    userId = uid,
                    rawErrorMessage = null
                )
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                // التفاصيل الخام (روابط/مضيفون/أكواد) تبقى في السجلات فقط — لا تُعرض للمستخدم
                Log.e(TAG, "diagnoseSignInAttempt failed: ${e.message}", e)
                val safe = describeAuthFailure(e)
                AuthDiagnosticsResult(
                    isSuccess = false,
                    hasSession = false,
                    userId = null,
                    rawErrorMessage = e.message,
                    friendlyErrorMessage = safe.message,
                    isNetworkError = safe.isNetwork
                )
            }
        }

        /** نتيجة تحليل خطأ المصادقة بنسخة آمنة للعرض (بدون أي معلومات تقنية) */
        data class SafeAuthError(val message: String, val isNetwork: Boolean)

        /**
         * يحوّل أي استثناء مصادقة إلى رسالة عربية آمنة للشاشة.
         * لا تُعرض أبداً: الروابط، أسماء المضيفين، أكواد HTTP، أو نصوص المكتبات —
         * كشف مضيف السحابة يكشف بنية المشروع.
         */
        fun describeAuthFailure(throwable: Throwable?): SafeAuthError {
            var current = throwable
            var depth = 0
            while (current != null && depth < 6) {
                val message = current.message.orEmpty()
                when {
                    current is java.net.UnknownHostException ||
                        message.contains("Unable to resolve host", ignoreCase = true) ||
                        message.contains("No address associated", ignoreCase = true) ->
                        return SafeAuthError(
                            "تعذّر الوصول إلى خوادم خادم المسلم. تحقق من اتصالك بالإنترنت ثم أعد المحاولة.",
                            isNetwork = true
                        )
                    current is java.net.SocketTimeoutException ||
                        message.contains("timeout", ignoreCase = true) ||
                        message.contains("timed out", ignoreCase = true) ->
                        return SafeAuthError(
                            "استغرق الاتصال وقتاً طويلاً. تحقق من سرعة الشبكة وأعد المحاولة.",
                            isNetwork = true
                        )
                    current is javax.net.ssl.SSLException ||
                        message.contains("Unable to connect", ignoreCase = true) ||
                        message.contains("failed to connect", ignoreCase = true) ||
                        message.contains("Connection refused", ignoreCase = true) ->
                        return SafeAuthError(
                            "تعذّر إتمام الاتصال الآمن بالخادم. تحقق من الشبكة وأعد المحاولة.",
                            isNetwork = true
                        )
                    message.contains("Invalid login credentials", ignoreCase = true) ||
                        message.contains("invalid_grant", ignoreCase = true) ||
                        message.contains("Invalid_credentials", ignoreCase = true) ->
                        return SafeAuthError("بيانات الدخول غير صحيحة. راجع البريد وكلمة المرور.", isNetwork = false)
                    message.contains("Email not confirmed", ignoreCase = true) ->
                        return SafeAuthError("البريد الإلكتروني غير مؤكد بعد. أكّد بريدك ثم أعد المحاولة.", isNetwork = false)
                    message.contains("already registered", ignoreCase = true) ->
                        return SafeAuthError("هذا البريد مسجّل مسبقاً. استخدم شاشة تسجيل الدخول.", isNetwork = false)
                    message.contains("rate limit", ignoreCase = true) ||
                        message.contains("too many", ignoreCase = true) ->
                        return SafeAuthError("محاولات كثيرة خلال وقت قصير. انتظر قليلاً ثم أعد المحاولة.", isNetwork = false)
                }
                current = current.cause
                depth++
            }
            return SafeAuthError(
                "تعذّر تسجيل الدخول حالياً. أعد المحاولة أو تحقق من اتصالك بالإنترنت.",
                isNetwork = false
            )
        }
    }

    fun isSyntheticOrLocalUserId(userId: String?): Boolean {
        if (userId.isNullOrBlank()) return true
        return userId == "local_user" ||
               userId.startsWith("dev_") ||
               userId.startsWith("local_") ||
               userId.startsWith("anon_")
    }

    // ==========================================
    // Profiles Operations
    // ==========================================
    object Profiles {
        /** Fetches one bounded, owner-scoped snapshot with a single PostgREST RPC. */
        suspend fun getCurrentProfileSnapshot(expectedUserId: String): CurrentProfileSnapshot? {
            return try {
                if (expectedUserId.isBlank()) return null
                val initialUid = Auth.getCurrentUserId() ?: return null
                if (initialUid != expectedUserId) return null
                val client = client ?: return null

                val payload = client.postgrest.rpc("get_current_profile_snapshot")
                    .decodeAs<CurrentProfileSnapshotPayload>()

                // Discard a response if the authenticated account changed while it was in flight.
                if (Auth.getCurrentUserId() != initialUid) return null
                payload.toDomain()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w(TAG, "getCurrentProfileSnapshot failed (${error.javaClass.simpleName})")
                null
            }
        }

        suspend fun syncUserProfile(
            userId: String,
            displayName: String?,
            email: String? = null,
            avatarUrl: String? = null,
            preferencesJson: String? = null
        ): Boolean {
            if (isSyntheticOrLocalUserId(userId)) {
                Log.d(TAG, "syncUserProfile skipped for synthetic/local userId: $userId")
                return false
            }
            return runCatching {
                val client = client ?: return false
                val existing = client.postgrest.from("profiles").select {
                    filter { eq("id", userId) }
                    limit(1)
                }.decodeSingleOrNull<ProfileRow>()

                if (existing == null) {
                    // The role is assigned only on insert; updates must never demote admins.
                    client.postgrest.from("profiles").insert(
                        ProfileRow(
                            id = userId,
                            email = email,
                            fullName = displayName,
                            avatarUrl = avatarUrl,
                            role = "user"
                        )
                    )
                } else {
                    val patch = buildJsonObject {
                        email?.let { put("email", it) }
                        displayName?.let { put("full_name", it) }
                        avatarUrl?.let { put("avatar_url", it) }
                    }
                    if (patch.isNotEmpty()) {
                        client.postgrest.from("profiles").update(patch) {
                            filter { eq("id", userId) }
                        }
                    }
                }

                // Confirm the mirror row is readable and contains the requested identity fields.
                val verified = client.postgrest.from("profiles").select {
                    filter { eq("id", userId) }
                    limit(1)
                }.decodeSingleOrNull<ProfileRow>()
                    ?: throw IllegalStateException("Profile mirror row was not returned after sync")
                if (displayName != null && verified.fullName?.trim() != displayName.trim()) {
                    throw IllegalStateException("Profile mirror did not confirm the requested display name")
                }
                if (email != null && !verified.email.equals(email, ignoreCase = true)) {
                    throw IllegalStateException("Profile mirror did not confirm the requested email")
                }
                true
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { err ->
                if (err.message?.contains("permission denied") == true || err.message?.contains("42501") == true) {
                    Log.w(TAG, "syncUserProfile RLS/permission denied for $userId: ${err.message}")
                } else {
                    Log.e(TAG, "syncUserProfile failed: ${err.message}")
                }
            }.getOrDefault(false)
        }

        suspend fun getUserProfile(userId: String): ProfileRow? {
            if (isSyntheticOrLocalUserId(userId)) {
                Log.d(TAG, "getUserProfile skipped for synthetic/local userId: $userId")
                return null
            }
            return runCatching {
                val client = client ?: return null
                client.postgrest.from("profiles").select {
                    filter {
                        eq("id", userId)
                    }
                    limit(1)
                }.decodeSingleOrNull<ProfileRow>()
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { err ->
                if (err.message?.contains("permission denied") == true || err.message?.contains("42501") == true) {
                    Log.w(TAG, "getUserProfile RLS/permission denied for $userId: ${err.message}")
                } else {
                    Log.e(TAG, "getUserProfile failed: ${err.message}")
                }
            }.getOrNull()
        }

            }

    // ==========================================
    // UserSettings Operations
    // ==========================================
    object UserSettings {
        suspend fun saveUserSettings(userId: String, jsonPayload: String): Boolean {
            if (isSyntheticOrLocalUserId(userId)) {
                Log.d(TAG, "saveUserSettings skipped for synthetic/local userId: $userId")
                return false
            }
            return runCatching {
                val client = client ?: return false
                val row = UserSettingsRow(
                    userId = userId,
                    preferencesJson = jsonPayload,
                    updatedAt = java.time.Instant.now().toString()
                )
                client.postgrest.from("user_settings").upsert(row)
                true
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { err ->
                if (err.message?.contains("permission denied") == true || err.message?.contains("42501") == true) {
                    Log.w(TAG, "saveUserSettings RLS/permission denied for $userId: ${err.message}")
                } else {
                    Log.e(TAG, "saveUserSettings failed: ${err.message}")
                }
            }.getOrDefault(false)
        }

        suspend fun getUserSettings(userId: String): UserSettingsRow? {
            if (isSyntheticOrLocalUserId(userId)) {
                Log.d(TAG, "getUserSettings skipped for synthetic/local userId: $userId")
                return null
            }
            return runCatching {
                val client = client ?: return null
                client.postgrest.from("user_settings").select {
                    filter {
                        eq("user_id", userId)
                    }
                    limit(1)
                }.decodeSingleOrNull<UserSettingsRow>()
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { err ->
                if (err.message?.contains("permission denied") == true || err.message?.contains("42501") == true) {
                    Log.w(TAG, "getUserSettings RLS/permission denied for $userId: ${err.message}")
                } else {
                    Log.e(TAG, "getUserSettings failed: ${err.message}")
                }
            }.getOrNull()
        }

        suspend fun saveUserBio(userId: String, bio: String): Boolean {
            val existing = getUserSettings(userId)
            val json = try {
                val currentObj = if (!existing?.preferencesJson.isNullOrBlank()) {
                    org.json.JSONObject(existing!!.preferencesJson)
                } else {
                    org.json.JSONObject()
                }
                currentObj.put("bio", bio)
                currentObj.toString()
            } catch (e: Exception) {
                org.json.JSONObject().put("bio", bio).toString()
            }
            return saveUserSettings(userId, json)
        }

    }


    // ==========================================
    // AppReviews Operations
    // ==========================================
    object AppReviews {
        @Serializable
        private data class HelpfulVoteRow(
            @SerialName("review_id") val reviewId: String = ""
        )

        @Serializable
        private data class ReviewReportRow(
            @SerialName("review_id") val reviewId: String = "",
            @SerialName("reporter_id") val reporterId: String = "",
            val reason: String = "",
            @SerialName("created_at") val createdAt: String? = null
        )

        
/**
         * عدد أصوات "مفيد" الحقيقي من صفوف `review_helpful_votes`؛ عند غياب
         * الجدول (قبل تطبيق الترحيل) يُبقي العدد المخزّن في الصف نفسه.
         */
        private suspend fun realHelpfulCounts(): Map<String, Int> = runCatching {
            val client = client ?: return emptyMap()
            client.postgrest.from("review_helpful_votes").select(
                columns = io.github.jan.supabase.postgrest.query.Columns.list("review_id")
            ) {
                limit(10_000)
            }.decodeList<HelpfulVoteRow>()
                .groupingBy { it.reviewId }.eachCount()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "realHelpfulCounts failed: ${it.message}") }
            .getOrDefault(emptyMap())

        suspend fun getAppReviews(): Result<List<AppReviewDto>> = runCatching {
            if (!isSupabaseAvailable) emptyList()
            else {
                val client = client ?: return@runCatching emptyList()
                val publicList = client.postgrest.from("app_reviews_public").select {
                    order("created_at", Order.DESCENDING)
                }.decodeList<AppReviewDto>()
                val counts = realHelpfulCounts()
                // العرض العام قد لا يكشف user_id؛ ندمج مراجعتي الخاصة من
                // الجدول نفسه حتى تظهر أزرار التعديل/الحذف لصاحبها دائماً.
                val myReview = getMyReview().getOrNull()
                val uid = Auth.getCurrentUserId()
                publicList.map { review ->
                    var fixed = review
                    if (counts.isNotEmpty()) {
                        fixed = fixed.copy(helpfulCount = counts[review.id] ?: 0)
                    }
                    if (myReview != null && review.id == myReview.id && uid != null) {
                        fixed = fixed.copy(userId = uid)
                    }
                    fixed
                }
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

        /** مراجعة المستخدم الحالي (واحدة فقط) أو null؛ null أيضاً عند غياب الجدول. */
        suspend fun getMyReview(): Result<AppReviewDto?> = runCatching {
            if (!isSupabaseAvailable) return Result.success(null)
            val client = client ?: return Result.success(null)
            val uid = Auth.getCurrentUserId() ?: return Result.success(null)
            client.postgrest.from("app_reviews").select {
                filter { eq("user_id", uid) }
                order("created_at", Order.DESCENDING)
                limit(1)
            }.decodeSingleOrNull<AppReviewDto>()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

        /**
         * إرسال مراجعة جديدة. يشترط مستخدماً مسجّلاً وتعليقاً غير فارغ،
         * ويرفض وجود مراجعة سابقة (مراجعة واحدة لكل مستخدم — للتعديل
         * استخدم updateMyReview). `verified_user` صحيح فقط عندما يكون
         * بريد المستخدم مؤكداً فعلاً في Supabase Auth
         * (Auth.isEmailConfirmed)؛ لا يوجد نظام توثيق آخر بعد.
         */
        suspend fun submitAppReview(
            rating: Int,
            comment: String,
            authorName: String,
            category: String = "overall"
        ): Result<Unit> = runCatching {
            if (!isSupabaseAvailable) return Result.failure(IllegalStateException("Supabase not available"))
            val client = client ?: return Result.failure(IllegalStateException("Supabase client is null"))
            val uid = Auth.getCurrentUserId()
                ?: return Result.failure(IllegalStateException("يلزم تسجيل الدخول لإرسال تقييم"))
            if (comment.isBlank()) {
                return Result.failure(IllegalArgumentException("اكتب تعليقاً قبل الإرسال"))
            }
            if (getMyReview().getOrNull() != null) {
                return Result.failure(
                    IllegalStateException("لديك تقييم بالفعل — يمكنك تعديله بدل إرسال تقييم ثانٍ")
                )
            }
            val review = AppReviewDto(
                id = UUID.randomUUID().toString(),
                userId = uid,
                authorName = authorName.ifBlank { "مستخدم خادم المسلم" },
                rating = rating.coerceIn(1, 5),
                categoryRating = category,
                appVersion = "v${BuildConfig.VERSION_NAME}",
                deviceModel = Build.MODEL ?: "Android Device",
                comment = comment.trim(),
                helpfulCount = 0,
                verifiedUser = Auth.isEmailConfirmed() == true,
                createdAt = java.time.Instant.now().toString()
            )
            client.postgrest.from("app_reviews").insert(review)
            Unit
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

        /** تعديل مراجعتي الخاصة فقط (الفلترة بـ id + user_id). */
        suspend fun updateMyReview(
            reviewId: String,
            rating: Int,
            comment: String,
            category: String = "overall"
        ): Result<Unit> = runCatching {
            if (!isSupabaseAvailable) return Result.failure(IllegalStateException("Supabase not available"))
            val client = client ?: return Result.failure(IllegalStateException("Supabase client is null"))
            val uid = Auth.getCurrentUserId()
                ?: return Result.failure(IllegalStateException("يلزم تسجيل الدخول لتعديل تقييم"))
            if (comment.isBlank()) {
                return Result.failure(IllegalArgumentException("اكتب تعليقاً قبل الحفظ"))
            }
            client.postgrest.from("app_reviews").update(
                mapOf(
                    "rating" to rating.coerceIn(1, 5),
                    "comment" to comment.trim(),
                    "category_rating" to category,
                    "app_version" to "v${BuildConfig.VERSION_NAME}"
                )
            ) {
                filter {
                    eq("id", reviewId)
                    eq("user_id", uid)
                }
            }
            Unit
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

        /** حذف مراجعتي الخاصة فقط (الفلترة بـ id + user_id). */
        suspend fun deleteMyReview(reviewId: String): Result<Unit> = runCatching {
            if (!isSupabaseAvailable) return Result.failure(IllegalStateException("Supabase not available"))
            val client = client ?: return Result.failure(IllegalStateException("Supabase client is null"))
            val uid = Auth.getCurrentUserId()
                ?: return Result.failure(IllegalStateException("يلزم تسجيل الدخول لحذف تقييم"))
            client.postgrest.from("app_reviews").delete {
                filter {
                    eq("id", reviewId)
                    eq("user_id", uid)
                }
            }
            Unit
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

        /** بلاغ على مراجعة: صف واحد في `review_reports` (بلا واجهة إشراف بعد). */
        suspend fun submitReviewReport(reviewId: String, reason: String): Result<Unit> = runCatching {
            if (!isSupabaseAvailable) return Result.failure(IllegalStateException("Supabase not available"))
            val client = client ?: return Result.failure(IllegalStateException("Supabase client is null"))
            val uid = Auth.getCurrentUserId()
                ?: return Result.failure(IllegalStateException("يلزم تسجيل الدخول للإبلاغ"))
            client.postgrest.from("review_reports").insert(
                ReviewReportRow(
                    reviewId = reviewId,
                    reporterId = uid,
                    reason = reason.trim().take(200),
                    createdAt = java.time.Instant.now().toString()
                )
            )
            Unit
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

        /**
         * تبديل صوت "مفيد": صوت واحد لكل مستخدم لكل مراجعة (المفتاح
         * المركّب user_id + review_id في `review_helpful_votes`). يعيد
         * الحالة الجديدة: true إن صوّت الآن، false إن سحب صوته. لا يمسّ
         * عمود helpful_count المخزّن — العدد يُحسب من صفوف الأصوات.
         */
        suspend fun toggleHelpfulVote(reviewId: String): Result<Boolean> = runCatching {
            if (!isSupabaseAvailable) return Result.failure(IllegalStateException("Supabase not available"))
            val client = client ?: return Result.failure(IllegalStateException("Supabase client is null"))
            val uid = Auth.getCurrentUserId()
                ?: return Result.failure(IllegalStateException("يلزم تسجيل الدخول للتصويت"))
            val existing = client.postgrest.from("review_helpful_votes").select {
                filter {
                    eq("user_id", uid)
                    eq("review_id", reviewId)
                }
                limit(1)
            }.decodeSingleOrNull<HelpfulVoteRow>()
            if (existing != null) {
                client.postgrest.from("review_helpful_votes").delete {
                    filter {
                        eq("user_id", uid)
                        eq("review_id", reviewId)
                    }
                }
                false
            } else {
                client.postgrest.from("review_helpful_votes").insert(
                    kotlinx.serialization.json.buildJsonObject {
                        put("user_id", uid)
                        put("review_id", reviewId)
                        put("created_at", java.time.Instant.now().toString())
                    }
                )
                true
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }

        /** معرّفات المراجعات التي صوّت لها المستخدم الحالي بـ"مفيد". */
        suspend fun getMyHelpfulVoteReviewIds(): Set<String> = runCatching {
            val client = client ?: return emptySet()
            val uid = Auth.getCurrentUserId() ?: return emptySet()
            client.postgrest.from("review_helpful_votes").select(
                columns = io.github.jan.supabase.postgrest.query.Columns.list("review_id")
            ) {
                filter { eq("user_id", uid) }
                limit(10_000)
            }.decodeList<HelpfulVoteRow>().map { it.reviewId }.toSet()
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "getMyHelpfulVoteReviewIds failed: ${it.message}") }
            .getOrDefault(emptySet())
    }

    // ==========================================
    // Feedback Operations
    // ==========================================
    object Feedback {
    }

    // ==========================================
    // Storage Operations
    // ==========================================
    object Storage {
        /**
         * السلال العامة التي تُسرد ملفاتها في مكتبة الوسائط — عامة فقط.
         * ق89: أُخرجت «bug_reports» من القائمة: سلة خاصة منذ هجرة
         * 202611010004 (public=false وقراءة للمالك المصدَّق أو دعم
         * فقط)، فكان listFiles يبني لها روابط عامة ترفض 403 وتظهر
         * لقطات بلاغات الدعم في المكتبة كوسائط سحابية لا تفتح؛ ولقطات
         * البلاغات تُعرض من صفوفها في قاعدة البيانات (مسار الكائن)
         * لا من سرد المكتبة، فسردها هنا كان تسرباً لا ميزة.
         */
        val DEFAULT_BUCKETS = listOf("media-assets", "audio-tracks")

        /**
         * Return the access JWT for the active Supabase session. Reflection keeps this
         * compatible with the session property naming used by the project's SDK version.
         */
        private fun currentAccessToken(): String? {
            val session = runCatching { client?.auth?.currentSessionOrNull() }.getOrNull() ?: return null
            val tokenMethod = session.javaClass.methods.firstOrNull { method ->
                method.parameterTypes.isEmpty() &&
                    method.name.lowercase().replace("_", "").contains("accesstoken")
            } ?: return null
            return runCatching { tokenMethod.invoke(session) as? String }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
        }

        private data class SignedUrlCacheEntry(
            val url: String,
            val expiresAtMillis: Long
        )

        private val signedUrlCache = ConcurrentHashMap<String, SignedUrlCacheEntry>()

        private val rawHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.MINUTES)
                .writeTimeout(10, TimeUnit.MINUTES)
                .build()
        }

        
        
        /** جسم طلب عدّاد: يبث البايتات المرسلة أثناء الرفع (عداد رقمي حقيقي). */
        private class CountingRequestBody(
            private val file: File,
            private val mime: String,
            private val onProgress: (sent: Long, total: Long) -> Unit
        ) : RequestBody() {
            override fun contentType() = mime.toMediaType()
            override fun contentLength() = file.length()
            override fun writeTo(sink: BufferedSink) {
                val total = file.length()
                var sent = 0L
                file.inputStream().use { inp ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        sink.write(buf, 0, n)
                        sent += n
                        onProgress(sent, total)
                    }
                }
            }
        }

        /**
         * رفع متدفق من ملف (بلا تحميل كامل في الذاكرة) مع عدّاد تقدم.
         * يُعيد الرابط العام أو null — والسبب التفصيلي في Log للتشخيص.
         */
        /** Upload a private account-owned file using the active user's JWT and Storage RLS. */
        suspend fun uploadPrivateFileWithProgress(
            bucketName: String,
            path: String,
            file: File,
            contentType: String,
            // (ق63) upsert=false كان مكتوباً داخل التابع بلا مفرّ: مسار
            // تسجيل المشروع حتمي (المشروع + اسم الملف) فكانت إعادة
            // التسجيل بنفس الاسم تصطدم 409 وتفشل بصمت. الافتراضي false
            // يبقى للمسارات الفريدة (أذان شخصي UUID)؛ والتسجيل يمرر true.
            upsert: Boolean = false,
            onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
        ): Boolean = withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists() || file.length() <= 0L) return@runCatching false
                val base = SupabaseConfig.url.trimEnd('/')
                val anon = SupabaseConfig.key
                if (anon.isBlank()) return@runCatching false
                val bearerToken = currentAccessToken() ?: return@runCatching false
                val encodedPath = encodeObjectPath(path)
                val request = Request.Builder()
                    .url("$base/storage/v1/object/$bucketName/$encodedPath")
                    .header("apikey", anon)
                    .header("Authorization", "Bearer $bearerToken")
                    .header("x-upsert", if (upsert) "true" else "false")
                    .post(CountingRequestBody(file, contentType, onProgress))
                    .build()
                executeUploadWithRetry(request).use { response ->
                    if (!response.isSuccessful) {
                        Log.e(TAG, "private upload HTTP ${response.code}: ${response.body?.string().orEmpty().take(200)}")
                        false
                    } else true
                }
            }.onFailure { if (it is CancellationException) throw it }.onFailure { Log.e(TAG, "private upload failed: ${it.message}", it) }.getOrDefault(false)
        }

        /** Upload a project voice recording to the private, owner-scoped bucket. */
        suspend fun uploadPrivateProjectRecording(
            projectId: String,
            file: File,
            onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
        ): String? {
            val uid = Auth.getCurrentUserId() ?: return null
            val safeProjectId = projectId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)
            val extension = file.extension.lowercase().takeIf { it.matches(Regex("[a-z0-9]{2,5}")) } ?: "m4a"
            val path = "$uid/$safeProjectId/voice_${file.nameWithoutExtension.take(48)}.$extension"
            val contentType = when (extension) {
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                "ogg" -> "audio/ogg"
                "aac" -> "audio/aac"
                else -> "audio/mp4"
            }
            val uploaded = uploadPrivateFileWithProgress(
                bucketName = "project-recordings",
                path = path,
                file = file,
                contentType = contentType,
                // (ق63) المسار حتمي لكل مشروع: إعادة التسجيل بنفس اسم
                // الملف يجب أن تستبدل التسجيل القديم لا أن تفشل 409.
                upsert = true,
                onProgress = onProgress
            )
            return path.takeIf { uploaded }
        }

        suspend fun uploadFileWithProgress(
            bucketName: String = "media-assets",
            path: String,
            file: File,
            contentType: String = "video/mp4",
            upsert: Boolean = true,
            onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
        ): String? = withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists() || file.length() <= 0) {
                    Log.e(TAG, "uploadFileWithProgress: missing/empty file ${file.absolutePath}")
                    return@runCatching null
                }
                val base = SupabaseConfig.url.trimEnd('/')
                // نفس مفتاح عميل PostgREST/Storage — يمنع انفصال مصدري المفاتيح عن بعضهما
                val anon = SupabaseConfig.key
                if (anon.isBlank()) {
                    Log.e(TAG, "uploadFileWithProgress: blank anon key")
                    return@runCatching null
                }
                val bearerToken = currentAccessToken() ?: anon
                // (ق63) المسار يُرمَّز مقطعاً مقطعاً قبل بناء الرابط: اسم
                // ملف أصلي بمسافات أو عربية (CentralMediaManager يبني
                // المسار من file.name) كان يرفضه OkHttp أصلاً، و`#`/`?`
                // فيه كانت تقطع الرابط العام المعاد وتخزّن رابطاً مكسوراً.
                val encodedPath = encodeObjectPath(path)
                val req = Request.Builder()
                    .url("$base/storage/v1/object/$bucketName/$encodedPath")
                    .header("apikey", anon)
                    .header("Authorization", "Bearer $bearerToken")
                    .header("x-upsert", if (upsert) "true" else "false")
                    .post(CountingRequestBody(file, contentType, onProgress))
                    .build()
                executeUploadWithRetry(req).use { resp ->
                    if (!resp.isSuccessful) {
                        Log.e(TAG, "uploadFileWithProgress HTTP ${resp.code}: ${resp.body?.string().orEmpty().take(200)}")
                        return@runCatching null
                    }
                    "$base/storage/v1/object/public/$bucketName/$encodedPath"
                }
            }.onFailure { if (it is CancellationException) throw it }.onFailure { Log.e(TAG, "uploadFileWithProgress failed: ${it.message}") }.getOrNull()
        }

        suspend fun uploadFile(
            bucketName: String = "media-assets",
            path: String,
            data: ByteArray,
            upsert: Boolean = true
        ): String? = runCatching {
            val client = client ?: return null
            client.storage.from(bucketName).upload(path, data) {
                this.upsert = upsert
            }
            client.storage.from(bucketName).publicUrl(path)
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "uploadFile failed: ${it.message}") }.getOrNull()

        
/**
         * (ق63) ترميز مقاطع مسار الكائن مقطعاً مقطعاً — المسار الخام بمسافات
         * أو عربية أو `#`/`?` يكسر رابط الطلب (OkHttp يرفض المسافات) ويعيد
         * رابطاً عاماً مكسوراً حتى حين ينجح الطلب. كان الرفع الخاص يرمّز
         * والرفع العام لا — الآن دالة واحدة مشتركة للمسارين.
         */
        private fun encodeObjectPath(path: String): String =
            path.split('/').joinToString("/") {
                java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20")
            }

/**
         * (ق63) تنفيذ طلب رفع مع محاولة إضافية واحدة عند عطل شبكة عابر
         * (IOException) فقط — أخطاء HTTP (401/403/409/413) حاسمة ولا تُعاد،
         * والتحقق من الملف/المفتاح/الرمز قبل الطلب لا يُعاد أصلاً. جسم
         * الطلب يُعاد فتحه من الملف في كل محاولة (CountingRequestBody
         * يفتح مجرى جديداً في كل writeTo) فلا بايتات مكررة داخل المحاولة.
         * غير معلَّق (بلا delay) لأن المنادين داخل runCatching غير معلَّق؛
         * النوم ثانية واحدة على خيط IO مقبول.
         */
        private fun executeUploadWithRetry(request: Request): Response {
            var lastError: IOException? = null
            repeat(2) { attempt ->
                try {
                    return rawHttpClient.newCall(request).execute()
                } catch (e: IOException) {
                    lastError = e
                    Log.w(TAG, "upload network attempt ${attempt + 1}/2 failed: ${e.message}")
                    if (attempt == 0) runCatching { Thread.sleep(1000L) }
                }
            }
            throw lastError ?: IOException("upload failed")
        }

/**
         * ق171: فك ترميز مسار كائن مستخرج من رابط عام — الروابط العامة
         * تحمل المقاطع مرمّزة (%20 للمسافة، %D9%85... للعربية)؛ وحذف
         * السحابة وتوقيعها يتوقعان المسار الخام، فكان حذف ملف بمسافات
         * أو عربية في اسمه يفشل بصمت ويبقى الكائن يتيماً في الدلو.
         * يُفكك مقطعاً مقطعاً مع حماية `+` الحرفية (URLDecoder يحوّلها
         * لمسافة؛ والمُرمِّز يحوّل `+` الحقيقية إلى %2B أصلاً).
         */
        fun decodeObjectPath(path: String): String {
            return path.split('/').joinToString("/") { segment ->
                runCatching {
                    java.net.URLDecoder.decode(segment.replace("+", "%2B"), "UTF-8")
                }.getOrDefault(segment)
            }
        }

        fun normalizeObjectPath(bucketName: String, value: String?): String? {
            val raw = value?.trim().orEmpty()
            if (raw.isBlank()) return null
            if (!raw.startsWith("http://", ignoreCase = true) &&
                !raw.startsWith("https://", ignoreCase = true)
            ) return raw.removePrefix("/").substringBefore("?").takeIf { it.isNotBlank() }

            val markers = listOf(
                "/storage/v1/object/public/$bucketName/",
                "/storage/v1/object/sign/$bucketName/",
                "/storage/v1/object/authenticated/$bucketName/"
            )
            val marker = markers.firstOrNull { raw.contains(it) } ?: return null
            // ق171: المسار المستخرج من الرابط مرمّز — يُفك قبل إعادته
            // (حذف/توقيع بمسار مرمّز يفشل على أسماء فيها مسافات أو عربية).
            return decodeObjectPath(raw.substringAfter(marker).substringBefore("?").removePrefix("/"))
                .takeIf { it.isNotBlank() }
        }

        suspend fun createSignedUrl(
            bucketName: String,
            path: String,
            expiresIn: kotlin.time.Duration = 15.minutes
        ): String? {
            return try {
                val requesterId = Auth.getCurrentUserId() ?: return null
                val cacheKey = "$requesterId:$bucketName:$path"
                val now = System.currentTimeMillis()
                signedUrlCache[cacheKey]?.takeIf { it.expiresAtMillis > now + 30_000L }?.let {
                    return it.url
                }

                val storageClient = client ?: return null
                val signedUrl = storageClient.storage.from(bucketName).createSignedUrl(
                    path = path,
                    expiresIn = expiresIn
                )
                val cacheLifetime = (expiresIn.inWholeMilliseconds - 30_000L).coerceAtLeast(0L)
                signedUrlCache[cacheKey] = SignedUrlCacheEntry(
                    url = signedUrl,
                    expiresAtMillis = now + cacheLifetime
                )
                signedUrl
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(TAG, "createSignedUrl failed for $bucketName: ${error.message}")
                null
            }
        }

        /** Download an owner-private project recording through a short-lived signed URL. */
        suspend fun downloadPrivateProjectRecording(
            reference: String,
            destination: File,
            maxBytes: Long = 25L * 1024L * 1024L
        ): Boolean = withContext(Dispatchers.IO) {
            runCatching {
                val marker = "storage://project-recordings/"
                if (!reference.startsWith(marker)) return@runCatching false
                val path = reference.removePrefix(marker).trim('/').takeIf { it.isNotBlank() }
                    ?: return@runCatching false
                if (path.split('/').firstOrNull() != Auth.getCurrentUserId()) return@runCatching false
                if (path.split('/').any { it.isBlank() || it == "." || it == ".." || it.contains('\\') }) {
                    return@runCatching false
                }

                val signedUrl = createSignedUrl("project-recordings", path) ?: return@runCatching false
                destination.parentFile?.mkdirs()
                val temporary = File(destination.parentFile, ".${destination.name}.part")
                rawHttpClient.newCall(Request.Builder().url(signedUrl).get().build()).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching false
                    val body = response.body ?: return@runCatching false
                    if (body.contentLength() > maxBytes) return@runCatching false
                    body.byteStream().use { input ->
                        temporary.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                total += read
                                if (total > maxBytes) return@runCatching false
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                    if (!temporary.exists() || temporary.length() <= 0L) return@runCatching false
                    if (destination.exists()) destination.delete()
                    if (!temporary.renameTo(destination)) return@runCatching false
                }
                true
            }.onFailure {
                if (it is CancellationException) throw it
                Log.e(TAG, "downloadPrivateProjectRecording failed: ${it.message}", it)
            }.getOrDefault(false)
        }


        suspend fun listFiles(bucketName: String, path: String = ""): List<RemoteFile> = runCatching {
            val client = client ?: return emptyList()
            // The default view is scoped to this account because uploads are stored under UID folders.
            val effectivePath = path.ifBlank { Auth.getCurrentUserId().orEmpty() }
            if (effectivePath.isBlank()) return emptyList()
            val files = client.storage.from(bucketName).list(effectivePath)
            files.map { f ->
                val objectPath = "$effectivePath/${f.name}"
                RemoteFile(
                    name = f.name,
                    publicUrl = client.storage.from(bucketName).publicUrl(objectPath),
                    sizeBytes = 0L,
                    createdAt = f.createdAt?.toString()
                )
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "listFiles failed: ${it.message}") }.getOrDefault(emptyList())

        suspend fun deleteFiles(bucketName: String, paths: List<String>): Boolean = runCatching {
            val client = client ?: return false
            client.storage.from(bucketName).delete(paths)
            true
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.onFailure { Log.e(TAG, "deleteFiles failed: ${it.message}") }.getOrDefault(false)

            }

    data class RemoteFile(
        val name: String = "",
        val publicUrl: String = "",
        val sizeBytes: Long = 0L,
        val createdAt: String? = null
    )

    // ==========================================
    // Model Definitions
    // ==========================================
    @Serializable
    data class UserProfileInsert(
        val id: String,
        val email: String,
        val name: String? = null,
        @SerialName("custom_id") val customId: String? = null
    )

    @Serializable
    data class UserRow(
        val id: String = "",
        @SerialName("external_id") val externalId: String? = null,
        val email: String? = null,
        val name: String? = null,
        val type: String = "مجاني",
        val status: String = "active",
        val strikes: Int = 0,
        @SerialName("is_eligible") val isEligible: Boolean = true,
        @SerialName("custom_id") val customId: String? = null,
        @SerialName("account_number") val accountNumber: String? = null,
        @SerialName("created_at") val createdAt: String? = null
    )

    @Serializable
    data class UserSettingsRow(
        @SerialName("user_id") val userId: String = "",
        @SerialName("preferences_json") val preferencesJson: String = "{}",
        @SerialName("updated_at") val updatedAt: String? = null
    ) {
        val updatedAtMillis: Long
            get() = runCatching {
                updatedAt?.let {
                    java.time.Instant.parse(it).toEpochMilli()
                }
            }.getOrNull() ?: System.currentTimeMillis()
    }

    @Serializable
    data class ProfileRow(
        val id: String = "",
        val email: String? = null,
        @SerialName("full_name") val fullName: String? = null,
        @SerialName("avatar_url") val avatarUrl: String? = null,
        val role: String = "user",
        @SerialName("created_at") val createdAt: String? = null
    )

    @Serializable
    data class PublicCreatorProfileRow(
        val id: String = "",
        @SerialName("full_name") val fullName: String? = null,
        @SerialName("avatar_url") val avatarUrl: String? = null
    )

    @Serializable
    data class VerifiedCreatorRow(
        val id: String = ""
    )

    @Serializable
    data class ProjectRow(
        val id: String = "",
        @SerialName("user_id") val userId: String? = null,
        @SerialName("external_id") val externalId: String? = null,
        val title: String = "",
        val description: String? = null,
        val status: String = "draft",
        val cost: Double = 0.0,
        val tags: List<String> = emptyList(),
        val metadata: Map<String, String> = emptyMap(),
        @SerialName("created_at") val createdAt: String? = null,
        @SerialName("updated_at") val updatedAt: String? = null
    )

    @Serializable
    data class MishkatDailyRow(
        val id: String = "",
        @SerialName("day_number") val dayNumber: Int = 0,
        val date: String? = null,
        val type: String = "",
        val title: String = "",
        val text: String = "",
        val source: String = "",
        @SerialName("lesson_url") val lessonUrl: String? = null,
        @SerialName("is_active") val isActive: Boolean = true
    )

    /** مهمة فيديو في طابور الاستوديو (الدفعة 4). status: running/completed/failed/cancelled. */
    @Serializable
    data class StudioJobRow(
        val id: String = "",
        @SerialName("user_id") val userId: String = "",
        val type: String = "video",
        val status: String = "running",
        val progress: Float = 0f,
        val prompt: String = "",
        @SerialName("file_path") val filePath: String? = null,
        val error: String? = null,
        @SerialName("created_at") val createdAt: String? = null
    )

    /** توليد واحد في سجل الاستوديو (الدفعة 4). cost_usd = 0 حتى تُقاس من المزود. */
    @Serializable
    data class AiGenerationRow(
        val id: String = "",
        @SerialName("user_id") val userId: String = "",
        val type: String = "",
        val provider: String = "",
        val prompt: String? = null,
        @SerialName("file_path") val filePath: String? = null,
        @SerialName("cost_usd") val costUsd: Double = 0.0,
        @SerialName("created_at") val createdAt: String? = null
    )

    @Serializable
    data class HadithRow(
        val id: String = "",
        val title: String = "",
        val narrator: String = "",
        val text: String = "",
        val status: String = "صحيح",
        val source: String = "",
        @SerialName("theme_bg") val themeBg: String = "black_gold",
        @SerialName("suggested_aspect") val suggestedAspect: String = "9:16",
        val category: String = "أخلاق وآداب",
        @SerialName("is_active") val isActive: Boolean = true
    )

    @Serializable
    data class AudioTrackRow(
        val id: String = "",
        val title: String = "",
        val artist: String = "",
        val category: String = "تلاوات قرآنية",
        @SerialName("audio_url") val audioUrl: String = "",
        val duration: String = "0:00",
        val badge: String = "سحابي",
        val author: String = "",
        @SerialName("likes_count") val likesCount: Int = 0,
        @SerialName("is_active") val isActive: Boolean = true,
        @SerialName("user_id") val userId: String? = null,
        @SerialName("created_at") val createdAt: String? = null
    )

    @Serializable
    data class ScholarLectureRow(
        val id: String = "",
        @SerialName("scholar_id") val scholarId: String = "",
        @SerialName("scholar_name") val scholarName: String = "",
        val title: String = "",
        val speaker: String = "",
        val url: String = "",
        val type: String = "يوتيوب / مرئي",
        val category: String = "سيرة وعبر",
        val synopsis: String = "",
        @SerialName("duration_approx") val durationApprox: String = "",
        @SerialName("is_official") val isOfficial: Boolean = true,
        val notes: String = "",
        @SerialName("added_at_millis") val addedAtMillis: Long = System.currentTimeMillis(),
        @SerialName("created_by_user_id") val createdByUserId: String? = null
    )

    @Serializable
    data class ScholarProposalRow(
        val id: String = "",
        @SerialName("scholar_id") val scholarId: String = "",
        @SerialName("scholar_name") val scholarName: String = "",
        @SerialName("suggested_title") val suggestedTitle: String = "",
        @SerialName("suggested_speaker") val suggestedSpeaker: String = "",
        @SerialName("suggested_url") val suggestedUrl: String = "",
        @SerialName("suggested_topic") val suggestedTopic: String = "سيرة وعبر",
        val rationale: String = "",
        @SerialName("user_proposer_name") val userProposerName: String = "طالب علم",
        @SerialName("user_id") val userId: String? = null,
        @SerialName("upvotes_count") val upvotesCount: Int = 1,
        val status: String = "قيد المراجعة العلمية",
        @SerialName("created_at_millis") val createdAtMillis: Long = System.currentTimeMillis()
    )

    /** نافذة زمنية حقيقية للوحة شرف نقاط المجتمع (الأولوية 5). */
    enum class PointsWindow { WEEK, LAST_WEEK, MONTH, ALL_TIME }

    @Serializable

    data class AppReviewDto(
        val id: String = UUID.randomUUID().toString(),
        @SerialName("user_id") val userId: String? = null,
        @SerialName("author_name") val authorName: String = "مستخدم خادم المسلم",
        // لا افتراض: غياب التقييم في الصف يعني 0 لا 5.
        val rating: Int = 0,
        @SerialName("category_rating") val categoryRating: String = "overall",
        @SerialName("app_version") val appVersion: String = "",
        @SerialName("device_model") val deviceModel: String = "",
        val comment: String = "",
        @SerialName("helpful_count") val helpfulCount: Int = 0,
        // لا افتراض: المراجعة غير موثقة حتى يثبت تأكيد بريد صاحبها.
        @SerialName("verified_user") val verifiedUser: Boolean = false,
        @SerialName("created_at") val createdAt: String = ""
    )

    @Serializable
    data class ReelsFetchDiagnosticResult(
        val reels: List<ReelRow>? = null,
        val isSuccess: Boolean = false,
        val httpCode: Int? = null,
        val latencyMs: Long = 0L,
        val errorStage: String? = null,
        val errorMessage: String? = null,
        val isCircuitBreakerActive: Boolean = false,
        val remainingCooldownSec: Int = 0,
        val rawEndpoint: String = "",
        val timestamp: Long = System.currentTimeMillis()
    )

    @Serializable
    data class ReelRow(
        val id: String = "",
        @SerialName("user_id") val userId: String = "",
        @SerialName("user_custom_id") val userCustomId: String? = null,
        @SerialName("user_name") val userName: String = "صانع محتوى",
        @SerialName("user_avatar") val userAvatar: String? = null,
        val title: String = "",
        val description: String? = null,
        @SerialName("video_url") val videoUrl: String = "",
        @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
        val tags: List<String> = emptyList(),
        @SerialName("likes_count") val likesCount: Int = 0,
        @SerialName("comments_count") val commentsCount: Int = 0,
        @SerialName("shares_count") val sharesCount: Int = 0,
        @SerialName("views_count") val viewsCount: Int = 0,
        @SerialName("is_active") val isActive: Boolean = true,
        @SerialName("publish_at") val publishAt: String? = null,
        @SerialName("expiry_at") val expiryAt: String? = null,
        @SerialName("quality") val quality: String = "high",
        @SerialName("ai_analysis") val aiAnalysis: String? = null,
        @SerialName("created_at") val createdAt: String? = null,
        @SerialName("updated_at") val updatedAt: String? = null,
        @SerialName("publish_type") val publishType: String? = "normal",
        @SerialName("is_silent_seed") val isSilentSeed: Boolean = false,
        @SerialName("is_featured_by_dev") val isFeaturedByDev: Boolean = false,
        @SerialName("metadata") val metadata: JsonObject? = null
    )

    @Serializable
    data class ReelInsertPayload(
        val id: String,
        @SerialName("user_id") val userId: String,
        @SerialName("user_custom_id") val userCustomId: String? = null,
        @SerialName("user_name") val userName: String = "مستخدم خادم المسلم",
        @SerialName("user_avatar") val userAvatar: String? = null,
        val title: String,
        val description: String? = null,
        @SerialName("video_url") val videoUrl: String,
        @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
        val tags: List<String> = emptyList(),
        @SerialName("likes_count") val likesCount: Int = 0,
        @SerialName("comments_count") val commentsCount: Int = 0,
        @SerialName("shares_count") val sharesCount: Int = 0,
        @SerialName("views_count") val viewsCount: Int = 0,
        @SerialName("is_active") val isActive: Boolean = true,
        @SerialName("publish_at") val publishAt: String? = null,
        @SerialName("expiry_at") val expiryAt: String? = null,
        @SerialName("quality") val quality: String = "high",
        @SerialName("ai_analysis") val aiAnalysis: String? = null,
        @SerialName("publish_type") val publishType: String? = "normal",
        @SerialName("is_silent_seed") val isSilentSeed: Boolean = false,
        @SerialName("is_featured_by_dev") val isFeaturedByDev: Boolean = false,
        @SerialName("metadata") val metadata: JsonObject? = null
    )


    @Serializable
    data class ReelCommentRow(
        val id: String = "",
        @SerialName("reel_id") val reelId: String = "",
        @SerialName("user_id") val userId: String = "",
        @SerialName("user_name") val userName: String = "مستخدم خادم المسلم",
        @SerialName("user_custom_id") val userCustomId: String? = null,
        @SerialName("comment_text") val commentText: String = "",
        @SerialName("likes_count") val likesCount: Int = 0,
        @SerialName("created_at") val createdAt: String? = null,
        @SerialName("updated_at") val updatedAt: String? = null
    )

    @Serializable
    data class ReelBookmarkRow(
        @SerialName("reel_id") val reelId: String,
        @SerialName("user_id") val userId: String
    )

    @Serializable
    data class ReelLikesCountRow(
        @SerialName("likes_count") val likesCount: Int = 0
    )

    @Serializable
    data class ProfileFollowingSnapshotRow(
        @SerialName("creator_id") val creatorId: String,
        @SerialName("created_at") val createdAt: String? = null,
        @SerialName("full_name") val fullName: String? = null,
        @SerialName("avatar_url") val avatarUrl: String? = null
    )

/**
 * عنصر في سجل الريلز (مشاهدات أو محفوظات أو معجبات)
 */
@Immutable
data class ReelHistoryItem(
    val reelId: String,
    val title: String,
    val userName: String,
    val userAvatar: String?,
    val videoUrl: String,
    val timestamp: Long = System.currentTimeMillis(),
    val watchedDurationSec: Int = 0,
    val category: String = "عام",
    val thumbnailUrl: String? = null
)

@Immutable
data class ReelActivitySnapshot(
    val watchHistory: List<ReelHistoryItem> = emptyList(),
    val savedReels: List<ReelHistoryItem> = emptyList(),
    val likedReels: List<ReelHistoryItem> = emptyList(),
    val totalWatchSeconds: Long = 0L,
    val watchHistoryCount: Int = watchHistory.size,
    val savedReelsCount: Int = savedReels.size,
    val likedReelsCount: Int = likedReels.size,
    val watchHistoryTruncated: Boolean = false,
    val savedReelsTruncated: Boolean = false,
    val likedReelsTruncated: Boolean = false
)

    data class CurrentProfileSnapshot(
        val user: UserRow?,
        val profile: ProfileRow?,
        val bio: String?,
        val bioParseFailed: Boolean,
        val publishedReels: List<ReelRow>,
        val publishedReelsCount: Int,
        val publishedReelsTruncated: Boolean,
        val following: List<ProfileFollowingSnapshotRow>,
        val followingCount: Int,
        val followingTruncated: Boolean,
        val followerCount: Int,
        val activity: ReelActivitySnapshot
    )

    @Serializable
    data class ProfileActivityItemPayload(
        val reelId: String = "",
        val title: String = "",
        val userName: String = "",
        val userAvatar: String? = null,
        val videoUrl: String = "",
        val timestamp: Long = 0L,
        val watchedDurationSec: Int = 0,
        val category: String = "عام",
        val thumbnailUrl: String? = null
    ) {
        fun toReelHistoryItem(): ReelHistoryItem? {
            if (reelId.isBlank() || videoUrl.isBlank()) return null
            return ReelHistoryItem(
                reelId = reelId,
                title = title.ifBlank { "ريلز خادم المسلم" },
                userName = userName.ifBlank { "صانع محتوى خادم المسلم" },
                userAvatar = userAvatar,
                videoUrl = videoUrl,
                timestamp = timestamp.coerceAtLeast(0L),
                watchedDurationSec = watchedDurationSec.coerceAtLeast(0),
                category = category.ifBlank { "عام" },
                thumbnailUrl = thumbnailUrl
            )
        }
    }

    @Serializable
    data class ProfileActivityPayload(
        val watchHistory: List<ProfileActivityItemPayload> = emptyList(),
        val savedReels: List<ProfileActivityItemPayload> = emptyList(),
        val likedReels: List<ProfileActivityItemPayload> = emptyList(),
        val watchHistoryCount: Long = 0L,
        val savedReelsCount: Long = 0L,
        val likedReelsCount: Long = 0L,
        val totalWatchSeconds: Long = 0L,
        val watchHistoryTruncated: Boolean = false,
        val savedReelsTruncated: Boolean = false,
        val likedReelsTruncated: Boolean = false
    )

    @Serializable
    data class CurrentProfileSnapshotPayload(
        val user: UserRow? = null,
        val profile: ProfileRow? = null,
        val bio: String? = null,
        @SerialName("bio_parse_failed") val bioParseFailed: Boolean = false,
        @SerialName("published_reels") val publishedReels: List<ReelRow> = emptyList(),
        @SerialName("published_reels_count") val publishedReelsCount: Long = 0L,
        @SerialName("published_reels_truncated") val publishedReelsTruncated: Boolean = false,
        val following: List<ProfileFollowingSnapshotRow> = emptyList(),
        @SerialName("following_count") val followingCount: Long = 0L,
        @SerialName("following_truncated") val followingTruncated: Boolean = false,
        @SerialName("follower_count") val followerCount: Long = 0L,
        val activity: ProfileActivityPayload = ProfileActivityPayload()
    ) {
        fun toDomain(): CurrentProfileSnapshot {
            fun List<ProfileActivityItemPayload>.toItems(): List<ReelHistoryItem> =
                mapNotNull { it.toReelHistoryItem() }
            fun Long.toCount(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

            val history = activity.watchHistory.toItems()
            val saved = activity.savedReels.toItems()
            val liked = activity.likedReels.toItems()
            val snapshotActivity = ReelActivitySnapshot(
                watchHistory = history,
                savedReels = saved,
                likedReels = liked,
                totalWatchSeconds = activity.totalWatchSeconds.coerceAtLeast(0L),
                watchHistoryCount = activity.watchHistoryCount.toCount().coerceAtLeast(history.size),
                savedReelsCount = activity.savedReelsCount.toCount().coerceAtLeast(saved.size),
                likedReelsCount = activity.likedReelsCount.toCount().coerceAtLeast(liked.size),
                watchHistoryTruncated = activity.watchHistoryTruncated,
                savedReelsTruncated = activity.savedReelsTruncated,
                likedReelsTruncated = activity.likedReelsTruncated
            )

            return CurrentProfileSnapshot(
                user = user,
                profile = profile,
                bio = bio,
                bioParseFailed = bioParseFailed,
                publishedReels = publishedReels,
                publishedReelsCount = publishedReelsCount.toCount().coerceAtLeast(publishedReels.size),
                publishedReelsTruncated = publishedReelsTruncated,
                following = following,
                followingCount = followingCount.toCount().coerceAtLeast(following.size),
                followingTruncated = followingTruncated,
                followerCount = followerCount.toCount(),
                activity = snapshotActivity
            )
        }
    }

    @Serializable
    data class ChatMessageRow(
        val id: String = UUID.randomUUID().toString(),
        @SerialName("user_id") val userId: String? = null,
        @SerialName("user_email") val userEmail: String = "anonymous",
        @SerialName("account_number") val accountNumber: String? = null,
        val sender: String = "user",
        val message: String = "",
        @SerialName("created_at") val createdAt: String? = null,
        @SerialName("updated_at") val updatedAt: String? = null,
        // حالة سير عمل الدعم في قاعدة البيانات (new/in_progress/done) — تُقرأ من dev_chat_messages
        val status: String = "new",
        val priority: String = "normal"
    )

    @Serializable
    data class PushTokenRow(
        @SerialName("user_id") val userId: String,
        val token: String,
        val platform: String = "android",
        @SerialName("updated_at") val updatedAt: String? = null
    )

    @Serializable
    data class BugReportRow(
        val id: String = UUID.randomUUID().toString(),
        @SerialName("user_id") val userId: String? = null,
        @SerialName("user_email") val userEmail: String = "user@qabas.app",
        @SerialName("screen_name") val screenName: String = "",
        val description: String = "",
        @SerialName("image_url") val imageUrl: String = "",
        @SerialName("report_type") val reportType: String = "BUG",
        val status: String = "open",
        @SerialName("app_version") val appVersion: String = "",
        @SerialName("device_info") val deviceInfo: String = "",
        @SerialName("developer_reply") val developerReply: String? = null,
        @SerialName("created_at") val createdAt: String? = null
    )

    @Serializable
    data class StyleRow(
        val id: String = "",
        val name: String = "",
        @SerialName("user_id") val userId: String? = null,
        @SerialName("source_video") val sourceVideo: String? = null,
        val score: Int = 0,
        val tags: List<String> = emptyList(),
        val payload: JsonObject = JsonObject(emptyMap()),
        @SerialName("created_at") val createdAt: String? = null
    )

    @Serializable
    data class MasterStyleRow(
        val id: String = "",
        val name: String = "",
        val description: String? = null,
        @SerialName("user_id") val userId: String? = null,
        val compliance: Int = 95,
        val payload: JsonObject = JsonObject(emptyMap()),
        @SerialName("created_at") val createdAt: String? = null
    )

    @Serializable
    data class PromoCodeRow(
        val code: String = "",
        val type: String = "PROMO",
        val value: Long = 0L,
        @SerialName("is_active") val isActive: Boolean = true
    )

    @Serializable
    data class PromoReservationResponse(
        val success: Boolean = false,
        @SerialName("is_retry") val isRetry: Boolean = false,
        @SerialName("reservation_token") val reservationToken: String? = null,
        val code: String? = null,
        @SerialName("discount_type") val discountType: String? = null,
        @SerialName("discount_value") val discountValue: Long = 0L,
        @SerialName("reserved_until") val reservedUntil: String? = null,
        @SerialName("error_code") val errorCode: String? = null,
        val message: String? = null
    )

    @Serializable
    data class PromoReleaseResponse(
        val success: Boolean = false,
        val message: String? = null
    )

    data class AuthDiagnosticsResult(
        val isSuccess: Boolean = false,
        val hasSession: Boolean = false,
        val userId: String? = null,
        /** للسجلات والتشخيص فقط — لا يُعرض على الشاشة */
        val rawErrorMessage: String? = null,
        /** نص عربي آمن للعرض: بلا روابط ولا أسماء مضيفين ولا أكواد */
        val friendlyErrorMessage: String? = null,
        /** هل سبب الفشل اتصال بالشبكة؟ (لعرض زر فحص الاتصال) */
        val isNetworkError: Boolean = false
    ) {
        val userFriendlyErrorMessage: String?
            get() = friendlyErrorMessage
    }
}

@Serializable
data class ActiveUpdate(
    val id: String = "",
    @SerialName("version_name") val version_name: String = "",
    @SerialName("version_code") val version_code: Int = 0,
    @SerialName("download_url") val download_url: String = "",
    @SerialName("release_notes") val release_notes: String = "",
    @SerialName("file_size_bytes") val file_size_bytes: Long = 0L,
    @SerialName("is_active") val is_active: Boolean = true,
    @SerialName("is_mandatory") val is_mandatory: Boolean = false,
    @SerialName("sha256_hash") val sha256_hash: String? = null,
    @SerialName("github_release_url") val github_release_url: String? = null,
    @SerialName("release_tag") val release_tag: String? = null,
    @SerialName("asset_name") val asset_name: String? = null,
    @SerialName("released_at") val released_at: String? = null,
    @SerialName("delta_url") val delta_url: String? = null,
    @SerialName("delta_size_bytes") val delta_size_bytes: Long = 0L,
    @SerialName("delta_sha256_hash") val delta_sha256_hash: String? = null,
    @SerialName("base_version_code") val base_version_code: Int? = null,
    @SerialName("base_sha256_hash") val base_sha256_hash: String? = null
) {
    val versionName: String get() = version_name
    val versionCode: Int get() = version_code
    val apkUrl: String get() = download_url
    val downloadUrl: String get() = download_url
    val releaseNotes: String get() = release_notes
    val fileSizeBytes: Long get() = file_size_bytes
    val isActive: Boolean get() = is_active
    val isMandatory: Boolean get() = is_mandatory
    val sha256Hash: String? get() = sha256_hash
    val githubReleaseUrl: String? get() = github_release_url
    val deltaUrl: String? get() = delta_url
    val deltaSizeBytes: Long get() = delta_size_bytes
    val deltaSha256Hash: String? get() = delta_sha256_hash
    val baseVersionCode: Int? get() = base_version_code
    val baseSha256Hash: String? get() = base_sha256_hash
}
@Serializable
data class AppUpdateAudit(
    val id: Long = 0,
    @SerialName("actor_id") val actorId: String = "",
    @SerialName("actor_role") val actorRole: String = "",
    val action: String = "",
    @SerialName("old_version_code") val oldVersionCode: Int? = null,
    @SerialName("new_version_code") val newVersionCode: Int? = null,
    @SerialName("version_name") val versionName: String? = null,
    @SerialName("is_mandatory") val isMandatory: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class AccountAvailabilityResponse(
    @SerialName("email_taken") val emailTaken: Boolean,
    @SerialName("custom_id_taken") val customIdTaken: Boolean
)
