package id.bmwteam.management.registration

/**
 * Public registration gate controlled by Central Admin.
 * The server must persist this value and verify that the selected branch is active.
 */
data class RegistrationAvailability(
    val isOpen: Boolean = false,
    val allowedBranchIds: Set<String> = emptySet()
) {
    fun canRegisterFor(branchId: String, activeBranchIds: Set<String>): Boolean {
        if (!isOpen || branchId.isBlank()) return false
        if (branchId !in activeBranchIds) return false
        return branchId in allowedBranchIds
    }

    fun normalized(): RegistrationAvailability = copy(
        allowedBranchIds = allowedBranchIds
            .asSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .toSet()
    )
}
