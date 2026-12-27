package com.github.bumblebee202111.doubean.model.auth

import com.github.bumblebee202111.doubean.model.AppError

sealed interface AuthSessionEvent {
    data class SessionExpired(val error: AppError) : AuthSessionEvent
    data object SessionCleared : AuthSessionEvent
    data class AccountChanged(val userId: String) : AuthSessionEvent
}
