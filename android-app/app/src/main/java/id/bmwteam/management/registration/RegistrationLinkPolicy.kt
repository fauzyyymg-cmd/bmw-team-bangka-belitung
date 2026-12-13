package id.bmwteam.management.registration

/**
 * Rules for the central registration link. The remote service must persist this
 * configuration and enforce it when accepting a submitted application.
 */
data class RegistrationLinkSettings(
    val isOpen: Boolean,
    val allowedBranchIds: Set<String>,
    val publicUrl: String? = null,
    val updatedBy: String? = null,
    val updatedAtEpochSeconds: Long? = null
) {
    init {
        require(allowedBranchIds.none { it.isBlank() }) {
            "Daftar cabang tidak boleh memuat ID kosong."
        }
        require(publicUrl == null || publicUrl.startsWith("https://")) {
            "Tautan pendaftaran harus menggunakan HTTPS."
        }
    }
}

sealed interface RegistrationSubmissionValidation {
    data object Allowed : RegistrationSubmissionValidation
    data class Denied(val reason: String) : RegistrationSubmissionValidation
}

object RegistrationLinkPolicy {
    fun validateSubmission(
        settings: RegistrationLinkSettings,
        selectedBranchId: String
    ): RegistrationSubmissionValidation {
        if (!settings.isOpen) {
            return RegistrationSubmissionValidation.Denied("Pendaftaran sedang ditutup.")
        }
        if (selectedBranchId.isBlank()) {
            return RegistrationSubmissionValidation.Denied("Cabang wajib dipilih.")
        }
        if (selectedBranchId !in settings.allowedBranchIds) {
            return RegistrationSubmissionValidation.Denied("Pendaftaran untuk cabang ini tidak dibuka.")
        }
        return RegistrationSubmissionValidation.Allowed
    }

    fun updateSettings(
        current: RegistrationLinkSettings,
        actorRole: String,
        actorId: String,
        isOpen: Boolean,
        allowedBranchIds: Set<String>,
        publicUrl: String?,
        updatedAtEpochSeconds: Long
    ): RegistrationLinkSettings {
        require(actorRole == "CENTRAL") { "Hanya Admin Pusat yang dapat mengatur pendaftaran." }
        require(actorId.isNotBlank()) { "Identitas Admin Pusat tidak valid." }
        require(updatedAtEpochSeconds > 0) { "Waktu perubahan tidak valid." }
        return current.copy(
            isOpen = isOpen,
            allowedBranchIds = allowedBranchIds,
            publicUrl = publicUrl,
            updatedBy = actorId,
            updatedAtEpochSeconds = updatedAtEpochSeconds
        )
    }
}
