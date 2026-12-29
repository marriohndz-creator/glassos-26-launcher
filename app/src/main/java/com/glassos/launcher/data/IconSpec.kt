package com.glassos.launcher.data

/** How a chosen icon is written down: a photo, a sign on a colour, or one icon of a pack. */
object IconSpec {
    private const val PHOTO = "photo"
    private const val MADE = "made"
    private const val PACK = "pack"

    fun photo(file: String) = "$PHOTO|$file"
    fun made(color: Long, sign: String) = "$MADE|$color|$sign"
    fun fromPack(packageName: String, drawable: String) = "$PACK|$packageName|$drawable"

    fun isPhoto(spec: String?) = spec?.startsWith("$PHOTO|") == true
    fun photoFile(spec: String?): String? = spec?.takeIf(::isPhoto)?.substringAfter('|')
    private fun parts(spec: String?, kind: String) = spec?.split('|', limit = 3)?.takeIf { it.size == 3 && it[0] == kind }
    fun colorOf(spec: String?): Long? = parts(spec, MADE)?.get(1)?.toLongOrNull()
    fun signOf(spec: String?): String? = parts(spec, MADE)?.get(2)
    fun packIcon(spec: String?): Pair<String, String>? = parts(spec, PACK)?.let { it[1] to it[2] }
}
