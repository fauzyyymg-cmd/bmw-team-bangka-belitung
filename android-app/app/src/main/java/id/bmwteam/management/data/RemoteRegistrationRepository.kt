package id.bmwteam.management.data

import id.bmwteam.management.registration.ApprovalStatus
import id.bmwteam.management.registration.AthleteApplication
import id.bmwteam.management.registration.RegistrationAvailability
import id.bmwteam.management.registration.RegistrationLinkSettings
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Server-backed two-stage athlete registration. The API remains authoritative
 * for reviewer role, branch scope, transition order and activation eligibility.
 */
class RemoteRegistrationRepository(
    private val api: BmwApiClient
) : RegistrationRepository, RegistrationSettingsRepository {

    override suspend fun getSettings(
        session: AuthenticatedSession
    ): RepositoryResult<RegistrationLinkSettings> {
        return when (val result = api.get("registration/settings", session.accessToken)) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> try {
                val body = result.value
                val branches = body.optJSONArray("branches") ?: JSONArray()
                val allowed = buildSet {
                    for (index in 0 until branches.length()) {
                        branches.optJSONObject(index)?.optString("id")
                            ?.takeIf { it.isNotBlank() && it != "null" }?.let(::add)
                    }
                }
                RepositoryResult.Success(
                    RegistrationLinkSettings(
                        isOpen = body.optBoolean("is_open", body.optBoolean("isOpen", false)),
                        allowedBranchIds = allowed,
                        publicUrl = body.optString("public_url").takeIf { it.startsWith("https://") }
                    )
                )
            } catch (_: Exception) {
                RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Pengaturan pendaftaran dari server tidak valid.")
            }
        }
    }

    override suspend fun updateSettings(
        session: AuthenticatedSession,
        settings: RegistrationLinkSettings
    ): RepositoryResult<RegistrationLinkSettings> {
        if (session.role != AccountRole.CENTRAL) {
            return RepositoryResult.Failure("FORBIDDEN", "Hanya Admin Provinsi/Pusat yang dapat mengatur pendaftaran.")
        }
        val payload = JSONObject()
            .put("isOpen", settings.isOpen)
            .put("allowedBranchIds", JSONArray(settings.allowedBranchIds.toList()))
            .put("publicUrl", settings.publicUrl)
        return when (val result = api.putAuthenticated("registration/settings", payload, session.accessToken)) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> RepositoryResult.Success(settings)
        }
    }

    override suspend fun updateRegistrationAvailability(
        session: AuthenticatedSession,
        availability: RegistrationAvailability
    ): RepositoryResult<RegistrationAvailability> {
        val current = when (val result = getSettings(session)) {
            is RepositoryResult.Failure -> return result
            is RepositoryResult.Success -> result.value
        }
        val updated = current.copy(
            isOpen = availability.isOpen,
            allowedBranchIds = availability.normalized().allowedBranchIds
        )
        return when (val result = updateSettings(session, updated)) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> RepositoryResult.Success(availability.normalized())
        }
    }

    override suspend fun listPending(
        session: AuthenticatedSession,
        branchId: String?
    ): RepositoryResult<List<AthleteApplication>> {
        return when (val result = api.get("registration/applications", session.accessToken)) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> try {
                val rows = result.value.optJSONArray("applications") ?: JSONArray()
                val applications = (0 until rows.length()).mapNotNull { index ->
                    rows.optJSONObject(index)?.let(::parseApplication)
                }.filter { it.status == ApprovalStatus.WAITING_BRANCH || it.status == ApprovalStatus.WAITING_CENTRAL }
                RepositoryResult.Success(applications)
            } catch (_: Exception) {
                RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Antrean pendaftaran dari server tidak valid.")
            }
        }
    }

    override suspend fun submit(
        application: AthleteApplication
    ): RepositoryResult<AthleteApplication> {
        if (application.fullName.isBlank() || application.birthDate.isBlank() ||
            application.whatsapp.isBlank() || application.selectedBranchId.isBlank()) {
            return RepositoryResult.Failure("INVALID_APPLICATION", "Nama, tanggal lahir, WhatsApp, dan cabang wajib diisi.")
        }
        val payload = JSONObject()
            .put("fullName", application.fullName.trim())
            .put("birthDate", application.birthDate)
            .put("whatsapp", application.whatsapp.trim())
            .put("selectedBranchId", application.selectedBranchId)
        return when (val result = api.post("registration/applications", payload)) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> try {
                val row = result.value
                RepositoryResult.Success(
                    application.copy(
                        id = row.getString("id"),
                        status = parseStatus(row.optString("status"))
                    )
                )
            } catch (_: Exception) {
                RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Server menerima pengajuan tetapi responsnya tidak valid.")
            }
        }
    }

    override suspend fun approveByBranch(
        session: AuthenticatedSession,
        applicationId: String
    ): RepositoryResult<AthleteApplication> {
        if (session.role != AccountRole.BRANCH) {
            return RepositoryResult.Failure("FORBIDDEN", "Persetujuan tahap pertama hanya untuk Admin Cabang.")
        }
        return approve(session, applicationId)
    }

    override suspend fun approveByCentral(
        session: AuthenticatedSession,
        applicationId: String
    ): RepositoryResult<AthleteApplication> {
        if (session.role != AccountRole.CENTRAL) {
            return RepositoryResult.Failure("FORBIDDEN", "Persetujuan akhir hanya untuk Admin Provinsi/Pusat.")
        }
        return approve(session, applicationId)
    }

    private suspend fun approve(
        session: AuthenticatedSession,
        applicationId: String
    ): RepositoryResult<AthleteApplication> {
        if (applicationId.isBlank() || applicationId.contains("/")) {
            return RepositoryResult.Failure("INVALID_APPLICATION_ID", "ID pengajuan tidak valid.")
        }
        return when (val result = api.postAuthenticated(
            "registration/applications/$applicationId/approve",
            JSONObject(),
            session.accessToken
        )) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> try {
                val row = result.value
                RepositoryResult.Success(
                    AthleteApplication(
                        id = row.getString("id"),
                        fullName = "",
                        selectedBranchId = "",
                        status = parseStatus(row.optString("status")),
                        branchApprovedBy = if (row.has("branchApprovedAt")) "server" else null,
                        branchApprovedAt = parseEpochMillis(row.opt("branchApprovedAt")),
                        centralApprovedBy = if (row.has("centralApprovedAt")) "server" else null,
                        centralApprovedAt = parseEpochMillis(row.opt("centralApprovedAt"))
                    )
                )
            } catch (_: Exception) {
                RepositoryResult.Failure("INVALID_SERVER_RESPONSE", "Respons persetujuan dari server tidak valid.")
            }
        }
    }

    override suspend fun reject(
        session: AuthenticatedSession,
        applicationId: String,
        reason: String
    ): RepositoryResult<AthleteApplication> {
        if (applicationId.isBlank() || applicationId.contains("/") || reason.isBlank()) {
            return RepositoryResult.Failure("INVALID_REJECTION", "ID pengajuan dan alasan penolakan wajib diisi.")
        }
        if (session.role != AccountRole.BRANCH && session.role != AccountRole.CENTRAL) {
            return RepositoryResult.Failure("FORBIDDEN", "Akun tidak dapat menolak pengajuan.")
        }
        return when (val result = api.postAuthenticated(
            "registration/applications/$applicationId/reject",
            JSONObject().put("reason", reason.trim()),
            session.accessToken
        )) {
            is RepositoryResult.Failure -> result
            is RepositoryResult.Success -> RepositoryResult.Success(
                AthleteApplication(
                    id = applicationId,
                    fullName = "",
                    selectedBranchId = "",
                    status = ApprovalStatus.REJECTED,
                    rejectedBy = session.userId,
                    rejectionReason = reason.trim()
                )
            )
        }
    }

    private fun parseApplication(row: JSONObject): AthleteApplication {
        val branchApprovedAt = parseEpochMillis(row.opt("branchApprovedAt"))
        val centralApprovedAt = parseEpochMillis(row.opt("centralApprovedAt"))
        val status = parseStatus(row.optString("status"))
        return AthleteApplication(
            id = row.getString("id"),
            fullName = row.optString("fullName"),
            selectedBranchId = row.optString("selectedBranchId"),
            status = status,
            branchApprovedBy = branchApprovedAt?.let { "server" },
            branchApprovedAt = branchApprovedAt,
            centralApprovedBy = centralApprovedAt?.let { "server" },
            centralApprovedAt = centralApprovedAt,
            rejectionReason = row.optString("rejectionReason").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    private fun parseStatus(value: String): ApprovalStatus = when (value) {
        "WAITING_BRANCH" -> ApprovalStatus.WAITING_BRANCH
        "WAITING_CENTRAL" -> ApprovalStatus.WAITING_CENTRAL
        "APPROVED" -> ApprovalStatus.APPROVED
        "REJECTED" -> ApprovalStatus.REJECTED
        else -> throw IllegalArgumentException("Unknown application status")
    }

    private fun parseEpochMillis(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
        else -> null
    }
}
