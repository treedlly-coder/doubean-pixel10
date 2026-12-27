package com.github.bumblebee202111.doubean.model.auth

sealed interface RequestPhoneCodeResult {
    data object Success : RequestPhoneCodeResult
    data class Failed(
        val description: String,
        val jCaptcha: JCaptcha? = null,
    ) : RequestPhoneCodeResult
}
