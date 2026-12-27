package com.github.bumblebee202111.doubean.util

interface UdidStorage {
    suspend fun getUdid(): String?
    suspend fun setUdid(udid: String)
}
