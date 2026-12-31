package app.nexus

import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nexus.ui.*

class MainActivity : ComponentActivity() {
    private val model by viewModels<MainModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val p by model.runtime.config.collectAsStateWithLifecycle()
            NexusTheme(p) {
                val light=cs.background.luminance()>.18f
                SideEffect {
                    WindowCompat.getInsetsController(window,window.decorView).apply {
                        isAppearanceLightStatusBars=light
                        isAppearanceLightNavigationBars=light
                    }
                }
                Navigation(model.runtime,p)
            }
        }
    }
    override fun onStart() { super.onStart(); model.runtime.visibility(true) }
    override fun onStop() {
        if (!isChangingConfigurations) model.runtime.visibility(false)
        super.onStop()
    }
}
