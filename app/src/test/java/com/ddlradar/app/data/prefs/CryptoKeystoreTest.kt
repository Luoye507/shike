package com.ddlradar.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CryptoKeystoreTest {
    @Test fun emptyInputRemainsEmpty() {
        assertEquals("", CryptoKeystore.encrypt(""))
        assertEquals("", CryptoKeystore.decrypt(""))
    }

    @Test fun rejectsReversibleBase64AndLegacyRawFormats() {
        listOf("c2VjcmV0", "raw:c2VjcmV0").forEach { stored ->
            assertThrows(CryptoKeystoreException::class.java) { CryptoKeystore.decrypt(stored) }
        }
    }

    @Test fun malformedEncryptedValueFailsExplicitly() {
        assertThrows(CryptoKeystoreException::class.java) { CryptoKeystore.decrypt("enc:bad") }
    }
}
