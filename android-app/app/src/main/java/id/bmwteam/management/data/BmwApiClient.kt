package id.bmwteam.management.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URL
import java.util.concurrent.TimeUnit

/** HTTPS API client. Requests run on IO and authenticated calls carry a bearer token. */
class BmwApiClient(
    private val baseUrl: String,
    connectTimeoutMs: Long = 10,
    readTimeoutMs: Long = 15
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutMs, TimeUnit.SECONDS)
        .readTimeout(readTimeoutMs, TimeUnit.SECONDS)
        .build()

    val isConfigured: Boolean
        get() = runCatching {
            val url = URL(baseUrl.trim())
            url.protocol.equals("https", ignoreCase = true) && url.host.isNotBlank()
        }.getOrDefault(false)

    suspend fun get(path: String, bearerToken: String): RepositoryResult<JSONObject> =
        execute("GET", path, null, bearerToken)

    suspend fun post(path: String, payload: JSONObject): RepositoryResult<JSONObject> =
        execute("POST", path, payload, null)

    suspend fun postAuthenticated(
        path: String,
        payload: JSONObject,
        bearerToken: String
    ): RepositoryResult<JSONObject> = execute("POST", path, payload, bearerToken)

    suspend fun patchAuthenticated(
        path: String,
        payload: JSONObject,
        bearerToken: String
    ): RepositoryResult<JSONObject> = execute("PATCH", path, payload, bearerToken)

    suspend fun putAuthenticated(
        path: String,
        payload: JSONObject,
        bearerToken: String
    ): RepositoryResult<JSONObject> = execute("PUT", path, payload, bearerToken)

    private suspend fun execute(
        method: String,
        path: String,
        payload: JSONObject?,
        bearerToken: String?
    ): RepositoryResult<JSONObject> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext RepositoryResult.Failure(
                "SERVER_NOT_CONFIGURED",
                "Alamat server pusat belum dikonfigurasi."
            )
        }
        if (path.contains("://") || path.contains("..")) {
            return@withContext RepositoryResult.Failure("INVALID_API_PATH", "Alamat endpoint tidak valid.")
        }

        try {
            val body = payload?.toString()?.toRequestBody(JSON_MEDIA_TYPE)
            val builder = Request.Builder()
                .url(baseUrl.trim().trimEnd('/') + "/" + path.trimStart('/'))
                .header("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $bearerToken")
            }
            when (method) {
                "GET" -> builder.get()
                "POST" -> builder.post(body ?: "{}".toRequestBody(JSON_MEDIA_TYPE))
                "PATCH" -> builder.patch(body ?: "{}".toRequestBody(JSON_MEDIA_TYPE))
                "PUT" -> builder.put(body ?: "{}".toRequestBody(JSON_MEDIA_TYPE))
                else -> return@withContext RepositoryResult.Failure("INVALID_METHOD", "Metode API tidak didukung.")
            }

            client.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                val json = if (text.isBlank()) JSONObject() else JSONObject(text)
                if (response.isSuccessful) {
                    RepositoryResult.Success(json)
                } else {
                    val error = json.optJSONObject("error")
                    RepositoryResult.Failure(
                        error?.optString("code")?.takeIf { it.isNotBlank() } ?: "HTTP_" + response.code,
                        error?.optString("message")?.takeIf { it.isNotBlank() }
                            ?: "Permintaan ke server gagal."
                    )
                }
            }
        } catch (_: Exception) {
            RepositoryResult.Failure(
                "NETWORK_ERROR",
                "Server tidak dapat dihubungi. Periksa koneksi dan alamat server."
            )
        }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
