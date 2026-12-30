package de.andreasgiemza.turnus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.andreasgiemza.turnus.ui.App
import de.andreasgiemza.turnus.ui.TurnusTheme

/** The window of the app. Everything you see in it is described in the package "ui". */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // also draw behind the status bar and the navigation bar
        setContent {
            TurnusTheme { App() }
        }
    }
}
