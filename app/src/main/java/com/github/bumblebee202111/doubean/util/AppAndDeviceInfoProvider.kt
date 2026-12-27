package com.github.bumblebee202111.doubean.util

import android.os.Build
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppAndDeviceInfoProvider @Inject constructor(
    private val udidStorage: UdidStorage,
) {
    val apiClient: String = "1"
    val doubanVersion: String = "7.91.0"
    val android: String = Build.VERSION.SDK_INT.toString()
    val product: String = Build.PRODUCT.ifBlank { "pixel10" }
    val vendor: String = Build.MANUFACTURER.ifBlank { "Google" }
    val model: String = Build.MODEL.ifBlank { "Pixel 10" }
    val brand: String = Build.BRAND.ifBlank { "google" }
    val rom: String = "android"
    val network: String = "wifi"
    val platform: String = "Android"

    @Volatile
    private var cachedUdid: String? = null
    private val udidMutex = Mutex()

    suspend fun getUdid(): String {
        cachedUdid?.let { return it }
        return udidMutex.withLock {
            cachedUdid?.let { return it }
            val existing = udidStorage.getUdid()?.takeIf { it.isNotBlank() }
            if (existing != null) {
                cachedUdid = existing
                return existing
            }
            val generated = generateUdid()
            udidStorage.setUdid(generated)
            cachedUdid = generated
            generated
        }
    }

    fun getUdidBlocking(): String {
        cachedUdid?.let { return it }
        return runBlocking { getUdid() }
    }

    fun getFrodoUserAgent(udid: String = getUdidBlocking()): String {
        return "api-client/$apiClient com.douban.frodo/$doubanVersion(308) " +
            "Android/$android product/$product vendor/$vendor model/$model " +
            "brand/$brand  rom/$rom  network/$network  udid/$udid  platform/$platform"
    }

    private fun generateUdid(): String {
        val raw = "${UUID.randomUUID()}-${Build.FINGERPRINT}-${System.nanoTime()}"
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
