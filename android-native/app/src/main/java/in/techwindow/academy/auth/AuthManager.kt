package `in`.techwindow.academy.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import `in`.techwindow.academy.data.SUPABASE_ANON_KEY
import `in`.techwindow.academy.data.SUPABASE_AUTH_ANON_KEY
import `in`.techwindow.academy.data.SUPABASE_URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Who is signed in, mirroring the website's `profiles` row (TW.profile in tw.js). */
data class AuthUser(
    val id: String,
    val email: String,
    val fullName: String,
    val avatarUrl: String,
    val role: String
)

private const val PREFS = "tw_auth"
private const val REDIRECT_URI = "in.techwindow.academy://login-callback"

/**
 * Google sign-in without the Google Sign-In SDK: Supabase's own hosted OAuth page
 * does the Google consent screen for us (identical to the website's flow in tw.js),
 * opened in a Chrome Custom Tab, and redirects back into this app via a custom-scheme
 * link that AndroidManifest registers. The tokens it hands back are stored locally
 * and used to call Supabase's REST API directly (no supabase-js on Android).
 */
object AuthManager {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient()
    private val _user = MutableStateFlow<AuthUser?>(null)
    val user: StateFlow<AuthUser?> = _user
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    fun clearError() { _error.value = null }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(context: Context) {
        val p = prefs(context)
        if (p.getString("access_token", null) != null) {
            refreshAndLoad(context)
        }
    }

    fun startSignIn(context: Context) {
        val authorizeUrl = "$SUPABASE_URL/auth/v1/authorize?provider=google&redirect_to=${Uri.encode(REDIRECT_URI)}"
        val intent = CustomTabsIntent.Builder().build()
        intent.launchUrl(context, Uri.parse(authorizeUrl))
    }

    /** Called from MainActivity when the login-callback deep link comes back in. */
    fun handleRedirect(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        if (uri.scheme != "in.techwindow.academy" || uri.host != "login-callback") return
        // Supabase returns the tokens after a "#", which Uri treats as the fragment. Some
        // Android OEM browsers normalize the "#" into a literal query separator instead,
        // so fall back to the raw query string if there is no fragment.
        val raw = uri.fragment ?: uri.encodedQuery
        if (raw.isNullOrBlank()) {
            _error.value = "Sign-in did not return any data. Please try again."
            return
        }
        val params = raw.split("&").associate { pair ->
            val idx = pair.indexOf('=')
            if (idx < 0) pair to "" else Uri.decode(pair.substring(0, idx)) to Uri.decode(pair.substring(idx + 1))
        }
        params["error_description"]?.let { _error.value = it; return }
        params["error"]?.let { _error.value = it; return }
        val accessToken = params["access_token"]
        if (accessToken == null) {
            _error.value = "Sign-in failed: no access token returned."
            return
        }
        val refreshToken = params["refresh_token"] ?: ""
        prefs(context).edit()
            .putString("access_token", accessToken)
            .putString("refresh_token", refreshToken)
            .apply()
        loadUser(context, accessToken)
    }

    fun signOut(context: Context) {
        prefs(context).edit().clear().apply()
        _user.value = null
    }

    /** The access token to send with an authenticated REST call (e.g. a user's own orders). */
    suspend fun accessToken(context: Context): String? = withContext(Dispatchers.IO) {
        prefs(context).getString("access_token", null)
    }

    /**
     * Like [accessToken], but always refreshes it first instead of trusting whatever is
     * cached. accessToken() has no expiry check, so a write made with a stale token after
     * the app has sat idle can reach the server as an unauthenticated (anon) request —
     * which still passes PostgREST's auth check but leaves auth.uid() null, so any insert
     * relying on it (e.g. a teacher application's user_id) fails with a NOT NULL error.
     * Use this before a write whose correctness depends on auth.uid() resolving to the
     * signed-in user.
     */
    suspend fun ensureFreshToken(context: Context): String? = withContext(Dispatchers.IO) {
        val refreshToken = prefs(context).getString("refresh_token", null)
        if (refreshToken.isNullOrBlank()) return@withContext accessToken(context)
        try {
            val bodyJson = """{"refresh_token":"$refreshToken"}"""
            val req = Request.Builder()
                .url("$SUPABASE_URL/auth/v1/token?grant_type=refresh_token")
                .header("apikey", SUPABASE_AUTH_ANON_KEY)
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string()
                if (resp.isSuccessful && !body.isNullOrBlank()) {
                    val obj = json.parseToJsonElement(body).jsonObject
                    val newAccess = obj["access_token"]?.jsonPrimitive?.content
                    val newRefresh = obj["refresh_token"]?.jsonPrimitive?.content
                    if (newAccess != null) {
                        prefs(context).edit()
                            .putString("access_token", newAccess)
                            .putString("refresh_token", newRefresh ?: refreshToken)
                            .apply()
                        return@withContext newAccess
                    }
                }
            }
        } catch (e: Exception) {
        }
        accessToken(context)
    }

    private fun refreshAndLoad(context: Context) {
        val token = prefs(context).getString("access_token", null) ?: return
        loadUser(context, token)
    }

    private fun loadUser(context: Context, accessToken: String) {
        _loading.value = true
        Thread {
            try {
                val req = Request.Builder()
                    .url("$SUPABASE_URL/auth/v1/user")
                    .header("apikey", SUPABASE_AUTH_ANON_KEY)
                    .header("Authorization", "Bearer $accessToken")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val code = resp.code
                        resp.close()
                        if (code == 401) tryRefreshToken(context)
                        else _error.value = "Could not load your account (HTTP $code). Please try again."
                        return@use
                    }
                    val body = resp.body?.string() ?: return@use
                    val obj = json.parseToJsonElement(body).jsonObject
                    val id = obj["id"]?.jsonPrimitive?.content ?: return@use
                    val email = obj["email"]?.jsonPrimitive?.content ?: ""
                    val meta = obj["user_metadata"]?.jsonObject
                    val fullName = meta?.get("full_name")?.jsonPrimitive?.content
                        ?: meta?.get("name")?.jsonPrimitive?.content ?: email
                    val avatar = meta?.get("avatar_url")?.jsonPrimitive?.content
                        ?: meta?.get("picture")?.jsonPrimitive?.content ?: ""
                    fetchProfileAndSet(accessToken, id, email, fullName, avatar)
                }
            } catch (e: Exception) {
                _error.value = "Network error while signing in: ${e.message}"
            } finally {
                _loading.value = false
            }
        }.start()
    }

    private fun fetchProfileAndSet(accessToken: String, id: String, email: String, fullName: String, avatar: String) {
        var role = "user"
        var name = fullName
        var pic = avatar
        try {
            val req = Request.Builder()
                .url("$SUPABASE_URL/rest/v1/profiles?id=eq.$id&select=role,full_name,avatar_url")
                .header("apikey", SUPABASE_ANON_KEY)
                .header("Authorization", "Bearer $accessToken")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string()
                if (resp.isSuccessful && !body.isNullOrBlank()) {
                    val row = json.parseToJsonElement(body).jsonArray.firstOrNull()?.jsonObject
                    if (row != null) {
                        role = row["role"]?.jsonPrimitive?.content ?: role
                        name = row["full_name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: name
                        pic = row["avatar_url"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: pic
                    }
                }
            }
        } catch (e: Exception) {
        }
        _user.value = AuthUser(id, email, name, pic, role)
    }

    private fun tryRefreshToken(context: Context) {
        val refreshToken = prefs(context).getString("refresh_token", null)
        if (refreshToken.isNullOrBlank()) {
            signOut(context)
            _error.value = "Your session expired. Please sign in again."
            return
        }
        try {
            val bodyJson = """{"refresh_token":"$refreshToken"}"""
            val req = Request.Builder()
                .url("$SUPABASE_URL/auth/v1/token?grant_type=refresh_token")
                .header("apikey", SUPABASE_AUTH_ANON_KEY)
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string()
                if (resp.isSuccessful && !body.isNullOrBlank()) {
                    val obj = json.parseToJsonElement(body).jsonObject
                    val newAccess = obj["access_token"]?.jsonPrimitive?.content
                    val newRefresh = obj["refresh_token"]?.jsonPrimitive?.content
                    if (newAccess != null) {
                        prefs(context).edit()
                            .putString("access_token", newAccess)
                            .putString("refresh_token", newRefresh ?: refreshToken)
                            .apply()
                        loadUser(context, newAccess)
                        return
                    }
                }
                signOut(context)
                _error.value = "Your session expired. Please sign in again."
            }
        } catch (e: Exception) {
            // leave the stored (possibly stale) session alone; next launch retries
        }
    }
}
