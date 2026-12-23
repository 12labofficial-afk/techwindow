package `in`.techwindow.academy.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import okhttp3.Request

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
            .url("$SUPABASE_URL/rest/v1/orders?select=id,total,status,created_at,order_items(id,title,price),payments(id,amount,provider,status,paid_at,razorpay_payment_id)&order=created_at.desc")
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $accessToken")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw RuntimeException("HTTP ${resp.code}")
            val body = resp.body?.string() ?: "[]"
            json.decodeFromString(ListSerializer(OrderRow.serializer()), body)
        }
    }
}
