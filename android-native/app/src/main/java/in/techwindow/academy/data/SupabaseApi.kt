package `in`.techwindow.academy.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Thin REST client over Supabase's PostgREST API — the same public, RLS-protected
 *  endpoints the website (tw.js) reads from. No admin/write calls here. */
object SupabaseApi {
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    private fun get(path: String): String {
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/$path")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $SUPABASE_ANON_KEY")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw RuntimeException("HTTP ${resp.code}")
            return resp.body?.string() ?: "[]"
        }
    }

    /** An authenticated GET — RLS restricts the rows to what this user may see. */
    private fun getAuthed(path: String, accessToken: String): String {
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/$path")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: "[]"
            if (!resp.isSuccessful) throw RuntimeException(errorFrom(raw) ?: "HTTP ${resp.code}")
            return raw
        }
    }

    private fun postJson(path: String, accessToken: String, bodyJson: String): String {
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/$path")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "return=representation")
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: "[]"
            if (!resp.isSuccessful) throw RuntimeException(errorFrom(raw) ?: "HTTP ${resp.code}")
            return raw
        }
    }

    private fun patchJson(path: String, accessToken: String, bodyJson: String) {
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/$path")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .patch(bodyJson.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw RuntimeException(errorFrom(raw) ?: "HTTP ${resp.code}")
        }
    }

    private fun deleteReq(path: String, accessToken: String) {
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/$path")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw RuntimeException(errorFrom(raw) ?: "HTTP ${resp.code}")
        }
    }

    /** Uploads raw bytes to a Supabase Storage bucket — the same REST endpoint the website's
     *  admin panel uses (sb.storage.from(bucket).upload(...)). */
    private fun uploadBinary(bucket: String, storagePath: String, accessToken: String, bytes: ByteArray, contentType: String) {
        val req = Request.Builder()
            .url("$SUPABASE_URL/storage/v1/object/$bucket/$storagePath")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("x-upsert", "true")
            .post(bytes.toRequestBody(contentType.toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw RuntimeException(errorFrom(raw) ?: "Upload failed (HTTP ${resp.code})")
        }
    }

    private fun jstr(s: String?): String = if (s == null) "null" else "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

    suspend fun courses(): List<Course> = withContext(Dispatchers.IO) {
        val body = get("products?select=*&is_active=eq.true&category=neq.Seminar&order=category.asc")
        json.decodeFromString(ListSerializer(Course.serializer()), body)
    }

    suspend fun banners(): List<Banner> = withContext(Dispatchers.IO) {
        val body = get("banners?select=*&is_active=eq.true&order=sort_order.asc,created_at.asc")
        json.decodeFromString(ListSerializer(Banner.serializer()), body)
    }

    suspend fun videos(): List<VideoRow> = withContext(Dispatchers.IO) {
        val body = get("videos?select=*&is_active=eq.true&order=sort_order.asc,created_at.asc")
        json.decodeFromString(ListSerializer(VideoRow.serializer()), body)
    }

    suspend fun settings(): Settings = withContext(Dispatchers.IO) {
        val body = get("site_settings?select=*")
        val rows = json.decodeFromString(ListSerializer(SettingRow.serializer()), body)
        Settings(rows.associate { it.key to (it.value ?: "") })
    }

    /** product_ids the signed-in user has a paid order for — same check the website uses to show "Watch" vs "Enroll". */
    suspend fun ownedProductIds(accessToken: String): Set<String> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/order_items?select=product_id,orders!inner(status)&orders.status=eq.paid")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptySet()
            val body = resp.body?.string() ?: "[]"
            json.parseToJsonElement(body).jsonArray
                .mapNotNull { it.jsonObject["product_id"]?.jsonPrimitive?.contentOrNull }
                .toSet()
        }
    }

    /** Needs the signed-in user's own access token — RLS only lets a user read their own rows. */
    suspend fun myOrders(accessToken: String): List<OrderRow> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/orders?select=id,total,status,created_at,order_items(id,title,price,product_id),payments(id,amount,provider,status,created_at,paid_at,txn_ref,razorpay_order_id,razorpay_payment_id)&order=created_at.desc")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw RuntimeException("HTTP ${resp.code}")
            val body = resp.body?.string() ?: "[]"
            json.decodeFromString(ListSerializer(OrderRow.serializer()), body)
        }
    }

    private fun errorFrom(raw: String): String? = runCatching {
        json.parseToJsonElement(raw).jsonObject["error"]?.jsonPrimitive?.contentOrNull
            ?: json.parseToJsonElement(raw).jsonObject["message"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    /** Creates a pending order for one course (same RPC the website uses) and returns the order id. */
    suspend fun placeOrder(accessToken: String, productId: String): String = withContext(Dispatchers.IO) {
        val body = """{"p_ids":["$productId"]}"""
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/rpc/place_order")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw RuntimeException(errorFrom(raw) ?: "Could not create order (HTTP ${resp.code})")
            raw.trim().removeSurrounding("\"")
        }
    }

    /** Starts (or resumes) a Razorpay order for a pending order id — same Edge Function the website calls. */
    suspend fun razorpayCreate(accessToken: String, orderId: String): RzpCreateResponse = withContext(Dispatchers.IO) {
        val body = """{"action":"create","order_id":"$orderId"}"""
        val req = Request.Builder()
            .url("$SUPABASE_URL/functions/v1/razorpay")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: "{}"
            val result = runCatching { json.decodeFromString(RzpCreateResponse.serializer(), raw) }.getOrNull()
            if (!resp.isSuccessful || result == null || result.error != null) {
                throw RuntimeException(result?.error ?: errorFrom(raw) ?: "Payment could not start (HTTP ${resp.code})")
            }
            result
        }
    }

    /** Verifies the Razorpay checkout signature server-side and unlocks the order — same Edge Function the website calls. */
    suspend fun razorpayVerify(
        accessToken: String, orderId: String, rzOrderId: String, rzPaymentId: String, rzSignature: String
    ): String = withContext(Dispatchers.IO) {
        val body = """{"action":"verify","order_id":"$orderId","razorpay_order_id":"$rzOrderId","razorpay_payment_id":"$rzPaymentId","razorpay_signature":"$rzSignature"}"""
        val req = Request.Builder()
            .url("$SUPABASE_URL/functions/v1/razorpay")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string() ?: "{}"
            val result = runCatching { json.decodeFromString(RzpVerifyResponse.serializer(), raw) }.getOrNull()
            if (!resp.isSuccessful || result == null || result.error != null) {
                throw RuntimeException(result?.error ?: errorFrom(raw) ?: "Could not verify payment (HTTP ${resp.code})")
            }
            result.status ?: "unknown"
        }
    }

    // ===================== TEACHER MARKETPLACE =====================

    /** This user's own teacher application/account, if any (RLS returns only their own row). */
    suspend fun myTeacher(accessToken: String): Teacher? = withContext(Dispatchers.IO) {
        val body = getAuthed("teachers?select=*", accessToken)
        json.decodeFromString(ListSerializer(Teacher.serializer()), body).firstOrNull()
    }

    suspend fun applyTeacher(
        accessToken: String, fullName: String, email: String, phone: String,
        category: String, experience: String, portfolioUrl: String, bio: String
    ): Unit = withContext(Dispatchers.IO) {
        val body = """{"full_name":${jstr(fullName)},"email":${jstr(email)},"phone":${jstr(phone)},"category":${jstr(category)},"experience":${jstr(experience)},"portfolio_url":${jstr(portfolioUrl)},"bio":${jstr(bio)}}"""
        postJson("teachers", accessToken, body)
        Unit
    }

    /** Resubmits a previously-rejected application — flips status back to pending (guarded server-side). */
    suspend fun resubmitTeacher(
        accessToken: String, id: String, fullName: String, email: String, phone: String,
        category: String, experience: String, portfolioUrl: String, bio: String
    ): Unit = withContext(Dispatchers.IO) {
        val body = """{"full_name":${jstr(fullName)},"email":${jstr(email)},"phone":${jstr(phone)},"category":${jstr(category)},"experience":${jstr(experience)},"portfolio_url":${jstr(portfolioUrl)},"bio":${jstr(bio)},"status":"pending"}"""
        patchJson("teachers?id=eq.$id", accessToken, body)
    }

    suspend fun teacherCourses(accessToken: String, teacherId: String): List<Course> = withContext(Dispatchers.IO) {
        val body = getAuthed("products?select=*&teacher_id=eq.$teacherId&order=created_at.desc", accessToken)
        json.decodeFromString(ListSerializer(Course.serializer()), body)
    }

    suspend fun teacherSales(accessToken: String): List<TeacherSale> = withContext(Dispatchers.IO) {
        val body = getAuthed("teacher_sales?select=*&order=order_date.desc", accessToken)
        json.decodeFromString(ListSerializer(TeacherSale.serializer()), body)
    }

    suspend fun teacherPayouts(accessToken: String, teacherId: String): List<TeacherPayout> = withContext(Dispatchers.IO) {
        val body = getAuthed("teacher_payouts?select=*&teacher_id=eq.$teacherId&order=created_at.desc", accessToken)
        json.decodeFromString(ListSerializer(TeacherPayout.serializer()), body)
    }

    /** Creates a new course for this teacher — goes live only after admin approval. */
    suspend fun createCourse(
        accessToken: String, teacherId: String, title: String, category: String, label: String,
        description: String, points: List<String>, imageUrl: String, price: Int, originalPrice: Int, isActive: Boolean
    ): Unit = withContext(Dispatchers.IO) {
        val pts = points.joinToString(",") { jstr(it) }
        val body = """{"teacher_id":"$teacherId","title":${jstr(title)},"category":${jstr(category)},"label":${jstr(label)},"description":${jstr(description)},"points":[$pts],"image_url":${jstr(imageUrl)},"price":$price,"original_price":$originalPrice,"is_active":$isActive}"""
        postJson("products", accessToken, body)
        Unit
    }

    suspend fun updateCourse(
        accessToken: String, id: String, teacherId: String, title: String, category: String, label: String,
        description: String, points: List<String>, imageUrl: String, price: Int, originalPrice: Int, isActive: Boolean
    ): Unit = withContext(Dispatchers.IO) {
        val pts = points.joinToString(",") { jstr(it) }
        val body = """{"teacher_id":"$teacherId","title":${jstr(title)},"category":${jstr(category)},"label":${jstr(label)},"description":${jstr(description)},"points":[$pts],"image_url":${jstr(imageUrl)},"price":$price,"original_price":$originalPrice,"is_active":$isActive}"""
        patchJson("products?id=eq.$id", accessToken, body)
    }

    suspend fun setCourseActive(accessToken: String, id: String, active: Boolean): Unit = withContext(Dispatchers.IO) {
        patchJson("products?id=eq.$id", accessToken, """{"is_active":$active}""")
    }

    suspend fun deleteCourse(accessToken: String, id: String): Unit = withContext(Dispatchers.IO) {
        deleteReq("products?id=eq.$id", accessToken)
    }

    /** Uploads a cover image and returns its public URL — same `product-images` bucket the website uses. */
    suspend fun uploadCourseImage(accessToken: String, bytes: ByteArray, fileName: String, contentType: String): String =
        withContext(Dispatchers.IO) {
            val path = "${System.currentTimeMillis()}-${fileName.replace(Regex("[^\\w.\\-]"), "_")}"
            uploadBinary("product-images", path, accessToken, bytes, contentType.ifBlank { "image/jpeg" })
            "$SUPABASE_URL/storage/v1/object/public/product-images/$path"
        }

    suspend fun courseLessons(accessToken: String, productId: String): List<CourseLesson> = withContext(Dispatchers.IO) {
        val body = getAuthed("course_lessons?select=*&product_id=eq.$productId&order=sort_order.asc", accessToken)
        json.decodeFromString(ListSerializer(CourseLesson.serializer()), body)
    }

    /** Uploads a lesson video into the private `course-videos` bucket and records it — the video is
     *  never public; buyers get a short-lived signed link, same as the website's admin panel. */
    suspend fun uploadLesson(
        accessToken: String, productId: String, title: String, sortOrder: Int,
        bytes: ByteArray, fileName: String, contentType: String
    ): Unit = withContext(Dispatchers.IO) {
        val storagePath = "$productId/${System.currentTimeMillis()}-${fileName.replace(Regex("[^\\w.\\-]"), "_")}"
        uploadBinary("course-videos", storagePath, accessToken, bytes, contentType.ifBlank { "video/mp4" })
        val body = """{"product_id":"$productId","title":${jstr(title)},"storage_path":${jstr(storagePath)},"sort_order":$sortOrder}"""
        postJson("course_lessons", accessToken, body)
        Unit
    }

    /** A short-lived playable link for a lesson video — signed Supabase Storage URL, or an R2
     *  presigned URL via the course-video Edge Function, depending on where it was uploaded. */
    suspend fun lessonVideoUrl(accessToken: String, lesson: CourseLesson): String = withContext(Dispatchers.IO) {
        if (lesson.storageProvider == "r2") {
            val body = """{"action":"sign","lesson_id":"${lesson.id}"}"""
            val req = Request.Builder()
                .url("$SUPABASE_URL/functions/v1/course-video")
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $accessToken")
                .addHeader("Content-Type", "application/json")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: "{}"
                if (!resp.isSuccessful) throw RuntimeException(errorFrom(raw) ?: "Video load nahi hua (HTTP ${resp.code})")
                json.parseToJsonElement(raw).jsonObject["url"]?.jsonPrimitive?.contentOrNull
                    ?: throw RuntimeException("Video load nahi hua")
            }
        } else {
            val body = """{"expiresIn":5400}"""
            val req = Request.Builder()
                .url("$SUPABASE_URL/storage/v1/object/sign/course-videos/${lesson.storagePath}")
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $accessToken")
                .addHeader("Content-Type", "application/json")
                .post(body.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: "{}"
                if (!resp.isSuccessful) throw RuntimeException(errorFrom(raw) ?: "Video load nahi hua (HTTP ${resp.code})")
                val signedUrl = json.parseToJsonElement(raw).jsonObject["signedURL"]?.jsonPrimitive?.contentOrNull
                    ?: throw RuntimeException("Video load nahi hua")
                "$SUPABASE_URL/storage/v1$signedUrl"
            }
        }
    }

    /** Plain GET of a (possibly encrypted) lesson video's bytes — no auth needed, the signed/
     *  presigned URL itself is what authorizes the request. */
    suspend fun fetchBytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw RuntimeException("HTTP ${resp.code}")
            resp.body?.bytes() ?: ByteArray(0)
        }
    }

    /** Reverses the website's TW.encryptVideo(): AES-256-GCM, with a 12-byte IV prefixed to
     *  the ciphertext (same lockbox scheme, so a lesson uploaded from either side plays on both). */
    fun decryptVideoBytes(encrypted: ByteArray, keyB64: String): ByteArray {
        val keyBytes = android.util.Base64.decode(keyB64, android.util.Base64.NO_WRAP)
        val iv = encrypted.copyOfRange(0, 12)
        val cipherBytes = encrypted.copyOfRange(12, encrypted.size)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = javax.crypto.spec.SecretKeySpec(keyBytes, "AES")
        val gcmSpec = javax.crypto.spec.GCMParameterSpec(128, iv)
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, keySpec, gcmSpec)
        return cipher.doFinal(cipherBytes)
    }

    suspend fun deleteLesson(accessToken: String, lessonId: String, storagePath: String): Unit = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$SUPABASE_URL/storage/v1/object/course-videos/$storagePath")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        client.newCall(req).execute().close()
        deleteReq("course_lessons?id=eq.$lessonId", accessToken)
    }
}
