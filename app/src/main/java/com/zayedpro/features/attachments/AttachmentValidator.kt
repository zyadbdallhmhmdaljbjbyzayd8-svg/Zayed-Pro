package com.zayedpro.features.attachments

data class AttachmentValidationResult(
    val valid: Boolean,
    val errorMessage: String? = null
)

object AttachmentValidator {
    const val MAX_IMAGE_BYTES = 5 * 1024 * 1024

    fun validate(
        mimeType: String?,
        sizeBytes: Long,
        ownerUid: String?,
        customerId: String?
    ): AttachmentValidationResult {
        if (ownerUid.isNullOrBlank()) {
            return AttachmentValidationResult(false, "يجب تسجيل الدخول أولاً لرفع المرفق")
        }
        if (customerId.isNullOrBlank()) {
            return AttachmentValidationResult(false, "يجب تحديد العميل المرتبط بالمرفق")
        }
        val cleanMime = mimeType?.lowercase().orEmpty()
        if (!cleanMime.startsWith("image/")) {
            return AttachmentValidationResult(false, "يُسمح برفع صور الإيصالات فقط")
        }
        if (sizeBytes <= 0L) {
            return AttachmentValidationResult(false, "الملف فارغ أو غير صالح")
        }
        if (sizeBytes > MAX_IMAGE_BYTES) {
            return AttachmentValidationResult(false, "حجم الصورة يتجاوز الحد المسموح (5 ميجابايت)")
        }
        return AttachmentValidationResult(true, null)
    }
}
