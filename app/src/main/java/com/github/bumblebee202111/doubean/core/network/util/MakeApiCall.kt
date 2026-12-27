package com.github.bumblebee202111.doubean.core.network.util

import android.util.Log
import com.github.bumblebee202111.doubean.BuildConfig
import com.github.bumblebee202111.doubean.model.ApiError
import com.github.bumblebee202111.doubean.model.AppResult
import kotlin.coroutines.cancellation.CancellationException

suspend fun <T : Any, R : Any> makeApiCall(
    apiCall: suspend () -> T,
    mapSuccess: suspend (T) -> R,
): AppResult<R> {
    return try {
        val response = apiCall()
        val parsedData = mapSuccess(response)
        AppResult.Success(parsedData)
    } catch (e: Exception) {
        if (e is CancellationException) throw e

        val appError = handleError(e)
        if (BuildConfig.DEBUG) {
            Log.i(
                "makeApiCall",
                "API call failed. Type: ${appError::class.simpleName}, Original: ${e.message}",
                e
            )
        } else {
            val codeInfo = (appError as? ApiError)?.let { "status=${it.status}, code=${it.code}" } ?: ""
            Log.i("makeApiCall", "API call failed. Type: ${appError::class.simpleName} $codeInfo")
        }
        AppResult.Error(appError)
    }
}