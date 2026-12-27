package com.github.bumblebee202111.doubean.model.auth

data class CaptchaSolution(
    val ticket: String,
    val randstr: String,
    val tcAppId: String,
)
