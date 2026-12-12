package com.mirrorstore.app.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpDownloadValidationTest {
    @Test fun `partial response must start at requested offset`() {
        assertTrue(isMatchingContentRange("bytes 100-199/200", 100))
        assertTrue(isMatchingContentRange("bytes 100-199/*", 100))
        assertFalse(isMatchingContentRange("bytes 99-199/200", 100))
        assertFalse(isMatchingContentRange("bytes 100-200/200", 100))
        assertFalse(isMatchingContentRange("bytes 100-99/200", 100))
        assertFalse(isMatchingContentRange(null, 100))
        assertFalse(isMatchingContentRange("garbage", 100))
        assertFalse(isMatchingContentRange("bytes 0-99/100", 0))
    }
}
