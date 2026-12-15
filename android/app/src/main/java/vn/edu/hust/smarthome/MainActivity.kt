package vn.edu.hust.smarthome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import vn.edu.hust.smarthome.ui.navigation.SmartHomeApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SmartHomeApplication).appContainer
        setContent {
            SmartHomeApp(appContainer = container)
        }
    }
}
