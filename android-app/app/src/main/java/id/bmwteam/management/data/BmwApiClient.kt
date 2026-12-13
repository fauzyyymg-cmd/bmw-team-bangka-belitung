package id.bmwteam.management.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** HTTP client for the central BMW API. All remote calls run off the main thread. */
class BmwApiClient(
    private val baseUrl: String,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000
) {
    val isConfigured: Boolean
        get() = runCatching {
            val url = URL(baseUrl.trim())
            url.protocol.equals("https", ignoreCase = true) && !url.host.isNullOrBlank()
        }.getOrDefault(false)

    suspend fun get(
        path: String,
        bearerToken: String
    ): RepositoryResult<JSONObject> = execute("GET", path, null, bearerToken)

    suspend fun post(
        path: String,
        payload: JSONObject
    ): RepositoryResult<JSONObject> = execute("POST", path, payload, null)

    suspend fun postAuthenticated(
        path: String,
        payload: JSONObject,
        bearerToken: String
    ): RepositoryResult<JSONObject> = execute("POST", path, payload, bearerToken)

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
            return@withContext RepositoryResult.Failure(
                "INVALID_API_PATH",
                "Alamat endpoint tidak valid."
            )
        }
        try {
            val connection = URL(baseUrl.trim().trimEnd('/') + "/" + path.trimStart('/'))
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.setRequestProperty("Accept", "application/json")
                if (payload != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.outputStream.use {
                        it.write(payload.toString().toByteArray(Charsets.UTF_8))
                    }
                }
                if (!bearerToken.isNullOrBlank()) {
                    connection.setRequestProperty("Authorization", "Bearer $bearerToken")
                }

                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val body = if (text.isBlank()) JSONObject() else JSONObject(text)
                if (status in 200..299) {
                    RepositoryResult.Success(body)
                } else {
                    val error = body.optJSONObject("error")
                    RepositoryResult.Failure(
                        error?.optString("code")?.takeIf { it.isNotBlank() } ?: "HTTP_" + status,
                        error?.optString("message")?.takeIf { it.isNotBlank() }
                            ?: "Permintaan ke server gagal."
                    )
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            RepositoryResult.Failure(
                "NETWORK_ERROR",
                "Server tidak dapat dihubungi. Periksa koneksi dan alamat server."
            )
        }
    }
}
