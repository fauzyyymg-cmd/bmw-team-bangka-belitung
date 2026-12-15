package id.bmwteam.management.data

import org.json.JSONObject
import java.time.Instant

class RemoteAuthRepository(private val api: BmwApiClient) : AuthRepository {
    override suspend fun signIn(
        username: String,
        password: CharArray
    ): RepositoryResult<AuthenticatedSession> {
        if (username.isBlank() || password.isEmpty()) {
            password.fill('\\u0000')
            return RepositoryResult.Failure("INVALID_CREDENTIALS", "Username dan password wajib diisi.")
        }

        val passwordText = String(password)
        password.fill('\\u0000')
        val result = api.post(
            "auth/login",
            JSONObject().put("username", username.trim()).put("password", passwordText)
        )

        val body = when (result) {
            is RepositoryResult.Success<*> -> result.value as? JSONObject
                ?: return RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Format login dari server tidak valid.")
            is RepositoryResult.Failure -> return RepositoryResult.Failure(result.code, result.message)
        }

        return try {
            val user = body.getJSONObject("user")
            val roleName = user.getString("role")
            val role = parseRole(roleName)
                ?: return RepositoryResult.Failure("UNKNOWN_ROLE", "Peran akun tidak dikenali.")
            val expiresIn = body.optLong("expiresInSeconds", 0L)
            if (expiresIn <= 0L) {
                return RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Masa berlaku sesi server tidak valid.")
            }
            RepositoryResult.Success(
                AuthenticatedSession(
                    userId = user.getString("id"),
                    displayName = user.getString("displayName"),
                    role = role,
                    branchId = user.optString("branchId").takeIf { it.isNotBlank() && it != "null" },
                    accessToken = body.getString("accessToken"),
                    expiresAtEpochSeconds = Instant.now().epochSecond + expiresIn
                )
            )
        } catch (_: Exception) {
            RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Data login dari server tidak lengkap.")
        }
    }

    private fun parseRole(value: String): AccountRole? = when (value) {
        "CENTRAL" -> AccountRole.CENTRAL
        "BRANCH" -> AccountRole.BRANCH
        "COACH" -> AccountRole.COACH
        "ATHLETE" -> AccountRole.ATHLETE
        else -> null
    }

    override suspend fun signOut() {
        // Caller discards the in-memory session; server token revocation is not available yet.
    }
}
