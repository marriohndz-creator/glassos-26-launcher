package com.glassos.launcher

import android.os.Build
import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.lifecycleScope
import com.glassos.launcher.data.WidgetSize
import com.glassos.launcher.system.AndroidWidgetHostManager
import com.glassos.launcher.system.CustomWallpaperStorage
import com.glassos.launcher.system.LocalAppWidgetHostManager
import com.glassos.launcher.ui.LauncherScreen
import com.glassos.launcher.ui.theme.GlassOSTheme
import com.glassos.launcher.viewmodel.LauncherViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()
    private val homePressEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private lateinit var widgetHostManager: AndroidWidgetHostManager

    private var pendingWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingWidgetPage: Int = 0

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* System applies new default Home role automatically */ }

    // Zero-permission native Android 13-16 Photo Picker for custom blurred wallpaper
    private val pickWallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val saved = CustomWallpaperStorage.saveFromUri(this@MainActivity, uri)
                if (saved) {
                    viewModel.onCustomWallpaperSaved()
                }
            }
        }
    }

    // Native Android AppWidget configuration callback
    private val configureWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            if (result.resultCode == Activity.RESULT_OK) {
                commitAndroidWidget(id, pendingWidgetPage)
            } else {
                widgetHostManager.deleteAppWidgetId(id)
            }
        }
    }

    // Native Android AppWidget picker callback
    private val pickWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId)
            ?: pendingWidgetId
        if (result.resultCode == Activity.RESULT_OK && id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val info = widgetHostManager.getWidgetInfo(id)
            if (info?.configure != null) {
                pendingWidgetId = id
                val cfgIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                    component = info.configure
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                }
                val launched = runCatching {
                    configureWidgetLauncher.launch(cfgIntent)
                    true
                }.getOrDefault(false)
                if (!launched) {
                    pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                    commitAndroidWidget(id, pendingWidgetPage)
                }
            } else {
                pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                commitAndroidWidget(id, pendingWidgetPage)
            }
        } else {
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                widgetHostManager.deleteAppWidgetId(id)
            }
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetHostManager = AndroidWidgetHostManager(this)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        // Android 15+: do not trade frame rate for power while something is actually animating.
        // Nothing is drawn at rest, so this costs nothing there.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.setFrameRatePowerSavingsBalanced(false)
        }

        setContent {
            GlassOSTheme {
                CompositionLocalProvider(LocalAppWidgetHostManager provides widgetHostManager) {
                    LauncherScreen(
                        viewModel = viewModel,
                        homePressEvents = homePressEvents,
                        onRequestDefaultLauncher = ::requestDefaultHomeRole,
                        onPickCustomWallpaper = ::launchCustomWallpaperPicker,
                        onRequestAddAndroidWidget = ::launchAndroidWidgetPicker
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        widgetHostManager.startListening()
    }

    override fun onStop() {
        super.onStop()
        widgetHostManager.stopListening()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePressEvents.tryEmit(Unit)
        }
    }

    private fun launchCustomWallpaperPicker() {
        runCatching {
            pickWallpaperLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    private fun launchAndroidWidgetPicker(targetPageIndex: Int) {
        viewModel.setWidgetGalleryOpen(false)
        pendingWidgetPage = targetPageIndex
        val newId = widgetHostManager.allocateAppWidgetId()
        pendingWidgetId = newId
        runCatching {
            pickWidgetLauncher.launch(widgetHostManager.buildPickIntent(newId))
        }.onFailure {
            widgetHostManager.deleteAppWidgetId(newId)
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        }
    }

    private fun commitAndroidWidget(appWidgetId: Int, pageIndex: Int) {
        val info = widgetHostManager.getWidgetInfo(appWidgetId)
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val minWidthDp = (info?.minWidth ?: 0) / density
        val size = if (info != null && minWidthDp in 1f..165f) WidgetSize.SMALL_2X2 else WidgetSize.MEDIUM_4X2
        viewModel.addAndroidWidget(appWidgetId, size, pageIndex)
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
