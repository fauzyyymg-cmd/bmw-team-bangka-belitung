package id.bmwteam.management.registration

/**
 * Domain model for athlete applications submitted through the Central Admin
 * registration link/QR. This is an in-memory workflow model; persistence and
 * authenticated API enforcement are still required before production use.
 */
enum class ApprovalStatus {
    WAITING_BRANCH,
    WAITING_CENTRAL,
    APPROVED,
    REJECTED
}

enum class ReviewerLevel { BRANCH, CENTRAL }

data class AthleteApplication(
    val id: String,
    val fullName: String,
    val selectedBranchId: String,
    val status: ApprovalStatus = ApprovalStatus.WAITING_BRANCH,
    val branchApprovedBy: String? = null,
    val branchApprovedAt: Long? = null,
    val centralApprovedBy: String? = null,
    val centralApprovedAt: Long? = null,
    val rejectedBy: String? = null,
    val rejectionLevel: ReviewerLevel? = null,
    val rejectionReason: String? = null,
    val birthDate: String = "",
    val whatsapp: String = "",
    val branchName: String = ""
) {
    val accountCanBeActivated: Boolean
        get() = status == ApprovalStatus.APPROVED &&
            branchApprovedBy != null && branchApprovedAt != null &&
            centralApprovedBy != null && centralApprovedAt != null
}

sealed interface ApplicationDecision {
    data class Accepted(val application: AthleteApplication) : ApplicationDecision
    data class Denied(val reason: String) : ApplicationDecision
}

object AthleteApprovalWorkflow {
    fun approveByBranch(
        application: AthleteApplication,
        reviewerId: String,
        reviewerBranchId: String,
        approvedAt: Long
    ): ApplicationDecision {
        if (application.status != ApprovalStatus.WAITING_BRANCH) {
            return ApplicationDecision.Denied("Pengajuan bukan dalam antrean persetujuan cabang.")
        }
        if (reviewerBranchId != application.selectedBranchId) {
            return ApplicationDecision.Denied("Admin Cabang hanya dapat memeriksa cabang yang menjadi kewenangannya.")
        }
        if (reviewerId.isBlank()) {
            return ApplicationDecision.Denied("Identitas admin tidak valid.")
        }
        return ApplicationDecision.Accepted(
            application.copy(
                status = ApprovalStatus.WAITING_CENTRAL,
                branchApprovedBy = reviewerId,
                branchApprovedAt = approvedAt
            )
        )
    }

    fun approveByCentral(
        application: AthleteApplication,
        reviewerId: String,
        approvedAt: Long
    ): ApplicationDecision {
        if (application.status != ApprovalStatus.WAITING_CENTRAL ||
            application.branchApprovedBy == null || application.branchApprovedAt == null
        ) {
            return ApplicationDecision.Denied("Persetujuan Admin Cabang wajib diselesaikan terlebih dahulu.")
        }
        if (reviewerId.isBlank()) {
            return ApplicationDecision.Denied("Identitas admin tidak valid.")
        }
        return ApplicationDecision.Accepted(
            application.copy(
                status = ApprovalStatus.APPROVED,
                centralApprovedBy = reviewerId,
                centralApprovedAt = approvedAt
            )
        )
    }

    fun reject(
        application: AthleteApplication,
        reviewerLevel: ReviewerLevel,
        reviewerId: String,
        reason: String
    ): ApplicationDecision {
        val allowed = when (reviewerLevel) {
            ReviewerLevel.BRANCH -> application.status == ApprovalStatus.WAITING_BRANCH
            ReviewerLevel.CENTRAL -> application.status == ApprovalStatus.WAITING_CENTRAL
        }
        if (!allowed) {
            return ApplicationDecision.Denied("Admin tidak dapat menolak pengajuan pada tahap ini.")
        }
        if (reviewerId.isBlank() || reason.isBlank()) {
            return ApplicationDecision.Denied("Identitas admin dan alasan penolakan wajib diisi.")
        }
        return ApplicationDecision.Accepted(
            application.copy(
                status = ApprovalStatus.REJECTED,
                rejectedBy = reviewerId,
                rejectionLevel = reviewerLevel,
                rejectionReason = reason.trim()
            )
        )
    }
}
