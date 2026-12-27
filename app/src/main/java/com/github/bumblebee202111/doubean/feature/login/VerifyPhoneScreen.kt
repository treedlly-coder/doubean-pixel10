package com.github.bumblebee202111.doubean.feature.login

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.net.toUri
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.bumblebee202111.doubean.R
import com.github.bumblebee202111.doubean.model.auth.CaptchaSolution
import com.github.bumblebee202111.doubean.model.auth.JCaptcha
import com.github.bumblebee202111.doubean.ui.component.BackButton
import com.github.bumblebee202111.doubean.ui.component.DoubeanButton
import com.github.bumblebee202111.doubean.ui.component.DoubeanTopAppBar

@Composable
fun VerifyPhoneScreen(
    onBackClick: () -> Unit,
    onSuccess: () -> Unit,
    viewModel: VerifyPhoneViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    VerifyPhoneScreen(
        uiState = uiState,
        onRequestPhoneCode = viewModel::requestPhoneCode,
        onPhoneCodeChanged = viewModel::updatePhoneCode,
        onVerifyCaptcha = viewModel::verifyCaptcha,
        onVerifyPhoneCode = viewModel::verifyPhoneCode,
        onBackClick = onBackClick,
        onSuccess = onSuccess
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyPhoneScreen(
    uiState: VerifyPhoneMainUiState,
    onRequestPhoneCode: () -> Unit,
    onPhoneCodeChanged: (String) -> Unit,
    onVerifyCaptcha: (solution: CaptchaSolution) -> Unit,
    onVerifyPhoneCode: () -> Unit,
    onBackClick: () -> Unit,
    onSuccess: () -> Unit,
) {

    if (uiState is VerifyPhoneMainUiState.VerificationSuccess) {
        LaunchedEffect(uiState.message) {
            onSuccess()
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            DoubeanTopAppBar(
                navigationIcon = {
                    BackButton(onClick = onBackClick)
                },
                titleText = stringResource(R.string.verify_phone_title),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        when (uiState) {
            is VerifyPhoneMainUiState.Active -> ActiveContent(
                activeUiState = uiState,
                onRequestPhoneCode = onRequestPhoneCode,
                onPhoneCodeChanged = onPhoneCodeChanged,
                onVerifyCaptcha = onVerifyCaptcha,
                onVerifyPhoneCode = onVerifyPhoneCode,
                modifier = Modifier.padding(innerPadding)
            )

            is VerifyPhoneMainUiState.VerificationSuccess -> Unit
        }
    }
}

@Composable
private fun ActiveContent(
    activeUiState: VerifyPhoneMainUiState.Active,
    onRequestPhoneCode: () -> Unit,
    onPhoneCodeChanged: (String) -> Unit,
    onVerifyCaptcha: (solution: CaptchaSolution) -> Unit,
    onVerifyPhoneCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        activeUiState.jCaptcha?.let { captcha ->
            CaptchaWebView(
                jCaptcha = captcha,
                onVerifyCaptcha = onVerifyCaptcha
            )
        }

        OutlinedTextField(
            value = activeUiState.phoneCode,
            onValueChange = { onPhoneCodeChanged(it) },
            enabled = activeUiState.isCodeSent,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.verify_phone_code_label)) },
            isError = activeUiState.phoneCode.isNotEmpty() && !activeUiState.isPhoneCodeValid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )

        DoubeanButton(
            onClick = onRequestPhoneCode,
            modifier = Modifier.fillMaxWidth(),
            enabled = !activeUiState.isRequestingCode &&
                activeUiState.jCaptcha == null &&
                activeUiState.countdownSeconds == 0
        ) {
            if (activeUiState.isRequestingCode) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current,
                )
            } else {
                val text = if (activeUiState.countdownSeconds > 0) {
                    "${activeUiState.countdownSeconds}s"
                } else {
                    stringResource(R.string.verify_phone_request_code_button)
                }
                Text(text)
            }
        }

        if (activeUiState.isCodeSent) {
            DoubeanButton(
                onClick = onVerifyPhoneCode,
                modifier = Modifier.fillMaxWidth(),
                enabled = activeUiState.canVerify
            ) {
                if (activeUiState.isVerifyingCode) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current,
                    )
                } else {
                    Text(stringResource(R.string.verify_phone_verify_button))
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun CaptchaWebView(
    jCaptcha: JCaptcha,
    onVerifyCaptcha: (solution: CaptchaSolution) -> Unit,
) {
    var isLoading by remember { mutableStateOf(true) }
    val submitted = remember(jCaptcha) { AtomicBoolean(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            isLoading = false
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val uri = request?.url ?: return false
                            val urlString = uri.toString()
                            val isAllowedCallback =
                                isAllowedCaptchaUri(uri) || uri.scheme.equals("douban", ignoreCase = true)
                            if (isAllowedCallback && (
                                    urlString.contains("/captcha/verify_captcha") ||
                                        uri.getQueryParameter("ticket") != null
                                    )
                            ) {
                                val ticket = uri.getQueryParameter("ticket")?.takeIf(String::isNotBlank)
                                    ?: return false
                                val randstr = uri.getQueryParameter("randstr")?.takeIf(String::isNotBlank)
                                    ?: return false
                                val tcAppId = uri.getQueryParameter("tc_app_id")
                                    ?: uri.getQueryParameter("appid")
                                    ?: jCaptcha.tcAppId
                                if (submitted.compareAndSet(false, true)) {
                                    onVerifyCaptcha(
                                        CaptchaSolution(
                                            ticket = ticket,
                                            randstr = randstr,
                                            tcAppId = tcAppId,
                                        )
                                    )
                                }
                                return true
                            }
                            return !isAllowedCaptchaUri(uri)
                        }
                    }
                    val initialUri = runCatching { jCaptcha.touchCapUrl.toUri() }.getOrNull()
                    if (initialUri != null && isAllowedCaptchaUri(initialUri)) {
                        loadUrl(jCaptcha.touchCapUrl)
                    } else {
                        isLoading = false
                    }
                }
            },
            onRelease = { webView ->
                webView.stopLoading()
                webView.destroy()
            },
        )
        if (isLoading) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.loading))
            }
        }
    }
}

private fun isAllowedCaptchaUri(uri: Uri): Boolean {
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    return host == "douban.com" ||
        host.endsWith(".douban.com") ||
        host == "qq.com" ||
        host.endsWith(".qq.com") ||
        host == "gtimg.com" ||
        host.endsWith(".gtimg.com") ||
        host == "qcloud.com" ||
        host.endsWith(".qcloud.com")
}