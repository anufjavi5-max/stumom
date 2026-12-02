package com.example.system

import java.security.MessageDigest

object PinSecurity {
    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pin.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(rawPin: String, expectedHash: String): Boolean {
        if (rawPin.isBlank() || expectedHash.isBlank()) return false
        return hashPin(rawPin) == expectedHash
    }
}
