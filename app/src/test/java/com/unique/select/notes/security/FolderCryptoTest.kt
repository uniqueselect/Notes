package com.unique.select.notes.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FolderCryptoTest {
    @Test
    fun encryptDecryptRoundTrip() {
        val password = "correct horse battery staple".toCharArray()
        val salt = FolderCrypto.newSalt()
        val plain = "A private note with a title and body."
        val encrypted = FolderCrypto.encrypt(plain, password, salt)
        assertNotEquals(plain, encrypted)
        assertEquals(plain, FolderCrypto.decrypt(encrypted, password, salt))
    }

    @Test(expected = Exception::class)
    fun wrongPasswordCannotDecrypt() {
        val salt = FolderCrypto.newSalt()
        val encrypted = FolderCrypto.encrypt("secret", "right-password".toCharArray(), salt)
        FolderCrypto.decrypt(encrypted, "wrong-password".toCharArray(), salt)
    }
}
