package com.anasivs.opengymwatch.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenGymApiTest {
    @Test
    fun serverAddressesAreNormalizedLikeThePhoneApp() {
        assertEquals("https://gym.example.com", OpenGymApi.normalizeServer(" gym.example.com/ "))
        assertEquals("https://gym.example.com", OpenGymApi.normalizeServer("https://gym.example.com/app/"))
        assertEquals("http://192.168.1.20:8080", OpenGymApi.normalizeServer("http://192.168.1.20:8080"))
        assertEquals("https://gym.example.com:8443", OpenGymApi.normalizeServer("gym.example.com:8443"))
        assertNull(OpenGymApi.normalizeServer(""))
        assertNull(OpenGymApi.normalizeServer("ftp://gym.example.com"))
        assertNull(OpenGymApi.normalizeServer("not a url"))
    }

    @Test
    fun pairingCodesLoseSpacesAndCase() {
        assertEquals("K7WQ2MZP", OpenGymApi.normalizeCode("k7wq 2mzp"))
        assertEquals("K7WQ2MZP", OpenGymApi.normalizeCode(" K7WQ-2MZP "))
    }
}
