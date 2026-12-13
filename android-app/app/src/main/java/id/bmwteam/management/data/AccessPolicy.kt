package id.bmwteam.management.data

object AccessPolicy {
    fun canManageFinance(role: AccountRole): Boolean =
        role == AccountRole.CENTRAL || role == AccountRole.BRANCH

    fun canManageMembers(role: AccountRole): Boolean =
        role == AccountRole.CENTRAL || role == AccountRole.BRANCH

    fun canViewMemberDirectory(role: AccountRole): Boolean =
        role == AccountRole.CENTRAL || role == AccountRole.BRANCH || role == AccountRole.COACH

    fun canCreateAttendance(role: AccountRole): Boolean =
        role == AccountRole.CENTRAL || role == AccountRole.BRANCH || role == AccountRole.COACH

    fun canCreateCombinedAttendance(role: AccountRole): Boolean =
        role == AccountRole.CENTRAL

    fun canReviewBranchApplication(role: AccountRole): Boolean =
        role == AccountRole.BRANCH

    fun canReviewCentralApplication(role: AccountRole): Boolean =
        role == AccountRole.CENTRAL

    fun canAccessBranch(session: AuthenticatedSession, requestedBranchId: String): Boolean =
        requestedBranchId.isNotBlank() &&
            (session.role == AccountRole.CENTRAL || session.branchId == requestedBranchId)

    fun requireBranchAccess(session: AuthenticatedSession, requestedBranchId: String) {
        require(canAccessBranch(session, requestedBranchId)) {
            "Akun tidak memiliki akses ke cabang tersebut."
        }
    }

    fun isSessionActive(session: AuthenticatedSession, nowEpochSeconds: Long): Boolean =
        session.accessToken.isNotBlank() && session.expiresAtEpochSeconds > nowEpochSeconds

    fun requireActiveSession(session: AuthenticatedSession, nowEpochSeconds: Long) {
        require(isSessionActive(session, nowEpochSeconds)) {
            "Sesi telah berakhir. Silakan masuk kembali."
        }
    }
}
