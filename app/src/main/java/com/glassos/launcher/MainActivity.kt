package com.glassos.launcher

import com.glassos.launcher.system.NotificationBadgeStore
import com.glassos.launcher.ui.spotlight.SearchSource
import android.widget.Toast
import android.content.pm.PackageManager
import android.Manifest
import com.glassos.launcher.ui.theme.LocalFullEffects
import com.glassos.launcher.system.HomeReturnTargets
import com.glassos.launcher.system.OwnerCheck
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.viewmodel.LibraryPanel
import android.net.Uri
import android.app.ActivityManager
import android.os.Build
import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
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
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.lifecycleScope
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

    private var iconPhotoFor: String? = null
    private val pickIconLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val app = iconPhotoFor
        iconPhotoFor = null
        if (uri != null && app != null) viewModel.setAppPhoto(app, uri) { ok ->
            if (!ok) Toast.makeText(this, "No se pudo abrir esa foto", Toast.LENGTH_SHORT).show()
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

    // The user has just allowed, or not, that this launcher adds widgets
    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = pendingWidgetId
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            if (result.resultCode == Activity.RESULT_OK) configureAndroidWidget(id) else {
                pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                widgetHostManager.deleteAppWidgetId(id)
            }
        }
    }

    private fun configureAndroidWidget(id: Int) {
        val info = widgetHostManager.getWidgetInfo(id)
        val canWait = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && info != null &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info?.configure != null && !canWait) {
            val launched = runCatching {
                configureWidgetLauncher.launch(
                    Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setComponent(info.configure)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                )
            }.isSuccess
            if (launched) return
        }
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        commitAndroidWidget(id, pendingWidgetPage)
    }

    private val homeReturnTargets = HomeReturnTargets()
    private var wasStopped = false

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

        val fullEffects = getSystemService(ActivityManager::class.java)?.isLowRamDevice != true

        setContent {
            GlassOSTheme {
                CompositionLocalProvider(
                    LocalAppWidgetHostManager provides widgetHostManager,
                    LocalFullEffects provides fullEffects
                ) {
                    LauncherScreen(
                        viewModel = viewModel,
                        homePressEvents = homePressEvents,
                        homeReturnTargets = homeReturnTargets,
                        onRequestDefaultLauncher = ::requestDefaultHomeRole,
                        onPickCustomWallpaper = ::launchCustomWallpaperPicker,
                        onPickIconPhoto = {
                            iconPhotoFor = viewModel.uiState.value.lookAppKey
                            runCatching { pickIconLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        },
                        onToggleSearchSource = ::toggleSearchSource,
                        onRequestAddAndroidWidget = ::addAndroidWidget,
                        hasPhoneLock = { ownerCheck.hasLock },
                        onOpenHiddenApps = {
                            ownerCheck.ask("Apps ocultas") { viewModel.openLibraryPanel(LibraryPanel.HIDDEN) }
                        },
                        onGrantUsageAccess = ::openUsageAccess,
                        onUninstallApps = ::uninstallOneByOne
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        wasStopped = false
        // Back from giving the permission
        if (viewModel.uiState.value.libraryPanel == LibraryPanel.UNUSED) viewModel.refreshUnused(force = true)
    }

    override fun onStart() {
        super.onStart()
        widgetHostManager.startListening()
    }

    override fun onStop() {
        super.onStop()
        wasStopped = true
        // Hidden apps ask for the lock again every time
        if (viewModel.uiState.value.libraryPanel == LibraryPanel.HIDDEN) viewModel.openLibraryPanel(null)
        widgetHostManager.stopListening()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            // Coming back from an app keeps the page it was opened from, so it can land in its icon.
            // Only pressing Home while already on Home goes to the first page.
            if (wasStopped) homeReturnTargets.handle(intent) else homePressEvents.tryEmit(Unit)
        }
    }

    private val pinLauncher: ActivityResultLauncher<Intent> = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { ownerCheck.onPinResult(it.resultCode == Activity.RESULT_OK) }
    private val ownerCheck: OwnerCheck = OwnerCheck(this) { pinLauncher.launch(it) }

    private fun openUsageAccess() {
        val settings = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        // Some phones open the launcher's own switch; the rest, the whole list
        runCatching { startActivity(Intent(settings).setData(Uri.fromParts("package", packageName, null))) }
            .recoverCatching { startActivity(settings) }
            .onFailure { Toast.makeText(this, "Búscalo en Ajustes: Acceso de uso", Toast.LENGTH_LONG).show() }
    }

    // Android confirms every uninstall by itself, so they go one after the other
    private val toUninstall = ArrayDeque<String>()
    private val uninstallLauncher: ActivityResultLauncher<Intent> = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { uninstallNext() }

    private fun uninstallOneByOne(apps: List<AppInfo>) {
        toUninstall.clear()
        toUninstall.addAll(apps.map { it.packageName })
        uninstallNext()
    }

    private fun uninstallNext() {
        val next = toUninstall.removeFirstOrNull() ?: return viewModel.refreshUnused(force = true)
        runCatching {
            uninstallLauncher.launch(
                Intent(Intent.ACTION_DELETE, Uri.fromParts("package", next, null)).putExtra(Intent.EXTRA_RETURN_RESULT, true)
            )
        }
    }

    private var requestedSource: SearchSource? = null
    private val searchPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val source = requestedSource ?: return@registerForActivityResult
        requestedSource = null
        if (granted) {
            setSearchSource(source, true)
        } else if (!shouldShowRequestPermissionRationale(source.permission())) {
            // Refused for good: only the phone's own settings can turn it back on
            Toast.makeText(this, "Activa el permiso de ${source.title.lowercase()} en Permisos", Toast.LENGTH_LONG).show()
            viewModel.openAppInfo(packageName)
        }
    }

    private fun SearchSource.permission() =
        if (this == SearchSource.CALENDAR) Manifest.permission.READ_CALENDAR else Manifest.permission.READ_CONTACTS

    private fun toggleSearchSource(source: SearchSource, enabled: Boolean) {
        when {
            !enabled -> setSearchSource(source, false)
            source == SearchSource.WEB -> setSearchSource(source, true)
            source == SearchSource.MUSIC -> {
                setSearchSource(source, true)
                if (!NotificationBadgeStore.isAccessGranted(this)) {
                    Toast.makeText(this, "Permite a GlassOS leer las notificaciones de tu música", Toast.LENGTH_LONG).show()
                    runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                }
            }
            checkSelfPermission(source.permission()) == PackageManager.PERMISSION_GRANTED -> setSearchSource(source, true)
            else -> {
                requestedSource = source
                searchPermissionLauncher.launch(source.permission())
            }
        }
    }

    private fun setSearchSource(source: SearchSource, enabled: Boolean) {
        when (source) {
            SearchSource.CONTACTS -> viewModel.updateSettings { it.copy(searchContacts = enabled) }
            SearchSource.CALENDAR -> viewModel.updateSettings { it.copy(searchCalendar = enabled) }
            SearchSource.MUSIC -> viewModel.setMusicSearch(enabled)
            SearchSource.WEB -> viewModel.setWebSearch(enabled)
        }
        if (viewModel.uiState.value.isSpotlightOpen) viewModel.loadSearchSources()
    }

    private fun launchCustomWallpaperPicker() {
        runCatching {
            pickWallpaperLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }

    private fun addAndroidWidget(info: AppWidgetProviderInfo, targetPageIndex: Int) {
        viewModel.setWidgetGalleryOpen(false)
        pendingWidgetPage = targetPageIndex
        val id = widgetHostManager.allocateAppWidgetId()
        pendingWidgetId = id
        if (widgetHostManager.bind(id, info)) return configureAndroidWidget(id)
        runCatching { bindWidgetLauncher.launch(widgetHostManager.buildBindIntent(id, info)) }.onFailure {
            widgetHostManager.deleteAppWidgetId(id)
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        }
    }

    private fun commitAndroidWidget(appWidgetId: Int, pageIndex: Int) {
        val (cols, rows) = widgetHostManager.getWidgetInfo(appWidgetId)?.let(widgetHostManager::cellsOf) ?: (2 to 2)
        viewModel.addAndroidWidget(appWidgetId, cols, rows, pageIndex)
    }

    private fun requestDefaultHomeRole() {
        val roleManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(RoleManager::class.java)
        } else null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roleManager != null &&
            roleManager.isRoleAvailable(RoleManager.ROLE_HOME) && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
        ) {
            roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
        } else {
            runCatching {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
        }
    }
}
