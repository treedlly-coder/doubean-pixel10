package com.github.bumblebee202111.doubean

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import com.github.bumblebee202111.doubean.model.theme.ThemeMode
import com.github.bumblebee202111.doubean.navigation.TopLevelDestination
import com.github.bumblebee202111.doubean.navigation.toNavKeyOrNull
import com.github.bumblebee202111.doubean.ui.DoubeanApp
import com.github.bumblebee202111.doubean.ui.common.SnackbarManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainActivityViewModel by viewModels()

    @Inject
    lateinit var snackbarManager: SnackbarManager

    private var pendingDeepLinkKey by mutableStateOf<NavKey?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureSplashScreen()

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                lightScrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT,
            )
        )
        window.isNavigationBarContrastEnforced = false

        pendingDeepLinkKey = intent.data?.toString()?.toNavKeyOrNull()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val authSession by viewModel.authSession.collectAsStateWithLifecycle()
            val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()

            when (val state = uiState) {
                MainActivityUiState.Loading -> Unit
                is MainActivityUiState.Ready -> {
                    val systemDarkTheme = isSystemInDarkTheme()
                    val darkTheme = when (state.themeMode) {
                        ThemeMode.SYSTEM -> systemDarkTheme
                        ThemeMode.LIGHT -> false
                        ThemeMode.DARK -> true
                    }

                    DisposableEffect(darkTheme) {
                        val insetsController =
                            WindowCompat.getInsetsController(window, window.decorView)
                        insetsController.isAppearanceLightStatusBars = !darkTheme
                        insetsController.isAppearanceLightNavigationBars = !darkTheme
                        onDispose {}
                    }

                    DoubeanTheme(
                        themeMode = state.themeMode,
                        dynamicColor = state.useDynamicColor,
                    ) {
                        val topLevelDestinations = TopLevelDestination.entries
                        val startRoute =
                            topLevelDestinations.find { it.tab == state.startupTab }?.route
                                ?: TopLevelDestination.Subjects.route

                        DoubeanApp(
                            snackbarManager = snackbarManager,
                            startRoute = startRoute,
                            topLevelDestinations = topLevelDestinations,
                            isLoggedIn = authSession != null,
                            fallbackUserName = authSession?.userName ?: authSession?.userId,
                            currentUser = currentUser,
                            pendingDeepLinkKey = pendingDeepLinkKey,
                            onDeepLinkConsumed = { pendingDeepLinkKey = null }
                        )
                    }
                }
            }
        }

        val contentView: View = findViewById(android.R.id.content)
        contentView.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    return if (viewModel.uiState.value is MainActivityUiState.Ready) {
                        contentView.viewTreeObserver.removeOnPreDrawListener(this)
                        true
                    } else {
                        false
                    }
                }
            }
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val deepLinkKey = intent.data?.toString()?.toNavKeyOrNull()
        if (deepLinkKey != null) {
            pendingDeepLinkKey = deepLinkKey
        }
    }

    private fun configureSplashScreen() {
        splashScreen.setOnExitAnimationListener { splashScreenView ->
            ObjectAnimator.ofFloat(splashScreenView, View.ALPHA, 1f, 0f).apply {
                interpolator = DecelerateInterpolator()
                duration = SPLASH_EXIT_DURATION_MS
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        splashScreenView.remove()
                    }
                })
                start()
            }
        }
    }

    companion object {
        private const val SPLASH_EXIT_DURATION_MS = 180L
    }
}