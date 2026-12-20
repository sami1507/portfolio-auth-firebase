package com.sami.authapp

import org.junit.Assert.*
import org.junit.Test

class ProfileTest {
    @Test fun phoneIsOptionalAndPreservesLeadingZeros() {
        assertTrue(Profile("Sam", "").valid)
        assertTrue(Profile("سامي", "+123456789012345").valid)
        assertEquals("001234567", Profile("Sam", "001234567").fields()["phone"])
    }

    @Test fun rejectsInvalidValues() {
        for (phone in listOf("123", "123456a", "+", "1234567890123456", "00 112233")) {
            assertFalse(Profile("Sam", phone).valid)
        }
        assertFalse(Profile("   ", "").valid)
        assertFalse(Profile("a".repeat(81), "").valid)
        assertTrue(Profile("a".repeat(80), "").valid)
    }
}
