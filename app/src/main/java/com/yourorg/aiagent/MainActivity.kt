package com.yourorg.aiagent

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.yourorg.aiagent.ui.AgentScreen
import com.yourorg.aiagent.ui.AgentViewModel

class MainActivity : ComponentActivity() {

    private val vm: AgentViewModel by viewModels {
        object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                @Suppress("UNCHECKED_CAST") (AgentViewModel(application as AgentApp) as T)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        maybeRequestOverlayPermission() // orb only starts after the user explicitly grants this
        setContent {
            MaterialTheme(colorScheme = darkAgentColorScheme()) {
                AgentScreen(vm)
            }
        }
    }

    private fun maybeRequestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            // We only navigate the user to the system settings screen — the grant
            // itself is a manual toggle only the user can flip, never automated.
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
    }
}

@Composable
fun darkAgentColorScheme() = androidx.compose.material3.darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF76B900),
    secondary = androidx.compose.ui.graphics.Color(0xFF9B5CFF),
    background = androidx.compose.ui.graphics.Color(0xFF0B0E11),
    surface = androidx.compose.ui.graphics.Color(0xFF15191E)
)
