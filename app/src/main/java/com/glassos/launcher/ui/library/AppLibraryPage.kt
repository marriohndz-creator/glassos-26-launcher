package com.glassos.launcher.ui.library

import com.glassos.launcher.ui.components.RegisterIconPlace
import com.glassos.launcher.ui.components.CoordinatesHolder
import android.graphics.Rect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppCategory
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.ui.components.IosAppIcon
import com.glassos.launcher.ui.components.IosIconTile
import com.glassos.launcher.ui.components.IosOriginPopContainer
import com.glassos.launcher.ui.components.LocalIconPackPackage
import com.glassos.launcher.ui.components.rememberAppIconBitmap
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.launch

/**
 * Authentic iOS 26 App Library (rightmost Home page):
 * 2-column auto-categorized Liquid Glass pods + instant A-Z searchable list.
 */
@Composable
fun AppLibraryPage(
    categorizedApps: List<Pair<AppCategory, List<AppInfo>>>,
    allApps: List<AppInfo>,
    suggestedApps: List<AppInfo>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit,
    onExpandCategory: (AppCategory, Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    val recentlyAdded = remember(allApps) { allApps.sortedByDescending { it.installedAt }.take(4) }
    var listMode by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clickable {
                        listMode = true
                        runCatching {
                            focusRequester.requestFocus()
                            keyboard?.show()
                        }
                    },
                shape = RoundedCornerShape(22.dp),
                intensity = (glassIntensity + 0.16f).coerceAtMost(1f),
                darkBackdrop = listMode
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Biblioteca de apps",
                                color = Color.White.copy(alpha = 0.70f),
                                fontSize = 15.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                listMode = true
                            },
                            singleLine = true,
                            cursorBrush = SolidColor(GlassPalette.AccentCyan),
                            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Limpiar",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }

            if (listMode) {
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Cancelar",
                    color = GlassPalette.AccentCyan,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable {
                            searchQuery = ""
                            listMode = false
                            focusManager.clearFocus()
                            keyboard?.hide()
                        }
                        .padding(vertical = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        AnimatedContent(
            targetState = listMode,
            transitionSpec = {
                fadeIn(IosMotion.snappy()) togetherWith fadeOut(tween(130))
            },
            label = "appLibraryMode",
            modifier = Modifier.weight(1f)
        ) { isAlphabetical ->
            if (!isAlphabetical) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (suggestedApps.size >= 2) {
                        item(key = "suggested") {
                            CategoryPod(
                                "Sugerencias", suggestedApps, iconCache, iconStyle, tintColor, glassIntensity,
                                onLaunchApp = onLaunchApp, onExpandCategory = {}
                            )
                        }
                        item(key = "recent") {
                            CategoryPod(
                                "Recientes", recentlyAdded, iconCache, iconStyle, tintColor, glassIntensity,
                                onLaunchApp = onLaunchApp, onExpandCategory = {}
                            )
                        }
                    }
                    items(categorizedApps, key = { it.first.name }) { (category, apps) ->
                        CategoryPod(
                            title = category.displayName,
                            apps = apps,
                            iconCache = iconCache,
                            iconStyle = iconStyle,
                            tintColor = tintColor,
                            glassIntensity = glassIntensity,
                            onLaunchApp = onLaunchApp,
                            onExpandCategory = { rect -> onExpandCategory(category, rect) }
                        )
                    }
                }
            } else {
                AlphabeticalAppList(
                    allApps = allApps,
                    query = searchQuery,
                    iconCache = iconCache,
                    iconStyle = iconStyle,
                    tintColor = tintColor,
                    glassIntensity = glassIntensity,
                    onLaunchApp = onLaunchApp,
                    onLongPressApp = onLongPressApp
                )
            }
        }
    }
}

@Composable
private fun CategoryPod(
    title: String,
    apps: List<AppInfo>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onExpandCategory: (Rect?) -> Unit
) {
    var podBounds by remember { mutableStateOf<Rect?>(null) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    podBounds = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                },
            shape = RoundedCornerShape(28.dp),
            intensity = glassIntensity
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PodIconSlot(apps.getOrNull(0), iconCache, iconStyle, tintColor, glassIntensity, onLaunchApp, Modifier.weight(1f))
                    PodIconSlot(apps.getOrNull(1), iconCache, iconStyle, tintColor, glassIntensity, onLaunchApp, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PodIconSlot(apps.getOrNull(2), iconCache, iconStyle, tintColor, glassIntensity, onLaunchApp, Modifier.weight(1f))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (apps.size <= 4) {
                            apps.getOrNull(3)?.let { fourth ->
                                PodIconSlot(fourth, iconCache, iconStyle, tintColor, glassIntensity, onLaunchApp, Modifier.fillMaxSize())
                            }
                        } else {
                            val overflow = apps.drop(3).take(4)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { onExpandCategory(podBounds) }
                                    )
                                    .padding(2.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    MiniClusterIcon(overflow.getOrNull(0), iconCache, iconStyle, tintColor, glassIntensity)
                                    MiniClusterIcon(overflow.getOrNull(1), iconCache, iconStyle, tintColor, glassIntensity)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    MiniClusterIcon(overflow.getOrNull(2), iconCache, iconStyle, tintColor, glassIntensity)
                                    MiniClusterIcon(overflow.getOrNull(3), iconCache, iconStyle, tintColor, glassIntensity)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = Color.Black.copy(alpha = 0.60f),
                    offset = androidx.compose.ui.geometry.Offset(0f, 1.5f),
                    blurRadius = 8f
                )
            )
        )
    }
}

@Composable
private fun PodIconSlot(
    app: AppInfo?,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    val showLiveIcons = LocalIconPackPackage.current == null
    val placed = remember { CoordinatesHolder() }
    if (app != null) RegisterIconPlace(app.key, placed)

    Box(
        modifier = modifier.fillMaxHeight(),
        contentAlignment = Alignment.Center
    ) {
        if (app != null) {
            val liveType = if (showLiveIcons) Ios26IconPack.liveIconTypeFor(app) else null
            val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null
            IosIconTile(
                bitmap = bmp,
                fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
                iconStyle = iconStyle,
                tintColor = tintColor,
                glassIntensity = glassIntensity,
                size = 62.dp,
                liveIconType = liveType,
                modifier = Modifier
                    .onGloballyPositioned { placed.coordinates = it }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onLaunchApp(app, placed.rootRect()) }
                    )
            )
        }
    }
}

@Composable
private fun MiniClusterIcon(
    app: AppInfo?,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float
) {
    val showLiveIcons = LocalIconPackPackage.current == null
    if (app != null) {
        val liveType = if (showLiveIcons) Ios26IconPack.liveIconTypeFor(app) else null
        val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null
        IosIconTile(
            bitmap = bmp,
            fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "",
            iconStyle = iconStyle,
            tintColor = tintColor,
            glassIntensity = glassIntensity,
            size = 27.dp,
            liveIconType = liveType
        )
    } else {
        Spacer(modifier = Modifier.size(27.dp))
    }
}

@Composable
private fun AlphabeticalAppList(
    allApps: List<AppInfo>,
    query: String,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    val showLiveIcons = LocalIconPackPackage.current == null
    val filtered = remember(allApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allApps
        else allApps.filter { it.label.lowercase().contains(q) }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { app ->
            val first = app.label.firstOrNull()?.uppercaseChar() ?: '#'
            if (first in 'A'..'Z') first.toString() else "#"
        }.toSortedMap()
    }
    val letters = remember(grouped) { grouped.keys.toList() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val sectionIndices = remember(grouped) {
        val map = mutableMapOf<String, Int>()
        var idx = 0
        grouped.forEach { (letter, apps) ->
            map[letter] = idx
            idx += 1 + apps.size
        }
        map
    }

    Row(modifier = Modifier.fillMaxSize()) {
        LiquidGlassSurface(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            shape = RoundedCornerShape(26.dp),
            intensity = (glassIntensity + 0.16f).coerceAtMost(1f),
            darkBackdrop = true
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                grouped.forEach { (letter, apps) ->
                    item(key = "hdr_$letter") {
                        Text(
                            text = letter,
                            color = GlassPalette.AccentCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 18.dp, top = 10.dp, bottom = 4.dp)
                        )
                    }
                    items(apps, key = { it.key }) { app ->
                        val liveType = if (showLiveIcons) Ios26IconPack.liveIconTypeFor(app) else null
                        val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLaunchApp(app, null) }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IosIconTile(
                                bitmap = bmp,
                                fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
                                iconStyle = iconStyle,
                                tintColor = tintColor,
                                glassIntensity = glassIntensity,
                                size = 40.dp,
                                liveIconType = liveType
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = app.label,
                                color = Color.White,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(
                            thickness = 0.4.dp,
                            color = Color.White.copy(alpha = 0.09f),
                            modifier = Modifier.padding(start = 70.dp)
                        )
                    }
                }
            }
        }

        if (letters.size > 3) {
            Column(
                modifier = Modifier
                    .width(22.dp)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                letters.forEach { letter ->
                    Text(
                        text = letter,
                        color = GlassPalette.AccentCyan.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                val target = sectionIndices[letter] ?: return@clickable
                                scope.launch { listState.animateScrollToItem(target) }
                            }
                        )
                    )
                }
            }
        }
    }
}

/**
 * Origin-morphing expanded category overlay:
 * pops straight out of the tapped App Library pod and springs right back into it when dismissed.
 */
@Composable
fun ExpandedCategoryOverlay(
    category: AppCategory?,
    sourceBounds: Rect?,
    apps: List<AppInfo>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onProgressChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    IosOriginPopContainer(
        target = category,
        sourceBounds = sourceBounds,
        scrimMaxAlpha = 0.14f,
        onProgressChanged = onProgressChanged,
        onDismiss = onDismiss
    ) { activeCategory ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = activeCategory.displayName,
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 440.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(36.dp),
                intensity = 1f,
                elevation = 20.dp
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(apps, key = { it.key }) { app ->
                        val badge = if (enableBadges) badgesByPackage[app.packageName] ?: 0 else 0
                        IosAppIcon(
                            app = app,
                            iconCache = iconCache,
                            iconStyle = iconStyle,
                            tintColor = tintColor,
                            glassIntensity = glassIntensity,
                            iconSize = 54.dp,
                            showLabel = true,
                            badgeCount = badge,
                            enableHaptics = enableHaptics,
                            onClick = { rect ->
                                onLaunchApp(app, rect)
                                onDismiss()
                            },
                            onLongClick = { rect -> onLongPressApp(app, rect) }
                        )
                    }
                }
            }
        }
    }
}
