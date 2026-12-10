package com.stratos.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.stratos.launcher.ui.StratosAppRoot
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            StratosAppRoot(
                onLaunchGame = { instanceId, serverId, openControlsEditor ->
                    GameActivity.launch(
                        context = this,
                        instanceId = instanceId,
                        serverId = serverId,
                        editorOnly = openControlsEditor
                    )
                }
            )
        }
    }
}
