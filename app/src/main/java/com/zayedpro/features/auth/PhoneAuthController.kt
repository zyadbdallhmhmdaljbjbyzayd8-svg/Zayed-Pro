package com.zayedpro.features.auth

import android.app.Activity
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.zayedpro.core.CoreFormatters
import java.util.concurrent.TimeUnit

data class PhoneAuthUiState(
    val phoneNumber: String = "",
    val otpCode: String = "",
    val verificationId: String? = null,
    val codeSent: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

class PhoneAuthController(
    private val auth: FirebaseAuth
) {
    fun sendOtp(
        activity: Activity,
        rawPhone: String,
        onStateChange: (PhoneAuthUiState) -> Unit,
        currentState: PhoneAuthUiState,
        onAuthenticated: (String) -> Unit
    ) {
        val normalizedPhone = rawPhone.trim()
        if (normalizedPhone.length < 8) {
            onStateChange(currentState.copy(errorMessage = "يرجى إدخال رقم هاتف صحيح مع مفتاح الدولة"))
            return
        }

        onStateChange(
            currentState.copy(
                phoneNumber = normalizedPhone,
                isLoading = true,
                errorMessage = null,
                infoMessage = "جاري إرسال رمز التحقق..."
            )
        )

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                signInWithCredential(credential, onStateChange, currentState, onAuthenticated)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                onStateChange(
                    currentState.copy(
                        isLoading = false,
                        errorMessage = "تعذر إرسال رمز التحقق: ${CoreFormatters.sanitizeLogMessage(e.message)}",
                        infoMessage = null
                    )
                )
            }

            override fun onCodeSent(
                verId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onStateChange(
                    currentState.copy(
                        verificationId = verId,
                        codeSent = true,
                        isLoading = false,
                        errorMessage = null,
                        infoMessage = "تم إرسال رمز التحقق إلى هاتفك"
                    )
                )
            }
        }

        val options = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(normalizedPhone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .build()

        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    fun verifyOtpCode(
        verificationId: String?,
        otpInput: String,
        onStateChange: (PhoneAuthUiState) -> Unit,
        currentState: PhoneAuthUiState,
        onAuthenticated: (String) -> Unit
    ) {
        val cleanOtp = otpInput.trim()
        if (verificationId.isNullOrBlank()) {
            onStateChange(currentState.copy(errorMessage = "اطلب رمز التحقق أولاً"))
            return
        }
        if (cleanOtp.length < 4) {
            onStateChange(currentState.copy(errorMessage = "أدخل رمز التحقق كاملاً"))
            return
        }
        val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
        signInWithCredential(credential, onStateChange, currentState, onAuthenticated)
    }

    private fun signInWithCredential(
        credential: PhoneAuthCredential,
        onStateChange: (PhoneAuthUiState) -> Unit,
        currentState: PhoneAuthUiState,
        onAuthenticated: (String) -> Unit
    ) {
        onStateChange(currentState.copy(isLoading = true, errorMessage = null))
        auth.signInWithCredential(credential)
            .addOnSuccessListener { result ->
                val uid = result.user?.uid.orEmpty()
                onStateChange(
                    currentState.copy(
                        isLoading = false,
                        otpCode = "",
                        errorMessage = null,
                        infoMessage = "تم تسجيل الدخول بنجاح"
                    )
                )
                if (uid.isNotBlank()) onAuthenticated(uid)
            }
            .addOnFailureListener { ex ->
                onStateChange(
                    currentState.copy(
                        isLoading = false,
                        errorMessage = "فشل التحقق من الرمز: ${CoreFormatters.sanitizeLogMessage(ex.message)}"
                    )
                )
            }
    }
}
