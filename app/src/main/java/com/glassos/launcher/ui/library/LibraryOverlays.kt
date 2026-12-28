package com.glassos.launcher.ui.library

import android.graphics.Rect
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.system.UnusedApp
import com.glassos.launcher.system.UnusedReport
import com.glassos.launcher.ui.components.IosAppIcon
import com.glassos.launcher.ui.spotlight.AppTile
import com.glassos.launcher.ui.spotlight.KeyboardMakesRoom
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.LocalGlassInk
import com.glassos.launcher.ui.theme.liquidPress
import com.glassos.launcher.viewmodel.CategoryEdit
import kotlinx.coroutines.delay

private val DangerRed = Color(0xFFC8141C)

/** A pane of clear-edged glass over everything, like the one Spotlight grows into. */
@Composable
private fun Pane(modifier: Modifier, radius: Int, content: @Composable BoxScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    LiquidGlassSurface(
        modifier = modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = {}),
        shape = RoundedCornerShape(radius.dp),
        intensity = 0.85f,
        lightBackdrop = !dark,
        darkBackdrop = dark,
        elevation = 22.dp,
        body = { 1f }
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalGlassInk provides if (dark) Color.White else com.glassos.launcher.ui.theme.DarkGlassInk
        ) { content() }
    }
}

@Composable
private fun Scrim(onDismiss: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.18f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** Keeps showing the last value while the pane fades away. */
@Composable
private fun <T : Any> Dialog(value: T?, onDismiss: () -> Unit, content: @Composable ColumnScope.(T) -> Unit) {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    AnimatedVisibility(
        visible = value != null,
        enter = fadeIn(IosMotion.snappy()) + scaleIn(IosMotion.standard(), initialScale = 0.92f),
        exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.96f)
    ) {
        @Suppress("UNCHECKED_CAST")
        val shown = last[0] as? T ?: return@AnimatedVisibility
        Scrim(onDismiss) {
            Pane(Modifier.imePadding().padding(horizontal = 24.dp).widthIn(max = 420.dp).fillMaxWidth(), 32) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) { content(shown) }
            }
        }
    }
}

@Composable
private fun DialogTitle(title: String, note: String?) {
    val ink = LocalGlassInk.current
    Column {
        Text(title, color = ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (note != null) Text(note, color = ink.copy(alpha = 0.72f), fontSize = 13.5.sp, lineHeight = 18.sp)
    }
}

/** Where should this app live? */
@Composable
fun CategoryPickerOverlay(
    app: AppInfo?,
    groups: List<LibraryGroup>,
    onDismiss: () -> Unit,
    onPick: (LibraryGroup) -> Unit,
    onCreate: () -> Unit
) = Dialog(app, onDismiss) { moving ->
    val ink = LocalGlassInk.current
    DialogTitle("Mover ${moving.label}", "Elige su categoría en la biblioteca")
    Column(
        modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(20.dp)).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PickRow("Nueva categoría", null, Icons.Rounded.Add, onCreate)
        groups.forEach { group ->
            val here = group.apps.any { it.key == moving.key }
            PickRow(group.title, group.apps.size.toString(), if (here) Icons.Rounded.Check else null) {
                if (here) onDismiss() else onPick(group)
            }
        }
    }
    Text(
        "Cancelar", color = ink.copy(alpha = 0.75f), fontSize = 15.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(CircleShape).clickable(onClick = onDismiss).padding(vertical = 10.dp)
    )
}

@Composable
private fun PickRow(label: String, count: String?, icon: ImageVector?, onClick: () -> Unit) {
    val ink = LocalGlassInk.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ink.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        if (icon != null) Icon(icon, null, tint = GlassPalette.AccentBlue, modifier = Modifier.size(21.dp))
        else if (count != null) Text(count, color = ink.copy(alpha = 0.6f), fontSize = 14.sp)
    }
}

/** Names a category, new or not. */
@Composable
fun CategoryEditorOverlay(
    edit: CategoryEdit?,
    currentName: String,
    isOwn: Boolean,
    isRenamed: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: () -> Unit
) {
    KeyboardMakesRoom(edit != null)
    Dialog(edit, onDismiss) { editing ->
        val ink = LocalGlassInk.current
        val fresh = editing.id == null
        var name by remember(editing) {
            val start = if (fresh) "" else currentName
            mutableStateOf(TextFieldValue(start, TextRange(start.length)))
        }
        val focus = remember { FocusRequester() }
        LaunchedEffect(editing) {
            delay(180)
            runCatching { focus.requestFocus() }
        }
        val canSave = name.text.isNotBlank()
        DialogTitle(if (fresh) "Nueva categoría" else "Cambiar nombre", null)
        Box(
            modifier = Modifier.fillMaxWidth().background(ink.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (name.text.isEmpty()) Text("Por ejemplo, Trabajo", color = ink.copy(alpha = 0.55f), fontSize = 16.sp)
            BasicTextField(
                value = name,
                onValueChange = { if (it.text.length <= 24) name = it },
                singleLine = true,
                cursorBrush = SolidColor(GlassPalette.AccentBlue),
                textStyle = TextStyle(color = ink, fontSize = 16.sp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSave) onSave(name.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Nombre de la categoría" }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isOwn) TextAction("Eliminar", if (ink == Color.White) Color(0xFFFF8A80) else DangerRed, onDelete)
            else if (isRenamed) TextAction("Nombre original", ink.copy(alpha = 0.78f)) { onSave("") }
            Spacer(Modifier.weight(1f))
            TextAction("Cancelar", ink.copy(alpha = 0.78f), onDismiss)
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(GlassPalette.AccentBlue.copy(alpha = if (canSave) 1f else 0.4f))
                    .clickable(enabled = canSave) { onSave(name.text) }
                    .padding(horizontal = 18.dp, vertical = 11.dp)
            ) { Text(if (fresh) "Crear" else "Guardar", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
        if (isOwn) Text(
            "Al eliminarla, sus apps vuelven a su categoría original.",
            color = ink.copy(alpha = 0.70f), fontSize = 12.5.sp
        )
    }
}

@Composable
private fun TextAction(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp)
    )
}

// ---------------- Whole-screen panes ----------------

@Composable
private fun Sheet(
    visible: Boolean, title: String, note: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(IosMotion.snappy()) + slideInVertically(IosMotion.standard()) { it / 5 },
        exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 8 }
    ) {
        Scrim(onDismiss) {
            Pane(
                Modifier.statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)
                    .widthIn(max = 560.dp).fillMaxSize(), 34
            ) {
                val ink = LocalGlassInk.current
                Column(modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 12.dp)) {
                    Row(modifier = Modifier.padding(start = 10.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, color = ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text(note, color = ink.copy(alpha = 0.74f), fontSize = 13.5.sp, lineHeight = 18.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier.size(42.dp).liquidPress(onClick = onDismiss)
                                .background(Color.White.copy(alpha = if (ink == Color.White) 0.14f else 0.55f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.Close, "Cerrar", tint = ink, modifier = Modifier.size(20.dp)) }
                    }
                    Spacer(Modifier.height(14.dp))
                    content()
                }
            }
        }
    }
}

/** The apps that only show here. The phone's lock was asked for before opening it. */
@Composable
fun HiddenAppsOverlay(
    visible: Boolean,
    apps: List<AppInfo>,
    hasLock: Boolean,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    enableHaptics: Boolean,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit
) = Sheet(
    visible, "Apps ocultas",
    if (hasLock) "Mantén presionada una para volver a mostrarla."
    else "Tu teléfono no tiene bloqueo de pantalla: ponle uno para que nadie más pueda abrir esta lista.",
    onDismiss
) {
    val ink = LocalGlassInk.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.weight(1f)
    ) {
        items(apps, key = { it.key }) { app ->
            Box(contentAlignment = Alignment.TopCenter) {
                IosAppIcon(
                    app = app, iconCache = iconCache, iconStyle = iconStyle, tintColor = tintColor,
                    glassIntensity = glassIntensity, iconSize = 58.dp, showLabel = true, labelColor = ink,
                    enableHaptics = enableHaptics,
                    onClick = { onLaunchApp(app, it) }, onLongClick = { onLongPressApp(app, it) }
                )
            }
        }
    }
    Text(
        "Solo se esconden aquí, en el launcher. En los ajustes del teléfono y en sus notificaciones se siguen viendo.",
        color = ink.copy(alpha = 0.72f), fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 10.dp)
    )
}

/** What takes up room and is never opened. */
@Composable
fun UnusedAppsOverlay(
    visible: Boolean,
    report: UnusedReport,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onDismiss: () -> Unit,
    onGrant: () -> Unit,
    onUninstall: (List<AppInfo>) -> Unit
) = Sheet(visible, "Casi no las usas", "Más de 30 días sin abrirlas", onDismiss) {
    val ink = LocalGlassInk.current
    var picked by remember { mutableStateOf(emptySet<String>()) }
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val chosen = report.apps.filter { it.app.packageName in picked }

    when {
        !report.read -> Message("Revisando tus apps…", null, null) {}
        !report.granted -> Message(
            "Falta un permiso",
            "Para saber cuáles no abres, Android pide que actives el acceso de uso de GlassOS. " +
                "Se revisa solo en tu teléfono y no se envía a ningún lado.",
            "Dar permiso", onGrant
        )
        report.apps.isEmpty() -> Message("Todo en orden", "No hay apps instaladas por ti que lleves más de 30 días sin abrir.", null) {}
        else -> {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .background(Color.White.copy(alpha = if (ink == Color.White) 0.09f else 0.46f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(size(report.bytes), color = ink, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "puedes liberar", color = ink.copy(alpha = 0.74f), fontSize = 14.5.sp,
                        modifier = Modifier.padding(start = 10.dp, bottom = 5.dp)
                    )
                }
                Spacer(Modifier.height(9.dp))
                val share = if (report.bytes > 0) chosen.sumOf { it.bytes }.toFloat() / report.bytes else 0f
                val filled = animateFloatAsState(share, IosMotion.standard(), label = "freed")
                Box(
                    Modifier.fillMaxWidth().height(11.dp).drawBehind {
                        val round = CornerRadius(size.height / 2f)
                        drawRoundRect(ink.copy(alpha = 0.12f), cornerRadius = round)
                        val w = size.width * filled.value.coerceIn(0f, 1f)
                        if (w > 1f) drawRoundRect(GlassPalette.AccentBlue, size = Size(w, size.height), cornerRadius = round)
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(report.apps, key = { it.app.packageName }) { item ->
                    val on = item.app.packageName in picked
                    UnusedRow(item, on, size(item.bytes), {
                        AppTile(item.app, 48.dp, iconCache, iconStyle, tintColor, glassIntensity)
                    }) {
                        picked = if (on) picked - item.app.packageName else picked + item.app.packageName
                    }
                }
            }
            val ready = chosen.isNotEmpty()
            Box(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(54.dp).clip(CircleShape)
                    .background(if (ready) DangerRed else ink.copy(alpha = 0.12f))
                    .clickable(enabled = ready) { onUninstall(chosen.map { it.app }) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (ready) "Desinstalar ${chosen.size} · liberar ${size(chosen.sumOf { it.bytes })}" else "Elige cuáles quitar",
                    color = if (ready) Color.White else ink.copy(alpha = 0.70f), fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                "También se borra lo que guardaste en ellas. Android te pedirá confirmar cada una.",
                color = ink.copy(alpha = 0.72f), fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 8.dp, end = 8.dp)
            )
        }
    }
}

@Composable
private fun UnusedRow(item: UnusedApp, on: Boolean, size: String, icon: @Composable () -> Unit, onToggle: () -> Unit) {
    val ink = LocalGlassInk.current
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .toggleable(on, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.app.label, color = ink, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val since = item.days?.let { if (it >= 365) "Más de un año" else "$it días" } ?: "Sin uso registrado"
            Text(
                if (item.bytes > 0) "$since · $size" else since,
                color = ink.copy(alpha = 0.72f), fontSize = 13.5.sp
            )
        }
        val fill by animateColorAsState(if (on) GlassPalette.AccentBlue else Color.Transparent, tween(140), label = "tick")
        Box(
            Modifier.size(26.dp).background(fill, CircleShape)
                .border(1.8.dp, if (on) GlassPalette.AccentBlue else ink.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) { if (on) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(17.dp)) }
    }
}

@Composable
private fun ColumnScope.Message(title: String, text: String?, action: String?, onClick: () -> Unit) {
    val ink = LocalGlassInk.current
    Column(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (text != null) Text(
            text, color = ink.copy(alpha = 0.76f), fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp)
        )
        if (action != null) Box(
            Modifier.padding(top = 20.dp).clip(CircleShape).background(GlassPalette.AccentBlue)
                .clickable(onClick = onClick).padding(horizontal = 26.dp, vertical = 14.dp)
        ) { Text(action, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}
