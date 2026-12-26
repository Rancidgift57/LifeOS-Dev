package com.lifeos.dev

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.lifeos.dev.app.navigation.LifeOSNavHost
import com.lifeos.dev.core.automation.AutomationEngine
import com.lifeos.dev.core.common.LifeOSTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) { AutomationEngine(applicationContext).run() }
        }
        setContent {
            LifeOSTheme {
                LifeOSNavHost()
            }
        }
    }
}
