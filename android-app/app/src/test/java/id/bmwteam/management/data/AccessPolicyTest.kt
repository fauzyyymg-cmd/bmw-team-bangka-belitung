package id.bmwteam.management.data

import org.junit.Assert.*
import org.junit.Test

class AccessPolicyTest {
    private fun session(role: AccountRole, branch: String? = null) =
        AuthenticatedSession("u-1", "Pengguna Uji", role, branch, "test-token", 2_000_000_000)

    @Test fun centralCanAccessEveryBranch() {
        assertTrue(AccessPolicy.canAccessBranch(session(AccountRole.CENTRAL), "Bangka"))
        assertTrue(AccessPolicy.canAccessBranch(session(AccountRole.CENTRAL), "Belitung"))
    }

    @Test fun branchAndCoachAreLimitedToTheirOwnBranch() {
        assertTrue(AccessPolicy.canAccessBranch(session(AccountRole.BRANCH, "Bangka"), "Bangka"))
        assertFalse(AccessPolicy.canAccessBranch(session(AccountRole.BRANCH, "Bangka"), "Belitung"))
        assertFalse(AccessPolicy.canAccessBranch(session(AccountRole.COACH, "Bangka"), "Belitung"))
        assertFalse(AccessPolicy.canAccessBranch(session(AccountRole.ATHLETE, "Bangka"), ""))
    }

    @Test fun financeAndMemberPermissionsAreSeparated() {
        assertTrue(AccessPolicy.canManageFinance(AccountRole.CENTRAL))
        assertTrue(AccessPolicy.canManageFinance(AccountRole.BRANCH))
        assertFalse(AccessPolicy.canManageFinance(AccountRole.COACH))
        assertFalse(AccessPolicy.canManageFinance(AccountRole.ATHLETE))

        assertTrue(AccessPolicy.canManageMembers(AccountRole.CENTRAL))
        assertTrue(AccessPolicy.canManageMembers(AccountRole.BRANCH))
        assertFalse(AccessPolicy.canManageMembers(AccountRole.COACH))
        assertFalse(AccessPolicy.canManageMembers(AccountRole.ATHLETE))
        assertTrue(AccessPolicy.canViewMemberDirectory(AccountRole.COACH))
        assertFalse(AccessPolicy.canViewMemberDirectory(AccountRole.ATHLETE))
    }

    @Test fun combinedAttendanceAndApprovalAreRestricted() {
        assertTrue(AccessPolicy.canCreateCombinedAttendance(AccountRole.CENTRAL))
        assertFalse(AccessPolicy.canCreateCombinedAttendance(AccountRole.BRANCH))
        assertTrue(AccessPolicy.canReviewBranchApplication(AccountRole.BRANCH))
        assertFalse(AccessPolicy.canReviewBranchApplication(AccountRole.CENTRAL))
        assertTrue(AccessPolicy.canReviewCentralApplication(AccountRole.CENTRAL))
        assertFalse(AccessPolicy.canReviewCentralApplication(AccountRole.BRANCH))
    }

    @Test fun nonCentralAccountsMustHaveBranch() {
        try {
            session(AccountRole.BRANCH)
            fail("Expected branch constraint")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun branchGuardRejectsCrossBranchAccess() {
        try {
            AccessPolicy.requireBranchAccess(session(AccountRole.BRANCH, "Bangka"), "Belitung")
            fail("Expected branch access to be rejected")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun expiredSessionIsRejected() {
        val active = session(AccountRole.BRANCH, "Bangka")
        assertTrue(AccessPolicy.isSessionActive(active, 1_999_999_999))
        assertFalse(AccessPolicy.isSessionActive(active, 2_000_000_000))
        try {
            AccessPolicy.requireActiveSession(active, 2_000_000_000)
            fail("Expected expired session to be rejected")
        } catch (_: IllegalArgumentException) { }
    }
}
