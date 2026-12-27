package com.github.bumblebee202111.doubean.model.auth

sealed interface VerifyPhoneCodeResult {
    val description: String

    data class Success(override val description: String) : VerifyPhoneCodeResult
    data class Failed(override val description: String) : VerifyPhoneCodeResult
}
