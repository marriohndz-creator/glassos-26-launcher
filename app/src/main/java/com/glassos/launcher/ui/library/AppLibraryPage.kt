package com.glassos.launcher.ui.library

import android.graphics.Rect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.glassos.launcher.ui.components.IosAppIcon
import com.glassos.launcher.ui.components.IosIconTile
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
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onExpandCategory: (AppCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var listMode by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        // Liquid Glass App Library Search Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clickable { listMode = true },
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
                            modifier = Modifier.fillMaxWidth()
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
                // Iconic 2-column iOS Category Pods Grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(categorizedApps, key = { it.first.name }) { (category, apps) ->
                        CategoryPod(
                            category = category,
                            apps = apps,
                            iconCache = iconCache,
                            iconStyle = iconStyle,
                            tintColor = tintColor,
                            glassIntensity = glassIntensity,
                            onLaunchApp = onLaunchApp,
                            onExpandCategory = { onExpandCategory(category) }
                        )
                    }
                }
            } else {
                // Alphabetical A-Z Filterable List with Quick Index Bar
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
    category: AppCategory,
    apps: List<AppInfo>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onExpandCategory: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = RoundedCornerShape(30.dp),
            intensity = (glassIntensity + 0.12f).coerceAtMost(1f),
            elevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PodIconSlot(apps.getOrNull(0), iconCache, iconStyle, tintColor, glassIntensity, onLaunchApp, Modifier.weight(1f))
                    PodIconSlot(apps.getOrNull(1), iconCache, iconStyle, tintColor, glassIntensity, onLaunchApp, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PodIconSlot(apps.getOrNull(2), iconCache, iconStyle, tintColor, glassIntensity, onLaunchApp, Modifier.weight(1f))

                    // 4th quadrant: single app if total <= 4, otherwise 2x2 mini cluster to expand category!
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
                                        onClick = onExpandCategory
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
            text = category.displayName,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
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
    Box(
        modifier = modifier.fillMaxHeight(),
        contentAlignment = Alignment.Center
    ) {
        if (app != null) {
            val bmp = rememberAppIconBitmap(app, iconCache)
            IosIconTile(
                bitmap = bmp,
                fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
                iconStyle = iconStyle,
                tintColor = tintColor,
                glassIntensity = glassIntensity,
                size = 56.dp,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onLaunchApp(app, null) }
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
    if (app != null) {
        val bmp = rememberAppIconBitmap(app, iconCache)
        IosIconTile(
            bitmap = bmp,
            fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "",
            iconStyle = iconStyle,
            tintColor = tintColor,
            glassIntensity = glassIntensity,
            size = 24.dp
        )
    } else {
        Spacer(modifier = Modifier.size(24.dp))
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
    onLongPressApp: (AppInfo) -> Unit
) {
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

    // Compute flat index of each letter section for instant scrub jumping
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
                        val bmp = rememberAppIconBitmap(app, iconCache)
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
                                size = 40.dp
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

        // Quick A-Z index bar on right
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
 * Expanded category overlay when tapping the 2x2 mini-cluster inside an App Library pod.
 */
@Composable
fun ExpandedCategoryOverlay(
    category: AppCategory?,
    apps: List<AppInfo>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo) -> Unit
) {
    AnimatedVisibility(
        visible = category != null,
        enter = fadeIn(IosMotion.snappy()) + scaleIn(initialScale = 0.80f, animationSpec = IosMotion.fluid()),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.85f, animationSpec = tween(150))
    ) {
        if (category != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = category.displayName,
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
                        intensity = (glassIntensity + 0.22f).coerceAtMost(1f),
                        darkBackdrop = true,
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
                                    onLongClick = { onLongPressApp(app) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
