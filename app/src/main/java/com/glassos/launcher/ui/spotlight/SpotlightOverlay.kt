package com.glassos.launcher.ui.spotlight

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.ui.components.IosAppIcon
import com.glassos.launcher.ui.components.IosIconTile
import com.glassos.launcher.ui.components.LocalIconPackPackage
import com.glassos.launcher.ui.components.rememberAppIconBitmap
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpotlightOverlay(
    visible: Boolean,
    query: String,
    mathResult: String?,
    filteredApps: List<AppInfo>,
    recentSearches: List<String>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onQueryChange: (String) -> Unit,
    onRecordSearch: (String) -> Unit,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(IosMotion.snappy()) +
            scaleIn(initialScale = 0.90f, animationSpec = IosMotion.fluid()) +
            slideInVertically(initialOffsetY = { -it / 10 }, animationSpec = IosMotion.fluid()),
        exit = fadeOut(tween(160)) +
            scaleOut(targetScale = 0.92f, animationSpec = tween(160)) +
            slideOutVertically(targetOffsetY = { -it / 12 }, animationSpec = tween(160))
    ) {
        LaunchedEffect(Unit) {
            runCatching {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x520A0F1A))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        keyboard?.hide()
                        onDismiss()
                    }
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Spotlight High-Key Liquid Glass Search Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassSurface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        intensity = (glassIntensity + 0.16f).coerceAtMost(1f),
                        darkBackdrop = false,
                        elevation = 10.dp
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
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = "Buscar apps, cálculos o web…",
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 15.5.sp,
                                        maxLines = 1
                                    )
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = onQueryChange,
                                    singleLine = true,
                                    cursorBrush = SolidColor(GlassPalette.AccentCyan),
                                    textStyle = TextStyle(
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Normal
                                    ),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            if (filteredApps.isNotEmpty() && query.isNotBlank()) {
                                                onRecordSearch(query)
                                                keyboard?.hide()
                                                onLaunchApp(filteredApps.first(), null)
                                            } else if (query.isNotBlank()) {
                                                onRecordSearch(query)
                                                keyboard?.hide()
                                                openExternalUrl(
                                                    context,
                                                    "https://www.google.com/search?q=${Uri.encode(query)}"
                                                )
                                                onDismiss()
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                )
                            }
                            if (query.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .background(Color.White.copy(alpha = 0.22f), CircleShape)
                                        .clickable { onQueryChange("") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Limpiar",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Cancelar",
                        color = GlassPalette.AccentCyan,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    keyboard?.hide()
                                    onDismiss()
                                }
                            )
                            .padding(vertical = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Scrollable Results Area
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Instant Calculator Result Card
                    if (mathResult != null) {
                        LiquidGlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Cálculo", mathResult))
                                    Toast.makeText(context, "Copiado: $mathResult", Toast.LENGTH_SHORT).show()
                                },
                            shape = RoundedCornerShape(24.dp),
                            intensity = (glassIntensity + 0.22f).coerceAtMost(1f),
                            darkBackdrop = true
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(Color(0x44FF9F0A), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Calculate,
                                            contentDescription = null,
                                            tint = Color(0xFFFF9F0A),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = query.trim(),
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "= $mathResult",
                                            color = Color.White,
                                            fontSize = 26.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copiar",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // 2. Siri Suggestions (when query is blank) OR Matching Apps
                    if (query.isBlank()) {
                        LiquidGlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            intensity = (glassIntensity + 0.16f).coerceAtMost(1f),
                            darkBackdrop = true
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = "SUGERENCIAS",
                                    color = Color.White.copy(alpha = 0.60f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.9.sp
                                )

                                filteredApps.chunked(4).forEach { rowApps ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        for (i in 0 until 4) {
                                            val app = rowApps.getOrNull(i)
                                            if (app != null) {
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
                                                        keyboard?.hide()
                                                        onLaunchApp(app, rect)
                                                    },
                                                    onLongClick = { rect -> onLongPressApp(app, rect) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            } else {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (recentSearches.isNotEmpty()) {
                            LiquidGlassSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                intensity = glassIntensity + 0.12f,
                                darkBackdrop = true
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "BÚSQUEDAS RECIENTES",
                                        color = Color.White.copy(alpha = 0.60f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.9.sp
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        recentSearches.forEach { term ->
                                            Box(
                                                modifier = Modifier
                                                    .background(Color.White.copy(alpha = 0.14f), CircleShape)
                                                    .clickable { onQueryChange(term) }
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = term,
                                                    color = Color.White.copy(alpha = 0.92f),
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Matching Installed Apps list
                        if (filteredApps.isNotEmpty()) {
                            LiquidGlassSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                intensity = (glassIntensity + 0.18f).coerceAtMost(1f),
                                darkBackdrop = true
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "MEJOR RESULTADO Y APPS",
                                        color = Color.White.copy(alpha = 0.58f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.9.sp,
                                        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp)
                                    )
                                    val showLiveIcons = LocalIconPackPackage.current == null
                                    filteredApps.take(8).forEachIndexed { idx, app ->
                                        val liveType = if (showLiveIcons) Ios26IconPack.liveIconTypeFor(app) else null
                                        val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onRecordSearch(query)
                                                    keyboard?.hide()
                                                    onLaunchApp(app, null)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IosIconTile(
                                                bitmap = bmp,
                                                fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
                                                iconStyle = iconStyle,
                                                tintColor = tintColor,
                                                glassIntensity = glassIntensity,
                                                size = 42.dp,
                                                liveIconType = liveType
                                            )
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = app.label,
                                                    color = Color.White,
                                                    fontSize = 15.5.sp,
                                                    fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = app.category.displayName,
                                                    color = Color.White.copy(alpha = 0.55f),
                                                    fontSize = 12.sp
                                                )
                                            }
                                            if (idx == 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .background(GlassPalette.AccentBlue.copy(alpha = 0.30f), CircleShape)
                                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "Abrir",
                                                        color = GlassPalette.AccentCyan,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                        if (idx < filteredApps.take(8).lastIndex) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = Color.White.copy(alpha = 0.12f),
                                                modifier = Modifier.padding(start = 72.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Quick Web / System Searches
                        LiquidGlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            intensity = (glassIntensity + 0.16f).coerceAtMost(1f),
                            darkBackdrop = true
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                val encoded = Uri.encode(query.trim())
                                SpotlightWebActionRow(
                                    icon = Icons.Rounded.Public,
                                    tint = GlassPalette.AccentCyan,
                                    label = "Buscar «${query.trim()}» en Google"
                                ) {
                                    onRecordSearch(query)
                                    keyboard?.hide()
                                    openExternalUrl(context, "https://www.google.com/search?q=$encoded")
                                    onDismiss()
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
                                SpotlightWebActionRow(
                                    icon = Icons.Rounded.PlayArrow,
                                    tint = Color(0xFFFF453A),
                                    label = "Buscar en YouTube"
                                ) {
                                    onRecordSearch(query)
                                    keyboard?.hide()
                                    openExternalUrl(context, "https://www.youtube.com/results?search_query=$encoded")
                                    onDismiss()
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
                                SpotlightWebActionRow(
                                    icon = Icons.Rounded.Shop,
                                    tint = GlassPalette.BatteryGreen,
                                    label = "Buscar en Google Play"
                                ) {
                                    onRecordSearch(query)
                                    keyboard?.hide()
                                    openExternalUrl(context, "https://play.google.com/store/search?q=$encoded&c=apps")
                                    onDismiss()
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))
                                SpotlightWebActionRow(
                                    icon = Icons.Rounded.Map,
                                    tint = Color(0xFFFF9F0A),
                                    label = "Buscar en Google Maps"
                                ) {
                                    onRecordSearch(query)
                                    keyboard?.hide()
                                    openExternalUrl(context, "https://www.google.com/maps/search/?api=1&query=$encoded")
                                    onDismiss()
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun SpotlightWebActionRow(
    icon: ImageVector,
    tint: Color,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 14.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
