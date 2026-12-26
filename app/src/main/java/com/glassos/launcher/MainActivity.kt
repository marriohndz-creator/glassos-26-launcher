package com.glassos.launcher

import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.glassos.launcher.ui.LauncherScreen
import com.glassos.launcher.ui.theme.GlassOSTheme
import com.glassos.launcher.viewmodel.LauncherViewModel
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private val homePressEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* System applies new default Home role automatically */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // True edge-to-edge with crisp white status bar icons over user's Pixel wallpaper
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            GlassOSTheme {
                LauncherScreen(
                    viewModel = viewModel,
                    homePressEvents = homePressEvents,
                    onRequestDefaultLauncher = ::requestDefaultHomeRole
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePressEvents.tryEmit(Unit)
        }
    }

    private fun requestDefaultHomeRole() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME) && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
            val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            roleLauncher.launch(intent)
        } else {
            runCatching {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
        }
    }
}
