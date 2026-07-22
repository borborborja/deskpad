package com.deskpad.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.deskpad.app.input.DeskpadController
import com.deskpad.app.ui.DeskpadApp
import com.deskpad.app.ui.DeskpadTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeskpadController.initialize(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        )
        setContent {
            DeskpadTheme {
                DeskpadApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        DeskpadController.refresh()
    }
}
