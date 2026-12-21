package com.example

import com.example.data.AuthCrypto
import com.example.data.PulseBeatRepository
import com.example.ui.theme.computeAmbientPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun masterAdminAndCrypto_isVerified() {
        assertTrue(PulseBeatRepository.isMasterAdmin("ADMIN-BLAZE"))
        assertTrue(PulseBeatRepository.isMasterAdmin("admin-blaze"))
        assertFalse(PulseBeatRepository.isMasterAdmin("GUEST"))

        val salt = AuthCrypto.generateSaltBase64()
        val hash = AuthCrypto.hashPassword(PulseBeatRepository.MASTER_ADMIN_DEFAULT_PASS, salt)
        assertTrue(
            AuthCrypto.verifyPasswordConstantTime(
                PulseBeatRepository.MASTER_ADMIN_DEFAULT_PASS,
                salt,
                hash
            )
        )
        assertFalse(
            AuthCrypto.verifyPasswordConstantTime(
                "WrongPass",
                salt,
                hash
            )
        )
    }

    @Test
    fun ambientPaletteDeterminism_isConsistent() {
        val p1 = computeAmbientPalette("song-101", "Midnight Echo")
        val p2 = computeAmbientPalette("song-101", "Midnight Echo")
        assertEquals(p1.name, p2.name)
        assertEquals(p1.primaryColor, p2.primaryColor)
    }
}
