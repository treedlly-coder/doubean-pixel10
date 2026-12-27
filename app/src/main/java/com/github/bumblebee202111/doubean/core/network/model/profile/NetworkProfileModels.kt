package com.github.bumblebee202111.doubean.core.network.model.profile

import kotlinx.serialization.Serializable

@Serializable
data class NetworkProfileCommunityContribution(
    val items: List<NetworkProfileStatItem> = emptyList(),
)

@Serializable
data class NetworkProfileStatItem(
    val title: String = "",
    val total: Int = 0,
    val type: String = "",
    val uri: String = "",
)
