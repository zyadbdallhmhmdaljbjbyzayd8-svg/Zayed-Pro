package com.zayedpro

import com.zayedpro.features.attachments.AttachmentValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentValidatorTest {

    @Test
    fun `rejects non image or oversized attachment`() {
        val pdfCheck = AttachmentValidator.validate("application/pdf", 1024L, "uid-1", "cust-1")
        assertFalse(pdfCheck.valid)

        val largeCheck = AttachmentValidator.validate("image/jpeg", 6L * 1024 * 1024, "uid-1", "cust-1")
        assertFalse(largeCheck.valid)
    }

    @Test
    fun `accepts valid image within size limit`() {
        val okCheck = AttachmentValidator.validate("image/png", 512_000L, "uid-1", "cust-1")
        assertTrue(okCheck.valid)
    }
}
