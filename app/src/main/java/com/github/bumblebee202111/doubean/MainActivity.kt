package com.github.bumblebee202111.doubean

import android.os.Bundle
import androidx.compose.runtime.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import com.github.bumblebee202111.doubean.ui.Shelf

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        val prefs = getSharedPreferences("appearance", MODE_PRIVATE)
        val model = androidx.lifecycle.ViewModelProvider(this)[com.github.bumblebee202111.doubean.ui.ShelfModel::class.java]
        setContent {
            var dynamic by remember { mutableStateOf(prefs.getBoolean("dynamic", false)) }
            DoubeanTheme(dynamicColor = dynamic) {
                Shelf(model,dynamic) {
                    dynamic = it
                    prefs.edit().putBoolean("dynamic", it).apply()
                }
            }
        }
    }
}
