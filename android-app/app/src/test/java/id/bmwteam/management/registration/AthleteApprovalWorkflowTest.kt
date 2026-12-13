package id.bmwteam.management.registration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AthleteApprovalWorkflowTest {
    private fun application() = AthleteApplication(
        id = "APP-001",
        fullName = "Calon Atlet",
        selectedBranchId = "BANGKA-TENGAH"
    )

    @Test
    fun branchApprovalMovesApplicationToCentralQueue() {
        val result = AthleteApprovalWorkflow.approveByBranch(
            application(), "admin-cabang-1", "BANGKA-TENGAH", 100L
        )
        assertTrue(result is ApplicationDecision.Accepted)
        val updated = (result as ApplicationDecision.Accepted).application
        assertEquals(ApprovalStatus.WAITING_CENTRAL, updated.status)
        assertFalse(updated.accountCanBeActivated)
    }

    @Test
    fun wrongBranchCannotApproveApplication() {
        val result = AthleteApprovalWorkflow.approveByBranch(
            application(), "admin-cabang-lain", "BANGKA-BARAT", 100L
        )
        assertTrue(result is ApplicationDecision.Denied)
    }

    @Test
    fun centralApprovalIsBlockedUntilBranchApproval() {
        val result = AthleteApprovalWorkflow.approveByCentral(
            application(), "admin-pusat", 200L
        )
        assertTrue(result is ApplicationDecision.Denied)
    }

    @Test
    fun accountCanActivateOnlyAfterBothApprovals() {
        val branchResult = AthleteApprovalWorkflow.approveByBranch(
            application(), "admin-cabang-1", "BANGKA-TENGAH", 100L
        ) as ApplicationDecision.Accepted
        val centralResult = AthleteApprovalWorkflow.approveByCentral(
            branchResult.application, "admin-pusat", 200L
        ) as ApplicationDecision.Accepted

        assertEquals(ApprovalStatus.APPROVED, centralResult.application.status)
        assertTrue(centralResult.application.accountCanBeActivated)
    }

    @Test
    fun rejectionStoresReviewerAndReason() {
        val result = AthleteApprovalWorkflow.reject(
            application(), ReviewerLevel.BRANCH, "admin-cabang-1", "Data belum lengkap"
        ) as ApplicationDecision.Accepted

        assertEquals(ApprovalStatus.REJECTED, result.application.status)
        assertEquals("Data belum lengkap", result.application.rejectionReason)
        assertFalse(result.application.accountCanBeActivated)
    }
}
