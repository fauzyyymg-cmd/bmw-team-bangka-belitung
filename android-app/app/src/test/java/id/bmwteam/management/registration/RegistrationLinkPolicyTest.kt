package id.bmwteam.management.registration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationLinkPolicyTest {
    @Test fun closedLinkRejectsEverySubmission() {
        val settings = RegistrationLinkSettings(false, setOf("BANGKA"))
        val result = RegistrationLinkPolicy.validateSubmission(settings, "BANGKA")
        assertTrue(result is RegistrationSubmissionValidation.Denied)
    }

    @Test fun onlyEnabledBranchesCanSubmit() {
        val settings = RegistrationLinkSettings(true, setOf("BANGKA", "BELITUNG"))
        assertEquals(
            RegistrationSubmissionValidation.Allowed,
            RegistrationLinkPolicy.validateSubmission(settings, "BELITUNG")
        )
        assertTrue(
            RegistrationLinkPolicy.validateSubmission(settings, "PANGKALPINANG")
                is RegistrationSubmissionValidation.Denied
        )
    }

    @Test fun emptyBranchIsRejected() {
        val settings = RegistrationLinkSettings(true, setOf("BANGKA"))
        assertTrue(
            RegistrationLinkPolicy.validateSubmission(settings, " ")
                is RegistrationSubmissionValidation.Denied
        )
    }

    @Test fun branchAdminCannotChangeCentralRegistrationSettings() {
        val current = RegistrationLinkSettings(false, emptySet())
        try {
            RegistrationLinkPolicy.updateSettings(
                current, "BRANCH", "admin-cabang", true,
                setOf("BANGKA"), null, 1L
            )
            throw AssertionError("Expected permission rejection")
        } catch (expected: IllegalArgumentException) {
            assertEquals("Hanya Admin Pusat yang dapat mengatur pendaftaran.", expected.message)
        }
    }

    @Test fun centralUpdateStoresAuditIdentityAndTime() {
        val updated = RegistrationLinkPolicy.updateSettings(
            RegistrationLinkSettings(false, emptySet()),
            "CENTRAL", "admin-pusat", true, setOf("BANGKA"),
            "https://daftar.example.id", 123L
        )
        assertEquals("admin-pusat", updated.updatedBy)
        assertEquals(123L, updated.updatedAtEpochSeconds)
        assertTrue(updated.isOpen)
    }
}
