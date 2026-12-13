package id.bmwteam.management.data

import org.json.JSONObject
import java.time.Instant

/** Server-backed member directory. Branch authorization is enforced again by the API. */
class RemoteMemberRepository(
    private val api: BmwApiClient
) : MemberRepository {

    override suspend fun listMembers(
        session: AuthenticatedSession,
        branchId: String?
    ): RepositoryResult<List<StoredMember>> {
        val query = if (session.role == AccountRole.CENTRAL && !branchId.isNullOrBlank()) {
            "?branchId=$branchId"
        } else {
            ""
        }
        return when (val result = api.get("members$query", session.accessToken)) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> try {
                val rows = result.value.getJSONArray("members")
                val members = (0 until rows.length()).map { index ->
                    val row = rows.getJSONObject(index)
                    StoredMember(
                        id = row.getString("id"),
                        fullName = row.getString("fullName"),
                        birthDate = row.optString("birthDate"),
                        phone = row.optString("whatsapp"),
                        branchId = row.getString("branchId"),
                        category = fromApiCategory(row.optString("category")),
                        active = row.optBoolean("isActive", true),
                        createdAt = parseCreatedAt(row.opt("createdAt"))
                    )
                }
                RepositoryResult.Success(members)
            } catch (_: Exception) {
                RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Data anggota dari server tidak valid.")
            }
        }
    }

    override suspend fun addMember(
        session: AuthenticatedSession,
        member: StoredMember
    ): RepositoryResult<StoredMember> {
        val payload = JSONObject()
            .put("fullName", member.fullName.trim())
            .put("birthDate", member.birthDate)
            .put("whatsapp", member.phone.trim())
            .put("branchId", member.branchId)
            .put("category", toApiCategory(member.category))
        return when (val result = api.postAuthenticated("members", payload, session.accessToken)) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> try {
                val row = result.value.getJSONObject("member")
                RepositoryResult.Success(
                    StoredMember(
                        id = row.getString("id"),
                        fullName = row.getString("fullName"),
                        birthDate = row.optString("birthDate"),
                        phone = row.optString("whatsapp"),
                        branchId = row.getString("branchId"),
                        category = fromApiCategory(row.optString("category")),
                        active = row.optBoolean("isActive", true),
                        createdAt = parseCreatedAt(row.opt("createdAt"))
                    )
                )
            } catch (_: Exception) {
                RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Data anggota tersimpan tetapi respons server tidak valid.")
            }
        }
    }

    override suspend fun setMemberActive(
        session: AuthenticatedSession,
        memberId: String,
        active: Boolean
    ): RepositoryResult<Unit> {
        val result = api.patchAuthenticated(
            "members/$memberId/status",
            JSONObject().put("isActive", active),
            session.accessToken
        )
        return when (result) {
            is RepositoryResult.Success -> RepositoryResult.Success(Unit)
            is RepositoryResult.Failure -> result
        }
    }

    private fun toApiCategory(category: String): String = when (category.uppercase()) {
        "ATLET", "ATHLETE" -> "ATHLETE"
        "PELATIH", "COACH" -> "COACH"
        "PENGURUS", "STAFF" -> "STAFF"
        else -> category.uppercase()
    }

    private fun fromApiCategory(category: String): String = when (category.uppercase()) {
        "ATHLETE" -> "ATLET"
        "COACH" -> "PELATIH"
        "STAFF" -> "PENGURUS"
        else -> category
    }

    private fun parseCreatedAt(value: Any?): Long = when (value) {
        is Number -> value.toLong()
        is String -> runCatching { Instant.parse(value).toEpochMilli() }.getOrDefault(0L)
        else -> 0L
    }
}
