package `in`.techwindow.academy.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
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

    /** Needs the signed-in user's own access token — RLS only lets a user read their own rows. */
    suspend fun myOrders(accessToken: String): List<OrderRow> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$SUPABASE_URL/rest/v1/orders?select=id,total,status,created_at,order_items(id,title,price),payments(id,amount,provider,status,created_at,paid_at,txn_ref,razorpay_order_id,razorpay_payment_id)&order=created_at.desc")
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
}
