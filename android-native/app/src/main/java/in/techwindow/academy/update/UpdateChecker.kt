package `in`.techwindow.academy.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import `in`.techwindow.academy.data.SUPABASE_URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

@Serializable
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String = "",
    val apkUrl: String = "",
    val forceUpdate: Boolean = false,
    val notes: String = ""
)

sealed class UpdateCheckResult {
    data object NoUpdate : UpdateCheckResult()
    data class UpdateAvailable(val manifest: UpdateManifest) : UpdateCheckResult()
}

/**
 * Self-hosted update channel: a small version.json file in the project's public
 * Supabase storage bucket points at the newest signed APK. No Play Store needed —
 * every future release just re-uploads these two files (see android-native/release.sh).
 */
object UpdateChecker {
    private const val MANIFEST_URL =
        "$SUPABASE_URL/storage/v1/object/public/app-releases/version.json"
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(currentVersionCode: Int): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("$MANIFEST_URL?t=${System.currentTimeMillis()}").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext UpdateCheckResult.NoUpdate
                val body = resp.body?.string() ?: return@withContext UpdateCheckResult.NoUpdate
                val manifest = json.decodeFromString<UpdateManifest>(body)
                if (manifest.versionCode > currentVersionCode) UpdateCheckResult.UpdateAvailable(manifest)
                else UpdateCheckResult.NoUpdate
            }
        } catch (e: Exception) {
            UpdateCheckResult.NoUpdate
        }
    }

    suspend fun downloadApk(context: Context, url: String, onProgress: (Int) -> Unit): File? =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.getExternalFilesDir(null), "updates").apply { mkdirs() }
                val dest = File(dir, "update.apk")
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val bodyLen = resp.body?.contentLength() ?: -1L
                    resp.body?.byteStream()?.use { input ->
                        dest.outputStream().use { output ->
                            val buf = ByteArray(8 * 1024)
                            var read: Int
                            var total = 0L
                            while (input.read(buf).also { read = it } >= 0) {
                                output.write(buf, 0, read)
                                total += read
                                if (bodyLen > 0) onProgress(((total * 100) / bodyLen).toInt())
                            }
                        }
                    }
                }
                dest
            } catch (e: Exception) {
                null
            }
        }

    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "in.techwindow.academy.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        context.startActivity(intent)
    }
}
