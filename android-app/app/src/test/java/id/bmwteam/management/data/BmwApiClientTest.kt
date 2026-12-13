package id.bmwteam.management.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BmwApiClientTest {
    @Test
    fun blankServerAddressIsNotConfigured() {
        assertFalse(BmwApiClient("").isConfigured)
        assertFalse(BmwApiClient("http://example.test").isConfigured)
    }

    @Test
    fun onlyHttpsServerAddressIsConfigured() {
        assertTrue(BmwApiClient("https://api.example.test").isConfigured)
        assertTrue(BmwApiClient("https://api.example.test/").isConfigured)
    }
}
