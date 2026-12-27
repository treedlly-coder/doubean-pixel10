package com.github.bumblebee202111.doubean.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NetworkApiError(
    val code: Int = 999,
    @SerialName("msg")
    val message: String = "",
    @SerialName("localized_message")
    val localizedMessage: String? = null,
    val request: String = "",
    val extra: Extra? = null,
) {
    @Serializable
    data class Extra(
        @SerialName("solution_uri")
        val solutionUri: String? = null,
    )
}
