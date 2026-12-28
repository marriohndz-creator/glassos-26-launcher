package com.glassos.launcher.ui.sheets

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconSpec
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.InstalledIconPack
import com.glassos.launcher.ui.spotlight.AppTile
import com.glassos.launcher.ui.spotlight.KeyboardMakesRoom
import com.glassos.launcher.ui.theme.DarkGlassInk
import com.glassos.launcher.ui.theme.GlassPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Signs = listOf(
    "💬", "📞", "📷", "🎵", "🎬", "🎮", "📚", "📝", "📅", "⏰", "🛒", "💳", "🏦", "🚗", "✈️", "🗺️",
    "🏠", "💼", "❤️", "⭐", "🔥", "🌙", "☀️", "🍔", "⚽", "💪", "🐶", "🔒", "🎨", "🧠", "📈", "🩺"
)

/** Another icon and another name for one app. It changes everywhere in the launcher as it is chosen. */
@Composable
fun AppLookOverlay(
    app: AppInfo?,
    packs: List<InstalledIconPack>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onIcon: (String?) -> Unit,
    onPickPhoto: () -> Unit
) {
    val last = remember { arrayOfNulls<AppInfo>(1) }
    if (app != null) last[0] = app
    val shown = last[0] ?: return
    KeyboardMakesRoom(app != null)
    BottomSheet(visible = app != null, maxHeight = 560.dp, dim = 0.12f, onDismiss = onDismiss) {
        var name by remember(shown.key) { mutableStateOf(shown.label) }
        // null = made here; otherwise an icon pack
        var pack by remember(shown.key) { mutableStateOf<String?>(null) }
        var color by remember(shown.key) { mutableStateOf(IconSpec.colorOf(shown.icon) ?: WidgetTints.first()) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SheetTitle("Ícono y nombre", onDismiss)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AppTile(shown, 62.dp, iconCache, iconStyle, tintColor, glassIntensity)
                Box(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(DarkGlassInk.copy(alpha = 0.09f)).padding(horizontal = 14.dp, vertical = 13.dp)) {
                    if (name.isEmpty()) Text(shown.originalLabel, color = DarkGlassInk.copy(alpha = 0.45f), fontSize = 16.sp)
                    BasicTextField(
                        value = name,
                        onValueChange = {
                            name = it.take(30)
                            onRename(name)
                        },
                        singleLine = true, cursorBrush = SolidColor(GlassPalette.AccentBlue),
                        textStyle = TextStyle(color = DarkGlassInk, fontSize = 16.sp), modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Original", chosen = shown.icon == null) {
                    onIcon(null)
                    name = shown.originalLabel
                    onRename("")
                }
                Chip("Foto", chosen = IconSpec.isPhoto(shown.icon), onClick = onPickPhoto)
                Chip("Crear", chosen = pack == null && shown.icon != null && !IconSpec.isPhoto(shown.icon)) { pack = null }
                packs.forEach { p -> Chip(p.label, chosen = pack == p.packageName) { pack = p.packageName } }
            }
            val from = pack
            if (from == null) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WidgetTints.forEach { c ->
                        Box(
                            Modifier.size(32.dp).background(Color(c), CircleShape)
                                .border(if (color == c) 3.dp else 1.dp, if (color == c) DarkGlassInk else Color.White.copy(alpha = 0.8f), CircleShape)
                                .clickable {
                                    color = c
                                    IconSpec.signOf(shown.icon)?.let { onIcon(IconSpec.made(c, it)) }
                                }
                        )
                    }
                }
                IconGrid(Signs.map { IconSpec.made(color, it) }, shown.icon, iconCache, onIcon)
            } else {
                val names by produceState<List<String>?>(null, from) {
                    value = withContext(Dispatchers.IO) { iconCache.iconPackManager.allIcons(from) }
                }
                var search by remember(from) { mutableStateOf("") }
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(DarkGlassInk.copy(alpha = 0.09f)).padding(horizontal = 14.dp, vertical = 11.dp)) {
                    if (search.isEmpty()) Text("Buscar en este paquete", color = DarkGlassInk.copy(alpha = 0.5f), fontSize = 14.5.sp)
                    BasicTextField(
                        value = search, onValueChange = { search = it.take(40) }, singleLine = true, cursorBrush = SolidColor(GlassPalette.AccentBlue),
                        textStyle = TextStyle(color = DarkGlassInk, fontSize = 14.5.sp), modifier = Modifier.fillMaxWidth()
                    )
                }
                val found = remember(names, search) {
                    val asked = search.trim().lowercase().replace(' ', '_')
                    names.orEmpty().filter { asked in it.lowercase() }.map { IconSpec.fromPack(from, it) }
                }
                IconGrid(found, shown.icon, iconCache, onIcon)
            }
        }
    }
}

@Composable
private fun IconGrid(specs: List<String>, chosen: String?, iconCache: IconCache, onIcon: (String?) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(54.dp), modifier = Modifier.fillMaxWidth().height(230.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(specs, key = { it }) { spec ->
            val picture by produceState<ImageBitmap?>(iconCache.ownIfReady(spec), spec) { if (value == null) value = iconCache.loadOwn(spec) }
            Box(
                Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (chosen == spec) GlassPalette.AccentBlue.copy(alpha = 0.3f) else Color.Transparent)
                    .clickable { onIcon(spec) }.padding(4.dp),
                contentAlignment = Alignment.Center
            ) { picture?.let { Image(it, null, Modifier.fillMaxSize()) } }
        }
    }
}
