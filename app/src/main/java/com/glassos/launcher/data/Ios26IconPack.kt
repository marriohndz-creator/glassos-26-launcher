package com.glassos.launcher.data

import androidx.annotation.DrawableRes
import com.glassos.launcher.R

enum class LiveIosIconType {
    CALENDAR,
    CLOCK
}

/**
 * Maps standard Google Pixel / Android apps to bundled Apache-2.0 iOS 26 icons
 * and identifies live dynamic Calendar & Clock icons.
 */
object Ios26IconPack {

    fun liveIconTypeFor(app: AppInfo): LiveIosIconType? {
        if (app.icon != null) return null
        val pkg = app.packageName.lowercase()
        return when {
            pkg == "com.google.android.calendar" ||
                pkg == "com.android.calendar" ||
                pkg.endsWith(".calendar") -> LiveIosIconType.CALENDAR

            pkg == "com.google.android.deskclock" ||
                pkg == "com.android.deskclock" ||
                pkg.endsWith(".clock") -> LiveIosIconType.CLOCK

            else -> null
        }
    }

    @DrawableRes
    fun drawableResFor(app: AppInfo): Int? {
        val pkg = app.packageName.lowercase()
        val label = app.label.lowercase()

        return when {
            pkg == "com.google.android.dialer" || pkg == "com.android.dialer" ||
                label == "teléfono" || label == "phone" -> R.drawable.ios26_phone

            pkg == "com.google.android.apps.messaging" || pkg == "com.android.mms" ||
                label == "mensajes" || label == "messages" -> R.drawable.ios26_messages

            pkg == "com.android.chrome" || pkg == "org.mozilla.firefox" ||
                pkg == "com.brave.browser" || pkg == "com.microsoft.emmx" -> R.drawable.ios26_safari

            pkg == "com.google.android.googlecamera" || pkg.contains("camera") &&
                (pkg.startsWith("com.google") || pkg.startsWith("com.android")) -> R.drawable.ios26_camera

            pkg == "com.google.android.apps.photos" || label == "fotos" || label == "photos" ->
                R.drawable.ios26_photos

            pkg == "com.google.android.calendar" || pkg == "com.android.calendar" ->
                R.drawable.ios26_calendar

            pkg == "com.google.android.deskclock" || pkg == "com.android.deskclock" ->
                R.drawable.ios26_clock

            pkg == "com.google.android.calculator" || pkg == "com.android.calculator2" ||
                label == "calculadora" || label == "calculator" -> R.drawable.ios26_calculator

            pkg == "com.google.android.keep" || label == "notas" || label == "notes" ->
                R.drawable.ios26_notes

            pkg == "com.google.android.gm" || pkg == "com.microsoft.office.outlook" ||
                label == "gmail" || label == "correo" -> R.drawable.ios26_mail

            pkg == "com.android.vending" || label == "play store" ->
                R.drawable.ios26_appstore

            pkg == "com.android.settings" || label == "ajustes" || label == "configuración" || label == "settings" ->
                R.drawable.ios26_settings

            pkg == "com.google.android.apps.weather" || pkg.contains("weather") && pkg.startsWith("com.google") ||
                label == "clima" || label == "tiempo" || label == "weather" -> R.drawable.ios26_weather

            pkg == "com.google.android.contacts" || pkg == "com.android.contacts" ||
                label == "contactos" || label == "contacts" -> R.drawable.ios26_contacts

            pkg == "com.google.android.apps.youtube.music" || pkg == "com.apple.android.music" ->
                R.drawable.ios26_music

            pkg == "com.google.android.apps.tasks" || label == "recordatorios" || label == "tareas" ->
                R.drawable.ios26_reminders

            else -> null
        }
    }
}
