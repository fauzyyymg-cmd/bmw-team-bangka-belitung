package id.bmwteam.management.registration

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistrationAvailabilityTest {
    @Test
    fun closedRegistrationRejectsEveryBranch() {
        val policy = RegistrationAvailability(false, setOf("BANGKA"))
        assertFalse(policy.canRegisterFor("BANGKA", setOf("BANGKA")))
    }

    @Test
    fun onlyAllowedActiveBranchesCanRegister() {
        val policy = RegistrationAvailability(true, setOf("BANGKA", "BELITUNG"))
        val active = setOf("BANGKA", "BELITUNG", "PANGKALPINANG")
        assertTrue(policy.canRegisterFor("BANGKA", active))
        assertTrue(policy.canRegisterFor("BELITUNG", active))
        assertFalse(policy.canRegisterFor("PANGKALPINANG", active))
        assertFalse(policy.canRegisterFor("NONAKTIF", active))
    }

    @Test
    fun blankBranchIsRejected() {
        val policy = RegistrationAvailability(true, setOf("BANGKA"))
        assertFalse(policy.canRegisterFor("", setOf("BANGKA")))
    }

    @Test
    fun normalizationTrimsAndDropsBlankIds() {
        val policy = RegistrationAvailability(true, setOf(" BANGKA ", "", "BELITUNG")).normalized()
        assertTrue(policy.allowedBranchIds.contains("BANGKA"))
        assertTrue(policy.allowedBranchIds.contains("BELITUNG"))
        assertFalse(policy.allowedBranchIds.contains(""))
    }
}
