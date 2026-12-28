package com.glassos.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Immutable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class InstalledIconPack(
    val packageName: String,
    val label: String
)

/**
 * Discovers and loads third-party Play Store Android Icon Packs (ADW / Nova / Lawnchair / Apex standard)
 * by parsing `appfilter.xml` lazily and caching component-to-drawable maps per pack.
 */
class IconPackManager(private val context: Context) {

    private val componentMaps = ConcurrentHashMap<String, Map<String, String>>()
    private val packResources = ConcurrentHashMap<String, Resources>()

    fun queryInstalledIconPacks(): List<InstalledIconPack> {
        val pm = context.packageManager
        val actions = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.gau.go.launcherex.theme",
            "com.anddoes.launcher.THEME"
        )
        val found = LinkedHashMap<String, InstalledIconPack>()
        for (action in actions) {
            val resolved = runCatching {
                pm.queryIntentActivities(Intent(action), PackageManager.MATCH_DEFAULT_ONLY)
            }.getOrDefault(emptyList())
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || found.containsKey(pkg)) continue
                val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                found[pkg] = InstalledIconPack(packageName = pkg, label = label)
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }

    fun loadIconForApp(packPackage: String, app: AppInfo): Drawable? {
        val res = getPackResources(packPackage) ?: return null
        val map = getOrParseAppFilter(packPackage, res)
        if (map.isEmpty()) return null

        val exactKey = "ComponentInfo{${app.packageName}/${app.activityName}}"
        val drawableName = map[exactKey]
            ?: map.entries.firstOrNull { it.key.startsWith("ComponentInfo{${app.packageName}/") }?.value
            ?: return null

        val resId = res.getIdentifier(drawableName, "drawable", packPackage)
        if (resId == 0) return null
        return runCatching { res.getDrawable(resId, null) }.getOrNull()
    }

    /** Every icon the pack uses for some app, by name. */
    fun allIcons(packPackage: String): List<String> {
        val res = getPackResources(packPackage) ?: return emptyList()
        return getOrParseAppFilter(packPackage, res).values.distinct().sorted()
    }

    fun loadByName(packPackage: String, drawable: String): Drawable? {
        val res = getPackResources(packPackage) ?: return null
        val id = res.getIdentifier(drawable, "drawable", packPackage)
        return if (id == 0) null else runCatching { res.getDrawable(id, null) }.getOrNull()
    }

    private fun getPackResources(packPackage: String): Resources? {
        packResources[packPackage]?.let { return it }
        val res = runCatching { context.packageManager.getResourcesForApplication(packPackage) }.getOrNull()
            ?: return null
        packResources[packPackage] = res
        return res
    }

    private fun getOrParseAppFilter(packPackage: String, res: Resources): Map<String, String> {
        componentMaps[packPackage]?.let { return it }
        val parsed = HashMap<String, String>(512)

        runCatching {
            val xmlId = res.getIdentifier("appfilter", "xml", packPackage)
            if (xmlId != 0) {
                res.getXml(xmlId).use { parser ->
                    parseAppFilterXml(parser, parsed)
                }
            } else {
                res.assets.open("appfilter.xml").use { stream ->
                    val factory = XmlPullParserFactory.newInstance()
                    val parser = factory.newPullParser()
                    parser.setInput(stream, "UTF-8")
                    parseAppFilterXml(parser, parsed)
                }
            }
        }

        componentMaps[packPackage] = parsed
        return parsed
    }

    private fun parseAppFilterXml(parser: XmlPullParser, out: MutableMap<String, String>) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                    out[component] = drawable
                }
            }
            event = parser.next()
        }
    }
}
