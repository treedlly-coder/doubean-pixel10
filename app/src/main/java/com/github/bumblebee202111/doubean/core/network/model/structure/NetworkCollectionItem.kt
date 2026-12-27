package com.github.bumblebee202111.doubean.core.network.model.structure

import com.github.bumblebee202111.doubean.model.structure.CollectionItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NetworkCollectionItem(
    @SerialName("is_collected")
    val isCollected: Boolean = false,
)

fun NetworkCollectionItem.toCollectionItem() = CollectionItem(
    isCollected = isCollected,
)
