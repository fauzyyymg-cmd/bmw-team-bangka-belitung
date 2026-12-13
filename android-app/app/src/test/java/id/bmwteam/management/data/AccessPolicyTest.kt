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
    }

    @Test fun financeAndReviewPermissionsAreSeparated() {
        assertTrue(AccessPolicy.canManageFinance(AccountRole.CENTRAL))
        assertTrue(AccessPolicy.canManageFinance(AccountRole.BRANCH))
        assertFalse(AccessPolicy.canManageFinance(AccountRole.COACH))
        assertFalse(AccessPolicy.canManageFinance(AccountRole.ATHLETE))
        assertTrue(AccessPolicy.canReviewCentralApplication(AccountRole.CENTRAL))
        assertFalse(AccessPolicy.canReviewCentralApplication(AccountRole.BRANCH))
    }

    @Test fun nonCentralAccountsMustHaveBranch() {
        try {
            session(AccountRole.BRANCH)
            fail("Expected branch constraint")
        } catch (_: IllegalArgumentException) { }
    }
}
