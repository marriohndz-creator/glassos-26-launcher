package com.glassos.launcher.search

import android.provider.Settings

/** Screens of the phone's own settings, with the words people use for them. */
internal class PhoneSetting(val title: String, words: String, vararg val actions: String) {
    val labels = (listOf(title) + words.split(',')).map { SearchText.Label(it) }
}

internal val phoneSettings = listOf(
    PhoneSetting("Wi-Fi", "wifi,internet,red,inalambrica", Settings.ACTION_WIFI_SETTINGS),
    PhoneSetting("Bluetooth", "audifonos,emparejar", Settings.ACTION_BLUETOOTH_SETTINGS),
    PhoneSetting("Datos móviles", "internet movil,roaming,sim", "android.settings.NETWORK_OPERATOR_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS),
    PhoneSetting("Uso de datos", "consumo de datos,gigas", "android.settings.DATA_USAGE_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS),
    PhoneSetting("Zona Wi-Fi", "hotspot,compartir internet,anclaje", "android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS),
    PhoneSetting("Modo avión", "avion", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
    PhoneSetting("VPN", "vpn", Settings.ACTION_VPN_SETTINGS),
    PhoneSetting("NFC", "pagos sin contacto", Settings.ACTION_NFC_SETTINGS),
    PhoneSetting("Pantalla y brillo", "brillo,modo oscuro,hz,resolucion", Settings.ACTION_DISPLAY_SETTINGS),
    PhoneSetting("Luz nocturna", "filtro azul", "android.settings.NIGHT_DISPLAY_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS),
    PhoneSetting("Sonido y vibración", "volumen,tono,timbre,vibracion", Settings.ACTION_SOUND_SETTINGS),
    PhoneSetting("No molestar", "silencio,concentracion", "android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_SOUND_SETTINGS),
    PhoneSetting("Notificaciones", "avisos,globos", "android.settings.NOTIFICATION_SETTINGS", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"),
    PhoneSetting("Batería", "energia,carga,pila", "android.intent.action.POWER_USAGE_SUMMARY"),
    PhoneSetting("Ahorro de batería", "bajo consumo", Settings.ACTION_BATTERY_SAVER_SETTINGS),
    PhoneSetting("Almacenamiento", "espacio,memoria,liberar", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
    PhoneSetting("Ubicación", "gps,localizacion", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
    PhoneSetting("Seguridad", "huella,bloqueo,pin,rostro,contrasena", Settings.ACTION_SECURITY_SETTINGS),
    PhoneSetting("Privacidad", "permisos", "android.settings.PRIVACY_SETTINGS", Settings.ACTION_SECURITY_SETTINGS),
    PhoneSetting("Apps instaladas", "aplicaciones,desinstalar,administrar apps", Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS, Settings.ACTION_APPLICATION_SETTINGS),
    PhoneSetting("Apps predeterminadas", "navegador predeterminado,launcher", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
    PhoneSetting("Cuentas", "sincronizacion,google", Settings.ACTION_SYNC_SETTINGS),
    PhoneSetting("Teclado", "gboard,corrector", Settings.ACTION_INPUT_METHOD_SETTINGS),
    PhoneSetting("Idioma", "language", Settings.ACTION_LOCALE_SETTINGS),
    PhoneSetting("Fecha y hora", "zona horaria", Settings.ACTION_DATE_SETTINGS),
    PhoneSetting("Accesibilidad", "tamano de letra,talkback", Settings.ACTION_ACCESSIBILITY_SETTINGS),
    PhoneSetting("Enviar pantalla", "transmitir,chromecast,tv", "android.settings.CAST_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS),
    PhoneSetting("Actualización del sistema", "actualizar android,software", "android.settings.SYSTEM_UPDATE_SETTINGS", Settings.ACTION_DEVICE_INFO_SETTINGS),
    PhoneSetting("Acerca del teléfono", "modelo,version,imei,numero de compilacion", Settings.ACTION_DEVICE_INFO_SETTINGS),
    PhoneSetting("Opciones para desarrolladores", "depuracion,animaciones", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
)
