package com.example

import com.example.data.security.UserNameHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserNameHelperTest {

    @Test
    fun testAbishekOfficialEmailNameExtraction() {
        val email = "abishekofical3@gmail.com"
        val name = UserNameHelper.extractCallingName(null, email)
        assertEquals("Abishek", name)

        val salutation = UserNameHelper.getFullSalutation(name, "Boss")
        assertEquals("Abishek Boss", salutation)

        val hindiSalutation = UserNameHelper.toHindiSalutation(name, "बॉस")
        assertEquals("अभिषेक बॉस", hindiSalutation)

        val greeting = UserNameHelper.getHindiGreeting(name, "Boss")
        assertTrue(greeting.contains("अभिषेक बॉस"))
        assertTrue(greeting.contains("नमस्ते"))
    }

    @Test
    fun testRebatiBhusalEmailExtraction() {
        val email = "rebatibhusal3@gmail.com"
        val name = UserNameHelper.extractCallingName(null, email)
        assertEquals("Rebati", name)

        val hindiSalutation = UserNameHelper.toHindiSalutation(name, "बॉस")
        assertEquals("रेबती बॉस", hindiSalutation)
    }

    @Test
    fun testDisplayNameExtraction() {
        val name = UserNameHelper.extractCallingName("Abhishek Bhusal", "user@gmail.com")
        assertEquals("Abhishek", name)

        val hindi = UserNameHelper.toHindiSalutation(name, "बॉस")
        assertEquals("अभिषेक बॉस", hindi)
    }
}
